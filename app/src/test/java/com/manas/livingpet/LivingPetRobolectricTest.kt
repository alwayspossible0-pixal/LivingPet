package com.manas.livingpet

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.graphics.Bitmap
import com.manas.livingpet.brain.CactusCliBrain
import com.manas.livingpet.brain.CactusModelManager
import com.manas.livingpet.brain.DeterministicFallbackBrain
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.HomeostasisEngine
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetTarget
import com.manas.livingpet.core.PreviewViewMode
import com.manas.livingpet.memory.HabitMemoryManager
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.widget.WidgetPetRenderer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LivingPetRobolectricTest {

  @org.junit.Before
  fun resetFileProviderCache() {
    runCatching {
      val cacheField = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
      cacheField.isAccessible = true
      (cacheField.get(null) as? MutableMap<*, *>)?.clear()
    }
  }

  @Test
  fun `app name matches Living Pet and preview mode theme labels are present`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Living Pet", context.getString(R.string.app_name))
    assertEquals("Widget Mode", context.getString(R.string.mode_widget))
    assertEquals("Floated Mode", context.getString(R.string.mode_floated))
    assertEquals("Widget Theme", context.getString(R.string.btn_widget_theme))
    assertEquals("Floated Theme", context.getString(R.string.btn_floated_theme))
    assertEquals("Gemini API Key", context.getString(R.string.label_gemini_api_key))
    assertEquals("Groq API Key", context.getString(R.string.label_groq_api_key))
  }

  @Test
  fun `homeostasis thermal ramp, charging priority, and battery-energy sync behave accurately`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = HomeostasisEngine.getInstance(context)
    val t0 = engine.state.value.lastUpdatedMs

    val hotSnapshot =
      EnvironmentSnapshot(
        hr = 16,
        lux = 250f,
        bat = 21,
        chg = false,
        chargeWatts = 0f,
        tempC = 43.0f,
        scrMin = 30,
        appCat = "GAME",
        steps1h = 0,
        idleMin = 0,
        prevMood = "IDLE",
      )
    val hotState = engine.updateFromEnvironment(hotSnapshot, nowMs = t0 + 30 * 60_000L)
    assertEquals(21, hotState.energyPct)
    assertTrue(hotState.heatStress >= 0.70f)
    assertEquals(PetAction.PANT, hotState.currentAction)

    val coolChargeSnapshot =
      hotSnapshot.copy(
        bat = 78,
        chg = true,
        chargeWatts = 80.0f,
        tempC = 36.5f,
      )
    val chargedState = engine.updateFromEnvironment(coolChargeSnapshot, nowMs = t0 + 35 * 60_000L)
    assertEquals(78, chargedState.energyPct)
    assertTrue(chargedState.energy > hotState.energy)
    assertEquals(0, chargedState.heatStressPct)
    assertEquals(PetAction.EAT, chargedState.currentAction)
  }

  @Test
  fun `widget pet renderer caps 6 built-in neon frames at 144x144 under Binder budget`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val state = HomeostasisEngine.getInstance(context).state.value.copy(heatStress = 0.72f)
    val sampleIds =
      (PetStoreManager.FLAGSHIP_BANK_IDS + PetStoreManager.BUILT_IN_IDS.take(40)).distinct()
    sampleIds.forEach { neonId ->
      val frames = WidgetPetRenderer.renderFrames(state, PetReactionEffect.HEAD_PAT, 256, petId = neonId)
      assertEquals(6, frames.size)
      var totalBytes = 0
      frames.forEach { bmp ->
        assertEquals(144, bmp.width)
        assertEquals(144, bmp.height)
        totalBytes += bmp.allocationByteCount
        bmp.recycle()
      }
      assertTrue("Total 6-frame payload $totalBytes for $neonId exceeds 550KB budget", totalBytes < 550_000)
    }
  }

  @Test
  fun `widget layout inflates 6F 220ms flipper cleanly without riv 4F flipper and real battery 40_9C gives 45pct heatStress`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val remoteViews = android.widget.RemoteViews(context.packageName, R.layout.widget_living_pet)
    val inflated = remoteViews.apply(context, android.widget.FrameLayout(context))
    val flipper6 = inflated.findViewById<android.widget.ViewFlipper>(R.id.pet_view_flipper)
    assertEquals(6, flipper6.childCount)
    assertEquals(220, flipper6.flipInterval)
    assertTrue(inflated.findViewById<android.view.View>(R.id.touch_zone_head_pat) is android.widget.FrameLayout)
    assertTrue(inflated.findViewById<android.view.View>(R.id.touch_zone_body_poke) is android.widget.FrameLayout)
    assertTrue(inflated.findViewById<android.view.View>(R.id.widget_btn_feed) is android.widget.TextView)

    val engine = HomeostasisEngine.getInstance(context)
    val snap409 =
      EnvironmentSnapshot(
        hr = 15,
        lux = 200f,
        bat = 65,
        chg = false,
        chargeWatts = 0f,
        tempC = 40.9f,
        scrMin = 5,
        appCat = "SYSTEM",
        steps1h = 0,
        idleMin = 0,
        prevMood = "IDLE",
      )
    val state409 = engine.updateFromEnvironment(snap409, nowMs = engine.state.value.lastUpdatedMs + 60_000L)
    assertEquals(45, state409.heatStressPct)
    assertEquals(65, state409.energyPct)
  }

  @Test
  fun `cactus daemon brain parses flexible response formats with clamping and cosine similarity orders matches`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = CactusModelManager.getInstance(context)
    manager.ensurePromptConfigsWritten()
    assertTrue(manager.toolsFile.exists())
    assertTrue(manager.toolIndexFile.exists())
    assertTrue(manager.systemPromptFile.exists())
    assertEquals(
      "https://huggingface.co/Cactus-Compute/needle3/resolve/main/needle3.cact",
      CactusModelManager.DEFAULT_MODEL_URL,
    )
    assertEquals(
      "https://huggingface.co/Cactus-Compute/cactus/resolve/main/releases/4.0.0/android-arm64/cactus",
      CactusModelManager.DEFAULT_ENGINE_URL,
    )

    val launchArgs = manager.buildLaunchArgs(18088)
    val launchPreview = manager.daemonManager.buildLaunchCommandPreview(18088)
    assertFalse(launchPreview.contains("pkill"))
    assertFalse(launchPreview.contains("fuser"))
    assertFalse(launchPreview.contains("/data/local/tmp"))
    assertFalse(launchPreview.contains("su "))
    assertTrue(launchArgs[0].endsWith("/cactus/livingpet_cactus"))
    assertTrue(launchPreview.contains("--max 384"))
    assertFalse(launchPreview.contains("--max 96"))
    assertTrue(launchPreview.contains("--tool-index"))
    assertTrue(launchPreview.contains("--port 18088"))

    // Verify private app sandbox staging sets executable owner-only permissions without su
    val stagingSrc = java.io.File(manager.cactusDir, "cactus").apply { writeText("#!/bin/sh\necho ok\n") }
    assertTrue(manager.stageEngineInPrivateStorage(stagingSrc))
    assertTrue(manager.deployedEngineFile.exists())
    assertTrue(manager.deployedEngineFile.canExecute())

    assertEquals(3_000L, CactusModelManager.PORT_RELEASE_TIMEOUT_MS)
    assertEquals(150L, CactusModelManager.PORT_POLL_STEP_MS)
    assertEquals(5_000L, CactusModelManager.DAEMON_START_TIMEOUT_MS)
    assertTrue(
      manager.isRunningDaemonUsingSafeMax(
        "/data/user/0/com.alwayspossible.livingpet/no_backup/cactus/livingpet_cactus --max 384 --port 18088",
      ),
    )
    assertFalse(manager.isRunningDaemonUsingSafeMax("/data/user/0/com.alwayspossible.livingpet/no_backup/cactus/livingpet_cactus --max 96 --port 18088"))
    assertFalse(manager.isRunningDaemonUsingSafeMax("/data/user/0/com.alwayspossible.livingpet/no_backup/cactus/livingpet_cactus --max 256 --port 18088"))
    assertFalse(manager.isRunningDaemonUsingSafeMax("/data/user/0/com.alwayspossible.livingpet/no_backup/cactus/livingpet_cactus --max 512 --port 18088"))
    assertFalse(manager.isRunningDaemonUsingSafeMax(""))

    var probeCount = 0
    val portClosed =
      manager.pollPortClosed(timeoutMs = 1_000L, stepMs = 10L) {
        probeCount++
        probeCount < 3
      }
    assertTrue(portClosed)
    assertEquals(3, probeCount)

    assertTrue(CactusModelManager.PET_SYSTEM_PROMPT.split(" ").size < 30)
    assertTrue(CactusModelManager.PET_TOOLS_SCHEMA_JSON.contains("set_pet_state"))
    assertFalse(CactusModelManager.PET_TOOLS_SCHEMA_JSON.contains("\"required\":[\"act\",\"dE\""))

    val cliBrain = CactusCliBrain(context, manager)
    val objStdout =
      """{"function_calls":[{"name":"set_pet_state","arguments":{"act":"CURIOUS","dE":0.9,"dA":-0.9,"intensity":0.8,"line":"Bright room detected."}}]}"""
    val parsedObj = cliBrain.parseToolCallDecision(objStdout)
    assertTrue(parsedObj != null)
    assertEquals(PetAction.CURIOUS, parsedObj!!.act)
    assertEquals(0.3f, parsedObj.dE, 0.001f)
    assertEquals(-0.2f, parsedObj.dA, 0.001f)

    val strStdout =
      """{"function_calls":[{"name":"set_pet_state","arguments":"{\"act\":\"EAT\",\"dE\":0.12,\"dA\":0.05,\"intensity\":0.9,\"line\":\"SuperVOOC feast!\"}"}]}"""
    val parsedStr = cliBrain.parseToolCallDecision(strStdout)
    assertTrue(parsedStr != null)
    assertEquals(PetAction.EAT, parsedStr!!.act)
    assertEquals("SuperVOOC feast!", parsedStr.line)

    val openAiToolCall =
      """{"tool_calls":[{"function":{"name":"set_pet_state","arguments":{"act":"SLEEP","dE":0.0,"dA":-0.1,"intensity":0.7,"line":"Night rest."}}}]}"""
    val parsedOpenAi = cliBrain.parseToolCallDecision(openAiToolCall)
    assertEquals(PetAction.SLEEP, parsedOpenAi?.act)

    val directJson =
      """{"act":"HAPPY","dE":0.1,"dA":0.2,"intensity":0.85,"line":"Steady pulse."}"""
    val parsedDirect = cliBrain.parseToolCallDecision(directJson)
    assertEquals(PetAction.HAPPY, parsedDirect?.act)

    val embeddedInContent =
      """{"content":"Thinking... {\"act\":\"GLARE\",\"dE\":-0.1,\"dA\":0.15,\"intensity\":0.6,\"line\":\"Doomscroll limit!\"}"}"""
    val parsedEmbedded = cliBrain.parseToolCallDecision(embeddedInContent)
    assertEquals(PetAction.GLARE, parsedEmbedded?.act)

    // Verify "type":"respond" (with success=true and plain text in content/response/reasoning) parses into a valid NeedleDecision
    val respondContentJson =
      """{"type":"respond","success":true,"content":"Charging fast on SuperVOOC! Eating power."}"""
    val parsedRespondContent = cliBrain.parseToolCallDecision(respondContentJson)
    assertTrue(parsedRespondContent != null)
    assertEquals(PetAction.EAT, parsedRespondContent!!.act)
    assertTrue(parsedRespondContent.line.contains("SuperVOOC"))

    val respondReasoningJson =
      """{"type":"respond","success":true,"response":"Cooling fins open at 43.2C","reasoning":"Battery is hot and needs to pant."}"""
    val parsedRespondReasoning = cliBrain.parseToolCallDecision(respondReasoningJson)
    assertTrue(parsedRespondReasoning != null)
    assertEquals(PetAction.PANT, parsedRespondReasoning!!.act)

    val respondBareSuccessJson = """{"type":"respond","success":true}"""
    val parsedRespondBare = cliBrain.parseToolCallDecision(respondBareSuccessJson)
    assertTrue(parsedRespondBare != null)

    // Verify raw Socket daemon client configuration: Connection: close, Accept-Encoding: identity, 5s/30s timeouts, 384 max_tokens
    val socketConfig = cliBrain.socketConfigForVerification()
    assertEquals(5_000, socketConfig.connectTimeoutMs)
    assertEquals(30_000, socketConfig.readTimeoutMs)
    assertEquals("close", socketConfig.connectionHeader)
    assertEquals("identity", socketConfig.acceptEncodingHeader)
    assertEquals(384, socketConfig.defaultMaxTokens)

    val brain = DeterministicFallbackBrain()
    val snapA =
      EnvironmentSnapshot(
        hr = 22,
        lux = 12f,
        bat = 40,
        chg = true,
        chargeWatts = 90f,
        tempC = 35f,
        scrMin = 5,
        appCat = "PRODUCTIVITY",
        steps1h = 20,
        idleMin = 0,
        prevMood = "IDLE",
      )
    val snapB = snapA.copy(hr = 10, lux = 1800f, chg = false, chargeWatts = 0f, appCat = "GAME")

    val eval = brain.decide(snapA, HomeostasisEngine.getInstance(context).state.value)
    assertEquals(PetAction.EAT, eval.decision.act)

    val vecA1 = brain.embed("hr=22 cat=PRODUCTIVITY bat=40", snapA)
    val vecA2 = brain.embed("hr=22 cat=PRODUCTIVITY bat=42", snapA)
    val vecB = brain.embed("hr=10 cat=GAME bat=80", snapB)
    assertTrue(HabitMemoryManager.cosineSimilarity(vecA1, vecA2) > HabitMemoryManager.cosineSimilarity(vecA1, vecB))

    // Verify truncation detection, single concise-prompt retry, and repeated truncation detection
    val truncatedPayload =
      """{"type":"call","success":false,"error":"tool call truncated: token budget exhausted","error_code":"truncated"}"""
    assertTrue(cliBrain.isTruncatedToolCallResponse(truncatedPayload))
    assertFalse(cliBrain.isTruncatedToolCallResponse(objStdout))

    val currentState = HomeostasisEngine.getInstance(context).state.value
    val compactPrompt = DeterministicFallbackBrain.buildCompactPrompt(snapA, currentState, "long habit hint")
    assertTrue(compactPrompt.length < 110)
    assertFalse(compactPrompt.contains("long habit hint"))
    val attempts = mutableListOf<Pair<String, Int?>>()
    val recovered =
      cliBrain.executeWithTruncationRecovery(
        initialPrompt = compactPrompt,
        snapshot = snapA,
        state = currentState,
      ) { promptUsed, maxTokensOverride ->
        attempts.add(promptUsed to maxTokensOverride)
        if (attempts.size == 1) {
          com.manas.livingpet.brain.CactusDaemonBrain.HttpCallOutcome(truncatedPayload, null)
        } else {
          com.manas.livingpet.brain.CactusDaemonBrain.HttpCallOutcome(objStdout, null)
        }
      }
    assertEquals(2, attempts.size)
    assertEquals(com.manas.livingpet.brain.CactusDaemonBrain.DEFAULT_COMPLETE_MAX_TOKENS, attempts[0].second)
    assertEquals(384, attempts[0].second)
    assertEquals(cliBrain.buildConciseRetryPrompt(snapA, currentState), attempts[1].first)
    assertEquals(com.manas.livingpet.brain.CactusDaemonBrain.RETRY_MAX_TOKENS, attempts[1].second)
    assertEquals(384, attempts[1].second)
    assertTrue(cliBrain.buildCompleteRequestBody("p", 384).contains("\"max_tokens\":384"))
    assertFalse(cliBrain.buildCompleteRequestBody("p", null).contains("max_tokens"))
    assertTrue(recovered.retriedDueToTruncation)
    assertFalse(recovered.stillTruncated)
    assertEquals(PetAction.CURIOUS, cliBrain.parseToolCallDecision(recovered.outcome.rawBody!!)?.act)

    var persistentAttempts = 0
    val doubleTruncated =
      cliBrain.executeWithTruncationRecovery(
        initialPrompt = DeterministicFallbackBrain.buildCompactPrompt(snapA, currentState, null),
        snapshot = snapA,
        state = currentState,
      ) { _, _ ->
        persistentAttempts++
        com.manas.livingpet.brain.CactusDaemonBrain.HttpCallOutcome(truncatedPayload, null)
      }
    assertEquals(2, persistentAttempts)
    assertTrue(doubleTruncated.retriedDueToTruncation)
    assertTrue(doubleTruncated.stillTruncated)
    assertTrue(com.manas.livingpet.brain.CactusDaemonBrain.FALLBACK_LOG_DEDUP_WINDOW_MS >= 5_000L)
    assertTrue(com.manas.livingpet.diagnostics.AppLogcatManager.DEDUP_WINDOW_MS >= 5_000L)

    // Verify transient stream error detection and single reconnect retry for "unexpected end of stream" & SocketTimeoutException
    val streamErrOutcome =
      com.manas.livingpet.brain.CactusDaemonBrain.HttpCallOutcome(
        rawBody = null,
        error = "IOException: unexpected end of stream",
        isStreamFailure = true,
      )
    val socketTimeoutOutcome =
      com.manas.livingpet.brain.CactusDaemonBrain.HttpCallOutcome(
        rawBody = null,
        error = "SocketTimeoutException: timeout",
        isStreamFailure = false,
      )
    assertTrue(cliBrain.isTransientStreamError(streamErrOutcome))
    assertTrue(cliBrain.isTransientStreamError(socketTimeoutOutcome))
    assertFalse(
      cliBrain.isTransientStreamError(
        com.manas.livingpet.brain.CactusDaemonBrain.HttpCallOutcome(rawBody = objStdout, error = null),
      ),
    )

    var reconnectCount = 0
    var streamAttempts = 0
    val (streamRecoveredOutcome, didRecoverStream) =
      cliBrain.executeWithStreamRetry(
        requester = {
          streamAttempts++
          if (streamAttempts == 1) streamErrOutcome
          else com.manas.livingpet.brain.CactusDaemonBrain.HttpCallOutcome(rawBody = objStdout, error = null)
        },
        onReconnect = { reconnectCount++ },
      )
    assertEquals(1, reconnectCount)
    assertEquals(2, streamAttempts)
    assertTrue(didRecoverStream)
    assertEquals(PetAction.CURIOUS, cliBrain.parseToolCallDecision(streamRecoveredOutcome.rawBody!!)?.act)

    var truncReconnectCount = 0
    var truncStreamAttempts = 0
    val fullRecoveryFromStream =
      cliBrain.executeWithTruncationRecovery(
        initialPrompt = DeterministicFallbackBrain.buildCompactPrompt(snapA, currentState, null),
        snapshot = snapA,
        state = currentState,
        onReconnect = { truncReconnectCount++ },
      ) { _, _ ->
        truncStreamAttempts++
        if (truncStreamAttempts == 1) streamErrOutcome
        else com.manas.livingpet.brain.CactusDaemonBrain.HttpCallOutcome(rawBody = objStdout, error = null)
      }
    assertEquals(1, truncReconnectCount)
    assertEquals(2, truncStreamAttempts)
    assertTrue(fullRecoveryFromStream.recoveredFromStreamError)
    assertFalse(fullRecoveryFromStream.stillTruncated)
    assertEquals(PetAction.CURIOUS, cliBrain.parseToolCallDecision(fullRecoveryFromStream.outcome.rawBody!!)?.act)
  }

  @Test
  fun `pet coordinator tier1 pat and feed update state instantly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val coordinator = PetCoordinator.getInstance(context)
    val patState = coordinator.onHeadPat()
    assertEquals(PetAction.HAPPY, patState.currentAction)
    assertEquals(PetReactionEffect.HEAD_PAT, coordinator.activeReaction.value)

    val feedState = coordinator.onFeed()
    assertEquals(PetAction.EAT, feedState.currentAction)
    assertEquals(PetReactionEffect.FEED, coordinator.activeReaction.value)
  }

  @Test
  fun `widget store removes riv completely, keeps 4 multi-neon 6F pets, isolates floated riv store, and guards against startup crash loops`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PetStoreManager.getInstance(context)

    assertEquals("Sobo", PetStoreManager.extractCleanDisplayName("28761-54484-sobo.riv"))
    assertEquals("Cyber Fox", PetStoreManager.extractCleanDisplayName("991-cyber_fox.riv"))
    assertEquals(2, PreviewViewMode.entries.size)

    // 520+ Prebuilt Visit Theme Store themes exist in both Widget and Floated stores while keeping .riv isolated to Floated
    val widgetBuiltIns = store.widgetPets.value.filter { it.isBuiltIn }
    val floatedBuiltIns = store.floatedPets.value.filter { it.isBuiltIn }
    assertTrue(PetStoreManager.BUILT_IN_NEON_PETS.size >= 520)
    assertTrue(PetStoreManager.MARVEL_NEON_ITEMS.size >= 100)
    assertEquals(PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID, widgetBuiltIns.first().id)
    assertTrue(widgetBuiltIns.size >= 520)
    assertEquals(widgetBuiltIns.size, floatedBuiltIns.size)
    assertTrue(widgetBuiltIns.all { it.widgetFrameCount == 6 && !it.isRivPet && it.neonSpec != null })
    assertTrue(floatedBuiltIns.any { it.id == PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID })

    // Even if a StoredPet looks like a .riv file with empty targets, Widget Store rejects it
    val rogueRivPet =
      com.manas.livingpet.store.StoredPet(
        id = "rogue_riv",
        name = "Rogue Riv",
        filePath = "/tmp/rogue.riv",
        isBuiltIn = false,
        targets = emptySet(),
      )
    assertTrue(rogueRivPet.isRivPet)
    assertFalse(rogueRivPet.belongsTo(PetTarget.WIDGET))
    assertTrue(rogueRivPet.belongsTo(PetTarget.FLOATED))

    PetStoreManager.BUILT_IN_IDS.forEach { builtInId ->
      assertFalse(store.deletePetForTarget(builtInId, PetTarget.WIDGET))
    }

    val floatedRiv = java.io.File(context.cacheDir, "991-cyber_fox.riv").apply {
      writeBytes(byteArrayOf(0x52, 0x49, 0x56, 0x45, 7, 0, 2, 3))
    }
    val invalidPngFile = java.io.File(context.cacheDir, "fake_pet.png").apply {
      writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A))
    }

    // Floated Store still imports valid .riv files and rejects invalid binaries while leaving Widget Store untouched
    val floatedImport =
      store.importFloatedRivFiles(
        context,
        listOf(android.net.Uri.fromFile(floatedRiv), android.net.Uri.fromFile(invalidPngFile)),
      )
    assertEquals(1, floatedImport.importedCount)
    assertEquals(1, floatedImport.rejectedCount)
    assertEquals(listOf("Cyber Fox"), floatedImport.importedNames)

    val importedFloated = store.floatedPets.value.first { !it.isBuiltIn && it.name == "Cyber Fox" }
    assertTrue(importedFloated.isRivPet)

    // Stores remain strictly isolated: .riv never enters Widget Store or Widget Active Pet
    assertFalse(store.widgetPets.value.any { it.id == importedFloated.id || it.isRivPet })
    assertEquals(importedFloated.id, store.floatedActivePet.value.id)
    assertTrue(store.getActivePetBytes(PetTarget.FLOATED) != null)
    assertFalse(store.selectWidgetPet(importedFloated.id).id == importedFloated.id)

    // Preview mode persists cleanly across reload
    store.setPreviewViewMode(PreviewViewMode.FLOATED)
    assertEquals(PreviewViewMode.FLOATED, store.previewViewMode.value)

    // Encode 4 144x144 PNG data URLs for Floated Store fallback preview frames
    val dataUrls =
      (0 until 4).map {
        val bmp = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        val baos = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
        bmp.recycle()
        "data:image/png;base64," + android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
      }
    assertTrue(store.saveFloatedCapturedPngDataUrls(importedFloated.id, dataUrls))
    assertTrue(store.hasCachedFloatedFrames(importedFloated.id))
    assertTrue(store.floatedActivePet.value.thumbPath != null)

    // Selecting prebuilt Neon Cyber Fox produces 6 distinct frames for Widget and clears crash-guard marker
    store.selectWidgetPet(PetStoreManager.BUILT_IN_CYBER_FOX_ID)
    val foxFrames = WidgetPetRenderer.renderFramesForContext(
      context,
      HomeostasisEngine.getInstance(context).state.value,
      PetReactionEffect.NONE,
      256,
    )
    assertEquals(6, foxFrames.size)
    assertEquals(144, foxFrames[0].width)
    assertEquals(null, store.getLastAttemptedWidgetPetId())

    // Reload preserves Floated .riv active pet and Neon Cyber Fox in Widget
    store.reloadFromDisk()
    assertEquals(PreviewViewMode.FLOATED, store.previewViewMode.value)
    assertEquals(PetStoreManager.BUILT_IN_CYBER_FOX_ID, store.widgetActivePet.value.id)
    assertEquals(importedFloated.id, store.floatedActivePet.value.id)

    // Startup crash-loop guard: simulate mid-load crash before markWidgetPetLoadSuccess
    store.beginAttemptedWidgetPetLoad(PetStoreManager.BUILT_IN_CYBER_FOX_ID)
    assertEquals(PetStoreManager.BUILT_IN_CYBER_FOX_ID, store.getLastAttemptedWidgetPetId())
    store.reloadFromDisk()
    assertEquals(PetStoreManager.BUILT_IN_PET_ID, store.widgetActivePet.value.id)
    assertEquals(null, store.getLastAttemptedWidgetPetId())
    assertTrue(store.startupRecoveryMessage.value?.contains(PetStoreManager.BUILT_IN_CYBER_FOX_ID) == true)
    store.clearStartupRecoveryMessage()
    assertEquals(null, store.startupRecoveryMessage.value)

    // Clean up Floated custom pet
    assertTrue(store.deletePetForTarget(importedFloated.id, PetTarget.FLOATED))
    assertEquals(PetStoreManager.BUILT_IN_PET_ID, store.floatedActivePet.value.id)
    assertFalse(store.hasCachedFloatedFrames(importedFloated.id))
    store.setPreviewViewMode(PreviewViewMode.WIDGET)
  }

  @Test
  fun `floating overlay prefs defaults, position persistence, and homeOnlyMode behave accurately`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.manas.livingpet.overlay.FloatingOverlayPrefs.ensureLoaded(context)
    assertTrue(com.manas.livingpet.overlay.FloatingOverlayPrefs.alwaysFloatEnabled.value)
    assertTrue(com.manas.livingpet.overlay.FloatingOverlayPrefs.autoStartOnBoot.value)
    assertFalse(com.manas.livingpet.overlay.FloatingOverlayPrefs.homeOnlyMode.value)
    assertTrue(com.manas.livingpet.overlay.FloatingOverlayPrefs.shouldAutoStartOnBoot(context))
    assertEquals(260, com.manas.livingpet.overlay.FloatingCharacterService.DEFAULT_SIZE_DP)

    com.manas.livingpet.overlay.FloatingOverlayPrefs.setHomeOnlyMode(context, true)
    assertTrue(com.manas.livingpet.overlay.FloatingOverlayPrefs.homeOnlyMode.value)

    com.manas.livingpet.overlay.FloatingOverlayPrefs.setAutoStartOnBoot(context, false)
    assertFalse(com.manas.livingpet.overlay.FloatingOverlayPrefs.shouldAutoStartOnBoot(context))

    com.manas.livingpet.overlay.FloatingOverlayPrefs.savePosition(context, 145, 620)
    val pos = com.manas.livingpet.overlay.FloatingOverlayPrefs.getSavedPosition(context, 0, 0)
    assertEquals(145, pos.first)
    assertEquals(620, pos.second)
  }

  @Test
  fun `local emotion frame bank, live bankFrameCount, AI neon generator, and toggle gating behave accurately`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PetStoreManager.getInstance(context)

    // Default toggle must be OFF (false); both Gemini & Groq keys persist independently and encrypted
    assertFalse(store.autoGenerateMissingEmotions.value)
    val sampleGemKey = "AIzaTestGemini123"
    val sampleGroqKey = "gsk_TestGroq456"
    store.setGeminiApiKey(sampleGemKey)
    store.setGroqApiKey(sampleGroqKey)
    assertEquals(sampleGemKey, store.getGeminiApiKey())
    assertEquals(sampleGroqKey, store.getGroqApiKey())
    assertTrue(store.hasAnyAiApiKey())

    val rawPrefs = context.getSharedPreferences("living_pet_prefs", Context.MODE_PRIVATE)
    val rawGem = rawPrefs.getString("gemini_api_key_enc", "") ?: ""
    val rawGroq = rawPrefs.getString("groq_api_key_enc", "") ?: ""
    assertFalse(rawGem.contains(sampleGemKey))
    assertFalse(rawGroq.contains(sampleGroqKey))

    store.reloadFromDisk()
    assertEquals(sampleGemKey, store.getGeminiApiKey())
    assertEquals(sampleGroqKey, store.getGroqApiKey())

    // Legacy combined key migrates automatically into the matching slot without leaving plaintext
    store.setGeminiApiKey("")
    store.setGroqApiKey("")
    rawPrefs.edit().putString("online_ai_api_key", "gsk_LegacyGroq789").commit()
    store.reloadFromDisk()
    assertEquals("gsk_LegacyGroq789", store.getGroqApiKey())
    assertEquals("", store.getGeminiApiKey())
    assertFalse(rawPrefs.contains("online_ai_api_key"))

    rawPrefs.edit().putString("online_ai_api_key", "AIzaLegacyGem321").commit()
    store.reloadFromDisk()
    assertEquals("AIzaLegacyGem321", store.getGeminiApiKey())
    assertEquals("gsk_LegacyGroq789", store.getGroqApiKey())
    assertFalse(rawPrefs.contains("online_ai_api_key"))

    // Verify ordered Gemini chain: gemini-3.5-flash-lite -> gemini-3.8-flash -> gemini-flash-latest, 800ms backoff
    assertEquals("gemini-3.5-flash-lite", com.manas.livingpet.brain.AiNeonPetGenerator.GEMINI_PRIMARY_MODEL)
    assertEquals("gemini-3.8-flash", com.manas.livingpet.brain.AiNeonPetGenerator.GEMINI_SECONDARY_MODEL)
    assertEquals("gemini-flash-latest", com.manas.livingpet.brain.AiNeonPetGenerator.GEMINI_FALLBACK_MODEL)
    assertEquals(800L, com.manas.livingpet.brain.AiNeonPetGenerator.GEMINI_RETRY_BACKOFF_MS)
    assertEquals(
      listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-flash-latest"),
      com.manas.livingpet.brain.AiNeonPetGenerator.GEMINI_MODEL_CHAIN,
    )
    assertFalse(com.manas.livingpet.brain.AiNeonPetGenerator.PUBLIC_ENDPOINTS.any { it.contains("gemini-2.0-flash") || it.contains("gemini-2.5-flash") })

    val calledUrls = mutableListOf<String>()
    val gemFallbackRes =
      com.manas.livingpet.brain.AiNeonPetGenerator.callGeminiRestWith404Fallback(
        systemInstruction = "sys",
        userPrompt = "usr",
        apiKey = sampleGemKey,
        backoffDelayMs = 0L,
      ) { url, _, _ ->
        calledUrls.add(url)
        when {
          url.contains("gemini-3.5-flash-lite") ->
            com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(httpCode = 404, errorReason = "Gemini HTTP 404")
          url.contains("gemini-3.8-flash") ->
            com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(httpCode = 404, errorReason = "Gemini HTTP 404")
          else ->
            com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(
              body = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}""",
              httpCode = 200,
            )
        }
      }
    assertEquals(3, calledUrls.size)
    assertTrue(calledUrls[0].contains("gemini-3.5-flash-lite"))
    assertTrue(calledUrls[1].contains("gemini-3.8-flash"))
    assertTrue(calledUrls[2].contains("gemini-flash-latest"))
    assertEquals("ok", gemFallbackRes.content)
    assertEquals("GEMINI", gemFallbackRes.providerLabel)

    // Verify HTTP 429 performs ZERO retry on the same model and advances immediately to next model
    val rateLimit429Urls = mutableListOf<String>()
    val gem429Res =
      com.manas.livingpet.brain.AiNeonPetGenerator.callGeminiRestWith404Fallback(
        systemInstruction = "sys",
        userPrompt = "usr",
        apiKey = sampleGemKey,
        backoffDelayMs = 1L,
      ) { url, _, _ ->
        rateLimit429Urls.add(url)
        if (url.contains("gemini-3.5-flash-lite")) {
          com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(httpCode = 429, errorReason = "Gemini HTTP 429")
        } else {
          com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(
            body = """{"candidates":[{"content":{"parts":[{"text":"advanced_after_429"}]}}]}""",
            httpCode = 200,
          )
        }
      }
    assertEquals(2, rateLimit429Urls.size)
    assertTrue(rateLimit429Urls[0].contains("gemini-3.5-flash-lite"))
    assertTrue(rateLimit429Urls[1].contains("gemini-3.8-flash"))
    assertEquals("advanced_after_429", gem429Res.content)

    // Verify HTTP 503 performs at most 1 retry ONLY on primary gemini-3.5-flash-lite, then advances without retrying secondary
    val retry503Urls = mutableListOf<String>()
    val gem503Res =
      com.manas.livingpet.brain.AiNeonPetGenerator.callGeminiRestWith404Fallback(
        systemInstruction = "sys",
        userPrompt = "usr",
        apiKey = sampleGemKey,
        backoffDelayMs = 1L,
      ) { url, _, _ ->
        retry503Urls.add(url)
        when (retry503Urls.size) {
          1 -> com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(httpCode = 503, errorReason = "Gemini HTTP 503")
          else ->
            com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(
              body = """{"candidates":[{"content":{"parts":[{"text":"recovered_503"}]}}]}""",
              httpCode = 200,
            )
        }
      }
    assertEquals(2, retry503Urls.size)
    assertTrue(retry503Urls[0].contains("gemini-3.5-flash-lite"))
    assertTrue(retry503Urls[1].contains("gemini-3.5-flash-lite"))
    assertEquals("recovered_503", gem503Res.content)

    val noSecondary503RetryUrls = mutableListOf<String>()
    val gem503AdvanceRes =
      com.manas.livingpet.brain.AiNeonPetGenerator.callGeminiRestWith404Fallback(
        systemInstruction = "sys",
        userPrompt = "usr",
        apiKey = sampleGemKey,
        backoffDelayMs = 1L,
      ) { url, _, _ ->
        noSecondary503RetryUrls.add(url)
        when {
          url.contains("gemini-3.5-flash-lite") ->
            com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(httpCode = 503, errorReason = "Gemini HTTP 503")
          url.contains("gemini-3.8-flash") ->
            com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(httpCode = 503, errorReason = "Gemini HTTP 503")
          else ->
            com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(
              body = """{"candidates":[{"content":{"parts":[{"text":"tertiary_ok"}]}}]}""",
              httpCode = 200,
            )
        }
      }
    assertEquals(4, noSecondary503RetryUrls.size)
    assertTrue(noSecondary503RetryUrls[0].contains("gemini-3.5-flash-lite"))
    assertTrue(noSecondary503RetryUrls[1].contains("gemini-3.5-flash-lite"))
    assertTrue(noSecondary503RetryUrls[2].contains("gemini-3.8-flash"))
    assertTrue(noSecondary503RetryUrls[3].contains("gemini-flash-latest"))
    assertEquals("tertiary_ok", gem503AdvanceRes.content)

    // Verify all hardcoded models returning 404 triggers a ONE-TIME cached GET /v1beta/models discovery selecting latest flash model
    com.manas.livingpet.brain.AiNeonPetGenerator.clearDiscoveredModelCacheForTest()
    var getCount = 0
    val modelsListJson =
      """{"models":[{"name":"models/gemini-1.5-flash","supportedGenerationMethods":["generateContent"]},{"name":"models/gemini-3.9-flash-preview","supportedGenerationMethods":["generateContent"]},{"name":"models/gemini-embedding-001","supportedGenerationMethods":["embedContent"]}]}"""
    val discoveredUrls1 = mutableListOf<String>()
    val discoveredRes1 =
      com.manas.livingpet.brain.AiNeonPetGenerator.callGeminiRestWith404Fallback(
        systemInstruction = "sys",
        userPrompt = "usr",
        apiKey = sampleGemKey,
        backoffDelayMs = 0L,
        getter = { listUrl ->
          getCount++
          assertTrue(listUrl.contains("/v1beta/models?key="))
          com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(body = modelsListJson, httpCode = 200)
        },
      ) { url, _, _ ->
        discoveredUrls1.add(url)
        if (url.contains("gemini-3.9-flash-preview")) {
          com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(
            body = """{"candidates":[{"content":{"parts":[{"text":"discovered_ok"}]}}]}""",
            httpCode = 200,
          )
        } else {
          com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(httpCode = 404, errorReason = "Gemini HTTP 404")
        }
      }
    assertEquals(1, getCount)
    assertEquals("discovered_ok", discoveredRes1.content)
    assertEquals(4, discoveredUrls1.size)
    assertTrue(discoveredUrls1[3].contains("gemini-3.9-flash-preview"))

    // Second call uses cached discovered model without issuing GET /v1beta/models again
    val discoveredRes2 =
      com.manas.livingpet.brain.AiNeonPetGenerator.callGeminiRestWith404Fallback(
        systemInstruction = "sys",
        userPrompt = "usr",
        apiKey = sampleGemKey,
        backoffDelayMs = 0L,
        getter = {
          getCount++
          com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(httpCode = 500)
        },
      ) { url, _, _ ->
        if (url.contains("gemini-3.9-flash-preview")) {
          com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(
            body = """{"candidates":[{"content":{"parts":[{"text":"cached_ok"}]}}]}""",
            httpCode = 200,
          )
        } else {
          com.manas.livingpet.brain.AiNeonPetGenerator.HttpPostOutcome(httpCode = 404)
        }
      }
    assertEquals(1, getCount)
    assertEquals("cached_ok", discoveredRes2.content)
    com.manas.livingpet.brain.AiNeonPetGenerator.clearDiscoveredModelCacheForTest()

    val dualGemOk =
      com.manas.livingpet.brain.AiNeonPetGenerator.executeDualProviderText(
        geminiApiKey = sampleGemKey,
        groqApiKey = sampleGroqKey,
        geminiCaller = { com.manas.livingpet.brain.AiNeonPetGenerator.ProviderTextResult(content = "gem", providerLabel = "GEMINI") },
        groqCaller = { error("Groq should not be called when Gemini succeeds") },
      )
    assertEquals("GEMINI", dualGemOk.providerLabel)

    val dualGroqFallback =
      com.manas.livingpet.brain.AiNeonPetGenerator.executeDualProviderText(
        geminiApiKey = sampleGemKey,
        groqApiKey = sampleGroqKey,
        geminiCaller = { com.manas.livingpet.brain.AiNeonPetGenerator.ProviderTextResult(content = null, providerLabel = "GEMINI", failureReason = "Gemini HTTP 429") },
        groqCaller = { com.manas.livingpet.brain.AiNeonPetGenerator.ProviderTextResult(content = "groq", providerLabel = "GROQ") },
      )
    assertEquals("GROQ", dualGroqFallback.providerLabel)

    val dualBothFail =
      com.manas.livingpet.brain.AiNeonPetGenerator.executeDualProviderText(
        geminiApiKey = sampleGemKey,
        groqApiKey = sampleGroqKey,
        geminiCaller = { com.manas.livingpet.brain.AiNeonPetGenerator.ProviderTextResult(content = null, providerLabel = "GEMINI", failureReason = "Gemini HTTP 403") },
        groqCaller = { com.manas.livingpet.brain.AiNeonPetGenerator.ProviderTextResult(content = null, providerLabel = "GROQ", failureReason = "Groq HTTP 401") },
      )
    assertTrue(dualBothFail.content == null)
    assertTrue(dualBothFail.providerLabel.startsWith("LOCAL FALLBACK:"))
    assertTrue(dualBothFail.providerLabel.contains("Gemini HTTP 403"))
    assertTrue(dualBothFail.providerLabel.contains("Groq HTTP 401"))

    // Pre-populate built-in emotion banks (8 emotions x 6 frames = 48 frames)
    store.prePopulateBuiltInEmotionBanks()
    val cyberFox = store.widgetPets.value.first { it.id == PetStoreManager.BUILT_IN_CYBER_FOX_ID }
    assertEquals(48, cyberFox.bankFrameCount)
    val bankedEat = store.loadEmotionFrames(cyberFox.id, PetAction.EAT, 6)
    assertTrue(bankedEat != null && bankedEat.size == 6)

    // Generate AI Neon Pet offline fallback (6 frames 144x144 ARGB_8888) and save with local emotion bank
    val generated = com.manas.livingpet.brain.AiNeonPetGenerator.generateCustomNeonPet("🦊⚡ neon cyber fox", "", "")
    assertEquals(6, generated.frames.size)
    assertEquals(144, generated.frames[0].width)
    assertEquals(Bitmap.Config.ARGB_8888, generated.frames[0].config)

    val saved = store.saveAiNeonPet(generated.spec, generated.frames, makeActiveInWidget = true)
    assertTrue(saved != null)
    assertEquals(48, saved!!.bankFrameCount)
    assertEquals(6, saved.widgetFrameCount)

    // Verify bankFrameCount reflects disk additions dynamically (e.g., adding 2 extra PNGs -> 50 frames)
    val extraDir = java.io.File(store.petFrameBankDir(saved.id), "CUSTOM_SURGE").apply { mkdirs() }
    for (idx in 0..1) {
      val bmp = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
      java.io.FileOutputStream(java.io.File(extraDir, "frame_$idx.png")).use { out ->
        bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
      }
      bmp.recycle()
    }
    store.refreshBankCounts(saved.id)
    val updatedSaved = store.widgetPets.value.first { it.id == saved.id }
    assertEquals(50, updatedSaved.bankFrameCount)

    // Verify reloadFromDisk keeps the AI pet and its bankFrameCount intact
    store.reloadFromDisk()
    val reloaded = store.widgetPets.value.firstOrNull { it.id == saved.id }
    assertTrue(reloaded != null)
    assertEquals(50, reloaded!!.bankFrameCount)

    // Toggle OFF gating: remove SLEEP bank folder and confirm PetCoordinator creates ZERO frames when toggle is OFF
    java.io.File(store.petFrameBankDir(saved.id), PetAction.SLEEP.name).deleteRecursively()
    assertFalse(store.hasEmotionFrames(saved.id, PetAction.SLEEP, 6))
    store.setAutoGenerateMissingEmotions(false)
    val coordinator = PetCoordinator.getInstance(context)
    coordinator.onEnvironmentSnapshot(
      EnvironmentSnapshot(
        hr = 2,
        lux = 1f,
        bat = 20,
        chg = false,
        chargeWatts = 0f,
        tempC = 28f,
        scrMin = 0,
        appCat = "SYSTEM",
        steps1h = 0,
        idleMin = 30,
        prevMood = "IDLE",
      ),
    )
    assertFalse(store.hasEmotionFrames(saved.id, PetAction.SLEEP, 6))

    // Clean up test pet and keys
    assertTrue(store.deletePetForTarget(saved.id, PetTarget.WIDGET))
    store.setGeminiApiKey("")
    store.setGroqApiKey("")
  }

  @Test
  fun `rolling morph engine replaces one frame at a time across 6-frame window without wiping`() = runTest {
    val oldFrames =
      (0 until 6).map { idx ->
        Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).apply {
          eraseColor(android.graphics.Color.rgb(10 + idx, 20, 30))
        }
      }
    val newFrames =
      (0 until 6).map { idx ->
        Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).apply {
          eraseColor(android.graphics.Color.rgb(200 + idx, 180, 10))
        }
      }

    com.manas.livingpet.widget.WidgetRollingMorphEngine.seedWindowForTest(oldFrames, "test_pet", "IDLE")
    val stepSnapshots = mutableListOf<Pair<Int, List<Bitmap>>>()
    val statuses = mutableListOf<String>()

    com.manas.livingpet.widget.WidgetRollingMorphEngine.executeRollingMorph(
      targetFrames = newFrames,
      emotionLabel = "EAT",
      stepDelayMs = 220L,
    ) { updatedWindow, stepIndex, _ ->
      stepSnapshots.add(stepIndex to updatedWindow)
      statuses.add(com.manas.livingpet.widget.WidgetRollingMorphEngine.rollingStepStatus.value)
    }

    assertEquals(6, stepSnapshots.size)
    for (step in 0 until 6) {
      val (stepIdx, window) = stepSnapshots[step]
      assertEquals(step, stepIdx)
      assertEquals(6, window.size)
      assertEquals("Morphing EAT: slot ${step + 1}/6", statuses[step])
      for (slot in 0..step) {
        assertEquals(newFrames[slot], window[slot])
      }
      for (slot in (step + 1) until 6) {
        assertEquals(oldFrames[slot], window[slot])
      }
    }
    assertEquals(
      "Steady: EAT (6 frames)",
      com.manas.livingpet.widget.WidgetRollingMorphEngine.rollingStepStatus.value,
    )
  }

  @Test
  fun `always possible identity, security sanitizer, and integrity self check verify cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    assertEquals(
      "Powered by ALWAYS POSSIBLE",
      com.manas.livingpet.security.AlwaysPossibleIdentity.POWERED_BY,
    )
    assertEquals(
      "ALWAYS POSSIBLE",
      com.manas.livingpet.security.AlwaysPossibleIdentity.BRAND_OWNER,
    )
    assertEquals(
      "Powered by ALWAYS POSSIBLE",
      context.getString(R.string.powered_by_always_possible),
    )
    assertEquals(
      "ALWAYS POSSIBLE",
      context.getString(R.string.brand_owner_always_possible),
    )
    assertTrue(context.getString(R.string.header_subtitle).contains("ALWAYS POSSIBLE"))
    assertTrue(context.getString(R.string.about_always_possible_title).contains("Powered by ALWAYS POSSIBLE"))

    // Security sanitizer verifies HTTPS-only external URLs, blocks cleartext/loopback/path traversal, and redacts keys
    assertTrue(
      com.manas.livingpet.security.SecuritySanitizer.isSafeExternalHttpsUrl(
        CactusModelManager.DEFAULT_MODEL_URL,
      ),
    )
    assertFalse(
      com.manas.livingpet.security.SecuritySanitizer.isSafeExternalHttpsUrl(
        "http://huggingface.co/model.cact",
      ),
    )
    assertFalse(
      com.manas.livingpet.security.SecuritySanitizer.isSafeExternalHttpsUrl(
        "https://127.0.0.1/secret",
      ),
    )
    assertFalse(
      com.manas.livingpet.security.SecuritySanitizer.isSafeExternalHttpsUrl(
        "https://192.168.1.10/asset",
      ),
    )

    val vaultDir = java.io.File(context.noBackupFilesDir, "pet_store").apply { mkdirs() }
    assertTrue(com.manas.livingpet.security.SecuritySanitizer.resolveSafeChild(vaultDir, "../evil.riv") == null)
    assertTrue(com.manas.livingpet.security.SecuritySanitizer.resolveSafeChild(vaultDir, "ok_pet.riv") != null)

    val strippedHeader =
      com.manas.livingpet.security.SecuritySanitizer.sanitizeSingleLineHeaderValue("key_123\r\nEvil: 1")
    assertFalse(strippedHeader.contains("\r") || strippedHeader.contains("\n"))

    val fakeKey = "AIza" + "SampleSecretValue12345"
    val redacted = com.manas.livingpet.security.SecuritySanitizer.redactSecrets("Auth error x-goog-api-key: $fakeKey")
    assertFalse(redacted.contains(fakeKey))

    val report = com.manas.livingpet.security.IntegritySelfCheck.run(context)
    assertTrue(report.summary, report.passed)
    assertEquals(5, report.checks.size)
    assertEquals("ALWAYS POSSIBLE", report.brandOwner)
    assertEquals("Powered by ALWAYS POSSIBLE", report.poweredBy)
  }

  @Test
  fun `in-app logcat manager parses levels, filters errors, persists last_errors log, and redacts secrets`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = com.manas.livingpet.diagnostics.AppLogcatManager.getInstance(context)
    manager.clearLogs(alsoClearPersistedErrors = true)

    assertEquals("Errors", context.getString(R.string.logcat_filter_errors))
    assertEquals("Warn+", context.getString(R.string.logcat_filter_warn))
    assertEquals("All", context.getString(R.string.logcat_filter_all))
    assertEquals("Copy Logs", context.getString(R.string.btn_logcat_copy))
    assertEquals("Clear Logs", context.getString(R.string.btn_logcat_clear))

    // Parse standard `logcat -v time` lines cleanly across levels and redact secrets
    val fakeKey = "gsk_" + "secretApiTokenTestValue99"
    val parsedErr =
      com.manas.livingpet.diagnostics.AppLogcatManager.parseLogcatLine(
        "12-07 05:55:46.123 E/AiNeonGen(12345): HTTPS POST failed key=$fakeKey",
      )
    assertTrue(parsedErr != null)
    assertEquals(com.manas.livingpet.diagnostics.LogLevel.ERROR, parsedErr!!.level)
    assertEquals("AiNeonGen", parsedErr.tag)
    assertFalse(parsedErr.message.contains(fakeKey))

    val parsedWarn =
      com.manas.livingpet.diagnostics.AppLogcatManager.parseLogcatLine(
        "12-07 05:55:47.001 W/CactusDaemon(12345): LOCAL FALLBACK engaged",
      )
    assertEquals(com.manas.livingpet.diagnostics.LogLevel.WARN, parsedWarn?.level)

    val parsedInfo =
      com.manas.livingpet.diagnostics.AppLogcatManager.parseLogcatLine(
        "12-07 05:55:48.002 I/PetCoordinator(12345): Widget synced cleanly",
      )
    assertEquals(com.manas.livingpet.diagnostics.LogLevel.INFO, parsedInfo?.level)

    // Record real entries via manager
    manager.recordLocalInfo("PetCoordinator", "Heartbeat nominal")
    manager.recordLocalWarn("CactusDaemon", "LOCAL FALLBACK: daemon offline")
    manager.recordLocalError(
      "AiNeonGen",
      "API JSON parse error with key=$fakeKey",
      IllegalStateException("Unexpected token"),
    )

    val allEntries = manager.entries.value
    assertEquals(3, allEntries.size)
    assertTrue(manager.errorLogFile.exists())
    val persistedText = manager.errorLogFile.readText()
    assertTrue(persistedText.contains("AiNeonGen"))
    assertTrue(persistedText.contains("IllegalStateException"))
    assertFalse(persistedText.contains(fakeKey))

    // Verify filter modes and tag/message search
    val errorsOnly =
      com.manas.livingpet.diagnostics.AppLogcatManager.filterEntries(
        allEntries,
        com.manas.livingpet.diagnostics.LogFilterMode.ERRORS_ONLY,
        "",
      )
    assertEquals(1, errorsOnly.size)
    assertEquals("AiNeonGen", errorsOnly[0].tag)

    val warnPlus =
      com.manas.livingpet.diagnostics.AppLogcatManager.filterEntries(
        allEntries,
        com.manas.livingpet.diagnostics.LogFilterMode.WARN_PLUS,
        "",
      )
    assertEquals(2, warnPlus.size)

    val searchFiltered =
      com.manas.livingpet.diagnostics.AppLogcatManager.filterEntries(
        allEntries,
        com.manas.livingpet.diagnostics.LogFilterMode.ALL,
        "fallback",
      )
    assertEquals(1, searchFiltered.size)
    assertEquals("CactusDaemon", searchFiltered[0].tag)

    // Verify pause/resume & clearLogs
    assertTrue(manager.togglePaused())
    assertTrue(manager.isPaused.value)
    manager.recordLocalInfo("IgnoredWhilePaused", "Should not appear while paused")
    assertEquals(3, manager.entries.value.size)

    assertFalse(manager.togglePaused())
    assertFalse(manager.isPaused.value)

    // Verify consecutive identical LOCAL FALLBACK records within 2s dedup window collapse to 1 entry
    manager.recordLocalError("CactusDaemon", "LOCAL FALLBACK: Tool call truncated even after concise retry")
    manager.recordLocalError("CactusDaemon", "LOCAL FALLBACK: Tool call truncated even after concise retry")
    manager.recordLocalError("CactusDaemon", "LOCAL FALLBACK: Distinct daemon error")
    assertEquals(
      1,
      manager.entries.value.count { it.message.contains("Tool call truncated even after concise retry") },
    )
    assertEquals(
      1,
      manager.entries.value.count { it.message.contains("Distinct daemon error") },
    )

    // Verify OxygenOS 16 framework noise tags are suppressed by default in Errors Only, yet visible in All
    val noisyLogs =
      listOf(
        "IJankManager",
        "SchedAssist",
        "OplusBracketLog",
        "OplusPredictiveBackController",
        "UAH_CLIENT",
      ).map { noisyTag ->
        com.manas.livingpet.diagnostics.AppLogcatManager.parseLogcatLine(
          "12-09 10:15:00.000 E/$noisyTag(9999): vendor noise",
        )!!
      }
    val realError =
      com.manas.livingpet.diagnostics.AppLogcatManager.parseLogcatLine(
        "12-09 10:15:00.100 E/CactusDaemon(9999): Port 18088 bind failure",
      )!!
    val mixedEntries = noisyLogs + realError
    val filteredMixedErrors =
      com.manas.livingpet.diagnostics.AppLogcatManager.filterEntries(
        mixedEntries,
        com.manas.livingpet.diagnostics.LogFilterMode.ERRORS_ONLY,
        "",
      )
    assertEquals(1, filteredMixedErrors.size)
    assertEquals("CactusDaemon", filteredMixedErrors[0].tag)
    val unfilteredMixedErrors =
      com.manas.livingpet.diagnostics.AppLogcatManager.filterEntries(
        mixedEntries,
        com.manas.livingpet.diagnostics.LogFilterMode.ERRORS_ONLY,
        "",
        suppressFrameworkNoise = false,
      )
    assertEquals(6, unfilteredMixedErrors.size)
    val allMixed =
      com.manas.livingpet.diagnostics.AppLogcatManager.filterEntries(
        mixedEntries,
        com.manas.livingpet.diagnostics.LogFilterMode.ALL,
        "",
      )
    assertEquals(6, allMixed.size)

    manager.clearLogs(alsoClearPersistedErrors = true)
    assertTrue(manager.entries.value.isEmpty())
    assertEquals("", manager.errorLogFile.readText())
  }

  @Test
  fun `520plus prebuilt themes, cute arc reactor featured #1, lazy LRU cache, and 30 archetypes render cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PetStoreManager.getInstance(context)
    val state = HomeostasisEngine.getInstance(context).state.value

    val widgetPets = store.widgetPets.value
    assertTrue("Expected 570+ Visit Theme Store items, got ${widgetPets.size}", widgetPets.size >= 570)
    assertEquals(PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID, widgetPets.first().id)

    // Verify category quotas including dedicated Iron Man Armory pack (25+ suits + 25+ gadgets)
    val ironManArmoryItems =
      widgetPets.filter { it.neonSpec?.category == com.manas.livingpet.core.ThemeCategory.IRON_MAN_ARMORY.name }
    val ironManSuitCount = ironManArmoryItems.count { it.id.startsWith("ironman_suit_") }
    val ironManGadgetCount = ironManArmoryItems.count { it.id.startsWith("ironman_gadget_") }
    assertTrue("IronManSuits=$ironManSuitCount < 25", ironManSuitCount >= 25)
    assertTrue("IronManGadgets=$ironManGadgetCount < 25", ironManGadgetCount >= 25)
    assertTrue("IronManArmory=${ironManArmoryItems.size} < 50", ironManArmoryItems.size >= 50)

    val cuteAnimalsCount =
      widgetPets.count {
        val cat = it.neonSpec?.category
        cat == com.manas.livingpet.core.ThemeCategory.CUTE_ATTITUDE.name ||
          cat == com.manas.livingpet.core.ThemeCategory.ANIMALS.name
      }
    val marvelCount =
      widgetPets.count { it.neonSpec?.category == com.manas.livingpet.core.ThemeCategory.MARVEL_VERSE.name }
    val wizardingCount =
      widgetPets.count { it.neonSpec?.category == com.manas.livingpet.core.ThemeCategory.WIZARDING.name }
    val sciFiCount =
      widgetPets.count { it.neonSpec?.category == com.manas.livingpet.core.ThemeCategory.SCI_FI.name }
    val mythicCount =
      widgetPets.count { it.neonSpec?.category == com.manas.livingpet.core.ThemeCategory.MYTHIC.name }

    assertTrue("Cute/Animals=$cuteAnimalsCount < 220", cuteAnimalsCount >= 220)
    assertTrue("Marvel=$marvelCount < 100", marvelCount >= 100)
    assertTrue("Wizarding=$wizardingCount < 70", wizardingCount >= 70)
    assertTrue("SciFi=$sciFiCount < 80", sciFiCount >= 80)
    assertTrue("Mythic=$mythicCount < 50", mythicCount >= 50)

    // Startup must NOT pre-write 520 x 48 PNGs on disk lazily
    val bankedDirsCount = store.frameBankDir.list()?.size ?: 0
    assertTrue("Lazy bank pre-population created too many dirs on startup: $bankedDirsCount", bankedDirsCount < 25)

    // Preserve all canonical IDs alongside Cute Arc Reactor
    val expectedCanonical =
      listOf(
        PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
        PetStoreManager.BUILT_IN_PET_ID,
        PetStoreManager.BUILT_IN_CYBER_FOX_ID,
        PetStoreManager.BUILT_IN_PULSE_BOT_ID,
        PetStoreManager.BUILT_IN_CORE_ORB_ID,
        PetStoreManager.BUILTIN_VENOM_VIPER_ID,
        PetStoreManager.BUILTIN_SOLAR_COBRA_ID,
        PetStoreManager.BUILTIN_INFERNO_DRAGON_ID,
        PetStoreManager.BUILTIN_PHOENIX_BLAZE_ID,
        PetStoreManager.MARVEL_ARC_REACTOR_ID,
        PetStoreManager.MARVEL_NEON_SPIDER_ID,
        PetStoreManager.MARVEL_INFINITY_CORE_ID,
      )
    expectedCanonical.forEach { id ->
      assertTrue("Missing built-in theme $id", widgetPets.any { it.id == id })
    }

    // Verify all 46 NeonArchetype enum values render 6 valid 144x144 ARGB_8888 frames under Binder budget
    assertEquals(46, com.manas.livingpet.core.NeonArchetype.entries.size)
    com.manas.livingpet.core.NeonArchetype.entries.forEach { archetype ->
      val spec =
        com.manas.livingpet.core.NeonPetSpec(
          name = archetype.name,
          archetype = archetype.name,
          primaryHex = "#FF1E2D",
          accentHex = "#FFD147",
          glowHex = "#00F0FF",
          personality = "BOSS",
          visualSeed = archetype.ordinal + 1,
        )
      val frames =
        com.manas.livingpet.brain.AiNeonPetGenerator.renderNeonSpecFrames(
          spec = spec,
          state = state,
          reaction = PetReactionEffect.NONE,
          frameCount = 6,
          sizePx = 144,
          transparentBackdrop = false,
        )
      assertEquals(6, frames.size)
      var totalBytes = 0
      frames.forEach { bmp ->
        assertEquals(144, bmp.width)
        assertEquals(144, bmp.height)
        assertEquals(Bitmap.Config.ARGB_8888, bmp.config)
        totalBytes += bmp.allocationByteCount
        bmp.recycle()
      }
      assertTrue("Binder payload $totalBytes exceeded 550KB for ${archetype.name}", totalBytes < 550_000)

      // Also verify transparent full-bleed contrast renders cleanly with transparent corners at 192px & 256px
      if (archetype.ordinal >= 31) {
        val hdFrames =
          com.manas.livingpet.brain.AiNeonPetGenerator.renderNeonSpecFrames(
            spec = spec,
            state = state,
            reaction = PetReactionEffect.HEAD_PAT,
            frameCount = 6,
            sizePx = 192,
            transparentBackdrop = true,
            transparentFullBleed = true,
          )
        assertEquals(6, hdFrames.size)
        assertEquals(0, android.graphics.Color.alpha(hdFrames[0].getPixel(0, 0)))
        assertEquals(0, android.graphics.Color.alpha(hdFrames[0].getPixel(191, 191)))
        hdFrames.forEach { it.recycle() }
      }
    }

    // Verify Cute Arc Reactor & Iron Man Armory items render via WidgetPetRenderer & LRU cache
    val cuteArcPet = widgetPets.first { it.id == PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID }
    val cachedThumb = WidgetPetRenderer.getOrRenderStoreThumbnail(cuteArcPet, state, transparentBackdrop = false)
    assertTrue(cachedThumb != null && cachedThumb.width == 144)
    assertTrue(WidgetPetRenderer.getCachedStoreThumbnail(cuteArcPet.id, state.currentAction, false) === cachedThumb)

    listOf(
      PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
      PetStoreManager.MARVEL_INFINITY_CORE_ID,
      PetStoreManager.BUILTIN_SOLAR_COBRA_ID,
      PetStoreManager.BUILTIN_PHOENIX_BLAZE_ID,
      "ironman_suit_mk85",
      "ironman_suit_mk44",
      "ironman_gadget_edith",
      "ironman_gadget_jarvis",
      "ironman_gadget_nano_gauntlet",
    ).forEach { targetId ->
      store.selectWidgetPet(targetId)
      val frames = WidgetPetRenderer.renderFramesForContext(context, state, PetReactionEffect.NONE, 144)
      assertEquals(6, frames.size)
      assertEquals(144, frames[0].width)
      frames.forEach { it.recycle() }
    }
    store.selectWidgetPet(PetStoreManager.BUILT_IN_PET_ID)

    // Verify deterministic prompt mapping recognizes Iron Man Armory items, Marvel items & animals
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.HULKBUSTER_SUIT.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Hulkbuster").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.EDITH_GLASSES.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("E.D.I.T.H. glasses").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.JARVIS_CORE.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("J.A.R.V.I.S. core").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.REPULSOR_PALM.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Repulsor palm").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.ARC_REACTOR.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Arc Reactor").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.SHIELD.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Vibranium Shield").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.HAMMER.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Mjolnir").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.SNAKE.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Solar Cobra").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.JELLYFISH.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Neon Jellyfish").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.FROG.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("frog").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.FROG.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("🐸 neon toad").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.CUBE.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("box").archetype,
    )
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.CUBE.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("📦 cube").archetype,
    )
    val frogParsedFromAi =
      com.manas.livingpet.brain.AiNeonPetGenerator.parseNeonPetSpecJson(
        """{"name":"Ribbit","archetype":"FROG","primaryHex":"#00FFA3","accentHex":"#00E5FF","glowHex":"#00FFA3","eyeStyle":"CUTE_KAWAII","earOrCrownStyle":"NEON_CREST","motionStyle":"ENERGETIC_BOUNCE","emotionLines":{"IDLE":"Ribbit!"}}""",
        "frog",
      )
    assertEquals(com.manas.livingpet.core.NeonArchetype.FROG.name, frogParsedFromAi?.archetype)
    val boxParsedFromAi =
      com.manas.livingpet.brain.AiNeonPetGenerator.parseNeonPetSpecJson(
        """{"name":"Neon Box","archetype":"BOX","primaryHex":"#00F0FF","accentHex":"#7C4DFF","glowHex":"#00E5FF","eyeStyle":"CYBER_OVAL","earOrCrownStyle":"NEON_CREST","motionStyle":"PULSE_ORBIT","emotionLines":{"IDLE":"Box synced!"}}""",
        "box",
      )
    assertEquals(com.manas.livingpet.core.NeonArchetype.CUBE.name, boxParsedFromAi?.archetype)
  }

  @Test
  fun `environment monitor service handles dataSync foreground quota exhaustion without crashing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.manas.livingpet.sensors.EnvironmentMonitorService.clearQuotaCooldownForTest(context)
    val logManager = com.manas.livingpet.diagnostics.AppLogcatManager.getInstance(context)
    logManager.clearLogs(alsoClearPersistedErrors = true)

    assertFalse(com.manas.livingpet.sensors.EnvironmentMonitorService.isQuotaCooldownActive())
    assertFalse(com.manas.livingpet.sensors.EnvironmentMonitorService.isFallbackCollectorActive())

    com.manas.livingpet.sensors.EnvironmentMonitorService.handleForegroundStartFailure(
      context = context,
      err = IllegalStateException("Time limit already exhausted for foreground service type dataSync"),
      source = "startForegroundService(TEST)",
      triggerImmediatePoll = false,
    )

    assertTrue(com.manas.livingpet.sensors.EnvironmentMonitorService.isQuotaCooldownActive())
    assertTrue(com.manas.livingpet.sensors.EnvironmentMonitorService.foregroundQuotaLimited.value)
    assertTrue(com.manas.livingpet.sensors.EnvironmentMonitorService.isFallbackCollectorActive())
    assertTrue(com.manas.livingpet.sensors.EnvironmentMonitorService.isRunning.value)
    assertTrue(logManager.entries.value.any { it.tag == "EnvMonitorSvc" && it.message.contains("dataSync") })
    val prefs = context.getSharedPreferences("living_pet_prefs", Context.MODE_PRIVATE)
    assertTrue(prefs.getLong("fgs_datasync_quota_until_ms", 0L) > System.currentTimeMillis())

    com.manas.livingpet.sensors.EnvironmentMonitorService.clearQuotaCooldownForTest(context)
    assertFalse(com.manas.livingpet.sensors.EnvironmentMonitorService.isFallbackCollectorActive())
    assertFalse(com.manas.livingpet.sensors.EnvironmentMonitorService.foregroundQuotaLimited.value)
  }

  @Test
  fun `dual 3x2 habitat and 2x2 transparent full-bleed widgets render high-contrast frames and tap-react cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. Verify both widget labels & side-by-side pin strings
    assertEquals("Living Pet Habitat (3x2)", context.getString(R.string.widget_name))
    assertEquals("Living Pet Transparent (2x2)", context.getString(R.string.widget_transparent_name))
    assertEquals("Pin 3x2 Habitat", context.getString(R.string.btn_pin_widget_habitat))
    assertEquals("Pin 2x2 Transparent", context.getString(R.string.btn_pin_widget_transparent))

    // 2. Verify both receivers are registered in PackageManager manifest
    val receivers =
      context.packageManager.getPackageInfo(
        context.packageName,
        android.content.pm.PackageManager.GET_RECEIVERS,
      ).receivers ?: emptyArray()
    assertTrue(receivers.any { it.name == com.manas.livingpet.widget.PetWidgetProvider::class.java.name && it.exported })
    assertTrue(receivers.any { it.name == com.manas.livingpet.widget.TransparentPetWidgetProvider::class.java.name && it.exported })

    // 3. Verify 2x2 transparent layout structure: transparent root, 6-frame 220ms ViewFlipper, 2 mini buttons, zero telemetry text
    val inflated =
      android.view.LayoutInflater.from(context).inflate(R.layout.widget_living_pet_transparent, null)
        as android.widget.FrameLayout
    assertEquals(0, inflated.paddingLeft)
    assertEquals(0, inflated.paddingTop)
    assertEquals(0, inflated.paddingRight)
    assertEquals(0, inflated.paddingBottom)
    val bg = inflated.background
    assertTrue(bg is android.graphics.drawable.ColorDrawable && bg.color == android.graphics.Color.TRANSPARENT)

    val flipper = inflated.findViewById<android.widget.ViewFlipper>(R.id.transparent_pet_flipper)
    assertEquals(6, flipper.childCount)
    assertEquals(220, flipper.flipInterval)

    val pulseBtn = inflated.findViewById<android.widget.TextView>(R.id.transparent_btn_pulse)
    val refreshBtn = inflated.findViewById<android.widget.TextView>(R.id.transparent_btn_refresh)
    assertEquals("⚡", pulseBtn.text.toString())
    assertEquals("↻", refreshBtn.text.toString())
    assertTrue(inflated.findViewById<android.view.View>(R.id.widget_mood_badge) == null)
    assertTrue(inflated.findViewById<android.view.View>(R.id.widget_status_line) == null)

    // 4. Verify RemoteViews & Broadcast PendingIntents never point to MainActivity
    val state = HomeostasisEngine.getInstance(context).state.value
    val transparentFrames =
      WidgetPetRenderer.renderFramesForContext(
        context = context,
        state = state,
        reaction = PetReactionEffect.NONE,
        sizePx = 144,
        transparentFullBleed = true,
      )
    assertEquals(6, transparentFrames.size)
    var payloadBytes = 0
    transparentFrames.forEach { bmp ->
      assertEquals(144, bmp.width)
      assertEquals(144, bmp.height)
      assertEquals(Bitmap.Config.ARGB_8888, bmp.config)
      // Corners remain strictly transparent (no background card or circular plate)
      assertEquals(0, android.graphics.Color.alpha(bmp.getPixel(0, 0)))
      assertEquals(0, android.graphics.Color.alpha(bmp.getPixel(143, 143)))
      payloadBytes += bmp.allocationByteCount
    }
    assertTrue("2x2 Binder payload $payloadBytes exceeded 550KB", payloadBytes < 550_000)

    // Verify full-bleed high-contrast rendering also renders cleanly for Cute Arc Reactor and Frog
    val store = PetStoreManager.getInstance(context)
    store.selectWidgetPet(PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID)
    val arcTransparent =
      WidgetPetRenderer.renderFramesForContext(context, state, PetReactionEffect.NONE, 144, transparentFullBleed = true)
    assertEquals(6, arcTransparent.size)
    assertEquals(0, android.graphics.Color.alpha(arcTransparent[0].getPixel(0, 0)))
    arcTransparent.forEach { it.recycle() }
    store.selectWidgetPet(PetStoreManager.BUILT_IN_PET_ID)

    val rv =
      com.manas.livingpet.widget.TransparentPetWidgetProvider.buildRemoteViews(
        context = context,
        frames = transparentFrames,
      )
    assertEquals(R.layout.widget_living_pet_transparent, rv.layoutId)
    transparentFrames.forEach { it.recycle() }

    // 5. Verify tap-to-react interactive cycle across reactive emotions + unified sync helper
    val coordinator = PetCoordinator.getInstance(context)
    val seenActions = mutableSetOf<PetAction>()
    val seenReactions = mutableSetOf<PetReactionEffect>()
    repeat(6) {
      val (nextState, nextReaction) = coordinator.onTransparentWidgetTap()
      seenActions.add(nextState.currentAction)
      seenReactions.add(nextReaction)
    }
    assertTrue(seenActions.contains(PetAction.HAPPY))
    assertTrue(seenActions.contains(PetAction.PLAY))
    assertTrue(seenActions.contains(PetAction.EAT))
    assertTrue(seenActions.contains(PetAction.CURIOUS))
    assertTrue(seenActions.contains(PetAction.GLARE))
    assertTrue(seenReactions.contains(PetReactionEffect.HEAD_PAT))
    assertTrue(seenReactions.contains(PetReactionEffect.BODY_POKE))
    assertTrue(seenReactions.contains(PetReactionEffect.FEED))

    com.manas.livingpet.widget.WidgetSyncHelper.updateAllWidgets(context)
  }

  @Test
  fun `triple widget providers, hd fileprovider rendering, and per-widget isolation behave accurately`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. Verify all 3 widget names, 3 pin labels, XML info resources, and FileProvider manifest registration
    assertEquals("Living Pet Habitat (3x2)", context.getString(R.string.widget_name))
    assertEquals("Living Pet Transparent (2x2)", context.getString(R.string.widget_transparent_name))
    assertEquals("Living Pet Transparent (3x3)", context.getString(R.string.widget_transparent_3x3_name))
    assertEquals("Pin 3x2 Habitat", context.getString(R.string.btn_pin_widget_habitat))
    assertEquals("Pin 2x2 Transparent", context.getString(R.string.btn_pin_widget_transparent))
    assertEquals("Pin 3x3 Transparent", context.getString(R.string.btn_pin_widget_transparent_3x3))

    org.junit.Assert.assertNotNull(context.resources.getXml(R.xml.pet_widget_info))
    org.junit.Assert.assertNotNull(context.resources.getXml(R.xml.pet_widget_transparent_2x2_info))
    org.junit.Assert.assertNotNull(context.resources.getXml(R.xml.pet_widget_transparent_3x3_info))
    org.junit.Assert.assertNotNull(context.resources.getXml(R.xml.file_paths))

    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        android.content.pm.PackageManager.GET_RECEIVERS or android.content.pm.PackageManager.GET_PROVIDERS,
      )
    val receivers = pkgInfo.receivers ?: emptyArray()
    assertTrue(receivers.any { it.name == com.manas.livingpet.widget.PetWidgetProvider::class.java.name && it.exported })
    assertTrue(receivers.any { it.name == com.manas.livingpet.widget.TransparentPetWidgetProvider::class.java.name && it.exported })
    assertTrue(receivers.any { it.name == com.manas.livingpet.widget.TransparentPetLargeWidgetProvider::class.java.name && it.exported })

    val providers = pkgInfo.providers ?: emptyArray()
    assertTrue(
      providers.any {
        it.name == androidx.core.content.FileProvider::class.java.name &&
          it.authority == com.manas.livingpet.widget.WidgetFrameUriHelper.authorityFor(context) &&
          !it.exported &&
          it.grantUriPermissions
      },
    )

    // 2. Verify HD rendering dimensions: 192x192 (2x2 transparent), 256x256 (3x3 transparent), 144x144 (classic cap)
    val state = HomeostasisEngine.getInstance(context).state.value
    val frames192 =
      WidgetPetRenderer.renderFramesForContext(
        context = context,
        state = state,
        reaction = PetReactionEffect.NONE,
        sizePx = com.manas.livingpet.widget.WidgetKind.TRANSPARENT_2X2.targetSizePx,
        transparentFullBleed = true,
      )
    assertEquals(6, frames192.size)
    assertEquals(192, frames192[0].width)
    assertEquals(192, frames192[0].height)
    assertEquals(0, android.graphics.Color.alpha(frames192[0].getPixel(0, 0)))

    val frames256 =
      WidgetPetRenderer.renderFramesForContext(
        context = context,
        state = state,
        reaction = PetReactionEffect.HEAD_PAT,
        sizePx = com.manas.livingpet.widget.WidgetKind.TRANSPARENT_3X3.targetSizePx,
        transparentFullBleed = true,
        overridePetId = PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
      )
    assertEquals(6, frames256.size)
    assertEquals(256, frames256[0].width)
    assertEquals(256, frames256[0].height)
    assertEquals(0, android.graphics.Color.alpha(frames256[0].getPixel(0, 0)))

    val classicCapped =
      WidgetPetRenderer.renderFramesForContext(
        context = context,
        state = state,
        reaction = PetReactionEffect.NONE,
        sizePx = 256,
        transparentFullBleed = false,
      )
    assertEquals(144, classicCapped[0].width)
    classicCapped.forEach { it.recycle() }

    // 3. Verify FileProvider URI writing, stale PNG pruning, RemoteViews URI binding, and 144px Binder fallback
    val uris3x3 =
      com.manas.livingpet.widget.WidgetFrameUriHelper.writeFramesAndGrantUris(
        context = context,
        appWidgetId = 64,
        petId = PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
        emotionTag = "HAPPY_HEAD_PAT",
        frames = frames256,
      )
    assertEquals(6, uris3x3.size)
    uris3x3.forEach { uri ->
      assertEquals("content", uri.scheme)
      assertEquals(com.manas.livingpet.widget.WidgetFrameUriHelper.authorityFor(context), uri.authority)
    }
    val dir64 = com.manas.livingpet.widget.WidgetFrameUriHelper.widgetDirFor(context, 64)
    assertEquals(6, dir64.listFiles()?.size)

    // Writing a new emotion prunes old PNG files so cache stays clean at 6 PNGs
    val uris3x3Next =
      com.manas.livingpet.widget.WidgetFrameUriHelper.writeFramesAndGrantUris(
        context = context,
        appWidgetId = 64,
        petId = PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
        emotionTag = "EAT_FEED",
        frames = frames256,
      )
    assertEquals(6, uris3x3Next.size)
    assertEquals(6, dir64.listFiles()?.size)
    assertTrue(dir64.listFiles()?.all { it.name.contains("EAT_FEED_256x256") } == true)

    val downscaled = com.manas.livingpet.widget.WidgetFrameUriHelper.downscaleForBinderFallback(frames256, 144)
    assertEquals(6, downscaled.size)
    assertEquals(144, downscaled[0].width)
    assertEquals(144, downscaled[0].height)
    downscaled.forEach { it.recycle() }

    val largeRv =
      com.manas.livingpet.widget.TransparentPetLargeWidgetProvider.buildRemoteViews(
        context = context,
        frames = frames256,
        appWidgetId = 64,
        petId = PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
        emotionTag = "IDLE_NONE",
        useFileProviderUris = true,
      )
    assertEquals(R.layout.widget_living_pet_transparent, largeRv.layoutId)
    frames192.forEach { it.recycle() }
    frames256.forEach { it.recycle() }

    // 4. Verify per-widget independence & isolated PendingIntents in WidgetInstanceStore
    val instanceStore = com.manas.livingpet.widget.WidgetInstanceStore.getInstance(context)
    val w57 = instanceStore.ensureInstance(57, com.manas.livingpet.widget.WidgetKind.HABITAT_3X2)
    val w61 = instanceStore.ensureInstance(61, com.manas.livingpet.widget.WidgetKind.TRANSPARENT_2X2)
    val w64 = instanceStore.ensureInstance(64, com.manas.livingpet.widget.WidgetKind.TRANSPARENT_3X3)
    assertEquals("3x2 #57", w57.pillLabel())
    assertEquals("2x2 #61", w61.pillLabel())
    assertEquals("3x3 #64", w64.pillLabel())

    instanceStore.assignPetToWidget(57, PetStoreManager.BUILT_IN_CYBER_FOX_ID)
    instanceStore.assignPetToWidget(61, PetStoreManager.BUILT_IN_PET_ID)
    instanceStore.assignPetToWidget(64, PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID)

    assertEquals(PetStoreManager.BUILT_IN_CYBER_FOX_ID, instanceStore.getInstanceState(57)?.petId)
    assertEquals(PetStoreManager.BUILT_IN_PET_ID, instanceStore.getInstanceState(61)?.petId)
    assertEquals(PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID, instanceStore.getInstanceState(64)?.petId)

    // Tapping 2x2 #61 changes only 2x2 #61 emotion/reaction without altering 3x3 #64
    val afterTap61 = instanceStore.advanceTransparentTap(61, com.manas.livingpet.widget.WidgetKind.TRANSPARENT_2X2)
    assertEquals(1, afterTap61.tapCycleIndex)
    assertEquals(PetAction.HAPPY.name, afterTap61.emotion)
    assertEquals(0, instanceStore.getInstanceState(64)?.tapCycleIndex)
    assertEquals(PetAction.IDLE.name, instanceStore.getInstanceState(64)?.emotion)

    // Distinct PendingIntents across 2x2 and 3x3 widget IDs & never equal
    val pi61 =
      com.manas.livingpet.widget.TransparentPetWidgetProvider.buildActionPendingIntent(
        context = context,
        actionName = com.manas.livingpet.widget.TransparentWidgetSupport.ACTION_WIDGET_PET_TAP,
        requestCode = 61 * 10 + 1,
        appWidgetId = 61,
        providerClass = com.manas.livingpet.widget.TransparentPetWidgetProvider::class.java,
      )
    val pi64 =
      com.manas.livingpet.widget.TransparentPetWidgetProvider.buildActionPendingIntent(
        context = context,
        actionName = com.manas.livingpet.widget.TransparentWidgetSupport.ACTION_WIDGET_PET_TAP,
        requestCode = 64 * 10 + 1,
        appWidgetId = 64,
        providerClass = com.manas.livingpet.widget.TransparentPetLargeWidgetProvider::class.java,
      )
    assertFalse(pi61 == pi64)

    // Target selection + deletion cleanup
    instanceStore.selectTargetWidget(64)
    assertEquals(64, instanceStore.selectedTargetWidgetId.value)
    instanceStore.onDeleted(context, intArrayOf(64, 61, 57))
    assertEquals(null, instanceStore.selectedTargetWidgetId.value)
    assertEquals(null, instanceStore.getInstanceState(64))
    assertFalse(dir64.exists())
  }

  @Test
  fun `full ecosystem state bus cycles reactions, preserves active window during telemetry updates, and auto-reverts at 10s`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bus = com.manas.livingpet.core.GlobalPetStateBus.getInstance(context)
    val coordinator = PetCoordinator.getInstance(context)
    bus.forceClearReaction()

    // 1. Seed initial telemetry
    val t0 = System.currentTimeMillis()
    bus.updateTelemetry(
      telemetryEmotion = PetAction.IDLE.name,
      batteryPct = 81,
      tempC = 33.4f,
      isCharging = false,
      chargeWatts = 0f,
      statusLine = "Steady telemetry idle.",
      nowMs = t0,
    )
    assertEquals(PetAction.IDLE.name, bus.state.value.effectiveEmotion(t0))

    // 2. Cycle through all 6 interactive tap reaction presets and verify 10-second expiry window
    val cycledEmotions = mutableListOf<String>()
    repeat(6) { idx ->
      val (nextState, preset) = bus.cycleInteractiveReaction(nowMs = t0 + idx * 100L)
      cycledEmotions.add(preset.reactionEmotion)
      assertEquals(t0 + idx * 100L + 10_000L, nextState.reactionExpiresAtMs)
      assertTrue(nextState.isReactionActive(t0 + idx * 100L + 1L))
      assertEquals(preset.reactionEmotion, nextState.effectiveEmotion(t0 + idx * 100L + 1L))
    }
    assertEquals(
      listOf("HAPPY", "EXCITED", "PLAYFUL", "LOVE", "ATTITUDE", "SURPRISED"),
      cycledEmotions,
    )

    // 3. Rapid tap at t0 + 5_000 extends expiry to t0 + 15_000 (resettable 10s timer)
    val extendedSync =
      com.manas.livingpet.widget.WidgetSyncHelper.triggerGlobalReaction(
        context = context,
        reactionEmotion = "LOVE",
        effect = PetReactionEffect.HEAD_PAT,
        statusLine = "Love resonance boosted!",
        durationMs = com.manas.livingpet.widget.WidgetSyncHelper.REACTION_DURATION_MS,
        nowMs = t0 + 5_000L,
      )
    assertEquals(t0 + 15_000L, extendedSync.reactionExpiresAtMs)
    assertEquals(PetAction.HAPPY, coordinator.petState.value.currentAction)
    assertEquals(PetReactionEffect.HEAD_PAT, coordinator.activeReaction.value)
    assertFalse(bus.clearReactionIfExpired(t0 + 10_000L))
    assertEquals("LOVE", bus.state.value.effectiveEmotion(t0 + 10_000L))

    // 4. Incoming telemetry while 10s tap reaction is active updates vitals/telemetryEmotion without overriding LOVE
    val midTelemetry =
      bus.updateTelemetry(
        telemetryEmotion = PetAction.PANT.name,
        batteryPct = 42,
        tempC = 43.2f,
        isCharging = false,
        chargeWatts = 0f,
        statusLine = "Thermal pant active at 43.2C",
        nowMs = t0 + 8_000L,
      )
    assertEquals(42, midTelemetry.batteryPct)
    assertEquals(43.2f, midTelemetry.tempC, 0.01f)
    assertEquals(PetAction.PANT.name, midTelemetry.telemetryEmotion)
    assertEquals("LOVE", midTelemetry.effectiveEmotion(t0 + 8_000L))
    assertEquals(PetReactionEffect.HEAD_PAT, midTelemetry.effectiveReactionEffect(t0 + 8_000L))

    // 5. At expiry (t0 + 15_000), handleRevertBroadcast clears tap reaction and restores PANT telemetry across ecosystem
    val didRevert = com.manas.livingpet.widget.WidgetSyncHelper.handleRevertBroadcast(context, nowMs = t0 + 15_000L)
    assertTrue(didRevert)
    val revertedState = bus.state.value
    assertEquals(null, revertedState.activeReactionEmotion)
    assertEquals(PetAction.PANT.name, revertedState.effectiveEmotion(t0 + 15_000L))
    assertEquals("Thermal pant active at 43.2C", revertedState.effectiveStatusLine(t0 + 15_000L))
    assertEquals(PetReactionEffect.NONE, revertedState.effectiveReactionEffect(t0 + 15_000L))
    assertEquals(PetAction.PANT, coordinator.petState.value.currentAction)
    assertEquals("Thermal pant active at 43.2C", coordinator.petState.value.statusLine)
    assertEquals(PetReactionEffect.NONE, coordinator.activeReaction.value)

    // Subsequent revert call when already expired returns false
    assertFalse(com.manas.livingpet.widget.WidgetSyncHelper.handleRevertBroadcast(context, nowMs = t0 + 16_000L))
    com.manas.livingpet.widget.WidgetSyncHelper.cancelPendingRevert(context)

    // 6. Verify manifest broadcast intent filters across all 3 widget receivers
    val requiredActions =
      listOf(
        com.manas.livingpet.widget.TransparentWidgetSupport.ACTION_WIDGET_PET_TAP,
        com.manas.livingpet.widget.TransparentWidgetSupport.ACTION_WIDGET_PULSE,
        com.manas.livingpet.widget.TransparentWidgetSupport.ACTION_WIDGET_REFRESH,
        com.manas.livingpet.widget.WidgetSyncHelper.ACTION_GLOBAL_REVERT_TELEMETRY,
      )
    val expectedReceivers =
      setOf(
        com.manas.livingpet.widget.PetWidgetProvider::class.java.name,
        com.manas.livingpet.widget.TransparentPetWidgetProvider::class.java.name,
        com.manas.livingpet.widget.TransparentPetLargeWidgetProvider::class.java.name,
      )
    requiredActions.forEach { action ->
      val resolved =
        context.packageManager.queryBroadcastReceivers(
          android.content.Intent(action).setPackage(context.packageName),
          0,
        ).map { it.activityInfo.name }.toSet()
      assertTrue("Missing receivers for $action: $resolved", resolved.containsAll(expectedReceivers))
    }

    // 7. Verify 0.415f boosted transparent scale keeps corners strictly transparent (alpha == 0) at 192px & 256px
    val sampleState = HomeostasisEngine.getInstance(context).state.value
    listOf(
      PetStoreManager.BUILT_IN_PET_ID,
      PetStoreManager.BUILT_IN_CYBER_FOX_ID,
      PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
    ).forEach { petId ->
      listOf(192, 256).forEach { px ->
        val frames =
          WidgetPetRenderer.renderFramesForContext(
            context = context,
            state = sampleState,
            reaction = PetReactionEffect.NONE,
            sizePx = px,
            transparentFullBleed = true,
            overridePetId = petId,
          )
        assertEquals(6, frames.size)
        assertEquals(px, frames[0].width)
        assertEquals(0, android.graphics.Color.alpha(frames[0].getPixel(0, 0)))
        assertEquals(0, android.graphics.Color.alpha(frames[0].getPixel(px - 1, px - 1)))
        frames.forEach { it.recycle() }
      }
    }
  }

  @Test
  fun `five widget ecosystem, 6x5 and 1x1-6x6 auto-resize dynamic fill (1B), compact auto-hide (2B), and multi-res cache (3B) work accurately`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. Verify strings, XML provider configs, and all 5 exported widget receivers + broadcast actions
    assertEquals("Living Pet Transparent (6x5)", context.getString(R.string.widget_transparent_6x5_name))
    assertEquals("Living Pet Auto-Resize (1x1–6x6)", context.getString(R.string.widget_transparent_6x6_auto_name))
    assertEquals("Pin 6x5 Transparent", context.getString(R.string.btn_pin_widget_transparent_6x5))
    assertEquals("Pin Auto 1x1–6x6", context.getString(R.string.btn_pin_widget_auto_resize))
    org.junit.Assert.assertNotNull(context.resources.getXml(R.xml.pet_widget_transparent_6x5_info))
    org.junit.Assert.assertNotNull(context.resources.getXml(R.xml.pet_widget_transparent_6x6_auto_info))

    val requiredActions =
      listOf(
        com.manas.livingpet.widget.TransparentWidgetSupport.ACTION_WIDGET_PET_TAP,
        com.manas.livingpet.widget.TransparentWidgetSupport.ACTION_WIDGET_PULSE,
        com.manas.livingpet.widget.TransparentWidgetSupport.ACTION_WIDGET_REFRESH,
        com.manas.livingpet.widget.WidgetSyncHelper.ACTION_GLOBAL_REVERT_TELEMETRY,
      )
    val all5Receivers =
      setOf(
        com.manas.livingpet.widget.PetWidgetProvider::class.java.name,
        com.manas.livingpet.widget.TransparentPetWidgetProvider::class.java.name,
        com.manas.livingpet.widget.TransparentPetLargeWidgetProvider::class.java.name,
        com.manas.livingpet.widget.TransparentPet6x5WidgetProvider::class.java.name,
        com.manas.livingpet.widget.TransparentPetAutoResizeWidgetProvider::class.java.name,
      )
    val pkgReceivers =
      context.packageManager.getPackageInfo(
        context.packageName,
        android.content.pm.PackageManager.GET_RECEIVERS,
      ).receivers ?: emptyArray()
    all5Receivers.forEach { cls ->
      assertTrue("Receiver missing or not exported: $cls", pkgReceivers.any { it.name == cls && it.exported })
    }
    requiredActions.forEach { action ->
      val resolved =
        context.packageManager.queryBroadcastReceivers(
          android.content.Intent(action).setPackage(context.packageName),
          0,
        ).map { it.activityInfo.name }.toSet()
      assertTrue("Missing broadcast receivers for $action: $resolved", resolved.containsAll(all5Receivers))
    }

    // 2. Spec 1B: Verify computeRenderTarget bucketing & Dynamic Bounding-Box Fill rectangular rendering
    assertEquals(192 to 192, WidgetPetRenderer.computeRenderTarget(70, 70)) // 1x1 <= 115dp
    assertEquals(256 to 128, WidgetPetRenderer.computeRenderTarget(160, 80)) // 2x1
    assertEquals(128 to 256, WidgetPetRenderer.computeRenderTarget(80, 160)) // 1x2
    assertEquals(384 to 384, WidgetPetRenderer.computeRenderTarget(240, 240)) // 3x3
    assertEquals(512 to 416, WidgetPetRenderer.computeRenderTarget(360, 300)) // 6x5
    assertEquals(512 to 512, WidgetPetRenderer.computeRenderTarget(360, 360)) // 6x6

    val state = HomeostasisEngine.getInstance(context).state.value
    val frames6x5 =
      WidgetPetRenderer.renderFramesForContext(
        context = context,
        state = state,
        reaction = PetReactionEffect.NONE,
        transparentFullBleed = true,
        overridePetId = "ironman_suit_mk85",
        widthPx = 512,
        heightPx = 416,
      )
    assertEquals(6, frames6x5.size)
    assertEquals(512, frames6x5[0].width)
    assertEquals(416, frames6x5[0].height)
    assertEquals(0, android.graphics.Color.alpha(frames6x5[0].getPixel(0, 0)))
    assertEquals(0, android.graphics.Color.alpha(frames6x5[0].getPixel(511, 415)))

    val frames1x2 =
      WidgetPetRenderer.renderFramesForContext(
        context = context,
        state = state,
        reaction = PetReactionEffect.HEAD_PAT,
        transparentFullBleed = true,
        overridePetId = PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID,
        widthPx = 128,
        heightPx = 256,
      )
    assertEquals(6, frames1x2.size)
    assertEquals(128, frames1x2[0].width)
    assertEquals(256, frames1x2[0].height)
    assertEquals(0, android.graphics.Color.alpha(frames1x2[0].getPixel(0, 0)))
    assertEquals(0, android.graphics.Color.alpha(frames1x2[0].getPixel(127, 255)))
    frames1x2.forEach { it.recycle() }

    // 3. Spec 2B: Verify @id/widget_mini_controls_row auto-hides < 100dp and stays visible >= 100dp
    val compactOptions =
      android.os.Bundle().apply {
        putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 72)
        putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 84)
        putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)
        putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 156)
      }
    val (resolvedW, resolvedH) = com.manas.livingpet.widget.TransparentWidgetSupport.resolveWidgetDp(compactOptions, 360, 360)
    assertTrue("Expected min(wDp, hDp) < 100 for 1x2 options", kotlin.math.min(resolvedW, resolvedH) < 100)

    val hostRoot =
      android.view.LayoutInflater.from(context).inflate(R.layout.widget_living_pet_transparent, null)
        as android.widget.FrameLayout
    val controlsRow = hostRoot.findViewById<android.view.View>(R.id.widget_mini_controls_row)
    org.junit.Assert.assertNotNull(controlsRow)

    val hiddenControlsRv =
      com.manas.livingpet.widget.TransparentPetAutoResizeWidgetProvider.buildRemoteViews(
        context = context,
        frames = emptyList(),
        appWidgetId = 901,
        useFileProviderUris = false,
        showCompactControls = false,
      )
    hiddenControlsRv.reapply(context, hostRoot)
    assertEquals(android.view.View.GONE, controlsRow.visibility)

    val visibleControlsRv =
      com.manas.livingpet.widget.TransparentPet6x5WidgetProvider.buildRemoteViews(
        context = context,
        frames = emptyList(),
        appWidgetId = 902,
        useFileProviderUris = false,
        showCompactControls = true,
      )
    visibleControlsRv.reapply(context, hostRoot)
    assertEquals(android.view.View.VISIBLE, controlsRow.visibility)

    // 4. Spec 3B: Multi-resolution FileProvider cache (instant retention + 0ms cache hit + LRU trim)
    val cacheRoot = com.manas.livingpet.widget.WidgetFrameCache.cacheRootDir(context)
    cacheRoot.listFiles()?.filter { it.isFile }?.forEach { it.delete() }

    val dummyViews = android.widget.RemoteViews(context.packageName, R.layout.widget_living_pet_transparent)
    val slotIds =
      intArrayOf(
        R.id.transparent_pet_frame_1,
        R.id.transparent_pet_frame_2,
        R.id.transparent_pet_frame_3,
        R.id.transparent_pet_frame_4,
        R.id.transparent_pet_frame_5,
        R.id.transparent_pet_frame_6,
      )
    var renderCalls512 = 0
    val bound1 =
      com.manas.livingpet.widget.WidgetFrameCache.bindOrRenderFramesToRemoteViews(
        context = context,
        views = dummyViews,
        slotIds = slotIds,
        appWidgetId = 902,
        petId = "ironman_suit_mk85",
        emotionTag = "IDLE_NONE",
        widthPx = 512,
        heightPx = 416,
      ) {
        renderCalls512++
        frames6x5
      }
    assertTrue(bound1)
    assertEquals(1, renderCalls512)

    // Resize to 256x256 -> writes 256x256 PNGs WITHOUT purging 512x416 PNGs
    val frames256Square =
      WidgetPetRenderer.renderFramesForContext(
        context = context,
        state = state,
        transparentFullBleed = true,
        overridePetId = "ironman_suit_mk85",
        widthPx = 256,
        heightPx = 256,
      )
    val bound2 =
      com.manas.livingpet.widget.WidgetFrameCache.bindOrRenderFramesToRemoteViews(
        context = context,
        views = dummyViews,
        slotIds = slotIds,
        appWidgetId = 902,
        petId = "ironman_suit_mk85",
        emotionTag = "IDLE_NONE",
        widthPx = 256,
        heightPx = 256,
      ) { frames256Square }
    assertTrue(bound2)
    frames256Square.forEach { it.recycle() }

    val filesAfterResize = cacheRoot.listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()
    assertTrue(filesAfterResize.contains("ironman_suit_mk85_IDLE_NONE_512x416_f0.png"))
    assertTrue(filesAfterResize.contains("ironman_suit_mk85_IDLE_NONE_256x256_f5.png"))

    // Resize back to 512x416 -> instant 0ms cache hit without invoking renderFrames()
    var secondRenderCalls512 = 0
    val boundHit =
      com.manas.livingpet.widget.WidgetFrameCache.bindOrRenderFramesToRemoteViews(
        context = context,
        views = dummyViews,
        slotIds = slotIds,
        appWidgetId = 902,
        petId = "ironman_suit_mk85",
        emotionTag = "IDLE_NONE",
        widthPx = 512,
        heightPx = 416,
      ) {
        secondRenderCalls512++
        emptyList()
      }
    assertTrue(boundHit)
    assertEquals(0, secondRenderCalls512)
    frames6x5.forEach { it.recycle() }

    // 5. WidgetInstanceStore supports TRANSPARENT_6X5 & TRANSPARENT_6X6_AUTO pill labels, dimensions & safe delete
    val instanceStore = com.manas.livingpet.widget.WidgetInstanceStore.getInstance(context)
    val inst6x5 = instanceStore.updateDimensionsDp(902, com.manas.livingpet.widget.WidgetKind.TRANSPARENT_6X5, 360, 300)
    val instAuto = instanceStore.updateDimensionsDp(901, com.manas.livingpet.widget.WidgetKind.TRANSPARENT_6X6_AUTO, 78, 150)
    assertEquals("6x5 #902", inst6x5.pillLabel())
    assertEquals("Auto #901", instAuto.pillLabel())
    assertEquals(360, inst6x5.widthDp)
    assertEquals(300, inst6x5.heightDp)

    // Deleting widget removes metadata while preserving shared multi-resolution cache files
    instanceStore.onDeleted(context, intArrayOf(901, 902))
    assertEquals(null, instanceStore.getInstanceState(901))
    assertEquals(null, instanceStore.getInstanceState(902))
    assertTrue(java.io.File(cacheRoot, "ironman_suit_mk85_IDLE_NONE_512x416_f0.png").exists())

    // Verify LRU eviction trims total bytes down under cap
    val totalBeforeEvict = com.manas.livingpet.widget.WidgetFrameCache.totalCacheBytes(context)
    assertTrue(totalBeforeEvict > 1_000L)
    val evicted =
      com.manas.livingpet.widget.WidgetFrameCache.evictLruIfNeeded(
        context = context,
        maxBytes = 10_000L,
        protectedFileNames = setOf("ironman_suit_mk85_IDLE_NONE_512x416_f0.png"),
      )
    assertTrue(evicted > 0L)
    assertTrue(java.io.File(cacheRoot, "ironman_suit_mk85_IDLE_NONE_512x416_f0.png").exists())
  }

  @Test
  fun `42plus full-body iron man armor suits render crystal-clear across 6x6 6x5 3x3 2x2 1x2 and 3x2 without corner bleed`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PetStoreManager.getInstance(context)
    val state = HomeostasisEngine.getInstance(context).state.value
    val widgetPets = store.widgetPets.value

    // 1. Verify >= 42 Full-Body Iron Man suits exist under IRON_MAN_FULL_SUITS & IRON_MAN_FULL_BODY
    val fullSuits =
      widgetPets.filter {
        val spec = it.neonSpec
        spec?.category == com.manas.livingpet.core.ThemeCategory.IRON_MAN_FULL_SUITS.name &&
          spec.archetype == com.manas.livingpet.core.NeonArchetype.IRON_MAN_FULL_BODY.name
      }
    assertTrue("Expected >= 42 full-body Iron Man suits, got ${fullSuits.size}", fullSuits.size >= 42)
    assertTrue("BuiltInPetCatalog.IRON_MAN_FULL_SUITS size mismatch", com.manas.livingpet.store.BuiltInPetCatalog.IRON_MAN_FULL_SUITS.size >= 42)

    // Startup must remain lazy (zero eager 42 x 48 PNG dumps)
    val bankedDirsCount = store.frameBankDir.list()?.size ?: 0
    assertTrue("Expected < 25 eagerly banked dirs at startup, found $bankedDirsCount", bankedDirsCount < 25)

    // Verify key iconic named full-body suits exist with accurate chassis & reactor metadata
    val expectedKeySuits =
      listOf(
        "ironman_full_mk1",
        "ironman_full_mk6",
        "ironman_full_mk33",
        "ironman_full_mk38",
        "ironman_full_mk41",
        "ironman_full_mk44",
        "ironman_full_mk50",
        "ironman_full_mk85",
        "ironman_full_wm1",
        "ironman_full_patriot",
        "ironman_full_endosym",
        "ironman_full_godbuster",
      )
    expectedKeySuits.forEach { id ->
      assertTrue("Missing expected full-body suit $id", fullSuits.any { it.id == id })
    }

    // Verify all 5 distinct chassis silhouettes & 6 reactor shapes are represented
    val chassisSet = fullSuits.mapNotNull { it.neonSpec?.chassisType }.toSet()
    val reactorSet = fullSuits.mapNotNull { it.neonSpec?.reactorShape }.toSet()
    assertTrue(
      chassisSet.containsAll(
        listOf("STANDARD_SLIM", "NANO_SLEEK", "HEAVY_BUSTER", "WAR_MACHINE_ORDNANCE", "SKELETON_BONES"),
      ),
    )
    assertTrue(
      reactorSet.containsAll(
        listOf("CIRCLE", "TRIANGLE", "HEX_NANO", "WIDE_RT", "STAR_CORE", "REACTOR_RED"),
      ),
    )

    // 2. Render one representative suit from each silhouette at 6x6 (512x512), 6x5 (512x416),
    //    3x3 (384x384), 2x2 (192x192), 1x2 narrow (128x256), and 3x2 classic (144x144)
    val silhouetteReps =
      listOf(
        "ironman_full_mk3",
        "ironman_full_mk85",
        "ironman_full_mk44",
        "ironman_full_wm1",
        "ironman_full_mk41",
      )
    val hdTargets =
      listOf(
        512 to 512,
        512 to 416,
        384 to 384,
        192 to 192,
        128 to 256,
      )
    silhouetteReps.forEach { suitId ->
      hdTargets.forEach { (w, h) ->
        val frames =
          WidgetPetRenderer.renderFramesForContext(
            context = context,
            state = state.copy(currentAction = com.manas.livingpet.core.PetAction.PLAY),
            reaction = PetReactionEffect.BODY_POKE,
            sizePx = minOf(w, h),
            transparentFullBleed = true,
            overridePetId = suitId,
            widthPx = w,
            heightPx = h,
          )
        assertEquals(6, frames.size)
        assertEquals(w, frames[0].width)
        assertEquals(h, frames[0].height)
        assertEquals(Bitmap.Config.ARGB_8888, frames[0].config)
        assertEquals(0, android.graphics.Color.alpha(frames[0].getPixel(0, 0)))
        assertEquals(0, android.graphics.Color.alpha(frames[0].getPixel(w - 1, 0)))
        assertEquals(0, android.graphics.Color.alpha(frames[0].getPixel(0, h - 1)))
        assertEquals(0, android.graphics.Color.alpha(frames[0].getPixel(w - 1, h - 1)))
        frames.forEach { it.recycle() }
      }

      // 3x2 card inline fallback budget check
      val cardFrames =
        WidgetPetRenderer.renderFramesForContext(
          context = context,
          state = state,
          reaction = PetReactionEffect.NONE,
          sizePx = 144,
          transparentFullBleed = false,
          overridePetId = suitId,
        )
      assertEquals(6, cardFrames.size)
      val totalCardBytes = cardFrames.sumOf { it.allocationByteCount }
      assertTrue("Card payload too large ($totalCardBytes) for $suitId", totalCardBytes < 550_000)
      cardFrames.forEach { it.recycle() }
    }

    // 3. Verify vector draw complexity & reactive differences (PLAY combat blast vs SLEEP dormant)
    fun countDrawPrimitives(suitId: String, action: com.manas.livingpet.core.PetAction, reaction: PetReactionEffect): Int {
      val spec = PetStoreManager.builtInSpecForId(suitId)!!
      val rawBmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
      val rawCanvas = android.graphics.Canvas(rawBmp)
      val contrastCanvas =
        com.manas.livingpet.widget.ContrastCanvas(
          delegate = rawCanvas,
          universalContrast = true,
          scaleFactor = 512f / 144f,
        )
      com.manas.livingpet.widget.IronManFullBodyRenderer.drawFullBodySuit(
        canvas = contrastCanvas,
        safeW = 512,
        safeH = 512,
        cx = 256f,
        cy = 256f,
        primary = android.graphics.Color.parseColor(spec.primaryHex),
        accent = android.graphics.Color.parseColor(spec.accentHex),
        glow = android.graphics.Color.parseColor(spec.glowHex),
        spec = spec,
        state = state.copy(currentAction = action),
        reaction = reaction,
        frameIdx = 0,
        totalFrames = 6,
        wave = 0f,
        isBlinkFrame = false,
        transparentFullBleed = true,
      )
      val shadowCanvas = org.robolectric.Shadows.shadowOf(rawCanvas)
      val ops = shadowCanvas.pathPaintHistoryCount + shadowCanvas.circlePaintHistoryCount + shadowCanvas.arcPaintHistoryCount
      rawBmp.recycle()
      return ops
    }

    val playOps = countDrawPrimitives("ironman_full_mk85", com.manas.livingpet.core.PetAction.PLAY, PetReactionEffect.BODY_POKE)
    val sleepOps = countDrawPrimitives("ironman_full_mk85", com.manas.livingpet.core.PetAction.SLEEP, PetReactionEffect.NONE)
    assertTrue("Expected rich multi-layer armor geometry (playOps=$playOps)", playOps > 120)
    assertTrue("Expected PLAY combat charge ($playOps) to emit more blasts/flames than SLEEP ($sleepOps)", playOps > sleepOps)

    val fPlay =
      WidgetPetRenderer.renderFramesForContext(
        context = context,
        state = state.copy(currentAction = com.manas.livingpet.core.PetAction.PLAY),
        reaction = PetReactionEffect.BODY_POKE,
        sizePx = 512,
        transparentFullBleed = true,
        overridePetId = "ironman_full_mk85",
        widthPx = 512,
        heightPx = 512,
      )

    // Bind 512x512 frames through Spec 3B WidgetFrameCache and verify 0ms cache hit on second bind
    val dummyViews = android.widget.RemoteViews(context.packageName, R.layout.widget_living_pet_transparent)
    val slotIds =
      intArrayOf(
        R.id.transparent_pet_frame_1,
        R.id.transparent_pet_frame_2,
        R.id.transparent_pet_frame_3,
        R.id.transparent_pet_frame_4,
        R.id.transparent_pet_frame_5,
        R.id.transparent_pet_frame_6,
      )
    val bound =
      com.manas.livingpet.widget.WidgetFrameCache.bindOrRenderFramesToRemoteViews(
        context = context,
        views = dummyViews,
        slotIds = slotIds,
        appWidgetId = 955,
        petId = "ironman_full_mk85",
        emotionTag = "PLAY_BODY_POKE",
        widthPx = 512,
        heightPx = 512,
      ) { fPlay }
    assertTrue(bound)
    assertTrue(
      java.io.File(
        com.manas.livingpet.widget.WidgetFrameCache.cacheRootDir(context),
        "ironman_full_mk85_PLAY_BODY_POKE_512x512_f0.png",
      ).exists(),
    )
    var hits = 0
    val boundHit =
      com.manas.livingpet.widget.WidgetFrameCache.bindOrRenderFramesToRemoteViews(
        context = context,
        views = dummyViews,
        slotIds = slotIds,
        appWidgetId = 955,
        petId = "ironman_full_mk85",
        emotionTag = "PLAY_BODY_POKE",
        widthPx = 512,
        heightPx = 512,
      ) {
        hits++
        emptyList()
      }
    assertTrue(boundHit)
    assertEquals(0, hits)

    fPlay.forEach { it.recycle() }

    // 4. Verify deterministic prompt recognition for full-body suits in AiNeonPetGenerator
    val fullSuitAi =
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Full Suit Mark LXXXV Nano")
    assertEquals(com.manas.livingpet.core.NeonArchetype.IRON_MAN_FULL_BODY.name, fullSuitAi.archetype)
    assertEquals("NANO_SLEEK", fullSuitAi.chassisType)
    assertEquals("HEX_NANO", fullSuitAi.reactorShape)
  }

  @Test
  fun `flagship winged mark L bleeding edge renders 5-layer multi-tube neon vector art with transparent exterior and zero watermarks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PetStoreManager.getInstance(context)
    val state = HomeostasisEngine.getInstance(context).state.value
    val fullSuits = com.manas.livingpet.store.BuiltInPetCatalog.IRON_MAN_FULL_SUITS

    // 1. Flagship is #1 at top of Iron Man Full Suits while Cute Arc Reactor stays #1 overall
    assertEquals(PetStoreManager.MARVEL_CUTE_ARC_REACTOR_ID, store.widgetPets.value.first().id)
    val flagship = fullSuits.first()
    assertEquals("ironman_mk50_winged_neon", flagship.id)
    assertEquals("Mark L Winged Neon (Bleeding Edge)", flagship.name)
    assertEquals("WINGED_BLEEDING_EDGE", flagship.neonSpec?.chassisType)
    assertEquals("#FF1A2B", flagship.neonSpec?.primaryHex)
    assertEquals("#FFB800", flagship.neonSpec?.accentHex)
    assertEquals("#00F2FF", flagship.neonSpec?.glowHex)

    // 2. Render across 6x6 (512x512), 6x5 (512x416), 3x3 (384x384), 2x2 (192x192), 3x2 (144x144)
    val targets = listOf(512 to 512, 512 to 416, 384 to 384, 192 to 192, 144 to 144)
    targets.forEach { (w, h) ->
      val frames =
        WidgetPetRenderer.renderFramesForContext(
          context = context,
          state = state.copy(currentAction = com.manas.livingpet.core.PetAction.IDLE),
          reaction = PetReactionEffect.NONE,
          sizePx = minOf(w, h),
          transparentFullBleed = true,
          overridePetId = "ironman_mk50_winged_neon",
          widthPx = w,
          heightPx = h,
        )
      assertEquals(6, frames.size)
      frames.forEach { frame ->
        assertEquals(w, frame.width)
        assertEquals(h, frame.height)
        assertEquals(0, android.graphics.Color.alpha(frame.getPixel(0, 0)))
        assertEquals(0, android.graphics.Color.alpha(frame.getPixel(w - 1, 0)))
        assertEquals(0, android.graphics.Color.alpha(frame.getPixel(0, h - 1)))
        assertEquals(0, android.graphics.Color.alpha(frame.getPixel(w - 1, h - 1)))
        frame.recycle()
      }
    }

    // 3. Inspect NeonTubePainter + Winged Bleeding Edge draw pipeline on 512x512 Canvas
    fun inspectWingedDraw(action: com.manas.livingpet.core.PetAction, reaction: PetReactionEffect, frameIdx: Int): Pair<Int, Int> {
      val spec = flagship.neonSpec!!
      val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
      val rawCanvas = android.graphics.Canvas(bmp)
      val contrastCanvas =
        com.manas.livingpet.widget.ContrastCanvas(
          delegate = rawCanvas,
          universalContrast = true,
          scaleFactor = 512f / 144f,
        )
      com.manas.livingpet.widget.IronManFullBodyRenderer.drawFullBodySuit(
        canvas = contrastCanvas,
        safeW = 512,
        safeH = 512,
        cx = 256f,
        cy = 256f,
        primary = android.graphics.Color.parseColor(spec.primaryHex),
        accent = android.graphics.Color.parseColor(spec.accentHex),
        glow = android.graphics.Color.parseColor(spec.glowHex),
        spec = spec,
        state = state.copy(currentAction = action),
        reaction = reaction,
        frameIdx = frameIdx,
        totalFrames = 6,
        wave = kotlin.math.sin((frameIdx / 6f) * 2f * kotlin.math.PI.toFloat()),
        isBlinkFrame = false,
        transparentFullBleed = true,
      )
      val shadow = org.robolectric.Shadows.shadowOf(rawCanvas)
      val pathOps = shadow.pathPaintHistoryCount
      val textOps = shadow.textHistoryCount
      bmp.recycle()
      return pathOps to textOps
    }

    val (playPaths, playText) = inspectWingedDraw(com.manas.livingpet.core.PetAction.PLAY, PetReactionEffect.BODY_POKE, 0)
    val (eatPaths, eatText) = inspectWingedDraw(com.manas.livingpet.core.PetAction.EAT, PetReactionEffect.FEED, 2)
    val (sleepPaths, sleepText) = inspectWingedDraw(com.manas.livingpet.core.PetAction.SLEEP, PetReactionEffect.NONE, 0)

    assertEquals("Widget art must emit ZERO watermark/text calls", 0, playText)
    assertEquals(0, eatText)
    assertEquals(0, sleepText)
    assertTrue("Expected rich 5-layer multi-tube geometry (playPaths=$playPaths)", playPaths >= 200)
    assertTrue("Expected PLAY overdrive ($playPaths) > SLEEP dimmed ($sleepPaths)", playPaths > sleepPaths)
    assertTrue("Expected EAT charging surge ($eatPaths) > SLEEP dimmed ($sleepPaths)", eatPaths > sleepPaths)

    // 4. Verify NeonTubePainter direct call emits all 4 stroke passes
    val testBmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val testCanvas = android.graphics.Canvas(testBmp)
    val squarePath = android.graphics.Path().apply { addRect(20f, 20f, 100f, 100f, android.graphics.Path.Direction.CW) }
    com.manas.livingpet.widget.NeonTubePainter.drawNeonTube(
      canvas = testCanvas,
      path = squarePath,
      colorHex = "#FF1A2B",
      coreHex = "#FFFFFF",
      baseWidth = 3f,
      scale = 1.5f,
      glowMultiplier = 1.2f,
    )
    assertEquals(4, org.robolectric.Shadows.shadowOf(testCanvas).pathPaintHistoryCount)
    testBmp.recycle()

    // 5. Verify AI prompt routing for winged Bleeding Edge
    val wingedAi =
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Winged Neon Bleeding Edge Mark L Full Suit")
    assertEquals(com.manas.livingpet.core.NeonArchetype.IRON_MAN_FULL_BODY.name, wingedAi.archetype)
    assertEquals("WINGED_BLEEDING_EDGE", wingedAi.chassisType)
    assertEquals("MK50_WINGED_FLAGSHIP", wingedAi.earOrCrownStyle)
  }

  @Test
  fun `centered widget layouts, 3d stark hologram engine, and custom photo suit fx importer work end to end`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PetStoreManager.getInstance(context)
    val state = HomeostasisEngine.getInstance(context).state.value

    // 1. Verify centered layout gravity & fitCenter on both transparent and habitat widget XMLs
    val transparentRoot =
      android.view.LayoutInflater.from(context).inflate(R.layout.widget_living_pet_transparent, null)
        as android.widget.FrameLayout
    val transFlipper = transparentRoot.findViewById<android.widget.ViewFlipper>(R.id.transparent_pet_flipper)
    val transFlipperLp = transFlipper.layoutParams as android.widget.FrameLayout.LayoutParams
    assertEquals(android.view.Gravity.CENTER, transFlipperLp.gravity)
    val transImg1 = transparentRoot.findViewById<android.widget.ImageView>(R.id.transparent_pet_frame_1)
    assertEquals(android.widget.ImageView.ScaleType.FIT_CENTER, transImg1.scaleType)

    val habitatRoot =
      android.view.LayoutInflater.from(context).inflate(R.layout.widget_living_pet, null)
    val habitatFlipper = habitatRoot.findViewById<android.widget.ViewFlipper>(R.id.pet_view_flipper)
    val habitatFlipperLp = habitatFlipper.layoutParams as android.widget.FrameLayout.LayoutParams
    assertEquals(android.view.Gravity.CENTER, habitatFlipperLp.gravity)
    val habitatImg1 = habitatRoot.findViewById<android.widget.ImageView>(R.id.pet_frame_1)
    assertEquals(android.widget.ImageView.ScaleType.FIT_CENTER, habitatImg1.scaleType)

    // 2. Verify all 3 Stark 3D Hologram catalog themes exist and render across 512x512 & 512x416 with transparent corners
    val holoIds = listOf("holo_mk85_lab_3d", "holo_exploded_schematic_3d", "holo_jarvis_arc_gimbal_3d")
    holoIds.forEach { holoId ->
      assertTrue("Missing catalog hologram $holoId", store.widgetPets.value.any { it.id == holoId })
      listOf(512 to 512, 512 to 416).forEach { (w, h) ->
        val frames =
          WidgetPetRenderer.renderFramesForContext(
            context = context,
            state = state.copy(currentAction = com.manas.livingpet.core.PetAction.PLAY),
            reaction = PetReactionEffect.BODY_POKE,
            sizePx = minOf(w, h),
            transparentFullBleed = true,
            overridePetId = holoId,
            widthPx = w,
            heightPx = h,
          )
        assertEquals(6, frames.size)
        frames.forEach { bmp ->
          assertEquals(w, bmp.width)
          assertEquals(h, bmp.height)
          assertEquals(0, android.graphics.Color.alpha(bmp.getPixel(0, 0)))
          assertEquals(0, android.graphics.Color.alpha(bmp.getPixel(w - 1, 0)))
          assertEquals(0, android.graphics.Color.alpha(bmp.getPixel(0, h - 1)))
          assertEquals(0, android.graphics.Color.alpha(bmp.getPixel(w - 1, h - 1)))
          bmp.recycle()
        }
      }
    }

    // Verify reactive difference on exploded schematic (PLAY + BODY_POKE vs IDLE) and rich 3D geometry via ShadowCanvas
    val explodedSpec = PetStoreManager.builtInSpecForId("holo_exploded_schematic_3d")!!
    fun captureSceneCoords(action: com.manas.livingpet.core.PetAction, reaction: PetReactionEffect): Pair<Int, String> {
      val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
      val c = android.graphics.Canvas(bmp)
      com.manas.livingpet.widget.StarkHologram3DEngine.renderSceneToCanvas(
        canvas = c,
        safeW = 512,
        safeH = 512,
        spec = explodedSpec,
        state = state.copy(currentAction = action),
        reaction = reaction,
        frameIdx = 1,
        totalFrames = 6,
        batPct = 88,
        tempC = 34.5f,
      )
      val shadow = org.robolectric.Shadows.shadowOf(c)
      val opCount = shadow.pathPaintHistoryCount + shadow.circlePaintHistoryCount + shadow.textHistoryCount
      val textJoined = (0 until shadow.textHistoryCount).joinToString("|") { i ->
        val txt = shadow.getDrawnTextEvent(i)
        "${txt.text}@${txt.x.toInt()},${txt.y.toInt()}"
      }
      val rectSignature =
        (0 until shadow.pathPaintHistoryCount).joinToString(";") { i ->
          val bounds = android.graphics.RectF()
          shadow.getDrawnPath(i).computeBounds(bounds, true)
          "${bounds.left.toInt()},${bounds.top.toInt()},${bounds.right.toInt()},${bounds.bottom.toInt()}"
        }
      bmp.recycle()
      return opCount to "$textJoined#$rectSignature"
    }

    val (idleOps, idleSig) = captureSceneCoords(com.manas.livingpet.core.PetAction.IDLE, PetReactionEffect.NONE)
    val (pokeOps, pokeSig) = captureSceneCoords(com.manas.livingpet.core.PetAction.PLAY, PetReactionEffect.BODY_POKE)
    assertTrue("Expected rich 3D hologram geometry (idleOps=$idleOps)", idleOps >= 18)
    assertTrue("Expected exploded schematic to shift 3D plate bounds on BODY_POKE", idleSig != pokeSig)
    assertTrue("Expected SCHEMATIC & 88% & 34.5°C callouts in 3D hologram HUD", idleSig.contains("SCHEMATIC") && idleSig.contains("88%") && pokeOps >= idleOps)

    // 3. Verify AI prompt mapping for Stark 3D Hologram
    assertEquals(
      com.manas.livingpet.core.NeonArchetype.STARK_HOLOGRAM_3D.name,
      com.manas.livingpet.brain.AiNeonPetGenerator.buildDeterministicSpec("Stark 3D hologram exploded suit").archetype,
    )

    // 4. Verify CustomSuitPhotoImporter luminance black-key alpha extraction using pixel-populated 512x512 bitmap
    val syntheticPixels = IntArray(512 * 512) { android.graphics.Color.BLACK }
    for (y in 180..332) {
      for (x in 180..332) {
        syntheticPixels[y * 512 + x] = android.graphics.Color.rgb(255, 42, 64)
      }
    }
    val pixelSrc512 = Bitmap.createBitmap(syntheticPixels, 512, 512, Bitmap.Config.ARGB_8888)
    com.manas.livingpet.core.PhotoFxMode.entries.forEach { fxMode ->
      val cutout = com.manas.livingpet.store.CustomSuitPhotoImporter.applyInitialCutout(pixelSrc512, fxMode)
      assertEquals(512, cutout.width)
      assertEquals(512, cutout.height)
      assertEquals(0, android.graphics.Color.alpha(cutout.getPixel(4, 4)))
      assertEquals(0, android.graphics.Color.alpha(cutout.getPixel(0, 0)))
      assertEquals(0, android.graphics.Color.alpha(cutout.getPixel(511, 511)))
      assertTrue(
        "Expected bright neon subject center opaque for ${fxMode.name}",
        android.graphics.Color.alpha(cutout.getPixel(256, 256)) > 180,
      )
      cutout.recycle()
    }
    pixelSrc512.recycle()

    // Verify end-to-end PetStoreManager import, disk persistence, reload, 6-frame PhotoFx rendering & clean delete
    val samplePhoto = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
    samplePhoto.eraseColor(android.graphics.Color.rgb(255, 40, 60))

    val importedSuitIds = mutableListOf<String>()
    kotlinx.coroutines.runBlocking {
      com.manas.livingpet.core.PhotoFxMode.entries.forEach { fxMode ->
        val imported =
          store.importCustomSuitBitmap(
            context = context,
            sourceBitmap = samplePhoto,
            suitName = "Photo_${fxMode.name}",
            fxMode = fxMode,
            makeActiveTarget = null,
          )
        org.junit.Assert.assertNotNull("Expected custom suit import for ${fxMode.name}", imported)
        val suit = imported!!
        importedSuitIds.add(suit.id)
        assertFalse(suit.isRivPet)
        assertEquals(com.manas.livingpet.core.NeonArchetype.CUSTOM_PHOTO_SUIT.name, suit.neonSpec?.archetype)
        assertEquals(fxMode.name, suit.neonSpec?.photoFxMode)
        val processedFile = java.io.File(suit.neonSpec!!.customPhotoPath!!)
        assertTrue(processedFile.exists())
        val thumbFile = java.io.File(suit.thumbPath!!)
        assertTrue(thumbFile.exists())

        // Render animated 6-frame PhotoFxWidgetRenderer output across 512x512 with transparent corners
        val renderedFrames =
          WidgetPetRenderer.renderFramesForContext(
            context = context,
            state = state.copy(currentAction = com.manas.livingpet.core.PetAction.HAPPY),
            reaction = PetReactionEffect.HEAD_PAT,
            sizePx = 512,
            transparentFullBleed = true,
            overridePetId = suit.id,
            widthPx = 512,
            heightPx = 512,
          )
        assertEquals(6, renderedFrames.size)
        assertEquals(0, android.graphics.Color.alpha(renderedFrames[0].getPixel(0, 0)))
        assertEquals(0, android.graphics.Color.alpha(renderedFrames[0].getPixel(511, 511)))
        renderedFrames.forEach { it.recycle() }
      }
    }
    samplePhoto.recycle()

    // Reload from disk and verify custom photo suits persist in both widget and floated catalogs
    store.reloadFromDisk()
    importedSuitIds.forEach { id ->
      assertTrue("Reload lost custom suit $id in widgetPets", store.widgetPets.value.any { it.id == id })
      assertTrue("Reload lost custom suit $id in floatedPets", store.floatedPets.value.any { it.id == id })
    }

    // Assign custom suit to an individual widget instance
    val instanceStore = com.manas.livingpet.widget.WidgetInstanceStore.getInstance(context)
    val customId = importedSuitIds.first()
    instanceStore.ensureInstance(988, com.manas.livingpet.widget.WidgetKind.TRANSPARENT_6X6_AUTO)
    instanceStore.assignPetToWidget(988, customId)
    assertEquals(customId, instanceStore.getInstanceState(988)?.petId)
    instanceStore.onDeleted(context, intArrayOf(988))

    // Delete cleanly from both targets and verify files removed from disk
    importedSuitIds.forEach { id ->
      val path = store.widgetPets.value.first { it.id == id }.neonSpec?.customPhotoPath!!
      assertTrue(store.deletePetForTarget(id, com.manas.livingpet.core.PetTarget.WIDGET))
      assertTrue(store.deletePetForTarget(id, com.manas.livingpet.core.PetTarget.FLOATED))
      assertFalse("Expected custom suit PNG deleted: $path", java.io.File(path).exists())
    }
  }

  @Test
  fun `cactus daemon single-flight mutex, background tick coalescing, Connection close, and 15s cooldown EOF watchdog respawn work accurately`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val daemonManager = com.manas.livingpet.brain.CactusDaemonManager.getInstance(context)
    daemonManager.resetAutoRespawnCooldownForTest()

    // 1. Verify app-UID ProcessBuilder launch preview (--max 384, private storage), dynamic port allocator, & 15s respawn cooldown
    val launchCmd = daemonManager.buildLaunchCommandPreview()
    assertFalse(launchCmd.contains("pkill"))
    assertFalse(launchCmd.contains("/data/local/tmp"))
    assertTrue(launchCmd.contains("livingpet_cactus"))
    assertTrue(launchCmd.contains("--max 384"))

    val firstAvail = daemonManager.findAvailablePort(18088, 18120)
    assertTrue(firstAvail in 18088..18120)
    java.net.ServerSocket(firstAvail, 1, java.net.InetAddress.getByName("127.0.0.1")).use { occupiedSock ->
      val nextAvail = daemonManager.findAvailablePort(firstAvail, 18120)
      assertTrue(nextAvail in 18088..18120)
      assertTrue("Expected findAvailablePort to skip occupied port $firstAvail", nextAvail != occupiedSock.localPort)
    }

    var respawnCalls = 0
    val firstRespawn =
      daemonManager.respawnAfterCrashWithCooldown(
        nowMs = 10_000L,
        reachabilityProbe = { false },
        restartAction = {
          respawnCalls++
          true
        },
      )
    assertTrue(firstRespawn)
    assertEquals(1, respawnCalls)

    // Within 15_000ms cooldown -> blocked from thrashing restarts
    val secondBlocked =
      daemonManager.respawnAfterCrashWithCooldown(
        nowMs = 20_000L,
        reachabilityProbe = { false },
        restartAction = {
          respawnCalls++
          true
        },
      )
    assertFalse(secondBlocked)
    assertEquals(1, respawnCalls)

    // After >= 15_000ms -> allowed again
    val thirdAllowed =
      daemonManager.respawnAfterCrashWithCooldown(
        nowMs = 26_000L,
        reachabilityProbe = { false },
        restartAction = {
          respawnCalls++
          true
        },
      )
    assertTrue(thirdAllowed)
    assertEquals(2, respawnCalls)

    // 2. Verify raw HTTP/1.1 Socket client: Connection: close + Accept-Encoding: identity,
    //    EOF without Content-Length succeeds if JSON {...} was flushed, non-fatal /reset, and
    //    zero-byte EOF triggers watchdog respawn -> single retry cleanly.
    val recordedPaths = java.util.Collections.synchronizedList(mutableListOf<String>())
    val recordedConnections = java.util.Collections.synchronizedList(mutableListOf<String>())
    val recordedEncodings = java.util.Collections.synchronizedList(mutableListOf<String>())
    val server = java.net.ServerSocket(0, 16, java.net.InetAddress.getByName("127.0.0.1"))
    val port = server.localPort
    val completeCounter = java.util.concurrent.atomic.AtomicInteger(0)
    val serverThread =
      Thread {
        try {
          repeat(8) {
            val sock = server.accept()
            sock.use { s ->
              val reader = s.getInputStream().bufferedReader()
              val requestLine = reader.readLine() ?: return@use
              val parts = requestLine.split(" ")
              val path = parts.getOrElse(1) { "" }
              recordedPaths.add(path)
              var contentLength = 0
              var connHeader = ""
              var encHeader = ""
              while (true) {
                val h = reader.readLine() ?: break
                if (h.isEmpty()) break
                if (h.startsWith("Content-Length:", ignoreCase = true)) {
                  contentLength = h.substringAfter(":").trim().toIntOrNull() ?: 0
                }
                if (h.startsWith("Connection:", ignoreCase = true)) {
                  connHeader = h.substringAfter(":").trim()
                }
                if (h.startsWith("Accept-Encoding:", ignoreCase = true)) {
                  encHeader = h.substringAfter(":").trim()
                }
              }
              recordedConnections.add(connHeader)
              recordedEncodings.add(encHeader)
              if (contentLength > 0) {
                val buf = CharArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                  val r = reader.read(buf, readTotal, contentLength - readTotal)
                  if (r <= 0) break
                  readTotal += r
                }
              }
              val attemptNo = if (path == "/complete") completeCounter.incrementAndGet() else 0
              if (path == "/complete" && attemptNo == 1) {
                // Simulate mid-inference daemon crash (immediate TCP reset / EOF with zero bytes)
                s.close()
                return@use
              }
              if (path == "/reset" && attemptNo == 0 && recordedPaths.count { it == "/reset" } == 3) {
                // Simulate non-fatal /reset 404 before clean /complete without Content-Length
                val errResp = "HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n"
                s.getOutputStream().write(errResp.toByteArray())
                s.getOutputStream().flush()
                return@use
              }
              val body =
                if (path == "/reset") "{}"
                else """{"function_calls":[{"name":"set_pet_state","arguments":{"act":"HAPPY","dE":0.02,"dA":0.05,"intensity":0.85,"line":"Daemon watchdog recovered!"}}]}"""
              // Deliberately omit Content-Length on attempt 3 (/complete without Content-Length header, immediate EOF close)
              val includeContentLen = attemptNo != 3
              val resp =
                buildString {
                  append("HTTP/1.1 200 OK\r\n")
                  append("Content-Type: application/json\r\n")
                  if (includeContentLen) {
                    append("Content-Length: ").append(body.toByteArray().size).append("\r\n")
                  }
                  append("Connection: close\r\n\r\n")
                  append(body)
                }
              s.getOutputStream().write(resp.toByteArray())
              s.getOutputStream().flush()
            }
          }
        } catch (_: Throwable) {
        }
      }
    serverThread.start()

    var watchdogRespawns = 0
    val client =
      com.manas.livingpet.brain.CactusDaemonClient(
        daemonManager = daemonManager,
        baseUrl = "http://127.0.0.1:$port",
        portProbe = { true },
        ensureRunningFn = { true },
        respawnWithCooldownFn = {
          watchdogRespawns++
          true
        },
      )

    try {
      val outcome =
        client.executeResetAndComplete(
          compactPromptJson = "{\"b\":82}",
          maxTokensOverride = 384,
          coalesceIfBusy = false,
        )
      assertEquals(null, outcome.error)
      assertTrue(outcome.recoveredAfterRespawn)
      assertTrue(outcome.daemonAlive)
      assertEquals(1, watchdogRespawns)
      // Must execute /reset -> /complete (EOF), respawn, then clean /reset -> /complete (OK)
      assertEquals(listOf("/reset", "/complete", "/reset", "/complete"), recordedPaths.toList())
      assertTrue(recordedConnections.all { it.equals("close", ignoreCase = true) })
      assertTrue(recordedEncodings.all { it.equals("identity", ignoreCase = true) })

      // Next call has /reset HTTP 404 (non-fatal) + /complete WITHOUT Content-Length closing immediately after JSON flush
      val eofJsonOutcome =
        client.executeResetAndComplete(
          compactPromptJson = "{\"b\":83}",
          maxTokensOverride = 384,
          coalesceIfBusy = false,
        )
      assertEquals(null, eofJsonOutcome.error)
      assertFalse(eofJsonOutcome.didAutoRespawn)
      assertEquals(1, watchdogRespawns)
      assertTrue(eofJsonOutcome.rawBody!!.contains("Daemon watchdog recovered!"))
    } finally {
      runCatching { server.close() }
      runCatching { serverThread.join(1000) }
    }

    // 3. Verify single-flight inferenceMutex coalesces background ticks while serializing explicit actions
    val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
    val firstStarted = kotlinx.coroutines.CompletableDeferred<Unit>()
    val mutexClient =
      com.manas.livingpet.brain.CactusDaemonClient(
        daemonManager = daemonManager,
        portProbe = { true },
        ensureRunningFn = { true },
      )
    val explicitOrder = java.util.Collections.synchronizedList(mutableListOf<String>())

    kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.Default) {
      val firstJob =
        launch {
          mutexClient.executeResetAndComplete(
            compactPromptJson = "first",
            coalesceIfBusy = false,
            directRequester = { _, _ ->
              firstStarted.complete(Unit)
              gate.await()
              explicitOrder.add("first")
              com.manas.livingpet.brain.CactusDaemonClient.HttpCallResult(rawBody = "{\"act\":\"IDLE\",\"line\":\"ok\"}", error = null, daemonAlive = true)
            },
          )
        }
      firstStarted.await()

      // Background tick must immediately coalesce/skip while mutex is held
      val coalescedTick =
        mutexClient.executeResetAndComplete(
          compactPromptJson = "bg_tick",
          coalesceIfBusy = true,
          directRequester = { _, _ ->
            explicitOrder.add("bg_should_not_run")
            com.manas.livingpet.brain.CactusDaemonClient.HttpCallResult(rawBody = "unexpected", error = null)
          },
        )
      assertTrue(coalescedTick.isCoalescedBusy)

      // Explicit user action waits in queue and runs only after firstJob releases mutex
      val explicitJob =
        launch {
          mutexClient.executeResetAndComplete(
            compactPromptJson = "explicit_force_think",
            coalesceIfBusy = false,
            directRequester = { _, _ ->
              explicitOrder.add("explicit")
              com.manas.livingpet.brain.CactusDaemonClient.HttpCallResult(rawBody = "{\"act\":\"HAPPY\",\"line\":\"ok\"}", error = null, daemonAlive = true)
            },
          )
        }
      kotlinx.coroutines.delay(40)
      assertEquals(0, explicitOrder.size)
      gate.complete(Unit)
      firstJob.join()
      explicitJob.join()
      assertEquals(listOf("first", "explicit"), explicitOrder.toList())
    }
  }

  @Test
  fun `live battery reader strict plug check, specialUse manifest property, and unplug or screen-on sync clear stale EAT immediately`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bus = com.manas.livingpet.core.GlobalPetStateBus.getInstance(context)
    val engine = HomeostasisEngine.getInstance(context)
    bus.forceClearReaction()

    // 1. Verify EnvironmentMonitorService manifest permission, specialUse service type, and property
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        android.content.pm.PackageManager.GET_PERMISSIONS or
          android.content.pm.PackageManager.GET_SERVICES or
          android.content.pm.PackageManager.GET_META_DATA,
      )
    val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
    assertTrue(perms.contains(android.Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE))
    val envServiceInfo =
      pkgInfo.services?.firstOrNull {
        it.name == com.manas.livingpet.sensors.EnvironmentMonitorService::class.java.name
      }
    org.junit.Assert.assertNotNull(envServiceInfo)
    assertEquals(
      android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      envServiceInfo!!.foregroundServiceType,
    )

    // 2. Verify strict plug check: plugged == 0 forces isCharging=false & chargeWatts=0f even if STATUS == CHARGING
    val staleUnpluggedIntent =
      android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).apply {
        putExtra(android.os.BatteryManager.EXTRA_LEVEL, 76)
        putExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        putExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0)
        putExtra(android.os.BatteryManager.EXTRA_STATUS, android.os.BatteryManager.BATTERY_STATUS_CHARGING)
        putExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 342) // 34.2C
        putExtra(android.os.BatteryManager.EXTRA_VOLTAGE, 4150)
      }
    assertFalse(com.manas.livingpet.sensors.BatteryTelemetryReader.isChargingStrictly(staleUnpluggedIntent))
    assertFalse(com.manas.livingpet.sensors.RootSysfsReader.isChargingFromIntent(staleUnpluggedIntent))
    val strictReading =
      com.manas.livingpet.sensors.BatteryTelemetryReader.readSticky(
        context = context,
        batteryIntent = staleUnpluggedIntent,
      )!!
    assertEquals(76, strictReading.batteryPct)
    assertFalse(strictReading.isCharging)
    assertEquals(0f, strictReading.chargeWatts, 0.001f)
    assertEquals(34.2f, strictReading.tempC, 0.05f)

    // 3. Seed stale CHARGING / EAT state, then reconcile with unplugged sticky intent -> EAT & watts cleared immediately
    bus.updateTelemetry(
      telemetryEmotion = PetAction.EAT.name,
      batteryPct = 76,
      tempC = 34.2f,
      isCharging = true,
      chargeWatts = 78.5f,
      statusLine = "Charging at 78.5W",
    )
    engine.reconcileLiveBattery(76, isCharging = true, chargeWatts = 78.5f, tempC = 34.2f)
    assertEquals(PetAction.EAT.name, bus.state.value.telemetryEmotion)
    assertTrue(bus.state.value.isCharging)

    // Send sticky unplugged battery intent into system and run WidgetSyncHelper.syncEntireEcosystem (before rendering)
    context.sendStickyBroadcast(staleUnpluggedIntent)
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    com.manas.livingpet.widget.WidgetSyncHelper.syncEntireEcosystem(context)

    val reconciledBus = bus.state.value
    assertFalse(reconciledBus.isCharging)
    assertEquals(0f, reconciledBus.chargeWatts, 0.001f)
    assertFalse("Expected stale EAT cleared on unplug", reconciledBus.telemetryEmotion == PetAction.EAT.name)
    assertTrue(reconciledBus.telemetryStatusLine.contains("ON BATTERY"))
    assertFalse(engine.lastSnapshot.value?.chg == true)
    assertEquals(0f, engine.lastSnapshot.value?.chargeWatts ?: -1f, 0.001f)

    // 4. Verify EnvironmentMonitorService handles ACTION_POWER_DISCONNECTED & ACTION_SCREEN_ON cleanly
    val service = org.robolectric.Robolectric.buildService(com.manas.livingpet.sensors.EnvironmentMonitorService::class.java).create().get()
    bus.updateTelemetry(
      telemetryEmotion = PetAction.EAT.name,
      batteryPct = 75,
      tempC = 35.0f,
      isCharging = true,
      chargeWatts = 65.0f,
      statusLine = "Charging at 65.0W",
    )
    service.handlePowerOrScreenBroadcast(android.content.Intent(android.content.Intent.ACTION_POWER_DISCONNECTED))
    assertFalse(bus.state.value.isCharging)
    assertEquals(0f, bus.state.value.chargeWatts, 0.001f)
    assertFalse(bus.state.value.telemetryEmotion == PetAction.EAT.name)

    // Re-seed plugged charging intent & trigger ACTION_SCREEN_ON -> reflects charging again cleanly
    context.removeStickyBroadcast(staleUnpluggedIntent)
    val pluggedIntent =
      android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).apply {
        putExtra(android.os.BatteryManager.EXTRA_LEVEL, 77)
        putExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        putExtra(android.os.BatteryManager.EXTRA_PLUGGED, android.os.BatteryManager.BATTERY_PLUGGED_AC)
        putExtra(android.os.BatteryManager.EXTRA_STATUS, android.os.BatteryManager.BATTERY_STATUS_CHARGING)
        putExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 355)
        putExtra(android.os.BatteryManager.EXTRA_VOLTAGE, 4200)
      }
    context.sendStickyBroadcast(pluggedIntent)
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    service.handlePowerOrScreenBroadcast(android.content.Intent(android.content.Intent.ACTION_SCREEN_ON))
    assertTrue(bus.state.value.isCharging)
    assertEquals(77, bus.state.value.batteryPct)
    assertEquals(PetAction.EAT.name, bus.state.value.telemetryEmotion)

    context.removeStickyBroadcast(pluggedIntent)
    service.onDestroy()
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
  }

  @Test
  fun `cactus process controller enforces pid file, app-uid proc verification, rejects Termux java GradleDaemon root and sh, and cleans orphans safely`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val ctrl = com.manas.livingpet.brain.CactusProcessController
    val myUid = 10342
    val myPid = 9001

    // 1. Verify cactus.pid persistence, read, and clear inside context.filesDir
    ctrl.clearPid(context)
    assertEquals(null, ctrl.readPid(context))
    assertFalse(ctrl.savePid(context, 1L))
    assertTrue(ctrl.savePid(context, 42424L))
    assertEquals(java.io.File(context.filesDir, "cactus.pid").absolutePath, ctrl.pidFile(context).absolutePath)
    assertEquals(42424, ctrl.readPid(context))

    // 2. Build synthetic /proc tree with legit daemon, Termux java/GradleDaemon, UID 0 root, and /system/bin/sh
    val fakeProc = java.io.File(context.cacheDir, "fake_proc_${System.nanoTime()}").apply { mkdirs() }
    try {
      fun addProcEntry(pid: Int, uid: Int, cmdArgs: List<String>) {
        val dir = java.io.File(fakeProc, pid.toString()).apply { mkdirs() }
        java.io.File(dir, "status").writeText("Name:\ttest\nUid:\t$uid\t$uid\t$uid\t$uid\n")
        val cmdBytes = cmdArgs.joinToString("\u0000").toByteArray(Charsets.UTF_8) + byteArrayOf(0)
        java.io.File(dir, "cmdline").writeBytes(cmdBytes)
      }

      // Valid app-UID LivingPet cactus daemon
      addProcEntry(
        pid = 42424,
        uid = myUid,
        cmdArgs =
          listOf(
            "/data/user/0/com.alwayspossible.livingpet/no_backup/cactus/livingpet_cactus",
            "--max",
            "384",
            "--port",
            "18088",
          ),
      )
      // Termux java / GradleDaemon (same UID AND foreign UID cases) -> must NEVER match
      addProcEntry(
        pid = 51001,
        uid = myUid,
        cmdArgs =
          listOf(
            "/data/data/com.termux/files/usr/bin/java",
            "-Xmx2g",
            "org.gradle.launcher.daemon.bootstrap.GradleDaemon",
            "livingpet_cactus",
          ),
      )
      // Root UID 0 process -> must NEVER match even if cmdline contains path/name
      addProcEntry(
        pid = 51002,
        uid = 0,
        cmdArgs =
          listOf(
            "/data/user/0/com.alwayspossible.livingpet/no_backup/cactus/livingpet_cactus",
            "--serve",
          ),
      )
      // Unrelated /system/bin/sh under same UID -> must NEVER match
      addProcEntry(
        pid = 51003,
        uid = myUid,
        cmdArgs = listOf("/system/bin/sh", "-c", "echo livingpet_cactus"),
      )

      assertTrue(ctrl.isVerifiedLivingPetCactus(42424, context, procRoot = fakeProc, myPid = myPid, myUid = myUid))
      assertFalse(ctrl.isVerifiedLivingPetCactus(51001, context, procRoot = fakeProc, myPid = myPid, myUid = myUid))
      assertFalse(ctrl.isVerifiedLivingPetCactus(51002, context, procRoot = fakeProc, myPid = myPid, myUid = myUid))
      assertFalse(ctrl.isVerifiedLivingPetCactus(51003, context, procRoot = fakeProc, myPid = myPid, myUid = myUid))
      assertFalse(ctrl.isVerifiedLivingPetCactus(myPid, context, procRoot = fakeProc, myPid = myPid, myUid = myUid))
      assertFalse(ctrl.isVerifiedLivingPetCactus(1, context, procRoot = fakeProc, myPid = myPid, myUid = myUid))

      val cmdlines = ctrl.readRunningDaemonCmdlinesSafely(context, procRoot = fakeProc, myPid = myPid, myUid = myUid)
      assertEquals(1, cmdlines.size)
      assertTrue(cmdlines[0].contains("/data/user/0/com.alwayspossible.livingpet/no_backup/cactus/livingpet_cactus"))

      // 3. stopDaemonSafely signals ONLY PID 42424 (SIGTERM -> grace -> SIGKILL if dir still exists) and clears cactus.pid
      val signals = mutableListOf<Pair<Int, Int>>()
      ctrl.stopDaemonSafely(
        context = context,
        procRoot = fakeProc,
        myPid = myPid,
        myUid = myUid,
        sigtermGraceMs = 50L,
      ) { pid, sig ->
        signals.add(pid to sig)
        true
      }
      assertTrue(signals.all { it.first == 42424 })
      assertEquals(listOf(42424 to 15, 42424 to 9), signals)
      assertEquals(null, ctrl.readPid(context))

      // 4. With missing/stale cactus.pid, safe /proc orphan cleanup STILL targets ONLY 42424
      val orphanSignals = mutableListOf<Pair<Int, Int>>()
      val orphanCount =
        ctrl.cleanupOrphanDaemonsSafely(
          context = context,
          procRoot = fakeProc,
          myPid = myPid,
          myUid = myUid,
          sigtermGraceMs = 50L,
        ) { pid, sig ->
          orphanSignals.add(pid to sig)
          if (sig == 15) {
            // Simulate clean exit on SIGTERM so SIGKILL is not needed
            java.io.File(fakeProc, pid.toString()).deleteRecursively()
          }
          true
        }
      assertEquals(1, orphanCount)
      assertEquals(listOf(42424 to 15), orphanSignals)
      assertTrue("Termux java/GradleDaemon /proc dir must remain untouched", java.io.File(fakeProc, "51001").exists())
      assertTrue("UID 0 root /proc dir must remain untouched", java.io.File(fakeProc, "51002").exists())
      assertTrue("Unrelated sh /proc dir must remain untouched", java.io.File(fakeProc, "51003").exists())
    } finally {
      fakeProc.deleteRecursively()
      ctrl.clearPid(context)
    }
  }

  @Test
  fun `ota updater validates semver filtering, sha256 verification, channel persistence, and fileprovider install intent`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. SemVer parsing and strict precedence: alpha < beta < rc < stable
    val alpha = com.manas.livingpet.update.SemVer.parse("v0.1.0-alpha.1")!!
    val beta1 = com.manas.livingpet.update.SemVer.parse("v0.1.0-beta.1")!!
    val beta2 = com.manas.livingpet.update.SemVer.parse("v0.1.0-beta.2")!!
    val rc1 = com.manas.livingpet.update.SemVer.parse("v0.1.0-rc.1")!!
    val stable010 = com.manas.livingpet.update.SemVer.parse("v0.1.0")!!
    val stable10 = com.manas.livingpet.update.SemVer.parse("1.0")!!
    val stable101 = com.manas.livingpet.update.SemVer.parse("v1.0.1")!!

    assertTrue(alpha < beta1)
    assertTrue(beta1 < beta2)
    assertTrue(beta2 < rc1)
    assertTrue(rc1 < stable010)
    assertTrue(stable010 < stable10)
    assertTrue(stable10 < stable101)
    assertEquals(0, stable10.compareTo(com.manas.livingpet.update.SemVer.parse("v1.0.0")!!))
    assertFalse(com.manas.livingpet.update.SemVer.isRemoteNewer("v1.0.0", "1.0"))
    assertFalse(com.manas.livingpet.update.SemVer.isRemoteNewer("v1.0.0-rc.1", "1.0"))
    assertTrue(com.manas.livingpet.update.SemVer.isRemoteNewer("v1.1.0-beta.1", "1.0"))
    assertTrue(com.manas.livingpet.update.SemVer.isRemoteNewer("v1.1.0", "1.0"))

    // 2. GitHub Releases JSON filtering for STABLE_ONLY vs INCLUDE_PRERELEASES
    val sampleReleasesJson =
      """
      [
        {
          "tag_name": "v2.0.0-alpha.1",
          "name": "Draft Alpha",
          "draft": true,
          "prerelease": true,
          "body": "Draft build",
          "assets": [
            {"name": "LivingPet-v2.0.0-alpha.1-arm64.apk", "size": 24000000, "browser_download_url": "https://github.com/Always-Possible/LivingPet/releases/download/v2.0.0-alpha.1/LivingPet-v2.0.0-alpha.1-arm64.apk"}
          ]
        },
        {
          "tag_name": "v1.2.0-beta.2",
          "name": "Living Pet Beta 2",
          "draft": false,
          "prerelease": true,
          "body": "## Highlights\n- Faster Hologram Renderer",
          "assets": [
            {"name": "LivingPet-v1.2.0-beta.2-arm64.apk", "size": 28500000, "browser_download_url": "https://github.com/Always-Possible/LivingPet/releases/download/v1.2.0-beta.2/LivingPet-v1.2.0-beta.2-arm64.apk"},
            {"name": "SHA256SUMS.txt", "size": 128, "browser_download_url": "https://github.com/Always-Possible/LivingPet/releases/download/v1.2.0-beta.2/SHA256SUMS.txt"}
          ]
        },
        {
          "tag_name": "v1.1.0",
          "name": "Living Pet 1.1.0",
          "draft": false,
          "prerelease": false,
          "body": "- Stable release notes",
          "assets": [
            {"name": "LivingPet-v1.1.0-arm64.apk", "size": 27000000, "browser_download_url": "https://github.com/Always-Possible/LivingPet/releases/download/v1.1.0/LivingPet-v1.1.0-arm64.apk"},
            {"name": "SHA256SUMS.txt", "size": 120, "browser_download_url": "https://github.com/Always-Possible/LivingPet/releases/download/v1.1.0/SHA256SUMS.txt"}
          ]
        }
      ]
      """.trimIndent()

    val stablePick =
      com.manas.livingpet.update.UpdateManager.selectBestRelease(
        releasesJson = sampleReleasesJson,
        currentVersion = "1.0",
        channel = com.manas.livingpet.update.UpdateChannel.STABLE_ONLY,
      )
    assertTrue(stablePick != null)
    assertEquals("v1.1.0", stablePick!!.tagName)
    assertFalse(stablePick.isPrerelease)
    assertTrue(stablePick.apkDownloadUrl.endsWith("-arm64.apk"))
    assertTrue(stablePick.sha256SumsUrl?.endsWith("SHA256SUMS.txt") == true)

    val prePick =
      com.manas.livingpet.update.UpdateManager.selectBestRelease(
        releasesJson = sampleReleasesJson,
        currentVersion = "1.0",
        channel = com.manas.livingpet.update.UpdateChannel.INCLUDE_PRERELEASES,
      )
    assertTrue(prePick != null)
    assertEquals("v1.2.0-beta.2", prePick!!.tagName)
    assertTrue(prePick.isPrerelease)
    assertTrue(prePick.releaseNotesMarkdown.contains("Faster Hologram Renderer"))

    // 3. SHA256SUMS parsing and actual file digest verification
    val downloadsDir = com.manas.livingpet.update.UpdateManager.getOtaDownloadsDir(context)
    val dummyApk = java.io.File(downloadsDir, "LivingPet-v1.1.0-arm64.apk").apply {
      writeBytes("APK_PAYLOAD_BYTES".toByteArray(Charsets.UTF_8))
    }
    try {
      val actualHash = com.manas.livingpet.update.UpdateManager.computeSha256(dummyApk)
      val sumsContent =
        """
        0000000000000000000000000000000000000000000000000000000000000000  other-file.zip
        $actualHash  LivingPet-v1.1.0-arm64.apk
        """.trimIndent()
      assertEquals(
        actualHash,
        com.manas.livingpet.update.UpdateManager.parseSha256ForAsset(sumsContent, "LivingPet-v1.1.0-arm64.apk"),
      )

      // FileProvider must resolve URI cleanly for downloaded APK inside Download/
      val contentUri =
        androidx.core.content.FileProvider.getUriForFile(
          context,
          "${context.packageName}.fileprovider",
          dummyApk,
        )
      assertTrue(contentUri.toString().contains("ota_downloads"))
      assertTrue(contentUri.toString().endsWith("LivingPet-v1.1.0-arm64.apk"))
    } finally {
      dummyApk.delete()
    }

    // 4. Channel persistence and manifest REQUEST_INSTALL_PACKAGES declaration
    val mgr = com.manas.livingpet.update.UpdateManager.getInstance(context)
    mgr.setChannel(com.manas.livingpet.update.UpdateChannel.INCLUDE_PRERELEASES)
    assertEquals(com.manas.livingpet.update.UpdateChannel.INCLUDE_PRERELEASES, mgr.uiState.value.channel)
    mgr.setChannel(com.manas.livingpet.update.UpdateChannel.STABLE_ONLY)
    assertEquals(com.manas.livingpet.update.UpdateChannel.STABLE_ONLY, mgr.uiState.value.channel)

    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        android.content.pm.PackageManager.GET_PERMISSIONS,
      )
    assertTrue(
      pkgInfo.requestedPermissions?.contains(android.Manifest.permission.REQUEST_INSTALL_PACKAGES) == true,
    )
  }

  @Test
  fun `pet store favorites, permission prompt tracking, and api-key-free backup restore work cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PetStoreManager.getInstance(context)
    val secretGem = "AIzaSySecretGeminiKey99887766"
    val secretGroq = "gsk_SecretGroqKey1122334455"

    try {
      store.setGeminiApiKey(secretGem)
      store.setGroqApiKey(secretGroq)
      store.selectWidgetPet(PetStoreManager.BUILT_IN_CYBER_FOX_ID)
      store.selectFloatedPet(PetStoreManager.BUILT_IN_PULSE_BOT_ID)
      store.toggleFavoritePet(PetStoreManager.BUILT_IN_CYBER_FOX_ID)
      assertTrue(store.isFavoritePet(PetStoreManager.BUILT_IN_CYBER_FOX_ID))

      assertFalse(store.hasPromptedRuntimePermissions())
      store.markRuntimePermissionsPrompted()
      assertTrue(store.hasPromptedRuntimePermissions())

      val exported = store.exportBackupJson("INCLUDE_PRERELEASES")
      assertFalse(exported.contains(secretGem))
      assertFalse(exported.contains(secretGroq))
      assertTrue(exported.contains(PetStoreManager.BUILT_IN_CYBER_FOX_ID))
      assertTrue(store.saveQuickBackupSnapshot("INCLUDE_PRERELEASES"))
      assertTrue(store.hasQuickBackup.value)

      // Mutate selections, then restore snapshot
      store.selectWidgetPet(PetStoreManager.BUILT_IN_PET_ID)
      store.toggleFavoritePet(PetStoreManager.BUILT_IN_CYBER_FOX_ID)
      assertFalse(store.isFavoritePet(PetStoreManager.BUILT_IN_CYBER_FOX_ID))

      val restored = store.restoreQuickBackupSnapshot().getOrThrow()
      assertEquals(PetStoreManager.BUILT_IN_CYBER_FOX_ID, restored.widgetPetId)
      assertEquals(PetStoreManager.BUILT_IN_PULSE_BOT_ID, restored.floatedPetId)
      assertEquals(1, restored.restoredFavoritesCount)
      assertTrue(store.isFavoritePet(PetStoreManager.BUILT_IN_CYBER_FOX_ID))
    } finally {
      store.setGeminiApiKey("")
      store.setGroqApiKey("")
    }
  }

  @Test
  fun `widget sync coalesces rapid duplicate pushes and skips redundant cycles`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.manas.livingpet.widget.WidgetSyncHelper.resetSyncThrottleForTest()

    com.manas.livingpet.widget.WidgetSyncHelper.syncEntireEcosystem(context, forceMorph = false, immediate = false)
    val countAfterFirst = com.manas.livingpet.widget.WidgetSyncHelper.executedWidgetPushCountForTest
    assertEquals(1, countAfterFirst)

    // Repeat identical state within 350ms -> coalesced/skipped cleanly
    com.manas.livingpet.widget.WidgetSyncHelper.syncEntireEcosystem(context, forceMorph = false, immediate = false)
    com.manas.livingpet.widget.WidgetSyncHelper.syncEntireEcosystem(context, forceMorph = false, immediate = false)
    assertEquals(1, com.manas.livingpet.widget.WidgetSyncHelper.executedWidgetPushCountForTest)
    assertTrue(com.manas.livingpet.widget.WidgetSyncHelper.coalescedSkipCountForTest >= 2)

    // Interactive immediate push still executes right away
    com.manas.livingpet.widget.WidgetSyncHelper.syncEntireEcosystem(context, forceMorph = true, immediate = false)
    assertEquals(2, com.manas.livingpet.widget.WidgetSyncHelper.executedWidgetPushCountForTest)
    com.manas.livingpet.widget.WidgetSyncHelper.resetSyncThrottleForTest()
  }

  @Test
  fun `battery reader emits subtle plug, unplug, and low-battery micro reactions with cooldown`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bus = com.manas.livingpet.core.GlobalPetStateBus.getInstance(context)
    bus.forceClearReaction(10_000L)
    bus.updateTelemetry(
      telemetryEmotion = "IDLE",
      batteryPct = 50,
      tempC = 31.0f,
      isCharging = false,
      statusLine = "Calm",
      nowMs = 10_000L,
    )

    val chargingIntent =
      android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).apply {
        putExtra(android.os.BatteryManager.EXTRA_LEVEL, 52)
        putExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        putExtra(android.os.BatteryManager.EXTRA_PLUGGED, android.os.BatteryManager.BATTERY_PLUGGED_USB)
        putExtra(android.os.BatteryManager.EXTRA_STATUS, android.os.BatteryManager.BATTERY_STATUS_CHARGING)
        putExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 315)
        putExtra(android.os.BatteryManager.EXTRA_VOLTAGE, 4100)
      }
    com.manas.livingpet.sensors.BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(
      context = context,
      batteryIntent = chargingIntent,
      nowMs = 20_000L,
    )
    assertEquals("PLAYFUL", bus.state.value.activeReactionEmotion)

    bus.forceClearReaction(25_000L)
    val lowBatteryIntent =
      android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).apply {
        putExtra(android.os.BatteryManager.EXTRA_LEVEL, 18)
        putExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        putExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0)
        putExtra(android.os.BatteryManager.EXTRA_STATUS, android.os.BatteryManager.BATTERY_STATUS_DISCHARGING)
        putExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 305)
        putExtra(android.os.BatteryManager.EXTRA_VOLTAGE, 3700)
      }
    com.manas.livingpet.sensors.BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(
      context = context,
      batteryIntent = lowBatteryIntent,
      forceUnplugged = true,
      nowMs = 30_000L,
    )
    // Unplug transition triggers CURIOUS micro-reaction first
    assertEquals("CURIOUS", bus.state.value.activeReactionEmotion)
    bus.forceClearReaction(35_000L)
  }

  @Test
  fun `logcat report export redacts api secrets and ota manager cleans partial apks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val logMgr = com.manas.livingpet.diagnostics.AppLogcatManager.getInstance(context)
    val fakeEntry =
      com.manas.livingpet.diagnostics.LogEntry(
        id = 1L,
        timestamp = "12-20 06:00:00.000",
        level = com.manas.livingpet.diagnostics.LogLevel.ERROR,
        tag = "ByokClient",
        message = "Auth header failed for AIzaSyLeakToken12345678 and gsk_LeakGroq987654321",
        rawLine = "",
      )
    val report = logMgr.exportRedactedReport(listOf(fakeEntry), appVersion = "0.1.0", modeLabel = "ERRORS_ONLY")
    assertTrue(report.contains("# Living Pet Diagnostics Logcat Export (Redacted)"))
    assertFalse(report.contains("AIzaSyLeakToken12345678"))
    assertFalse(report.contains("gsk_LeakGroq987654321"))

    val downloadsDir = com.manas.livingpet.update.UpdateManager.getOtaDownloadsDir(context)
    val stalePart = java.io.File(downloadsDir, "LivingPet-v0.2.0-arm64.apk.part").apply { writeText("partial") }
    val staleTarget = java.io.File(downloadsDir, "LivingPet-v0.2.0-arm64.apk").apply { writeText("corrupt") }
    val updateMgr = com.manas.livingpet.update.UpdateManager.getInstance(context)
    val removedCount = updateMgr.deletePartialApks(staleTarget)
    assertTrue(removedCount >= 2)
    assertFalse(stalePart.exists())
    assertFalse(staleTarget.exists())
  }

  @Test
  fun `cactus storage check, sha256 verification, and byok cloud fallback behave safely`() = kotlinx.coroutines.test.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val modelMgr = com.manas.livingpet.brain.CactusModelManager.getInstance(context)
    val tempAsset = java.io.File(modelMgr.cactusDir, "test_sha.bin").apply {
      parentFile?.mkdirs()
      writeBytes("living_pet_sha_payload".toByteArray(Charsets.UTF_8))
    }
    try {
      assertFalse(modelMgr.verifyFileSha256(tempAsset, "0000000000000000000000000000000000000000000000000000000000000000"))
      // Mismatch deletes corrupt file automatically
      assertFalse(tempAsset.exists())
      val status = modelMgr.verifyReadiness()
      assertEquals(com.manas.livingpet.brain.CactusModelManager.REQUIRED_STORAGE_BYTES, status.requiredStorageBytes)
    } finally {
      tempAsset.delete()
    }

    val brain =
      com.manas.livingpet.brain.CactusDaemonBrain(
        context = context,
        modelManager = modelMgr,
        cloudKeyProvider = { "AIzaFakeKey" to "" },
        cloudDecisionFetcher = { _, _, _ ->
          com.manas.livingpet.brain.AiNeonPetGenerator.ProviderTextResult(
            providerLabel = "Gemini",
            content = """{"act":"HAPPY","dE":0.04,"dA":0.05,"int":0.82,"line":"Cloud fallback purring nicely."}""",
          )
        },
      )
    val eval =
      brain.decideWithMode(
        snapshot =
          com.manas.livingpet.core.EnvironmentSnapshot(
            hr = 14,
            lux = 320f,
            bat = 84,
            chg = false,
            chargeWatts = 0f,
            tempC = 31.2f,
            scrMin = 15,
            appCat = "PRODUCTIVITY",
            steps1h = 120,
            idleMin = 5,
            prevMood = "IDLE",
          ),
        state = com.manas.livingpet.core.PetStateVector(),
        habitHint = null,
        isBackgroundTick = false,
      )
    assertTrue(eval.engineUsed.contains("CLOUD BYOK"))
    assertEquals(com.manas.livingpet.core.PetAction.HAPPY, eval.decision.act)
  }

  @Test
  fun `launcher refresh policy detects OEMs, pauses when screen off, and schedules non-wakeup revert alarms`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    assertEquals(
      com.manas.livingpet.widget.OemLauncherFamily.OXYGEN_OS,
      com.manas.livingpet.widget.LauncherRefreshPolicy.detectOemFamily(manufacturer = "OnePlus", brand = "OnePlus"),
    )
    assertEquals(
      com.manas.livingpet.widget.OemLauncherFamily.HYPER_OS,
      com.manas.livingpet.widget.LauncherRefreshPolicy.detectOemFamily(manufacturer = "Xiaomi", brand = "POCO"),
    )
    assertEquals(
      com.manas.livingpet.widget.OemLauncherFamily.ONE_UI,
      com.manas.livingpet.widget.LauncherRefreshPolicy.detectOemFamily(manufacturer = "samsung", brand = "samsung"),
    )
    assertEquals(
      com.manas.livingpet.widget.OemLauncherFamily.STANDARD_ANDROID,
      com.manas.livingpet.widget.LauncherRefreshPolicy.detectOemFamily(manufacturer = "Google", brand = "google"),
    )

    val screenOffDecision =
      com.manas.livingpet.widget.LauncherRefreshPolicy.evaluateBackgroundRefresh(
        elapsedSinceLastPushMs = 1_000L,
        isScreenInteractive = false,
        isQuietHoursActive = false,
        placedWidgetCount = 2,
        family = com.manas.livingpet.widget.OemLauncherFamily.OXYGEN_OS,
      )
    assertEquals(
      com.manas.livingpet.widget.LauncherRefreshPolicy.SCREEN_OFF_FLIP_INTERVAL_MS,
      screenOffDecision.flipIntervalMs,
    )
    assertTrue(screenOffDecision.shouldSkipBackgroundPush)

    com.manas.livingpet.widget.WidgetSyncHelper.scheduleResettable10sRevert(
      context,
      System.currentTimeMillis() + 10_000L,
    )
    assertTrue(com.manas.livingpet.widget.WidgetSyncHelper.isLastScheduledRevertNonWakeupForTest())
    com.manas.livingpet.widget.WidgetSyncHelper.cancelPendingRevert(context)

    val phonePad =
      com.manas.livingpet.widget.WidgetSyncHelper.computeAdaptiveWidgetPaddingPx(
        context = context,
        kind = com.manas.livingpet.widget.WidgetKind.HABITAT_3X2,
      )
    assertTrue(phonePad >= 1)
  }

  @Test
  fun `quiet hours wrap-around schedule and shareable theme bundle export-import work without exposing keys`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PetStoreManager.getInstance(context)
    val fakeGemKey = "AIza" + "ShouldNeverExportInThemes99"
    store.setGeminiApiKey(fakeGemKey)
    store.setHapticFeedbackEnabled(false)
    store.setQuietHoursEnabled(true)
    store.setQuietHoursSchedule(startHour = 22, endHour = 7)
    store.toggleFavoritePet(PetStoreManager.BUILT_IN_CYBER_FOX_ID)

    assertTrue(PetStoreManager.isHourInQuietWindow(hour = 23, startHour = 22, endHour = 7, enabled = true))
    assertTrue(PetStoreManager.isHourInQuietWindow(hour = 6, startHour = 22, endHour = 7, enabled = true))
    assertFalse(PetStoreManager.isHourInQuietWindow(hour = 14, startHour = 22, endHour = 7, enabled = true))

    val exportedJson = store.exportShareableThemesJson()
    assertFalse(exportedJson.contains(fakeGemKey))
    assertTrue(exportedJson.contains("quietHoursEnabled"))

    // Reset preferences and verify import restores them cleanly
    store.setQuietHoursEnabled(false)
    store.setHapticFeedbackEnabled(true)
    store.setQuietHoursSchedule(startHour = 21, endHour = 8)
    val importResult = store.importShareableThemesJson(exportedJson)
    assertTrue(importResult.isSuccess)
    assertTrue(store.quietHoursEnabled.value)
    assertFalse(store.hapticFeedbackEnabled.value)
    assertEquals(22, store.quietHoursStartHour.value)
    assertEquals(7, store.quietHoursEndHour.value)

    store.setGeminiApiKey("")
    store.setQuietHoursEnabled(false)
    store.setHapticFeedbackEnabled(true)
  }

  @Test
  fun `local habit engine tracks charging sessions, streaks, and redacted github issue url`() = kotlinx.coroutines.test.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = com.manas.livingpet.memory.LocalHabitEngine.getInstance(context)
    val dayOneMs = 1_735_000_000_000L
    val dayTwoMs = dayOneMs + 24L * 60L * 60L * 1000L

    engine.recordInteraction("HEAD_PAT", batteryPct = 72, nowMs = dayOneMs)
    val streakSnap = engine.recordInteraction("FEED", batteryPct = 74, nowMs = dayTwoMs)
    assertTrue(streakSnap.interactionStreakDays >= 1)
    assertTrue(streakSnap.totalInteractions >= 2)
    assertTrue(streakSnap.auraBoostLevel > 0f)

    val chargedSnap =
      engine.recordChargingSample(
        isCharging = true,
        batteryPct = 44,
        chargeWatts = 45.0f,
        nowMs = dayTwoMs + 3_600_000L,
      )
    assertTrue(chargedSnap.chargeSessionCount >= 1)
    assertTrue(chargedSnap.typicalChargeHour != null)

    val logMgr = com.manas.livingpet.diagnostics.AppLogcatManager.getInstance(context)
    val fakeKey = "gsk_" + "IssueUrlRedactionCheck88"
    val warnEntry =
      com.manas.livingpet.diagnostics.LogEntry(
        id = 77L,
        timestamp = "12-21 10:00:00.000",
        level = com.manas.livingpet.diagnostics.LogLevel.WARN,
        tag = "WidgetWatchdog",
        message = "Stalled binding retry after $fakeKey",
        rawLine = "",
      )
    val issueUrl =
      logMgr.buildPrefilledGitHubIssueUrl(
        filteredEntries = listOf(warnEntry),
        appVersion = "0.2.0",
        modeLabel = "WARN_PLUS",
        previousCrashSummary = "Minor watchdog retry",
      )
    assertTrue(issueUrl.startsWith("https://github.com/Always-Possible/LivingPet/issues/new"))
    assertFalse(issueUrl.contains(fakeKey))
  }

  @Test
  fun `network resilience backoff, metered guard, offline queue, and graceful byok fallback behave safely`() =
    kotlinx.coroutines.test.runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      try {
        // 1. Exponential backoff progression + cap
        assertEquals(800L, com.manas.livingpet.core.NetworkResiliencePolicy.computeBackoffDelayMs(0))
        assertEquals(1_600L, com.manas.livingpet.core.NetworkResiliencePolicy.computeBackoffDelayMs(1))
        assertEquals(3_200L, com.manas.livingpet.core.NetworkResiliencePolicy.computeBackoffDelayMs(2))
        assertEquals(6_400L, com.manas.livingpet.core.NetworkResiliencePolicy.computeBackoffDelayMs(3))
        assertEquals(8_000L, com.manas.livingpet.core.NetworkResiliencePolicy.computeBackoffDelayMs(5))

        assertTrue(
          com.manas.livingpet.core.NetworkResiliencePolicy.isTransientNetworkException(
            java.net.UnknownHostException("offline host"),
          ),
        )
        assertTrue(
          com.manas.livingpet.core.NetworkResiliencePolicy.isTransientNetworkException(
            java.net.SocketTimeoutException("Read timed out"),
          ),
        )

        // 2. Metered cellular guard vs user toggle & bypass
        com.manas.livingpet.core.NetworkResiliencePolicy.setAllowMeteredDownloads(context, false)
        com.manas.livingpet.core.NetworkResiliencePolicy.setNetworkStateOverrideForTest(
          com.manas.livingpet.core.NetworkConnectionState(
            isConnected = true,
            isMetered = true,
            isCellular = true,
            transportLabel = "Mobile Data (Metered)",
          ),
        )
        assertTrue(
          com.manas.livingpet.core.NetworkResiliencePolicy.shouldPromptBeforeLargeDownload(
            context = context,
            bypassPromptOnce = false,
          ),
        )
        assertFalse(
          com.manas.livingpet.core.NetworkResiliencePolicy.shouldPromptBeforeLargeDownload(
            context = context,
            bypassPromptOnce = true,
          ),
        )
        com.manas.livingpet.core.NetworkResiliencePolicy.setAllowMeteredDownloads(context, true)
        assertFalse(
          com.manas.livingpet.core.NetworkResiliencePolicy.shouldPromptBeforeLargeDownload(
            context = context,
            bypassPromptOnce = false,
          ),
        )

        // 3. Offline AI generator fallback queues cleanly instead of throwing
        com.manas.livingpet.core.NetworkResiliencePolicy.clearOfflineQueueForTest()
        val offlineGen =
          com.manas.livingpet.brain.AiNeonPetGenerator.generateCustomNeonPet(
            prompt = "cyber fox",
            geminiApiKey = "AIzaOfflineTestKey123",
            groqApiKey = "",
            isOnline = false,
          )
        assertTrue(offlineGen.engineLabel.startsWith("LOCAL OFFLINE"))
        assertTrue(offlineGen.frames.isNotEmpty())
        assertEquals(1, com.manas.livingpet.core.NetworkResiliencePolicy.offlineQueueCount.value)

        // 4. CactusDaemonBrain queues BRAIN_SYNC and falls back when offline
        com.manas.livingpet.core.NetworkResiliencePolicy.setNetworkStateOverrideForTest(
          com.manas.livingpet.core.NetworkConnectionState(
            isConnected = false,
            isMetered = false,
            isCellular = false,
            transportLabel = "Offline",
          ),
        )
        val modelMgr = com.manas.livingpet.brain.CactusModelManager.getInstance(context)
        val brain =
          com.manas.livingpet.brain.CactusDaemonBrain(
            context = context,
            modelManager = modelMgr,
            cloudKeyProvider = { "AIzaOfflineKey" to "" },
          )
        val eval =
          brain.decideWithMode(
            snapshot =
              com.manas.livingpet.core.EnvironmentSnapshot(
                hr = 15,
                lux = 220f,
                bat = 68,
                chg = false,
                chargeWatts = 0f,
                tempC = 32.0f,
                scrMin = 4,
                appCat = "TOOLS",
                steps1h = 50,
                idleMin = 0,
                prevMood = "IDLE",
              ),
            state = com.manas.livingpet.core.PetStateVector(),
            habitHint = null,
            isBackgroundTick = false,
          )
        assertEquals(com.manas.livingpet.brain.DeterministicFallbackBrain.ENGINE_FALLBACK, eval.engineUsed)
        assertEquals(2, com.manas.livingpet.core.NetworkResiliencePolicy.offlineQueueCount.value)

        // 5. Drains queue automatically once network recovers
        com.manas.livingpet.core.NetworkResiliencePolicy.setNetworkStateOverrideForTest(
          com.manas.livingpet.core.NetworkConnectionState(isConnected = true, isMetered = false),
        )
        val drained = com.manas.livingpet.core.NetworkResiliencePolicy.drainOfflineQueueIfOnline(context)
        assertEquals(2, drained.size)
        assertEquals(0, com.manas.livingpet.core.NetworkResiliencePolicy.offlineQueueCount.value)

        // 6. Content-Range parsing + cancel cleans .part files cleanly
        assertEquals(1048576L, com.manas.livingpet.update.UpdateManager.parseContentRangeTotal("bytes 524288-1048575/1048576"))
        val downloadsDir = com.manas.livingpet.update.UpdateManager.getOtaDownloadsDir(context)
        val partFile = java.io.File(downloadsDir, "LivingPet-v9.9.9-arm64.apk.part").apply { writeText("partial-apk") }
        val updateMgr = com.manas.livingpet.update.UpdateManager.getInstance(context)
        updateMgr.cancelDownload()
        assertFalse(partFile.exists())

        val modelPart = java.io.File(modelMgr.cactusDir, "${modelMgr.modelFile.name}.part")
          .apply {
            parentFile?.mkdirs()
            writeText("partial-model")
          }
        modelMgr.cancelDownload()
        assertFalse(modelPart.exists())
      } finally {
        com.manas.livingpet.core.NetworkResiliencePolicy.setNetworkStateOverrideForTest(null)
        com.manas.livingpet.core.NetworkResiliencePolicy.setAllowMeteredDownloads(context, false)
        com.manas.livingpet.core.NetworkResiliencePolicy.clearOfflineQueueForTest()
      }
    }

  @Test
  fun `boot receiver and floating overlay service handle locked boot, overlay restrictions, and teardown cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val receiver = com.manas.livingpet.core.BootReceiver()
    val userManager = context.getSystemService(Context.USER_SERVICE) as android.os.UserManager
    val shadowUserManager = org.robolectric.Shadows.shadowOf(userManager)

    try {
      // 1. Untrusted action and locked direct-boot state are ignored cleanly
      receiver.onReceive(context, android.content.Intent("com.example.UNTRUSTED_BOOT"))
      receiver.onReceive(context, android.content.Intent(android.content.Intent.ACTION_LOCKED_BOOT_COMPLETED))

      shadowUserManager.setUserUnlocked(false)
      receiver.onReceive(context, android.content.Intent(android.content.Intent.ACTION_BOOT_COMPLETED))
      assertFalse(com.manas.livingpet.overlay.FloatingCharacterService.isRunning.value)

      // 2. Unlocked boot enters grace period & enqueues deferred WorkManager sync instead of synchronous T+0 start
      com.manas.livingpet.core.DeviceHealthGuard.clearBootGracePeriod(context)
      val shadowApp = org.robolectric.Shadows.shadowOf(context.applicationContext as android.app.Application)
      shadowApp.clearStartedServices()
      shadowUserManager.setUserUnlocked(true)
      receiver.onReceive(context, android.content.Intent(android.content.Intent.ACTION_BOOT_COMPLETED))
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      assertTrue(com.manas.livingpet.core.DeviceHealthGuard.isWithinBootGracePeriod(context))
      assertEquals(null, shadowApp.nextStartedService)
      val bootInfos =
        androidx.work.WorkManager.getInstance(context)
          .getWorkInfosForUniqueWork(com.manas.livingpet.sensors.BootDeferredSyncWorker.UNIQUE_POST_BOOT_WORK)
          .get()
      assertTrue(bootInfos.isNotEmpty())

      // 3. Pause Monitor Service persists across non-user start/promotion calls until user resumes
      com.manas.livingpet.sensors.EnvironmentMonitorService.stop(context, userInitiated = true)
      assertTrue(com.manas.livingpet.sensors.EnvironmentMonitorService.isUserPaused(context))
      shadowApp.clearStartedServices()
      com.manas.livingpet.sensors.EnvironmentMonitorService.start(context, userInitiated = false)
      com.manas.livingpet.sensors.EnvironmentMonitorService.retryForegroundPromotion(context)
      assertFalse(com.manas.livingpet.sensors.EnvironmentMonitorService.isRunning.value)
      assertEquals(null, shadowApp.nextStartedService)

      // 4. Native AppWidgetProviders defer monitor warmup onEnabled and handle empty onUpdate safely
      val habitatWidget = com.manas.livingpet.widget.PetWidgetProvider()
      val transparentWidget = com.manas.livingpet.widget.TransparentPetWidgetProvider()
      val mgr = android.appwidget.AppWidgetManager.getInstance(context)
      habitatWidget.onEnabled(context)
      transparentWidget.onEnabled(context)
      habitatWidget.onUpdate(context, mgr, intArrayOf())
      transparentWidget.onUpdate(context, mgr, intArrayOf())
      assertEquals(null, shadowApp.nextStartedService)
      assertEquals("Always-Possible", com.manas.livingpet.update.UpdateManager.GITHUB_OWNER)
      assertEquals(
        "https://api.github.com/repos/Always-Possible/LivingPet/releases",
        com.manas.livingpet.update.UpdateManager.GITHUB_RELEASES_API_URL,
      )

      // 5. FloatingCharacterService without overlay permission stops cleanly & tears down onTimeout/onDestroy
      val serviceController =
        org.robolectric.Robolectric.buildService(com.manas.livingpet.overlay.FloatingCharacterService::class.java)
      val service = serviceController.create().get()
      val startResult =
        service.onStartCommand(
          android.content.Intent(context, com.manas.livingpet.overlay.FloatingCharacterService::class.java).apply {
            action = com.manas.livingpet.overlay.FloatingCharacterService.ACTION_START
          },
          0,
          1,
        )
      assertEquals(android.app.Service.START_NOT_STICKY, startResult)
      assertFalse(com.manas.livingpet.overlay.FloatingCharacterService.isRunning.value)

      service.onTimeout(1, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
      assertFalse(com.manas.livingpet.overlay.FloatingCharacterService.isRunning.value)
      serviceController.destroy()
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    } finally {
      shadowUserManager.setUserUnlocked(true)
      com.manas.livingpet.core.DeviceHealthGuard.clearBootGracePeriod(context)
      com.manas.livingpet.sensors.EnvironmentMonitorService.clearQuotaCooldownForTest(context)
    }
  }

  @Test
  fun `ota manager handles unknown sources permission return auto-install and missing or partial apk cleanup cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val shadowApp = org.robolectric.Shadows.shadowOf(context.applicationContext as android.app.Application)
    val shadowPm = org.robolectric.Shadows.shadowOf(context.packageManager)
    val mgr = com.manas.livingpet.update.UpdateManager.getInstance(context)
    val downloadsDir = com.manas.livingpet.update.UpdateManager.getOtaDownloadsDir(context)
    val verifiedApk = java.io.File(downloadsDir, "LivingPet-v1.5.0-arm64.apk").apply {
      writeBytes("VERIFIED_OTA_APK_PAYLOAD".toByteArray(Charsets.UTF_8))
    }
    val stalePart = java.io.File(downloadsDir, "LivingPet-v1.5.0-arm64.apk.part").apply {
      writeText("stale-partial-bytes")
    }

    try {
      // 1. Refresh partial bytes detection & clean up partial files
      mgr.refreshPartialBytesState()
      assertTrue(mgr.uiState.value.resumablePartialBytes > 0L)
      mgr.cancelDownload()
      assertFalse(stalePart.exists())
      assertEquals(0L, mgr.uiState.value.resumablePartialBytes)

      // 2. When canRequestPackageInstalls == false, launchApkInstaller requests Settings permission
      val sha = com.manas.livingpet.update.UpdateManager.computeSha256(verifiedApk)
      mgr.seedVerifiedApkForTest(verifiedApk, sha)
      shadowApp.clearNextStartedActivities()
      shadowPm.setCanRequestPackageInstalls(false)
      val permResult = mgr.launchApkInstaller(verifiedApk)
      assertEquals(com.manas.livingpet.update.InstallLaunchResult.RequestedUnknownSourcesPermission, permResult)
      assertTrue(mgr.uiState.value.needsUnknownAppSourcesPermission)
      val permIntent = shadowApp.nextStartedActivity
      assertEquals(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, permIntent?.action)

      // 3. Returning without granting keeps needsUnknownAppSourcesPermission true and surfaces guidance
      mgr.onAppResumed()
      assertTrue(mgr.uiState.value.needsUnknownAppSourcesPermission)

      // 4. Returning AFTER granting unknown-sources permission auto-launches package installer
      shadowApp.clearNextStartedActivities()
      shadowPm.setCanRequestPackageInstalls(true)
      mgr.onAppResumed()
      assertFalse(mgr.uiState.value.needsUnknownAppSourcesPermission)
      val installIntent = shadowApp.nextStartedActivity
      assertEquals(android.content.Intent.ACTION_VIEW, installIntent?.action)
      assertEquals("application/vnd.android.package-archive", installIntent?.type)
      assertTrue(installIntent?.data?.toString()?.endsWith("LivingPet-v1.5.0-arm64.apk") == true)

      // 5. Missing APK fails gracefully and clears verifiedApkFile
      verifiedApk.delete()
      val missingRes = mgr.launchApkInstaller(verifiedApk)
      assertTrue(missingRes is com.manas.livingpet.update.InstallLaunchResult.Failed)
      assertEquals(null, mgr.uiState.value.verifiedApkFile)
    } finally {
      mgr.seedVerifiedApkForTest(null, null)
      shadowPm.setCanRequestPackageInstalls(false)
      verifiedApk.delete()
      stalePart.delete()
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }
  }
}
