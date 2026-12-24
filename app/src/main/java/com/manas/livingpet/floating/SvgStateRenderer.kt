/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / Lightweight Native SVG Parser & Renderer (viewBox 260x260)
 */
package com.manas.livingpet.floating

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.PathParser
import java.io.StringReader
import kotlin.math.min
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

sealed interface SvgPaintDef {
  data class SolidColor(val colorInt: Int) : SvgPaintDef
  data class LinearGrad(
    val x1Frac: Float,
    val y1Frac: Float,
    val x2Frac: Float,
    val y2Frac: Float,
    val colors: IntArray,
    val positions: FloatArray,
  ) : SvgPaintDef

  data class RadialGrad(
    val cxFrac: Float,
    val cyFrac: Float,
    val rFrac: Float,
    val colors: IntArray,
    val positions: FloatArray,
  ) : SvgPaintDef
}

sealed interface SvgNode {
  val fill: SvgPaintDef?
  val fillAlpha: Float
  val stroke: Int?
  val strokeAlpha: Float
  val strokeWidth: Float
  val strokeCapRound: Boolean
  val strokeJoinRound: Boolean
  val transform: SvgTransform?

  data class Group(
    override val transform: SvgTransform?,
    val children: List<SvgNode>,
  ) : SvgNode {
    override val fill: SvgPaintDef? = null
    override val fillAlpha: Float = 1f
    override val stroke: Int? = null
    override val strokeAlpha: Float = 1f
    override val strokeWidth: Float = 0f
    override val strokeCapRound: Boolean = false
    override val strokeJoinRound: Boolean = false
  }

  data class PathShape(
    val pathData: String,
    val androidPath: AndroidPath,
    override val fill: SvgPaintDef?,
    override val fillAlpha: Float,
    override val stroke: Int?,
    override val strokeAlpha: Float,
    override val strokeWidth: Float,
    override val strokeCapRound: Boolean,
    override val strokeJoinRound: Boolean,
    override val transform: SvgTransform? = null,
  ) : SvgNode

  data class CircleShape(
    val cx: Float,
    val cy: Float,
    val r: Float,
    override val fill: SvgPaintDef?,
    override val fillAlpha: Float,
    override val stroke: Int?,
    override val strokeAlpha: Float,
    override val strokeWidth: Float,
    override val transform: SvgTransform? = null,
  ) : SvgNode {
    override val strokeCapRound: Boolean = true
    override val strokeJoinRound: Boolean = true
  }

  data class EllipseShape(
    val cx: Float,
    val cy: Float,
    val rx: Float,
    val ry: Float,
    override val fill: SvgPaintDef?,
    override val fillAlpha: Float,
    override val stroke: Int?,
    override val strokeAlpha: Float,
    override val strokeWidth: Float,
    override val transform: SvgTransform? = null,
  ) : SvgNode {
    override val strokeCapRound: Boolean = true
    override val strokeJoinRound: Boolean = true
  }

  data class RectShape(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rx: Float,
    val ry: Float,
    override val fill: SvgPaintDef?,
    override val fillAlpha: Float,
    override val stroke: Int?,
    override val strokeAlpha: Float,
    override val strokeWidth: Float,
    override val transform: SvgTransform? = null,
  ) : SvgNode {
    override val strokeCapRound: Boolean = true
    override val strokeJoinRound: Boolean = true
  }

  data class LineShape(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    override val stroke: Int?,
    override val strokeAlpha: Float,
    override val strokeWidth: Float,
    override val strokeCapRound: Boolean,
    override val transform: SvgTransform? = null,
  ) : SvgNode {
    override val fill: SvgPaintDef? = null
    override val fillAlpha: Float = 1f
    override val strokeJoinRound: Boolean = true
  }
}

data class SvgTransform(
  val translateX: Float = 0f,
  val translateY: Float = 0f,
  val rotateDeg: Float = 0f,
  val rotatePivotX: Float = 0f,
  val rotatePivotY: Float = 0f,
  val scaleX: Float = 1f,
  val scaleY: Float = 1f,
)

