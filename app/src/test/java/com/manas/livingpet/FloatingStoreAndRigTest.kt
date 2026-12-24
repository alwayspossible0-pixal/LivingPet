package com.manas.livingpet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.PowerManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.manas.livingpet.brain.AiNeonPetGenerator
import com.manas.livingpet.brain.CactusAssetsStatus
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.GlobalPetStateBus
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
import com.manas.livingpet.floating.FloatingPackCrypto
import com.manas.livingpet.floating.FloatingPackStateKey
import com.manas.livingpet.floating.FloatingPackStateMachine
import com.manas.livingpet.floating.FloatingRigDownloader
import com.manas.livingpet.floating.FloatingRigEntry
import com.manas.livingpet.floating.FloatingRigFormat
import com.manas.livingpet.floating.FloatingRigManifest
import com.manas.livingpet.floating.FloatingRigRepository
import com.manas.livingpet.floating.FloatingRigSource
import com.manas.livingpet.floating.FloatingRigVerificationStatus
import com.manas.livingpet.floating.MochiStrideBitmapRenderer
import com.manas.livingpet.floating.PackStateMachineOutput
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FloatingStoreAndRigTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `floating store seeds mochi walking cat default and resets stale removed 2d 3d ids isolated from home widgets`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val widgetStore = PetStoreManager.getInstance(context)
    val floatingRepo = FloatingRigRepository.getInstance(context)

    val state = floatingRepo.uiState.value
    val mochiStarter = state.rigs.firstOrNull { it.id == FloatingRigRepository.STARTER_MOCHI_CAT_ID }
    val brambleStarter = state.rigs.firstOrNull { it.id == FloatingRigRepository.STARTER_BRAMBLE_ID }

    assertNotNull(mochiStarter)
    assertNotNull(brambleStarter)
    assertTrue(mochiStarter!!.isInstalled && mochiStarter.isBuiltIn)
    assertTrue(brambleStarter!!.isInstalled && brambleStarter.isBuiltIn)
    assertEquals(FloatingRigFormat.WALKING_CAT, mochiStarter.format)
    assertEquals(FloatingRigFormat.SVG_PACK, brambleStarter.format)
    assertEquals(FloatingRigVerificationStatus.BUILTIN_VERIFIED, mochiStarter.verificationStatus)
    assertEquals(FloatingRigVerificationStatus.BUILTIN_VERIFIED, brambleStarter.verificationStatus)

    // Stored under app-private files/floating_rigs/<rig_id>/
    assertTrue(
      File(mochiStarter.entryFilePath!!).canonicalPath.contains("/floating_rigs/${FloatingRigRepository.STARTER_MOCHI_CAT_ID}/"),
    )
    assertTrue(
      File(brambleStarter.entryFilePath!!).canonicalPath.contains("/floating_rigs/${FloatingRigRepository.STARTER_BRAMBLE_ID}/"),
    )

    // Never mixed into Home Widget themes
    val widgetIds = widgetStore.widgetPets.value.map { it.id }.toSet()
    assertFalse(widgetIds.contains(FloatingRigRepository.STARTER_MOCHI_CAT_ID))
    assertFalse(widgetIds.contains(FloatingRigRepository.STARTER_BRAMBLE_ID))

    // Legacy 2D/3D active IDs cleanly reset back to built-in Mochi-Stride Walking Cat on startup
    context.getSharedPreferences("living_pet_prefs", Context.MODE_PRIVATE)
      .edit()
      .putString("floating_store_active_rig_id", "starter_neon_core_glb")
      .commit()
    floatingRepo.reloadCatalog()
    assertEquals(FloatingRigRepository.STARTER_MOCHI_CAT_ID, floatingRepo.uiState.value.activeRigId)
  }

  @Test
  fun `mochi stride walking cat renders all 11 core states with transparent overlay corners`() {
    FloatingPackStateKey.entries.forEach { stateKey ->
      val bmp =
        MochiStrideBitmapRenderer.renderFrameBitmap(
          stateOutput =
            PackStateMachineOutput(
              targetState = stateKey,
              phaseRadians = 0.85f,
              statusLine = stateKey.defaultLine,
              accentHex = stateKey.defaultAccentHex,
            ),
          sizePx = 128,
          showSpeechBubble = true,
        )
      assertEquals(128, bmp.width)
      assertEquals(128, bmp.height)
      assertEquals(0, AndroidColor.alpha(bmp.getPixel(0, 0)))
      assertEquals(0, AndroidColor.alpha(bmp.getPixel(127, 127)))
      bmp.recycle()
    }
  }

  @Test
  fun `pack importer validates zip svg packs and png bundles while blocking zip-slip and removed 2d 3d files`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val tmpDir = File(context.cacheDir, "pack_import_test_${System.currentTimeMillis()}").apply { mkdirs() }

    try {
      // 1. Valid .zip SVG pack (viewBox="0 0 260 260")
      val zipFile = File(tmpDir, "sprout_companion.zip").apply {
        writeBytes(buildSampleSvgPackZipBytes())
      }
      val zipOutcome = floatingRepo.importUniversalRigUris(context, listOf(Uri.fromFile(zipFile)))
      assertFalse(zipOutcome.statusMessage, zipOutcome.isError)
      assertNotNull(zipOutcome.importedRig)
      assertEquals(FloatingRigFormat.SVG_PACK, zipOutcome.importedRig!!.format)

      // 2. Multi-frame PNG pack import (walk + idle PNG frames)
      val walkPng = File(tmpDir, "walk_0.png").apply { writeBytes(buildMinimalPngBytes()) }
      val idlePng = File(tmpDir, "idle_0.png").apply { writeBytes(buildMinimalPngBytes()) }
      val pngOutcome =
        floatingRepo.importUniversalRigUris(
          context,
          listOf(Uri.fromFile(walkPng), Uri.fromFile(idlePng)),
        )
      assertFalse(pngOutcome.statusMessage, pngOutcome.isError)
      assertNotNull(pngOutcome.importedRig)
      assertEquals(FloatingRigFormat.PNG_PACK, pngOutcome.importedRig!!.format)

      // 3. Zip-Slip attack inside .zip must be rejected cleanly
      val evilZip = File(tmpDir, "evil_pack.zip")
      ByteArrayOutputStream().use { bos ->
        ZipOutputStream(bos).use { zos ->
          zos.putNextEntry(ZipEntry("../../outside.svg"))
          zos.write("<svg viewBox=\"0 0 260 260\"/>".toByteArray())
          zos.closeEntry()
        }
        evilZip.writeBytes(bos.toByteArray())
      }
      val evilRes = floatingRepo.importUniversalRigUris(context, listOf(Uri.fromFile(evilZip)))
      assertTrue(evilRes.isError)

      // 4. Legacy .riv and .glb files are cleanly rejected
      val legacyRiv = File(tmpDir, "old_symbiote.riv").apply { writeBytes(byteArrayOf(0x52, 0x49, 0x56, 0x45)) }
      val rivRes = floatingRepo.importUniversalRigUris(context, listOf(Uri.fromFile(legacyRiv)))
      assertTrue(rivRes.isError)

      val legacyGlb = File(tmpDir, "old_core.glb").apply { writeBytes(byteArrayOf(0x67, 0x6C, 0x54, 0x46)) }
      val glbRes = floatingRepo.importUniversalRigUris(context, listOf(Uri.fromFile(legacyGlb)))
      assertTrue(glbRes.isError)

      floatingRepo.removeRig(zipOutcome.importedRig.id)
      floatingRepo.removeRig(pngOutcome.importedRig.id)
    } finally {
      tmpDir.deleteRecursively()
    }
  }

  @Test
  fun `downloader enforces metered guard, HTTP range resume, and deletes part on sha256 mismatch`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dlDir = File(context.cacheDir, "rig_dl_test_${System.currentTimeMillis()}").apply { mkdirs() }

    val validBytes = buildSampleSvgPackZipBytes()
    val validSha = FloatingPackCrypto.computeSha256Hex(validBytes)
    val rig =
      FloatingRigEntry(
        id = "test_remote_pack",
        name = "Remote Sprout Pack",
        author = "ALWAYS POSSIBLE",
        description = "Test animated SVG pack",
        format = FloatingRigFormat.SVG_PACK,
        source = FloatingRigSource.CATALOG_DOWNLOAD,
        sizeBytes = validBytes.size.toLong(),
        fpsCap = 120,
        sha256 = validSha,
        expectedSha256 = validSha,
        verificationStatus = FloatingRigVerificationStatus.VERIFIED,
        isInstalled = false,
        isBuiltIn = false,
        downloadUrl = "https://example.com/sprout_pack.zip",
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

      val promptOutcome =
        downloader.downloadVerifiedRigBundle(
          rig = rig,
          downloadsDir = dlDir,
          bypassMeteredGuard = false,
          onProgress = { _, _ -> },
        )
      assertTrue(promptOutcome.needsMeteredPrompt)

      val partFile = File(dlDir, "${rig.id}.part")
      val split = validBytes.size / 2
      partFile.writeBytes(validBytes.copyOfRange(0, split))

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
  fun `render failure falls back safely to built-in walking cat starter and emits diagnostic`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val tmpDir = File(context.cacheDir, "rig_fallback_test_${System.currentTimeMillis()}").apply { mkdirs() }
    try {
      val zipFile = File(tmpDir, "custom_pack.zip").apply {
        writeBytes(buildSampleSvgPackZipBytes())
      }
      val imported = floatingRepo.importUniversalRigUris(context, listOf(Uri.fromFile(zipFile)))
      assertFalse(imported.isError)
      val customId = imported.importedRig!!.id
      assertEquals(customId, floatingRepo.uiState.value.activeRigId)

      floatingRepo.reportRenderFailureAndFallback(customId, "Corrupt pack frame in test")
      assertEquals(FloatingRigRepository.STARTER_MOCHI_CAT_ID, floatingRepo.uiState.value.activeRigId)
      val diag = floatingRepo.uiState.value.diagnostic
      assertNotNull(diag)
      assertEquals(customId, diag!!.failedRigId)
      assertEquals(FloatingRigRepository.STARTER_MOCHI_CAT_ID, diag.fallbackRigId)

      floatingRepo.dismissDiagnostic()
      floatingRepo.removeRig(customId)
    } finally {
      tmpDir.deleteRecursively()
    }
  }

  @Test
  fun `floating pack state machine honors priorities, smoothstep blend, gestures, and instant pause freeze`() {
    val machine = FloatingPackStateMachine()
    machine.updateFromTelemetry(
      batteryPct = 85,
      isCharging = true,
      tempC = 32f,
      petAction = PetAction.IDLE,
      isPaused = false,
      isScreenOn = true,
      nowMs = 1000L,
    )
    machine.step(deltaMs = 100L, nowMs = 1100L)
    assertEquals(FloatingPackStateKey.WORKING, machine.output.value.targetState)
    assertTrue(machine.output.value.blendAlpha in 0.05f..0.98f)

    machine.step(deltaMs = 300L, nowMs = 1400L)
    assertEquals(1f, machine.output.value.blendAlpha, 0.01f)

    // Gesture triggers outrank telemetry WORKING
    machine.submitStateTrigger(FloatingPackStateKey.TICKLE, persistent = false, nowMs = 1400L)
    assertEquals(FloatingPackStateKey.TICKLE, machine.output.value.targetState)

    // Screen-off suspends animation immediately into SLEEPING
    machine.updateFromTelemetry(
      batteryPct = 85,
      isCharging = true,
      tempC = 32f,
      petAction = PetAction.IDLE,
      isPaused = false,
      isScreenOn = false,
      nowMs = 1500L,
    )
    assertTrue(machine.output.value.isPaused)
    assertEquals(FloatingPackStateKey.SLEEPING, machine.output.value.targetState)
  }

  @Test
  fun `emotion blender honors priority queue, smoothstep blend easing, and device telemetry`() {
    val blender = EmotionBlender(blendDurationMs = 200L)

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

    blender.submitTrigger(FloatingEmotionType.PAT, EmotionTriggerSource.GESTURE, ttlMs = 1_000L, nowMs = 1220L)
    assertEquals(FloatingEmotionType.PAT, blender.output.value.targetEmotion)

    blender.submitTrigger(FloatingEmotionType.ALERT, EmotionTriggerSource.TEST_BAR, ttlMs = 2_000L, nowMs = 1300L)
    assertEquals(FloatingEmotionType.ALERT, blender.output.value.targetEmotion)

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
  fun `floating store screen renders importer and activates starter pack`() {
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
    composeTestRule.onNodeWithTag("floating_store_list").performScrollToKey(FloatingRigRepository.STARTER_BRAMBLE_ID)
    composeTestRule.onNodeWithTag("floating_rig_card_${FloatingRigRepository.STARTER_BRAMBLE_ID}").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_floating_activate_${FloatingRigRepository.STARTER_BRAMBLE_ID}").performScrollTo().performClick()
    assertEquals(FloatingRigRepository.STARTER_BRAMBLE_ID, activatedId)
  }

  @Test
  fun `floated mode displays mochi stride stage with speech bubble clearance and 11-state triggers`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val initialState = floatingRepo.uiState.value
    val activeRig = initialState.rigs.first { it.id == FloatingRigRepository.STARTER_MOCHI_CAT_ID }
    val samplePet = PetStoreManager.BUILT_IN_CYBER_CAT

    var triggeredEmotion: FloatingEmotionType? = null
    var triggeredPackState: FloatingPackStateKey? = null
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
            onTriggerFloatingPackState = { triggeredPackState = it },
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("floated_transparent_stage").assertIsDisplayed()
    val bubbleBounds = composeTestRule.onNodeWithTag("mochi_speech_bubble", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
    val spriteBounds = composeTestRule.onNodeWithTag("mochi_canvas_sprite", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue(
      "Expected Mochi speech bubble bottom (${bubbleBounds.bottom}) <= sprite canvas top (${spriteBounds.top})",
      bubbleBounds.bottom <= spriteBounds.top,
    )

    composeTestRule.onNodeWithTag("btn_open_floating_store").performScrollTo().performClick()
    assertTrue(openedFromFloated)

    composeTestRule.onNodeWithTag("floated_test_trigger_bar").performScrollTo()
    composeTestRule.onNodeWithTag("btn_test_emotion_charging").performScrollTo().performClick()
    assertEquals(FloatingEmotionType.CHARGING, triggeredEmotion)

    composeTestRule.onNodeWithTag("pack_state_trigger_bar").performScrollTo()
    composeTestRule.onNodeWithTag("btn_pack_state_tickle").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(FloatingPackStateKey.TICKLE, triggeredPackState)
    composeTestRule.onNodeWithTag("mochi_speech_bubble", useUnmergedTree = true)
      .assertTextContains("tickles", substring = true, ignoreCase = true)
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

  @Test
  fun `path sanitizer enforces trailing slash and blocks empty or sibling paths`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertNull(SecuritySanitizer.validateNonEmptyPath("   "))
    assertNull(SecuritySanitizer.validateNonEmptyPath(""))
    assertNull(SecuritySanitizer.validateNonEmptyPath(null))
    assertEquals("/data/local/tmp/", SecuritySanitizer.normalizeDirectoryPathWithTrailingSlash("/data/local/tmp"))
    assertEquals("/data/local/tmp/", SecuritySanitizer.normalizeDirectoryPathWithTrailingSlash("/data/local/tmp///"))

    val parentDir = File(context.cacheDir, "vault_a").apply { mkdirs() }
    val siblingDir = File(context.cacheDir, "vault_a2").apply { mkdirs() }
    val insideFile = File(parentDir, "ok.svg")
    val siblingFile = File(siblingDir, "escape.svg")
    assertTrue(SecuritySanitizer.isFileInsideDirectory(parentDir, insideFile))
    assertFalse(SecuritySanitizer.isFileInsideDirectory(parentDir, siblingFile))

    parentDir.deleteRecursively()
    siblingDir.deleteRecursively()
  }

  @Test
  fun `corrupt pack during startup restore is quarantined and falls back to built-in walking cat starter`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val badRigId = "corrupt_startup_pack"
    val badDir = File(floatingRepo.floatingRigsRootDir, badRigId).apply { mkdirs() }

    try {
      File(badDir, "rig_spec.json").writeText("{bad json")
      val badManifest =
        FloatingRigManifest(
          rigId = badRigId,
          name = "Broken Pack",
          format = FloatingRigFormat.SVG_PACK,
          entryFileName = "rig_spec.json",
          sha256 = "0".repeat(64),
          sizeBytes = 9L,
        )
      File(badDir, "manifest.json").writeText(Json.encodeToString(badManifest))

      context.getSharedPreferences("living_pet_prefs", Context.MODE_PRIVATE)
        .edit()
        .putString("floating_store_active_rig_id", badRigId)
        .commit()

      floatingRepo.reloadCatalog()

      assertTrue(badRigId in floatingRepo.quarantinedRigIds())
      assertEquals(FloatingRigRepository.STARTER_MOCHI_CAT_ID, floatingRepo.uiState.value.activeRigId)
      assertEquals(FloatingRigRepository.STARTER_MOCHI_CAT_ID, floatingRepo.activeRig.value?.id)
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

  private fun buildSampleSvgPackZipBytes(): ByteArray {
    val idleSvg = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 260 260"><circle cx="130" cy="148" r="56" fill="#47E5A8" stroke="#1B1626" stroke-width="5"/></svg>"""
    val bos = ByteArrayOutputStream()
    ZipOutputStream(bos).use { zos ->
      zos.putNextEntry(ZipEntry("states/idle.svg"))
      zos.write(idleSvg.toByteArray(Charsets.UTF_8))
      zos.closeEntry()
      zos.putNextEntry(ZipEntry("rig_spec.json"))
      zos.write(
        """{"schemaVersion":2,"rigId":"sprout_companion","name":"Sprout Companion","viewBox":"0 0 260 260","states":[{"key":"idle","label":"Idle","svgFile":"states/idle.svg"}]}"""
          .toByteArray(Charsets.UTF_8),
      )
      zos.closeEntry()
      zos.putNextEntry(ZipEntry("lines.json"))
      zos.write(
        """{"schemaVersion":2,"rigId":"sprout_companion","bubbleOffsetDp":24.0,"states":{"idle":{"primary":"Sprout ready!"}}}"""
          .toByteArray(Charsets.UTF_8),
      )
      zos.closeEntry()
    }
    return bos.toByteArray()
  }

  private fun buildMinimalPngBytes(): ByteArray {
    val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(AndroidColor.CYAN)
    val bos = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
    bmp.recycle()
    return bos.toByteArray()
  }
}
