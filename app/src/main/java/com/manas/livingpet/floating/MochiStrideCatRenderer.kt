/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / Featured Articulated Walking Cat ("Mochi-Stride")
 */
package com.manas.livingpet.floating

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private object MochiPalette {
  val Ink = 0xFF1B1626.toInt()
  val CreamTop = 0xFFFFFAF1.toInt()
  val CreamBottom = 0xFFEDE0CE.toInt()
  val FarLimbTop = 0xFFE6D5C0.toInt()
  val FarLimbBottom = 0xFFD2BEAA.toInt()
  val ApricotTop = 0xFFFFB278.toInt()
  val ApricotBottom = 0xFFE77E43.toInt()
  val CollarMint = 0xFF47E5A8.toInt()
  val BellGold = 0xFFFFE066.toInt()
  val CheekBlush = 0xCCFF7A9E.toInt()
  val EarInner = 0xFFFFB7C5.toInt()
  val BubbleBg = 0xEB101724.toInt()
  val BubbleText = 0xFFF4F8FF.toInt()
}

private data class MochiPose(
  val strideAmplitude: Float,
  val strideSpeedMul: Float,
  val crouchOffsetY: Float,
  val hopAmpY: Float,
  val bodyTiltDeg: Float,
  val headOffsetX: Float,
  val headOffsetY: Float,
  val headTiltDeg: Float,
  val earLeftPitchDeg: Float,
  val earRightPitchDeg: Float,
  val tailBaseLiftY: Float,
  val tailSwayAmp: Float,
  val tailCurlSleep: Float,
  val waveFrontPaw: Float,
  val eyeMode: Int, // 0=normal, 1=happyArc, 2=sleepArc, 3=errorX, 4=winkLeft, 5=winkRight, 6=thinkUp, 7=focused
)