data class SvgStateDocument(
  val viewBoxX: Float = 0f,
  val viewBoxY: Float = 0f,
  val viewBoxWidth: Float = 260f,
  val viewBoxHeight: Float = 260f,
  val rootNodes: List<SvgNode>,
  val primitiveCount: Int,
)

/**
 * Hardened lightweight SVG parser & Android Canvas renderer supporting:
 * - Strictly safe XML parsing (blocks DOCTYPE / ENTITY XXE declarations)
 * - Enforced `viewBox="0 0 260 260"` validation
 * - `<defs>` `<linearGradient>` & `<radialGradient>`, `<g transform=...>`, `<path>`, `<circle>`, `<ellipse>`, `<rect>`, `<polygon>`, `<line>`
 */
object SimpleSvgParser {

  private const val MAX_SVG_BYTES = 512 * 1024

  fun parse(svgText: String, requireViewBox260: Boolean = true): Result<SvgStateDocument> = runCatching {
    require(svgText.isNotBlank() && svgText.length <= MAX_SVG_BYTES) {
      "SVG content empty or exceeds 512 KB limit"
    }
    val lowerHead = svgText.take(2048).lowercase()
    require(!lowerHead.contains("<!doctype") && !lowerHead.contains("<!entity")) {
      "Rejected SVG containing disallowed DOCTYPE/ENTITY declaration"
    }

    val factory = XmlPullParserFactory.newInstance().apply {
      isNamespaceAware = false
    }
    val parser = factory.newPullParser().apply {
      setInput(StringReader(svgText))
    }

    var vbX = 0f
    var vbY = 0f
    var vbW = 0f
    var vbH = 0f
    var foundSvgRoot = false

    val gradients = LinkedHashMap<String, SvgPaintDef>()
    val stackChildren = ArrayDeque<MutableList<SvgNode>>()
    val groupTransforms = ArrayDeque<SvgTransform?>()
    stackChildren.addLast(mutableListOf())

    var inDefs = false
    var activeGradId: String? = null
    var activeGradIsRadial = false
    var gX1 = 0f
    var gY1 = 0f
    var gX2 = 0f
    var gY2 = 1f
    var gCx = 0.5f
    var gCy = 0.5f
    var gR = 0.5f
    val gradStops = mutableListOf<Pair<Float, Int>>()
    var primitiveCount = 0

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = parser.name?.lowercase().orEmpty()
          when (tag) {
            "svg" -> {
              foundSvgRoot = true
              val vbRaw = parser.getAttributeValue(null, "viewBox")?.trim()
                ?: throw IllegalArgumentException("SVG missing required viewBox attribute")
              val parts = vbRaw.split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
              require(parts.size == 4 && parts[2] > 0f && parts[3] > 0f) {
                "Invalid SVG viewBox='$vbRaw'"
              }
              vbX = parts[0]
              vbY = parts[1]
              vbW = parts[2]
              vbH = parts[3]
              if (requireViewBox260) {
                require(vbX == 0f && vbY == 0f && vbW == 260f && vbH == 260f) {
                  "SVG viewBox must be \"0 0 260 260\" (found \"$vbRaw\")"
                }
              }
            }
            "defs" -> inDefs = true
            "lineargradient", "radialgradient" -> {
              activeGradId = parser.getAttributeValue(null, "id")?.trim()
              activeGradIsRadial = tag == "radialgradient"
              gradStops.clear()
              gX1 = parseFrac(parser.getAttributeValue(null, "x1"), 0f)
              gY1 = parseFrac(parser.getAttributeValue(null, "y1"), 0f)
              gX2 = parseFrac(parser.getAttributeValue(null, "x2"), 0f)
              gY2 = parseFrac(parser.getAttributeValue(null, "y2"), 1f)
              gCx = parseFrac(parser.getAttributeValue(null, "cx"), 0.5f)
              gCy = parseFrac(parser.getAttributeValue(null, "cy"), 0.5f)
              gR = parseFrac(parser.getAttributeValue(null, "r"), 0.5f)
            }
            "stop" -> {
              if (activeGradId != null) {
                val offset = parseFrac(parser.getAttributeValue(null, "offset"), 0f).coerceIn(0f, 1f)
                val stopColor = parseColorInt(parser.getAttributeValue(null, "stop-color")) ?: AndroidColor.TRANSPARENT
                val stopOpacity = parser.getAttributeValue(null, "stop-opacity")?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
                gradStops += offset to applyAlpha(stopColor, stopOpacity)
              }
            }
            "g" -> {
              val tf = parseTransform(parser.getAttributeValue(null, "transform"))
              groupTransforms.addLast(tf)
              stackChildren.addLast(mutableListOf())
            }
            else -> {
              if (!inDefs) {
                val node = parsePrimitiveNode(tag, parser, gradients)
                if (node != null) {
                  primitiveCount++
                  stackChildren.last().add(node)
                }
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = parser.name?.lowercase().orEmpty()
          when (tag) {
            "defs" -> inDefs = false
            "lineargradient", "radialgradient" -> {
              val gid = activeGradId
              if (!gid.isNullOrBlank() && gradStops.isNotEmpty()) {
                val sorted = gradStops.sortedBy { it.first }
                val cols = sorted.map { it.second }.toIntArray()
                val pos = sorted.map { it.first }.toFloatArray()
                gradients[gid] =
                  if (activeGradIsRadial) {
                    SvgPaintDef.RadialGrad(gCx, gCy, gR, cols, pos)
                  } else {
                    SvgPaintDef.LinearGrad(gX1, gY1, gX2, gY2, cols, pos)
                  }
              }
              activeGradId = null
              gradStops.clear()
            }
            "g" -> {
              if (stackChildren.size > 1) {
                val children = stackChildren.removeLast()
                val tf = groupTransforms.removeLastOrNull()
                stackChildren.last().add(SvgNode.Group(tf, children))
              }
            }
          }
        }
      }
      event = parser.next()
    }

    require(foundSvgRoot) { "Missing <svg> root element" }
    require(primitiveCount > 0) { "SVG contains no drawable vector shapes" }

    SvgStateDocument(
      viewBoxX = vbX,
      viewBoxY = vbY,
      viewBoxWidth = vbW,
      viewBoxHeight = vbH,
      rootNodes = stackChildren.first(),
      primitiveCount = primitiveCount,
    )
  }

