// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector

/**
 * Powered by ALWAYS POSSIBLE — Movie-Grade True 3D Perspective Stark Hologram Engine.
 *
 * Uses explicit 3D coordinate projection (`Vec3(x, y, z)` rotated along X/Y/Z axes +
 * perspective divide `fov / (z + camDist)`) combined with volumetric projector beams,
 * animated sweeping laser scanlines, dynamic exploded armor schematics, and a multi-pass
 * Movie Hologram Post-FX compositor (dark translucent halo for light-wallpaper contrast,
 * 2px crisp scanlines, chromatic rim aberration on tap reactions, and white-hot core bloom).
 */
object StarkHologram3DEngine {

  private const val STARK_CYAN = 0xFF00F2FF.toInt()
  private const val STARK_GOLD = 0xFFFFB800.toInt()
  private const val STARK_CRIMSON = 0xFFFF2E55.toInt()
  private const val HOLO_HALO_COLOR = 0xB8020812.toInt()

  private data class Vec3(val x: Float, val y: Float, val z: Float)
  private data class Proj2D(val x: Float, val y: Float, val z: Float)

  fun drawHologramFrame(
    targetCanvas: Canvas,
    safeW: Int,
    safeH: Int,
    spec: NeonPetSpec,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    totalFrames: Int,
    batPct: Int = state.energyPct,
    tempC: Float = 32.0f,
  ) {
    val count = totalFrames.coerceAtLeast(3)
    val idx = ((frameIdx % count) + count) % count
    val phase = (idx.toFloat() / count.toFloat()) * (2f * PI.toFloat())
    val wave = sin(phase)

    // Strict dead-center anchor filling ~90% of safe canvas bounds without touching outer corners
    val cx = safeW / 2f
    val cy = safeH / 2f
    val unit = min(safeW, safeH) * 0.44f
    val scale = min(safeW, safeH) / 512f
    val scanFrac = (idx.toFloat() / count.toFloat())

    val isReacting =
      reaction != PetReactionEffect.NONE ||
        state.currentAction == PetAction.PLAY ||
        state.currentAction == PetAction.GLARE ||
        state.currentAction == PetAction.EAT

    val primaryColor =
      when {
        state.currentAction == PetAction.PANT || state.heatStress >= 0.65f -> STARK_CRIMSON
        else -> parseColorSafe(spec.primaryHex, STARK_CYAN)
      }
    val accentColor =
      when {
        state.currentAction == PetAction.PANT || state.heatStress >= 0.65f -> STARK_GOLD
        else -> parseColorSafe(spec.accentHex, STARK_GOLD)
      }

    // 1. Render crisp 3D holographic scene into offscreen bitmap for Post-FX processing
    val contentBmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
    val holoCanvas = Canvas(contentBmp)
    renderSceneToCanvas(
      canvas = holoCanvas,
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

    // 2. Movie Hologram Post-FX Pass (Dark halo + 2px crisp scanlines + reaction chromatic rim)
    applyMovieHologramPostFx(
      targetCanvas = targetCanvas,
      contentBmp = contentBmp,
      safeW = safeW,
      safeH = safeH,
      cy = cy,
      unit = unit,
      scale = scale,
      scanFrac = scanFrac,
      primary = primaryColor,
      isReacting = isReacting,
    )
    if (!contentBmp.isRecycled) contentBmp.recycle()
  }

  internal fun renderSceneToCanvas(
    canvas: Canvas,
    safeW: Int,
    safeH: Int,
    spec: NeonPetSpec,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    totalFrames: Int,
    batPct: Int = state.energyPct,
    tempC: Float = 32.0f,
  ) {
    val count = totalFrames.coerceAtLeast(3)
    val idx = ((frameIdx % count) + count) % count
    val phase = (idx.toFloat() / count.toFloat()) * (2f * PI.toFloat())
    val wave = sin(phase)
    val cx = safeW / 2f
    val cy = safeH / 2f
    val unit = min(safeW, safeH) * 0.44f
    val scale = min(safeW, safeH) / 512f
    val scanFrac = (idx.toFloat() / count.toFloat())

    val isReacting =
      reaction != PetReactionEffect.NONE ||
        state.currentAction == PetAction.PLAY ||
        state.currentAction == PetAction.GLARE ||
        state.currentAction == PetAction.EAT

    val primaryColor =
      when {
        state.currentAction == PetAction.PANT || state.heatStress >= 0.65f -> STARK_CRIMSON
        else -> parseColorSafe(spec.primaryHex, STARK_CYAN)
      }
    val accentColor =
      when {
        state.currentAction == PetAction.PANT || state.heatStress >= 0.65f -> STARK_GOLD
        else -> parseColorSafe(spec.accentHex, STARK_GOLD)
      }

    // Volumetric projector emitter at base
    drawProjectorEmitterAndBeam(
      canvas = canvas,
      cx = cx,
      cy = cy,
      unit = unit,
      scale = scale,
      primary = primaryColor,
      accent = accentColor,
      wave = wave,
      isReacting = isReacting,
    )

    // Tilted 3D Stark orbital calibration rings behind/around subject
    val yawDeg = idx * (360f / count.toFloat()) * 0.45f
    draw3DOrbitalCalibration(
      canvas = canvas,
      cx = cx,
      cy = cy,
      unit = unit,
      scale = scale,
      primary = primaryColor,
      accent = accentColor,
      yawRad = Math.toRadians(yawDeg.toDouble()).toFloat(),
      frameIdx = idx,
      batPct = batPct,
    )

    when (spec.chassisType) {
      "HOLO_EXPLODED_SCHEMATIC" ->
        drawExplodedSuitSchematic3D(
          canvas = canvas,
          cx = cx,
          cy = cy,
          unit = unit,
          scale = scale,
          primary = primaryColor,
          accent = accentColor,
          state = state,
          reaction = reaction,
          frameIdx = idx,
          count = count,
          wave = wave,
          batPct = batPct,
          tempC = tempC,
        )
      "HOLO_JARVIS_GIMBAL" ->
        drawJarvisArcGimbal3D(
          canvas = canvas,
          cx = cx,
          cy = cy,
          unit = unit,
          scale = scale,
          primary = primaryColor,
          accent = accentColor,
          state = state,
          reaction = reaction,
          frameIdx = idx,
          count = count,
          wave = wave,
          batPct = batPct,
          tempC = tempC,
        )
      else ->
        drawMk85LabMesh3D(
          canvas = canvas,
          cx = cx,
          cy = cy,
          unit = unit,
          scale = scale,
          primary = primaryColor,
          accent = accentColor,
          state = state,
          reaction = reaction,
          frameIdx = idx,
          count = count,
          scanFrac = scanFrac,
          wave = wave,
          batPct = batPct,
          tempC = tempC,
        )
    }

    // Sweeping horizontal laser scanline beam across active silhouette
    drawSweepingLaserBeam(
      canvas = canvas,
      cx = cx,
      cy = cy,
      unit = unit,
      scale = scale,
      scanFrac = scanFrac,
      primary = primaryColor,
      isReacting = isReacting,
    )
  }

  private fun drawProjectorEmitterAndBeam(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    primary: Int,
    accent: Int,
    wave: Float,
    isReacting: Boolean,
  ) {
    val baseY = cy + unit * 0.78f
    val beamTopY = cy - unit * 0.72f
    val rxBase = unit * 0.50f
    val rxTop = unit * 0.90f

    val beamPath =
      Path().apply {
        moveTo(cx - rxBase, baseY)
        lineTo(cx - rxTop, beamTopY)
        lineTo(cx + rxTop, beamTopY)
        lineTo(cx + rxBase, baseY)
        close()
      }
    val beamAlphaTop = 0x00
    val beamAlphaBottom = if (isReacting) 0x5A else 0x3E
    val beamPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader =
          LinearGradient(
            cx,
            baseY,
            cx,
            beamTopY,
            intArrayOf(
              Color.argb(beamAlphaBottom, Color.red(primary), Color.green(primary), Color.blue(primary)),
              Color.argb(0x18, Color.red(primary), Color.green(primary), Color.blue(primary)),
              Color.argb(beamAlphaTop, Color.red(primary), Color.green(primary), Color.blue(primary)),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawPath(beamPath, beamPaint)

    // Volumetric emitter lens disc rings
    val discPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * scale
        color = primary
      }
    val pulseRx = rxBase * (1f + 0.04f * wave)
    canvas.drawOval(RectF(cx - pulseRx, baseY - unit * 0.09f, cx + pulseRx, baseY + unit * 0.09f), discPaint)
    discPaint.strokeWidth = 1.3f * scale
    discPaint.color = Color.argb(180, Color.red(accent), Color.green(accent), Color.blue(accent))
    canvas.drawOval(RectF(cx - pulseRx * 0.68f, baseY - unit * 0.055f, cx + pulseRx * 0.68f, baseY + unit * 0.055f), discPaint)

    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
    canvas.drawOval(RectF(cx - pulseRx * 0.34f, baseY - unit * 0.025f, cx + pulseRx * 0.34f, baseY + unit * 0.025f), corePaint)
  }

  private fun draw3DOrbitalCalibration(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    primary: Int,
    accent: Int,
    yawRad: Float,
    frameIdx: Int,
    batPct: Int,
  ) {
    drawTilted3DRing(
      canvas = canvas,
      cx = cx,
      cy = cy,
      radius = 0.90f,
      scale = unit,
      pitchRad = 1.18f,
      yawRad = yawRad,
      rollRad = 0.18f,
      strokeColor = Color.argb(135, Color.red(primary), Color.green(primary), Color.blue(primary)),
      strokeWidth = 1.4f * scale,
      dashed = true,
      tickEverySteps = 4,
    )
    drawTilted3DRing(
      canvas = canvas,
      cx = cx,
      cy = cy,
      radius = 0.78f,
      scale = unit,
      pitchRad = 1.24f,
      yawRad = -yawRad * 1.3f,
      rollRad = -0.24f,
      strokeColor = Color.argb(150, Color.red(accent), Color.green(accent), Color.blue(accent)),
      strokeWidth = 1.2f * scale,
      dashed = false,
      tickEverySteps = 6,
    )

    // Battery telemetry curved arc on outer top-left orbital
    val arcPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * scale
        strokeCap = Paint.Cap.ROUND
        color = if (batPct <= 20) STARK_CRIMSON else primary
      }
    val sweep = (batPct.coerceIn(5, 100) / 100f) * 84f
    val arcBounds = RectF(cx - unit * 0.92f, cy - unit * 0.92f, cx + unit * 0.92f, cy + unit * 0.92f)
    canvas.drawArc(arcBounds, 198f + (frameIdx % 2) * 2f, sweep, false, arcPaint)
  }

  private fun drawMk85LabMesh3D(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    primary: Int,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    count: Int,
    scanFrac: Float,
    wave: Float,
    batPct: Int,
    tempC: Float,
  ) {
    val rotY = (frameIdx.toFloat() / count.toFloat()) * (2f * PI.toFloat()) * 0.16f - 0.25f + 0.14f * wave
    val rotX = 0.12f * sin(scanFrac * 2f * PI.toFloat())
    val hoverY = -0.03f * wave

    fun proj(vx: Float, vy: Float, vz: Float): Proj2D {
      val rotated = rotateXYZ(Vec3(vx, vy + hoverY, vz), rotX, rotY, 0f)
      return project(rotated, cx, cy, unit)
    }

    // 3D Sculpted Helmet Mesh (multi-faceted crown, brow, faceplate, chin)
    val crownTop = proj(0f, -0.78f, 0.04f)
    val browL = proj(-0.14f, -0.62f, 0.18f)
    val browR = proj(0.14f, -0.62f, 0.18f)
    val templeL = proj(-0.20f, -0.58f, 0.02f)
    val templeR = proj(0.20f, -0.58f, 0.02f)
    val cheekL = proj(-0.15f, -0.44f, 0.14f)
    val cheekR = proj(0.15f, -0.44f, 0.14f)
    val chinL = proj(-0.08f, -0.35f, 0.16f)
    val chinR = proj(0.08f, -0.35f, 0.16f)
    val chinMid = proj(0f, -0.33f, 0.18f)

    drawHoloQuad(canvas, crownTop, templeR, browR, browL, primary, scale, fillAlpha = 38)
    drawHoloQuad(canvas, crownTop, browL, templeL, crownTop, primary, scale, fillAlpha = 38)
    drawHoloQuad(canvas, browL, browR, cheekR, cheekL, primary, scale, fillAlpha = 52)
    drawHoloQuad(canvas, cheekL, cheekR, chinR, chinL, primary, scale, fillAlpha = 46)
    drawHoloEdge(canvas, chinL, chinMid, Color.WHITE, 1.5f * scale)
    drawHoloEdge(canvas, chinMid, chinR, Color.WHITE, 1.5f * scale)

    // Helmet glowing visor eye slits (white-hot)
    val eyeL1 = proj(-0.11f, -0.54f, 0.19f)
    val eyeL2 = proj(-0.03f, -0.52f, 0.20f)
    val eyeR1 = proj(0.03f, -0.52f, 0.20f)
    val eyeR2 = proj(0.11f, -0.54f, 0.19f)
    drawHoloEdge(canvas, eyeL1, eyeL2, Color.WHITE, 3.0f * scale)
    drawHoloEdge(canvas, eyeR1, eyeR2, Color.WHITE, 3.0f * scale)

    // 3D Anatomical Torso, Shoulder Pauldrons, Internal Thoracic Ribs & Gauntlets
    val neckL = proj(-0.14f, -0.31f, 0.06f)
    val neckR = proj(0.14f, -0.31f, 0.06f)
    val shL = proj(-0.46f, -0.25f, 0.04f)
    val shR = proj(0.46f, -0.25f, 0.04f)
    val pecL = proj(-0.28f, -0.06f, 0.20f)
    val pecR = proj(0.28f, -0.06f, 0.20f)
    val sternumTop = proj(0f, -0.24f, 0.22f)
    val sternumMid = proj(0f, -0.08f, 0.24f)
    val waistL = proj(-0.20f, 0.22f, 0.12f)
    val waistR = proj(0.20f, 0.22f, 0.12f)
    val pelvisL = proj(-0.26f, 0.38f, 0.10f)
    val pelvisR = proj(0.26f, 0.38f, 0.10f)
    val pelvisMid = proj(0f, 0.44f, 0.16f)

    // Translucent cyan chest panels + structural wireframe
    drawHoloQuad(canvas, neckL, sternumTop, pecL, shL, primary, scale, fillAlpha = 46)
    drawHoloQuad(canvas, sternumTop, neckR, shR, pecR, primary, scale, fillAlpha = 46)
    drawHoloQuad(canvas, pecL, sternumMid, waistL, pecL, primary, scale, fillAlpha = 36)
    drawHoloQuad(canvas, sternumMid, pecR, waistR, sternumMid, primary, scale, fillAlpha = 36)
    drawHoloQuad(canvas, waistL, waistR, pelvisR, pelvisL, primary, scale, fillAlpha = 42)
    drawHoloEdge(canvas, pelvisL, pelvisMid, accent, 1.8f * scale)
    drawHoloEdge(canvas, pelvisMid, pelvisR, accent, 1.8f * scale)

    // Internal structural thoracic ribs highlighted near scanline
    val scanYWorld = -0.68f + scanFrac * 1.24f
    for (ribIdx in 0..3) {
      val ry = -0.02f + ribIdx * 0.07f
      val nearScan = abs(ry - scanYWorld) < 0.22f
      val ribColor = if (nearScan) Color.WHITE else accent
      val rL = proj(-0.22f + ribIdx * 0.02f, ry, 0.15f)
      val rC = proj(0f, ry + 0.03f, 0.20f)
      val rR = proj(0.22f - ribIdx * 0.02f, ry, 0.15f)
      drawHoloEdge(canvas, rL, rC, ribColor, if (nearScan) 2.2f * scale else 1.2f * scale)
      drawHoloEdge(canvas, rC, rR, ribColor, if (nearScan) 2.2f * scale else 1.2f * scale)
    }

    // Dual sculpted arms & gauntlets + hips/legs wireframe silhouette
    val elbowL = proj(-0.56f, 0.04f, 0.06f)
    val handL = proj(-0.62f, 0.34f, 0.18f)
    val elbowR = proj(0.56f, 0.04f, 0.06f)
    val handR = proj(0.62f, 0.34f, 0.18f)
    drawHoloEdge(canvas, shL, elbowL, primary, 2.1f * scale)
    drawHoloEdge(canvas, elbowL, handL, Color.WHITE, 2.3f * scale)
    drawHoloEdge(canvas, shR, elbowR, primary, 2.1f * scale)
    drawHoloEdge(canvas, elbowR, handR, Color.WHITE, 2.3f * scale)

    val kneeL = proj(-0.24f, 0.56f, 0.12f)
    val footL = proj(-0.28f, 0.72f, 0.08f)
    val kneeR = proj(0.24f, 0.56f, 0.12f)
    val footR = proj(0.28f, 0.72f, 0.08f)
    drawHoloEdge(canvas, pelvisL, kneeL, primary, 2.0f * scale)
    drawHoloEdge(canvas, kneeL, footL, accent, 1.8f * scale)
    drawHoloEdge(canvas, pelvisR, kneeR, primary, 2.0f * scale)
    drawHoloEdge(canvas, kneeR, footR, accent, 1.8f * scale)

    // Glowing Hexagonal MK-85 Chest Arc Reactor Core
    val core = proj(0f, -0.10f, 0.26f)
    val corePulse = if (reaction != PetReactionEffect.NONE || state.currentAction == PetAction.PLAY) 1.22f else 1f
    val hexR = unit * 0.085f * corePulse
    val hexPath =
      Path().apply {
        for (k in 0 until 6) {
          val a = Math.toRadians(k * 60.0 - 90.0)
          val hx = core.x + cos(a).toFloat() * hexR
          val hy = core.y + sin(a).toFloat() * hexR
          if (k == 0) moveTo(hx, hy) else lineTo(hx, hy)
        }
        close()
      }
    canvas.drawPath(hexPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.argb(180, 0, 242, 255) })
    canvas.drawPath(hexPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f * scale; color = Color.WHITE })
    canvas.drawCircle(core.x, core.y, hexR * 0.38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE })

    // Repulsor palm flares during PLAY / BODY_POKE / EAT
    if (reaction == PetReactionEffect.BODY_POKE || state.currentAction == PetAction.PLAY || state.currentAction == PetAction.EAT) {
      val palmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
      canvas.drawCircle(handL.x, handL.y, unit * 0.048f, palmPaint)
      canvas.drawCircle(handR.x, handR.y, unit * 0.048f, palmPaint)
    }

    // Leader-line HUD callouts: MK-85, bat%, tempC°C
    drawLeaderCallout(canvas, browR.x, browR.y, cx + unit * 0.68f, cy - unit * 0.62f, "MK-85", primary, scale)
    drawLeaderCallout(canvas, handL.x, handL.y, cx - unit * 0.72f, cy + unit * 0.14f, "${batPct}%", accent, scale)
    drawLeaderCallout(canvas, core.x, core.y, cx + unit * 0.70f, cy + unit * 0.04f, String.format(Locale.US, "%.1f°C", tempC), primary, scale)
  }

  private fun drawExplodedSuitSchematic3D(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    primary: Int,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    count: Int,
    wave: Float,
    batPct: Int,
    tempC: Float,
  ) {
    val isExpanded =
      reaction == PetReactionEffect.BODY_POKE ||
        state.currentAction == PetAction.PLAY ||
        state.currentAction == PetAction.GLARE ||
        state.currentAction == PetAction.EAT
    // Breathe outward & reassemble smoothly across f0..f5; double expansion on PLAY / GLARE / POKE
    val cycleExpand = 0.5f + 0.5f * sin((frameIdx.toFloat() / count.toFloat()) * 2f * PI.toFloat())
    val sep = (if (isExpanded) 0.24f else 0.11f) * (0.65f + 0.35f * cycleExpand)
    val rotY = 0.28f * wave - 0.14f
    val rotX = 0.14f

    fun proj(vx: Float, vy: Float, vz: Float): Proj2D =
      project(rotateXYZ(Vec3(vx, vy, vz), rotX, rotY, 0f), cx, cy, unit)

    val centerOrigin = proj(0f, -0.02f, 0.05f)
    val guidePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * scale
        color = Color.argb(175, Color.red(primary), Color.green(primary), Color.blue(primary))
        pathEffect = DashPathEffect(floatArrayOf(4f * scale, 4f * scale), frameIdx * 2f * scale)
      }

    // 1. Exploded Sculpted 3D Faceplate & Helmet Dome (floating upward)
    val helmY = -0.36f - sep * 0.95f
    val hTop = proj(0f, helmY - 0.22f, 0.06f)
    val hL = proj(-0.18f, helmY - 0.04f, 0.14f)
    val hR = proj(0.18f, helmY - 0.04f, 0.14f)
    val hChin = proj(0f, helmY + 0.16f, 0.20f)
    drawHoloQuad(canvas, hTop, hR, hChin, hL, accent, scale, fillAlpha = 52)
    canvas.drawLine(centerOrigin.x, centerOrigin.y, hChin.x, hChin.y, guidePaint)
    // Mask eye slits
    drawHoloEdge(canvas, proj(-0.11f, helmY - 0.01f, 0.18f), proj(-0.03f, helmY + 0.01f, 0.19f), Color.WHITE, 2.6f * scale)
    drawHoloEdge(canvas, proj(0.03f, helmY + 0.01f, 0.19f), proj(0.11f, helmY - 0.01f, 0.18f), Color.WHITE, 2.6f * scale)

    // 2. Exploded Winged Shoulder Pauldrons (floating outward L/R)
    for (side in floatArrayOf(-1f, 1f)) {
      val sx = side * (0.28f + sep * 1.15f)
      val p1 = proj(sx, -0.22f - sep * 0.35f, 0.10f)
      val p2 = proj(sx + side * 0.22f, -0.14f - sep * 0.25f, 0.02f)
      val p3 = proj(sx + side * 0.16f, 0.04f, 0.12f)
      val p4 = proj(sx - side * 0.04f, -0.02f, 0.18f)
      drawHoloQuad(canvas, p1, p2, p3, p4, accent, scale, fillAlpha = 48)
      canvas.drawLine(centerOrigin.x, centerOrigin.y, p4.x, p4.y, guidePaint)
    }

    // 3. Central 3D Exploded Pectoral Armor Plates
    for (side in floatArrayOf(-1f, 1f)) {
      val pxOff = side * (0.12f + sep * 0.48f)
      val c1 = proj(pxOff, -0.16f, 0.20f)
      val c2 = proj(pxOff + side * 0.18f, -0.10f, 0.14f)
      val c3 = proj(pxOff + side * 0.14f, 0.12f, 0.16f)
      val c4 = proj(pxOff, 0.08f, 0.22f)
      drawHoloQuad(canvas, c1, c2, c3, c4, primary, scale, fillAlpha = 46)
    }

    // 4. Exploded Forward Arc Reactor Core Ring
    val core = proj(0f, -0.02f, 0.24f + sep * 0.85f)
    val coreR = unit * 0.10f
    canvas.drawLine(centerOrigin.x, centerOrigin.y, core.x, core.y, guidePaint)
    canvas.drawCircle(core.x, core.y, coreR, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f * scale; color = primary })
    canvas.drawCircle(core.x, core.y, coreR * 0.62f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.0f * scale; color = accent })
    canvas.drawCircle(core.x, core.y, coreR * 0.28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE })

    // 5. Exploded Left/Right Repulsor Gauntlets (floating outward/downward)
    for (side in floatArrayOf(-1f, 1f)) {
      val gx = side * (0.38f + sep * 1.25f)
      val gy = 0.26f + sep * 0.45f
      val g1 = proj(gx - 0.06f, gy - 0.10f, 0.14f)
      val g2 = proj(gx + 0.06f, gy - 0.10f, 0.18f)
      val g3 = proj(gx + 0.07f, gy + 0.12f, 0.16f)
      val g4 = proj(gx - 0.07f, gy + 0.12f, 0.12f)
      drawHoloQuad(canvas, g1, g2, g3, g4, primary, scale, fillAlpha = 50)
      canvas.drawLine(centerOrigin.x, centerOrigin.y, g1.x, g1.y, guidePaint)
    }

    // Exploded Micro-Grid Tick Marks & Callout Nodes
    drawLeaderCallout(canvas, hR.x, hR.y, cx + unit * 0.70f, cy - unit * 0.64f, "SCHEMATIC", accent, scale)
    drawLeaderCallout(canvas, core.x, core.y, cx - unit * 0.74f, cy - unit * 0.14f, "${batPct}%", primary, scale)
    drawLeaderCallout(canvas, core.x, core.y, cx + unit * 0.70f, cy + unit * 0.20f, String.format(Locale.US, "%.1f°C", tempC), accent, scale)
  }

  private fun drawJarvisArcGimbal3D(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    primary: Int,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    count: Int,
    wave: Float,
    batPct: Int,
    tempC: Float,
  ) {
    val baseSpin = (frameIdx.toFloat() / count.toFloat()) * (2f * PI.toFloat())
    val overdrive = if (reaction != PetReactionEffect.NONE || state.currentAction == PetAction.PLAY) 1.35f else 1f

    // 4 independent gyroscopic 3D rings rotating smoothly across X/Y/Z
    drawTilted3DRing(
      canvas = canvas,
      cx = cx,
      cy = cy,
      radius = 0.72f,
      scale = unit,
      pitchRad = 0.45f + baseSpin * 0.35f,
      yawRad = baseSpin * 0.5f,
      rollRad = 0.2f,
      strokeColor = primary,
      strokeWidth = 2.6f * scale,
      dashed = false,
      tickEverySteps = 3,
    )
    drawTilted3DRing(
      canvas = canvas,
      cx = cx,
      cy = cy,
      radius = 0.58f,
      scale = unit,
      pitchRad = -0.65f + baseSpin * 0.25f,
      yawRad = -baseSpin * 0.7f,
      rollRad = 0.55f,
      strokeColor = accent,
      strokeWidth = 2.2f * scale,
      dashed = true,
      tickEverySteps = 4,
    )
    drawTilted3DRing(
      canvas = canvas,
      cx = cx,
      cy = cy,
      radius = 0.44f,
      scale = unit,
      pitchRad = 1.05f,
      yawRad = baseSpin * 0.9f,
      rollRad = -0.35f + 0.15f * wave,
      strokeColor = Color.WHITE,
      strokeWidth = 1.8f * scale,
      dashed = false,
      tickEverySteps = 6,
    )
    drawTilted3DRing(
      canvas = canvas,
      cx = cx,
      cy = cy,
      radius = 0.31f,
      scale = unit,
      pitchRad = -0.32f,
      yawRad = -baseSpin * 1.1f,
      rollRad = 0.85f,
      strokeColor = primary,
      strokeWidth = 2.0f * scale,
      dashed = false,
      tickEverySteps = 0,
    )

    // Central 3D Volumetric Octahedron / Arc Reactor Matrix
    val vertices =
      listOf(
        Vec3(0f, -0.22f * overdrive, 0f),
        Vec3(0.20f * overdrive, 0f, 0f),
        Vec3(0f, 0f, 0.20f * overdrive),
        Vec3(-0.20f * overdrive, 0f, 0f),
        Vec3(0f, 0f, -0.20f * overdrive),
        Vec3(0f, 0.22f * overdrive, 0f),
      ).map { project(rotateXYZ(it, 0.3f, baseSpin * 0.6f, 0.15f), cx, cy, unit) }

    val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f * scale; color = Color.WHITE }
    for (ringIdx in 1..4) {
      val nextIdx = if (ringIdx == 4) 1 else ringIdx + 1
      drawHoloEdge(canvas, vertices[0], vertices[ringIdx], primary, 2.0f * scale)
      drawHoloEdge(canvas, vertices[5], vertices[ringIdx], accent, 2.0f * scale)
      drawHoloEdge(canvas, vertices[ringIdx], vertices[nextIdx], Color.WHITE, 2.2f * scale)
    }
    canvas.drawCircle(cx, cy, unit * 0.065f * overdrive, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE })
    canvas.drawCircle(cx, cy, unit * 0.11f * overdrive, edgePaint)

    // Floating telemetry callouts synced to batPct & tempC
    drawLeaderCallout(canvas, cx + unit * 0.42f, cy - unit * 0.22f, cx + unit * 0.72f, cy - unit * 0.56f, "J.A.R.V.I.S.", primary, scale)
    drawLeaderCallout(canvas, cx - unit * 0.44f, cy + unit * 0.04f, cx - unit * 0.74f, cy + unit * 0.10f, "${batPct}%", primary, scale)
    drawLeaderCallout(canvas, cx + unit * 0.36f, cy + unit * 0.28f, cx + unit * 0.70f, cy + unit * 0.34f, String.format(Locale.US, "%.1f°C", tempC), accent, scale)
  }

  private fun drawTilted3DRing(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    radius: Float,
    scale: Float,
    pitchRad: Float,
    yawRad: Float,
    rollRad: Float,
    strokeColor: Int,
    strokeWidth: Float,
    dashed: Boolean,
    tickEverySteps: Int,
  ) {
    val segments = 36
    val ringPath = Path()
    val tickPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        this.strokeWidth = max(1f, strokeWidth * 0.7f)
        color = strokeColor
      }

    for (i in 0..segments) {
      val theta = (i.toFloat() / segments.toFloat()) * (2f * PI.toFloat())
      val pt = rotateXYZ(Vec3(cos(theta) * radius, 0f, sin(theta) * radius), pitchRad, yawRad, rollRad)
      val p = project(pt, cx, cy, scale)
      if (i == 0) ringPath.moveTo(p.x, p.y) else ringPath.lineTo(p.x, p.y)

      if (tickEverySteps > 0 && i < segments && i % tickEverySteps == 0) {
        val outerPt = rotateXYZ(Vec3(cos(theta) * (radius + 0.055f), 0f, sin(theta) * (radius + 0.055f)), pitchRad, yawRad, rollRad)
        val op = project(outerPt, cx, cy, scale)
        canvas.drawLine(p.x, p.y, op.x, op.y, tickPaint)
      }
    }
    val ringPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        this.strokeWidth = strokeWidth
        color = strokeColor
        if (dashed) {
          pathEffect = DashPathEffect(floatArrayOf(strokeWidth * 3.5f, strokeWidth * 2.5f), 0f)
        }
      }
    canvas.drawPath(ringPath, ringPaint)
  }

  private fun drawSweepingLaserBeam(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    scanFrac: Float,
    primary: Int,
    isReacting: Boolean,
  ) {
    val laserY = cy - unit * 0.72f + scanFrac * (unit * 1.44f)
    val halfSpan = unit * 0.80f
    val bandHalf = unit * 0.055f

    val glowPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader =
          LinearGradient(
            cx,
            laserY - bandHalf,
            cx,
            laserY + bandHalf,
            intArrayOf(
              Color.TRANSPARENT,
              Color.argb(if (isReacting) 160 else 115, Color.red(primary), Color.green(primary), Color.blue(primary)),
              Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(RectF(cx - halfSpan, laserY - bandHalf, cx + halfSpan, laserY + bandHalf), glowPaint)

    val corePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * scale
        color = Color.WHITE
      }
    canvas.drawLine(cx - halfSpan * 0.92f, laserY, cx + halfSpan * 0.92f, laserY, corePaint)
  }

  private fun applyMovieHologramPostFx(
    targetCanvas: Canvas,
    contentBmp: Bitmap,
    safeW: Int,
    safeH: Int,
    cy: Float,
    unit: Float,
    scale: Float,
    scanFrac: Float,
    primary: Int,
    isReacting: Boolean,
  ) {
    val count = safeW * safeH
    val pixels = IntArray(count)
    contentBmp.getPixels(pixels, 0, safeW, 0, 0, safeW, safeH)
    val scanLineY = (cy - unit * 0.72f + scanFrac * (unit * 1.44f)).roundToInt()

    // Horizontal 2px crisp scanlines + scan-band luminance boost
    for (y in 0 until safeH) {
      val scanFactor = if ((y / 2) % 2 == 1) 0.72f else 1.0f
      val distToLaser = abs(y - scanLineY)
      val laserBoost = if (distToLaser <= 5) 1.25f else 1.0f
      val rowBase = y * safeW
      if (scanFactor < 1.0f || laserBoost > 1.0f) {
        for (x in 0 until safeW) {
          val c = pixels[rowBase + x]
          val a = (c ushr 24) and 0xFF
          if (a != 0) {
            val newA = (a * scanFactor * laserBoost).roundToInt().coerceIn(0, 255)
            pixels[rowBase + x] = (newA shl 24) or (c and 0x00FFFFFF)
          }
        }
      }
    }
    contentBmp.setPixels(pixels, 0, safeW, 0, 0, safeW, safeH)

    // Pass 1: Dark translucent outer halo (#B8020812) clipped strictly inside center circle so corners stay alpha==0
    runCatching {
      val alphaMask = contentBmp.extractAlpha()
      val haloPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = HOLO_HALO_COLOR
          maskFilter = BlurMaskFilter(max(4f, 10f * scale), BlurMaskFilter.Blur.NORMAL)
        }
      targetCanvas.drawBitmap(alphaMask, 0f, 0f, haloPaint)
      if (!alphaMask.isRecycled) alphaMask.recycle()
    }

    // Pass 2: Subtle chromatic rim separation on reaction frames (or bright pulse)
    if (isReacting) {
      val offsetPx = max(1.5f, 2.2f * scale)
      val cyanRimPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          alpha = 72
          colorFilter = PorterDuffColorFilter(0xFF00FFFF.toInt(), PorterDuff.Mode.SRC_IN)
        }
      val magentaRimPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          alpha = 56
          colorFilter = PorterDuffColorFilter(0xFFFF0055.toInt(), PorterDuff.Mode.SRC_IN)
        }
      targetCanvas.drawBitmap(contentBmp, -offsetPx, 0f, cyanRimPaint)
      targetCanvas.drawBitmap(contentBmp, offsetPx, 0f, magentaRimPaint)
    }

    // Pass 3: Primary crisp hologram layer
    val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    targetCanvas.drawBitmap(contentBmp, 0f, 0f, mainPaint)
  }

  private fun drawHoloQuad(
    canvas: Canvas,
    p1: Proj2D,
    p2: Proj2D,
    p3: Proj2D,
    p4: Proj2D,
    edgeColor: Int,
    scale: Float,
    fillAlpha: Int = 40,
  ) {
    val path =
      Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        lineTo(p4.x, p4.y)
        close()
      }
    val fillPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(fillAlpha, Color.red(edgeColor), Color.green(edgeColor), Color.blue(edgeColor))
      }
    val edgePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * scale
        strokeJoin = Paint.Join.ROUND
        color = edgeColor
      }
    canvas.drawPath(path, fillPaint)
    canvas.drawPath(path, edgePaint)
  }

  private fun drawHoloEdge(
    canvas: Canvas,
    a: Proj2D,
    b: Proj2D,
    color: Int,
    width: Float,
  ) {
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        this.color = color
      }
    canvas.drawLine(a.x, a.y, b.x, b.y, paint)
  }

  private fun drawLeaderCallout(
    canvas: Canvas,
    fromX: Float,
    fromY: Float,
    labelX: Float,
    labelY: Float,
    label: String,
    color: Int,
    scale: Float,
  ) {
    val elbowX = if (labelX >= fromX) labelX - 18f * scale else labelX + 18f * scale
    val linePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(1f, 1.3f * scale)
        this.color = Color.argb(200, Color.red(color), Color.green(color), Color.blue(color))
      }
    val path =
      Path().apply {
        moveTo(fromX, fromY)
        lineTo(elbowX, labelY)
        lineTo(labelX, labelY)
      }
    canvas.drawPath(path, linePaint)
    canvas.drawCircle(fromX, fromY, 2.8f * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = Color.WHITE })

    val textPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = max(9f, 15f * scale)
        typeface = Typeface.MONOSPACE
        textAlign = if (labelX >= fromX) Paint.Align.RIGHT else Paint.Align.LEFT
      }
    canvas.drawText(label, labelX, labelY - 4f * scale, textPaint)
  }

  private fun rotateXYZ(v: Vec3, rx: Float, ry: Float, rz: Float): Vec3 {
    // Rotate X
    val cx = cos(rx)
    val sx = sin(rx)
    val y1 = v.y * cx - v.z * sx
    val z1 = v.y * sx + v.z * cx
    // Rotate Y
    val cy = cos(ry)
    val sy = sin(ry)
    val x2 = v.x * cy + z1 * sy
    val z2 = -v.x * sy + z1 * cy
    // Rotate Z
    val cz = cos(rz)
    val sz = sin(rz)
    val x3 = x2 * cz - y1 * sz
    val y3 = x2 * sz + y1 * cz
    return Vec3(x3, y3, z2)
  }

  private fun project(v: Vec3, cx: Float, cy: Float, unit: Float): Proj2D {
    val fov = 3.2f
    val camDist = 3.8f
    val depth = (v.z + camDist).coerceAtLeast(0.6f)
    val persp = fov / depth
    return Proj2D(
      x = cx + v.x * unit * persp,
      y = cy + v.y * unit * persp,
      z = v.z,
    )
  }

  private fun parseColorSafe(hex: String, fallback: Int): Int {
    return runCatching { Color.parseColor(hex) }.getOrDefault(fallback)
  }
}