private fun poseForMochiState(key: FloatingPackStateKey): MochiPose {
  return when (key) {
    FloatingPackStateKey.WALK ->
      MochiPose(
        strideAmplitude = 1.0f,
        strideSpeedMul = 1.0f,
        crouchOffsetY = 0f,
        hopAmpY = 4.5f,
        bodyTiltDeg = -2.5f,
        headOffsetX = 0f,
        headOffsetY = 0f,
        headTiltDeg = 2.0f,
        earLeftPitchDeg = -4f,
        earRightPitchDeg = 4f,
        tailBaseLiftY = 0f,
        tailSwayAmp = 16f,
        tailCurlSleep = 0f,
        waveFrontPaw = 0f,
        eyeMode = 0,
      )
    FloatingPackStateKey.IDLE ->
      MochiPose(
        strideAmplitude = 0.08f,
        strideSpeedMul = 0.45f,
        crouchOffsetY = 3f,
        hopAmpY = 2.2f,
        bodyTiltDeg = 0f,
        headOffsetX = 0f,
        headOffsetY = 1f,
        headTiltDeg = 0f,
        earLeftPitchDeg = 0f,
        earRightPitchDeg = 0f,
        tailBaseLiftY = 2f,
        tailSwayAmp = 13f,
        tailCurlSleep = 0f,
        waveFrontPaw = 0f,
        eyeMode = 0,
      )
    FloatingPackStateKey.THINKING ->
      MochiPose(
        strideAmplitude = 0.12f,
        strideSpeedMul = 0.55f,
        crouchOffsetY = 2f,
        hopAmpY = 2.5f,
        bodyTiltDeg = 2f,
        headOffsetX = 3f,
        headOffsetY = -1f,
        headTiltDeg = 9.5f,
        earLeftPitchDeg = -14f,
        earRightPitchDeg = 8f,
        tailBaseLiftY = -4f,
        tailSwayAmp = 9f,
        tailCurlSleep = 0f,
        waveFrontPaw = 0.25f,
        eyeMode = 6,
      )
    FloatingPackStateKey.WORKING ->
      MochiPose(
        strideAmplitude = 1.25f,
        strideSpeedMul = 1.65f,
        crouchOffsetY = -2f,
        hopAmpY = 7.0f,
        bodyTiltDeg = -5.5f,
        headOffsetX = 4f,
        headOffsetY = -2f,
        headTiltDeg = -3f,
        earLeftPitchDeg = -10f,
        earRightPitchDeg = -6f,
        tailBaseLiftY = -10f,
        tailSwayAmp = 20f,
        tailCurlSleep = 0f,
        waveFrontPaw = 0f,
        eyeMode = 7,
      )
    FloatingPackStateKey.NOTIFICATION ->
      MochiPose(
        strideAmplitude = 0.15f,
        strideSpeedMul = 0.85f,
        crouchOffsetY = -1f,
        hopAmpY = 6.0f,
        bodyTiltDeg = -3f,
        headOffsetX = 1f,
        headOffsetY = -3f,
        headTiltDeg = -4f,
        earLeftPitchDeg = -12f,
        earRightPitchDeg = 12f,
        tailBaseLiftY = -8f,
        tailSwayAmp = 14f,
        tailCurlSleep = 0f,
        waveFrontPaw = 1.0f,
        eyeMode = 0,
      )
    FloatingPackStateKey.ATTENTION ->
      MochiPose(
        strideAmplitude = 0.35f,
        strideSpeedMul = 1.1f,
        crouchOffsetY = -4f,
        hopAmpY = 8.5f,
        bodyTiltDeg = 0f,
        headOffsetX = 0f,
        headOffsetY = -3f,
        headTiltDeg = -3f,
        earLeftPitchDeg = -10f,
        earRightPitchDeg = 10f,
        tailBaseLiftY = -12f,
        tailSwayAmp = 18f,
        tailCurlSleep = 0f,
        waveFrontPaw = 0.85f,
        eyeMode = 1,
      )
    FloatingPackStateKey.ERROR ->
      MochiPose(
        strideAmplitude = 0.1f,
        strideSpeedMul = 2.1f,
        crouchOffsetY = 5f,
        hopAmpY = 3.2f,
        bodyTiltDeg = -7f,
        headOffsetX = -4f,
        headOffsetY = 3f,
        headTiltDeg = -10f,
        earLeftPitchDeg = -22f,
        earRightPitchDeg = 22f,
        tailBaseLiftY = -14f,
        tailSwayAmp = 22f,
        tailCurlSleep = 0f,
        waveFrontPaw = 0f,
        eyeMode = 3,
      )
    FloatingPackStateKey.SLEEPING ->
      MochiPose(
        strideAmplitude = 0f,
        strideSpeedMul = 0.3f,
        crouchOffsetY = 18f,
        hopAmpY = 1.6f,
        bodyTiltDeg = 2f,
        headOffsetX = -4f,
        headOffsetY = 10f,
        headTiltDeg = 6f,
        earLeftPitchDeg = 14f,
        earRightPitchDeg = 16f,
        tailBaseLiftY = 14f,
        tailSwayAmp = 4f,
        tailCurlSleep = 1.0f,
        waveFrontPaw = 0f,
        eyeMode = 2,
      )
    FloatingPackStateKey.TAP_LEFT ->
      MochiPose(
        strideAmplitude = 0.18f,
        strideSpeedMul = 1.2f,
        crouchOffsetY = 2f,
        hopAmpY = 5.5f,
        bodyTiltDeg = 7.5f,
        headOffsetX = 6f,
        headOffsetY = 1f,
        headTiltDeg = 11f,
        earLeftPitchDeg = 16f,
        earRightPitchDeg = -6f,
        tailBaseLiftY = -6f,
        tailSwayAmp = 18f,
        tailCurlSleep = 0f,
        waveFrontPaw = 0.4f,
        eyeMode = 4,
      )
    FloatingPackStateKey.TAP_RIGHT ->
      MochiPose(
        strideAmplitude = 0.18f,
        strideSpeedMul = 1.2f,
        crouchOffsetY = 2f,
        hopAmpY = 5.5f,
        bodyTiltDeg = -7.5f,
        headOffsetX = -6f,
        headOffsetY = 1f,
        headTiltDeg = -11f,
        earLeftPitchDeg = 6f,
        earRightPitchDeg = -16f,
        tailBaseLiftY = -6f,
        tailSwayAmp = 18f,
        tailCurlSleep = 0f,
        waveFrontPaw = 0.4f,
        eyeMode = 5,
      )
    FloatingPackStateKey.TICKLE ->
      MochiPose(
        strideAmplitude = 0.55f,
        strideSpeedMul = 1.7f,
        crouchOffsetY = -5f,
        hopAmpY = 9.5f,
        bodyTiltDeg = 5.5f,
        headOffsetX = 0f,
        headOffsetY = -4f,
        headTiltDeg = 9f,
        earLeftPitchDeg = -14f,
        earRightPitchDeg = 14f,
        tailBaseLiftY = -12f,
        tailSwayAmp = 24f,
        tailCurlSleep = 0f,
        waveFrontPaw = 0.9f,
        eyeMode = 1,
      )
  }
}

