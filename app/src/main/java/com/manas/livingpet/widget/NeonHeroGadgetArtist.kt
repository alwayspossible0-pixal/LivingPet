// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.NeonArchetype
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.widget.NeonCuteFacePainter.drawCheekBlush
import com.manas.livingpet.widget.NeonCuteFacePainter.drawExpressiveEyes
import com.manas.livingpet.widget.NeonCuteFacePainter.drawExpressiveMouth
import com.manas.livingpet.widget.NeonCuteFacePainter.drawObsidianShell

/**
 * Powered by ALWAYS POSSIBLE — Bespoke vector silhouette artist for the **Cute Arc Reactor**
 * and all 12 new cute/heroic/wizarding/sci-fi/mythic [NeonArchetype] silhouettes.
 */
object NeonHeroGadgetArtist {

  private val INFINITY_COLORS =
    intArrayOf(
      0xFF2979FF.toInt(),
      0xFFFFD600.toInt(),
      0xFFFF1744.toInt(),
      0xFFAA00FF.toInt(),
      0xFF00E676.toInt(),
      0xFFFF6D00.toInt(),
    )

  /**
   * Flagship #1 Theme: **Cute Arc Reactor** — concentric glowing cyan & electric-blue
   * turbine rings, rotating segment ticks, triangle frame, AND a cute blinking/smiling
   * face inside the luminous arc core.
   */
  fun drawCuteArcReactor(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    spec: NeonPetSpec,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    totalFrames: Int,
    isBlinkFrame: Boolean,
  ) {
    val rotDeg = (frameIdx.toFloat() / totalFrames.toFloat()) * 120f

    // Outer deep AMOLED ring + electric blue reactor bezel
    val outer = Path().apply { addCircle(cx, cy, r * 1.04f, Path.Direction.CW) }
    drawObsidianShell(canvas, outer, px, primary, accent)

    // Segmented rotating turbine coils around outer ring
    canvas.save()
    canvas.rotate(rotDeg, cx, cy)
    val coilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.025f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    for (k in 0 until 12) {
      val a = Math.toRadians(k * 30.0)
      canvas.drawLine(
        cx + cos(a).toFloat() * r * 0.72f,
        cy + sin(a).toFloat() * r * 0.72f,
        cx + cos(a).toFloat() * r * 0.94f,
        cy + sin(a).toFloat() * r * 0.94f,
        coilPaint,
      )
    }
    canvas.restore()

    // Glowing inner core ring + inverted arc reactor triangle
    val coreAlpha = if (frameIdx % 2 == 0) 64 else 40
    val coreFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = Color.argb(coreAlpha, Color.red(glow), Color.green(glow), Color.blue(glow))
    }
    canvas.drawCircle(cx, cy, r * 0.66f, coreFill)

