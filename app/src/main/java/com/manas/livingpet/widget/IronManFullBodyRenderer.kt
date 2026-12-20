// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector

/**
 * Powered by ALWAYS POSSIBLE — 5-Layer Multi-Tube Neon Vector Renderer for Full-Body Iron Man
 * suits across `6x6 Auto-Resize` (up to 512x512), `6x5 Showcase`, `3x3`, `2x2`, and `3x2` widgets.
 * Features the flagship `Mark L Winged Neon (Bleeding Edge)` inverted-triangle shield crest
 * & 6-wing sequential plasma ignition art alongside all 40+ full-body Iron Man silhouettes.
 */
object IronManFullBodyRenderer {

  private const val CRIMSON_ALERT = 0xFFFF1A2B.toInt()
  private const val MOLTEN_GOLD = 0xFFFFB800.toInt()
  private const val ELECTRIC_CYAN = 0xFF00F2FF.toInt()
  private const val SLEEP_DIM = 0xFF5D7696.toInt()
  private const val SLEEP_CRIMSON = 0xFF8C2434.toInt()
  private const val CREST_DARK_CENTER = 0xB3160308.toInt()
  private const val CREST_DARK_RIM = 0x7A090205.toInt()
  private const val GOLD_DARK_CENTER = 0xDF1B1204.toInt()
  private const val GOLD_DARK_RIM = 0xAC322006.toInt()

  enum class ChassisType {
    WINGED_BLEEDING_EDGE,
    STANDARD_SLIM,
    NANO_SLEEK,
    HEAVY_BUSTER,
    WAR_MACHINE_ORDNANCE,
    SKELETON_BONES,
  }

  enum class ReactorShape {
    CIRCLE,
    TRIANGLE,
    HEX_NANO,
    WIDE_RT,
    STAR_CORE,
    REACTOR_RED,
  }

  fun drawFullBodySuit(
    canvas: ContrastCanvas,
    safeW: Int,
    safeH: Int,
    cx: Float,
    cy: Float,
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
    transparentFullBleed: Boolean,
  ) {
    val g = canvas.delegate
    val chassis = resolveChassis(spec)
    val reactor = resolveReactorShape(spec.reactorShape)
    val minEdge = min(safeW, safeH).toFloat()

    val isSleeping = state.currentAction == PetAction.SLEEP
    val isOverheat = state.currentAction == PetAction.PANT || state.heatStress >= 0.60f
    val isChargingInward = state.currentAction == PetAction.EAT || reaction == PetReactionEffect.FEED
    val isCombatOverdrive =
      state.currentAction == PetAction.PLAY ||
        state.currentAction == PetAction.GLARE ||
        reaction == PetReactionEffect.BODY_POKE
    val isHappy = state.currentAction == PetAction.HAPPY || reaction == PetReactionEffect.HEAD_PAT

    // Sinusoidal glow modulation 0.86x -> 1.28x modulated by emotion state
    val basePulse = 0.86f + 0.42f * ((wave + 1f) * 0.5f)
    val glowMultiplier =
      when {
        isSleeping -> 0.44f
        isOverheat -> (basePulse * 1.24f).coerceIn(0.95f, 1.55f)
        isCombatOverdrive -> (basePulse * 1.18f).coerceIn(0.95f, 1.50f)
        isChargingInward -> (basePulse * 1.12f).coerceIn(0.90f, 1.42f)
        isHappy -> (basePulse * 1.06f).coerceIn(0.88f, 1.38f)
        else -> basePulse
      }

    val activeEnergyColor =
      when {
        isOverheat -> CRIMSON_ALERT
        isSleeping -> SLEEP_DIM
        reactor == ReactorShape.REACTOR_RED -> CRIMSON_ALERT
        isHappy -> blendColors(glow, MOLTEN_GOLD, 0.24f)
        else -> glow
      }

    val armorPrimary =
      when {
        isOverheat -> blendColors(primary, CRIMSON_ALERT, 0.42f)
        isSleeping -> blendColors(primary, SLEEP_CRIMSON, 0.55f)
        else -> primary
      }
    val armorAccent =
      when {
        isSleeping -> blendColors(accent, SLEEP_DIM, 0.48f)
        else -> accent
      }

    if (chassis == ChassisType.WINGED_BLEEDING_EDGE) {
      drawWingedFlagshipSuit(
        g = g,
        safeW = safeW,
        safeH = safeH,
        cx = cx,
        cy = cy,
        primary = armorPrimary,
        accent = armorAccent,
        energyColor = activeEnergyColor,
        frameIdx = frameIdx,
        totalFrames = totalFrames,
        wave = wave,
        glowMultiplier = glowMultiplier,
        isBlinkFrame = isBlinkFrame,
        isSleeping = isSleeping,
        isOverheat = isOverheat,
        isCombatOverdrive = isCombatOverdrive,
        isChargingInward = isChargingInward,
        isHappy = isHappy,
      )
      return
    }

    // Standard full-body armor composition scaled cleanly inside transparent widget bounds
    val halfH = safeH * 0.458f
    val maxWidthFactor = if (chassis == ChassisType.HEAVY_BUSTER) 0.68f else 0.58f
    val u = min(halfH, (safeW * 0.458f) / maxWidthFactor)
    val scale = (minEdge / 144f).coerceIn(0.75f, 4.0f)
    val baseTube = (u * 0.020f).coerceIn(1.35f, 5.4f)

    if (transparentFullBleed || minEdge >= 240f) {
      drawStarkHudArcs(
        g = g,
        safeW = safeW,
        safeH = safeH,
        cx = cx,
        cy = cy,
        u = u,
        scale = scale,
        energyColor = activeEnergyColor,
        accent = armorAccent,
        frameIdx = frameIdx,
        totalFrames = totalFrames,
        isCombatOverdrive = isCombatOverdrive,
      )
    }

    val hoverBob = if (isSleeping) u * 0.008f * wave else -u * 0.013f * wave
    val sy = cy + hoverBob

    // 1. Dorsal wings / Ordnance / Back Cowl
    when (chassis) {
      ChassisType.NANO_SLEEK ->
        drawNanoWings(g, cx, sy, u, baseTube, scale, glowMultiplier, armorPrimary, armorAccent, activeEnergyColor, frameIdx, totalFrames, isChargingInward, isCombatOverdrive, wave)
      ChassisType.WAR_MACHINE_ORDNANCE ->
        drawWarMachineOrdnance(g, cx, sy, u, baseTube, scale, glowMultiplier, armorPrimary, armorAccent, activeEnergyColor, frameIdx, isCombatOverdrive)
      ChassisType.HEAVY_BUSTER ->
        drawHulkbusterBackCowl(g, cx, sy, u, baseTube, scale, glowMultiplier, armorPrimary, armorAccent, activeEnergyColor)
      else -> Unit
    }

    // 2. Boot Jet Thruster Flames (multi-tube glow)
    drawBootThrusterFlames(
      g = g,
      cx = cx,
      sy = sy,
      u = u,
      scale = scale,
      glowMultiplier = glowMultiplier,
      chassis = chassis,
      energyColor = activeEnergyColor,
      accent = armorAccent,
      frameIdx = frameIdx,
      isSleeping = isSleeping,
      isCombatOverdrive = isCombatOverdrive,
    )

    // 3. Armored Legs
    drawArmoredLegs(
      g = g,
      cx = cx,
      sy = sy,
      u = u,
      baseTube = baseTube,
      scale = scale,
      glowMultiplier = glowMultiplier,
      chassis = chassis,
      primary = armorPrimary,
      accent = armorAccent,
      energyColor = activeEnergyColor,
    )

    // 4. Arms, Pauldrons, Forearms & Palm Repulsors
    drawArmsAndRepulsors(
      g = g,
      cx = cx,
      sy = sy,
      u = u,
      baseTube = baseTube,
      scale = scale,
      glowMultiplier = glowMultiplier,
      chassis = chassis,
      primary = armorPrimary,
      accent = armorAccent,
      energyColor = activeEnergyColor,
      frameIdx = frameIdx,
      wave = wave,
      isCombatOverdrive = isCombatOverdrive,
      isHappy = isHappy,
      isSleeping = isSleeping,
    )

    // 5. Segmented Abs, Obliques & Pelvis
    drawTorsoCoreAndWaist(
      g = g,
      cx = cx,
      sy = sy,
      u = u,
      baseTube = baseTube,
      scale = scale,
      glowMultiplier = glowMultiplier,
      chassis = chassis,
      primary = armorPrimary,
      accent = armorAccent,
      energyColor = activeEnergyColor,
    )

    // 6. Chestplate & Neon Chest Arc Reactor
    drawChestplateAndReactor(
      g = g,
      cx = cx,
      sy = sy,
      u = u,
      baseTube = baseTube,
      scale = scale,
      glowMultiplier = glowMultiplier,
      chassis = chassis,
      reactor = reactor,
      primary = armorPrimary,
      accent = armorAccent,
      energyColor = activeEnergyColor,
      frameIdx = frameIdx,
      isCombatOverdrive = isCombatOverdrive,
      isSleeping = isSleeping,
    )

    // 7. Helmet & Emotion-Reactive Eyes
    drawFullSuitHelmet(
      g = g,
      cx = cx,
      sy = sy,
      u = u,
      baseTube = baseTube,
      scale = scale,
      glowMultiplier = glowMultiplier,
      chassis = chassis,
      primary = armorPrimary,
      accent = armorAccent,
      energyColor = activeEnergyColor,
      state = state,
      reaction = reaction,
      frameIdx = frameIdx,
      isBlinkFrame = isBlinkFrame,
      isSleeping = isSleeping,
      isHappy = isHappy,
      isOverheat = isOverheat,
    )

    // 8. Thermal steam / spark nodes (without any watermark/text)
    if (isOverheat) {
      drawThermalVentPuffs(g, cx, sy, u, scale, glowMultiplier, frameIdx)
    } else if (isHappy) {
      drawHappyStarkSparks(g, cx, sy, u, scale, glowMultiplier, activeEnergyColor, frameIdx)
    }
  }