private fun lerpPose(a: MochiPose, b: MochiPose, tRaw: Float): MochiPose {
  val t = tRaw.coerceIn(0f, 1f)
  fun lerp(x: Float, y: Float) = x + (y - x) * t
  return MochiPose(
    strideAmplitude = lerp(a.strideAmplitude, b.strideAmplitude),
    strideSpeedMul = lerp(a.strideSpeedMul, b.strideSpeedMul),
    crouchOffsetY = lerp(a.crouchOffsetY, b.crouchOffsetY),
    hopAmpY = lerp(a.hopAmpY, b.hopAmpY),
    bodyTiltDeg = lerp(a.bodyTiltDeg, b.bodyTiltDeg),
    headOffsetX = lerp(a.headOffsetX, b.headOffsetX),
    headOffsetY = lerp(a.headOffsetY, b.headOffsetY),
    headTiltDeg = lerp(a.headTiltDeg, b.headTiltDeg),
    earLeftPitchDeg = lerp(a.earLeftPitchDeg, b.earLeftPitchDeg),
    earRightPitchDeg = lerp(a.earRightPitchDeg, b.earRightPitchDeg),
    tailBaseLiftY = lerp(a.tailBaseLiftY, b.tailBaseLiftY),
    tailSwayAmp = lerp(a.tailSwayAmp, b.tailSwayAmp),
    tailCurlSleep = lerp(a.tailCurlSleep, b.tailCurlSleep),
    waveFrontPaw = lerp(a.waveFrontPaw, b.waveFrontPaw),
    eyeMode = if (t >= 0.45f) b.eyeMode else a.eyeMode,
  )
}

/**
 * Unified Compose stage for the featured Walking Cat ("Mochi-Stride") pack.
 * Guarantees top speech-bubble clearance (`bubbleOffsetDp`) above the articulated sprite canvas.
 */
@Composable
fun MochiStrideComposeStage(
  stateOutput: PackStateMachineOutput,
  contentDesc: String,
  modifier: Modifier = Modifier,
  isQuietHoursDim: Boolean = false,
  showSpeechBubble: Boolean = true,
) {
  val accentColor = remember(stateOutput.accentHex) { parseHexColorOrDefault(stateOutput.accentHex, Color(0xFF00F0FF)) }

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
            label = "mochi_bubble_fade",
          ) { (line, glow) ->
            Text(
              text = line,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = Color(MochiPalette.BubbleText),
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier =
                Modifier
                  .clip(RoundedCornerShape(50))
                  .background(Color(MochiPalette.BubbleBg))
                  .border(1.dp, glow.copy(alpha = 0.78f), RoundedCornerShape(50))
                  .padding(horizontal = 10.dp, vertical = 4.dp)
                  .testTag("mochi_speech_bubble"),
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
            .testTag("mochi_canvas_sprite"),
      ) {
        drawIntoCanvas { canvas ->
          MochiStrideVectorDrawer.drawIntoCanvas(
            canvas = canvas.nativeCanvas,
            widthPx = size.width,
            heightPx = size.height,
            stateOutput = stateOutput,
          )
        }
      }
    }
  }
}

object MochiStrideVectorDrawer {

  fun drawIntoCanvas(
    canvas: AndroidCanvas,
    widthPx: Float,
    heightPx: Float,
    stateOutput: PackStateMachineOutput,
  ) {
    if (widthPx <= 4f || heightPx <= 4f) return
    val scale = min(widthPx / 260f, heightPx / 260f)
    val ox = (widthPx - 260f * scale) * 0.5f
    val oy = (heightPx - 260f * scale) * 0.5f

    val pose =
      lerpPose(
        poseForMochiState(stateOutput.settledState),
        poseForMochiState(stateOutput.targetState),
        stateOutput.blendAlpha,
      )
    val accentInt = runCatching { AndroidColor.parseColor(stateOutput.accentHex) }.getOrDefault(0xFF00F0FF.toInt())

    val gaitPhase =
      if (stateOutput.isPaused) 0f
      else (stateOutput.strideCycles * 2f * PI.toFloat())
    val breathe = if (stateOutput.isPaused) 0f else sin(stateOutput.phaseRadians)

    // Stride angles (in degrees) for 4 independent articulated legs (diagonal gait!)
    val hipLeftBack = sin(gaitPhase) * 28f * pose.strideAmplitude
    val kneeLeftBack = max(0f, -cos(gaitPhase)) * 22f * pose.strideAmplitude
    val hipRightFront = sin(gaitPhase + 0.18f) * 26f * pose.strideAmplitude
    val kneeRightFront = max(0f, cos(gaitPhase + 0.18f)) * 24f * pose.strideAmplitude

    val hipRightBack = sin(gaitPhase + PI.toFloat()) * 28f * pose.strideAmplitude
    val kneeRightBack = max(0f, -cos(gaitPhase + PI.toFloat())) * 22f * pose.strideAmplitude
    val hipLeftFront = sin(gaitPhase + PI.toFloat() + 0.18f) * 26f * pose.strideAmplitude
    val kneeLeftFront = max(0f, cos(gaitPhase + PI.toFloat() + 0.18f)) * 24f * pose.strideAmplitude

    val bobVertical = (sin(gaitPhase * 2f) * 0.5f + 0.5f) * pose.hopAmpY + (breathe * 1.4f)
    val centerJumpY = pose.crouchOffsetY - bobVertical

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
      color = MochiPalette.Ink
    }