  private fun parsePrimitiveNode(
    tag: String,
    parser: XmlPullParser,
    gradients: Map<String, SvgPaintDef>,
  ): SvgNode? {
    val fillAttr = parser.getAttributeValue(null, "fill")
    val fillDef = parsePaintDef(fillAttr, gradients, defaultBlackWhenOmitted = true)
    val fillAlpha = parser.getAttributeValue(null, "fill-opacity")?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
    val strokeAttr = parser.getAttributeValue(null, "stroke")
    val strokeColor = if (strokeAttr.isNullOrBlank() || strokeAttr.equals("none", ignoreCase = true)) null else parseColorInt(strokeAttr)
    val strokeAlpha = parser.getAttributeValue(null, "stroke-opacity")?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
    val strokeW = parser.getAttributeValue(null, "stroke-width")?.toFloatOrNull()?.coerceAtLeast(0f) ?: 1f
    val capRound = parser.getAttributeValue(null, "stroke-linecap").equals("round", ignoreCase = true)
    val joinRound = parser.getAttributeValue(null, "stroke-linejoin").equals("round", ignoreCase = true)
    val tf = parseTransform(parser.getAttributeValue(null, "transform"))

    return when (tag) {
      "path" -> {
        val d = parser.getAttributeValue(null, "d")?.trim()
        require(!d.isNullOrBlank()) { "SVG <path> missing 'd' data" }
        val androidPath = PathParser.createPathFromPathData(d)
          ?: throw IllegalArgumentException("Invalid SVG <path> data")
        SvgNode.PathShape(
          pathData = d,
          androidPath = androidPath,
          fill = fillDef,
          fillAlpha = fillAlpha,
          stroke = strokeColor,
          strokeAlpha = strokeAlpha,
          strokeWidth = strokeW,
          strokeCapRound = capRound,
          strokeJoinRound = joinRound,
          transform = tf,
        )
      }
      "polygon" -> {
        val ptsRaw = parser.getAttributeValue(null, "points")?.trim().orEmpty()
        val nums = ptsRaw.split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
        require(nums.size >= 6 && nums.size % 2 == 0) { "Invalid SVG <polygon> points" }
        val p = AndroidPath().apply {
          moveTo(nums[0], nums[1])
          var idx = 2
          while (idx + 1 < nums.size) {
            lineTo(nums[idx], nums[idx + 1])
            idx += 2
          }
          close()
        }
        SvgNode.PathShape(
          pathData = "M${nums[0]},${nums[1]}",
          androidPath = p,
          fill = fillDef,
          fillAlpha = fillAlpha,
          stroke = strokeColor,
          strokeAlpha = strokeAlpha,
          strokeWidth = strokeW,
          strokeCapRound = capRound,
          strokeJoinRound = joinRound,
          transform = tf,
        )
      }
      "circle" -> {
        val cx = parser.getAttributeValue(null, "cx")?.toFloatOrNull() ?: 0f
        val cy = parser.getAttributeValue(null, "cy")?.toFloatOrNull() ?: 0f
        val r = parser.getAttributeValue(null, "r")?.toFloatOrNull() ?: 0f
        require(r >= 0f) { "Negative SVG circle radius" }
        SvgNode.CircleShape(cx, cy, r, fillDef, fillAlpha, strokeColor, strokeAlpha, strokeW, tf)
      }
      "ellipse" -> {
        val cx = parser.getAttributeValue(null, "cx")?.toFloatOrNull() ?: 0f
        val cy = parser.getAttributeValue(null, "cy")?.toFloatOrNull() ?: 0f
        val rx = parser.getAttributeValue(null, "rx")?.toFloatOrNull() ?: 0f
        val ry = parser.getAttributeValue(null, "ry")?.toFloatOrNull() ?: 0f
        require(rx >= 0f && ry >= 0f) { "Negative SVG ellipse radius" }
        SvgNode.EllipseShape(cx, cy, rx, ry, fillDef, fillAlpha, strokeColor, strokeAlpha, strokeW, tf)
      }
      "rect" -> {
        val x = parser.getAttributeValue(null, "x")?.toFloatOrNull() ?: 0f
        val y = parser.getAttributeValue(null, "y")?.toFloatOrNull() ?: 0f
        val w = parser.getAttributeValue(null, "width")?.toFloatOrNull() ?: 0f
        val h = parser.getAttributeValue(null, "height")?.toFloatOrNull() ?: 0f
        val rx = parser.getAttributeValue(null, "rx")?.toFloatOrNull() ?: 0f
        val ry = parser.getAttributeValue(null, "ry")?.toFloatOrNull() ?: rx
        require(w >= 0f && h >= 0f) { "Negative SVG rect size" }
        SvgNode.RectShape(x, y, w, h, rx, ry, fillDef, fillAlpha, strokeColor, strokeAlpha, strokeW, tf)
      }
      "line" -> {
        val x1 = parser.getAttributeValue(null, "x1")?.toFloatOrNull() ?: 0f
        val y1 = parser.getAttributeValue(null, "y1")?.toFloatOrNull() ?: 0f
        val x2 = parser.getAttributeValue(null, "x2")?.toFloatOrNull() ?: 0f
        val y2 = parser.getAttributeValue(null, "y2")?.toFloatOrNull() ?: 0f
        SvgNode.LineShape(x1, y1, x2, y2, strokeColor, strokeAlpha, strokeW, capRound, tf)
      }
      else -> null
    }
  }

