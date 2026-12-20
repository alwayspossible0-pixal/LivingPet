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
import com.manas.livingpet.widget.NeonCuteFacePainter.drawObsidianShell

/**
 * Powered by ALWAYS POSSIBLE — High-detail vector renderer for the 12 Iron Man Armory
 * suit and gadget [NeonArchetype] entries, preserving crisp 3-layer [ContrastCanvas] contrast
 * across 144x144 (3x2), 192x192 (2x2), and 256x256 (3x3) canvases with 6-frame animation.
 */
object IronManArmoryArtist {

  private val INFINITY_STONE_COLORS =
    intArrayOf(
      0xFF2979FF.toInt(), // Space
      0xFFFFD600.toInt(), // Mind
      0xFFFF1744.toInt(), // Reality
      0xFFAA00FF.toInt(), // Power
      0xFF00E676.toInt(), // Time
      0xFFFF6D00.toInt(), // Soul
    )

  fun drawArmoryArchetype(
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
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    totalFrames: Int,
    wave: Float,
    isBlinkFrame: Boolean,
  ) {
    when (archetype) {
      NeonArchetype.IRON_MAN_HELMET ->
        drawIronManHelmet(canvas, px, cx, cy, r, primary, accent, glow, spec, state, reaction, frameIdx, wave, isBlinkFrame)
      NeonArchetype.HULKBUSTER_SUIT ->
        drawHulkbusterSuit(canvas, px, cx, cy, r, primary, accent, glow, state, reaction, frameIdx, wave, isBlinkFrame)
      NeonArchetype.REPULSOR_PALM ->
        drawRepulsorPalmOrBeam(canvas, px, cx, cy, r, primary, accent, glow, spec.earOrCrownStyle, frameIdx, wave)
      NeonArchetype.ARC_REACTOR_TRIANGLE ->
        drawArcReactorVariant(canvas, px, cx, cy, r, primary, accent, glow, spec.earOrCrownStyle, state, frameIdx, totalFrames)
      NeonArchetype.NANO_GAUNTLET ->
        drawNanoGauntlet(canvas, px, cx, cy, r, primary, accent, glow, frameIdx, wave)
      NeonArchetype.NANO_SHIELD ->
        drawNanoShield(canvas, px, cx, cy, r, primary, accent, glow, frameIdx, wave)
      NeonArchetype.NANO_BLADE ->
        drawNanoBladeOrWeapon(canvas, px, cx, cy, r, primary, accent, glow, spec.earOrCrownStyle, frameIdx, wave)
      NeonArchetype.EDITH_GLASSES ->
        drawEdithGlasses(canvas, px, cx, cy, r, primary, accent, glow, frameIdx, wave, isBlinkFrame)
      NeonArchetype.JARVIS_CORE ->
        drawJarvisOrHudCore(canvas, px, cx, cy, r, primary, accent, glow, spec.earOrCrownStyle, frameIdx, totalFrames)
      NeonArchetype.STARK_BRIEFCASE ->
        drawStarkBriefcaseOrPod(canvas, px, cx, cy, r, primary, accent, glow, spec.earOrCrownStyle, frameIdx, wave)
      NeonArchetype.MISSILE_POD ->
        drawMissileOrThrusterPod(canvas, px, cx, cy, r, primary, accent, glow, spec.earOrCrownStyle, frameIdx, wave)
      NeonArchetype.STARK_BOT ->
        drawStarkBot(canvas, px, cx, cy, r, primary, accent, glow, spec.earOrCrownStyle, state, frameIdx, wave, isBlinkFrame)
      else -> Unit
    }
  }