    canvas.save()
    canvas.translate(ox, oy)
    canvas.scale(scale, scale)

    // 1. Soft cel-glow halo anchored comfortably below viewBox top (y >= 46 stays strictly clear)
    val haloCx = 136f
    val haloCy = 152f - bobVertical * 0.35f
    fillPaint.shader =
      RadialGradient(
        haloCx,
        haloCy,
        82f,
        intArrayOf((accentInt and 0x00FFFFFF) or 0x3E000000, AndroidColor.TRANSPARENT),
        floatArrayOf(0f, 1f),
        Shader.TileMode.CLAMP,
      )
    canvas.drawCircle(haloCx, haloCy, 82f, fillPaint)
    fillPaint.shader = null

    // 2. Grounded shadow ellipse
    val shadowWidth = (104f - bobVertical * 0.9f).coerceIn(72f, 114f)
    fillPaint.color = 0x521B1626
    canvas.drawOval(
      RectF(132f - shadowWidth * 0.52f, 224f, 132f + shadowWidth * 0.52f, 240f),
      fillPaint,
    )

    // Character root transform
    canvas.save()
    canvas.translate(0f, centerJumpY)
    val dynamicTilt = pose.bodyTiltDeg + if (stateOutput.targetState == FloatingPackStateKey.ERROR) sin(gaitPhase * 2.5f) * 3.5f else 0f
    canvas.rotate(dynamicTilt, 132f, 164f)

    // 3. Counter-balanced Bézier tail behind torso
    val tailWag = if (stateOutput.isPaused) 0f else sin(gaitPhase + 0.9f) * pose.tailSwayAmp
    val tailBaseX = 82f
    val tailBaseY = 152f + pose.tailBaseLiftY * 0.3f
    val tailEndX = 44f + pose.tailCurlSleep * 34f + tailWag * 0.28f
    val tailEndY = 104f + pose.tailBaseLiftY + pose.tailCurlSleep * 84f + tailWag * 0.45f
    val tailCtrl1X = 56f + tailWag * 0.2f
    val tailCtrl1Y = 156f + pose.tailCurlSleep * 28f
    val tailCtrl2X = 36f + pose.tailCurlSleep * 18f - tailWag * 0.25f
    val tailCtrl2Y = 122f + pose.tailBaseLiftY * 0.6f + pose.tailCurlSleep * 62f

    val tailPath = AndroidPath().apply {
      moveTo(tailBaseX, tailBaseY)
      cubicTo(tailCtrl1X, tailCtrl1Y, tailCtrl2X, tailCtrl2Y, tailEndX, tailEndY)
    }
    strokePaint.color = MochiPalette.Ink
    strokePaint.strokeWidth = 22f
    canvas.drawPath(tailPath, strokePaint)
    strokePaint.color = MochiPalette.CreamTop
    strokePaint.strokeWidth = 14.5f
    canvas.drawPath(tailPath, strokePaint)

    // Apricot calico tail tip
    fillPaint.shader =
      LinearGradient(tailEndX - 8f, tailEndY - 8f, tailEndX + 8f, tailEndY + 8f, MochiPalette.ApricotTop, MochiPalette.ApricotBottom, Shader.TileMode.CLAMP)
    canvas.drawCircle(tailEndX, tailEndY, 7.2f, fillPaint)
    fillPaint.shader = null
    strokePaint.color = MochiPalette.Ink
    strokePaint.strokeWidth = 3.2f
    canvas.drawCircle(tailEndX, tailEndY, 7.2f, strokePaint)

    // 4. Far-side articulated legs (drawn behind torso for crisp depth silhouette)
    drawArticulatedLeg(
      canvas = canvas,
      hipX = 95f,
      hipY = 176f,
      hipDeg = hipLeftBack * (1f - pose.tailCurlSleep * 0.9f),
      kneeDeg = kneeLeftBack,
      isFarLimb = true,
      crouchFold = pose.tailCurlSleep,
      raisePawFraction = 0f,
      fillPaint = fillPaint,
      strokePaint = strokePaint,
    )
    drawArticulatedLeg(
      canvas = canvas,
      hipX = 160f,
      hipY = 176f,
      hipDeg = hipLeftFront * (1f - pose.tailCurlSleep * 0.9f),
      kneeDeg = kneeLeftFront,
      isFarLimb = true,
      crouchFold = pose.tailCurlSleep,
      raisePawFraction = 0f,
      fillPaint = fillPaint,
      strokePaint = strokePaint,
    )