  private fun parsePaintDef(
    raw: String?,
    gradients: Map<String, SvgPaintDef>,
    defaultBlackWhenOmitted: Boolean,
  ): SvgPaintDef? {
    val t = raw?.trim()
    if (t.isNullOrBlank()) {
      return if (defaultBlackWhenOmitted) SvgPaintDef.SolidColor(AndroidColor.BLACK) else null
    }
    if (t.equals("none", ignoreCase = true) || t.equals("transparent", ignoreCase = true)) return null
    if (t.startsWith("url(#")) {
      val id = t.removePrefix("url(#").substringBefore(')').trim()
      return gradients[id] ?: SvgPaintDef.SolidColor(AndroidColor.BLACK)
    }
    return parseColorInt(t)?.let { SvgPaintDef.SolidColor(it) }
  }

  private fun parseColorInt(raw: String?): Int? {
    val t = raw?.trim() ?: return null
    if (t.equals("none", ignoreCase = true) || t.equals("transparent", ignoreCase = true)) return null
    return runCatching { AndroidColor.parseColor(t) }.getOrNull()
  }

  private fun parseFrac(raw: String?, fallback: Float): Float {
    val t = raw?.trim() ?: return fallback
    return if (t.endsWith("%")) {
      (t.removeSuffix("%").toFloatOrNull() ?: (fallback * 100f)) / 100f
    } else {
      t.toFloatOrNull() ?: fallback
    }
  }

