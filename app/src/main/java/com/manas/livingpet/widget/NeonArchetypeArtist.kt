// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.NeonArchetype
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector

/**
 * Powered by ALWAYS POSSIBLE — Bespoke 144x144 AMOLED neon vector renderer supporting all 31
 * [NeonArchetype] shapes (prebuilt neon pets, Marvel/Wizarding/Sci-Fi items, Frog, Box/Cube, and AI pets).
 */
object NeonArchetypeArtist {

  private const val CRIMSON = 0xFFFF3355.toInt()
  private const val AMBER = 0xFFFFB800.toInt()
  private const val SLEEP_BLUE = 0xFF6BA6FF.toInt()
  private const val CYAN = 0xFF00F0FF.toInt()
  private const val HEART_PINK = 0xFFFF5C8A.toInt()

  private val INFINITY_STONE_COLORS =
    intArrayOf(
      0xFF2979FF.toInt(), // Space
      0xFFFFD600.toInt(), // Mind
      0xFFFF1744.toInt(), // Reality
      0xFFAA00FF.toInt(), // Power
      0xFF00E676.toInt(), // Time
      0xFFFF6D00.toInt(), // Soul
    )

  fun renderSingleSpecFrame(
    spec: NeonPetSpec,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIndex: Int,
    totalFrames: Int,
    px: Int,
    transparentBackdrop: Boolean,
    transparentFullBleed: Boolean = false,
    widthPx: Int = px,
    heightPx: Int = px,
    batPct: Int = state.energyPct,
    tempC: Float = 32.0f,
  ): Bitmap {
    val maxAllowedPx =
      if (transparentFullBleed) WidgetPetRenderer.MAX_HD_FRAME_SIZE_PX
      else WidgetPetRenderer.FRAME_SIZE_PX
    val safeW = widthPx.coerceIn(96, maxAllowedPx)
    val safeH = heightPx.coerceIn(96, maxAllowedPx)
    val safePx = minOf(safeW, safeH)
    val count = totalFrames.coerceAtLeast(3)
    val idx = ((frameIndex % count) + count) % count
    val phase = (idx.toFloat() / count.toFloat()) * (2f * PI.toFloat())
    val wave = sin(phase)

    val bounceMul = if (spec.motionStyle.contains("BOUNCE", ignoreCase = true)) 1.5f else 1.0f
    val breathScale = 1.0f + 0.042f * wave
    val bobY =
      if (transparentFullBleed) -safePx * 0.012f * bounceMul * cos(phase)
      else -safePx * 0.024f * bounceMul * cos(phase)
    val cx = safeW / 2f
    val cy = safeH / 2f + bobY
    val r =
      if (transparentFullBleed) safePx * 0.42f * breathScale
      else safePx * 0.305f * breathScale

    val primary = parseHexOrDefault(spec.primaryHex, CYAN)
    val accent = parseHexOrDefault(spec.accentHex, 0xFF7C4DFF.toInt())
    val baseGlow = parseHexOrDefault(spec.glowHex, primary)

    val moodOverride =
      when {
        state.currentAction == PetAction.PANT || state.heatStress >= 0.60f -> CRIMSON
        state.currentAction == PetAction.SLEEP -> SLEEP_BLUE
        state.currentAction == PetAction.EAT -> AMBER
        else -> baseGlow
      }
    val strokeTint = if (state.currentAction == PetAction.PANT) moodOverride else primary

    val archetype =
      runCatching { NeonArchetype.valueOf(spec.archetype.uppercase(Locale.US)) }
        .getOrDefault(NeonArchetype.CAT)
    val skipBackdropField =
      archetype == NeonArchetype.IRON_MAN_FULL_BODY ||
        archetype == NeonArchetype.STARK_HOLOGRAM_3D ||
        archetype == NeonArchetype.CUSTOM_PHOTO_SUIT

    val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
    val rawCanvas = Canvas(bitmap)
    if (transparentFullBleed && !skipBackdropField) {
      WidgetPetRenderer.drawBoundingBoxAmbientField(
        rawCanvas = rawCanvas,
        widthPx = safeW,
        heightPx = safeH,
        cx = cx,
        cy = safeH / 2f,
        primary = moodOverride,
        accent = accent,
        intensity = state.intensity,
        frameIdx = idx,
        totalFrames = count,
        wave = wave,
      )
    } else if (!transparentFullBleed && !skipBackdropField) {
      val auraAlpha = ((0.24f + state.intensity * 0.22f + 0.06f * (wave + 1f) * 0.5f) * 255)
        .toInt()
        .coerceIn(36, 165)
      val auraColor =
        Color.argb(
          auraAlpha,
          Color.red(moodOverride),
          Color.green(moodOverride),
          Color.blue(moodOverride),
        )
      val auraPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader =
            RadialGradient(
              cx,
              safeH / 2f,
              safePx * 0.47f,
              intArrayOf(auraColor, Color.TRANSPARENT),
              floatArrayOf(0.18f, 1f),
              Shader.TileMode.CLAMP,
            )
        }
      rawCanvas.drawCircle(cx, safeH / 2f, safePx * 0.47f, auraPaint)

      if (!transparentBackdrop) {
        val ringPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = safePx * 0.013f
            color = Color.argb(if (idx % 2 == 0) 115 else 70, Color.red(accent), Color.green(accent), Color.blue(accent))
          }
        rawCanvas.drawCircle(cx, safeH / 2f, safePx * 0.39f, ringPaint)
      }
    }
    val canvas =
      ContrastCanvas(
        delegate = rawCanvas,
        universalContrast = transparentFullBleed,
        scaleFactor = safePx.toFloat() / WidgetPetRenderer.FRAME_SIZE_PX.toFloat(),
      )

    val isBlinkFrame =
      idx == (count - 1) &&
        reaction == PetReactionEffect.NONE &&
        state.currentAction in setOf(PetAction.IDLE, PetAction.CURIOUS, PetAction.HAPPY)

    val drawStandardFace =
      when (archetype) {
        NeonArchetype.CAT -> {
          drawCatVariant(canvas, safePx, cx, cy, r, strokeTint, accent, spec.earOrCrownStyle, idx, wave)
          true
        }
        NeonArchetype.FOX -> {
          drawFox(canvas, safePx, cx, cy, r, strokeTint, accent, idx, wave)
          true
        }
        NeonArchetype.BOT -> {
          drawBotVariant(canvas, safePx, cx, cy, r, strokeTint, accent, spec.earOrCrownStyle, idx, count, wave)
          true
        }
        NeonArchetype.ORB -> {
          drawOrbVariant(canvas, safePx, cx, cy, r, strokeTint, accent, spec.glowHex, spec.earOrCrownStyle, idx, count)
          true
        }
        NeonArchetype.DRAGON -> {
          drawDragon(canvas, safePx, cx, cy, r, strokeTint, accent, idx, wave)
          true
        }
        NeonArchetype.WOLF -> {
          drawWolfVariant(canvas, safePx, cx, cy, r, strokeTint, accent, spec.earOrCrownStyle, idx, wave)
          true
        }
        NeonArchetype.SNAKE -> {
          drawSnake(canvas, safePx, cx, cy, r, strokeTint, accent, spec.earOrCrownStyle, idx, wave)
          false
        }
        NeonArchetype.PHOENIX -> {
          drawPhoenix(canvas, safePx, cx, cy, r, strokeTint, accent, idx, wave)
          false
        }
        NeonArchetype.GHOST -> {
          drawGhost(canvas, safePx, cx, cy, r, strokeTint, accent, idx, wave)
          true
        }
        NeonArchetype.JELLYFISH -> {
          drawJellyfish(canvas, safePx, cx, cy, r, strokeTint, accent, idx, phase)
          true
        }
        NeonArchetype.OWL -> {
          drawOwl(canvas, safePx, cx, cy, r, strokeTint, accent, idx, isBlinkFrame, wave)
          false
        }
        NeonArchetype.DINO -> {
          drawDino(canvas, safePx, cx, cy, r, strokeTint, accent, idx, wave)
          false
        }
        NeonArchetype.ARC_REACTOR -> {
          if (spec.earOrCrownStyle == "CUTE_ARC_REACTOR" || spec.name.contains("Cute", ignoreCase = true)) {
            NeonHeroGadgetArtist.drawCuteArcReactor(
              canvas = canvas,
              px = safePx,
              cx = cx,
              cy = cy,
              r = r,
              primary = strokeTint,
              accent = accent,
              glow = baseGlow,
              spec = spec,
              state = state,
              reaction = reaction,
              frameIdx = idx,
              totalFrames = count,
              isBlinkFrame = isBlinkFrame,
            )
          } else {
            drawArcReactor(canvas, safePx, cx, cy, r, strokeTint, accent, baseGlow, spec.earOrCrownStyle, idx, count)
          }
          false
        }
        NeonArchetype.SPIDER -> {
          drawSpiderEmblem(canvas, safePx, cx, cy, r, strokeTint, accent, baseGlow, spec.earOrCrownStyle, idx, wave)
          false
        }
        NeonArchetype.SYMBIOTE -> {
          drawSymbiote(canvas, safePx, cx, cy, r, strokeTint, accent, idx, wave)
          false
        }
        NeonArchetype.SHIELD -> {
          drawVibraniumShield(canvas, safePx, cx, cy, r, strokeTint, accent, baseGlow, idx, count)
          false
        }
        NeonArchetype.HAMMER -> {
          drawHammer(canvas, safePx, cx, cy, r, strokeTint, accent, baseGlow, spec.earOrCrownStyle, idx, wave)
          false
        }
        NeonArchetype.CUBE -> {
          drawTesseractCube(canvas, safePx, cx, cy, r, strokeTint, accent, baseGlow, idx, phase)
          false
        }
        NeonArchetype.BUNNY,
        NeonArchetype.PANDA,
        NeonArchetype.BEAR,
        NeonArchetype.PENGUIN,
        NeonArchetype.AXOLOTL,
        NeonArchetype.SHARK,
        NeonArchetype.CROWN_HELM,
        NeonArchetype.GAUNTLET,
        NeonArchetype.WAND_SNITCH,
        NeonArchetype.DROID,
        NeonArchetype.SAMURAI_ONI,
        NeonArchetype.SLIME -> {
          NeonHeroGadgetArtist.drawExtendedArchetype(
            archetype = archetype,
            canvas = canvas,
            px = safePx,
            cx = cx,
            cy = cy,
            r = r,
            primary = strokeTint,
            accent = accent,
            glow = baseGlow,
            spec = spec,
            frameIdx = idx,
            totalFrames = count,
            wave = wave,
            isBlinkFrame = isBlinkFrame,
          )
        }
        NeonArchetype.FROG -> {
          NeonHeroGadgetArtist.drawFrog(
            canvas = canvas,
            px = safePx,
            cx = cx,
            cy = cy,
            r = r,
            primary = strokeTint,
            accent = accent,
            state = state,
            reaction = reaction,
            frameIdx = idx,
            wave = wave,
            isBlinkFrame = isBlinkFrame,
          )
          false
        }
        NeonArchetype.IRON_MAN_HELMET,
        NeonArchetype.HULKBUSTER_SUIT,
        NeonArchetype.REPULSOR_PALM,
        NeonArchetype.ARC_REACTOR_TRIANGLE,
        NeonArchetype.NANO_GAUNTLET,
        NeonArchetype.NANO_SHIELD,
        NeonArchetype.NANO_BLADE,
        NeonArchetype.EDITH_GLASSES,
        NeonArchetype.JARVIS_CORE,
        NeonArchetype.STARK_BRIEFCASE,
        NeonArchetype.MISSILE_POD,
        NeonArchetype.STARK_BOT -> {
          IronManArmoryArtist.drawArmoryArchetype(
            archetype = archetype,
            canvas = canvas,
            px = safePx,
            cx = cx,
            cy = cy,
            r = r,
            primary = strokeTint,
            accent = accent,
            glow = baseGlow,
            spec = spec,
            state = state,
            reaction = reaction,
            frameIdx = idx,
            totalFrames = count,
            wave = wave,
            isBlinkFrame = isBlinkFrame,
          )
          false
        }
        NeonArchetype.IRON_MAN_FULL_BODY -> {
          IronManFullBodyRenderer.drawFullBodySuit(
            canvas = canvas,
            safeW = safeW,
            safeH = safeH,
            cx = cx,
            cy = cy,
            primary = strokeTint,
            accent = accent,
            glow = baseGlow,
            spec = spec,
            state = state,
            reaction = reaction,
            frameIdx = idx,
            totalFrames = count,
            wave = wave,
            isBlinkFrame = isBlinkFrame,
            transparentFullBleed = transparentFullBleed,
          )
          false
        }
        NeonArchetype.STARK_HOLOGRAM_3D -> {
          StarkHologram3DEngine.drawHologramFrame(
            targetCanvas = rawCanvas,
            safeW = safeW,
            safeH = safeH,
            spec = spec,
            state = state,
            reaction = reaction,
            frameIdx = idx,
            totalFrames = count,
            batPct = batPct,
            tempC = tempC,
          )
          false
        }
        NeonArchetype.CUSTOM_PHOTO_SUIT -> {
          PhotoFxWidgetRenderer.drawCustomPhotoSuitFrame(
            targetCanvas = rawCanvas,
            safeW = safeW,
            safeH = safeH,
            spec = spec,
            state = state,
            reaction = reaction,
            frameIdx = idx,
            totalFrames = count,
            batPct = batPct,
            tempC = tempC,
          )
          false
        }
      }

    if (drawStandardFace) {
      NeonCuteFacePainter.drawExpressiveEyes(
        canvas = canvas,
        px = safePx,
        cx = cx,
        cy = cy,
        r = r,
        primary = strokeTint,
        accent = accent,
        eyeStyle = spec.eyeStyle,
        personality = spec.personality,
        state = state,
        reaction = reaction,
        frameIdx = idx,
        isBlinkFrame = isBlinkFrame,
      )
      NeonCuteFacePainter.drawExpressiveMouth(
        canvas = canvas,
        px = safePx,
        cx = cx,
        cy = cy,
        r = r,
        primary = strokeTint,
        eyeStyle = spec.eyeStyle,
        personality = spec.personality,
        state = state,
        reaction = reaction,
        frameIdx = idx,
      )
    }
    if (!skipBackdropField) {
      NeonCuteFacePainter.drawSeedMicroAccents(
        canvas = canvas,
        px = safePx,
        cx = cx,
        cy = cy,
        r = r,
        primary = strokeTint,
        accent = accent,
        visualSeed = spec.visualSeed,
        frameIdx = idx,
        wave = wave,
      )
      drawEmotionOverlayVfx(canvas, safePx, cx, cy, r, moodOverride, state.currentAction, reaction, idx)
    }

    return bitmap
  }

  private fun drawCatVariant(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    crownStyle: String,
    frameIdx: Int,
    wave: Float,
  ) {
    if (crownStyle == "BUNNY_EARS") {
      val flop = r * 0.09f * wave
      val leftEar =
        Path().apply {
          moveTo(cx - r * 0.48f, cy - r * 0.52f)
          cubicTo(cx - r * 0.72f, cy - r * 1.28f + flop, cx - r * 0.24f, cy - r * 1.32f + flop, cx - r * 0.16f, cy - r * 0.62f)
          close()
        }
      val rightEar =
        Path().apply {
          moveTo(cx + r * 0.16f, cy - r * 0.62f)
          cubicTo(cx + r * 0.24f, cy - r * 1.32f - flop, cx + r * 0.72f, cy - r * 1.28f - flop, cx + r * 0.48f, cy - r * 0.52f)
          close()
        }
      drawObsidianShell(canvas, leftEar, px, accent, primary)
      drawObsidianShell(canvas, rightEar, px, accent, primary)
      val bunnyHead =
        Path().apply {
          addOval(RectF(cx - r * 0.78f, cy - r * 0.64f, cx + r * 0.78f, cy + r * 0.78f), Path.Direction.CW)
        }
      drawObsidianShell(canvas, bunnyHead, px, primary, accent)
      return
    }

    val shift = r * 0.04f * wave + (if (frameIdx % 3 == 1) -r * 0.04f else 0f)
    val path =
      Path().apply {
        moveTo(cx - r * 0.72f, cy - r * 0.14f)
        lineTo(cx - r * 0.86f, cy - r * 1.02f + shift)
        lineTo(cx - r * 0.24f, cy - r * 0.62f)
        quadTo(cx, cy - r * 0.74f, cx + r * 0.24f, cy - r * 0.62f)
        lineTo(cx + r * 0.86f, cy - r * 1.02f - shift * 0.5f)
        lineTo(cx + r * 0.72f, cy - r * 0.14f)
        cubicTo(cx + r * 0.88f, cy + r * 0.48f, cx + r * 0.42f, cy + r * 0.82f, cx, cy + r * 0.84f)
        cubicTo(cx - r * 0.42f, cy + r * 0.82f, cx - r * 0.88f, cy + r * 0.48f, cx - r * 0.72f, cy - r * 0.14f)
        close()
      }
    drawObsidianShell(canvas, path, px, primary, accent)

    val trim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.015f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    when (crownStyle) {
      "TIGER_STRIPES" -> {
        canvas.drawLine(cx - r * 0.72f, cy + r * 0.06f, cx - r * 0.48f, cy + r * 0.14f, trim)
        canvas.drawLine(cx - r * 0.68f, cy + r * 0.24f, cx - r * 0.44f, cy + r * 0.28f, trim)
        canvas.drawLine(cx + r * 0.72f, cy + r * 0.06f, cx + r * 0.48f, cy + r * 0.14f, trim)
        canvas.drawLine(cx + r * 0.68f, cy + r * 0.24f, cx + r * 0.44f, cy + r * 0.28f, trim)
        canvas.drawLine(cx, cy - r * 0.58f, cx, cy - r * 0.36f, trim)
      }
      "PANTHER_MASK" -> {
        // Wakandan vibranium necklace teeth & mask lines
        for (i in -2..2) {
          val x = cx + i * r * 0.16f
          canvas.drawLine(x, cy + r * 0.72f, x, cy + r * 0.86f, trim)
        }
        canvas.drawLine(cx - r * 0.58f, cy - r * 0.34f, cx - r * 0.16f, cy - r * 0.48f, trim)
        canvas.drawLine(cx + r * 0.58f, cy - r * 0.34f, cx + r * 0.16f, cy - r * 0.48f, trim)
      }
    }
  }

  private fun drawFox(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    frameIdx: Int,
    wave: Float,
  ) {
    val flick = if (frameIdx == 1 || frameIdx == 2) -r * 0.10f else r * 0.04f * wave
    val path =
      Path().apply {
        moveTo(cx - r * 0.76f, cy - r * 0.10f)
        lineTo(cx - r * 0.96f, cy - r * 1.15f + flick)
        lineTo(cx - r * 0.22f, cy - r * 0.60f)
        quadTo(cx, cy - r * 0.68f, cx + r * 0.22f, cy - r * 0.60f)
        lineTo(cx + r * 0.96f, cy - r * 1.15f - flick * 0.6f)
        lineTo(cx + r * 0.76f, cy - r * 0.10f)
        lineTo(cx + r * 0.92f, cy + r * 0.24f)
        lineTo(cx, cy + r * 0.88f)
        lineTo(cx - r * 0.92f, cy + r * 0.24f)
        close()
      }
    drawObsidianShell(canvas, path, px, primary, accent)
    val trim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.015f; color = accent }
    canvas.drawLine(cx - r * 0.82f, cy + r * 0.16f, cx - r * 0.46f, cy + r * 0.24f, trim)
    canvas.drawLine(cx + r * 0.82f, cy + r * 0.16f, cx + r * 0.46f, cy + r * 0.24f, trim)
  }

  private fun drawBotVariant(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    crownStyle: String,
    frameIdx: Int,
    totalFrames: Int,
    wave: Float,
  ) {
    if (crownStyle == "ARACHNID_LEGS") {
      val legPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.018f
        strokeCap = Paint.Cap.ROUND
        color = accent
      }
      for (side in listOf(-1f, 1f)) {
        for (i in 0..2) {
          val lift = if ((frameIdx + i) % 2 == 0) -r * 0.10f else r * 0.05f * wave
          val yBase = cy - r * 0.22f + i * r * 0.24f
          val kneeX = cx + side * r * 1.08f
          val kneeY = yBase - r * 0.28f + lift
          val tipX = cx + side * r * 1.24f
          val tipY = yBase + r * 0.26f
          canvas.drawLine(cx + side * r * 0.66f, yBase, kneeX, kneeY, legPaint)
          canvas.drawLine(kneeX, kneeY, tipX, tipY, legPaint)
        }
      }
    } else {
      val antennaTipY = cy - r * 1.10f
      val stem = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.022f; color = primary }
      canvas.drawLine(cx, cy - r * 0.70f, cx, antennaTipY, stem)
      val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = if (frameIdx % 2 == 0) primary else accent
      }
      canvas.drawCircle(cx, antennaTipY, r * 0.12f, dot)
    }

    val body = Path().apply {
      addRoundRect(RectF(cx - r * 0.84f, cy - r * 0.70f, cx + r * 0.84f, cy + r * 0.74f), r * 0.32f, r * 0.32f, Path.Direction.CW)
    }
    drawObsidianShell(canvas, body, px, primary, accent)

    val visor = RectF(cx - r * 0.62f, cy - r * 0.34f, cx + r * 0.62f, cy + r * 0.26f)
    val scanY = visor.top + visor.height() * ((frameIdx + 0.5f) / totalFrames.toFloat())
    val scanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.011f
      color = Color.argb(115, Color.red(accent), Color.green(accent), Color.blue(accent))
    }
    canvas.drawLine(visor.left, scanY, visor.right, scanY, scanPaint)
  }

  private fun drawOrbVariant(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glowHex: String,
    crownStyle: String,
    frameIdx: Int,
    totalFrames: Int,
  ) {
    val deg = (frameIdx.toFloat() / totalFrames.toFloat()) * 360f
    if (crownStyle == "INFINITY_STONES") {
      val orbitR = r * 1.06f
      val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.014f
        color = Color.argb(140, Color.red(primary), Color.green(primary), Color.blue(primary))
      }
      canvas.drawCircle(cx, cy, orbitR, ringPaint)
      for (s in 0 until 6) {
        val angleRad = Math.toRadians((deg + s * 60f).toDouble())
        val sx = cx + cos(angleRad).toFloat() * orbitR
        val sy = cy + sin(angleRad).toFloat() * orbitR
        val stonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = INFINITY_STONE_COLORS[s] }
        canvas.drawCircle(sx, sy, r * 0.13f, stonePaint)
      }
      val coreOrb = Path().apply { addCircle(cx, cy, r * 0.64f, Path.Direction.CW) }
      drawObsidianShell(canvas, coreOrb, px, primary, accent)
      return
    }

    canvas.save()
    canvas.rotate(deg, cx, cy)
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.016f; color = accent }
    canvas.drawOval(RectF(cx - r * 1.12f, cy - r * 0.42f, cx + r * 1.12f, cy + r * 0.42f), ring)
    val sat = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary }
    canvas.drawCircle(cx + r * 1.12f, cy, r * 0.10f, sat)
    canvas.restore()

    if (crownStyle == "QUANTUM_RINGS" || crownStyle == "GAMMA_RAD") {
      canvas.save()
      canvas.rotate(-deg + 60f, cx, cy)
      val ring2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.014f
        color = parseHexOrDefault(glowHex, accent)
      }
      canvas.drawOval(RectF(cx - r * 1.10f, cy - r * 0.36f, cx + r * 1.10f, cy + r * 0.36f), ring2)
      canvas.restore()
    }

    val orb = Path().apply { addCircle(cx, cy, r * 0.68f, Path.Direction.CW) }
    drawObsidianShell(canvas, orb, px, primary, accent)
  }

  private fun drawDragon(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    frameIdx: Int,
    wave: Float,
  ) {
    val wingFlap = r * 0.14f * wave
    val wingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.02f
      strokeJoin = Paint.Join.ROUND
      color = accent
    }
    val leftWing =
      Path().apply {
        moveTo(cx - r * 0.62f, cy)
        lineTo(cx - r * 1.24f, cy - r * 0.56f + wingFlap)
        lineTo(cx - r * 1.02f, cy + r * 0.26f)
        close()
      }
    val rightWing =
      Path().apply {
        moveTo(cx + r * 0.62f, cy)
        lineTo(cx + r * 1.24f, cy - r * 0.56f + wingFlap)
        lineTo(cx + r * 1.02f, cy + r * 0.26f)
        close()
      }
    canvas.drawPath(leftWing, wingPaint)
    canvas.drawPath(rightWing, wingPaint)

    val hornLift = r * 0.06f * wave + (if (frameIdx % 2 == 1) -r * 0.04f else 0f)
    val hornPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.025f
        strokeCap = Paint.Cap.ROUND
        color = accent
      }
    val leftHorn =
      Path().apply {
        moveTo(cx - r * 0.42f, cy - r * 0.56f)
        quadTo(cx - r * 0.98f, cy - r * 1.12f + hornLift, cx - r * 0.64f, cy - r * 1.18f + hornLift)
      }
    val rightHorn =
      Path().apply {
        moveTo(cx + r * 0.42f, cy - r * 0.56f)
        quadTo(cx + r * 0.98f, cy - r * 1.12f + hornLift, cx + r * 0.64f, cy - r * 1.18f + hornLift)
      }
    canvas.drawPath(leftHorn, hornPaint)
    canvas.drawPath(rightHorn, hornPaint)

    val dragonHead =
      Path().apply {
        moveTo(cx, cy - r * 0.78f)
        lineTo(cx + r * 0.72f, cy - r * 0.44f)
        lineTo(cx + r * 0.88f, cy + r * 0.22f)
        lineTo(cx + r * 0.40f, cy + r * 0.84f)
        lineTo(cx - r * 0.40f, cy + r * 0.84f)
        lineTo(cx - r * 0.88f, cy + r * 0.22f)
        lineTo(cx - r * 0.72f, cy - r * 0.44f)
        close()
      }
    drawObsidianShell(canvas, dragonHead, px, primary, accent)
  }

  private fun drawWolfVariant(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    crownStyle: String,
    frameIdx: Int,
    wave: Float,
  ) {
    if (crownStyle == "BEAR_EARS") {
      val shift = r * 0.04f * wave
      val leftEar = Path().apply { addCircle(cx - r * 0.66f, cy - r * 0.68f + shift, r * 0.28f, Path.Direction.CW) }
      val rightEar = Path().apply { addCircle(cx + r * 0.66f, cy - r * 0.68f - shift, r * 0.28f, Path.Direction.CW) }
      drawObsidianShell(canvas, leftEar, px, accent, primary)
      drawObsidianShell(canvas, rightEar, px, accent, primary)
      val bearHead = Path().apply {
        addRoundRect(RectF(cx - r * 0.86f, cy - r * 0.66f, cx + r * 0.86f, cy + r * 0.80f), r * 0.56f, r * 0.52f, Path.Direction.CW)
      }
      drawObsidianShell(canvas, bearHead, px, primary, accent)
      return
    }

    val perk = if (frameIdx % 2 == 0) -r * 0.06f else r * 0.04f * wave
    val path =
      Path().apply {
        moveTo(cx - r * 0.80f, cy - r * 0.12f)
        lineTo(cx - r * 0.74f, cy - r * 1.12f + perk)
        lineTo(cx - r * 0.20f, cy - r * 0.66f)
        lineTo(cx + r * 0.20f, cy - r * 0.66f)
        lineTo(cx + r * 0.74f, cy - r * 1.12f + perk)
        lineTo(cx + r * 0.80f, cy - r * 0.12f)
        lineTo(cx + r * 0.96f, cy + r * 0.18f)
        lineTo(cx + r * 0.62f, cy + r * 0.54f)
        lineTo(cx, cy + r * 0.88f)
        lineTo(cx - r * 0.62f, cy + r * 0.54f)
        lineTo(cx - r * 0.96f, cy + r * 0.18f)
        close()
      }
    drawObsidianShell(canvas, path, px, primary, accent)
  }

  private fun drawSnake(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    crownStyle: String,
    frameIdx: Int,
    wave: Float,
  ) {
    val sway = r * 0.14f * wave
    val isCobra = crownStyle == "COBRA_HOOD"

    // Coiled tail base
    val coilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.045f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    canvas.drawArc(RectF(cx - r * 0.84f, cy + r * 0.34f, cx + r * 0.84f, cy + r * 1.00f), 10f, 160f, false, coilPaint)

    val hoodWidth = if (isCobra) r * 1.02f else r * 0.66f
    val headPath =
      Path().apply {
        moveTo(cx, cy - r * 0.92f)
        cubicTo(cx + hoodWidth, cy - r * 0.64f, cx + hoodWidth + sway, cy + r * 0.08f, cx + r * 0.34f, cy + r * 0.46f)
        lineTo(cx, cy + r * 0.62f)
        lineTo(cx - r * 0.34f, cy + r * 0.46f)
        cubicTo(cx - hoodWidth + sway, cy + r * 0.08f, cx - hoodWidth, cy - r * 0.64f, cx, cy - r * 0.92f)
        close()
      }
    drawObsidianShell(canvas, headPath, px, primary, accent)

    // Glowing slit viper eyes
    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary }
    val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xFF05080D.toInt() }
    val eyeY = cy - r * 0.24f
    canvas.drawOval(RectF(cx - r * 0.42f, eyeY - r * 0.14f, cx - r * 0.16f, eyeY + r * 0.10f), eyePaint)
    canvas.drawOval(RectF(cx + r * 0.16f, eyeY - r * 0.14f, cx + r * 0.42f, eyeY + r * 0.10f), eyePaint)
    canvas.drawRect(RectF(cx - r * 0.31f, eyeY - r * 0.11f, cx - r * 0.27f, eyeY + r * 0.07f), pupilPaint)
    canvas.drawRect(RectF(cx + r * 0.27f, eyeY - r * 0.11f, cx + r * 0.31f, eyeY + r * 0.07f), pupilPaint)

    // Forked tongue flicking out on even frames
    if (frameIdx % 2 == 0) {
      val tonguePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.018f
        strokeCap = Paint.Cap.ROUND
        color = CRIMSON
      }
      val tTop = cy + r * 0.50f
      val tMid = cy + r * 0.78f
      canvas.drawLine(cx, tTop, cx, tMid, tonguePaint)
      canvas.drawLine(cx, tMid, cx - r * 0.14f, tMid + r * 0.16f, tonguePaint)
      canvas.drawLine(cx, tMid, cx + r * 0.14f, tMid + r * 0.16f, tonguePaint)
    }
  }

  private fun drawPhoenix(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    frameIdx: Int,
    wave: Float,
  ) {
    val flap = r * 0.22f * wave
    val wingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.022f
      strokeJoin = Paint.Join.ROUND
      color = accent
    }
    // Layered neon flame wings
    val leftWing =
      Path().apply {
        moveTo(cx - r * 0.26f, cy + r * 0.08f)
        cubicTo(cx - r * 1.15f, cy - r * 0.84f + flap, cx - r * 1.25f, cy - r * 0.10f + flap, cx - r * 0.76f, cy + r * 0.44f)
        close()
      }
    val rightWing =
      Path().apply {
        moveTo(cx + r * 0.26f, cy + r * 0.08f)
        cubicTo(cx + r * 1.15f, cy - r * 0.84f + flap, cx + r * 1.25f, cy - r * 0.10f + flap, cx + r * 0.76f, cy + r * 0.44f)
        close()
      }
    drawObsidianShell(canvas, leftWing, px, accent, primary)
    drawObsidianShell(canvas, rightWing, px, accent, primary)

    // 3 crown flame plumes
    val plumeShift = if (frameIdx % 2 == 0) -r * 0.06f else r * 0.04f
    canvas.drawLine(cx, cy - r * 0.56f, cx, cy - r * 1.18f + plumeShift, wingPaint)
    canvas.drawLine(cx - r * 0.16f, cy - r * 0.50f, cx - r * 0.36f, cy - r * 1.00f - plumeShift, wingPaint)
    canvas.drawLine(cx + r * 0.16f, cy - r * 0.50f, cx + r * 0.36f, cy - r * 1.00f - plumeShift, wingPaint)

    // Body + falcon head shield
    val body =
      Path().apply {
        moveTo(cx, cy - r * 0.64f)
        lineTo(cx + r * 0.46f, cy - r * 0.12f)
        lineTo(cx, cy + r * 0.84f)
        lineTo(cx - r * 0.46f, cy - r * 0.12f)
        close()
      }
    drawObsidianShell(canvas, body, px, primary, accent)

    // Sharp avian eyes + neon beak
    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = accent }
    canvas.drawCircle(cx - r * 0.18f, cy - r * 0.18f, r * 0.08f, eyePaint)
    canvas.drawCircle(cx + r * 0.18f, cy - r * 0.18f, r * 0.08f, eyePaint)
    val beak =
      Path().apply {
        moveTo(cx - r * 0.10f, cy - r * 0.02f)
        lineTo(cx + r * 0.10f, cy - r * 0.02f)
        lineTo(cx, cy + r * 0.22f)
        close()
      }
    canvas.drawPath(beak, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary })
  }

  private fun drawGhost(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    frameIdx: Int,
    wave: Float,
  ) {
    val hemShift = r * 0.10f * wave
    val specter =
      Path().apply {
        moveTo(cx - r * 0.78f, cy + r * 0.12f)
        cubicTo(cx - r * 0.80f, cy - r * 0.92f, cx + r * 0.80f, cy - r * 0.92f, cx + r * 0.78f, cy + r * 0.12f)
        lineTo(cx + r * 0.82f, cy + r * 0.82f + hemShift)
        quadTo(cx + r * 0.52f, cy + r * 0.56f, cx + r * 0.28f, cy + r * 0.86f - hemShift)
        quadTo(cx, cy + r * 0.54f, cx - r * 0.28f, cy + r * 0.86f + hemShift)
        quadTo(cx - r * 0.52f, cy + r * 0.56f, cx - r * 0.82f, cy + r * 0.82f - hemShift)
        close()
      }
    drawObsidianShell(canvas, specter, px, primary, accent)

    // Floating ectoplasm wisps
    val wisp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = accent }
    val off = ((frameIdx % 3) - 1) * r * 0.10f
    canvas.drawCircle(cx - r * 1.04f, cy - r * 0.22f + off, r * 0.08f, wisp)
    canvas.drawCircle(cx + r * 1.04f, cy - r * 0.36f - off, r * 0.065f, wisp)
  }

  private fun drawJellyfish(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    frameIdx: Int,
    phase: Float,
  ) {
    // Trailing sinuous tentacles
    val tentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.018f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    val xs = floatArrayOf(-0.56f, -0.28f, 0f, 0.28f, 0.56f)
    for (i in xs.indices) {
      val sx = cx + r * xs[i]
      val startY = cy + r * 0.06f
      val wag = sin(phase + i * 0.9f) * r * 0.22f
      val tPath =
        Path().apply {
          moveTo(sx, startY)
          cubicTo(sx + wag, startY + r * 0.34f, sx - wag, startY + r * 0.64f, sx + wag * 0.5f, startY + r * 0.96f)
        }
      canvas.drawPath(tPath, tentPaint)
    }

    // Domed bell
    val bell =
      Path().apply {
        moveTo(cx - r * 0.86f, cy + r * 0.08f)
        cubicTo(cx - r * 0.90f, cy - r * 0.98f, cx + r * 0.90f, cy - r * 0.98f, cx + r * 0.86f, cy + r * 0.08f)
        quadTo(cx, cy + r * 0.22f, cx - r * 0.86f, cy + r * 0.08f)
        close()
      }
    drawObsidianShell(canvas, bell, px, primary, accent)

    // Bioluminescent bell spots
    val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = if (frameIdx % 2 == 0) accent else primary
    }
    canvas.drawCircle(cx - r * 0.36f, cy - r * 0.44f, r * 0.07f, spotPaint)
    canvas.drawCircle(cx + r * 0.34f, cy - r * 0.48f, r * 0.06f, spotPaint)
  }

  private fun drawOwl(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    frameIdx: Int,
    isBlinkFrame: Boolean,
    wave: Float,
  ) {
    val tilt = r * 0.05f * wave
    val owlBody =
      Path().apply {
        moveTo(cx - r * 0.86f, cy - r * 0.86f + tilt)
        lineTo(cx - r * 0.34f, cy - r * 0.62f)
        quadTo(cx, cy - r * 0.72f, cx + r * 0.34f, cy - r * 0.62f)
        lineTo(cx + r * 0.86f, cy - r * 0.86f - tilt)
        lineTo(cx + r * 0.78f, cy + r * 0.08f)
        cubicTo(cx + r * 0.76f, cy + r * 0.68f, cx + r * 0.36f, cy + r * 0.88f, cx, cy + r * 0.88f)
        cubicTo(cx - r * 0.36f, cy + r * 0.88f, cx - r * 0.76f, cy + r * 0.68f, cx - r * 0.78f, cy + r * 0.08f)
        close()
      }
    drawObsidianShell(canvas, owlBody, px, primary, accent)

    // Iconic dual owl spectacle rings
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.018f
      color = accent
    }
    val eyeY = cy - r * 0.08f
    canvas.drawCircle(cx - r * 0.32f, eyeY, r * 0.25f, ringPaint)
    canvas.drawCircle(cx + r * 0.32f, eyeY, r * 0.25f, ringPaint)

    val eyeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary }
    if (isBlinkFrame) {
      canvas.drawLine(cx - r * 0.44f, eyeY, cx - r * 0.20f, eyeY, ringPaint)
      canvas.drawLine(cx + r * 0.20f, eyeY, cx + r * 0.44f, eyeY, ringPaint)
    } else {
      val rad = if (frameIdx % 3 == 1) r * 0.13f else r * 0.10f
      canvas.drawCircle(cx - r * 0.32f, eyeY, rad, eyeFill)
      canvas.drawCircle(cx + r * 0.32f, eyeY, rad, eyeFill)
    }

    // Diamond beak
    val beak =
      Path().apply {
        moveTo(cx, cy + r * 0.04f)
        lineTo(cx + r * 0.12f, cy + r * 0.20f)
        lineTo(cx, cy + r * 0.36f)
        lineTo(cx - r * 0.12f, cy + r * 0.20f)
        close()
      }
    canvas.drawPath(beak, eyeFill)
  }

  private fun drawDino(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    frameIdx: Int,
    wave: Float,
  ) {
    // Jagged dorsal plasma crest spikes
    val spikePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.02f
      strokeJoin = Paint.Join.ROUND
      color = accent
    }
    val spike =
      Path().apply {
        moveTo(cx - r * 0.68f, cy - r * 0.48f)
        lineTo(cx - r * 0.90f, cy - r * 0.84f)
        lineTo(cx - r * 0.38f, cy - r * 0.68f)
        lineTo(cx - r * 0.44f, cy - r * 1.06f)
        lineTo(cx - r * 0.04f, cy - r * 0.72f)
        lineTo(cx + r * 0.08f, cy - r * 1.04f)
        lineTo(cx + r * 0.30f, cy - r * 0.68f)
      }
    canvas.drawPath(spike, spikePaint)

    val jawDrop = if (frameIdx % 2 == 1) r * 0.08f else 0f
    val rexHead =
      Path().apply {
        moveTo(cx - r * 0.72f, cy - r * 0.46f)
        lineTo(cx + r * 0.68f, cy - r * 0.62f)
        lineTo(cx + r * 0.96f, cy - r * 0.18f)
        lineTo(cx + r * 0.90f, cy + r * 0.18f)
        lineTo(cx + r * 0.26f, cy + r * 0.22f)
        lineTo(cx + r * 0.74f, cy + r * 0.46f + jawDrop)
        lineTo(cx + r * 0.56f, cy + r * 0.78f + jawDrop)
        lineTo(cx - r * 0.64f, cy + r * 0.82f)
        close()
      }
    drawObsidianShell(canvas, rexHead, px, primary, accent)

    // Fierce Dino Eye + Teeth
    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = accent }
    canvas.drawCircle(cx + r * 0.14f, cy - r * 0.26f, r * 0.13f, eyePaint)
    val toothPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary }
    for (t in 0..2) {
      val tx = cx + r * (0.40f + t * 0.18f)
      canvas.drawCircle(tx, cy + r * 0.22f + wave * r * 0.02f, r * 0.05f, toothPaint)
    }
  }

  private fun drawArcReactor(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    crownStyle: String,
    frameIdx: Int,
    totalFrames: Int,
  ) {
    val rotDeg = (frameIdx.toFloat() / totalFrames.toFloat()) * 360f
    val isNano = crownStyle == "NANO_CORE"

    val outerShell =
      if (isNano) {
        // Nanotech hexagonal chest housing
        Path().apply {
          for (i in 0 until 6) {
            val a = Math.toRadians((i * 60.0) - 90.0)
            val vx = cx + cos(a).toFloat() * r * 1.02f
            val vy = cy + sin(a).toFloat() * r * 1.02f
            if (i == 0) moveTo(vx, vy) else lineTo(vx, vy)
          }
          close()
        }
      } else {
        Path().apply { addCircle(cx, cy, r * 1.02f, Path.Direction.CW) }
      }
    drawObsidianShell(canvas, outerShell, px, primary, accent)

    // 10 radial rotating energy coils
    canvas.save()
    canvas.rotate(rotDeg * 0.5f, cx, cy)
    val coilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.022f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    for (k in 0 until 10) {
      val rad = Math.toRadians(k * 36.0)
      canvas.drawLine(
        cx + cos(rad).toFloat() * r * 0.56f,
        cy + sin(rad).toFloat() * r * 0.56f,
        cx + cos(rad).toFloat() * r * 0.90f,
        cy + sin(rad).toFloat() * r * 0.90f,
        coilPaint,
      )
    }
    canvas.restore()

    // Inverted Glowing Reactor Triangle Prism
    val tri =
      Path().apply {
        moveTo(cx - r * 0.44f, cy - r * 0.28f)
        lineTo(cx + r * 0.44f, cy - r * 0.28f)
        lineTo(cx, cy + r * 0.48f)
        close()
      }
    val glowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = Color.argb(if (frameIdx % 2 == 0) 215 else 155, Color.red(glow), Color.green(glow), Color.blue(glow))
    }
    val triStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.022f
      color = Color.WHITE
    }
    canvas.drawPath(tri, glowFill)
    canvas.drawPath(tri, triStroke)
  }

  private fun drawSpiderEmblem(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    crownStyle: String,
    frameIdx: Int,
    wave: Float,
  ) {
    // Web filaments for Web Core variant
    if (crownStyle == "WEB_FILAMENT") {
      val webPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.01f
        color = Color.argb(135, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
      for (a in 0 until 8) {
        val rad = Math.toRadians(a * 45.0)
        canvas.drawLine(cx, cy, cx + cos(rad).toFloat() * r * 1.24f, cy + sin(rad).toFloat() * r * 1.24f, webPaint)
      }
      canvas.drawCircle(cx, cy, r * 0.96f, webPaint)
    }

    // 8 articulated angular Spider legs
    val legPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.021f
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
      color = accent
    }
    for (side in listOf(-1f, 1f)) {
      val spreadAngles = floatArrayOf(-58f, -20f, 22f, 58f)
      for ((idxLeg, degAngle) in spreadAngles.withIndex()) {
        val pulse = if ((frameIdx + idxLeg) % 2 == 0) 0.08f else -0.05f * wave
        val rad = Math.toRadians(degAngle.toDouble())
        val startX = cx + side * r * 0.24f
        val startY = cy + sin(rad).toFloat() * r * 0.26f
        val midX = cx + side * r * (0.76f + pulse)
        val midY = cy + sin(rad).toFloat() * r * 0.62f - r * 0.20f
        val endX = cx + side * r * (1.06f + pulse * 0.5f)
        val endY = cy + sin(rad).toFloat() * r * 1.02f + (if (idxLeg >= 2) r * 0.16f else -r * 0.14f)
        canvas.drawLine(startX, startY, midX, midY, legPaint)
        canvas.drawLine(midX, midY, endX, endY, legPaint)
      }
    }

    // Spider cephalothorax + abdomen emblem
    val abdomen = Path().apply {
      moveTo(cx, cy - r * 0.04f)
      lineTo(cx + r * 0.30f, cy + r * 0.24f)
      lineTo(cx, cy + r * 0.66f)
      lineTo(cx - r * 0.30f, cy + r * 0.24f)
      close()
    }
    val thorax = Path().apply { addCircle(cx, cy - r * 0.24f, r * 0.22f, Path.Direction.CW) }
    drawObsidianShell(canvas, abdomen, px, primary, glow)
    drawObsidianShell(canvas, thorax, px, primary, glow)

    // Glowing Spider Mask Eyes
    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = glow }
    canvas.drawOval(RectF(cx - r * 0.18f, cy - r * 0.34f, cx - r * 0.04f, cy - r * 0.20f), eyePaint)
    canvas.drawOval(RectF(cx + r * 0.04f, cy - r * 0.34f, cx + r * 0.18f, cy - r * 0.20f), eyePaint)
  }

  private fun drawSymbiote(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    frameIdx: Int,
    wave: Float,
  ) {
    // Writhing organic tendrils snapping out
    val tendrilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.022f
      strokeCap = Paint.Cap.ROUND
      color = primary
    }
    for (k in 0 until 6) {
      val a = Math.toRadians((k * 60.0) + frameIdx * 12.0)
      val reach = r * (1.06f + 0.16f * sin(wave + k.toFloat()))
      canvas.drawLine(
        cx + cos(a).toFloat() * r * 0.68f,
        cy + sin(a).toFloat() * r * 0.68f,
        cx + cos(a).toFloat() * reach,
        cy + sin(a).toFloat() * reach,
        tendrilPaint,
      )
    }

    val mask = Path().apply {
      addOval(RectF(cx - r * 0.78f, cy - r * 0.76f, cx + r * 0.78f, cy + r * 0.84f), Path.Direction.CW)
    }
    drawObsidianShell(canvas, mask, px, primary, accent)

    // Iconic huge hooked white Symbiote eyes
    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
    val leftEye =
      Path().apply {
        moveTo(cx - r * 0.56f, cy - r * 0.44f)
        cubicTo(cx - r * 0.14f, cy - r * 0.20f, cx - r * 0.08f, cy + r * 0.08f, cx - r * 0.30f, cy + r * 0.16f)
        cubicTo(cx - r * 0.56f, cy + r * 0.04f, cx - r * 0.66f, cy - r * 0.22f, cx - r * 0.56f, cy - r * 0.44f)
        close()
      }
    val rightEye =
      Path().apply {
        moveTo(cx + r * 0.56f, cy - r * 0.44f)
        cubicTo(cx + r * 0.14f, cy - r * 0.20f, cx + r * 0.08f, cy + r * 0.08f, cx + r * 0.30f, cy + r * 0.16f)
        cubicTo(cx + r * 0.56f, cy + r * 0.04f, cx + r * 0.66f, cy - r * 0.22f, cx + r * 0.56f, cy - r * 0.44f)
        close()
      }
    canvas.drawPath(leftEye, eyePaint)
    canvas.drawPath(rightEye, eyePaint)

    // Jagged symbiote fang grin
    val fangPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.02f
      strokeJoin = Paint.Join.BEVEL
      color = Color.WHITE
    }
    val grin =
      Path().apply {
        moveTo(cx - r * 0.46f, cy + r * 0.34f)
        lineTo(cx - r * 0.26f, cy + r * 0.52f)
        lineTo(cx - r * 0.10f, cy + r * 0.38f)
        lineTo(cx, cy + r * 0.56f)
        lineTo(cx + r * 0.10f, cy + r * 0.38f)
        lineTo(cx + r * 0.26f, cy + r * 0.52f)
        lineTo(cx + r * 0.46f, cy + r * 0.34f)
      }
    canvas.drawPath(grin, fangPaint)
  }

  private fun drawVibraniumShield(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    frameIdx: Int,
    totalFrames: Int,
  ) {
    val rotDeg = (frameIdx.toFloat() / totalFrames.toFloat()) * 60f
    val outer = Path().apply { addCircle(cx, cy, r * 1.05f, Path.Direction.CW) }
    drawObsidianShell(canvas, outer, px, accent, primary)

    val ringPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.028f; color = glow }
    val ringPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.026f; color = accent }
    val centerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = primary }

    canvas.drawCircle(cx, cy, r * 0.82f, ringPaint1)
    canvas.drawCircle(cx, cy, r * 0.58f, ringPaint2)
    canvas.drawCircle(cx, cy, r * 0.38f, centerFill)

    // Crisp 5-point center star rotating cleanly
    canvas.save()
    canvas.rotate(rotDeg, cx, cy)
    val star = Path()
    for (i in 0 until 10) {
      val rad = Math.toRadians((i * 36.0) - 90.0)
      val sr = if (i % 2 == 0) r * 0.34f else r * 0.15f
      val sx = cx + cos(rad).toFloat() * sr
      val sy = cy + sin(rad).toFloat() * sr
      if (i == 0) star.moveTo(sx, sy) else star.lineTo(sx, sy)
    }
    star.close()
    canvas.drawPath(star, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE })
    canvas.restore()
  }

  private fun drawHammer(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    crownStyle: String,
    frameIdx: Int,
    wave: Float,
  ) {
    val isStormbreaker = crownStyle == "STORMBREAKER"
    canvas.save()
    canvas.rotate(-14f + 5f * wave, cx, cy)

    // Handle shaft
    val shaftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.045f
      strokeCap = Paint.Cap.ROUND
      color = glow
    }
    canvas.drawLine(cx, cy - r * 0.25f, cx, cy + r * 0.96f, shaftPaint)

    if (isStormbreaker) {
      // Stormbreaker Axe Blade (right) + Hammer Poll (left)
      val axeHead =
        Path().apply {
          moveTo(cx - r * 0.64f, cy - r * 0.66f)
          lineTo(cx + r * 0.24f, cy - r * 0.66f)
          cubicTo(cx + r * 1.04f, cy - r * 0.92f, cx + r * 1.08f, cy - r * 0.02f, cx + r * 0.24f, cy - r * 0.14f)
          lineTo(cx - r * 0.64f, cy - r * 0.20f)
          close()
        }
      drawObsidianShell(canvas, axeHead, px, primary, accent)
    } else {
      // Mjolnir chamfered Uru hammer head
      val headRect = RectF(cx - r * 0.78f, cy - r * 0.78f, cx + r * 0.78f, cy - r * 0.14f)
      val headPath = Path().apply { addRoundRect(headRect, r * 0.16f, r * 0.16f, Path.Direction.CW) }
      drawObsidianShell(canvas, headPath, px, primary, accent)
      val rune = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = px * 0.015f; color = accent }
      canvas.drawLine(cx - r * 0.20f, cy - r * 0.56f, cx + r * 0.20f, cy - r * 0.36f, rune)
      canvas.drawLine(cx + r * 0.20f, cy - r * 0.56f, cx - r * 0.20f, cy - r * 0.36f, rune)
    }
    canvas.restore()

    // Bifrost lightning arcs across frames
    val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.018f
      strokeCap = Paint.Cap.ROUND
      color = accent
    }
    val jitter = if (frameIdx % 2 == 0) r * 0.08f else -r * 0.08f
    canvas.drawLine(cx - r * 0.96f, cy - r * 0.20f, cx - r * 0.66f, cy - r * 0.42f + jitter, boltPaint)
    canvas.drawLine(cx + r * 0.96f, cy + r * 0.18f, cx + r * 0.68f, cy - r * 0.08f - jitter, boltPaint)
  }

  private fun drawTesseractCube(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    primary: Int,
    accent: Int,
    glow: Int,
    frameIdx: Int,
    phase: Float,
  ) {
    val sway = r * 0.09f * sin(phase)
    val s = r * 0.66f
    val dx = r * 0.34f + sway * 0.4f
    val dy = r * 0.28f

    val backPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.016f
      color = accent
    }
    val frontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = px * 0.024f
      strokeJoin = Paint.Join.ROUND
      color = primary
    }

    // Inner glowing Space Stone core
    val coreAlpha = if (frameIdx % 2 == 0) 205 else 145
    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = Color.argb(coreAlpha, Color.red(glow), Color.green(glow), Color.blue(glow))
    }
    canvas.drawCircle(cx, cy, r * 0.26f, corePaint)

    // Back square
    val bx1 = cx - s * 0.55f + dx
    val by1 = cy - s * 0.55f - dy
    val bx2 = cx + s * 0.55f + dx
    val by2 = cy + s * 0.55f - dy
    canvas.drawRect(bx1, by1, bx2, by2, backPaint)

    // Front square
    val fx1 = cx - s * 0.65f - sway * 0.3f
    val fy1 = cy - s * 0.45f
    val fx2 = cx + s * 0.45f - sway * 0.3f
    val fy2 = cy + s * 0.65f
    canvas.drawRect(fx1, fy1, fx2, fy2, frontPaint)

    // Connect 4 vertices
    canvas.drawLine(fx1, fy1, bx1, by1, frontPaint)
    canvas.drawLine(fx2, fy1, bx2, by1, frontPaint)
    canvas.drawLine(fx1, fy2, bx1, by2, backPaint)
    canvas.drawLine(fx2, fy2, bx2, by2, frontPaint)
  }

  private fun drawObsidianShell(canvas: ContrastCanvas, path: Path, px: Int, primary: Int, accent: Int) {
    NeonCuteFacePainter.drawObsidianShell(canvas, path, px, primary, accent)
  }

  private fun drawEmotionOverlayVfx(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    tint: Int,
    emotion: PetAction,
    reaction: PetReactionEffect,
    frameIdx: Int,
  ) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = tint }
    val rise = (frameIdx % 3) * r * 0.13f
    when {
      emotion == PetAction.PANT -> {
        val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = CRIMSON }
        val dropX = cx + r * 0.78f
        val dropY = cy - r * 0.44f + rise
        val drop = Path().apply {
          moveTo(dropX, dropY - r * 0.10f)
          lineTo(dropX + r * 0.08f, dropY + r * 0.06f)
          arcTo(RectF(dropX - r * 0.08f, dropY, dropX + r * 0.08f, dropY + r * 0.14f), 0f, 180f, false)
          close()
        }
        canvas.drawPath(drop, dropPaint)
      }
      emotion == PetAction.SLEEP -> {
        val zPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = px * 0.018f
          strokeCap = Paint.Cap.ROUND
          color = SLEEP_BLUE
        }
        val zx = cx + r * 0.68f
        val zy = cy - r * 0.72f - rise
        canvas.drawLine(zx - r * 0.10f, zy - r * 0.08f, zx + r * 0.10f, zy - r * 0.08f, zPaint)
        canvas.drawLine(zx + r * 0.10f, zy - r * 0.08f, zx - r * 0.10f, zy + r * 0.08f, zPaint)
        canvas.drawLine(zx - r * 0.10f, zy + r * 0.08f, zx + r * 0.10f, zy + r * 0.08f, zPaint)
      }
      emotion == PetAction.EAT || reaction == PetReactionEffect.FEED -> {
        val amber = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = AMBER }
        canvas.drawCircle(cx - r * 0.55f - rise * 0.4f, cy + r * 0.25f, r * 0.07f, amber)
        canvas.drawCircle(cx + r * 0.55f + rise * 0.4f, cy + r * 0.20f, r * 0.07f, amber)
      }
      emotion == PetAction.HAPPY || reaction == PetReactionEffect.HEAD_PAT -> {
        val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = HEART_PINK }
        canvas.drawCircle(cx - r * 0.66f, cy - r * 0.75f - rise, r * 0.09f, heartPaint)
        canvas.drawCircle(cx + r * 0.66f, cy - r * 0.65f - rise * 0.8f, r * 0.07f, heartPaint)
      }
      emotion == PetAction.PLAY || reaction == PetReactionEffect.BODY_POKE -> {
        val spark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = px * 0.02f
          strokeCap = Paint.Cap.ROUND
          color = CYAN
        }
        val off = r * (0.92f + (frameIdx % 3) * 0.07f)
        canvas.drawLine(cx - off, cy, cx - off - r * 0.15f, cy - r * 0.14f, spark)
        canvas.drawLine(cx + off, cy, cx + off + r * 0.15f, cy - r * 0.14f, spark)
      }
      emotion == PetAction.CURIOUS -> {
        canvas.drawCircle(cx + r * 0.74f, cy - r * 0.74f - rise * 0.5f, r * 0.075f, paint)
      }
    }
  }

  private fun parseHexOrDefault(hex: String, fallbackColor: Int): Int {
    return runCatching { Color.parseColor(hex) }.getOrDefault(fallbackColor)
  }
}