  /**
   * Flagship Artwork: `Mark L Winged Neon (Bleeding Edge)` — crimson inverted-triangle crest
   * silhouette + 6 symmetrical deployed nano-wings with sequential Cyan thruster cells + sculpted
   * Crimson chest/abs + Molten Gold faceplate/biceps/forearms/obliques + Crimson clenched fists.
   */
  private fun drawWingedFlagshipSuit(
    g: Canvas,
    safeW: Int,
    safeH: Int,
    cx: Float,
    cy: Float,
    primary: Int,
    accent: Int,
    energyColor: Int,
    frameIdx: Int,
    totalFrames: Int,
    wave: Float,
    glowMultiplier: Float,
    isBlinkFrame: Boolean,
    isSleeping: Boolean,
    isOverheat: Boolean,
    isCombatOverdrive: Boolean,
    isChargingInward: Boolean,
    isHappy: Boolean,
  ) {
    val span = min(safeW * 0.94f, safeH * 0.94f)
    val h = span * 0.485f // Half bounding extent (~233px on 512px)
    val scale = (span / 144f).coerceIn(0.75f, 4.0f)
    val sy = cy + (if (isSleeping) h * 0.006f * wave else -h * 0.009f * wave)

    val crimson = primary
    val gold = accent
    val cyan = energyColor
    val mainTube = (2.15f * scale).coerceIn(1.5f, 7.6f)
    val subTube = (1.55f * scale).coerceIn(1.1f, 5.4f)
    val fineTube = (1.15f * scale).coerceIn(0.9f, 4.0f)

    // 1. OUTER INVERTED-TRIANGLE GLOWING CRIMSON SHIELD CREST FRAME (transparent exterior)
    val crestFrame =
      Path().apply {
        moveTo(cx - h * 0.24f, sy - h * 0.78f)
        lineTo(cx - h * 0.78f, sy - h * 0.78f)
        cubicTo(cx - h * 0.87f, sy - h * 0.78f, cx - h * 0.90f, sy - h * 0.70f, cx - h * 0.85f, sy - h * 0.60f)
        lineTo(cx - h * 0.07f, sy + h * 0.86f)
        quadTo(cx, sy + h * 0.96f, cx + h * 0.07f, sy + h * 0.86f)
        lineTo(cx + h * 0.85f, sy - h * 0.60f)
        cubicTo(cx + h * 0.90f, sy - h * 0.70f, cx + h * 0.87f, sy - h * 0.78f, cx + h * 0.78f, sy - h * 0.78f)
        lineTo(cx + h * 0.24f, sy - h * 0.78f)
        lineTo(cx + h * 0.14f, sy - h * 0.66f)
        lineTo(cx - h * 0.14f, sy - h * 0.66f)
        close()
      }
    NeonTubePainter.drawTintedArmorBody(g, crestFrame, CREST_DARK_CENTER, CREST_DARK_RIM)

    // Subtle inner beveled crest seam
    val innerCrestSeam =
      Path().apply {
        moveTo(cx - h * 0.76f, sy - h * 0.67f)
        lineTo(cx - h * 0.11f, sy + h * 0.75f)
        lineTo(cx, sy + h * 0.84f)
        lineTo(cx + h * 0.11f, sy + h * 0.75f)
        lineTo(cx + h * 0.76f, sy - h * 0.67f)
      }
    NeonTubePainter.drawMicroPanelSeams(g, innerCrestSeam, crimson, scale, 0.34f)
    NeonTubePainter.drawNeonTube(g, crestFrame, crimson, Color.WHITE, mainTube * 1.15f, scale, glowMultiplier)

    // 2. SIX SYMMETRICAL DEPLOYED DORSAL NANO-WINGS (mirrored left & right)
    val wingSpread = if (isCombatOverdrive) h * 0.028f else h * 0.010f * wave
    for (s in floatArrayOf(-1f, 1f)) {
      // 2a. Upper Large V-Angled Thruster Wing
      val upperWing =
        Path().apply {
          moveTo(cx + s * h * 0.18f, sy - h * 0.44f)
          lineTo(cx + s * (h * 0.68f + wingSpread * 0.5f), sy - h * 0.92f)
          lineTo(cx + s * (h * 0.94f + wingSpread), sy - h * 0.92f)
          lineTo(cx + s * (h * 0.86f + wingSpread * 0.8f), sy - h * 0.70f)
          lineTo(cx + s * (h * 0.48f + wingSpread * 0.3f), sy - h * 0.18f)
          lineTo(cx + s * h * 0.22f, sy - h * 0.18f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(
        g,
        upperWing,
        NeonTubePainter.deriveDarkCenterTint(crimson, 0xDF),
        NeonTubePainter.deriveRimGlowTint(crimson, 0xAC),
      )

      // Upper wing micro-panel technical circuit seams
      val upperWingSeams =
        Path().apply {
          moveTo(cx + s * h * 0.30f, sy - h * 0.36f)
          lineTo(cx + s * (h * 0.74f + wingSpread * 0.6f), sy - h * 0.84f)
          moveTo(cx + s * h * 0.38f, sy - h * 0.26f)
          lineTo(cx + s * (h * 0.80f + wingSpread * 0.7f), sy - h * 0.68f)
        }
      NeonTubePainter.drawMicroPanelSeams(g, upperWingSeams, gold, scale, 0.32f)
      NeonTubePainter.drawNeonTube(g, upperWing, crimson, Color.WHITE, subTube, scale, glowMultiplier)

      // 3 Electric Cyan rounded-rect thruster cells along upper wing spine + 1 Molten Gold inner base vent
      val cellAnchors =
        arrayOf(
          Triple(0.76f, -0.82f, 0.056f), // Outer tip cell (index 2)
          Triple(0.60f, -0.66f, 0.052f), // Mid cell (index 1)
          Triple(0.45f, -0.50f, 0.048f), // Inner spine cell (index 0)
        )
      for ((idxOrder, anchor) in cellAnchors.withIndex()) {
        val logicalCell = 2 - idxOrder // 0 = inner, 2 = outer tip
        val cellPulse = computeCellPulse(logicalCell, 3, frameIdx, totalFrames, isChargingInward)
        val cellGlow = (glowMultiplier * cellPulse).coerceIn(0.32f, 1.75f)
        val cellCx = cx + s * (h * anchor.first + wingSpread * 0.55f)
        val cellCy = sy + h * anchor.second
        val halfCell = h * anchor.third
        val cellRect =
          Path().apply {
            addRoundRect(
              RectF(cellCx - halfCell * 1.15f, cellCy - halfCell * 0.52f, cellCx + halfCell * 1.15f, cellCy + halfCell * 0.52f),
              halfCell * 0.25f,
              halfCell * 0.25f,
              Path.Direction.CW,
            )
          }
        NeonTubePainter.drawTintedArmorBody(g, cellRect, 0xD8041C24.toInt(), 0xB8083B48.toInt())
        NeonTubePainter.drawNeonTube(g, cellRect, cyan, Color.WHITE, fineTube * 0.95f, scale, cellGlow)
      }

      // 1 Molten Gold angular inner base vent
      val goldBaseVent =
        Path().apply {
          moveTo(cx + s * h * 0.25f, sy - h * 0.42f)
          lineTo(cx + s * h * 0.37f, sy - h * 0.52f)
          lineTo(cx + s * h * 0.42f, sy - h * 0.42f)
          lineTo(cx + s * h * 0.30f, sy - h * 0.33f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(g, goldBaseVent, GOLD_DARK_CENTER, GOLD_DARK_RIM)
      NeonTubePainter.drawNeonTube(g, goldBaseVent, gold, Color.WHITE, fineTube * 0.90f, scale, glowMultiplier)

      // 2b. Mid-Level Outward Crimson Aero Fin (2 sequentially animated Cyan thruster cells)
      val midFin =
        Path().apply {
          moveTo(cx + s * h * 0.40f, sy - h * 0.14f)
          lineTo(cx + s * (h * 0.88f + wingSpread * 0.65f), sy - h * 0.22f)
          lineTo(cx + s * (h * 0.82f + wingSpread * 0.5f), sy + h * 0.04f)
          lineTo(cx + s * h * 0.42f, sy + h * 0.12f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(
        g,
        midFin,
        NeonTubePainter.deriveDarkCenterTint(crimson, 0xDC),
        NeonTubePainter.deriveRimGlowTint(crimson, 0xA8),
      )
      val midSeam = Path().apply {
        moveTo(cx + s * h * 0.48f, sy - h * 0.03f)
        lineTo(cx + s * (h * 0.78f + wingSpread * 0.4f), sy - h * 0.08f)
      }
      NeonTubePainter.drawMicroPanelSeams(g, midSeam, crimson, scale, 0.34f)
      NeonTubePainter.drawNeonTube(g, midFin, crimson, Color.WHITE, subTube * 0.95f, scale, glowMultiplier)

      for (mIdx in 0..1) {
        val mPulse = computeCellPulse(mIdx, 2, frameIdx, totalFrames, isChargingInward)
        val mGlow = (glowMultiplier * mPulse).coerceIn(0.32f, 1.75f)
        val mx = cx + s * (h * (0.58f + mIdx * 0.16f) + wingSpread * 0.35f)
        val my = sy - h * (0.04f + mIdx * 0.04f)
        val mr = h * 0.042f
        val mCell =
          Path().apply {
            addRoundRect(RectF(mx - mr * 1.15f, my - mr * 0.55f, mx + mr * 1.15f, my + mr * 0.55f), mr * 0.28f, mr * 0.28f, Path.Direction.CW)
          }
        NeonTubePainter.drawNeonTube(g, mCell, cyan, Color.WHITE, fineTube * 0.85f, scale, mGlow)
      }

      // 2c. Lower Hip Stabilizer Aero Fin (1 cyan/crimson vent cell)
      val lowerFin =
        Path().apply {
          moveTo(cx + s * h * 0.32f, sy + h * 0.14f)
          lineTo(cx + s * (h * 0.68f + wingSpread * 0.4f), sy + h * 0.18f)
          lineTo(cx + s * (h * 0.58f + wingSpread * 0.3f), sy + h * 0.36f)
          lineTo(cx + s * h * 0.26f, sy + h * 0.34f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(
        g,
        lowerFin,
        NeonTubePainter.deriveDarkCenterTint(crimson, 0xDC),
        NeonTubePainter.deriveRimGlowTint(crimson, 0xA8),
      )
      NeonTubePainter.drawNeonTube(g, lowerFin, crimson, Color.WHITE, subTube * 0.90f, scale, glowMultiplier)
      val lowerVentX = cx + s * (h * 0.50f + wingSpread * 0.25f)
      val lowerVentY = sy + h * 0.25f
      val lowerVent =
        Path().apply {
          addRoundRect(
            RectF(lowerVentX - h * 0.045f, lowerVentY - h * 0.024f, lowerVentX + h * 0.045f, lowerVentY + h * 0.024f),
            h * 0.014f,
            h * 0.014f,
            Path.Direction.CW,
          )
        }
      NeonTubePainter.drawNeonTube(
        g,
        lowerVent,
        if (isCombatOverdrive || frameIdx % 2 == 0) cyan else crimson,
        Color.WHITE,
        fineTube * 0.85f,
        scale,
        glowMultiplier,
      )
    }

    // 3. MUSCULAR CRIMSON CHEST / TORSO CHASSIS + TAPERED ABS + GOLDEN OBLIQUES
    val chestChassis =
      Path().apply {
        moveTo(cx - h * 0.13f, sy - h * 0.46f)
        lineTo(cx - h * 0.38f, sy - h * 0.38f)
        lineTo(cx - h * 0.30f, sy - h * 0.02f)
        lineTo(cx - h * 0.20f, sy + h * 0.20f)
        lineTo(cx - h * 0.15f, sy + h * 0.54f)
        lineTo(cx, sy + h * 0.68f)
        lineTo(cx + h * 0.15f, sy + h * 0.54f)
        lineTo(cx + h * 0.20f, sy + h * 0.20f)
        lineTo(cx + h * 0.30f, sy - h * 0.02f)
        lineTo(cx + h * 0.38f, sy - h * 0.38f)
        lineTo(cx + h * 0.13f, sy - h * 0.46f)
        lineTo(cx, sy - h * 0.40f)
        close()
      }
    NeonTubePainter.drawTintedArmorBody(
      g,
      chestChassis,
      NeonTubePainter.deriveDarkCenterTint(crimson, 0xEA),
      NeonTubePainter.deriveRimGlowTint(crimson, 0xBD),
    )

    // Torso pectoral & micro armor plating seams
    val torsoSeams =
      Path().apply {
        moveTo(cx - h * 0.33f, sy - h * 0.22f)
        lineTo(cx - h * 0.12f, sy - h * 0.12f)
        lineTo(cx + h * 0.12f, sy - h * 0.12f)
        lineTo(cx + h * 0.33f, sy - h * 0.22f)
        moveTo(cx - h * 0.18f, sy - h * 0.40f)
        lineTo(cx - h * 0.14f, sy - h * 0.26f)
        moveTo(cx + h * 0.18f, sy - h * 0.40f)
        lineTo(cx + h * 0.14f, sy - h * 0.26f)
      }
    NeonTubePainter.drawMicroPanelSeams(g, torsoSeams, crimson, scale, 0.36f)
    NeonTubePainter.drawNeonTube(g, chestChassis, crimson, Color.WHITE, mainTube * 0.96f, scale, glowMultiplier)

    // Electric Cyan V-Collar Conduit + Diagonal Rib Energy Veins
    val vCollar =
      Path().apply {
        moveTo(cx - h * 0.21f, sy - h * 0.43f)
        lineTo(cx - h * 0.09f, sy - h * 0.28f)
        lineTo(cx, sy - h * 0.18f)
        lineTo(cx + h * 0.09f, sy - h * 0.28f)
        lineTo(cx + h * 0.21f, sy - h * 0.43f)
      }
    NeonTubePainter.drawNeonTube(g, vCollar, cyan, Color.WHITE, fineTube, scale, glowMultiplier)

    for (s in floatArrayOf(-1f, 1f)) {
      val ribConduit =
        Path().apply {
          moveTo(cx + s * h * 0.12f, sy - h * 0.12f)
          lineTo(cx + s * h * 0.26f, sy - h * 0.03f)
          moveTo(cx + s * h * 0.10f, sy - h * 0.04f)
          lineTo(cx + s * h * 0.23f, sy + h * 0.06f)
        }
      NeonTubePainter.drawNeonTube(g, ribConduit, cyan, Color.WHITE, fineTube * 0.85f, scale, glowMultiplier)
    }

    // Sharp Molten Gold lower-oblique waist armor plates
    for (s in floatArrayOf(-1f, 1f)) {
      val oblique =
        Path().apply {
          moveTo(cx + s * h * 0.17f, sy + h * 0.16f)
          lineTo(cx + s * h * 0.27f, sy + h * 0.24f)
          lineTo(cx + s * h * 0.20f, sy + h * 0.50f)
          lineTo(cx + s * h * 0.13f, sy + h * 0.44f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(g, oblique, GOLD_DARK_CENTER, GOLD_DARK_RIM)
      NeonTubePainter.drawNeonTube(g, oblique, gold, Color.WHITE, subTube * 0.85f, scale, glowMultiplier)
    }

    // 4 Segmented Crimson Abdominal Plates tapering down into lower crest
    for (row in 0..3) {
      val ry = sy + h * (0.04f + row * 0.125f)
      val rw = h * (0.145f - row * 0.021f)
      val abSeg =
        Path().apply {
          moveTo(cx - rw, ry)
          lineTo(cx, ry + h * 0.034f)
          lineTo(cx + rw, ry)
          lineTo(cx + rw * 0.84f, ry + h * 0.072f)
          lineTo(cx, ry + h * 0.10f)
          lineTo(cx - rw * 0.84f, ry + h * 0.072f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(
        g,
        abSeg,
        NeonTubePainter.deriveDarkCenterTint(crimson, 0xDF),
        NeonTubePainter.deriveRimGlowTint(crimson, 0xA8),
      )
      NeonTubePainter.drawNeonTube(g, abSeg, crimson, Color.WHITE, fineTube * 0.90f, scale, glowMultiplier)
    }

    // Mark 50 Shield/Triangle Chest Arc Reactor
    drawWingedChestReactor(
      g = g,
      cx = cx,
      cy = sy - h * 0.22f,
      rad = h * 0.095f,
      subTube = subTube,
      fineTube = fineTube,
      scale = scale,
      gold = gold,
      cyan = cyan,
      glowMultiplier = glowMultiplier,
      frameIdx = frameIdx,
      isSleeping = isSleeping,
      isCombatOverdrive = isCombatOverdrive,
      isChargingInward = isChargingInward,
    )

    // 4. SCULPTED MOLTEN GOLD ARMS + CRIMSON CLENCHED FISTS
    val armShiftY =
      when {
        isCombatOverdrive -> -h * 0.03f + h * 0.012f * wave
        isHappy -> -h * 0.025f
        else -> h * 0.008f * wave
      }
    for (s in floatArrayOf(-1f, 1f)) {
      // Shoulder Pauldron (Crimson outer / Gold inner bevel)
      val pauldron =
        Path().apply {
          moveTo(cx + s * h * 0.30f, sy - h * 0.42f)
          lineTo(cx + s * h * 0.49f, sy - h * 0.35f)
          lineTo(cx + s * h * 0.51f, sy - h * 0.18f)
          lineTo(cx + s * h * 0.33f, sy - h * 0.21f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(
        g,
        pauldron,
        NeonTubePainter.deriveDarkCenterTint(crimson, 0xE6),
        NeonTubePainter.deriveRimGlowTint(crimson, 0xB4),
      )
      NeonTubePainter.drawNeonTube(g, pauldron, crimson, Color.WHITE, subTube, scale, glowMultiplier)

      // Sculpted Molten Gold Bicep & Tricep Armor Plate
      val elbowX = cx + s * h * 0.53f
      val elbowY = sy + h * 0.09f + armShiftY * 0.45f
      val bicep =
        Path().apply {
          moveTo(cx + s * h * 0.35f, sy - h * 0.20f)
          lineTo(cx + s * h * 0.51f, sy - h * 0.17f)
          lineTo(elbowX + s * h * 0.075f, elbowY - h * 0.02f)
          lineTo(elbowX - s * h * 0.075f, elbowY + h * 0.03f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(g, bicep, GOLD_DARK_CENTER, GOLD_DARK_RIM)
      val bicepSeam = Path().apply {
        moveTo(cx + s * h * 0.44f, sy - h * 0.14f)
        lineTo(elbowX, elbowY - h * 0.02f)
      }
      NeonTubePainter.drawMicroPanelSeams(g, bicepSeam, gold, scale, 0.35f)
      NeonTubePainter.drawNeonTube(g, bicep, gold, Color.WHITE, subTube * 0.96f, scale, glowMultiplier)

      // Electric Cyan tricep conduit seam
      val tricepConduit = Path().apply {
        moveTo(cx + s * h * 0.47f, sy - h * 0.08f)
        lineTo(elbowX + s * h * 0.03f, elbowY)
      }
      NeonTubePainter.drawNeonTube(g, tricepConduit, cyan, Color.WHITE, fineTube * 0.78f, scale, glowMultiplier)

      // Sculpted Molten Gold Forearm Gauntlet extending down-outward
      val wristX = cx + s * h * 0.58f
      val wristY = sy + h * 0.35f + armShiftY
      val forearm =
        Path().apply {
          moveTo(elbowX - s * h * 0.078f, elbowY + h * 0.03f)
          lineTo(elbowX + s * h * 0.082f, elbowY - h * 0.02f)
          lineTo(wristX + s * h * 0.088f, wristY - h * 0.02f)
          lineTo(wristX - s * h * 0.072f, wristY + h * 0.03f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(g, forearm, GOLD_DARK_CENTER, GOLD_DARK_RIM)
      val forearmSeam = Path().apply {
        moveTo(elbowX, elbowY + h * 0.05f)
        lineTo(wristX, wristY - h * 0.04f)
      }
      NeonTubePainter.drawMicroPanelSeams(g, forearmSeam, gold, scale, 0.35f)
      NeonTubePainter.drawNeonTube(g, forearm, gold, Color.WHITE, subTube, scale, glowMultiplier)

      // Cyan wrist nano-conduit band
      val wristBand = Path().apply {
        moveTo(wristX - s * h * 0.065f, wristY - h * 0.02f)
        lineTo(wristX + s * h * 0.075f, wristY - h * 0.06f)
      }
      NeonTubePainter.drawNeonTube(g, wristBand, cyan, Color.WHITE, fineTube * 0.85f, scale, glowMultiplier)

      // Powerful Crimson Red Neon Clenched Fist at lower-left & lower-right
      val fistCx = cx + s * h * 0.62f
      val fistCy = sy + h * 0.45f + armShiftY
      val fist =
        Path().apply {
          moveTo(fistCx - s * h * 0.085f, fistCy - h * 0.075f)
          lineTo(fistCx + s * h * 0.095f, fistCy - h * 0.075f)
          lineTo(fistCx + s * h * 0.115f, fistCy + h * 0.020f)
          lineTo(fistCx + s * h * 0.065f, fistCy + h * 0.095f)
          lineTo(fistCx - s * h * 0.075f, fistCy + h * 0.085f)
          lineTo(fistCx - s * h * 0.105f, fistCy + h * 0.010f)
          close()
        }
      NeonTubePainter.drawTintedArmorBody(
        g,
        fist,
        NeonTubePainter.deriveDarkCenterTint(crimson, 0xEA),
        NeonTubePainter.deriveRimGlowTint(crimson, 0xBC),
      )
      // Articulated knuckle & thumb bevels
      val knuckles =
        Path().apply {
          moveTo(fistCx - s * h * 0.060f, fistCy + h * 0.005f)
          lineTo(fistCx + s * h * 0.065f, fistCy + h * 0.005f)
          moveTo(fistCx - s * h * 0.020f, fistCy + h * 0.010f)
          lineTo(fistCx - s * h * 0.020f, fistCy + h * 0.078f)
          moveTo(fistCx + s * h * 0.028f, fistCy + h * 0.010f)
          lineTo(fistCx + s * h * 0.028f, fistCy + h * 0.082f)
        }
      NeonTubePainter.drawMicroPanelSeams(g, knuckles, gold, scale, 0.38f)
      NeonTubePainter.drawNeonTube(g, fist, crimson, Color.WHITE, subTube, scale, glowMultiplier)

      // Energized fist overdrive flare when PLAY / GLARE / BODY_POKE
      if (isCombatOverdrive && !isSleeping) {
        val auraR = h * (0.115f + (frameIdx % 2) * 0.018f)
        val fistAura = Path().apply { addCircle(fistCx, fistCy, auraR, Path.Direction.CW) }
        NeonTubePainter.drawNeonTube(g, fistAura, cyan, Color.WHITE, fineTube * 0.78f, scale, glowMultiplier)
      }
    }

    // 5. SCULPTED IRON MAN HELMET (CRIMSON OUTER + MOLTEN GOLD FACEPLATE + WHITE-HOT CYAN EYES)
    val headTop = sy - h * 0.80f
    val headBot = sy - h * 0.42f
    val headCy = (headTop + headBot) * 0.5f
    val headHalfH = (headBot - headTop) * 0.5f
    val headHalfW = h * 0.145f

    val cranialShell =
      Path().apply {
        moveTo(cx, headTop)
        cubicTo(cx + headHalfW * 0.86f, headTop, cx + headHalfW * 1.06f, headCy - headHalfH * 0.28f, cx + headHalfW, headCy + headHalfH * 0.22f)
        lineTo(cx + headHalfW * 0.72f, headBot - headHalfH * 0.16f)
        lineTo(cx + headHalfW * 0.30f, headBot)
        lineTo(cx - headHalfW * 0.30f, headBot)
        lineTo(cx - headHalfW * 0.72f, headBot - headHalfH * 0.16f)
        lineTo(cx - headHalfW, headCy + headHalfH * 0.22f)
        cubicTo(cx - headHalfW * 1.06f, headCy - headHalfH * 0.28f, cx - headHalfW * 0.86f, headTop, cx, headTop)
        close()
      }
    NeonTubePainter.drawTintedArmorBody(
      g,
      cranialShell,
      NeonTubePainter.deriveDarkCenterTint(crimson, 0xEC),
      NeonTubePainter.deriveRimGlowTint(crimson, 0xBC),
    )
    val templeSeams = Path().apply {
      moveTo(cx - headHalfW * 0.76f, headCy - headHalfH * 0.26f)
      lineTo(cx - headHalfW * 0.94f, headCy + headHalfH * 0.16f)
      moveTo(cx + headHalfW * 0.76f, headCy - headHalfH * 0.26f)
      lineTo(cx + headHalfW * 0.94f, headCy + headHalfH * 0.16f)
    }
    NeonTubePainter.drawMicroPanelSeams(g, templeSeams, gold, scale, 0.35f)
    NeonTubePainter.drawNeonTube(g, cranialShell, crimson, Color.WHITE, subTube, scale, glowMultiplier)

    // Angular Molten Gold Faceplate (M-brow, sculpted cheeks, chin plate)
    val faceplate =
      Path().apply {
        moveTo(cx - headHalfW * 0.42f, headTop + headHalfH * 0.22f)
        lineTo(cx - headHalfW * 0.18f, headTop + headHalfH * 0.44f)
        lineTo(cx + headHalfW * 0.18f, headTop + headHalfH * 0.44f)
        lineTo(cx + headHalfW * 0.42f, headTop + headHalfH * 0.22f)
        lineTo(cx + headHalfW * 0.75f, headCy - headHalfH * 0.16f)
        lineTo(cx + headHalfW * 0.65f, headCy + headHalfH * 0.42f)
        lineTo(cx + headHalfW * 0.28f, headBot - headHalfH * 0.10f)
        lineTo(cx - headHalfW * 0.28f, headBot - headHalfH * 0.10f)
        lineTo(cx - headHalfW * 0.65f, headCy + headHalfH * 0.42f)
        lineTo(cx - headHalfW * 0.75f, headCy - headHalfH * 0.16f)
        close()
      }
    NeonTubePainter.drawTintedArmorBody(g, faceplate, GOLD_DARK_CENTER, GOLD_DARK_RIM)
    NeonTubePainter.drawNeonTube(g, faceplate, gold, Color.WHITE, fineTube * 1.05f, scale, glowMultiplier)

    // Chin/mouth slit micro-seam
    val chinSlit = Path().apply {
      moveTo(cx - headHalfW * 0.34f, headBot - headHalfH * 0.28f)
      lineTo(cx + headHalfW * 0.34f, headBot - headHalfH * 0.28f)
    }
    NeonTubePainter.drawMicroPanelSeams(g, chinSlit, gold, scale, 0.40f)

    // Piercing White-Hot Electric Cyan Eye Slits (Emotion Reactive)
    drawHelmetEyes(
      g = g,
      cx = cx,
      headCy = headCy,
      headHalfW = headHalfW,
      headHalfH = headHalfH,
      fineTube = fineTube,
      scale = scale,
      glowMultiplier = glowMultiplier,
      energyColor = cyan,
      isSleeping = isSleeping,
      isBlinkFrame = isBlinkFrame,
      isHappy = isHappy,
      isOverheat = isOverheat,
      isCombatOverdrive = isCombatOverdrive,
      frameIdx = frameIdx,
    )
  }

  private fun drawWingedChestReactor(
    g: Canvas,
    cx: Float,
    cy: Float,
    rad: Float,
    subTube: Float,
    fineTube: Float,
    scale: Float,
    gold: Int,
    cyan: Int,
    glowMultiplier: Float,
    frameIdx: Int,
    isSleeping: Boolean,
    isCombatOverdrive: Boolean,
    isChargingInward: Boolean,
  ) {
    val shieldHousing =
      Path().apply {
        moveTo(cx - rad * 1.15f, cy - rad * 0.74f)
        lineTo(cx + rad * 1.15f, cy - rad * 0.74f)
        lineTo(cx + rad * 0.85f, cy + rad * 0.24f)
        lineTo(cx, cy + rad * 1.18f)
        lineTo(cx - rad * 0.85f, cy + rad * 0.24f)
        close()
      }
    NeonTubePainter.drawTintedArmorBody(g, shieldHousing, 0xEC061522.toInt(), 0xB80A2D3D.toInt())
    NeonTubePainter.drawNeonTube(g, shieldHousing, gold, Color.WHITE, fineTube * 1.05f, scale, glowMultiplier)

    val innerPrism =
      Path().apply {
        moveTo(cx - rad * 0.74f, cy - rad * 0.46f)
        lineTo(cx + rad * 0.74f, cy - rad * 0.46f)
        lineTo(cx + rad * 0.52f, cy + rad * 0.16f)
        lineTo(cx, cy + rad * 0.76f)
        lineTo(cx - rad * 0.52f, cy + rad * 0.16f)
        close()
      }
    val prismGlow = if (isChargingInward && frameIdx % 2 == 1) (glowMultiplier * 1.25f) else glowMultiplier
    NeonTubePainter.drawNeonTube(g, innerPrism, cyan, Color.WHITE, subTube * 0.88f, scale, prismGlow)

    if (!isSleeping) {
      NeonTubePainter.drawNeonDot(g, cx, cy - rad * 0.04f, rad * 0.28f, cyan, scale, prismGlow)
    }

    if ((isCombatOverdrive || isChargingInward) && !isSleeping && frameIdx % 2 == 0) {
      val surgeRing = Path().apply { addCircle(cx, cy, rad * 1.48f, Path.Direction.CW) }
      NeonTubePainter.drawNeonTube(g, surgeRing, cyan, Color.WHITE, fineTube * 0.72f, scale, prismGlow)
    }
  }

  private fun drawStarkHudArcs(
    g: Canvas,
    safeW: Int,
    safeH: Int,
    cx: Float,
    cy: Float,
    u: Float,
    scale: Float,
    energyColor: Int,
    accent: Int,
    frameIdx: Int,
    totalFrames: Int,
    isCombatOverdrive: Boolean,
  ) {
    val outerRx = (safeW * 0.41f).coerceAtLeast(u * 0.64f)
    val outerRy = (safeH * 0.41f).coerceAtLeast(u * 0.72f)
    val outerOval = RectF(cx - outerRx, cy - outerRy, cx + outerRx, cy + outerRy)
    val rotOffset = (frameIdx.toFloat() / totalFrames.toFloat()) * 42f
    val arcGlow = if (isCombatOverdrive) 0.95f else 0.55f
    val stroke = (u * 0.011f).coerceIn(1.0f, 3.0f)

    val arcPath1 = Path().apply {
      addArc(outerOval, -34f + rotOffset, 64f)
      addArc(outerOval, 146f + rotOffset, 64f)
    }
    NeonTubePainter.drawMicroPanelSeams(g, arcPath1, energyColor, scale, if (isCombatOverdrive) 0.40f else 0.28f)
    NeonTubePainter.drawNeonTube(g, arcPath1, energyColor, Color.WHITE, stroke, scale, arcGlow)

    val innerRx = outerRx * 0.78f
    val innerRy = outerRy * 0.78f
    val innerOval = RectF(cx - innerRx, cy - innerRy, cx + innerRx, cy + innerRy)
    val arcPath2 = Path().apply {
      addArc(innerOval, 35f - rotOffset, 48f)
      addArc(innerOval, 215f - rotOffset, 48f)
    }
    NeonTubePainter.drawMicroPanelSeams(g, arcPath2, accent, scale, 0.30f)
  }

  private fun drawNanoWings(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    primary: Int,
    accent: Int,
    energyColor: Int,
    frameIdx: Int,
    totalFrames: Int,
    isChargingInward: Boolean,
    isCombatOverdrive: Boolean,
    wave: Float,
  ) {
    val flare = if (isCombatOverdrive) u * 0.06f else u * 0.02f * wave
    for (side in floatArrayOf(-1f, 1f)) {
      val wing =
        Path().apply {
          moveTo(cx + side * u * 0.22f, sy - u * 0.42f)
          lineTo(cx + side * (u * 0.56f + flare), sy - u * 0.68f - flare * 0.4f)
          lineTo(cx + side * (u * 0.50f + flare * 0.7f), sy - u * 0.34f)
          lineTo(cx + side * u * 0.24f, sy - u * 0.18f)
          close()
        }
      drawArmorPlate(g, wing, baseTube * 0.90f, scale, glowMultiplier, primary, accent)

      val cellPulse = computeCellPulse(if (side < 0) 0 else 1, 2, frameIdx, totalFrames, isChargingInward)
      val rib = Path().apply {
        moveTo(cx + side * u * 0.28f, sy - u * 0.38f)
        lineTo(cx + side * (u * 0.50f + flare * 0.75f), sy - u * 0.56f - flare * 0.2f)
      }
      NeonTubePainter.drawNeonTube(g, rib, energyColor, Color.WHITE, baseTube * 0.65f, scale, glowMultiplier * cellPulse)
    }
  }

  private fun drawWarMachineOrdnance(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    primary: Int,
    accent: Int,
    energyColor: Int,
    frameIdx: Int,
    isCombatOverdrive: Boolean,
  ) {
    val mountL =
      Path().apply {
        moveTo(cx - u * 0.24f, sy - u * 0.48f)
        lineTo(cx - u * 0.36f, sy - u * 0.74f)
        lineTo(cx - u * 0.20f, sy - u * 0.74f)
        lineTo(cx - u * 0.14f, sy - u * 0.48f)
        close()
      }
    drawArmorPlate(g, mountL, baseTube * 0.85f, scale, glowMultiplier, primary, accent)

    val barrelRect = RectF(cx - u * 0.42f, sy - u * 0.86f, cx - u * 0.20f, sy - u * 0.70f)
    val barrelPath = Path().apply { addRoundRect(barrelRect, u * 0.03f, u * 0.03f, Path.Direction.CW) }
    drawArmorPlate(g, barrelPath, baseTube * 0.82f, scale, glowMultiplier, accent, primary)

    val muzzleColor = if (isCombatOverdrive && frameIdx % 2 == 0) MOLTEN_GOLD else energyColor
    NeonTubePainter.drawNeonDot(
      g,
      cx - u * 0.31f,
      sy - u * 0.86f,
      u * (if (isCombatOverdrive) 0.034f else 0.022f),
      muzzleColor,
      scale,
      glowMultiplier,
    )

    val podPath =
      Path().apply {
        addRoundRect(
          RectF(cx + u * 0.20f, sy - u * 0.74f, cx + u * 0.42f, sy - u * 0.48f),
          u * 0.03f,
          u * 0.03f,
          Path.Direction.CW,
        )
      }
    drawArmorPlate(g, podPath, baseTube * 0.85f, scale, glowMultiplier, primary, accent)
    for (row in 0..1) {
      for (col in 0..1) {
        val tx = cx + u * (0.26f + col * 0.09f)
        val ty = sy - u * (0.67f - row * 0.09f)
        NeonTubePainter.drawNeonDot(g, tx, ty, u * 0.018f, energyColor, scale, glowMultiplier)
      }
    }
  }

  private fun drawHulkbusterBackCowl(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    primary: Int,
    accent: Int,
    energyColor: Int,
  ) {
    val cowl =
      Path().apply {
        moveTo(cx - u * 0.38f, sy - u * 0.44f)
        cubicTo(cx - u * 0.38f, sy - u * 0.96f, cx + u * 0.38f, sy - u * 0.96f, cx + u * 0.38f, sy - u * 0.44f)
        lineTo(cx + u * 0.22f, sy - u * 0.44f)
        lineTo(cx - u * 0.22f, sy - u * 0.44f)
        close()
      }
    drawArmorPlate(g, cowl, baseTube * 1.05f, scale, glowMultiplier, primary, accent)

    val ventPath = Path().apply {
      moveTo(cx - u * 0.26f, sy - u * 0.68f)
      lineTo(cx - u * 0.14f, sy - u * 0.78f)
      moveTo(cx + u * 0.26f, sy - u * 0.68f)
      lineTo(cx + u * 0.14f, sy - u * 0.78f)
    }
    NeonTubePainter.drawNeonTube(g, ventPath, energyColor, Color.WHITE, baseTube * 0.65f, scale, glowMultiplier)
  }

  private fun drawBootThrusterFlames(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    scale: Float,
    glowMultiplier: Float,
    chassis: ChassisType,
    energyColor: Int,
    accent: Int,
    frameIdx: Int,
    isSleeping: Boolean,
    isCombatOverdrive: Boolean,
  ) {
    val footSpacing =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.22f
        ChassisType.NANO_SLEEK -> 0.16f
        else -> 0.175f
      }
    val nozzleY = sy + u * 0.79f
    val flicker = if (frameIdx % 2 == 0) 1.0f else 0.78f
    val pulseAlt = if (frameIdx % 3 == 1) 1.12f else 0.94f
    val flameLen =
      when {
        isSleeping -> u * 0.045f
        isCombatOverdrive -> u * 0.20f * flicker * pulseAlt
        else -> u * 0.15f * flicker * pulseAlt
      }
    val flameHalfW =
      (if (chassis == ChassisType.HEAVY_BUSTER) u * 0.072f else u * 0.052f) *
        (if (isSleeping) 0.55f else 1.0f)

    for (side in floatArrayOf(-1f, 1f)) {
      val fx = cx + side * u * footSpacing
      val outerFlame =
        Path().apply {
          moveTo(fx - flameHalfW, nozzleY)
          quadTo(fx - flameHalfW * 0.6f, nozzleY + flameLen * 0.62f, fx, nozzleY + flameLen)
          quadTo(fx + flameHalfW * 0.6f, nozzleY + flameLen * 0.62f, fx + flameHalfW, nozzleY)
          close()
        }
      NeonTubePainter.drawNeonTube(
        canvas = g,
        path = outerFlame,
        tubeColor = energyColor,
        coreHintColor = Color.WHITE,
        baseWidth = (u * 0.015f).coerceAtLeast(1.1f),
        scale = scale,
        glowMultiplier = glowMultiplier,
      )

      if (!isSleeping) {
        val coreFlame =
          Path().apply {
            moveTo(fx - flameHalfW * 0.42f, nozzleY)
            lineTo(fx, nozzleY + flameLen * 0.72f)
            lineTo(fx + flameHalfW * 0.42f, nozzleY)
            close()
          }
        val whiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
        g.drawPath(coreFlame, whiteFill)

        val exhaustRing = Path().apply {
          val ringY = nozzleY + flameLen * 0.52f
          addOval(RectF(fx - flameHalfW * 0.9f, ringY - u * 0.015f, fx + flameHalfW * 0.9f, ringY + u * 0.015f), Path.Direction.CW)
        }
        NeonTubePainter.drawNeonTube(g, exhaustRing, accent, Color.WHITE, (u * 0.009f).coerceAtLeast(0.9f), scale, glowMultiplier * 0.8f)
      }
    }
  }

  private fun drawArmoredLegs(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    chassis: ChassisType,
    primary: Int,
    accent: Int,
    energyColor: Int,
  ) {
    val hipX =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.17f
        ChassisType.NANO_SLEEK -> 0.115f
        else -> 0.13f
      }
    val footX =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.22f
        ChassisType.NANO_SLEEK -> 0.16f
        else -> 0.175f
      }
    val thighW =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.115f
        ChassisType.SKELETON_BONES -> 0.068f
        ChassisType.NANO_SLEEK -> 0.080f
        else -> 0.090f
      }
    val shinW =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.110f
        ChassisType.SKELETON_BONES -> 0.064f
        ChassisType.NANO_SLEEK -> 0.072f
        else -> 0.084f
      }

    for (side in floatArrayOf(-1f, 1f)) {
      val hx = cx + side * u * hipX
      val fx = cx + side * u * footX
      val thighPath =
        Path().apply {
          moveTo(hx - u * thighW, sy + u * 0.12f)
          lineTo(hx + u * thighW, sy + u * 0.12f)
          lineTo(fx + u * (thighW * 0.76f), sy + u * 0.44f)
          lineTo(fx - u * (thighW * 0.76f), sy + u * 0.44f)
          close()
        }
      drawArmorPlate(g, thighPath, baseTube, scale, glowMultiplier, primary, accent)

      val thighConduit = Path().apply {
        moveTo(hx - side * u * 0.02f, sy + u * 0.18f)
        lineTo(fx, sy + u * 0.39f)
      }
      if (chassis == ChassisType.SKELETON_BONES) {
        NeonTubePainter.drawNeonTube(g, thighConduit, energyColor, Color.WHITE, baseTube * 0.68f, scale, glowMultiplier)
      } else {
        NeonTubePainter.drawMicroPanelSeams(g, thighConduit, accent, scale, 0.35f)
      }

      val kneeY = sy + u * 0.45f
      val kneeGuard =
        Path().apply {
          moveTo(fx, kneeY - u * 0.055f)
          lineTo(fx + u * (shinW * 0.86f), kneeY)
          lineTo(fx, kneeY + u * 0.065f)
          lineTo(fx - u * (shinW * 0.86f), kneeY)
          close()
        }
      drawArmorPlate(g, kneeGuard, baseTube * 0.88f, scale, glowMultiplier, accent, primary)

      val greave =
        Path().apply {
          moveTo(fx - u * shinW, sy + u * 0.48f)
          lineTo(fx + u * shinW, sy + u * 0.48f)
          lineTo(fx + u * (shinW * 0.82f), sy + u * 0.77f)
          lineTo(fx + side * u * 0.04f + u * (shinW * 0.92f), sy + u * 0.81f)
          lineTo(fx + side * u * 0.04f - u * (shinW * 0.92f), sy + u * 0.81f)
          lineTo(fx - u * (shinW * 0.82f), sy + u * 0.77f)
          close()
        }
      drawArmorPlate(g, greave, baseTube, scale, glowMultiplier, primary, accent)

      val cuff = Path().apply {
        moveTo(fx - u * shinW * 0.76f, sy + u * 0.69f)
        lineTo(fx + u * shinW * 0.76f, sy + u * 0.69f)
      }
      NeonTubePainter.drawMicroPanelSeams(g, cuff, accent, scale, 0.36f)
      NeonTubePainter.drawNeonDot(g, fx, sy + u * 0.79f, u * 0.022f, energyColor, scale, glowMultiplier)
    }
  }

  private fun drawArmsAndRepulsors(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    chassis: ChassisType,
    primary: Int,
    accent: Int,
    energyColor: Int,
    frameIdx: Int,
    wave: Float,
    isCombatOverdrive: Boolean,
    isHappy: Boolean,
    isSleeping: Boolean,
  ) {
    val shoulderSpan =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.34f
        ChassisType.WAR_MACHINE_ORDNANCE -> 0.28f
        ChassisType.SKELETON_BONES -> 0.23f
        ChassisType.NANO_SLEEK -> 0.245f
        ChassisType.STANDARD_SLIM,
        ChassisType.WINGED_BLEEDING_EDGE,
        -> 0.255f
      }
    val pauldronW =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.165f
        ChassisType.WAR_MACHINE_ORDNANCE -> 0.125f
        else -> 0.105f
      }
    val pauldronH = if (chassis == ChassisType.HEAVY_BUSTER) 0.18f else 0.135f
    val armLift =
      when {
        isCombatOverdrive -> -u * 0.09f + u * 0.02f * wave
        isHappy -> -u * 0.11f + u * 0.03f * wave
        isSleeping -> u * 0.03f
        else -> u * 0.015f * wave
      }

    for (side in floatArrayOf(-1f, 1f)) {
      val sx = cx + side * u * shoulderSpan
      val shoulderY = sy - u * 0.36f

      val pauldron =
        Path().apply {
          moveTo(sx - side * u * 0.05f, shoulderY - u * pauldronH * 0.68f)
          lineTo(sx + side * u * pauldronW, shoulderY - u * pauldronH * 0.28f)
          lineTo(sx + side * u * (pauldronW * 0.92f), shoulderY + u * pauldronH * 0.56f)
          lineTo(sx - side * u * 0.03f, shoulderY + u * pauldronH * 0.46f)
          close()
        }
      drawArmorPlate(g, pauldron, baseTube, scale, glowMultiplier, primary, accent)

      val elbowX = sx + side * (if (isCombatOverdrive || isHappy) u * 0.16f else u * 0.09f)
      val elbowY = shoulderY + u * 0.24f + armLift * 0.45f
      val armW = if (chassis == ChassisType.HEAVY_BUSTER) u * 0.088f else if (chassis == ChassisType.SKELETON_BONES) u * 0.048f else u * 0.064f

      val bicep =
        buildLimbQuad(
          x1 = sx + side * u * 0.03f,
          y1 = shoulderY + u * 0.05f,
          x2 = elbowX,
          y2 = elbowY,
          halfW1 = armW * 0.95f,
          halfW2 = armW * 0.85f,
        )
      drawArmorPlate(g, bicep, baseTube * 0.88f, scale, glowMultiplier, accent, primary)

      val palmX =
        when {
          isCombatOverdrive -> elbowX + side * u * 0.14f
          isHappy -> elbowX + side * u * 0.12f
          else -> elbowX + side * u * 0.065f
        }
      val palmY =
        when {
          isCombatOverdrive -> elbowY + u * 0.04f + armLift * 0.55f
          isHappy -> elbowY - u * 0.14f + armLift * 0.45f
          else -> elbowY + u * 0.24f + armLift * 0.5f
        }

      val gauntlet =
        buildLimbQuad(
          x1 = elbowX,
          y1 = elbowY,
          x2 = palmX,
          y2 = palmY,
          halfW1 = armW * 0.90f,
          halfW2 = armW * (if (chassis == ChassisType.HEAVY_BUSTER) 1.05f else 0.76f),
        )
      drawArmorPlate(g, gauntlet, baseTube, scale, glowMultiplier, primary, accent)

      if (chassis == ChassisType.SKELETON_BONES || chassis == ChassisType.NANO_SLEEK) {
        val vein = Path().apply {
          moveTo(elbowX, elbowY)
          lineTo(palmX, palmY)
        }
        NeonTubePainter.drawNeonTube(g, vein, energyColor, Color.WHITE, baseTube * 0.56f, scale, glowMultiplier)
      }

      val repR = u * (if (isCombatOverdrive) 0.050f else if (isSleeping) 0.024f else 0.034f)
      NeonTubePainter.drawNeonDot(g, palmX, palmY, repR, energyColor, scale, glowMultiplier)

      if (isCombatOverdrive && !isSleeping) {
        val ringPhase = (frameIdx % 3) + 1
        val ringPath = Path().apply {
          addCircle(palmX, palmY, repR + ringPhase * u * 0.025f, Path.Direction.CW)
          addCircle(palmX, palmY, repR + ((ringPhase + 1) % 3 + 1) * u * 0.020f, Path.Direction.CW)
        }
        NeonTubePainter.drawNeonTube(g, ringPath, energyColor, Color.WHITE, baseTube * 0.52f, scale, glowMultiplier)
      }
    }
  }

  private fun drawTorsoCoreAndWaist(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    chassis: ChassisType,
    primary: Int,
    accent: Int,
    energyColor: Int,
  ) {
    val waistHalfW =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.21f
        ChassisType.SKELETON_BONES -> 0.125f
        ChassisType.NANO_SLEEK -> 0.135f
        else -> 0.15f
      }
    val chestBottomW =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.25f
        ChassisType.NANO_SLEEK -> 0.165f
        else -> 0.18f
      }

    val absPlate =
      Path().apply {
        moveTo(cx - u * chestBottomW, sy - u * 0.16f)
        lineTo(cx + u * chestBottomW, sy - u * 0.16f)
        lineTo(cx + u * waistHalfW, sy + u * 0.06f)
        lineTo(cx - u * waistHalfW, sy + u * 0.06f)
        close()
      }
    drawArmorPlate(g, absPlate, baseTube * 0.92f, scale, glowMultiplier, accent, primary)

    val ribPath = Path()
    for (row in 0..2) {
      val ry = sy - u * (0.11f - row * 0.055f)
      val rw = u * (waistHalfW * (0.88f - row * 0.07f))
      ribPath.moveTo(cx - rw, ry)
      ribPath.lineTo(cx, ry + u * 0.022f)
      ribPath.lineTo(cx + rw, ry)
    }
    if (chassis == ChassisType.SKELETON_BONES) {
      NeonTubePainter.drawNeonTube(g, ribPath, energyColor, Color.WHITE, baseTube * 0.58f, scale, glowMultiplier)
    } else {
      NeonTubePainter.drawMicroPanelSeams(g, ribPath, primary, scale, 0.36f)
    }

    val pelvis =
      Path().apply {
        moveTo(cx - u * waistHalfW * 1.06f, sy + u * 0.05f)
        lineTo(cx + u * waistHalfW * 1.06f, sy + u * 0.05f)
        lineTo(cx + u * (waistHalfW * 1.18f), sy + u * 0.15f)
        lineTo(cx, sy + u * 0.21f)
        lineTo(cx - u * (waistHalfW * 1.18f), sy + u * 0.15f)
        close()
      }
    drawArmorPlate(g, pelvis, baseTube, scale, glowMultiplier, primary, accent)
  }

  private fun drawChestplateAndReactor(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    chassis: ChassisType,
    reactor: ReactorShape,
    primary: Int,
    accent: Int,
    energyColor: Int,
    frameIdx: Int,
    isCombatOverdrive: Boolean,
    isSleeping: Boolean,
  ) {
    val topW =
      when (chassis) {
        ChassisType.HEAVY_BUSTER -> 0.31f
        ChassisType.WAR_MACHINE_ORDNANCE -> 0.265f
        ChassisType.NANO_SLEEK -> 0.24f
        else -> 0.25f
      }
    val midW = if (chassis == ChassisType.HEAVY_BUSTER) 0.28f else 0.21f
    val chestTopY = sy - u * 0.45f
    val chestMidY = sy - u * 0.28f
    val chestBotY = sy - u * 0.13f

    val chest =
      Path().apply {
        moveTo(cx - u * 0.12f, chestTopY)
        lineTo(cx - u * topW, chestTopY + u * 0.06f)
        lineTo(cx - u * midW, chestBotY)
        lineTo(cx, chestBotY + u * 0.05f)
        lineTo(cx + u * midW, chestBotY)
        lineTo(cx + u * topW, chestTopY + u * 0.06f)
        lineTo(cx + u * 0.12f, chestTopY)
        lineTo(cx, chestTopY + u * 0.045f)
        close()
      }
    drawArmorPlate(g, chest, baseTube, scale, glowMultiplier, primary, accent)

    val trim = Path().apply {
      moveTo(cx - u * 0.09f, chestMidY)
      lineTo(cx - u * topW * 0.82f, chestTopY + u * 0.08f)
      moveTo(cx + u * 0.09f, chestMidY)
      lineTo(cx + u * topW * 0.82f, chestTopY + u * 0.08f)
    }
    if (chassis == ChassisType.NANO_SLEEK) {
      NeonTubePainter.drawNeonTube(g, trim, energyColor, Color.WHITE, baseTube * 0.62f, scale, glowMultiplier)
    } else {
      NeonTubePainter.drawMicroPanelSeams(g, trim, accent, scale, 0.38f)
    }

    val rY = sy - u * 0.29f
    val rRad = u * (if (chassis == ChassisType.HEAVY_BUSTER) 0.095f else 0.075f)
    drawSuitReactorCore(
      g = g,
      cx = cx,
      cy = rY,
      rad = rRad,
      baseTube = baseTube,
      scale = scale,
      glowMultiplier = glowMultiplier,
      reactor = reactor,
      accent = accent,
      energyColor = energyColor,
      frameIdx = frameIdx,
      isCombatOverdrive = isCombatOverdrive,
      isSleeping = isSleeping,
    )
  }

  private fun drawSuitReactorCore(
    g: Canvas,
    cx: Float,
    cy: Float,
    rad: Float,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    reactor: ReactorShape,
    accent: Int,
    energyColor: Int,
    frameIdx: Int,
    isCombatOverdrive: Boolean,
    isSleeping: Boolean,
  ) {
    val subTube = baseTube * 0.68f
    when (reactor) {
      ReactorShape.TRIANGLE -> {
        val outer =
          Path().apply {
            moveTo(cx - rad * 1.15f, cy - rad * 0.72f)
            lineTo(cx + rad * 1.15f, cy - rad * 0.72f)
            lineTo(cx, cy + rad * 1.18f)
            close()
          }
        NeonTubePainter.drawTintedArmorBody(g, outer, 0xEC061420.toInt(), 0xB80A2D3C.toInt())
        NeonTubePainter.drawNeonTube(g, outer, accent, Color.WHITE, subTube, scale, glowMultiplier)
        val inner =
          Path().apply {
            moveTo(cx - rad * 0.76f, cy - rad * 0.45f)
            lineTo(cx + rad * 0.76f, cy - rad * 0.45f)
            lineTo(cx, cy + rad * 0.80f)
            close()
          }
        NeonTubePainter.drawNeonTube(g, inner, energyColor, Color.WHITE, subTube, scale, glowMultiplier)
        if (!isSleeping) NeonTubePainter.drawNeonDot(g, cx, cy - rad * 0.04f, rad * 0.24f, energyColor, scale, glowMultiplier)
      }
      ReactorShape.HEX_NANO -> {
        val outer = Path().apply {
          for (i in 0 until 6) {
            val a = Math.toRadians((i * 60.0) - 90.0)
            val vx = cx + cos(a).toFloat() * rad * 1.14f
            val vy = cy + sin(a).toFloat() * rad * 1.14f
            if (i == 0) moveTo(vx, vy) else lineTo(vx, vy)
          }
          close()
        }
        NeonTubePainter.drawTintedArmorBody(g, outer, 0xEC061420.toInt(), 0xB80A2D3C.toInt())
        NeonTubePainter.drawNeonTube(g, outer, accent, Color.WHITE, subTube, scale, glowMultiplier)
        val inner = Path().apply {
          for (i in 0 until 6) {
            val a = Math.toRadians((i * 60.0) - 90.0)
            val vx = cx + cos(a).toFloat() * rad * 0.74f
            val vy = cy + sin(a).toFloat() * rad * 0.74f
            if (i == 0) moveTo(vx, vy) else lineTo(vx, vy)
          }
          close()
        }
        NeonTubePainter.drawNeonTube(g, inner, energyColor, Color.WHITE, subTube, scale, glowMultiplier)
        if (!isSleeping) NeonTubePainter.drawNeonDot(g, cx, cy, rad * 0.26f, energyColor, scale, glowMultiplier)
      }
      ReactorShape.WIDE_RT -> {
        val outer = Path().apply {
          addRoundRect(RectF(cx - rad * 1.55f, cy - rad * 0.68f, cx + rad * 1.55f, cy + rad * 0.68f), rad * 0.30f, rad * 0.30f, Path.Direction.CW)
        }
        NeonTubePainter.drawTintedArmorBody(g, outer, 0xEC061420.toInt(), 0xB80A2D3C.toInt())
        NeonTubePainter.drawNeonTube(g, outer, accent, Color.WHITE, subTube, scale, glowMultiplier)
        val inner = Path().apply {
          addRoundRect(RectF(cx - rad * 1.18f, cy - rad * 0.38f, cx + rad * 1.18f, cy + rad * 0.38f), rad * 0.20f, rad * 0.20f, Path.Direction.CW)
        }
        NeonTubePainter.drawNeonTube(g, inner, energyColor, Color.WHITE, subTube, scale, glowMultiplier)
        if (!isSleeping) NeonTubePainter.drawNeonDot(g, cx, cy, rad * 0.24f, energyColor, scale, glowMultiplier)
      }
      ReactorShape.STAR_CORE -> {
        val outer = Path().apply { addCircle(cx, cy, rad * 1.10f, Path.Direction.CW) }
        NeonTubePainter.drawTintedArmorBody(g, outer, 0xEC061420.toInt(), 0xB80A2D3C.toInt())
        NeonTubePainter.drawNeonTube(g, outer, accent, Color.WHITE, subTube, scale, glowMultiplier)
        val star = Path().apply {
          for (i in 0 until 10) {
            val a = Math.toRadians((i * 36.0) - 90.0)
            val sr = if (i % 2 == 0) rad * 0.88f else rad * 0.40f
            val sx = cx + cos(a).toFloat() * sr
            val sy = cy + sin(a).toFloat() * sr
            if (i == 0) moveTo(sx, sy) else lineTo(sx, sy)
          }
          close()
        }
        NeonTubePainter.drawNeonTube(g, star, energyColor, Color.WHITE, subTube * 0.85f, scale, glowMultiplier)
        if (!isSleeping) NeonTubePainter.drawNeonDot(g, cx, cy, rad * 0.22f, energyColor, scale, glowMultiplier)
      }
      ReactorShape.REACTOR_RED -> {
        val diamond =
          Path().apply {
            moveTo(cx, cy - rad * 1.18f)
            lineTo(cx + rad * 1.12f, cy)
            lineTo(cx, cy + rad * 1.18f)
            lineTo(cx - rad * 1.12f, cy)
            close()
          }
        NeonTubePainter.drawTintedArmorBody(g, diamond, CREST_DARK_CENTER, CREST_DARK_RIM)
        NeonTubePainter.drawNeonTube(g, diamond, accent, Color.WHITE, subTube, scale, glowMultiplier)
        NeonTubePainter.drawNeonDot(g, cx, cy, rad * 0.44f, energyColor, scale, glowMultiplier)
      }
      ReactorShape.CIRCLE -> {
        val outer = Path().apply { addCircle(cx, cy, rad * 1.08f, Path.Direction.CW) }
        NeonTubePainter.drawTintedArmorBody(g, outer, 0xEC061420.toInt(), 0xB80A2D3C.toInt())
        NeonTubePainter.drawNeonTube(g, outer, accent, Color.WHITE, subTube, scale, glowMultiplier)
        val coilPath = Path()
        for (k in 0 until 8) {
          val a = Math.toRadians(k * 45.0)
          coilPath.moveTo(cx + cos(a).toFloat() * rad * 0.54f, cy + sin(a).toFloat() * rad * 0.54f)
          coilPath.lineTo(cx + cos(a).toFloat() * rad * 0.98f, cy + sin(a).toFloat() * rad * 0.98f)
        }
        NeonTubePainter.drawMicroPanelSeams(g, coilPath, accent, scale, 0.38f)
        NeonTubePainter.drawNeonDot(g, cx, cy, rad * 0.42f, energyColor, scale, glowMultiplier)
      }
    }

    if (isCombatOverdrive && !isSleeping && frameIdx % 2 == 0) {
      val pulseRing = Path().apply { addCircle(cx, cy, rad * 1.55f, Path.Direction.CW) }
      NeonTubePainter.drawNeonTube(g, pulseRing, energyColor, Color.WHITE, subTube * 0.72f, scale, glowMultiplier)
    }
  }

  private fun drawFullSuitHelmet(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    chassis: ChassisType,
    primary: Int,
    accent: Int,
    energyColor: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    isBlinkFrame: Boolean,
    isSleeping: Boolean,
    isHappy: Boolean,
    isOverheat: Boolean,
  ) {
    val headTop = sy - u * (if (isSleeping) 0.87f else 0.92f)
    val headBot = sy - u * (if (isSleeping) 0.44f else 0.48f)
    val headCy = (headTop + headBot) * 0.5f
    val headHalfH = (headBot - headTop) * 0.5f
    val headHalfW = u * (if (chassis == ChassisType.HEAVY_BUSTER) 0.165f else 0.145f)

    val helmet =
      Path().apply {
        moveTo(cx, headTop)
        cubicTo(cx + headHalfW * 0.85f, headTop, cx + headHalfW * 1.06f, headCy - headHalfH * 0.30f, cx + headHalfW, headCy + headHalfH * 0.18f)
        lineTo(cx + headHalfW * 0.72f, headBot - headHalfH * 0.20f)
        lineTo(cx + headHalfW * 0.30f, headBot)
        lineTo(cx - headHalfW * 0.30f, headBot)
        lineTo(cx - headHalfW * 0.72f, headBot - headHalfH * 0.20f)
        lineTo(cx - headHalfW, headCy + headHalfH * 0.18f)
        cubicTo(cx - headHalfW * 1.06f, headCy - headHalfH * 0.30f, cx - headHalfW * 0.85f, headTop, cx, headTop)
        close()
      }
    drawArmorPlate(g, helmet, baseTube, scale, glowMultiplier, primary, accent)

    val plate =
      Path().apply {
        moveTo(cx - headHalfW * 0.38f, headTop + headHalfH * 0.24f)
        lineTo(cx - headHalfW * 0.18f, headTop + headHalfH * 0.46f)
        lineTo(cx + headHalfW * 0.18f, headTop + headHalfH * 0.46f)
        lineTo(cx + headHalfW * 0.38f, headTop + headHalfH * 0.24f)
        lineTo(cx + headHalfW * 0.72f, headCy - headHalfH * 0.14f)
        lineTo(cx + headHalfW * 0.62f, headCy + headHalfH * 0.38f)
        lineTo(cx + headHalfW * 0.26f, headBot - headHalfH * 0.16f)
        lineTo(cx - headHalfW * 0.26f, headBot - headHalfH * 0.16f)
        lineTo(cx - headHalfW * 0.62f, headCy + headHalfH * 0.38f)
        lineTo(cx - headHalfW * 0.72f, headCy - headHalfH * 0.14f)
        close()
      }
    NeonTubePainter.drawTintedArmorBody(
      g,
      plate,
      NeonTubePainter.deriveDarkCenterTint(accent, 0xDF),
      NeonTubePainter.deriveRimGlowTint(accent, 0xAA),
    )
    NeonTubePainter.drawNeonTube(g, plate, accent, Color.WHITE, baseTube * 0.74f, scale, glowMultiplier)

    val chin = Path().apply {
      moveTo(cx - headHalfW * 0.36f, headBot - headHalfH * 0.34f)
      lineTo(cx + headHalfW * 0.36f, headBot - headHalfH * 0.34f)
    }
    NeonTubePainter.drawMicroPanelSeams(g, chin, accent, scale, 0.38f)

    val isCombatOverdrive =
      state.currentAction == PetAction.PLAY ||
        state.currentAction == PetAction.GLARE ||
        reaction == PetReactionEffect.BODY_POKE
    drawHelmetEyes(
      g = g,
      cx = cx,
      headCy = headCy,
      headHalfW = headHalfW,
      headHalfH = headHalfH,
      fineTube = baseTube * 0.68f,
      scale = scale,
      glowMultiplier = glowMultiplier,
      energyColor = energyColor,
      isSleeping = isSleeping,
      isBlinkFrame = isBlinkFrame,
      isHappy = isHappy,
      isOverheat = isOverheat,
      isCombatOverdrive = isCombatOverdrive,
      frameIdx = frameIdx,
    )
  }

  private fun drawHelmetEyes(
    g: Canvas,
    cx: Float,
    headCy: Float,
    headHalfW: Float,
    headHalfH: Float,
    fineTube: Float,
    scale: Float,
    glowMultiplier: Float,
    energyColor: Int,
    isSleeping: Boolean,
    isBlinkFrame: Boolean,
    isHappy: Boolean,
    isOverheat: Boolean,
    isCombatOverdrive: Boolean,
    frameIdx: Int,
  ) {
    val eyeColor =
      when {
        isOverheat -> CRIMSON_ALERT
        isSleeping || isBlinkFrame -> SLEEP_DIM
        isCombatOverdrive && frameIdx % 2 == 0 -> Color.WHITE
        else -> energyColor
      }

    if (isSleeping || isBlinkFrame) {
      val slits = Path().apply {
        moveTo(cx - headHalfW * 0.56f, headCy - headHalfH * 0.04f)
        lineTo(cx - headHalfW * 0.16f, headCy)
        moveTo(cx + headHalfW * 0.16f, headCy)
        lineTo(cx + headHalfW * 0.56f, headCy - headHalfH * 0.04f)
      }
      NeonTubePainter.drawNeonTube(g, slits, eyeColor, Color.WHITE, fineTube * 0.85f, scale, glowMultiplier)
    } else if (isHappy) {
      val happyArcs = Path().apply {
        addArc(RectF(cx - headHalfW * 0.56f, headCy - headHalfH * 0.16f, cx - headHalfW * 0.14f, headCy + headHalfH * 0.16f), 190f, 160f)
        addArc(RectF(cx + headHalfW * 0.14f, headCy - headHalfH * 0.16f, cx + headHalfW * 0.56f, headCy + headHalfH * 0.16f), 190f, 160f)
      }
      NeonTubePainter.drawNeonTube(g, happyArcs, eyeColor, Color.WHITE, fineTube * 1.05f, scale, glowMultiplier)
    } else {
      val eyeH = if (isCombatOverdrive) headHalfH * 0.17f else headHalfH * 0.22f
      val leftEye =
        Path().apply {
          moveTo(cx - headHalfW * 0.58f, headCy - headHalfH * 0.10f)
          lineTo(cx - headHalfW * 0.15f, headCy - headHalfH * 0.02f)
          lineTo(cx - headHalfW * 0.20f, headCy - headHalfH * 0.02f + eyeH)
          lineTo(cx - headHalfW * 0.52f, headCy - headHalfH * 0.06f + eyeH)
          close()
        }
      val rightEye =
        Path().apply {
          moveTo(cx + headHalfW * 0.58f, headCy - headHalfH * 0.10f)
          lineTo(cx + headHalfW * 0.15f, headCy - headHalfH * 0.02f)
          lineTo(cx + headHalfW * 0.20f, headCy - headHalfH * 0.02f + eyeH)
          lineTo(cx + headHalfW * 0.52f, headCy - headHalfH * 0.06f + eyeH)
          close()
        }
      NeonTubePainter.drawNeonTube(g, leftEye, eyeColor, Color.WHITE, fineTube * 0.85f, scale, glowMultiplier)
      NeonTubePainter.drawNeonTube(g, rightEye, eyeColor, Color.WHITE, fineTube * 0.85f, scale, glowMultiplier)
      val hotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
      g.drawPath(leftEye, hotFill)
      g.drawPath(rightEye, hotFill)
    }
  }

  private fun drawThermalVentPuffs(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    scale: Float,
    glowMultiplier: Float,
    frameIdx: Int,
  ) {
    val rise = (frameIdx % 3) * u * 0.04f
    NeonTubePainter.drawNeonDot(g, cx - u * 0.32f, sy - u * 0.52f - rise, u * 0.024f, CRIMSON_ALERT, scale, glowMultiplier)
    NeonTubePainter.drawNeonDot(g, cx + u * 0.32f, sy - u * 0.52f - rise, u * 0.024f, CRIMSON_ALERT, scale, glowMultiplier)
  }

  private fun drawHappyStarkSparks(
    g: Canvas,
    cx: Float,
    sy: Float,
    u: Float,
    scale: Float,
    glowMultiplier: Float,
    energyColor: Int,
    frameIdx: Int,
  ) {
    val rise = (frameIdx % 3) * u * 0.035f
    NeonTubePainter.drawNeonDot(g, cx - u * 0.34f, sy - u * 0.62f - rise, u * 0.022f, energyColor, scale, glowMultiplier)
    NeonTubePainter.drawNeonDot(g, cx + u * 0.34f, sy - u * 0.58f - rise * 0.8f, u * 0.020f, energyColor, scale, glowMultiplier)
  }

  private fun drawArmorPlate(
    g: Canvas,
    path: Path,
    baseTube: Float,
    scale: Float,
    glowMultiplier: Float,
    primary: Int,
    accent: Int,
  ) {
    NeonTubePainter.drawTintedArmorBody(
      canvas = g,
      silhouettePath = path,
      centerColor = NeonTubePainter.deriveDarkCenterTint(primary, 0xE6),
      rimColor = NeonTubePainter.deriveRimGlowTint(primary, 0xB4),
    )
    NeonTubePainter.drawMicroPanelSeams(g, path, accent, scale, 0.30f)
    NeonTubePainter.drawNeonTube(
      canvas = g,
      path = path,
      tubeColor = primary,
      coreHintColor = accent,
      baseWidth = baseTube,
      scale = scale,
      glowMultiplier = glowMultiplier,
    )
  }

  private fun computeCellPulse(
    cellIndex: Int,
    cellCount: Int,
    frameIdx: Int,
    totalFrames: Int,
    inwardSurge: Boolean,
  ): Float {
    val safeCount = cellCount.coerceAtLeast(1)
    val safeFrames = totalFrames.coerceAtLeast(1)
    val phaseStep = (frameIdx % safeFrames).toFloat() / safeFrames.toFloat() * safeCount.toFloat()
    val targetIdx = if (inwardSurge) (safeCount - 1f) - phaseStep else phaseStep
    val dist = kotlin.math.abs(cellIndex.toFloat() - targetIdx)
    return (1.42f - dist * 0.34f).coerceIn(0.68f, 1.46f)
  }

  private fun buildLimbQuad(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    halfW1: Float,
    halfW2: Float,
  ): Path {
    val dx = x2 - x1
    val dy = y2 - y1
    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    return Path().apply {
      moveTo(x1 + nx * halfW1, y1 + ny * halfW1)
      lineTo(x1 - nx * halfW1, y1 - ny * halfW1)
      lineTo(x2 - nx * halfW2, y2 - ny * halfW2)
      lineTo(x2 + nx * halfW2, y2 + ny * halfW2)
      close()
    }
  }

  private fun resolveChassis(spec: NeonPetSpec): ChassisType {
    val raw = spec.chassisType.trim().uppercase(Locale.US)
    if (raw == "WINGED_BLEEDING_EDGE" || spec.earOrCrownStyle == "MK50_WINGED_FLAGSHIP") {
      return ChassisType.WINGED_BLEEDING_EDGE
    }
    return runCatching { ChassisType.valueOf(raw) }.getOrDefault(ChassisType.STANDARD_SLIM)
  }

  private fun resolveReactorShape(raw: String): ReactorShape {
    return runCatching { ReactorShape.valueOf(raw.trim().uppercase(Locale.US)) }
      .getOrDefault(ReactorShape.CIRCLE)
  }

  private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
    val t = ratio.coerceIn(0f, 1f)
    val inv = 1f - t
    return Color.argb(
      255,
      (Color.red(c1) * inv + Color.red(c2) * t).toInt(),
      (Color.green(c1) * inv + Color.green(c2) * t).toInt(),
      (Color.blue(c1) * inv + Color.blue(c2) * t).toInt(),
    )
  }
}