    // 5. Rounded cel-shaded torso
    val torsoRect = RectF(74f, 134f, 184f, 194f)
    fillPaint.shader =
      LinearGradient(129f, 134f, 129f, 194f, MochiPalette.CreamTop, MochiPalette.CreamBottom, Shader.TileMode.CLAMP)
    canvas.drawRoundRect(torsoRect, 30f, 30f, fillPaint)
    fillPaint.shader = null

    // Calico saddle patch on back
    val saddlePath = AndroidPath().apply {
      moveTo(92f, 136f)
      cubicTo(110f, 134f, 132f, 134f, 146f, 138f)
      cubicTo(140f, 160f, 114f, 166f, 96f, 156f)
      close()
    }
    fillPaint.shader =
      LinearGradient(92f, 135f, 146f, 162f, MochiPalette.ApricotTop, MochiPalette.ApricotBottom, Shader.TileMode.CLAMP)
    canvas.drawPath(saddlePath, fillPaint)
    fillPaint.shader = null

    strokePaint.color = MochiPalette.Ink
    strokePaint.strokeWidth = 4.2f
    canvas.drawRoundRect(torsoRect, 30f, 30f, strokePaint)

    // Mint collar + swinging gold bell
    val collarPath = AndroidPath().apply {
      moveTo(154f, 142f)
      quadTo(174f, 158f, 182f, 144f)
    }
    strokePaint.color = MochiPalette.Ink
    strokePaint.strokeWidth = 11f
    canvas.drawPath(collarPath, strokePaint)
    strokePaint.color = MochiPalette.CollarMint
    strokePaint.strokeWidth = 6.5f
    canvas.drawPath(collarPath, strokePaint)

    val bellSwing = sin(gaitPhase * 1.1f) * 3.5f * max(0.3f, pose.strideAmplitude)
    val bellX = 175f + bellSwing
    val bellY = 160f
    fillPaint.color = MochiPalette.BellGold
    canvas.drawCircle(bellX, bellY, 7.0f, fillPaint)
    strokePaint.color = MochiPalette.Ink
    strokePaint.strokeWidth = 2.8f
    canvas.drawCircle(bellX, bellY, 7.0f, strokePaint)
    fillPaint.color = MochiPalette.Ink
    canvas.drawCircle(bellX, bellY + 1.5f, 1.8f, fillPaint)

    // 6. Near-side articulated legs (drawn over lower torso edge cleanly)
    drawArticulatedLeg(
      canvas = canvas,
      hipX = 104f,
      hipY = 179f,
      hipDeg = hipRightBack * (1f - pose.tailCurlSleep * 0.9f),
      kneeDeg = kneeRightBack,
      isFarLimb = false,
      crouchFold = pose.tailCurlSleep,
      raisePawFraction = 0f,
      fillPaint = fillPaint,
      strokePaint = strokePaint,
    )
    drawArticulatedLeg(
      canvas = canvas,
      hipX = 168f,
      hipY = 179f,
      hipDeg = hipRightFront * (1f - pose.tailCurlSleep * 0.9f),
      kneeDeg = kneeRightFront,
      isFarLimb = false,
      crouchFold = pose.tailCurlSleep,
      raisePawFraction = pose.waveFrontPaw,
      fillPaint = fillPaint,
      strokePaint = strokePaint,
    )

    // 7. Expressive articulated head & ears (clamped safely below speech bubble clearance!)
    val headCenterX = 174f + pose.headOffsetX
    val headCenterY = 108f + pose.headOffsetY + sin(gaitPhase * 2f + 0.5f) * (pose.hopAmpY * 0.25f)
    canvas.save()
    canvas.translate(headCenterX, headCenterY)
    canvas.rotate(pose.headTiltDeg)

    // Ears
    drawCatEar(canvas, cx = -24f, cy = -24f, pitchDeg = -18f + pose.earLeftPitchDeg, isCalico = false, fillPaint = fillPaint, strokePaint = strokePaint)
    drawCatEar(canvas, cx = 24f, cy = -24f, pitchDeg = 18f + pose.earRightPitchDeg, isCalico = true, fillPaint = fillPaint, strokePaint = strokePaint)

    // Head cranium
    val headRect = RectF(-42f, -34f, 42f, 34f)
    fillPaint.shader =
      LinearGradient(0f, -34f, 0f, 34f, MochiPalette.CreamTop, MochiPalette.CreamBottom, Shader.TileMode.CLAMP)
    canvas.drawOval(headRect, fillPaint)
    fillPaint.shader = null

