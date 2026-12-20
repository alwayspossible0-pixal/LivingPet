// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * Powered by ALWAYS POSSIBLE — Resolution-proportional 3-layer universal wallpaper contrast canvas
 * adapter for transparent 2x2 (192x192) and 3x3 (256x256) full-bleed widgets:
 *  1) Soft dark ambient drop-shadow halo (`#B0000000` with `BlurMaskFilter`) directly behind strokes
 *  2) Crisp dark contour under-stroke (`#E607090E`, strokeWidth = primary + ~5f..6f scaled px)
 *  3) Vibrant neon outer glow + crisp primary/accent stroke + subtle white-hot inner core highlight
 *
 * When [universalContrast] is false (3x2 classic card / previews), calls delegate directly 1:1
 * to [delegate] with zero alteration.
 */
class ContrastCanvas(
  val delegate: Canvas,
  val universalContrast: Boolean = false,
  scaleFactor: Float = 1.0f,
) {

  private val scale = scaleFactor.coerceIn(0.67f, 4.0f)
  private val contourExtraPx = CONTOUR_EXTRA_BASE_PX * scale
  private val shadowBlurMask = BlurMaskFilter(4.5f * scale, BlurMaskFilter.Blur.NORMAL)
  private val neonGlowBlurMask = BlurMaskFilter(2.5f * scale, BlurMaskFilter.Blur.NORMAL)

  private val haloPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = HALO_COLOR
      maskFilter = shadowBlurMask
    }

  private val contourPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      color = CONTOUR_COLOR
      strokeJoin = Paint.Join.ROUND
      strokeCap = Paint.Cap.ROUND
    }

  private val outerGlowPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeJoin = Paint.Join.ROUND
      strokeCap = Paint.Cap.ROUND
      maskFilter = neonGlowBlurMask
    }

  private val primaryStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG)

  private val innerCorePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeJoin = Paint.Join.ROUND
      strokeCap = Paint.Cap.ROUND
      color = INNER_CORE_WHITE
    }

  fun save(): Int = delegate.save()

  fun restore() = delegate.restore()

  fun rotate(degrees: Float, px: Float, py: Float) = delegate.rotate(degrees, px, py)

  fun drawPath(path: Path, paint: Paint) {
    drawUniversal(paint) { p -> delegate.drawPath(path, p) }
  }

  fun drawCircle(cx: Float, cy: Float, radius: Float, paint: Paint) {
    drawUniversal(paint) { p -> delegate.drawCircle(cx, cy, radius, p) }
  }

  fun drawOval(oval: RectF, paint: Paint) {
    drawUniversal(paint) { p -> delegate.drawOval(oval, p) }
  }

  fun drawRoundRect(rect: RectF, rx: Float, ry: Float, paint: Paint) {
    drawUniversal(paint) { p -> delegate.drawRoundRect(rect, rx, ry, p) }
  }

  fun drawRect(rect: RectF, paint: Paint) {
    drawUniversal(paint) { p -> delegate.drawRect(rect, p) }
  }

  fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
    drawUniversal(paint) { p -> delegate.drawRect(left, top, right, bottom, p) }
  }

  fun drawArc(
    oval: RectF,
    startAngle: Float,
    sweepAngle: Float,
    useCenter: Boolean,
    paint: Paint,
  ) {
    drawUniversal(paint) { p -> delegate.drawArc(oval, startAngle, sweepAngle, useCenter, p) }
  }

  fun drawLine(startX: Float, startY: Float, stopX: Float, stopY: Float, paint: Paint) {
    drawUniversal(paint) { p -> delegate.drawLine(startX, startY, stopX, stopY, p) }
  }

  private inline fun drawUniversal(
    sourcePaint: Paint,
    drawStep: (Paint) -> Unit,
  ) {
    if (!universalContrast) {
      drawStep(sourcePaint)
      return
    }
    val alpha = Color.alpha(sourcePaint.color)
    if (alpha < 95) {
      drawStep(sourcePaint)
      return
    }

    val isFillOnly = sourcePaint.style == Paint.Style.FILL
    if (isFillOnly) {
      val isDarkInterior = isDarkFillColor(sourcePaint.color)
      // Layer 1: Soft dark ambient drop-shadow halo behind filled silhouette/eye
      haloPaint.style = Paint.Style.FILL_AND_STROKE
      haloPaint.strokeWidth = (if (isDarkInterior) 6.0f else 4.5f) * scale
      haloPaint.strokeCap = Paint.Cap.ROUND
      haloPaint.strokeJoin = Paint.Join.ROUND
      drawStep(haloPaint)

      // Layer 2: Crisp dark contour under-stroke hugging silhouette/feature
      contourPaint.style = Paint.Style.STROKE
      contourPaint.strokeWidth = contourExtraPx
      contourPaint.strokeCap = Paint.Cap.ROUND
      contourPaint.strokeJoin = Paint.Join.ROUND
      drawStep(contourPaint)

      // Layer 3: Subtle neon outer glow (for luminous filled accents) + original fill
      if (!isDarkInterior && !isPureWhiteColor(sourcePaint.color)) {
        val c = sourcePaint.color
        outerGlowPaint.strokeWidth = 2.8f * scale
        outerGlowPaint.strokeCap = Paint.Cap.ROUND
        outerGlowPaint.strokeJoin = Paint.Join.ROUND
        outerGlowPaint.color = Color.argb(120, Color.red(c), Color.green(c), Color.blue(c))
        drawStep(outerGlowPaint)
      }
      drawStep(sourcePaint)
      return
    }

    // STROKE / FILL_AND_STROKE 3-layer universal contrast stack
    val baseStroke = sourcePaint.strokeWidth.coerceAtLeast(2.2f * scale)
    val cap = sourcePaint.strokeCap
    val join = sourcePaint.strokeJoin

    // Layer 1: Soft dark ambient drop-shadow halo directly behind strokes
    haloPaint.style = Paint.Style.STROKE
    haloPaint.strokeWidth = baseStroke + (7.5f * scale)
    haloPaint.strokeCap = cap
    haloPaint.strokeJoin = join
    drawStep(haloPaint)

    // Layer 2: Crisp dark contour under-stroke (#E607090E, primary + ~5.5f*scale px)
    contourPaint.style = Paint.Style.STROKE
    contourPaint.strokeWidth = baseStroke + contourExtraPx
    contourPaint.strokeCap = cap
    contourPaint.strokeJoin = join
    drawStep(contourPaint)

    // Layer 3a: Vibrant neon outer glow
    val c = sourcePaint.color
    outerGlowPaint.strokeWidth = baseStroke * 1.48f
    outerGlowPaint.strokeCap = cap
    outerGlowPaint.strokeJoin = join
    outerGlowPaint.color = Color.argb(128, Color.red(c), Color.green(c), Color.blue(c))
    drawStep(outerGlowPaint)

    // Layer 3b: Crisp primary/accent stroke
    primaryStrokePaint.set(sourcePaint)
    primaryStrokePaint.strokeWidth = baseStroke
    drawStep(primaryStrokePaint)

    // Layer 3c: Subtle white-hot inner core highlight on top
    innerCorePaint.strokeWidth = (baseStroke * 0.36f).coerceIn(1.0f * scale, 2.4f * scale)
    innerCorePaint.strokeCap = cap
    innerCorePaint.strokeJoin = join
    drawStep(innerCorePaint)
  }

  private fun isDarkFillColor(color: Int): Boolean {
    return Color.red(color) <= 36 && Color.green(color) <= 36 && Color.blue(color) <= 36
  }

  private fun isPureWhiteColor(color: Int): Boolean {
    return Color.red(color) >= 240 && Color.green(color) >= 240 && Color.blue(color) >= 240
  }

  companion object {
    const val HALO_COLOR = 0xB0000000.toInt()
    const val CONTOUR_COLOR = 0xE607090E.toInt()
    const val INNER_CORE_WHITE = 0x96FFFFFF.toInt()
    const val CONTOUR_EXTRA_BASE_PX = 5.4f
  }
}
