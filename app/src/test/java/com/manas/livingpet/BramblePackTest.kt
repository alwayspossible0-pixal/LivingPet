package com.manas.livingpet

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Column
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
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.PreviewViewMode
import com.manas.livingpet.core.SysfsTelemetry
import com.manas.livingpet.floating.BrambleBitmapRenderer
import com.manas.livingpet.floating.BramblePackLoader
import com.manas.livingpet.floating.BrambleStateKey
import com.manas.livingpet.floating.FloatingPackBundleLoader
import com.manas.livingpet.floating.FloatingPackStateKey
import com.manas.livingpet.floating.FloatingRigFormat
import com.manas.livingpet.floating.FloatingRigRepository
import com.manas.livingpet.floating.SvgStateCanvasRenderer
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.ui.PetPreviewTab
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.LivingPetTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BramblePackTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `bramble bundled asset pack has all 10 verified states, svg files, 16x16 grids, and bubble clearance`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val doc = BramblePackLoader.loadDocument(context)

    assertEquals("bramble", doc.id)
    assertEquals(120, doc.fpsCap)
    assertEquals(10, doc.states.size)

    val expectedKeys =
      listOf(
        "idle",
        "thinking",
        "working",
        "notification",
        "attention",
        "error",
        "sleeping",
        "tapLeft",
        "tapRight",
        "tickle",
      )
    assertEquals(expectedKeys.toSet(), doc.states.map { it.key }.toSet())

    doc.states.forEach { state ->
      assertTrue("${state.key} missing statusLine", state.statusLine.isNotBlank())
      assertFalse("${state.key} reported geometric clipping", state.verification.clipped)
      assertTrue(
        "${state.key} bubble clearance too tight (${state.verification.bubbleClearanceWithBobPx})",
        state.verification.bubbleClearanceWithBobPx >= 14f,
      )
      assertTrue(
        "${state.key} dark contrast < 4.5 (${state.verification.accentVsDarkContrast})",
        state.verification.accentVsDarkContrast >= 4.5f,
      )
      assertEquals(16, state.pixelGrid16x16.size)
      assertTrue(state.pixelGrid16x16.all { it.length == 16 })
      assertEquals(16.667, state.motionCurve.fps60.frameIntervalMs, 0.05)
      assertEquals(8.333, state.motionCurve.fps120.frameIntervalMs, 0.05)

      val svgText =
        context.assets.open("${BramblePackLoader.ASSET_PACK_DIR}/${state.svgFile}").bufferedReader().use {
          it.readText()
        }
      assertTrue(svgText.contains("""viewBox="0 0 260 260""""))
    }

    val parsedBundle = FloatingPackBundleLoader.loadBuiltInBrambleBundle(context)
    assertEquals(10, parsedBundle.svgDocs.size)
    BrambleStateKey.entries.forEach { stateKey ->
      val packKey = FloatingPackStateKey.fromWireKey(stateKey.wireKey)!!
      val svgDoc = parsedBundle.svgDocs[packKey]
      assertNotNull("Expected parsed SVG document for ${stateKey.wireKey}", svgDoc)
      val svgBmp = SvgStateCanvasRenderer.renderStateBitmap(
        fromDoc = svgDoc!!,
        toDoc = svgDoc,
        blendAlpha = 1f,
        statusLine = stateKey.defaultStatusLine,
        accentHex = stateKey.defaultAccentHex,
        bobOffsetViewBoxPx = 2f,
        tiltDeg = 0f,
        squashX = 1f,
        squashY = 1f,
        sizePx = 128,
        showSpeechBubble = true,
      )
      assertEquals(128, svgBmp.width)
      assertEquals(0, AndroidColor.alpha(svgBmp.getPixel(0, 0)))
      svgBmp.recycle()
    }
  }

  @Test
  fun `bramble seeds into floating store vault isolated from home widgets and renders transparent overlay frames`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val widgetStore = PetStoreManager.getInstance(context)
    val floatingRepo = FloatingRigRepository.getInstance(context)

    val brambleRig = floatingRepo.uiState.value.rigs.firstOrNull { it.id == FloatingRigRepository.STARTER_BRAMBLE_ID }
    assertNotNull(brambleRig)
    assertEquals(FloatingRigFormat.SVG_PACK, brambleRig!!.format)
    assertTrue(brambleRig.isInstalled && brambleRig.isBuiltIn)
    assertFalse(widgetStore.widgetPets.value.any { it.id == FloatingRigRepository.STARTER_BRAMBLE_ID })

    assertTrue(floatingRepo.activateRig(FloatingRigRepository.STARTER_BRAMBLE_ID))
    assertEquals(FloatingRigRepository.STARTER_BRAMBLE_ID, floatingRepo.activeRig.value?.id)

    val doc = BramblePackLoader.loadDocument(context)
    BrambleStateKey.entries.forEach { stateKey ->
      val bmp =
        BrambleBitmapRenderer.renderFrameBitmap(
          stateKey = stateKey,
          stateEntry = BramblePackLoader.stateEntryFor(doc, stateKey),
          phaseRadians = 0.7f,
          sizePx = 128,
          showSpeechBubble = true,
        )
      assertEquals(128, bmp.width)
      assertEquals(128, bmp.height)
      // Corners stay strictly transparent for borderless Floating Overlay placement
      assertEquals(0, AndroidColor.alpha(bmp.getPixel(0, 0)))
      assertEquals(0, AndroidColor.alpha(bmp.getPixel(127, 127)))
      bmp.recycle()
    }
  }

  @Test
  fun `floated mode renders bramble speech bubble clear of sprite and switches across tapLeft, tapRight, tickle, and 10 states`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val floatingRepo = FloatingRigRepository.getInstance(context)
    val brambleRig = floatingRepo.uiState.value.rigs.first { it.id == FloatingRigRepository.STARTER_BRAMBLE_ID }
    val samplePet = PetStoreManager.BUILT_IN_CYBER_CAT

    composeTestRule.setContent {
      LivingPetTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          PetPreviewTab(
            previewViewMode = PreviewViewMode.FLOATED,
            petState = PetStateVector(energy = 0.85f),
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
            activeFloatingRig = brambleRig,
            onOpenFloatingStore = {},
            onTriggerFloatingEmotion = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    val bubbleNode = composeTestRule.onNodeWithTag("bramble_speech_bubble", useUnmergedTree = true).assertIsDisplayed()
    val spriteNode = composeTestRule.onNodeWithTag("bramble_canvas_sprite", useUnmergedTree = true).assertIsDisplayed()
    val bubbleBounds = bubbleNode.getUnclippedBoundsInRoot()
    val spriteBounds = spriteNode.getUnclippedBoundsInRoot()
    assertTrue(
      "Expected speech bubble bottom (${bubbleBounds.bottom}) <= sprite canvas top (${spriteBounds.top})",
      bubbleBounds.bottom <= spriteBounds.top,
    )

    // Left / right interactive tap zones
    composeTestRule.onNodeWithTag("zone_bramble_tap_left", useUnmergedTree = true).performClick()
    composeTestRule.onNodeWithTag("bramble_speech_bubble", useUnmergedTree = true)
      .assertTextContains("left boop", substring = true, ignoreCase = true)

    composeTestRule.onNodeWithTag("zone_bramble_tap_right", useUnmergedTree = true).performClick()
    composeTestRule.onNodeWithTag("bramble_speech_bubble", useUnmergedTree = true)
      .assertTextContains("Right-ear scritch", substring = true, ignoreCase = true)

    // Explicit 10-state trigger chips
    composeTestRule.onNodeWithTag("bramble_state_trigger_bar").performScrollTo()
    composeTestRule.onNodeWithTag("btn_bramble_state_tickle")
      .performScrollTo()
      .performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("bramble_speech_bubble", useUnmergedTree = true)
      .assertTextContains("ticklish", substring = true, ignoreCase = true)

    composeTestRule.onNodeWithTag("btn_bramble_state_sleeping")
      .performScrollTo()
      .performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("bramble_speech_bubble", useUnmergedTree = true)
      .assertTextContains("soft moss", substring = true, ignoreCase = true)
  }
}