  private fun applyAlpha(colorInt: Int, alpha: Float): Int {
    val a = ((AndroidColor.alpha(colorInt) * alpha).toInt()).coerceIn(0, 255)
    return AndroidColor.argb(a, AndroidColor.red(colorInt), AndroidColor.green(colorInt), AndroidColor.blue(colorInt))
  }

  private fun parseTransform(raw: String?): SvgTransform? {
    if (raw.isNullOrBlank()) return null
    var tx = 0f
    var ty = 0f
    var rot = 0f
    var px = 0f
    var py = 0f
    var sx = 1f
    var sy = 1f
    Regex("(translate|rotate|scale)\\(([^)]+)\\)").findAll(raw).forEach { m ->
      val op = m.groupValues[1].lowercase()
      val nums = m.groupValues[2].split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
      when (op) {
        "translate" -> {
          tx += nums.getOrElse(0) { 0f }
          ty += nums.getOrElse(1) { 0f }
        }
        "rotate" -> {
          rot += nums.getOrElse(0) { 0f }
          if (nums.size >= 3) {
            px = nums[1]
            py = nums[2]
          }
        }
        "scale" -> {
          sx *= nums.getOrElse(0) { 1f }
          sy *= nums.getOrElse(1) { nums.getOrElse(0) { 1f } }
        }
      }
    }
    return SvgTransform(tx, ty, rot, px, py, sx, sy)
  }
}

/**
 * Renders parsed [SvgStateDocument] into Android [AndroidCanvas] with optional outgoing/incoming smoothstep blend
 * and motion curve transform (`bobPx`, `tiltDeg`, `squashX`, `squashY`).
 */
object SvgStateCanvasRenderer {

  fun drawIntoCanvas(
    canvas: AndroidCanvas,
    doc: SvgStateDocument,
    widthPx: Float,
    heightPx: Float,
    alphaMultiplier: Float = 1f,
    bobOffsetViewBoxPx: Float = 0f,
    tiltDeg: Float = 0f,
    squashX: Float = 1f,
    squashY: Float = 1f,
  ) {
    if (widthPx <= 2f || heightPx <= 2f || alphaMultiplier <= 0.01f) return
    val scale = min(widthPx / doc.viewBoxWidth, heightPx / doc.viewBoxHeight)
    val ox = (widthPx - doc.viewBoxWidth * scale) * 0.5f
    val oy = (heightPx - doc.viewBoxHeight * scale) * 0.5f

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    canvas.save()
    canvas.translate(ox - doc.viewBoxX * scale, oy - doc.viewBoxY * scale)
    canvas.scale(scale, scale)

    val pivotX = doc.viewBoxWidth * 0.5f
    val pivotY = doc.viewBoxHeight * 0.58f
    canvas.translate(0f, -bobOffsetViewBoxPx)
    if (tiltDeg != 0f) {
      canvas.rotate(tiltDeg, pivotX, pivotY)
    }
    if (squashX != 1f || squashY != 1f) {
      canvas.scale(squashX, squashY, pivotX, pivotY)
    }

    doc.rootNodes.forEach { node ->
      drawNode(canvas, node, fillPaint, strokePaint, alphaMultiplier.coerceIn(0f, 1f))
    }
    canvas.restore()
  }

