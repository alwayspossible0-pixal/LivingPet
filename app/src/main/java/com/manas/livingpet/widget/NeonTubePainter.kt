// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * Powered by ALWAYS POSSIBLE — 5-Layer Multi-Tube Neon Glass Vector Engine engineered for
 * ultra-crisp legibility across AMOLED black, patterned, grey, and bright white wallpapers:
 *  - Dark Tinted Metallic Interior Gradient (`drawTintedArmorBody`) with strictly transparent exterior
 *  - Subtle Technical Micro-Panel Seams (`drawMicroPanelSeams`, 28%–38% alpha)
 *  - 4-Pass Glass Neon Tube Stroke (`drawNeonTube`):
 *      1) Universal Contrast Under-Contour (`#E605060A`, `baseWidth + 5.5f * scale`)
 *      2) Wide Outer Neon Bloom (`55%` alpha, `baseWidth * 3.4f`, `BlurMaskFilter`)
 *      3) Primary Saturated Glass Tube (`100%` alpha, `baseWidth * 1.15f`)
 *      4) White-Hot Filament Core (`#EBFFFFFF` blended 20% toward tube color, `baseWidth * 0.38f`)
 */
object NeonTubePainter {

  private const val UNDER_CONTOUR_COLOR = 0xE605060A.toInt()
  private const val WHITE_HOT_BASE = 0xEBFFFFFF.toInt()

  private val reusableBounds = RectF()

  fun drawNeonTube(
    canvas: Canvas,
    path: Path,
    colorHex: String,
    coreHex: String = "#FFFFFF",
    baseWidth: Float,
    scale: Float = 1.0f,
    glowMultiplier: Float = 1.0f,
  ) {
    val tubeColor = parseHexOrDefault(colorHex, 0xFFFF1A2B.toInt())
    val coreHint = parseHexOrDefault(coreHex, Color.WHITE)
    drawNeonTube(
      canvas = canvas,
      path = path,
      tubeColor = tubeColor,
      coreHintColor = coreHint,
      baseWidth = baseWidth,
      scale = scale,
      glowMultiplier = glowMultiplier,
    )
  }

  fun drawNeonTube(
    canvas: Canvas,
    path: Path,
    tubeColor: Int,
    coreHintColor: Int = Color.WHITE,
    baseWidth: Float,
    scale: Float = 1.0f,
    glowMultiplier: Float = 1.0f,
  ) {
    val safeScale = scale.coerceIn(0.60f, 4.5f)
    val safeWidth = baseWidth.coerceAtLeast(1.0f)
    val safeGlow = glowMultiplier.coerceIn(0.25f, 2.0f)

    // Pass 1: Universal Contrast Under-Contour (#E605060A)
    val contourPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = UNDER_CONTOUR_COLOR
        strokeWidth = safeWidth + 5.5f * safeScale
      }
    canvas.drawPath(path, contourPaint)

