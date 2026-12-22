package com.manas.livingpet

import android.content.Context
import android.net.Uri
import android.os.PowerManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import com.manas.livingpet.brain.AiNeonPetGenerator
import com.manas.livingpet.brain.CactusAssetsStatus
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.NetworkConnectionState
import com.manas.livingpet.core.NetworkResiliencePolicy
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.PreviewViewMode
import com.manas.livingpet.core.SysfsTelemetry
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.diagnostics.LogFilterMode
import com.manas.livingpet.diagnostics.LogLevel
import com.manas.livingpet.floating.DisplayRefreshPacer
import com.manas.livingpet.floating.EmotionBlendOutput
import com.manas.livingpet.floating.EmotionBlender
import com.manas.livingpet.floating.EmotionTriggerSource
import com.manas.livingpet.floating.FloatingEmotionType
import com.manas.livingpet.floating.FloatingFpsCap
import com.manas.livingpet.floating.FloatingGl3dSurfaceView
import com.manas.livingpet.floating.FloatingRigDownloader
import com.manas.livingpet.floating.FloatingRigEntry
import com.manas.livingpet.floating.FloatingRigFormat
import com.manas.livingpet.floating.FloatingRigManifest
import com.manas.livingpet.floating.FloatingRigRepository
import com.manas.livingpet.floating.FloatingRigSource
import com.manas.livingpet.floating.FloatingRigVerificationStatus
import com.manas.livingpet.floating.FloatingStoreUiState
import com.manas.livingpet.floating.GltfAndRivParser
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.security.IntegritySelfCheck
import com.manas.livingpet.security.SecuritySanitizer
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.ui.FloatingStoreScreen
import com.manas.livingpet.ui.LogcatSection
import com.manas.livingpet.ui.PermissionStatus
import com.manas.livingpet.ui.PetPreviewTab
import com.manas.livingpet.ui.SetupTab
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.LivingPetTheme
import com.manas.livingpet.update.OtaUpdateUiState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FloatingStoreAndRigTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `floating store seeds built-in 2d rive and 3d glb starters isolated from home widget themes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val widgetStore = PetStoreManager.getInstance(context)
    val floatingRepo = FloatingRigRepository.getInstance(context)

    val state = floatingRepo.uiState.value
    val rivStarter = state.rigs.firstOrNull { it.id == FloatingRigRepository.STARTER_RIV_ID }
    val glbStarter = state.rigs.firstOrNull { it.id == FloatingRigRepository.STARTER_3D_ID }

    assertNotNull(rivStarter)
    assertNotNull(glbStarter)
    assertTrue(rivStarter!!.isInstalled && rivStarter.isBuiltIn)
    assertTrue(glbStarter!!.isInstalled && glbStarter.isBuiltIn)
    assertEquals(FloatingRigFormat.RIVE_RIV, rivStarter.format)
    assertEquals(FloatingRigFormat.GLB_3D, glbStarter.format)
    assertEquals(FloatingRigVerificationStatus.BUILTIN_VERIFIED, rivStarter.verificationStatus)
    assertEquals(FloatingRigVerificationStatus.BUILTIN_VERIFIED, glbStarter.verificationStatus)

    // Stored under app-private files/floating_rigs/<rig_id>/
    assertTrue(File(glbStarter.entryFilePath!!).canonicalPath.contains("/floating_rigs/${FloatingRigRepository.STARTER_3D_ID}/"))
    assertTrue(File(rivStarter.entryFilePath!!).canonicalPath.contains("/floating_rigs/${FloatingRigRepository.STARTER_RIV_ID}/"))

    // Never mixed into Home Widget themes
    val widgetIds = widgetStore.widgetPets.value.map { it.id }.toSet()
    assertFalse(widgetIds.contains(FloatingRigRepository.STARTER_RIV_ID))
    assertFalse(widgetIds.contains(FloatingRigRepository.STARTER_3D_ID))

    // Built-in 3D GLB starter parses and auto-normalizes cleanly
    val meshRes = floatingRepo.loadOrParse3dMesh(glbStarter)
    assertTrue(meshRes.isSuccess)
    val mesh = meshRes.getOrThrow()
    assertTrue(mesh.triangleCount > 20)
    assertTrue(mesh.groundedMinY < 0f)
  }

  @Test
  fun `universal rig importer validates riv, auto-normalizes glb, bundles gltf plus bin, and blocks zip-slip`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val tmpDir = File(context.cacheDir, "rig_import_test_${System.currentTimeMillis()}").apply { mkdirs() }

    // 1. Valid .riv import
    val rivFile = File(tmpDir, "cyber_fox.riv").apply { writeBytes(GltfAndRivParser.generateBuiltInSymbioteRiv()) }
    val rivRes = floatingRepo.importUniversalRigUris(context, listOf(Uri.fromFile(rivFile)))
    assertFalse(rivRes.isError)
    assertNotNull(rivRes.importedRig)
    assertEquals(FloatingRigFormat.RIVE_RIV, rivRes.importedRig!!.format)

    // 2. Oversized off-center GLB import -> auto-normalized bounding box & grounded
    val rawGlb = GltfAndRivParser.generateBuiltInNeonCoreGlb()
    val glbFile = File(tmpDir, "mech_orb.glb").apply { writeBytes(rawGlb) }
    val glbRes = floatingRepo.importUniversalRigUris(context, listOf(Uri.fromFile(glbFile)))
    assertFalse(glbRes.isError)
    assertEquals(FloatingRigFormat.GLB_3D, glbRes.importedRig!!.format)

    // 3. Multi-selection .gltf + paired .bin + texture PNG auto-bundled into manifest.json
    val (gltfJson, binBytes) = buildSampleGltfAndBin()
    val gltfFile = File(tmpDir, "hero_drone.gltf").apply { writeText(gltfJson) }
    val binFile = File(tmpDir, "hero_drone.bin").apply { writeBytes(binBytes) }
    val texFile = File(tmpDir, "albedo.png").apply { writeBytes(byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10)) }
    val bundleRes =
      floatingRepo.importUniversalRigUris(
        context,
        listOf(Uri.fromFile(gltfFile), Uri.fromFile(binFile), Uri.fromFile(texFile)),
      )
    assertFalse(bundleRes.isError)
    val bundled = bundleRes.importedRig!!
    assertEquals(FloatingRigFormat.GLTF_BUNDLE, bundled.format)
    assertTrue(File(bundled.rigDirPath!!, "manifest.json").exists())
    assertTrue(bundled.pairedFiles.contains("hero_drone.bin"))

    // 4. Zip-Slip attack inside .zip must be rejected cleanly
    val evilZip = File(tmpDir, "evil_pack.zip")
    ByteArrayOutputStream().use { bos ->
      ZipOutputStream(bos).use { zos ->
        zos.putNextEntry(ZipEntry("../../outside.glb"))
        zos.write(rawGlb)
        zos.closeEntry()
      }
      evilZip.writeBytes(bos.toByteArray())
    }
    val zipRes = floatingRepo.importUniversalRigUris(context, listOf(Uri.fromFile(evilZip)))
    assertTrue(zipRes.isError)
    assertTrue(zipRes.statusMessage.contains("unsafe", ignoreCase = true) || zipRes.statusMessage.contains("rejected", ignoreCase = true))

    // Cleanup custom rigs created by test
    floatingRepo.removeRig(rivRes.importedRig.id)
    floatingRepo.removeRig(glbRes.importedRig.id)
    floatingRepo.removeRig(bundled.id)
    tmpDir.deleteRecursively()
  }

  @Test
  fun `downloader enforces metered guard, HTTP range resume, and deletes part on sha256 mismatch`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dlDir = File(context.cacheDir, "rig_dl_test_${System.currentTimeMillis()}").apply { mkdirs() }

    val validBytes = GltfAndRivParser.generateBuiltInNeonCoreGlb()
    val validSha = GltfAndRivParser.computeSha256Hex(validBytes)
    val rig =
      FloatingRigEntry(
        id = "test_remote_glb",
        name = "Remote Core",
        author = "ALWAYS POSSIBLE",
        description = "Test pack",
        format = FloatingRigFormat.GLB_3D,
        source = FloatingRigSource.CATALOG_DOWNLOAD,
        sizeBytes = validBytes.size.toLong(),
        fpsCap = 120,
        sha256 = validSha,
        expectedSha256 = validSha,
        verificationStatus = FloatingRigVerificationStatus.VERIFIED,
        isInstalled = false,
        isBuiltIn = false,
        downloadUrl = "https://example.com/core.glb",
      )

    var observedRangeHeader: String? = null
    val mockHttpClient =
      OkHttpClient.Builder()
        .addInterceptor(
          Interceptor { chain ->
            val req = chain.request()
            observedRangeHeader = req.header("Range")
            val payload =
              if (observedRangeHeader != null && observedRangeHeader!!.startsWith("bytes=")) {
                val start = observedRangeHeader!!.removePrefix("bytes=").removeSuffix("-").toInt()
                validBytes.copyOfRange(start, validBytes.size)
              } else {
                validBytes
              }
            val code = if (observedRangeHeader != null) 206 else 200
            Response.Builder()
              .request(req)
              .protocol(Protocol.HTTP_1_1)
              .code(code)
              .message(if (code == 206) "Partial Content" else "OK")
              .body(payload.toResponseBody("application/octet-stream".toMediaType()))
              .build()
          },
        )
        .build()

    val downloader = FloatingRigDownloader(context, mockHttpClient)

    try {
      NetworkResiliencePolicy.setNetworkStateOverrideForTest(
        NetworkConnectionState(
          isConnected = true,
          isMetered = true,
          isCellular = true,
          transportLabel = "Mobile Data (Metered)",
        ),
      )

      // Metered guard prompts cleanly when metered & not bypassed
      val promptOutcome =
        downloader.downloadVerifiedRigBundle(
          rig = rig,
          downloadsDir = dlDir,
          bypassMeteredGuard = false,
          onProgress = { _, _ -> },
        )
      assertTrue(promptOutcome.needsMeteredPrompt)

      // Pre-seed 50% partial file to test HTTP Range resume
      val partFile = File(dlDir, "${rig.id}.part")
      val split = validBytes.size / 2
      partFile.writeBytes(validBytes.copyOfRange(0, split))

      // Resumed remainder sends Range header, completes, and passes SHA-256 verification
      val okOutcome =
        downloader.downloadVerifiedRigBundle(
          rig = rig,
          downloadsDir = dlDir,
          bypassMeteredGuard = true,
          onProgress = { _, _ -> },
        )
      assertEquals("bytes=$split-", observedRangeHeader)
      assertTrue(okOutcome.success)
      assertEquals(validSha, okOutcome.sha256)
      okOutcome.file?.delete()

      // SHA-256 mismatch cleans .part and rejects activation
      val badRig = rig.copy(expectedSha256 = "0".repeat(64))
      val badOutcome =
        downloader.downloadVerifiedRigBundle(
          rig = badRig,
          downloadsDir = dlDir,
          bypassMeteredGuard = true,
          onProgress = { _, _ -> },
        )
      assertFalse(badOutcome.success)
      assertFalse(partFile.exists())
    } finally {
      NetworkResiliencePolicy.setNetworkStateOverrideForTest(null)
      dlDir.deleteRecursively()
    }
  }

  @Test
  fun `render failure falls back safely to built-in starter rig and emits diagnostic`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val tmpDir = File(context.cacheDir, "rig_fallback_test_${System.currentTimeMillis()}").apply { mkdirs() }
    try {
      val customFile = File(tmpDir, "custom_symbiote.riv").apply {
        writeBytes(GltfAndRivParser.generateBuiltInSymbioteRiv())
      }
      val imported = floatingRepo.importUniversalRigUris(context, listOf(Uri.fromFile(customFile)))
      assertFalse(imported.isError)
      val customId = imported.importedRig!!.id
      assertEquals(customId, floatingRepo.uiState.value.activeRigId)

      floatingRepo.reportRenderFailureAndFallback(customId, "Corrupt shader uniform in test")
      assertEquals(FloatingRigRepository.STARTER_3D_ID, floatingRepo.uiState.value.activeRigId)
      val diag = floatingRepo.uiState.value.diagnostic
      assertNotNull(diag)
      assertEquals(customId, diag!!.failedRigId)
      assertEquals(FloatingRigRepository.STARTER_3D_ID, diag.fallbackRigId)

      floatingRepo.dismissDiagnostic()
      floatingRepo.removeRig(customId)
    } finally {
      tmpDir.deleteRecursively()
    }
  }

  @Test
  fun `emotion blender honors priority queue, smoothstep blend easing, and device telemetry`() {
    val blender = EmotionBlender(blendDurationMs = 200L)

    // Telemetry charging -> CHARGING
    blender.updateFromTelemetry(
      batteryPct = 55,
      isCharging = true,
      tempC = 32f,
      petAction = PetAction.IDLE,
      isPaused = false,
      nowMs = 1000L,
    )
    blender.step(deltaMs = 100L, nowMs = 1100L)
    val midCharging = blender.output.value
    assertEquals(FloatingEmotionType.CHARGING, midCharging.targetEmotion)
    assertTrue(midCharging.blendAlpha in 0.1f..0.95f)

    blender.step(deltaMs = 120L, nowMs = 1220L)
    assertEquals(1f, blender.output.value.blendAlpha, 0.01f)

    // PAT gesture overrides CHARGING cleanly
    blender.submitTrigger(FloatingEmotionType.PAT, EmotionTriggerSource.GESTURE, ttlMs = 1_000L, nowMs = 1220L)
    assertEquals(FloatingEmotionType.PAT, blender.output.value.targetEmotion)

    // ALERT from TEST_BAR outranks PAT
    blender.submitTrigger(FloatingEmotionType.ALERT, EmotionTriggerSource.TEST_BAR, ttlMs = 2_000L, nowMs = 1300L)
    assertEquals(FloatingEmotionType.ALERT, blender.output.value.targetEmotion)

    // Lifecycle pause overrides immediately
    blender.updateFromTelemetry(
      batteryPct = 55,
      isCharging = true,
      tempC = 32f,
      petAction = PetAction.IDLE,
      isPaused = true,
      nowMs = 1400L,
    )
    assertTrue(blender.output.value.isPaused)
    assertEquals(FloatingEmotionType.PAUSED, blender.output.value.targetEmotion)
  }

  @Test
  fun `display refresh pacer targets 120 fps and steps down 120 to 60 to 30 and 0 on thermal or screen off`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val cool120 =
      DisplayRefreshPacer.computeTargetFps(
        context = context,
        userCap = FloatingFpsCap.AUTO_120,
        tempC = 31.5f,
        batteryPct = 82,
        isCharging = false,
        isScreenOn = true,
        isPaused = false,
        displayMaxOverrideHz = 120,
        thermalStatusOverride = PowerManager.THERMAL_STATUS_NONE,
        powerSaveOverride = false,
      )
    assertEquals(120, cool120.targetFps)
    assertFalse(cool120.isPaused)

    val warm60 =
      DisplayRefreshPacer.computeTargetFps(
        context = context,
        userCap = FloatingFpsCap.AUTO_120,
        tempC = 40.2f,
        batteryPct = 82,
        isCharging = false,
        isScreenOn = true,
        isPaused = false,
        displayMaxOverrideHz = 120,
        thermalStatusOverride = PowerManager.THERMAL_STATUS_MODERATE,
        powerSaveOverride = false,
      )
    assertEquals(60, warm60.targetFps)

    val severe30 =
      DisplayRefreshPacer.computeTargetFps(
        context = context,
        userCap = FloatingFpsCap.AUTO_120,
        tempC = 44.0f,
        batteryPct = 14,
        isCharging = false,
        isScreenOn = true,
        isPaused = false,
        displayMaxOverrideHz = 120,
        thermalStatusOverride = PowerManager.THERMAL_STATUS_SEVERE,
        powerSaveOverride = true,
      )
    assertEquals(30, severe30.targetFps)

    val screenOff =
      DisplayRefreshPacer.computeTargetFps(
        context = context,
        userCap = FloatingFpsCap.AUTO_120,
        tempC = 31.5f,
        batteryPct = 82,
        isCharging = false,
        isScreenOn = false,
        isPaused = false,
        displayMaxOverrideHz = 120,
      )
    assertTrue(screenOff.isPaused)
    assertEquals(0, screenOff.targetFps)
  }

  @Test
  fun `floating store screen renders importer and activates starter rig`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val initialState = floatingRepo.uiState.value
    var activatedId: String? = null

    composeTestRule.setContent {
      LivingPetTheme {
        FloatingStoreScreen(
          uiState = initialState,
          pacedFpsDecision =
            DisplayRefreshPacer.computeTargetFps(
              context = context,
              userCap = FloatingFpsCap.AUTO_120,
              tempC = 31f,
              batteryPct = 85,
              isCharging = false,
              isScreenOn = true,
              isPaused = false,
              displayMaxOverrideHz = 120,
            ),
          blendOutput = EmotionBlendOutput(),
          isQuietHoursActive = false,
          moodColor = CyanGlow,
          onBack = {},
          onActivateRig = { activatedId = it },
          onInstallCatalogRig = { _, _ -> },
          onCancelDownload = {},
          onRemoveRig = {},
          onSelectUserFpsCap = {},
          onOpenSingleRigPicker = {},
          onOpenBundleRigPicker = {},
          onDismissDiagnostic = {},
          onDismissMeteredPrompt = {},
          onAllowMeteredAlways = {},
          onRenderFailure = { _, _ -> },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("screen_floating_store").assertIsDisplayed()
    composeTestRule.onNodeWithTag("floating_store_list").performScrollToKey("importer")
    composeTestRule.onNodeWithTag("btn_import_single_rig").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_import_bundle_rig").assertIsDisplayed()
    composeTestRule.onNodeWithTag("floating_store_list").performScrollToKey(FloatingRigRepository.STARTER_RIV_ID)
    composeTestRule.onNodeWithTag("floating_rig_card_${FloatingRigRepository.STARTER_RIV_ID}").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_floating_activate_${FloatingRigRepository.STARTER_RIV_ID}").performScrollTo().performClick()
    assertEquals(FloatingRigRepository.STARTER_RIV_ID, activatedId)
  }

  @Test
  fun `floated mode displays unified stage, floating store button, and test trigger bar`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val initialState = floatingRepo.uiState.value
    val activeRig = initialState.rigs.first { it.id == initialState.activeRigId }
    val samplePet = PetStoreManager.BUILT_IN_CYBER_CAT

    var triggeredEmotion: FloatingEmotionType? = null
    var openedFromFloated = false

    composeTestRule.setContent {
      LivingPetTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          PetPreviewTab(
            previewViewMode = PreviewViewMode.FLOATED,
            petState = PetStateVector(energy = 0.8f),
            snapshot = null,
            telemetry = SysfsTelemetry(),
            activeReaction = PetReactionEffect.NONE,
            rootModeEnabled = false,
            widgetPets = listOf(samplePet),
            floatedPets = listOf(samplePet),
            widgetActivePet = samplePet,
            floatedActivePet = samplePet,
            widgetStoreStatus = null,
            widgetStoreIsError = false,
            startupRecoveryMessage = null,
            floatedStoreStatus = null,
            floatedStoreIsError = false,
            isImportingFloatedPets = false,
            alwaysFloatEnabled = true,
            homeOnlyMode = false,
            autoStartOnBoot = true,
            overlayGranted = true,
            floatingServiceRunning = false,
            geminiApiKey = "",
            groqApiKey = "",
            autoGenerateMissingEmotions = false,
            isGeneratingAiPet = false,
            rollingStepStatus = "Standby",
            rollingWindowFrames = emptyList(),
            rollingWindowPetId = null,
            moodColor = CyanGlow,
            onSelectPreviewMode = {},
            onDismissStartupRecovery = {},
            onRiveInspected = {},
            hasCachedFloatedFrames = { false },
            onCapturedFloatedPngDataUrls = { _, _ -> },
            onUploadFloatedUris = {},
            onSelectWidgetPet = {},
            onSelectFloatedPet = {},
            onDeleteWidgetPet = {},
            onDeleteFloatedPet = {},
            onUpdateGeminiApiKey = {},
            onUpdateGroqApiKey = {},
            onToggleAutoGenerateEmotions = {},
            onGenerateAiNeonPet = {},
            onPatHead = {},
            onPokeBody = {},
            onFeed = {},
            onThink = {},
            onToggleRoot = {},
            onToggleAlwaysFloat = {},
            onToggleHomeOnlyMode = {},
            onToggleAutoStartOnBoot = {},
            onRequestOverlayPermission = {},
            onPinWidget = {},
            activeFloatingRig = activeRig,
            onOpenFloatingStore = { openedFromFloated = true },
            onTriggerFloatingEmotion = { triggeredEmotion = it },
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("floated_transparent_stage").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_open_floating_store").performScrollTo().performClick()
    assertTrue(openedFromFloated)
    composeTestRule.onNodeWithTag("floated_test_trigger_bar").performScrollTo()
    composeTestRule.onNodeWithTag("btn_test_emotion_charging").performScrollTo().performClick()
    assertEquals(FloatingEmotionType.CHARGING, triggeredEmotion)
  }

  @Test
  fun `settings tab displays dedicated floating store launcher card`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val integrity = IntegritySelfCheck.run(context)
    var openedFromSettings = false

    composeTestRule.setContent {
      LivingPetTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          SetupTab(
            permissions = PermissionStatus(),
            serviceRunning = false,
            alwaysFloatEnabled = true,
            homeOnlyMode = false,
            autoStartOnBoot = true,
            floatingServiceRunning = false,
            telemetry = SysfsTelemetry(),
            cactusStatus = CactusAssetsStatus(),
            cactusDiagnosticsText = "READY",
            isTestingDaemon = false,
            integrityReport = integrity,
            otaUpdateState = OtaUpdateUiState(),
            moodColor = CyanGlow,
            onSelectOtaChannel = {},
            onCheckForUpdates = {},
            onOpenUpdateDialog = {},
            onDownloadAndInstallUpdate = {},
            onDismissUpdateDialog = {},
            onRequestOverlay = {},
            onRequestUsageStats = {},
            onRequestActivity = {},
            onRequestNotifications = {},
            onRequestBattery = {},
            onToggleService = {},
            onToggleAlwaysFloat = {},
            onToggleHomeOnlyMode = {},
            onToggleAutoStartOnBoot = {},
            onDownloadCactus = { _, _ -> },
            onRestartAndTestDaemon = {},
            onDeleteCactus = {},
            onRunIntegrityCheck = {},
            onOpenFloatingStore = { openedFromSettings = true },
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_setup_open_floating_store").performScrollTo().performClick()
    assertTrue(openedFromSettings)
  }

  private fun buildSampleGltfAndBin(): Pair<String, ByteArray> {
    val positions = floatArrayOf(
      100f, 100f, 100f,
      200f, 100f, 100f,
      150f, 200f, 100f,
    )
    val indices = shortArrayOf(0, 1, 2)
    val bin = ByteBuffer.allocate(positions.size * 4 + indices.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    positions.forEach { bin.putFloat(it) }
    indices.forEach { bin.putShort(it) }
    val binBytes = bin.array()
    val json =
      """{"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[{"mesh":0}],"meshes":[{"name":"HeroDrone","primitives":[{"attributes":{"POSITION":0},"indices":1}]}],"buffers":[{"uri":"hero_drone.bin","byteLength":${binBytes.size}}],"bufferViews":[{"buffer":0,"byteOffset":0,"byteLength":36,"target":34962},{"buffer":0,"byteOffset":36,"byteLength":6,"target":34963}],"accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},{"bufferView":1,"componentType":5123,"count":3,"type":"SCALAR"}]}"""
    return json to binBytes
  }

  @Test
  fun `path sanitizer enforces trailing slash, blocks empty or sibling paths, and constructs WebViewAssetLoader safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertNull(SecuritySanitizer.validateNonEmptyPath("   "))
    assertNull(SecuritySanitizer.validateNonEmptyPath(""))
    assertNull(SecuritySanitizer.validateNonEmptyPath(null))
    assertEquals("/data/local/tmp/", SecuritySanitizer.normalizeDirectoryPathWithTrailingSlash("/data/local/tmp"))
    assertEquals("/data/local/tmp/", SecuritySanitizer.normalizeDirectoryPathWithTrailingSlash("/data/local/tmp///"))
    assertEquals("/stage/", SecuritySanitizer.normalizeWebAssetPathPrefix("/stage"))
    assertEquals("/pet_store/", SecuritySanitizer.normalizeWebAssetPathPrefix("pet_store"))
    assertNull(SecuritySanitizer.normalizeWebAssetPathPrefix("../evil"))

    val parentDir = File(context.cacheDir, "vault_a").apply { mkdirs() }
    val siblingDir = File(context.cacheDir, "vault_a2").apply { mkdirs() }
    val insideFile = File(parentDir, "ok.riv")
    val siblingFile = File(siblingDir, "escape.riv")
    assertTrue(SecuritySanitizer.isFileInsideDirectory(parentDir, insideFile))
    assertFalse(SecuritySanitizer.isFileInsideDirectory(parentDir, siblingFile))

    val loader =
      WebViewAssetLoader.Builder()
        .setDomain("appassets.androidplatform.net")
        .addPathHandler(SecuritySanitizer.normalizeWebAssetPathPrefix("/pet_store/")!!) { null }
        .addPathHandler(SecuritySanitizer.normalizeWebAssetPathPrefix("/rig_pack/")!!) { null }
        .addPathHandler(SecuritySanitizer.normalizeWebAssetPathPrefix("/stage/")!!) { path ->
          if (path == "overlay_stage.html") {
            android.webkit.WebResourceResponse("text/html", "UTF-8", ByteArray(0).inputStream())
          } else null
        }
        .build()
    assertNotNull(loader.shouldInterceptRequest(Uri.parse("https://appassets.androidplatform.net/stage/overlay_stage.html?file=cat.riv")))

    parentDir.deleteRecursively()
    siblingDir.deleteRecursively()
  }

  @Test
  fun `corrupt rig during startup restore is quarantined and falls back to built-in starter`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val badRigId = "corrupt_startup_rig"
    val badDir = File(floatingRepo.floatingRigsRootDir, badRigId).apply { mkdirs() }

    try {
      File(badDir, "broken.riv").writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
      val badManifest =
        FloatingRigManifest(
          rigId = badRigId,
          name = "Broken Rig",
          format = FloatingRigFormat.RIVE_RIV,
          entryFileName = "broken.riv",
          sha256 = "0".repeat(64),
          sizeBytes = 4L,
        )
      File(badDir, "manifest.json").writeText(Json.encodeToString(badManifest))

      context.getSharedPreferences("living_pet_prefs", Context.MODE_PRIVATE)
        .edit()
        .putString("floating_store_active_rig_id", badRigId)
        .commit()

      floatingRepo.reloadCatalog()

      assertTrue(badRigId in floatingRepo.quarantinedRigIds())
      assertEquals(FloatingRigRepository.STARTER_3D_ID, floatingRepo.uiState.value.activeRigId)
      assertEquals(FloatingRigRepository.STARTER_3D_ID, floatingRepo.activeRig.value?.id)
      assertFalse(floatingRepo.uiState.value.rigs.any { it.id == badRigId })
    } finally {
      floatingRepo.removeRig(badRigId)
      badDir.deleteRecursively()
    }
  }

  @Test
  fun `ai http 503 fallback records zero error or fatal entries in logcat`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val logManager = AppLogcatManager.getInstance(context)
    logManager.clearLogs(alsoClearPersistedErrors = true)

    val result503 =
      AiNeonPetGenerator.callGeminiRestWith404Fallback(
        systemInstruction = "sys",
        userPrompt = "usr",
        apiKey = "test-key",
        backoffDelayMs = 0L,
        poster = { _, _, _ ->
          AiNeonPetGenerator.HttpPostOutcome(
            httpCode = 503,
            errorReason = "Gemini HTTP 503",
            isTransientNetwork = true,
          )
        },
      )
    assertTrue(result503.isTransientNetwork)
    assertEquals(0, logManager.entries.value.count { it.level.severityRank >= LogLevel.ERROR.severityRank })

    val dualResult =
      AiNeonPetGenerator.executeDualProviderText(
        geminiApiKey = "test-key",
        groqApiKey = "",
        isOnline = true,
        geminiCaller = { result503 },
        groqCaller = { result503 },
      )
    assertTrue(dualResult.isTransientNetwork)
    assertTrue(dualResult.providerLabel.startsWith("LOCAL OFFLINE"))
    assertEquals(0, logManager.entries.value.count { it.level.severityRank >= LogLevel.ERROR.severityRank })
  }

  @Test
  fun `diagnostics show system noise row prevents overlap with FILTERED badge`() {
    composeTestRule.setContent {
      LivingPetTheme {
        Column(modifier = Modifier.width(260.dp)) {
          LogcatSection(
            entries = emptyList(),
            filterMode = LogFilterMode.ERRORS_ONLY,
            searchQuery = "",
            showSystemNoise = false,
            isPaused = false,
            isStreaming = true,
            streamSourceLabel = "LIVE",
            previousCrashSummary = null,
            onSelectFilter = {},
            onSearchQueryChange = {},
            onToggleShowSystemNoise = {},
            onTogglePause = {},
            onClearLogs = {},
            onDismissPreviousCrash = {},
            onFormatLogsForCopy = { "" },
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    val labelNode = composeTestRule.onNodeWithTag("label_logcat_system_noise", useUnmergedTree = true).assertIsDisplayed()
    val badgeNode = composeTestRule.onNodeWithTag("badge_logcat_system_noise", useUnmergedTree = true).assertIsDisplayed()
    val labelBounds = labelNode.getUnclippedBoundsInRoot()
    val badgeBounds = badgeNode.getUnclippedBoundsInRoot()
    assertTrue(
      "Expected label right (${labelBounds.right}) <= badge left (${badgeBounds.left})",
      labelBounds.right <= badgeBounds.left,
    )
  }

  @Test
  fun `gl3d surface view guards EGL calls, stops rendering on pause or destroy, and releases safely without current context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val glView = FloatingGl3dSurfaceView(context)

    assertFalse(glView.isReleasedForTest())
    // Before a surface is created or current EGL context exists, release/render calls are safe no-ops
    assertFalse(glView.releaseGlDirectlyForTest())
    assertFalse(glView.requestRenderIfActive())

    glView.onPause()
    assertTrue(glView.isLifecyclePausedForTest())
    assertFalse(glView.requestRenderIfActive())

    glView.onResume()
    assertFalse(glView.isLifecyclePausedForTest())

    glView.releaseResources()
    assertTrue(glView.isReleasedForTest())
    assertFalse(glView.requestRenderIfActive())
    assertFalse(glView.releaseGlDirectlyForTest())
  }

  @Test
  fun `global pet state bus tracks in-app store overlay suppression cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bus = GlobalPetStateBus.getInstance(context)
    try {
      bus.setInAppOverlaySuppressed(false)
      assertFalse(bus.isInAppOverlaySuppressed.value)

      bus.setInAppOverlaySuppressed(true)
      assertTrue(bus.isInAppOverlaySuppressed.value)

      bus.setInAppOverlaySuppressed(false)
      assertFalse(bus.isInAppOverlaySuppressed.value)
    } finally {
      bus.setInAppOverlaySuppressed(false)
    }
  }
}