    // Right calico forehead patch
    val forePatch = AndroidPath().apply {
      moveTo(6f, -33f)
      cubicTo(24f, -33f, 39f, -21f, 40f, -4f)
      cubicTo(26f, -4f, 12f, -15f, 6f, -33f)
      close()
    }
    fillPaint.shader =
      LinearGradient(6f, -33f, 40f, -4f, MochiPalette.ApricotTop, MochiPalette.ApricotBottom, Shader.TileMode.CLAMP)
    canvas.drawPath(forePatch, fillPaint)
    fillPaint.shader = null

    strokePaint.color = MochiPalette.Ink
    strokePaint.strokeWidth = 4.2f
    canvas.drawOval(headRect, strokePaint)

    // Rosy cheek blushes
    fillPaint.color = MochiPalette.CheekBlush
    canvas.drawOval(RectF(-30f, 6f, -14f, 16f), fillPaint)
    canvas.drawOval(RectF(14f, 6f, 30f, 16f), fillPaint)

    // Eyes
    drawCatEyes(canvas, pose.eyeMode, stateOutput.phaseRadians, fillPaint, strokePaint)

    // Pink nose & ":3" cat mouth
    fillPaint.color = MochiPalette.CheekBlush
    val nose = AndroidPath().apply {
      moveTo(-4.5f, 5f)
      lineTo(4.5f, 5f)
      lineTo(0f, 10.5f)
      close()
    }
    canvas.drawPath(nose, fillPaint)
    strokePaint.color = MochiPalette.Ink
    strokePaint.strokeWidth = 2.6f
    val mouth = AndroidPath().apply {
      moveTo(-9f, 14f)
      quadTo(-4.5f, 19.5f, 0f, 13.5f)
      quadTo(4.5f, 19.5f, 9f, 14f)
    }
    canvas.drawPath(mouth, strokePaint)

    // Crisp whiskers
    strokePaint.strokeWidth = 2.2f
    for (wy in floatArrayOf(4f, 11f)) {
      canvas.drawLine(-33f, wy, -49f, wy - 2f, strokePaint)
      canvas.drawLine(33f, wy, 49f, wy - 2f, strokePaint)
    }

    canvas.restore() // head

    // 8. State spark/prop accents strictly inside safe clearance (y >= 48)
    when (stateOutput.targetState) {
      FloatingPackStateKey.THINKING -> {
        for ((bx, by, br) in listOf(Triple(216f, 68f, 3.6f), Triple(226f, 58f, 4.8f), Triple(238f, 49f, 5.8f))) {
          fillPaint.color = accentInt
          canvas.drawCircle(bx, by, br, fillPaint)
          strokePaint.strokeWidth = 2.0f
          canvas.drawCircle(bx, by, br, strokePaint)
        }
      }
      FloatingPackStateKey.NOTIFICATION -> {
        fillPaint.color = accentInt
        canvas.drawCircle(228f, 62f, 9.5f, fillPaint)
        strokePaint.strokeWidth = 2.8f
        canvas.drawCircle(228f, 62f, 9.5f, strokePaint)
        fillPaint.color = AndroidColor.WHITE
        canvas.drawCircle(228f, 62f, 3.5f, fillPaint)
      }
      FloatingPackStateKey.ATTENTION, FloatingPackStateKey.TICKLE -> {
        fillPaint.color = accentInt
        canvas.drawCircle(128f, 52f, 5.5f, fillPaint)
        canvas.drawCircle(224f, 64f, 5.0f, fillPaint)
      }
      FloatingPackStateKey.ERROR -> {
        fillPaint.color = accentInt
        canvas.drawRoundRect(RectF(222f, 50f, 232f, 70f), 4f, 4f, fillPaint)
        canvas.drawCircle(227f, 79f, 4.5f, fillPaint)
      }
      FloatingPackStateKey.SLEEPING -> {
        strokePaint.color = accentInt
        strokePaint.strokeWidth = 3.2f
        val zPath = AndroidPath().apply {
          moveTo(212f, 64f)
          lineTo(224f, 64f)
          lineTo(212f, 76f)
          lineTo(224f, 76f)
        }
        canvas.drawPath(zPath, strokePaint)
      }
      FloatingPackStateKey.WORKING -> {
        strokePaint.color = accentInt
        strokePaint.strokeWidth = 3.4f
        canvas.drawLine(34f, 134f, 56f, 134f, strokePaint)
        canvas.drawLine(28f, 148f, 52f, 148f, strokePaint)
      }
      else -> Unit
    }

