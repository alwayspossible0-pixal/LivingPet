/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / Unified Floated Character Pack Preview Stage (Zero EGL / Zero Rive)
 */
package com.manas.livingpet.floating

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.manas.livingpet.core.PetAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Unified software stage for Floated Mode preview & Floating Store thumbnails.
 * Runs strictly on the unified Floated Character Pack format (`WALKING_CAT`, `SVG_PACK`, `PNG_PACK`),
 * with zero EGL/OpenGL surfaces, zero WebViews, and automatic fallback to built-in Mochi-Stride.
 */
@Composable
fun FloatingRigUnifiedStage(
  rig: FloatingRigEntry,
  blend: EmotionBlendOutput,
  targetFps: Int,
  isQuietHoursDim: Boolean = false,
  brambleStateOverride: BrambleStateKey? = null,
  packStateOutput: PackStateMachineOutput? = null,
  packStateOverride: FloatingPackStateKey? = null,
  showSpeechBubble: Boolean = false,
  modifier: Modifier = Modifier,
  onRenderFailure: (String, String) -> Unit = { _, _ -> },
) {
  val context = LocalContext.current
  val isRobolectric = remember {
    Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
      Build.MODEL.contains("robolectric", ignoreCase = true)
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  var isLifecycleResumed by remember {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
  }

  DisposableEffect(lifecycleOwner, rig.id) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
        Lifecycle.Event.ON_PAUSE,
        Lifecycle.Event.ON_STOP,
        Lifecycle.Event.ON_DESTROY -> isLifecycleResumed = false
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  var loadedBundle by remember(rig.id, rig.entryFilePath) {
    mutableStateOf<LoadedFloatingPackBundle?>(
      when (rig.id) {
        FloatingRigRepository.STARTER_MOCHI_CAT_ID -> FloatingPackBundleLoader.loadBuiltInMochiBundle(context)
        FloatingRigRepository.STARTER_BRAMBLE_ID -> FloatingPackBundleLoader.loadBuiltInBrambleBundle(context)
        else -> null
      },
    )
  }

  LaunchedEffect(rig.id, rig.format, rig.entryFilePath, rig.isInstalled) {
    val bundle =
      withContext(Dispatchers.IO) {
        if (!rig.isInstalled) {
          when (rig.format) {
            FloatingRigFormat.WALKING_CAT -> Result.success(FloatingPackBundleLoader.loadBuiltInMochiBundle(context))
            FloatingRigFormat.SVG_PACK -> Result.success(FloatingPackBundleLoader.loadBuiltInBrambleBundle(context))
            FloatingRigFormat.PNG_PACK -> Result.success(FloatingPackBundleLoader.loadBuiltInMochiBundle(context))
          }
        } else {
          FloatingPackBundleLoader.loadForRig(context, rig)
        }
      }
    bundle
      .onSuccess { loadedBundle = it }
      .onFailure { err ->
        if (!rig.isBuiltIn && rig.isInstalled) {
          onRenderFailure(rig.id, err.message ?: "Invalid character pack bundle")
        }
        loadedBundle = FloatingPackBundleLoader.loadBuiltInMochiBundle(context)
      }
  }

  val localStateMachine = remember(rig.id) { FloatingPackStateMachine(loadedBundle) }
  LaunchedEffect(loadedBundle) {
    loadedBundle?.let { localStateMachine.setBundle(it) }
  }

  val isRenderingPaused = blend.isPaused || !isLifecycleResumed

  LaunchedEffect(packStateOutput == null, blend.targetEmotion, packStateOverride, isRenderingPaused, rig.format) {
    if (packStateOutput != null) return@LaunchedEffect
    val mappedAction =
      when (blend.targetEmotion) {
        FloatingEmotionType.CHARGING -> PetAction.EAT
        FloatingEmotionType.ALERT -> PetAction.PANT
        FloatingEmotionType.PAT -> PetAction.HAPPY
        FloatingEmotionType.SLEEP, FloatingEmotionType.PAUSED -> PetAction.SLEEP
        FloatingEmotionType.LOW_BATTERY -> PetAction.GLARE
        FloatingEmotionType.IDLE -> PetAction.IDLE
      }
    localStateMachine.updateFromTelemetry(
      batteryPct = if (blend.targetEmotion == FloatingEmotionType.LOW_BATTERY) 14 else 80,
      isCharging = blend.targetEmotion == FloatingEmotionType.CHARGING,
      tempC = if (blend.targetEmotion == FloatingEmotionType.ALERT) 42f else 31f,
      petAction = mappedAction,
      isPaused = isRenderingPaused,
      isScreenOn = isLifecycleResumed,
    )
    if (packStateOverride != null && !isRenderingPaused) {
      localStateMachine.submitStateTrigger(packStateOverride, persistent = true)
    } else {
      localStateMachine.clearOverride()
    }
  }

  LaunchedEffect(packStateOutput == null, rig.id, targetFps, isRenderingPaused, isRobolectric) {
    if (packStateOutput != null || isRobolectric || isRenderingPaused || targetFps <= 0) return@LaunchedEffect
    val stepMs = (1000L / targetFps.coerceIn(15, 120)).coerceAtLeast(8L)
    while (true) {
      delay(stepMs)
      localStateMachine.step(stepMs)
    }
  }

  val localOutput by localStateMachine.output.collectAsState()
  val baseOutput = packStateOutput ?: localOutput
  val resolvedOverrideKey =
    packStateOverride ?: brambleStateOverride?.let { FloatingPackStateKey.fromWireKey(it.wireKey) }
  val activeBundle = loadedBundle
  val effectiveOutput =
    remember(baseOutput, resolvedOverrideKey, activeBundle, isRenderingPaused) {
      val overridden =
        if (resolvedOverrideKey != null && !isRenderingPaused) {
          baseOutput.copy(
            targetState = resolvedOverrideKey,
            blendAlpha = 1f,
            statusLine = activeBundle?.lineFor(resolvedOverrideKey) ?: resolvedOverrideKey.defaultLine,
            accentHex =
              activeBundle?.lines?.states?.get(resolvedOverrideKey.wireKey)?.accentHex
                ?: activeBundle?.specFor(resolvedOverrideKey)?.accentHex
                ?: resolvedOverrideKey.defaultAccentHex,
          )
        } else {
          baseOutput
        }
      if (isRenderingPaused && !overridden.isPaused) {
        overridden.copy(
          targetState = FloatingPackStateKey.SLEEPING,
          isPaused = true,
          statusLine = activeBundle?.lineFor(FloatingPackStateKey.SLEEPING, "paused") ?: "Paused — saving battery.",
        )
      } else {
        overridden
      }
    }

  Box(modifier = modifier.clipToBounds(), contentAlignment = Alignment.Center) {
    when {
      rig.format == FloatingRigFormat.WALKING_CAT || activeBundle?.format == FloatingRigFormat.WALKING_CAT -> {
        MochiStrideComposeStage(
          stateOutput = effectiveOutput,
          contentDesc = "${rig.name} ${effectiveOutput.targetState.label} preview",
          isQuietHoursDim = isQuietHoursDim,
          showSpeechBubble = showSpeechBubble,
          modifier = Modifier.fillMaxSize(),
        )
      }

      rig.format == FloatingRigFormat.PNG_PACK && activeBundle != null -> {
        PngPackComposeStage(
          bundle = activeBundle,
          stateOutput = effectiveOutput,
          contentDesc = "${rig.name} ${effectiveOutput.targetState.label} PNG pack preview",
          isQuietHoursDim = isQuietHoursDim,
          showSpeechBubble = showSpeechBubble,
          modifier = Modifier.fillMaxSize(),
        )
      }

      rig.id == FloatingRigRepository.STARTER_BRAMBLE_ID -> {
        val doc = remember(context) { BramblePackLoader.loadDocument(context) }
        val brambleKey =
          brambleStateOverride
            ?: BrambleStateKey.fromWireKey(effectiveOutput.targetState.wireKey)
            ?: BrambleStateKey.fromEmotionBlend(blend)
        val stateEntry = remember(doc, brambleKey) { BramblePackLoader.stateEntryFor(doc, brambleKey) }
        ProceduralBrambleCanvas(
          stateKey = brambleKey,
          stateEntry = stateEntry,
          phaseRadians = effectiveOutput.phaseRadians,
          contentDesc = "${rig.name} ${stateEntry.label} preview",
          isQuietHoursDim = isQuietHoursDim,
          showSpeechBubble = showSpeechBubble,
          packBundle = activeBundle,
          stateOutput = effectiveOutput,
          modifier = Modifier.fillMaxSize(),
        )
      }

      activeBundle != null && activeBundle.svgDocs.isNotEmpty() -> {
        SvgPackComposeStage(
          bundle = activeBundle,
          stateOutput = effectiveOutput,
          contentDesc = "${rig.name} ${effectiveOutput.targetState.label} SVG preview",
          isQuietHoursDim = isQuietHoursDim,
          showSpeechBubble = showSpeechBubble,
          modifier = Modifier.fillMaxSize(),
        )
      }

      else -> {
        MochiStrideComposeStage(
          stateOutput = effectiveOutput,
          contentDesc = "${rig.name} companion preview",
          isQuietHoursDim = isQuietHoursDim,
          showSpeechBubble = showSpeechBubble,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
fun SvgPackComposeStage(
  bundle: LoadedFloatingPackBundle,
  stateOutput: PackStateMachineOutput,
  contentDesc: String,
  modifier: Modifier = Modifier,
  isQuietHoursDim: Boolean = false,
  showSpeechBubble: Boolean = true,
) {
  val accentColor = remember(stateOutput.accentHex) { parseHexColorOrDefault(stateOutput.accentHex) }
  val fromDoc = remember(bundle, stateOutput.settledState) { bundle.svgFor(stateOutput.settledState) }
  val toDoc = remember(bundle, stateOutput.targetState) { bundle.svgFor(stateOutput.targetState) }

  Box(
    modifier =
      modifier
        .clipToBounds()
        .alpha(if (isQuietHoursDim) 0.58f else 1f),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().clipToBounds(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      if (showSpeechBubble && stateOutput.statusLine.isNotBlank()) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 2.dp),
          contentAlignment = Alignment.TopCenter,
        ) {
          Crossfade(
            targetState = stateOutput.statusLine to accentColor,
            label = "svg_pack_bubble_fade",
          ) { (line, glow) ->
            Text(
              text = line,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = Color(0xFFF4F8FF),
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier =
                Modifier
                  .clip(RoundedCornerShape(50))
                  .background(Color(0xEB101724))
                  .border(1.dp, glow.copy(alpha = 0.72f), RoundedCornerShape(50))
                  .padding(horizontal = 10.dp, vertical = 4.dp)
                  .testTag("pack_speech_bubble"),
            )
          }
        }
      }

      Canvas(
        modifier =
          Modifier
            .fillMaxWidth()
            .weight(1f)
            .clipToBounds()
            .semantics { contentDescription = contentDesc }
            .testTag("svg_pack_canvas_sprite"),
      ) {
        if (toDoc != null) {
          drawIntoCanvas { c ->
            if (fromDoc != null && fromDoc !== toDoc && stateOutput.blendAlpha < 0.99f) {
              SvgStateCanvasRenderer.drawIntoCanvas(
                canvas = c.nativeCanvas,
                doc = fromDoc,
                widthPx = size.width,
                heightPx = size.height,
                alphaMultiplier = 1f - stateOutput.blendAlpha,
                bobOffsetViewBoxPx = stateOutput.bobPx,
                tiltDeg = stateOutput.tiltDegrees,
                squashX = stateOutput.squashX,
                squashY = stateOutput.squashY,
              )
            }
            SvgStateCanvasRenderer.drawIntoCanvas(
              canvas = c.nativeCanvas,
              doc = toDoc,
              widthPx = size.width,
              heightPx = size.height,
              alphaMultiplier = if (fromDoc != null && fromDoc !== toDoc) stateOutput.blendAlpha else 1f,
              bobOffsetViewBoxPx = stateOutput.bobPx,
              tiltDeg = stateOutput.tiltDegrees,
              squashX = stateOutput.squashX,
              squashY = stateOutput.squashY,
            )
          }
        }
      }
    }
  }
}
