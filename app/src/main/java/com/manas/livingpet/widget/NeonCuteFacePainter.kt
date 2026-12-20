// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector

/**
 * Powered by ALWAYS POSSIBLE — Expressive personality-aware face & visual-seed accent painter
 * supporting Cute, Kawaii, Sassy, Smug, Boss, Sleepy, Fierce, and Baymax expressions.
 */
object NeonCuteFacePainter {

  private const val HEART_PINK = 0xFFFF5C8A.toInt()
  private const val SLEEP_BLUE = 0xFF6BA6FF.toInt()

  fun drawObsidianShell(
    canvas: ContrastCanvas,
    path: Path,
    px: Int,
    primary: Int,
    accent: Int,
  ) {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xF205080D.toInt() }
    val glowStroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.034f
        strokeJoin = Paint.Join.ROUND
        color = Color.argb(75, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
    val stroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.023f
        strokeJoin = Paint.Join.ROUND
        color = primary
      }
    canvas.drawPath(path, fill)
    canvas.drawPath(path, glowStroke)
    canvas.drawPath(path, stroke)
  }

  fun drawCheekBlush(
    canvas: ContrastCanvas,
    cx: Float,
    cy: Float,
    r: Float,
    accent: Int,
    intensity: Int = 115,
  ) {
    val blushColor =
      if (Color.red(accent) > 170) accent else HEART_PINK
    val blushPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(intensity.coerceIn(40, 175), Color.red(blushColor), Color.green(blushColor), Color.blue(blushColor))
      }
    val blushY = cy + r * 0.14f
    val blushDx = r * 0.44f
    canvas.drawOval(RectF(cx - blushDx - r * 0.11f, blushY - r * 0.05f, cx - blushDx + r * 0.11f, blushY + r * 0.05f), blushPaint)
    canvas.drawOval(RectF(cx + blushDx - r * 0.11f, blushY - r * 0.05f, cx + blushDx + r * 0.11f, blushY + r * 0.05f), blushPaint)
  }

  fun drawExpressiveEyes(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    eyeStyle: String,
    personality: String,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    isBlinkFrame: Boolean,
  ) {
    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary }
    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
    val stroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.022f
        strokeCap = Paint.Cap.ROUND
        color = primary
      }

    val eyeY = cy - r * 0.05f
    val eyeDx = r * 0.34f
    val pUpper = personality.uppercase(Locale.US)
    val styleUpper = eyeStyle.uppercase(Locale.US)

    if (pUpper == "CUTE" || pUpper == "CHIBI" || styleUpper == "CUTE_KAWAII") {
      drawCheekBlush(canvas, cx, cy, r, accent, 125)
    }

    when {
      reaction == PetReactionEffect.HEAD_PAT ||
        state.currentAction == PetAction.HAPPY ||
        (state.currentAction == PetAction.EAT && frameIdx % 2 == 0) -> {
        canvas.drawArc(RectF(cx - eyeDx - r * 0.14f, eyeY - r * 0.10f, cx - eyeDx + r * 0.14f, eyeY + r * 0.12f), 195f, 150f, false, stroke)
        canvas.drawArc(RectF(cx + eyeDx - r * 0.14f, eyeY - r * 0.10f, cx + eyeDx + r * 0.14f, eyeY + r * 0.12f), 195f, 150f, false, stroke)
      }
      state.currentAction == PetAction.SLEEP || isBlinkFrame -> {
        canvas.drawArc(RectF(cx - eyeDx - r * 0.14f, eyeY - r * 0.05f, cx - eyeDx + r * 0.14f, eyeY + r * 0.13f), 15f, 150f, false, stroke)
        canvas.drawArc(RectF(cx + eyeDx - r * 0.14f, eyeY - r * 0.05f, cx + eyeDx + r * 0.14f, eyeY + r * 0.13f), 15f, 150f, false, stroke)
      }
      state.currentAction == PetAction.GLARE -> {
        canvas.drawLine(cx - eyeDx - r * 0.16f, eyeY - r * 0.16f, cx - eyeDx + r * 0.14f, eyeY - r * 0.04f, stroke)
        canvas.drawLine(cx + eyeDx + r * 0.16f, eyeY - r * 0.16f, cx + eyeDx - r * 0.14f, eyeY - r * 0.04f, stroke)
        canvas.drawCircle(cx - eyeDx, eyeY + r * 0.05f, r * 0.095f, eyePaint)
        canvas.drawCircle(cx + eyeDx, eyeY + r * 0.05f, r * 0.095f, eyePaint)
      }
      styleUpper == "BAYMAX_LINE" -> {
        val bridge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = px * 0.018f
          strokeCap = Paint.Cap.ROUND
          color = primary
        }
        canvas.drawLine(cx - eyeDx, eyeY, cx + eyeDx, eyeY, bridge)
        canvas.drawCircle(cx - eyeDx, eyeY, r * 0.105f, eyePaint)
        canvas.drawCircle(cx + eyeDx, eyeY, r * 0.105f, eyePaint)
      }
      pUpper == "SLEEPY" || styleUpper == "SLEEPY_DROWSY" -> {
        canvas.drawArc(RectF(cx - eyeDx - r * 0.14f, eyeY - r * 0.06f, cx - eyeDx + r * 0.14f, eyeY + r * 0.12f), 10f, 160f, false, stroke)
        canvas.drawArc(RectF(cx + eyeDx - r * 0.14f, eyeY - r * 0.06f, cx + eyeDx + r * 0.14f, eyeY + r * 0.12f), 10f, 160f, false, stroke)
      }
      pUpper == "BOSS" || styleUpper == "BOSS_VISOR" -> {
        // Cool asymmetrical sunglasses / cyber shades
        val shadeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xFF0A101A.toInt() }
        val shadeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = px * 0.019f
          color = primary
        }
        val leftLens = RectF(cx - eyeDx - r * 0.22f, eyeY - r * 0.14f, cx - r * 0.05f, eyeY + r * 0.10f)
        val rightLens = RectF(cx + r * 0.05f, eyeY - r * 0.14f, cx + eyeDx + r * 0.22f, eyeY + r * 0.10f)
        canvas.drawRoundRect(leftLens, r * 0.06f, r * 0.06f, shadeFill)
        canvas.drawRoundRect(rightLens, r * 0.06f, r * 0.06f, shadeFill)
        canvas.drawRoundRect(leftLens, r * 0.06f, r * 0.06f, shadeStroke)
        canvas.drawRoundRect(rightLens, r * 0.06f, r * 0.06f, shadeStroke)
        canvas.drawLine(cx - r * 0.05f, eyeY - r * 0.06f, cx + r * 0.05f, eyeY - r * 0.06f, shadeStroke)
        val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = px * 0.014f
          strokeCap = Paint.Cap.ROUND
          color = Color.WHITE
        }
        canvas.drawLine(leftLens.left + r * 0.07f, leftLens.bottom - r * 0.05f, leftLens.right - r * 0.12f, leftLens.top + r * 0.04f, glint)
        canvas.drawLine(rightLens.left + r * 0.07f, rightLens.bottom - r * 0.05f, rightLens.right - r * 0.12f, rightLens.top + r * 0.04f, glint)
      }
      pUpper == "SASSY" || pUpper == "SMUG" || styleUpper == "SASSY_WINK" -> {
        // Left eye crisp glossy oval, right eye cheeky wink < on odd frames or permanent wink
        canvas.drawOval(RectF(cx - eyeDx - r * 0.12f, eyeY - r * 0.14f, cx - eyeDx + r * 0.12f, eyeY + r * 0.14f), eyePaint)
        canvas.drawCircle(cx - eyeDx - r * 0.04f, eyeY - r * 0.05f, r * 0.045f, whitePaint)
        if (frameIdx % 2 == 0) {
          canvas.drawLine(cx + eyeDx - r * 0.12f, eyeY, cx + eyeDx + r * 0.10f, eyeY - r * 0.09f, stroke)
          canvas.drawLine(cx + eyeDx - r * 0.12f, eyeY, cx + eyeDx + r * 0.10f, eyeY + r * 0.09f, stroke)
        } else {
          canvas.drawOval(RectF(cx + eyeDx - r * 0.11f, eyeY - r * 0.12f, cx + eyeDx + r * 0.11f, eyeY + r * 0.12f), eyePaint)
          canvas.drawCircle(cx + eyeDx - r * 0.03f, eyeY - r * 0.04f, r * 0.04f, whitePaint)
        }
        // Raised smug eyebrow on left side
        canvas.drawLine(cx - eyeDx - r * 0.14f, eyeY - r * 0.22f, cx - eyeDx + r * 0.12f, eyeY - r * 0.26f, stroke)
      }
      styleUpper == "CUTE_KAWAII" || pUpper == "CUTE" || pUpper == "CHIBI" -> {
        val eyeR = r * 0.145f
        canvas.drawCircle(cx - eyeDx, eyeY, eyeR, eyePaint)
        canvas.drawCircle(cx + eyeDx, eyeY, eyeR, eyePaint)
        // Double kawaii sparkle catchlights
        canvas.drawCircle(cx - eyeDx - r * 0.045f, eyeY - r * 0.05f, r * 0.055f, whitePaint)
        canvas.drawCircle(cx + eyeDx - r * 0.045f, eyeY - r * 0.05f, r * 0.055f, whitePaint)
        canvas.drawCircle(cx - eyeDx + r * 0.05f, eyeY + r * 0.05f, r * 0.025f, whitePaint)
        canvas.drawCircle(cx + eyeDx + r * 0.05f, eyeY + r * 0.05f, r * 0.025f, whitePaint)
      }
      styleUpper.contains("VISOR") -> {
        canvas.drawRoundRect(RectF(cx - eyeDx - r * 0.14f, eyeY - r * 0.07f, cx - eyeDx + r * 0.14f, eyeY + r * 0.07f), r * 0.04f, r * 0.04f, eyePaint)
        canvas.drawRoundRect(RectF(cx + eyeDx - r * 0.14f, eyeY - r * 0.07f, cx + eyeDx + r * 0.14f, eyeY + r * 0.07f), r * 0.04f, r * 0.04f, eyePaint)
      }
      styleUpper.contains("SLIT") || styleUpper.contains("SHARP") || pUpper == "ATTITUDE" || pUpper == "FIERCE" -> {
        // Bold attitude brow + fierce sharp slit eyes
        canvas.drawLine(cx - eyeDx - r * 0.16f, eyeY - r * 0.20f, cx - eyeDx + r * 0.12f, eyeY - r * 0.10f, stroke)
        canvas.drawLine(cx + eyeDx + r * 0.16f, eyeY - r * 0.20f, cx + eyeDx - r * 0.12f, eyeY - r * 0.10f, stroke)
        val left = Path().apply {
          moveTo(cx - eyeDx - r * 0.14f, eyeY - r * 0.07f)
          lineTo(cx - eyeDx + r * 0.13f, eyeY)
          lineTo(cx - eyeDx - r * 0.09f, eyeY + r * 0.10f)
          close()
        }
        val right = Path().apply {
          moveTo(cx + eyeDx + r * 0.14f, eyeY - r * 0.07f)
          lineTo(cx + eyeDx - r * 0.13f, eyeY)
          lineTo(cx + eyeDx + r * 0.09f, eyeY + r * 0.10f)
          close()
        }
        canvas.drawPath(left, eyePaint)
        canvas.drawPath(right, eyePaint)
      }
      else -> {
        canvas.drawOval(RectF(cx - eyeDx - r * 0.11f, eyeY - r * 0.13f, cx - eyeDx + r * 0.11f, eyeY + r * 0.13f), eyePaint)
        canvas.drawOval(RectF(cx + eyeDx - r * 0.11f, eyeY - r * 0.13f, cx + eyeDx + r * 0.11f, eyeY + r * 0.13f), eyePaint)
        val iris = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = accent }
        canvas.drawCircle(cx - eyeDx, eyeY - r * 0.02f, r * 0.045f, iris)
        canvas.drawCircle(cx + eyeDx, eyeY - r * 0.02f, r * 0.045f, iris)
      }
    }
  }

  fun drawExpressiveMouth(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    eyeStyle: String,
    personality: String,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
  ) {
    val stroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.021f
        strokeCap = Paint.Cap.ROUND
        color = primary
      }
    val y = cy + r * 0.28f
    val pUpper = personality.uppercase(Locale.US)
    val styleUpper = eyeStyle.uppercase(Locale.US)

    when {
      state.currentAction == PetAction.PANT -> {
        val open = if (frameIdx % 2 == 0) r * 0.20f else r * 0.14f
        canvas.drawArc(RectF(cx - r * 0.13f, cy + r * 0.22f, cx + r * 0.13f, cy + r * 0.22f + open), 0f, 180f, false, stroke)
      }
      reaction == PetReactionEffect.FEED || state.currentAction == PetAction.EAT -> {
        val chompR = if (frameIdx % 2 == 1) r * 0.14f else r * 0.085f
        canvas.drawCircle(cx, cy + r * 0.32f, chompR, stroke)
      }
      styleUpper == "BAYMAX_LINE" -> {
        if (reaction == PetReactionEffect.HEAD_PAT || state.currentAction == PetAction.HAPPY) {
          canvas.drawArc(RectF(cx - r * 0.12f, y - r * 0.05f, cx + r * 0.12f, y + r * 0.10f), 15f, 150f, false, stroke)
        }
      }
      pUpper == "SASSY" || pUpper == "SMUG" -> {
        // Confident tilted smirk
        val smirk = Path().apply {
          moveTo(cx - r * 0.13f, y + r * 0.04f)
          quadTo(cx + r * 0.02f, y + r * 0.12f, cx + r * 0.16f, y - r * 0.04f)
        }
        canvas.drawPath(smirk, stroke)
      }
      pUpper == "BOSS" || pUpper == "ATTITUDE" || pUpper == "FIERCE" -> {
        // Edgy grin with tiny fang accent
        val grin = Path().apply {
          moveTo(cx - r * 0.16f, y)
          quadTo(cx, y + r * 0.12f, cx + r * 0.16f, y)
        }
        canvas.drawPath(grin, stroke)
        canvas.drawLine(cx + r * 0.09f, y + r * 0.04f, cx + r * 0.09f, y + r * 0.12f, stroke)
      }
      pUpper == "SLEEPY" -> {
        if (frameIdx % 2 == 0) {
          canvas.drawCircle(cx, y + r * 0.04f, r * 0.06f, stroke)
        } else {
          canvas.drawArc(RectF(cx - r * 0.09f, y - r * 0.02f, cx + r * 0.09f, y + r * 0.07f), 15f, 150f, false, stroke)
        }
      }
      else -> {
        // Classic kawaii ':3' / 'w' cat-smile curve
        canvas.drawArc(RectF(cx - r * 0.16f, y - r * 0.04f, cx, y + r * 0.10f), 10f, 160f, false, stroke)
        canvas.drawArc(RectF(cx, y - r * 0.04f, cx + r * 0.16f, y + r * 0.10f), 10f, 160f, false, stroke)
      }
    }
  }

  fun drawSeedMicroAccents(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    visualSeed: Int,
    frameIdx: Int,
    wave: Float,
  ) {
    if (visualSeed == 0) return
    val mode = abs(visualSeed) % 5
    val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = if (frameIdx % 2 == 0) accent else primary
    }
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.013f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    when (mode) {
      0 -> {
        // Floating 4-point kawaii sparkle star top-left
        val sx = cx - r * 0.86f
        val sy = cy - r * 0.84f + wave * r * 0.05f
        val sz = r * 0.10f
        canvas.drawLine(sx - sz, sy, sx + sz, sy, linePaint)
        canvas.drawLine(sx, sy - sz, sx, sy + sz, linePaint)
      }
      1 -> {
        // Tiny cyber collar diamond below chin
        val dy = cy + r * 0.90f
        val dPath = Path().apply {
          moveTo(cx, dy - r * 0.08f)
          lineTo(cx + r * 0.08f, dy)
          lineTo(cx, dy + r * 0.08f)
          lineTo(cx - r * 0.08f, dy)
          close()
        }
        canvas.drawPath(dPath, sparkPaint)
      }
      2 -> {
        // Twin orbiting neon motes
        val angle = (frameIdx * 60f) * (Math.PI / 180.0)
        canvas.drawCircle(cx + cos(angle).toFloat() * r * 1.12f, cy + sin(angle).toFloat() * r * 0.90f, r * 0.055f, sparkPaint)
      }
      3 -> {
        // Mini halo arc above head for Cosmic/Cute energy
        canvas.drawArc(
          RectF(cx - r * 0.34f, cy - r * 1.18f + wave * r * 0.04f, cx + r * 0.34f, cy - r * 0.98f + wave * r * 0.04f),
          0f,
          360f,
          false,
          linePaint,
        )
      }
      4 -> {
        // Forehead rune / pixel star
        canvas.drawCircle(cx, cy - r * 0.42f, r * 0.048f, sparkPaint)
      }
    }
  }
}