  private fun drawNode(
    canvas: AndroidCanvas,
    node: SvgNode,
    fillPaint: Paint,
    strokePaint: Paint,
    alphaMul: Float,
  ) {
    val tf = node.transform
    if (tf != null) {
      canvas.save()
      if (tf.translateX != 0f || tf.translateY != 0f) canvas.translate(tf.translateX, tf.translateY)
      if (tf.rotateDeg != 0f) canvas.rotate(tf.rotateDeg, tf.rotatePivotX, tf.rotatePivotY)
      if (tf.scaleX != 1f || tf.scaleY != 1f) canvas.scale(tf.scaleX, tf.scaleY)
    }

    when (node) {
      is SvgNode.Group -> {
        node.children.forEach { child -> drawNode(canvas, child, fillPaint, strokePaint, alphaMul) }
      }
      is SvgNode.PathShape -> {
        val bounds = RectF().also { node.androidPath.computeBounds(it, true) }
        if (configureFillPaint(fillPaint, node.fill, node.fillAlpha * alphaMul, bounds)) {
          canvas.drawPath(node.androidPath, fillPaint)
        }
        if (configureStrokePaint(strokePaint, node, alphaMul)) {
          canvas.drawPath(node.androidPath, strokePaint)
        }
      }
      is SvgNode.CircleShape -> {
        val bounds = RectF(node.cx - node.r, node.cy - node.r, node.cx + node.r, node.cy + node.r)
        if (configureFillPaint(fillPaint, node.fill, node.fillAlpha * alphaMul, bounds)) {
          canvas.drawCircle(node.cx, node.cy, node.r, fillPaint)
        }
        if (configureStrokePaint(strokePaint, node, alphaMul)) {
          canvas.drawCircle(node.cx, node.cy, node.r, strokePaint)
        }
      }
      is SvgNode.EllipseShape -> {
        val bounds = RectF(node.cx - node.rx, node.cy - node.ry, node.cx + node.rx, node.cy + node.ry)
        if (configureFillPaint(fillPaint, node.fill, node.fillAlpha * alphaMul, bounds)) {
          canvas.drawOval(bounds, fillPaint)
        }
        if (configureStrokePaint(strokePaint, node, alphaMul)) {
          canvas.drawOval(bounds, strokePaint)
        }
      }
      is SvgNode.RectShape -> {
        val bounds = RectF(node.x, node.y, node.x + node.width, node.y + node.height)
        if (configureFillPaint(fillPaint, node.fill, node.fillAlpha * alphaMul, bounds)) {
          canvas.drawRoundRect(bounds, node.rx, node.ry, fillPaint)
        }
        if (configureStrokePaint(strokePaint, node, alphaMul)) {
          canvas.drawRoundRect(bounds, node.rx, node.ry, strokePaint)
        }
      }
      is SvgNode.LineShape -> {
        if (configureStrokePaint(strokePaint, node, alphaMul)) {
          canvas.drawLine(node.x1, node.y1, node.x2, node.y2, strokePaint)
        }
      }
    }

    if (tf != null) {
      canvas.restore()
    }
  }

  private fun configureFillPaint(
    paint: Paint,
    def: SvgPaintDef?,
    alpha: Float,
    bounds: RectF,
  ): Boolean {
    if (def == null || alpha <= 0.005f) return false
    val aInt = (alpha * 255f).toInt().coerceIn(0, 255)
    when (def) {
      is SvgPaintDef.SolidColor -> {
        paint.shader = null
        val combinedAlpha = ((AndroidColor.alpha(def.colorInt) * alpha).toInt()).coerceIn(0, 255)
        paint.color = AndroidColor.argb(
          combinedAlpha,
          AndroidColor.red(def.colorInt),
          AndroidColor.green(def.colorInt),
          AndroidColor.blue(def.colorInt),
        )
      }
      is SvgPaintDef.LinearGrad -> {
        paint.color = AndroidColor.WHITE
        paint.alpha = aInt
        val w = bounds.width().coerceAtLeast(1f)
        val h = bounds.height().coerceAtLeast(1f)
        paint.shader =
          LinearGradient(
            bounds.left + def.x1Frac * w,
            bounds.top + def.y1Frac * h,
            bounds.left + def.x2Frac * w,
            bounds.top + def.y2Frac * h,
            def.colors,
            def.positions,
            Shader.TileMode.CLAMP,
          )
      }
      is SvgPaintDef.RadialGrad -> {
        paint.color = AndroidColor.WHITE
        paint.alpha = aInt
        val w = bounds.width().coerceAtLeast(1f)
        val h = bounds.height().coerceAtLeast(1f)
        val rad = (def.rFrac * min(w, h)).coerceAtLeast(1f)
        paint.shader =
          RadialGradient(
            bounds.left + def.cxFrac * w,
            bounds.top + def.cyFrac * h,
            rad,
            def.colors,
            def.positions,
            Shader.TileMode.CLAMP,
          )
      }
    }
    return true
  }