  private fun drawIronManHelmet(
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
    wave: Float,
    isBlinkFrame: Boolean,
  ) {
    // Sculpted Mark-series helmet shell
    val outer =
      Path().apply {
        moveTo(cx, cy - r * 0.94f)
        cubicTo(cx + r * 0.62f, cy - r * 0.94f, cx + r * 0.84f, cy - r * 0.48f, cx + r * 0.78f, cy + r * 0.08f)
        lineTo(cx + r * 0.60f, cy + r * 0.68f)
        lineTo(cx + r * 0.24f, cy + r * 0.94f)
        lineTo(cx - r * 0.24f, cy + r * 0.94f)
        lineTo(cx - r * 0.60f, cy + r * 0.68f)
        lineTo(cx - r * 0.78f, cy + r * 0.08f)
        cubicTo(cx - r * 0.84f, cy - r * 0.48f, cx - r * 0.62f, cy - r * 0.94f, cx, cy - r * 0.94f)
        close()
      }
    drawObsidianShell(canvas, outer, px, primary, accent)

    // Gold/Silver Inner Faceplate contour
    val plate =
      Path().apply {
        moveTo(cx - r * 0.28f, cy - r * 0.66f)
        lineTo(cx - r * 0.14f, cy - r * 0.44f)
        lineTo(cx + r * 0.14f, cy - r * 0.44f)
        lineTo(cx + r * 0.28f, cy - r * 0.66f)
        lineTo(cx + r * 0.56f, cy - r * 0.34f)
        lineTo(cx + r * 0.48f, cy + r * 0.22f)
        lineTo(cx + r * 0.34f, cy + r * 0.52f)
        lineTo(cx + r * 0.20f, cy + r * 0.72f)
        lineTo(cx - r * 0.20f, cy + r * 0.72f)
        lineTo(cx - r * 0.34f, cy + r * 0.52f)
        lineTo(cx - r * 0.48f, cy + r * 0.22f)
        lineTo(cx - r * 0.56f, cy - r * 0.34f)
        close()
      }
    val seamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.017f
      strokeJoin = Paint.Join.ROUND
      color = accent
    }
    canvas.drawPath(plate, seamPaint)