    // Pass 2: Wide Outer Neon Bloom (55% alpha, baseWidth * 3.4f, BlurMaskFilter)
    val bloomAlpha = ((0.55f * safeGlow.coerceAtMost(1.35f)) * 255f).toInt().coerceIn(48, 200)
    val bloomBlurRadius = (10f * safeScale * safeGlow).coerceIn(0.8f, 48f)
    val bloomPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.argb(bloomAlpha, Color.red(tubeColor), Color.green(tubeColor), Color.blue(tubeColor))
        strokeWidth = safeWidth * 3.4f
        maskFilter = BlurMaskFilter(bloomBlurRadius, BlurMaskFilter.Blur.NORMAL)
      }
    canvas.drawPath(path, bloomPaint)

    // Pass 3: Primary Saturated Glass Tube (100% alpha, baseWidth * 1.15f)
    val primaryPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.argb(255, Color.red(tubeColor), Color.green(tubeColor), Color.blue(tubeColor))
        strokeWidth = safeWidth * 1.15f
      }
    canvas.drawPath(path, primaryPaint)

    // Pass 4: White-Hot Filament Core (#EBFFFFFF blended 20% toward tube/core color, baseWidth * 0.38f)
    val tintTarget = if (coreHintColor == Color.WHITE) tubeColor else blendRgb(tubeColor, coreHintColor, 0.35f)
    val coreColor = blendArgb(WHITE_HOT_BASE, tintTarget, 0.20f)
    val corePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = coreColor
        strokeWidth = (safeWidth * 0.38f).coerceAtLeast(0.85f)
      }
    canvas.drawPath(path, corePaint)
  }

  fun drawNeonDot(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    radius: Float,
    tubeColor: Int,
    scale: Float = 1.0f,
    glowMultiplier: Float = 1.0f,
  ) {
    val path = Path().apply { addCircle(cx, cy, radius.coerceAtLeast(0.8f), Path.Direction.CW) }
    val fillTint = Color.argb(235, Color.red(tubeColor), Color.green(tubeColor), Color.blue(tubeColor))
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = fillTint }
    drawNeonTube(canvas, path, tubeColor, Color.WHITE, (radius * 0.85f).coerceAtLeast(1.2f), scale, glowMultiplier)
    canvas.drawCircle(cx, cy, (radius * 0.82f).coerceAtLeast(0.8f), fillPaint)
    val hotCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = blendArgb(WHITE_HOT_BASE, tubeColor, 0.20f)
    }
    canvas.drawCircle(cx, cy, (radius * 0.42f).coerceAtLeast(0.5f), hotCore)
  }

  fun drawTintedArmorBody(
    canvas: Canvas,
    silhouettePath: Path,
    baseDarkHex: String = "#DC0E0408",
    rimGlowHex: String = "#A824060C",
  ) {
    val centerColor = parseHexOrDefault(baseDarkHex, 0xDC0E0408.toInt())
    val rimColor = parseHexOrDefault(rimGlowHex, 0xA824060C.toInt())
    drawTintedArmorBody(canvas, silhouettePath, centerColor, rimColor)
  }

  fun drawTintedArmorBody(
    canvas: Canvas,
    silhouettePath: Path,
    centerColor: Int,
    rimColor: Int,
  ) {
    val bounds = RectF()
    silhouettePath.computeBounds(bounds, true)
    val cx = bounds.centerX()
    val cy = bounds.centerY()
    val rad = (maxOf(bounds.width(), bounds.height()) * 0.58f).coerceAtLeast(4f)
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader =
          RadialGradient(
            cx,
            cy,
            rad,
            intArrayOf(centerColor, rimColor),
            floatArrayOf(0.18f, 1.0f),
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawPath(silhouettePath, paint)
  }

  fun drawMicroPanelSeams(
    canvas: Canvas,
    path: Path,
    colorHex: String,
    scale: Float = 1.0f,
    alphaFraction: Float = 0.33f,
  ) {
    val c = parseHexOrDefault(colorHex, 0xFFFF1A2B.toInt())
    drawMicroPanelSeams(canvas, path, c, scale, alphaFraction)
  }

  fun drawMicroPanelSeams(
    canvas: Canvas,
    path: Path,
    color: Int,
    scale: Float = 1.0f,
    alphaFraction: Float = 0.33f,
  ) {
    val safeScale = scale.coerceIn(0.60f, 4.5f)
    val alphaInt = (alphaFraction.coerceIn(0.24f, 0.42f) * 255f).toInt()
    val seamPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = (1.15f * safeScale).coerceIn(0.9f, 4.0f)
        this.color = Color.argb(alphaInt, Color.red(color), Color.green(color), Color.blue(color))
      }
    canvas.drawPath(path, seamPaint)
  }

  fun deriveDarkCenterTint(primaryColor: Int, alpha: Int = 0xDC): Int {
    val r = (Color.red(primaryColor) * 0.14f).toInt().coerceIn(4, 34)
    val g = (Color.green(primaryColor) * 0.10f).toInt().coerceIn(4, 24)
    val b = (Color.blue(primaryColor) * 0.14f).toInt().coerceIn(6, 36)
    return Color.argb(alpha, r, g, b)
  }

  fun deriveRimGlowTint(primaryColor: Int, alpha: Int = 0xA8): Int {
    val r = (Color.red(primaryColor) * 0.24f).toInt().coerceIn(8, 58)
    val g = (Color.green(primaryColor) * 0.18f).toInt().coerceIn(6, 44)
    val b = (Color.blue(primaryColor) * 0.24f).toInt().coerceIn(10, 58)
    return Color.argb(alpha, r, g, b)
  }

  private fun blendRgb(c1: Int, c2: Int, ratioC2: Float): Int {
    val t = ratioC2.coerceIn(0f, 1f)
    val inv = 1f - t
    return Color.rgb(
      (Color.red(c1) * inv + Color.red(c2) * t).toInt().coerceIn(0, 255),
      (Color.green(c1) * inv + Color.green(c2) * t).toInt().coerceIn(0, 255),
      (Color.blue(c1) * inv + Color.blue(c2) * t).toInt().coerceIn(0, 255),
    )
  }

  private fun blendArgb(base: Int, target: Int, ratioTarget: Float): Int {
    val t = ratioTarget.coerceIn(0f, 1f)
    val inv = 1f - t
    return Color.argb(
      Color.alpha(base),
      (Color.red(base) * inv + Color.red(target) * t).toInt().coerceIn(0, 255),
      (Color.green(base) * inv + Color.green(target) * t).toInt().coerceIn(0, 255),
      (Color.blue(base) * inv + Color.blue(target) * t).toInt().coerceIn(0, 255),
    )
  }

  private fun parseHexOrDefault(hex: String, fallback: Int): Int {
    return runCatching { Color.parseColor(hex) }.getOrDefault(fallback)
  }
}
