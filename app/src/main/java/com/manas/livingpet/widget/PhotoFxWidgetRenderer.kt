// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import java.io.File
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
import com.manas.livingpet.core.PhotoFxMode

/**
 * Powered by ALWAYS POSSIBLE — Animated 6-frame Transparent Widget & Floated Overlay Renderer
 * for imported user Suit Photos across `NEON_ALPHA_FX`, `STARK_HOLOGRAM_FX`, and `HD_SUIT_HUD_FX`.
 * Anchors dead-center (`cx = safeW / 2f`, `cy = safeH / 2f`) at ~92% canvas fill with `alpha == 0` corners.
 */
object PhotoFxWidgetRenderer {

  private val basePhotoCache = LruCache<String, Bitmap>(12)

  fun evictCachedPath(path: String?) {
    if (path.isNullOrBlank()) return
    synchronized(basePhotoCache) {
      val snapshot = basePhotoCache.snapshot()
      snapshot.keys.filter { it.startsWith("$path|") }.forEach { basePhotoCache.remove(it) }
    }
  }

  fun clearCache() {
    synchronized(basePhotoCache) {
      basePhotoCache.evictAll()
    }
  }

  fun drawCustomPhotoSuitFrame(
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
    val cx = safeW / 2f
    val cy = safeH / 2f
    val unit = min(safeW, safeH) * 0.45f
    val scale = min(safeW, safeH) / 512f

    val fxMode =
      runCatching {
        PhotoFxMode.valueOf((spec.photoFxMode ?: spec.earOrCrownStyle).uppercase(Locale.US))
      }.getOrDefault(PhotoFxMode.NEON_ALPHA_FX)

    val baseBitmap = loadCachedSuitBitmap(spec.customPhotoPath, fxMode)
    if (baseBitmap == null || baseBitmap.isRecycled) {
      drawFallbackNoticeGlyph(targetCanvas, cx, cy, unit, scale, idx)
      return
    }

    val isReacting =
      reaction != PetReactionEffect.NONE ||
        state.currentAction == PetAction.PLAY ||
        state.currentAction == PetAction.EAT ||
        state.currentAction == PetAction.GLARE

    when (fxMode) {
      PhotoFxMode.NEON_ALPHA_FX ->
        renderNeonAlphaFx(
          targetCanvas = targetCanvas,
          baseBitmap = baseBitmap,
          safeW = safeW,
          safeH = safeH,
          cx = cx,
          cy = cy,
          unit = unit,
          scale = scale,
          wave = wave,
          idx = idx,
          isReacting = isReacting,
          state = state,
        )
      PhotoFxMode.STARK_HOLOGRAM_FX ->
        renderStarkHologramFx(
          targetCanvas = targetCanvas,
          baseBitmap = baseBitmap,
          safeW = safeW,
          safeH = safeH,
          cx = cx,
          cy = cy,
          unit = unit,
          scale = scale,
          wave = wave,
          idx = idx,
          count = count,
          isReacting = isReacting,
          batPct = batPct,
          tempC = tempC,
        )
      PhotoFxMode.HD_SUIT_HUD_FX ->
        renderHdSuitHudFx(
          targetCanvas = targetCanvas,
          baseBitmap = baseBitmap,
          safeW = safeW,
          safeH = safeH,
          cx = cx,
          cy = cy,
          unit = unit,
          scale = scale,
          wave = wave,
          idx = idx,
          count = count,
          isReacting = isReacting,
          reaction = reaction,
          batPct = batPct,
          tempC = tempC,
        )
    }
  }