    canvas.restore() // character root
    canvas.restore() // viewBox scale
  }

  private fun drawArticulatedLeg(
    canvas: AndroidCanvas,
    hipX: Float,
    hipY: Float,
    hipDeg: Float,
    kneeDeg: Float,
    isFarLimb: Boolean,
    crouchFold: Float,
    raisePawFraction: Float,
    fillPaint: Paint,
    strokePaint: Paint,
  ) {
    val thighLen = 20f * (1f - crouchFold * 0.42f)
    val shinLen = 19f * (1f - crouchFold * 0.48f)
    val limbTop = if (isFarLimb) MochiPalette.FarLimbTop else MochiPalette.CreamTop
    val limbBottom = if (isFarLimb) MochiPalette.FarLimbBottom else MochiPalette.CreamBottom

    canvas.save()
    canvas.translate(hipX, hipY)
    val wavePitch = -raisePawFraction * 58f
    canvas.rotate(hipDeg + wavePitch)

    // Upper thigh capsule
    val thighRect = RectF(-9f, -4f, 9f, thighLen + 4f)
    fillPaint.shader = LinearGradient(0f, 0f, 0f, thighLen, limbTop, limbBottom, Shader.TileMode.CLAMP)
    canvas.drawRoundRect(thighRect, 9f, 9f, fillPaint)
    fillPaint.shader = null
    strokePaint.color = MochiPalette.Ink
    strokePaint.strokeWidth = 3.8f
    canvas.drawRoundRect(thighRect, 9f, 9f, strokePaint)

    // Knee articulation
    canvas.translate(0f, thighLen)
    canvas.rotate(kneeDeg - raisePawFraction * 18f)

    val shinRect = RectF(-7.5f, -3f, 7.5f, shinLen)
    fillPaint.color = limbTop
    canvas.drawRoundRect(shinRect, 7.5f, 7.5f, fillPaint)
    strokePaint.strokeWidth = 3.6f
    canvas.drawRoundRect(shinRect, 7.5f, 7.5f, strokePaint)

    // Cushioned paw pad
    val pawRect = RectF(-8.5f, shinLen - 6f, 12.5f, shinLen + 6.5f)
    fillPaint.color = if (isFarLimb) MochiPalette.FarLimbTop else 0xFFFFFFFF.toInt()
    canvas.drawOval(pawRect, fillPaint)
    strokePaint.strokeWidth = 3.5f
    canvas.drawOval(pawRect, strokePaint)

    canvas.restore()
  }

  private fun drawCatEar(
    canvas: AndroidCanvas,
    cx: Float,
    cy: Float,
    pitchDeg: Float,
    isCalico: Boolean,
    fillPaint: Paint,
    strokePaint: Paint,
  ) {
    canvas.save()
    canvas.translate(cx, cy)
    canvas.rotate(pitchDeg)
    val outer = AndroidPath().apply {
      moveTo(-14f, 10f)
      lineTo(-2f, -24f)
      lineTo(14f, 10f)
      close()
    }
    if (isCalico) {
      fillPaint.shader = LinearGradient(0f, -24f, 0f, 10f, MochiPalette.ApricotTop, MochiPalette.ApricotBottom, Shader.TileMode.CLAMP)
    } else {
      fillPaint.shader = LinearGradient(0f, -24f, 0f, 10f, MochiPalette.CreamTop, MochiPalette.CreamBottom, Shader.TileMode.CLAMP)
    }
    canvas.drawPath(outer, fillPaint)
    fillPaint.shader = null
    strokePaint.color = MochiPalette.Ink
    strokePaint.strokeWidth = 3.8f
    canvas.drawPath(outer, strokePaint)

    val inner = AndroidPath().apply {
      moveTo(-7f, 6f)
      lineTo(-1f, -13f)
      lineTo(7f, 6f)
      close()
    }
    fillPaint.color = MochiPalette.EarInner
    canvas.drawPath(inner, fillPaint)
    canvas.restore()
  }

  private fun drawCatEyes(
    canvas: AndroidCanvas,
    eyeMode: Int,
    phaseRad: Float,
    fillPaint: Paint,
    strokePaint: Paint,
  ) {
    val blink = (sin(phaseRad * 0.45f) > 0.96f)
    if (eyeMode == 2 || (eyeMode == 0 && blink)) {
      strokePaint.color = MochiPalette.Ink
      strokePaint.strokeWidth = 3.6f
      val l = AndroidPath().apply {
        moveTo(-24f, -3f)
        quadTo(-17f, 4f, -10f, -3f)
      }
      val r = AndroidPath().apply {
        moveTo(10f, -3f)
        quadTo(17f, 4f, 24f, -3f)
      }
      canvas.drawPath(l, strokePaint)
      canvas.drawPath(r, strokePaint)
      return
    }
    when (eyeMode) {
      1 -> {
        strokePaint.color = MochiPalette.Ink
        strokePaint.strokeWidth = 3.8f
        val l = AndroidPath().apply {
          moveTo(-24f, 0f)
          quadTo(-17f, -9f, -10f, 0f)
        }
        val r = AndroidPath().apply {
          moveTo(10f, 0f)
          quadTo(17f, -9f, 24f, 0f)
        }
        canvas.drawPath(l, strokePaint)
        canvas.drawPath(r, strokePaint)
      }
      3 -> {
        strokePaint.color = MochiPalette.Ink
        strokePaint.strokeWidth = 3.6f
        canvas.drawLine(-23f, -8f, -12f, 2f, strokePaint)
        canvas.drawLine(-12f, -8f, -23f, 2f, strokePaint)
        canvas.drawLine(12f, -8f, 23f, 2f, strokePaint)
        canvas.drawLine(23f, -8f, 12f, 2f, strokePaint)
      }
      4 -> {
        strokePaint.color = MochiPalette.Ink
        strokePaint.strokeWidth = 3.8f
        canvas.drawPath(AndroidPath().apply {
          moveTo(-24f, -1f)
          quadTo(-17f, -8f, -10f, -1f)
        }, strokePaint)
        drawGlossyOrbEye(canvas, 17f, -4f, 0f, fillPaint)
      }
      5 -> {
        drawGlossyOrbEye(canvas, -17f, -4f, 0f, fillPaint)
        strokePaint.color = MochiPalette.Ink
        strokePaint.strokeWidth = 3.8f
        canvas.drawPath(AndroidPath().apply {
          moveTo(10f, -1f)
          quadTo(17f, -8f, 24f, -1f)
        }, strokePaint)
      }
      else -> {
        val yShift = if (eyeMode == 6) -3f else 0f
        drawGlossyOrbEye(canvas, -17f, -4f + yShift, 0f, fillPaint)
        drawGlossyOrbEye(canvas, 17f, -4f + yShift, 0f, fillPaint)
        if (eyeMode == 7) {
          strokePaint.color = MochiPalette.Ink
          strokePaint.strokeWidth = 3.0f
          canvas.drawLine(-25f, -13f, -10f, -9f, strokePaint)
          canvas.drawLine(25f, -13f, 10f, -9f, strokePaint)
        }
      }
    }
  }

  private fun drawGlossyOrbEye(
    canvas: AndroidCanvas,
    cx: Float,
    cy: Float,
    gazeDx: Float,
    fillPaint: Paint,
  ) {
    fillPaint.color = MochiPalette.Ink
    canvas.drawCircle(cx + gazeDx, cy, 6.2f, fillPaint)
    fillPaint.color = AndroidColor.WHITE
    canvas.drawCircle(cx + gazeDx - 2.1f, cy - 2.3f, 2.3f, fillPaint)
    canvas.drawCircle(cx + gazeDx + 2.0f, cy + 1.8f, 1.1f, fillPaint)
  }
}