    // Brow crease & jaw line
    val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.013f
      strokeCap = Paint.Cap.ROUND
      color = primary
    }
    canvas.drawLine(cx - r * 0.22f, cy + r * 0.44f, cx + r * 0.22f, cy + r * 0.44f, detailPaint)
    canvas.drawLine(cx - r * 0.32f, cy + r * 0.54f, cx + r * 0.32f, cy + r * 0.54f, seamPaint)

    // Mark VI / Nano forehead triangle crest or stealth visor trim
    if (spec.earOrCrownStyle.contains("TRIANGLE") || spec.earOrCrownStyle.contains("PRIME")) {
      canvas.drawLine(cx, cy - r * 0.88f, cx, cy - r * 0.48f, seamPaint)
    }

    // Emotion-reactive glowing arc slit eyes
    val isAlert =
      state.currentAction == PetAction.PLAY ||
        state.currentAction == PetAction.GLARE ||
        reaction == PetReactionEffect.BODY_POKE
    val isSleeping = state.currentAction == PetAction.SLEEP || isBlinkFrame
    val isHappy = state.currentAction == PetAction.HAPPY || reaction == PetReactionEffect.HEAD_PAT
    val eyeColor =
      when {
        state.currentAction == PetAction.PANT -> 0xFFFF3355.toInt()
        isSleeping -> 0xFF3A5A78.toInt()
        isAlert && frameIdx % 2 == 0 -> Color.WHITE
        else -> glow
      }

    if (isSleeping) {
      val dimSlit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.018f
        strokeCap = Paint.Cap.ROUND
        color = eyeColor
      }
      canvas.drawLine(cx - r * 0.44f, cy - r * 0.06f, cx - r * 0.14f, cy - r * 0.02f, dimSlit)
      canvas.drawLine(cx + r * 0.14f, cy - r * 0.02f, cx + r * 0.44f, cy - r * 0.06f, dimSlit)
    } else {
      val eyeH = if (isHappy) r * 0.13f else if (state.currentAction == PetAction.GLARE) r * 0.065f else r * 0.095f
      val flare = if (frameIdx % 2 == 0) 1.06f else 1.0f
      val eyeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = eyeColor }
      val leftEye = Path().apply {
        moveTo(cx - r * 0.46f, cy - r * 0.13f)
        lineTo(cx - r * 0.12f, cy - r * 0.07f)
        lineTo(cx - r * 0.16f, cy - r * 0.07f + eyeH * flare)
        lineTo(cx - r * 0.42f, cy - r * 0.10f + eyeH * flare)
        close()
      }
      val rightEye = Path().apply {
        moveTo(cx + r * 0.46f, cy - r * 0.13f)
        lineTo(cx + r * 0.12f, cy - r * 0.07f)
        lineTo(cx + r * 0.16f, cy - r * 0.07f + eyeH * flare)
        lineTo(cx + r * 0.42f, cy - r * 0.10f + eyeH * flare)
        close()
      }
      canvas.drawPath(leftEye, eyeFill)
      canvas.drawPath(rightEye, eyeFill)
    }

    // Cheek micro-pulse chevrons
    val pulseGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.012f
      color = Color.argb((120 + 70 * ((wave + 1f) * 0.5f)).toInt(), Color.red(glow), Color.green(glow), Color.blue(glow))
    }
    canvas.drawLine(cx - r * 0.66f, cy + r * 0.02f, cx - r * 0.52f, cy + r * 0.24f, pulseGlow)
    canvas.drawLine(cx + r * 0.66f, cy + r * 0.02f, cx + r * 0.52f, cy + r * 0.24f, pulseGlow)
  }

  private fun drawHulkbusterSuit(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    wave: Float,
    isBlinkFrame: Boolean,
  ) {
    // Broad heavy shoulder cowl & piston armor
    val shift = wave * r * 0.028f
    val shoulderL = Path().apply {
      addRoundRect(RectF(cx - r * 1.02f, cy - r * 0.24f + shift, cx - r * 0.56f, cy + r * 0.64f), r * 0.20f, r * 0.20f, Path.Direction.CW)
    }
    val shoulderR = Path().apply {
      addRoundRect(RectF(cx + r * 0.56f, cy - r * 0.24f + shift, cx + r * 1.02f, cy + r * 0.64f), r * 0.20f, r * 0.20f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, shoulderL, px, primary, accent)
    drawObsidianShell(canvas, shoulderR, px, primary, accent)

    // Wide armored dome
    val dome = Path().apply {
      addRoundRect(RectF(cx - r * 0.72f, cy - r * 0.88f, cx + r * 0.72f, cy + r * 0.78f), r * 0.42f, r * 0.46f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, dome, px, accent, primary)

    // Hydraulic brow armor overhang
    val brow = Path().apply {
      moveTo(cx - r * 0.56f, cy - r * 0.36f)
      lineTo(cx, cy - r * 0.16f)
      lineTo(cx + r * 0.56f, cy - r * 0.36f)
    }
    canvas.drawPath(brow, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.022f
      strokeJoin = Paint.Join.ROUND
      color = primary
    })

    // Glowing recessed visor & mini chest arc core
    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = if (state.currentAction == PetAction.SLEEP || isBlinkFrame) 0xFF3A5A78.toInt() else glow
    }
    val eyeW = if (reaction == PetReactionEffect.HEAD_PAT) r * 0.22f else r * 0.20f
    canvas.drawRoundRect(RectF(cx - r * 0.44f, cy - r * 0.10f, cx - r * 0.44f + eyeW, cy + r * 0.02f), r * 0.03f, r * 0.03f, eyePaint)
    canvas.drawRoundRect(RectF(cx + r * 0.44f - eyeW, cy - r * 0.10f, cx + r * 0.44f, cy + r * 0.02f), r * 0.03f, r * 0.03f, eyePaint)

    val coreR = r * (if (frameIdx % 2 == 0) 0.19f else 0.16f)
    canvas.drawCircle(cx, cy + r * 0.42f, coreR, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = glow })
    canvas.drawCircle(cx, cy + r * 0.42f, r * 0.25f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.016f
      color = accent
    })
  }

  private fun drawRepulsorPalmOrBeam(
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
    if (crown == "UNI_BEAM" || crown == "PROTON_CANNON") {
      // Wide cannon housing + expanding beam burst
      val barrel = Path().apply {
        addRoundRect(RectF(cx - r * 0.78f, cy - r * 0.56f, cx + r * 0.78f, cy + r * 0.56f), r * 0.28f, r * 0.28f, Path.Direction.CW)
      }
      drawObsidianShell(canvas, barrel, px, primary, accent)
      val ringScale = 0.34f + (frameIdx % 3) * 0.16f
      canvas.drawCircle(cx, cy, r * 0.44f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.020f
        color = accent
      })
      canvas.drawCircle(cx, cy, r * ringScale, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.018f
        color = glow
      })
      canvas.drawCircle(cx, cy, r * (0.22f + 0.04f * wave), Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
      })
      return
    }

    // Armored gauntlet palm silhouette with 4 splayed finger tips + thumb
    val fingerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.040f
      strokeCap = Paint.Cap.ROUND
      color = primary
    }
    for (i in -1..2) {
      val fx = cx + (i - 0.5f) * r * 0.26f
      val tipY = cy - r * (0.94f - kotlin.math.abs(i - 0.5f) * 0.08f)
      canvas.drawLine(fx, cy - r * 0.24f, fx * 0.99f + (i - 0.5f) * r * 0.03f, tipY, fingerPaint)
    }
    canvas.drawLine(cx - r * 0.46f, cy + r * 0.14f, cx - r * 0.88f, cy - r * 0.16f, fingerPaint)

    val palm = Path().apply {
      addRoundRect(RectF(cx - r * 0.56f, cy - r * 0.36f, cx + r * 0.56f, cy + r * 0.76f), r * 0.26f, r * 0.26f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, palm, px, primary, accent)

    // Expanding concentric repulsor blast wave
    val waveR = r * (0.24f + ((frameIdx % 4) * 0.10f))
    canvas.drawCircle(cx, cy + r * 0.18f, waveR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.017f
      color = glow
    })
    canvas.drawCircle(cx, cy + r * 0.18f, r * 0.18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = Color.WHITE
    })
  }

  private fun drawArcReactorVariant(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    crown: String,
    state: PetStateVector,
    frameIdx: Int,
    totalFrames: Int,
  ) {
    val rotDeg = (frameIdx.toFloat() / totalFrames.toFloat()) * 120f
    val outer = Path().apply {
      if (crown == "MARK85_NANO") {
        for (i in 0 until 6) {
          val rad = Math.toRadians(i * 60.0 - 90.0)
          val hx = cx + cos(rad).toFloat() * r * 1.00f
          val hy = cy + sin(rad).toFloat() * r * 1.00f
          if (i == 0) moveTo(hx, hy) else lineTo(hx, hy)
        }
        close()
      } else {
        addCircle(cx, cy, r * 0.98f, Path.Direction.CW)
      }
    }
    drawObsidianShell(canvas, outer, px, primary, accent)

    canvas.save()
    canvas.rotate(rotDeg, cx, cy)
    val segCount = if (crown == "MARK1_PROOF") 8 else 10
    val coilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.024f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    for (k in 0 until segCount) {
      val a = Math.toRadians(k * (360.0 / segCount))
      canvas.drawLine(
        cx + cos(a).toFloat() * r * 0.66f,
        cy + sin(a).toFloat() * r * 0.66f,
        cx + cos(a).toFloat() * r * 0.88f,
        cy + sin(a).toFloat() * r * 0.88f,
        coilPaint,
      )
    }
    canvas.restore()

    // Inverted glowing Mark VI triangle or circular core
    val tri = Path().apply {
      moveTo(cx - r * 0.58f, cy - r * 0.34f)
      lineTo(cx + r * 0.58f, cy - r * 0.34f)
      lineTo(cx, cy + r * 0.62f)
      close()
    }
    canvas.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.022f
      strokeJoin = Paint.Join.ROUND
      color = glow
    })

    val coreAlpha = if (state.currentAction == PetAction.SLEEP) 115 else if (frameIdx % 2 == 0) 245 else 185
    canvas.drawCircle(
      cx,
      cy,
      r * 0.26f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(coreAlpha, Color.red(glow), Color.green(glow), Color.blue(glow))
      },
    )
    canvas.drawCircle(cx, cy, r * 0.13f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE })
  }

  private fun drawNanoGauntlet(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    frameIdx: Int,
    wave: Float,
  ) {
    // Articulated armored fingertips + wrist
    val tipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.036f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    for (i in 0..3) {
      val kx = cx - r * 0.39f + i * r * 0.26f
      canvas.drawLine(kx, cy - r * 0.44f, kx, cy - r * 0.90f - (if (i == 1 || i == 2) r * 0.06f else 0f), tipPaint)
    }
    val gauntletBody = Path().apply {
      addRoundRect(RectF(cx - r * 0.64f, cy - r * 0.52f, cx + r * 0.64f, cy + r * 0.86f), r * 0.24f, r * 0.24f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, gauntletBody, px, primary, accent)

    // Armor nano-circuit veins
    val seam = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.015f; color = accent }
    canvas.drawLine(cx - r * 0.44f, cy + r * 0.24f, cx + r * 0.44f, cy + r * 0.24f, seam)
    canvas.drawLine(cx, cy + r * 0.24f, cx, cy + r * 0.72f, seam)

    // 4 Knuckle Infinity Stones + Thumb Time Stone + Mind Stone Center
    val pulse = 0.082f + 0.018f * ((wave + 1f) * 0.5f)
    for (k in 0..3) {
      val sx = cx - r * 0.39f + k * r * 0.26f
      canvas.drawCircle(sx, cy - r * 0.32f, r * pulse, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = INFINITY_STONE_COLORS[(k + frameIdx) % 6]
      })
    }
    canvas.drawCircle(cx - r * 0.48f, cy + r * 0.06f, r * 0.095f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = INFINITY_STONE_COLORS[(4 + frameIdx) % 6]
    })
    canvas.drawCircle(cx, cy + r * 0.02f, r * (0.16f + 0.02f * wave), Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = glow
    })
  }

  private fun drawNanoShield(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    frameIdx: Int,
    wave: Float,
  ) {
    // Swept holographic hexagon Stark deflector shield
    val shield = Path().apply {
      moveTo(cx, cy - r * 0.96f)
      lineTo(cx + r * 0.86f, cy - r * 0.54f)
      lineTo(cx + r * 0.68f, cy + r * 0.48f)
      lineTo(cx, cy + r * 0.96f)
      lineTo(cx - r * 0.68f, cy + r * 0.48f)
      lineTo(cx - r * 0.86f, cy - r * 0.54f)
      close()
    }
    drawObsidianShell(canvas, shield, px, primary, accent)

    // Shimmering internal honeycomb lattice
    val hexPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.017f
      color = if (frameIdx % 2 == 0) glow else accent
    }
    val innerHex = Path().apply {
      val hr = r * (0.46f + 0.04f * wave)
      for (i in 0 until 6) {
        val a = Math.toRadians(i * 60.0 - 90.0)
        val x = cx + cos(a).toFloat() * hr
        val y = cy + sin(a).toFloat() * hr
        if (i == 0) moveTo(x, y) else lineTo(x, y)
      }
      close()
    }
    canvas.drawPath(innerHex, hexPaint)
    canvas.drawLine(cx, cy - r * 0.92f, cx, cy + r * 0.92f, hexPaint)
    canvas.drawLine(cx - r * 0.80f, cy - r * 0.48f, cx + r * 0.80f, cy + r * 0.42f, hexPaint)
    canvas.drawLine(cx + r * 0.80f, cy - r * 0.48f, cx - r * 0.80f, cy + r * 0.42f, hexPaint)
  }

  private fun drawNanoBladeOrWeapon(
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
    canvas.save()
    canvas.rotate(-22f + wave * 6f, cx, cy)
    if (crown == "NANO_HAMMER") {
      val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.040f; color = accent }
      canvas.drawLine(cx, cy - r * 0.16f, cx, cy + r * 0.92f, handle)
      val head = Path().apply {
        addRoundRect(RectF(cx - r * 0.72f, cy - r * 0.78f, cx + r * 0.72f, cy - r * 0.12f), r * 0.18f, r * 0.18f, Path.Direction.CW)
      }
      drawObsidianShell(canvas, head, px, primary, accent)
      canvas.drawCircle(cx, cy - r * 0.45f, r * 0.15f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = glow })
    } else {
      val blade = Path().apply {
        moveTo(cx, cy - r * 1.02f)
        lineTo(cx + r * 0.28f, cy - r * 0.28f)
        lineTo(cx + r * 0.22f, cy + r * 0.44f)
        lineTo(cx + r * 0.48f, cy + r * 0.56f)
        lineTo(cx, cy + r * 0.92f)
        lineTo(cx - r * 0.48f, cy + r * 0.56f)
        lineTo(cx - r * 0.22f, cy + r * 0.44f)
        lineTo(cx - r * 0.28f, cy - r * 0.28f)
        close()
      }
      drawObsidianShell(canvas, blade, px, primary, accent)
      val spine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * (if (frameIdx % 2 == 0) 0.024f else 0.017f)
        strokeCap = Paint.Cap.ROUND
        color = glow
      }
      canvas.drawLine(cx, cy - r * 0.88f, cx, cy + r * 0.72f, spine)
    }
    canvas.restore()
  }

  private fun drawEdithGlasses(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    frameIdx: Int,
    wave: Float,
    isBlinkFrame: Boolean,
  ) {
    val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.024f
      strokeJoin = Paint.Join.ROUND
      color = accent
    }
    val leftLens = Path().apply {
      addRoundRect(RectF(cx - r * 0.96f, cy - r * 0.38f, cx - r * 0.10f, cy + r * 0.40f), r * 0.18f, r * 0.22f, Path.Direction.CW)
    }
    val rightLens = Path().apply {
      addRoundRect(RectF(cx + r * 0.10f, cy - r * 0.38f, cx + r * 0.96f, cy + r * 0.40f), r * 0.18f, r * 0.22f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, leftLens, px, primary, accent)
    drawObsidianShell(canvas, rightLens, px, primary, accent)
    // Top brow bar + nose bridge
    canvas.drawLine(cx - r * 0.84f, cy - r * 0.38f, cx + r * 0.84f, cy - r * 0.38f, framePaint)
    canvas.drawLine(cx - r * 0.12f, cy - r * 0.08f, cx + r * 0.12f, cy - r * 0.08f, framePaint)

    if (!isBlinkFrame) {
      val scanY = cy - r * 0.24f + ((frameIdx % 5) / 4f) * r * 0.50f
      val hudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.015f
        color = glow
      }
      canvas.drawLine(cx - r * 0.84f, scanY, cx - r * 0.22f, scanY, hudPaint)
      canvas.drawLine(cx + r * 0.22f, scanY, cx + r * 0.84f, scanY, hudPaint)
      // HUD crosshair circle in right lens
      canvas.drawCircle(cx + r * 0.53f, cy + wave * r * 0.03f, r * 0.15f, hudPaint)
    }
  }

  private fun drawJarvisOrHudCore(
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
    totalFrames: Int,
  ) {
    val deg = (frameIdx.toFloat() / totalFrames.toFloat()) * 120f
    val ring1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.022f; color = primary }
    val ring2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.018f; color = accent }
    canvas.save()
    canvas.rotate(deg, cx, cy)
    canvas.drawArc(RectF(cx - r * 0.94f, cy - r * 0.94f, cx + r * 0.94f, cy + r * 0.94f), 15f, 130f, false, ring1)
    canvas.drawArc(RectF(cx - r * 0.94f, cy - r * 0.94f, cx + r * 0.94f, cy + r * 0.94f), 195f, 130f, false, ring1)
    canvas.drawArc(RectF(cx - r * 0.68f, cy - r * 0.68f, cx + r * 0.68f, cy + r * 0.68f), -45f, 220f, false, ring2)
    canvas.restore()

    // Neural core & voice equalizer bars
    val core = Path().apply { addCircle(cx, cy, r * 0.44f, Path.Direction.CW) }
    drawObsidianShell(canvas, core, px, primary, accent)
    val eqPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.022f
      strokeCap = Paint.Cap.ROUND
      color = glow
    }
    for (b in -2..2) {
      val bx = cx + b * r * 0.11f
      val bh = r * (0.12f + 0.14f * kotlin.math.abs(sin(((frameIdx + b + 3) * 0.9).toFloat())))
      canvas.drawLine(bx, cy - bh, bx, cy + bh, eqPaint)
    }
    if (crown == "FRIDAY_HUD") {
      canvas.drawCircle(cx, cy, r * 0.56f, ring2)
    }
  }

  private fun drawStarkBriefcaseOrPod(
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
    if (crown == "VERONICA_POD") {
      val pod = Path().apply {
        moveTo(cx, cy - r * 0.96f)
        lineTo(cx + r * 0.64f, cy - r * 0.34f)
        lineTo(cx + r * 0.72f, cy + r * 0.66f)
        lineTo(cx, cy + r * 0.92f)
        lineTo(cx - r * 0.72f, cy + r * 0.66f)
        lineTo(cx - r * 0.64f, cy - r * 0.34f)
        close()
      }
      drawObsidianShell(canvas, pod, px, primary, accent)
      canvas.drawCircle(cx, cy + r * 0.06f, r * (0.24f + 0.03f * wave), Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = glow })
      return
    }

    // Handle loop above briefcase
    val handle = Path().apply {
      addRoundRect(RectF(cx - r * 0.32f, cy - r * 0.88f, cx + r * 0.32f, cy - r * 0.48f), r * 0.10f, r * 0.10f, Path.Direction.CW)
    }
    canvas.drawPath(handle, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.022f; color = accent })

    // Mark V armored briefcase shell with unfolding panel gap
    val split = if (frameIdx % 2 == 1) r * 0.05f else 0f
    val box = Path().apply {
      addRoundRect(RectF(cx - r * 0.88f, cy - r * 0.54f - split, cx + r * 0.88f, cy + r * 0.68f + split), r * 0.16f, r * 0.16f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, box, px, primary, accent)
    val rib = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.018f; color = accent }
    canvas.drawLine(cx - r * 0.86f, cy + r * 0.06f, cx + r * 0.86f, cy + r * 0.06f, rib)
    canvas.drawCircle(cx, cy + r * 0.06f, r * 0.16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = glow })
  }

  private fun drawMissileOrThrusterPod(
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
    val body = Path().apply {
      addRoundRect(RectF(cx - r * 0.86f, cy - r * 0.68f, cx + r * 0.86f, cy + r * 0.56f), r * 0.24f, r * 0.24f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, body, px, primary, accent)

    if (crown == "WING_THRUSTER" || crown == "BOOT_JET") {
      // Twin bright jet nozzles below pod
      val jetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = glow
      }
      val jetLen = r * (0.34f + 0.10f * ((wave + 1f) * 0.5f))
      val leftFlame = Path().apply {
        moveTo(cx - r * 0.48f, cy + r * 0.56f)
        lineTo(cx - r * 0.18f, cy + r * 0.56f)
        lineTo(cx - r * 0.33f, cy + r * 0.56f + jetLen)
        close()
      }
      val rightFlame = Path().apply {
        moveTo(cx + r * 0.18f, cy + r * 0.56f)
        lineTo(cx + r * 0.48f, cy + r * 0.56f)
        lineTo(cx + r * 0.33f, cy + r * 0.56f + jetLen)
        close()
      }
      canvas.drawPath(leftFlame, jetPaint)
      canvas.drawPath(rightFlame, jetPaint)
    } else {
      // 2x3 staggered glowing micro-missile warheads / gatling barrels
      for (row in 0..1) {
        for (col in -1..1) {
          val mx = cx + col * r * 0.44f
          val my = cy - r * 0.26f + row * r * 0.42f
          val hot = ((row * 3 + col + 1 + frameIdx) % 3 == 0)
          canvas.drawCircle(mx, my, r * 0.13f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = px * 0.015f
            color = accent
          })
          canvas.drawCircle(mx, my, r * 0.075f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (hot) Color.WHITE else glow
          })
        }
      }
    }
  }

  private fun drawStarkBot(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    crown: String,
    state: PetStateVector,
    frameIdx: Int,
    wave: Float,
    isBlinkFrame: Boolean,
  ) {
    if (crown == "DUM_E_BOT") {
      // Hydraulic articulated arm + swiveling camera optic head
      val armPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.028f
        strokeCap = Paint.Cap.ROUND
        color = accent
      }
      canvas.drawLine(cx - r * 0.56f, cy + r * 0.82f, cx + r * 0.56f, cy + r * 0.82f, armPaint)
      canvas.drawLine(cx, cy + r * 0.80f, cx - r * 0.24f, cy + r * 0.28f, armPaint)
      canvas.drawLine(cx - r * 0.24f, cy + r * 0.28f, cx, cy - r * 0.16f + wave * r * 0.04f, armPaint)

      val camHead = Path().apply {
        addRoundRect(RectF(cx - r * 0.58f, cy - r * 0.78f, cx + r * 0.58f, cy - r * 0.10f), r * 0.24f, r * 0.24f, Path.Direction.CW)
      }
      drawObsidianShell(canvas, camHead, px, primary, accent)
      if (!isBlinkFrame && state.currentAction != PetAction.SLEEP) {
        canvas.drawCircle(cx, cy - r * 0.44f, r * 0.17f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = glow })
        canvas.drawCircle(cx - r * 0.05f, cy - r * 0.49f, r * 0.06f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE })
      } else {
        canvas.drawLine(cx - r * 0.18f, cy - r * 0.44f, cx + r * 0.18f, cy - r * 0.44f, armPaint)
      }
      return
    }

    // Iron Legion Sentry Drone / Suit head
    val sentry = Path().apply {
      addRoundRect(RectF(cx - r * 0.76f, cy - r * 0.76f, cx + r * 0.76f, cy + r * 0.78f), r * 0.34f, r * 0.34f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, sentry, px, primary, accent)
    val eyeColor = if (state.currentAction == PetAction.SLEEP || isBlinkFrame) 0xFF3A5A78.toInt() else glow
    val optic = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = eyeColor }
    canvas.drawRoundRect(RectF(cx - r * 0.46f, cy - r * 0.14f, cx - r * 0.12f, cy + r * 0.02f), r * 0.04f, r * 0.04f, optic)
    canvas.drawRoundRect(RectF(cx + r * 0.12f, cy - r * 0.14f, cx + r * 0.46f, cy + r * 0.02f), r * 0.04f, r * 0.04f, optic)
    val chest = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = if (frameIdx % 2 == 0) glow else accent
    }
    canvas.drawCircle(cx, cy + r * 0.40f, r * 0.16f, chest)
  }
}