  private fun renderNeonAlphaFx(
    targetCanvas: Canvas,
    baseBitmap: Bitmap,
    safeW: Int,
    safeH: Int,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    wave: Float,
    idx: Int,
    isReacting: Boolean,
    state: PetStateVector,
  ) {
    val breath = 1f + 0.025f * wave + (if (isReacting && idx % 2 == 1) 0.02f else 0f)
    val matrix = buildCenteredMatrix(baseBitmap, safeW, safeH, cx, cy, 0.90f * breath)

    // Subtle dark aura backdrop strictly in center for crisp light-wallpaper legibility
    val auraPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            cx,
            cy,
            unit * 0.96f,
            intArrayOf(0x9603060B.toInt(), 0x4403060B, Color.TRANSPARENT),
            floatArrayOf(0.42f, 0.78f, 0.98f),
            Shader.TileMode.CLAMP,
          )
      }
    targetCanvas.drawCircle(cx, cy, unit * 0.96f, auraPaint)

    // Overdrive neon flare or dormant sleep dimming
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        alpha = if (state.currentAction == PetAction.SLEEP) 175 else 255
      }
    targetCanvas.drawBitmap(baseBitmap, matrix, paint)

    if (isReacting) {
      val flareAlpha = if (idx % 2 == 0) 90 else 48
      val flarePaint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
          alpha = flareAlpha
          colorFilter = PorterDuffColorFilter(0xFF00F2FF.toInt(), PorterDuff.Mode.ADD)
        }
      targetCanvas.drawBitmap(baseBitmap, matrix, flarePaint)
    }

    // Subtle animated outer calibration ticks
    val tickPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * scale
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(if (isReacting) 210 else 130, 0, 242, 255)
      }
    val rotOffset = idx * 12f
    val orbitRect = RectF(cx - unit * 0.92f, cy - unit * 0.92f, cx + unit * 0.92f, cy + unit * 0.92f)
    targetCanvas.drawArc(orbitRect, -35f + rotOffset, 24f, false, tickPaint)
    targetCanvas.drawArc(orbitRect, 145f + rotOffset, 24f, false, tickPaint)
  }

  private fun renderStarkHologramFx(
    targetCanvas: Canvas,
    baseBitmap: Bitmap,
    safeW: Int,
    safeH: Int,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    wave: Float,
    idx: Int,
    count: Int,
    isReacting: Boolean,
    batPct: Int,
    tempC: Float,
  ) {
    val scanFrac = idx.toFloat() / count.toFloat()
    val bobY = -unit * 0.018f * wave

    // 1. Offscreen composite of cyan suit + scanlines
    val holoBmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
    val hc = Canvas(holoBmp)

    // Bottom projector emitter cone
    val baseY = cy + unit * 0.84f
    val beamTopY = cy - unit * 0.72f
    val beamPath =
      Path().apply {
        moveTo(cx - unit * 0.44f, baseY)
        lineTo(cx - unit * 0.86f, beamTopY)
        lineTo(cx + unit * 0.86f, beamTopY)
        lineTo(cx + unit * 0.44f, baseY)
        close()
      }
    hc.drawPath(
      beamPath,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader =
          LinearGradient(
            cx,
            baseY,
            cx,
            beamTopY,
            intArrayOf(0x5200F2FF, 0x1600F2FF, Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
          )
      },
    )

    // Centered processed hologram suit cutout
    val suitMatrix = buildCenteredMatrix(baseBitmap, safeW, safeH, cx, cy + bobY, 0.86f)
    hc.drawBitmap(baseBitmap, suitMatrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

    // 2px crisp scanline alpha modulation + laser scan boost
    val total = safeW * safeH
    val px = IntArray(total)
    holoBmp.getPixels(px, 0, safeW, 0, 0, safeW, safeH)
    val laserY = (cy - unit * 0.74f + scanFrac * (unit * 1.48f)).roundToInt()
    for (y in 0 until safeH) {
      val scanMod = if ((y / 2) % 2 == 1) 0.70f else 1.0f
      val laserBoost = if (abs(y - laserY) <= 4) 1.25f else 1.0f
      val row = y * safeW
      if (scanMod < 1.0f || laserBoost > 1.0f) {
        for (x in 0 until safeW) {
          val c = px[row + x]
          val a = (c ushr 24) and 0xFF
          if (a != 0) {
            val na = (a * scanMod * laserBoost).roundToInt().coerceIn(0, 255)
            px[row + x] = (na shl 24) or (c and 0x00FFFFFF)
          }
        }
      }
    }
    holoBmp.setPixels(px, 0, safeW, 0, 0, safeW, safeH)

    // Sweeping white-hot laser bar
    hc.drawLine(
      cx - unit * 0.74f,
      laserY.toFloat(),
      cx + unit * 0.74f,
      laserY.toFloat(),
      Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.0f * scale; color = Color.WHITE },
    )

    // Dark translucent outer halo for bright-wallpaper contrast
    runCatching {
      val mask = holoBmp.extractAlpha()
      targetCanvas.drawBitmap(
        mask,
        0f,
        0f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xB8020812.toInt()
          maskFilter = BlurMaskFilter(max(4f, 9f * scale), BlurMaskFilter.Blur.NORMAL)
        },
      )
      if (!mask.isRecycled) mask.recycle()
    }

    if (isReacting) {
      val off = max(1.5f, 2.2f * scale)
      targetCanvas.drawBitmap(
        holoBmp,
        -off,
        0f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          alpha = 72
          colorFilter = PorterDuffColorFilter(0xFF00FFFF.toInt(), PorterDuff.Mode.SRC_IN)
        },
      )
      targetCanvas.drawBitmap(
        holoBmp,
        off,
        0f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          alpha = 54
          colorFilter = PorterDuffColorFilter(0xFFFF0055.toInt(), PorterDuff.Mode.SRC_IN)
        },
      )
    }

    targetCanvas.drawBitmap(holoBmp, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    if (!holoBmp.isRecycled) holoBmp.recycle()

    // Tilted 3D Stark HUD rings + telemetry callouts
    drawHudRing(targetCanvas, cx, baseY, unit * 0.50f, unit * 0.08f, 0xFF00F2FF.toInt(), 2.0f * scale, idx * 15f)
    drawHudRing(targetCanvas, cx, cy, unit * 0.88f, unit * 0.24f, 0xAA40C4FF.toInt(), 1.4f * scale, -18f + idx * 10f)
    drawTelemetryTag(targetCanvas, cx - unit * 0.76f, cy - unit * 0.66f, "${batPct}%", 0xFF00F2FF.toInt(), scale)
    drawTelemetryTag(
      targetCanvas,
      cx + unit * 0.76f,
      cy - unit * 0.66f,
      String.format(Locale.US, "%.1f°C", tempC),
      0xFFFFB800.toInt(),
      scale,
      alignRight = true,
    )
  }

  private fun renderHdSuitHudFx(
    targetCanvas: Canvas,
    baseBitmap: Bitmap,
    safeW: Int,
    safeH: Int,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    wave: Float,
    idx: Int,
    count: Int,
    isReacting: Boolean,
    reaction: PetReactionEffect,
    batPct: Int,
    tempC: Float,
  ) {
    val bobY = -unit * 0.016f * wave

    // Tilted Stark HUD calibration ring behind full-color armor
    drawHudRing(targetCanvas, cx, cy + unit * 0.76f, unit * 0.62f, unit * 0.14f, 0xAA00F2FF.toInt(), 1.6f * scale, 0f)
    drawHudRing(targetCanvas, cx, cy, unit * 0.90f, unit * 0.30f, 0x88FFB800.toInt(), 1.4f * scale, 16f - idx * 8f)

    // Reactive shockwave pulse on tap / poke / feed
    if (isReacting) {
      val waveFrac = (idx.toFloat() / count.toFloat())
      val shockR = unit * (0.45f + waveFrac * 0.45f)
      val ringCol = if (reaction == PetReactionEffect.FEED) 0xFFFFB800.toInt() else 0xFF00F2FF.toInt()
      targetCanvas.drawCircle(
        cx,
        cy,
        shockR,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = 2.4f * scale
          color = Color.argb(((1f - waveFrac) * 200).roundToInt().coerceIn(32, 200), Color.red(ringCol), Color.green(ringCol), Color.blue(ringCol))
        },
      )
    }

    val matrix = buildCenteredMatrix(baseBitmap, safeW, safeH, cx, cy + bobY, 0.88f)
    // Soft dark contrast drop-shadow halo behind realistic cutout
    val auraPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            cx,
            cy,
            unit * 0.92f,
            intArrayOf(0x8804060A.toInt(), 0x3804060A, Color.TRANSPARENT),
            floatArrayOf(0.45f, 0.76f, 0.96f),
            Shader.TileMode.CLAMP,
          )
      }
    targetCanvas.drawCircle(cx, cy, unit * 0.92f, auraPaint)
    targetCanvas.drawBitmap(baseBitmap, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

    drawTelemetryTag(targetCanvas, cx - unit * 0.76f, cy - unit * 0.66f, "${batPct}%", 0xFF00F2FF.toInt(), scale)
    drawTelemetryTag(
      targetCanvas,
      cx + unit * 0.76f,
      cy - unit * 0.66f,
      String.format(Locale.US, "%.1f°C", tempC),
      0xFFFFB800.toInt(),
      scale,
      alignRight = true,
    )
  }

  private fun buildCenteredMatrix(
    bmp: Bitmap,
    safeW: Int,
    safeH: Int,
    cx: Float,
    cy: Float,
    fillFraction: Float,
  ): Matrix {
    val minEdge = min(safeW, safeH).toFloat() * fillFraction
    val bw = bmp.width.coerceAtLeast(1).toFloat()
    val bh = bmp.height.coerceAtLeast(1).toFloat()
    val s = min(minEdge / bw, minEdge / bh)
    val dw = bw * s
    val dh = bh * s
    return Matrix().apply {
      postScale(s, s)
      postTranslate(cx - dw / 2f, cy - dh / 2f)
    }
  }

  private fun drawHudRing(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    color: Int,
    strokeW: Float,
    tiltDeg: Float,
  ) {
    canvas.save()
    canvas.rotate(tiltDeg, cx, cy)
    val p =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeW
        this.color = color
      }
    canvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), p)
    canvas.restore()
  }

  private fun drawTelemetryTag(
    canvas: Canvas,
    x: Float,
    y: Float,
    text: String,
    color: Int,
    scale: Float,
    alignRight: Boolean = false,
  ) {
    val tp =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = max(9f, 15f * scale)
        typeface = Typeface.MONOSPACE
        textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
      }
    canvas.drawText(text, x, y, tp)
  }

  private fun drawFallbackNoticeGlyph(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    idx: Int,
  ) {
    val p =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * scale
        color = 0xFF00F2FF.toInt()
      }
    canvas.drawCircle(cx, cy, unit * (0.46f + 0.04f * (idx % 2)), p)
    canvas.drawCircle(cx, cy, unit * 0.18f, p)
  }

  private fun loadCachedSuitBitmap(path: String?, fxMode: PhotoFxMode): Bitmap? {
    if (path.isNullOrBlank()) return null
    val file = File(path)
    if (!file.exists() || !file.isFile) return null
    val key = "${file.absolutePath}|${file.lastModified()}|${fxMode.name}"
    val cached = synchronized(basePhotoCache) { basePhotoCache.get(key) }
    if (cached != null && !cached.isRecycled) return cached
    val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
    synchronized(basePhotoCache) {
      basePhotoCache.put(key, decoded)
    }
    return decoded
  }
}