/**
 * Software high-DPI Bitmap renderer for [FloatingCharacterService] overlay window (zero EGL).
 */
object MochiStrideBitmapRenderer {
  fun renderFrameBitmap(
    stateOutput: PackStateMachineOutput,
    sizePx: Int = 256,
    showSpeechBubble: Boolean = true,
  ): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val unit = sizePx / 260f

    val topReserve = if (showSpeechBubble && stateOutput.statusLine.isNotBlank()) 38f * unit else 0f
    val spriteHeight = (sizePx - topReserve).coerceAtLeast(16f)

    canvas.save()
    canvas.translate(0f, topReserve)
    MochiStrideVectorDrawer.drawIntoCanvas(
      canvas = canvas,
      widthPx = sizePx.toFloat(),
      heightPx = spriteHeight,
      stateOutput = stateOutput,
    )
    canvas.restore()

    if (showSpeechBubble && stateOutput.statusLine.isNotBlank()) {
      val accentInt = runCatching { AndroidColor.parseColor(stateOutput.accentHex) }.getOrDefault(0xFF00F0FF.toInt())
      val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MochiPalette.BubbleBg
      }
      val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * unit
        color = (accentInt and 0x00FFFFFF) or 0xC4000000.toInt()
      }
      val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MochiPalette.BubbleText
        textSize = 14.5f * unit
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
      }
      val measured = textPaint.measureText(stateOutput.statusLine).coerceAtMost(220f * unit)
      val bw = (measured + 28f * unit).coerceAtLeast(92f * unit)
      val left = (sizePx - bw) * 0.5f
      val rect = RectF(left, 4f * unit, left + bw, 34f * unit)
      canvas.drawRoundRect(rect, 15f * unit, 15f * unit, fillPaint)
      canvas.drawRoundRect(rect, 15f * unit, 15f * unit, borderPaint)
      canvas.drawText(stateOutput.statusLine.take(32), sizePx * 0.5f, 24f * unit, textPaint)
    }

    return bmp
  }
}