  private fun configureStrokePaint(paint: Paint, node: SvgNode, alphaMul: Float): Boolean {
    val sColor = node.stroke ?: return false
    if (node.strokeWidth <= 0f) return false
    val combined = ((AndroidColor.alpha(sColor) * node.strokeAlpha * alphaMul).toInt()).coerceIn(0, 255)
    if (combined <= 1) return false
    paint.shader = null
    paint.color = AndroidColor.argb(
      combined,
      AndroidColor.red(sColor),
      AndroidColor.green(sColor),
      AndroidColor.blue(sColor),
    )
    paint.strokeWidth = node.strokeWidth
    paint.strokeCap = if (node.strokeCapRound) Paint.Cap.ROUND else Paint.Cap.BUTT
    paint.strokeJoin = if (node.strokeJoinRound) Paint.Join.ROUND else Paint.Join.MITER
    return true
  }

  fun renderStateBitmap(
    fromDoc: SvgStateDocument?,
    toDoc: SvgStateDocument,
    blendAlpha: Float,
    statusLine: String,
    accentHex: String,
    bobOffsetViewBoxPx: Float,
    tiltDeg: Float,
    squashX: Float,
    squashY: Float,
    sizePx: Int = 256,
    showSpeechBubble: Boolean = true,
  ): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val unit = sizePx / 260f

    val topReserve = if (showSpeechBubble && statusLine.isNotBlank()) 38f * unit else 0f
    val spriteAreaHeight = (sizePx - topReserve).coerceAtLeast(16f)

    canvas.save()
    canvas.translate(0f, topReserve)
    val aIn = blendAlpha.coerceIn(0f, 1f)
    if (fromDoc != null && aIn < 0.99f && fromDoc !== toDoc) {
      drawIntoCanvas(
        canvas = canvas,
        doc = fromDoc,
        widthPx = sizePx.toFloat(),
        heightPx = spriteAreaHeight,
        alphaMultiplier = (1f - aIn),
        bobOffsetViewBoxPx = bobOffsetViewBoxPx,
        tiltDeg = tiltDeg,
        squashX = squashX,
        squashY = squashY,
      )
    }
    drawIntoCanvas(
      canvas = canvas,
      doc = toDoc,
      widthPx = sizePx.toFloat(),
      heightPx = spriteAreaHeight,
      alphaMultiplier = if (fromDoc != null && fromDoc !== toDoc) aIn else 1f,
      bobOffsetViewBoxPx = bobOffsetViewBoxPx,
      tiltDeg = tiltDeg,
      squashX = squashX,
      squashY = squashY,
    )
    canvas.restore()

    if (showSpeechBubble && statusLine.isNotBlank()) {
      val accentInt = runCatching { AndroidColor.parseColor(accentHex) }.getOrDefault(0xFF6FF7C8.toInt())
      val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xEB101724.toInt()
      }
      val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * unit
        color = (accentInt and 0x00FFFFFF) or 0xB8000000.toInt()
      }
      val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF4F8FF.toInt()
        textSize = 14.5f * unit
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
      }
      val measured = textPaint.measureText(statusLine).coerceAtMost(220f * unit)
      val bw = (measured + 28f * unit).coerceAtLeast(92f * unit)
      val left = (sizePx - bw) * 0.5f
      val bubbleRect = RectF(left, 4f * unit, left + bw, 34f * unit)
      canvas.drawRoundRect(bubbleRect, 15f * unit, 15f * unit, fillPaint)
      canvas.drawRoundRect(bubbleRect, 15f * unit, 15f * unit, borderPaint)
      canvas.drawText(statusLine.take(32), sizePx * 0.5f, 24f * unit, textPaint)
    }

    return bmp
  }
}