    val innerRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.020f
      color = primary
    }
    canvas.drawCircle(cx, cy, r * 0.68f, innerRing)

    val outerTri = Path().apply {
      moveTo(cx - r * 0.56f, cy - r * 0.32f)
      lineTo(cx + r * 0.56f, cy - r * 0.32f)
      lineTo(cx, cy + r * 0.60f)
      close()
    }
    val triStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.015f
      strokeJoin = Paint.Join.ROUND
      color = Color.argb(145, 255, 255, 255)
    }
    canvas.drawPath(outerTri, triStroke)

    // Expressive cute smiling & blinking face centered inside the arc core
    drawExpressiveEyes(
      canvas = canvas,
      px = px,
      cx = cx,
      cy = cy,
      r = r * 0.78f,
      primary = Color.WHITE,
      accent = accent,
      eyeStyle = spec.eyeStyle,
      personality = spec.personality,
      state = state,
      reaction = reaction,
      frameIdx = frameIdx,
      isBlinkFrame = isBlinkFrame,
    )
    drawExpressiveMouth(
      canvas = canvas,
      px = px,
      cx = cx,
      cy = cy,
      r = r * 0.78f,
      primary = primary,
      eyeStyle = spec.eyeStyle,
      personality = spec.personality,
      state = state,
      reaction = reaction,
      frameIdx = frameIdx,
    )
  }

  /**
   * Renders silhouettes for all 12 new [NeonArchetype] entries. Returns `true` if caller should draw
   * standard expressive eyes/mouth on top, or `false` if this function painted a bespoke face.
   */
  fun drawExtendedArchetype(
    archetype: NeonArchetype,
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    spec: NeonPetSpec,
    frameIdx: Int,
    totalFrames: Int,
    wave: Float,
    isBlinkFrame: Boolean,
  ): Boolean {
    val crown = spec.earOrCrownStyle
    return when (archetype) {
      NeonArchetype.BUNNY -> {
        val flop = r * 0.08f * wave
        val leftEar = Path().apply {
          moveTo(cx - r * 0.44f, cy - r * 0.50f)
          cubicTo(cx - r * 0.68f, cy - r * 1.24f + flop, cx - r * 0.22f, cy - r * 1.28f + flop, cx - r * 0.14f, cy - r * 0.60f)
          close()
        }
        val rightEar = Path().apply {
          moveTo(cx + r * 0.14f, cy - r * 0.60f)
          cubicTo(cx + r * 0.22f, cy - r * 1.28f - flop, cx + r * 0.68f, cy - r * 1.24f - flop, cx + r * 0.44f, cy - r * 0.50f)
          close()
        }
        drawObsidianShell(canvas, leftEar, px, accent, primary)
        drawObsidianShell(canvas, rightEar, px, accent, primary)
        val head = Path().apply {
          addOval(RectF(cx - r * 0.80f, cy - r * 0.62f, cx + r * 0.80f, cy + r * 0.78f), Path.Direction.CW)
        }
        drawObsidianShell(canvas, head, px, primary, accent)
        true
      }

      NeonArchetype.PANDA -> {
        val earL = Path().apply { addCircle(cx - r * 0.64f, cy - r * 0.66f, r * 0.26f, Path.Direction.CW) }
        val earR = Path().apply { addCircle(cx + r * 0.64f, cy - r * 0.66f, r * 0.26f, Path.Direction.CW) }
        drawObsidianShell(canvas, earL, px, accent, primary)
        drawObsidianShell(canvas, earR, px, accent, primary)
        val head = Path().apply {
          addRoundRect(RectF(cx - r * 0.86f, cy - r * 0.66f, cx + r * 0.86f, cy + r * 0.78f), r * 0.54f, r * 0.48f, Path.Direction.CW)
        }
        drawObsidianShell(canvas, head, px, primary, accent)
        // Iconic panda/raccoon cheek patches
        val patchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = px * 0.015f
          color = accent
        }
        canvas.drawOval(RectF(cx - r * 0.58f, cy - r * 0.26f, cx - r * 0.12f, cy + r * 0.14f), patchPaint)
        canvas.drawOval(RectF(cx + r * 0.12f, cy - r * 0.26f, cx + r * 0.58f, cy + r * 0.14f), patchPaint)
        true
      }

      NeonArchetype.BEAR -> {
        val earL = Path().apply { addCircle(cx - r * 0.64f, cy - r * 0.66f, r * 0.27f, Path.Direction.CW) }
        val earR = Path().apply { addCircle(cx + r * 0.64f, cy - r * 0.66f, r * 0.27f, Path.Direction.CW) }
        drawObsidianShell(canvas, earL, px, accent, primary)
        drawObsidianShell(canvas, earR, px, accent, primary)
        val head = Path().apply {
          addRoundRect(RectF(cx - r * 0.86f, cy - r * 0.64f, cx + r * 0.86f, cy + r * 0.80f), r * 0.54f, r * 0.50f, Path.Direction.CW)
        }
        drawObsidianShell(canvas, head, px, primary, accent)
        if (crown == "SPIKE_CROWN") {
          val quill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.018f; color = accent }
          canvas.drawLine(cx - r * 0.36f, cy - r * 0.66f, cx - r * 0.50f, cy - r * 1.02f, quill)
          canvas.drawLine(cx, cy - r * 0.68f, cx, cy - r * 1.08f, quill)
          canvas.drawLine(cx + r * 0.36f, cy - r * 0.66f, cx + r * 0.50f, cy - r * 1.02f, quill)
        }
        true
      }

      NeonArchetype.PENGUIN -> {
        val tuft = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.019f; color = accent }
        canvas.drawLine(cx, cy - r * 0.72f, cx - r * 0.14f, cy - r * 1.02f, tuft)
        canvas.drawLine(cx, cy - r * 0.72f, cx + r * 0.16f, cy - r * 1.00f, tuft)
        val body = Path().apply {
          addOval(RectF(cx - r * 0.80f, cy - r * 0.74f, cx + r * 0.80f, cy + r * 0.84f), Path.Direction.CW)
        }
        drawObsidianShell(canvas, body, px, primary, accent)
        val beak = Path().apply {
          moveTo(cx - r * 0.14f, cy + r * 0.08f)
          lineTo(cx + r * 0.14f, cy + r * 0.08f)
          lineTo(cx, cy + r * 0.28f)
          close()
        }
        canvas.drawPath(beak, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xFFFFB800.toInt() })
        true
      }

      NeonArchetype.AXOLOTL -> {
        val gillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = px * 0.022f
          strokeCap = Paint.Cap.ROUND
          color = accent
        }
        for (side in listOf(-1f, 1f)) {
          for (i in 0..2) {
            val dy = (i - 1) * r * 0.26f + wave * r * 0.05f
            canvas.drawLine(cx + side * r * 0.72f, cy - r * 0.06f + dy * 0.5f, cx + side * r * 1.18f, cy - r * 0.16f + dy, gillPaint)
          }
        }
        val head = Path().apply {
          addOval(RectF(cx - r * 0.78f, cy - r * 0.56f, cx + r * 0.78f, cy + r * 0.68f), Path.Direction.CW)
        }
        drawObsidianShell(canvas, head, px, primary, accent)
        true
      }

      NeonArchetype.SHARK -> {
        val finShift = wave * r * 0.05f
        val fin = Path().apply {
          moveTo(cx - r * 0.16f, cy - r * 0.66f)
          quadTo(cx + r * 0.04f, cy - r * 1.24f + finShift, cx + r * 0.28f, cy - r * 0.64f)
          close()
        }
        drawObsidianShell(canvas, fin, px, accent, primary)
        val head = Path().apply {
          addOval(RectF(cx - r * 0.88f, cy - r * 0.68f, cx + r * 0.88f, cy + r * 0.76f), Path.Direction.CW)
        }
        drawObsidianShell(canvas, head, px, primary, accent)
        val gill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.015f; color = accent }
        canvas.drawLine(cx - r * 0.74f, cy + r * 0.08f, cx - r * 0.58f, cy + r * 0.22f, gill)
        canvas.drawLine(cx + r * 0.74f, cy + r * 0.08f, cx + r * 0.58f, cy + r * 0.22f, gill)
        true
      }

      NeonArchetype.CROWN_HELM -> {
        drawCrownOrHelm(canvas, px, cx, cy, r, primary, accent, glow, crown, wave)
        true
      }

      NeonArchetype.GAUNTLET -> {
        drawGauntletOrClaws(canvas, px, cx, cy, r, primary, accent, crown, frameIdx, totalFrames)
        crown == "GAUNTLET_CORE"
      }

      NeonArchetype.WAND_SNITCH -> {
        drawWizardingItem(canvas, px, cx, cy, r, primary, accent, glow, crown, frameIdx, wave)
        true
      }

      NeonArchetype.DROID -> {
        drawSciFiDroid(canvas, px, cx, cy, r, primary, accent, crown, frameIdx, totalFrames, isBlinkFrame)
        true
      }

      NeonArchetype.SAMURAI_ONI -> {
        drawSamuraiOrOni(canvas, px, cx, cy, r, primary, accent, crown, wave)
        true
      }

      NeonArchetype.SLIME -> {
        val squish = r * 0.08f * wave
        val blob = Path().apply {
          moveTo(cx - r * 0.88f - squish, cy + r * 0.42f)
          cubicTo(cx - r * 0.90f, cy - r * 0.78f + squish, cx + r * 0.90f, cy - r * 0.78f + squish, cx + r * 0.88f + squish, cy + r * 0.42f)
          quadTo(cx, cy + r * 0.90f - squish, cx - r * 0.88f - squish, cy + r * 0.42f)
          close()
        }
        drawObsidianShell(canvas, blob, px, primary, accent)
        if (crown == "GROOT_SPROUT") {
          val leaf = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.020f; color = 0xFF00FFA3.toInt() }
          canvas.drawLine(cx, cy - r * 0.62f, cx, cy - r * 1.06f, leaf)
          canvas.drawOval(RectF(cx, cy - r * 1.12f, cx + r * 0.34f, cy - r * 0.86f), leaf)
        }
        // Glossy slime sheen drop
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.argb(175, 255, 255, 255) }
        canvas.drawCircle(cx - r * 0.42f, cy - r * 0.36f, r * 0.07f, sheen)
        true
      }

      else -> true
    }
  }

  private fun drawCrownOrHelm(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    crown: String,
    wave: Float,
  ) {
    when {
      crown == "LOKI_HORNS" -> {
        val horn = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.025f; color = glow }
        val left = Path().apply { moveTo(cx - r * 0.34f, cy - r * 0.62f); quadTo(cx - r * 0.92f, cy - r * 1.24f, cx - r * 0.46f, cy - r * 1.28f) }
        val right = Path().apply { moveTo(cx + r * 0.34f, cy - r * 0.62f); quadTo(cx + r * 0.92f, cy - r * 1.24f, cx + r * 0.46f, cy - r * 1.28f) }
        canvas.drawPath(left, horn)
        canvas.drawPath(right, horn)
      }
      crown == "SCARLET_CROWN" || crown == "WAKANDA_CROWN" -> {
        val tiara = Path().apply {
          moveTo(cx - r * 0.56f, cy - r * 0.58f)
          lineTo(cx - r * 0.36f, cy - r * 0.96f)
          lineTo(cx, cy - r * 1.10f)
          lineTo(cx + r * 0.36f, cy - r * 0.96f)
          lineTo(cx + r * 0.56f, cy - r * 0.58f)
        }
        canvas.drawPath(tiara, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.022f; color = accent })
      }
      crown == "CAP_WINGS" || crown == "NOVA_STAR" -> {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.020f; color = accent }
        canvas.drawLine(cx - r * 0.72f, cy - r * 0.24f, cx - r * 1.12f, cy - r * 0.56f + wave * r * 0.05f, p)
        canvas.drawLine(cx + r * 0.72f, cy - r * 0.24f, cx + r * 1.12f, cy - r * 0.56f + wave * r * 0.05f, p)
      }
    }
    val helm = Path().apply {
      addRoundRect(RectF(cx - r * 0.78f, cy - r * 0.76f, cx + r * 0.78f, cy + r * 0.80f), r * 0.34f, r * 0.42f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, helm, px, primary, accent)
  }

  private fun drawGauntletOrClaws(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    crown: String,
    frameIdx: Int,
    totalFrames: Int,
  ) {
    if (crown == "CLAW_TRIPLE") {
      val claw = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.026f; strokeCap = Paint.Cap.ROUND; color = primary }
      for (i in -1..1) {
        val x = cx + i * r * 0.28f
        canvas.drawLine(x - r * 0.14f, cy - r * 0.76f, x + r * 0.14f, cy + r * 0.76f, claw)
      }
      return
    }
    val glove = Path().apply {
      addRoundRect(RectF(cx - r * 0.68f, cy - r * 0.72f, cx + r * 0.68f, cy + r * 0.86f), r * 0.24f, r * 0.24f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, glove, px, primary, accent)
    // 6 Infinity Stones across knuckles + center mind stone
    val rot = (frameIdx.toFloat() / totalFrames.toFloat())
    for (s in 0 until 5) {
      val sx = cx - r * 0.44f + s * r * 0.22f
      val sy = cy - r * 0.44f
      val stone = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = INFINITY_COLORS[(s + frameIdx) % 6] }
      canvas.drawCircle(sx, sy, r * (0.09f + rot * 0.02f), stone)
    }
    canvas.drawCircle(cx, cy + r * 0.08f, r * 0.17f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = INFINITY_COLORS[1] })
  }

  private fun drawWizardingItem(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    crown: String,
    frameIdx: Int,
    wave: Float,
  ) {
    when (crown) {
      "SNITCH_WINGS" -> {
        val flap = r * 0.24f * wave
        val wing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.020f; color = Color.WHITE }
        canvas.drawLine(cx - r * 0.62f, cy - r * 0.06f, cx - r * 1.24f, cy - r * 0.48f + flap, wing)
        canvas.drawLine(cx + r * 0.62f, cy - r * 0.06f, cx + r * 1.24f, cy - r * 0.48f + flap, wing)
      }
      "SORTING_HAT" -> {
        val brim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.022f; color = accent }
        val hatTip = Path().apply {
          moveTo(cx - r * 0.90f, cy - r * 0.46f)
          lineTo(cx - r * 0.16f, cy - r * 1.18f)
          lineTo(cx + r * 0.44f, cy - r * 0.92f)
          lineTo(cx + r * 0.90f, cy - r * 0.46f)
        }
        canvas.drawPath(hatTip, brim)
      }
      "HALLOWS_TRIAD" -> {
        val tri = Path().apply {
          moveTo(cx, cy - r * 1.06f)
          lineTo(cx + r * 0.88f, cy + r * 0.72f)
          lineTo(cx - r * 0.88f, cy + r * 0.72f)
          close()
        }
        drawObsidianShell(canvas, tri, px, primary, accent)
        return
      }
      "TIME_TURNER" -> {
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.018f; color = accent }
        canvas.save()
        canvas.rotate(frameIdx * 30f, cx, cy)
        canvas.drawOval(RectF(cx - r * 1.08f, cy - r * 0.46f, cx + r * 1.08f, cy + r * 0.46f), ring)
        canvas.restore()
      }
      "LIGHTNING_SCAR" -> {
        val bolt = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.020f; color = glow }
        canvas.drawLine(cx + r * 0.08f, cy - r * 0.60f, cx - r * 0.04f, cy - r * 0.42f, bolt)
        canvas.drawLine(cx - r * 0.04f, cy - r * 0.42f, cx + r * 0.10f, cy - r * 0.42f, bolt)
        canvas.drawLine(cx + r * 0.10f, cy - r * 0.42f, cx - r * 0.02f, cy - r * 0.24f, bolt)
      }
    }
    val orb = Path().apply { addCircle(cx, cy, r * 0.74f, Path.Direction.CW) }
    drawObsidianShell(canvas, orb, px, primary, accent)
  }

  private fun drawSciFiDroid(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    crown: String,
    frameIdx: Int,
    totalFrames: Int,
    isBlinkFrame: Boolean,
  ) {
    val body = Path().apply {
      addRoundRect(RectF(cx - r * 0.84f, cy - r * 0.72f, cx + r * 0.84f, cy + r * 0.76f), r * 0.42f, r * 0.42f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, body, px, primary, accent)
    if (crown == "FLUX_Y" || crown == "OMNITRIX" || crown == "TRON_DISC") {
      val deg = (frameIdx.toFloat() / totalFrames.toFloat()) * 180f
      canvas.save()
      canvas.rotate(deg, cx, cy)
      val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.016f; color = accent }
      canvas.drawCircle(cx, cy, r * 1.00f, rim)
      canvas.restore()
    } else if (!isBlinkFrame) {
      val antenna = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.018f; color = accent }
      canvas.drawLine(cx, cy - r * 0.72f, cx, cy - r * 1.06f, antenna)
      canvas.drawCircle(cx, cy - r * 1.06f, r * 0.09f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary })
    }
  }

  private fun drawSamuraiOrOni(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    crown: String,
    wave: Float,
  ) {
    val hornPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.025f; color = accent }
    if (crown == "ONI_HORNS" || crown == "SAMURAI_HELM") {
      val shift = wave * r * 0.04f
      canvas.drawLine(cx - r * 0.36f, cy - r * 0.62f, cx - r * 0.74f, cy - r * 1.12f + shift, hornPaint)
      canvas.drawLine(cx + r * 0.36f, cy - r * 0.62f, cx + r * 0.74f, cy - r * 1.12f + shift, hornPaint)
    }
    val mask = Path().apply {
      moveTo(cx, cy - r * 0.72f)
      lineTo(cx + r * 0.82f, cy - r * 0.36f)
      lineTo(cx + r * 0.66f, cy + r * 0.56f)
      lineTo(cx, cy + r * 0.88f)
      lineTo(cx - r * 0.66f, cy + r * 0.56f)
      lineTo(cx - r * 0.82f, cy - r * 0.36f)
      close()
    }
    drawObsidianShell(canvas, mask, px, primary, accent)
  }

  /**
   * Distinct amphibious [NeonArchetype.FROG] vector renderer across 6 frames:
   * wide rounded head, two raised bulging top eyes with blinking/pupil states,
   * wide curved neon smile + cheek glow, and subtle vertical hop/ribbit motion.
   */
  fun drawFrog(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    wave: Float,
    isBlinkFrame: Boolean,
  ) {
    // Subtle vertical hop / ribbit squash-and-stretch across 6 frames
    val hopOffset = -r * 0.09f * (if (frameIdx % 3 == 1) 1f else if (frameIdx % 3 == 2) 0.45f else 0f)
    val squashX = 1.0f + 0.045f * wave
    val stretchY = 1.0f - 0.035f * wave
    val frogCy = cy + r * 0.08f + hopOffset

    // Wide rounded amphibious head
    val headRect =
      RectF(
        cx - r * 0.94f * squashX,
        frogCy - r * 0.56f * stretchY,
        cx + r * 0.94f * squashX,
        frogCy + r * 0.68f * stretchY,
      )
    val headPath =
      Path().apply {
        addRoundRect(headRect, r * 0.64f, r * 0.52f, Path.Direction.CW)
      }
    drawObsidianShell(canvas, headPath, px, primary, accent)

    // Subtle webbed feet nubs near bottom corners on hop frames
    val footStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.017f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    val footLift = if (frameIdx % 3 == 1) -r * 0.05f else 0f
    canvas.drawArc(
      RectF(cx - r * 0.84f, frogCy + r * 0.50f + footLift, cx - r * 0.44f, frogCy + r * 0.78f + footLift),
      180f,
      180f,
      false,
      footStroke,
    )
    canvas.drawArc(
      RectF(cx + r * 0.44f, frogCy + r * 0.50f + footLift, cx + r * 0.84f, frogCy + r * 0.78f + footLift),
      180f,
      180f,
      false,
      footStroke,
    )

    // Two raised bulging top eye domes
    val eyeDx = r * 0.44f * squashX
    val eyeY = frogCy - r * 0.56f * stretchY
    val domeR = r * 0.27f
    val leftDome = Path().apply { addCircle(cx - eyeDx, eyeY, domeR, Path.Direction.CW) }
    val rightDome = Path().apply { addCircle(cx + eyeDx, eyeY, domeR, Path.Direction.CW) }
    drawObsidianShell(canvas, leftDome, px, primary, accent)
    drawObsidianShell(canvas, rightDome, px, primary, accent)

    // Raised eye pupils / blinking / emotion states
    val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary }
    val catchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.022f
      strokeCap = Paint.Cap.ROUND
      color = primary
    }

    when {
      state.currentAction == PetAction.SLEEP || isBlinkFrame -> {
        canvas.drawArc(
          RectF(cx - eyeDx - domeR * 0.55f, eyeY - domeR * 0.12f, cx - eyeDx + domeR * 0.55f, eyeY + domeR * 0.42f),
          15f,
          150f,
          false,
          linePaint,
        )
        canvas.drawArc(
          RectF(cx + eyeDx - domeR * 0.55f, eyeY - domeR * 0.12f, cx + eyeDx + domeR * 0.55f, eyeY + domeR * 0.42f),
          15f,
          150f,
          false,
          linePaint,
        )
      }
      state.currentAction == PetAction.HAPPY || reaction == PetReactionEffect.HEAD_PAT -> {
        canvas.drawArc(
          RectF(cx - eyeDx - domeR * 0.55f, eyeY - domeR * 0.30f, cx - eyeDx + domeR * 0.55f, eyeY + domeR * 0.30f),
          195f,
          150f,
          false,
          linePaint,
        )
        canvas.drawArc(
          RectF(cx + eyeDx - domeR * 0.55f, eyeY - domeR * 0.30f, cx + eyeDx + domeR * 0.55f, eyeY + domeR * 0.30f),
          195f,
          150f,
          false,
          linePaint,
        )
      }
      state.currentAction == PetAction.GLARE -> {
        canvas.drawLine(cx - eyeDx - domeR * 0.6f, eyeY - domeR * 0.25f, cx - eyeDx + domeR * 0.6f, eyeY - domeR * 0.05f, linePaint)
        canvas.drawLine(cx + eyeDx + domeR * 0.6f, eyeY - domeR * 0.25f, cx + eyeDx - domeR * 0.6f, eyeY - domeR * 0.05f, linePaint)
        canvas.drawCircle(cx - eyeDx, eyeY + domeR * 0.18f, domeR * 0.34f, pupilPaint)
        canvas.drawCircle(cx + eyeDx, eyeY + domeR * 0.18f, domeR * 0.34f, pupilPaint)
      }
      else -> {
        val pupilR = if (frameIdx % 2 == 1) domeR * 0.52f else domeR * 0.46f
        canvas.drawCircle(cx - eyeDx, eyeY, pupilR, pupilPaint)
        canvas.drawCircle(cx + eyeDx, eyeY, pupilR, pupilPaint)
        canvas.drawCircle(cx - eyeDx - pupilR * 0.32f, eyeY - pupilR * 0.32f, pupilR * 0.36f, catchPaint)
        canvas.drawCircle(cx + eyeDx - pupilR * 0.32f, eyeY - pupilR * 0.32f, pupilR * 0.36f, catchPaint)
      }
    }

    // Cheek glow pads
    drawCheekBlush(canvas, cx, frogCy + r * 0.02f, r * 1.12f, accent, intensity = 145)

    // Tiny twin nostrils between upper snout & mouth
    val nostrilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = accent }
    canvas.drawCircle(cx - r * 0.12f, frogCy - r * 0.08f, r * 0.036f, nostrilPaint)
    canvas.drawCircle(cx + r * 0.12f, frogCy - r * 0.08f, r * 0.036f, nostrilPaint)

    // Wide curved neon frog smile (or EAT/PANT mouth variants)
    val smilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.023f
      strokeCap = Paint.Cap.ROUND
      color = primary
    }
    when {
      state.currentAction == PetAction.PANT -> {
        val openH = if (frameIdx % 2 == 0) r * 0.24f else r * 0.16f
        canvas.drawArc(
          RectF(cx - r * 0.24f, frogCy + r * 0.10f, cx + r * 0.24f, frogCy + r * 0.10f + openH),
          0f,
          180f,
          false,
          smilePaint,
        )
      }
      state.currentAction == PetAction.EAT || reaction == PetReactionEffect.FEED -> {
        val chompR = if (frameIdx % 2 == 1) r * 0.17f else r * 0.11f
        canvas.drawCircle(cx, frogCy + r * 0.22f, chompR, smilePaint)
      }
      else -> {
        val ribbitSwell = if (frameIdx % 3 == 1) r * 0.05f else 0f
        canvas.drawArc(
          RectF(
            cx - r * 0.46f,
            frogCy - r * 0.02f,
            cx + r * 0.46f,
            frogCy + r * 0.36f + ribbitSwell,
          ),
          12f,
          156f,
          false,
          smilePaint,
        )
      }
    }
  }
}
