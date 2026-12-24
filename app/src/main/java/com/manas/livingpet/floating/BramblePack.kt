/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / Original "Bramble" 10-State SVG + Pixel Pack Loader & Renderer
 */
package com.manas.livingpet.floating

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class BrambleStateKey(
  val wireKey: String,
  val label: String,
  val defaultStatusLine: String,
  val defaultAccentHex: String,
  val livingPetEmotion: FloatingEmotionType,
) {
  IDLE("idle", "Idle", "Moss steady, paws warm.", "#6FF7C8", FloatingEmotionType.IDLE),
  THINKING("thinking", "Thinking", "Sniffing out a clue...", "#4AE3FF", FloatingEmotionType.IDLE),
  WORKING("working", "Working", "Trimming twigs & tasks.", "#47E5A8", FloatingEmotionType.CHARGING),
  NOTIFICATION("notification", "Waiting", "Psst—ready when you are!", "#FFD166", FloatingEmotionType.CHARGING),
  ATTENTION("attention", "Done", "All done, sprout clean!", "#FFE066", FloatingEmotionType.PAT),
  ERROR("error", "Snagged", "Oof—snagged on a thorn.", "#FF5C7C", FloatingEmotionType.ALERT),
  SLEEPING("sleeping", "Sleeping", "Curled in soft moss...", "#8BA8FF", FloatingEmotionType.SLEEP),
  TAP_LEFT("tapLeft", "Tap Left", "Whoa—gentle left boop!", "#FF7AC6", FloatingEmotionType.PAT),
  TAP_RIGHT("tapRight", "Tap Right", "Right-ear scritch accepted!", "#7AD7FF", FloatingEmotionType.PAT),
  TICKLE("tickle", "Tickle", "Haha—my quills are ticklish!", "#6FF7C8", FloatingEmotionType.PAT),
  ;

  companion object {
    fun fromWireKey(key: String?): BrambleStateKey? {
      if (key.isNullOrBlank()) return null
      return entries.firstOrNull { it.wireKey.equals(key, ignoreCase = true) }
    }

    fun fromEmotionBlend(blend: EmotionBlendOutput): BrambleStateKey {
      if (blend.isPaused) return SLEEPING
      return when (blend.targetEmotion) {
        FloatingEmotionType.IDLE -> IDLE
        FloatingEmotionType.PAT -> ATTENTION
        FloatingEmotionType.CHARGING -> WORKING
        FloatingEmotionType.LOW_BATTERY -> NOTIFICATION
        FloatingEmotionType.ALERT -> ERROR
        FloatingEmotionType.SLEEP, FloatingEmotionType.PAUSED -> SLEEPING
      }
    }
  }
}

@Serializable
data class BrambleFpsStep(
  val frameIntervalMs: Double = 16.667,
  val phaseRadPerFrame: Double = 0.0471,
  val maxBobPxPerFrame: Double = 0.141,
)

@Serializable
data class BrambleMotionCurveSpec(
  val easing: String = "smoothstep",
  val durationMs: Int = 2200,
  val loop: Boolean = true,
  val bobAmplitudePx: Float = 3.0f,
  val tiltDegrees: Float = 0.0f,
  val squashX: Float = 1.02f,
  val squashY: Float = 0.98f,
  val phaseHz: Float = 0.45f,
  val quillShimmerHz: Float = 0.9f,
  val fps60: BrambleFpsStep = BrambleFpsStep(),
  val fps120: BrambleFpsStep = BrambleFpsStep(8.333, 0.0236, 0.071),
)

@Serializable
data class BrambleBoundsSpec(
  val minX: Float = 29f,
  val maxX: Float = 99f,
  val minY: Float = 32f,
  val maxY: Float = 111f,
  val effectiveMinYWithBob: Float = 29f,
)

@Serializable
data class BrambleStateVerification(
  val bounds: BrambleBoundsSpec = BrambleBoundsSpec(),
  val bubbleClearancePx: Float = 20f,
  val bubbleClearanceWithBobPx: Float = 16f,
  val clipped: Boolean = false,
  val accentVsDarkContrast: Float = 12f,
)

@Serializable
data class BrambleStateEntry(
  val key: String,
  val label: String,
  val livingPetEmotion: String = "IDLE",
  val accentHex: String = "#6FF7C8",
  val statusLine: String = "Moss steady, paws warm.",
  val motionCurve: BrambleMotionCurveSpec = BrambleMotionCurveSpec(),
  val svgFile: String = "states/idle.svg",
  val pixelGrid16x16: List<String> = emptyList(),
  val verification: BrambleStateVerification = BrambleStateVerification(),
)

@Serializable
data class BramblePackDocument(
  val schemaVersion: Int = 1,
  val id: String = "bramble",
  val name: String = "Bramble",
  val species: String = "Woodland Moss-Quill Hedgehog",
  val author: String = "ALWAYS POSSIBLE",
  val version: String = "1.0.0",
  val fpsCap: Int = 120,
  val states: List<BrambleStateEntry> = emptyList(),
)

object BramblePackLoader {
  const val ASSET_PACK_DIR = "floating_packs/bramble"
  const val ASSET_PACK_JSON = "floating_packs/bramble/pack.json"

  private val json = Json { ignoreUnknownKeys = true }

  @Volatile private var cachedDoc: BramblePackDocument? = null
  @Volatile private var cachedSha256: String? = null

  fun loadPackJsonBytes(context: Context): ByteArray {
    return runCatching {
      context.assets.open(ASSET_PACK_JSON).use { it.readBytes() }
    }.getOrElse {
      FALLBACK_PACK_JSON.toByteArray(Charsets.UTF_8)
    }
  }

  fun computePackSha256(context: Context): String {
    cachedSha256?.let { return it }
    return FloatingPackCrypto.computeSha256Hex(loadPackJsonBytes(context)).also { cachedSha256 = it }
  }

  fun loadDocument(context: Context): BramblePackDocument {
    cachedDoc?.let { return it }
    val parsed =
      runCatching {
        val text = String(loadPackJsonBytes(context), Charsets.UTF_8)
        json.decodeFromString<BramblePackDocument>(text)
      }.getOrElse {
        defaultFallbackDocument()
      }
    val resolved = if (parsed.states.size >= 10) parsed else defaultFallbackDocument()
    cachedDoc = resolved
    return resolved
  }

  fun stateEntryFor(doc: BramblePackDocument, key: BrambleStateKey): BrambleStateEntry {
    return doc.states.firstOrNull { it.key.equals(key.wireKey, ignoreCase = true) }
      ?: defaultFallbackState(key)
  }

  fun defaultFallbackDocument(): BramblePackDocument {
    return BramblePackDocument(
      states = BrambleStateKey.entries.map { defaultFallbackState(it) },
    )
  }

  private fun defaultFallbackState(key: BrambleStateKey): BrambleStateEntry {
    val curve =
      when (key) {
        BrambleStateKey.IDLE -> BrambleMotionCurveSpec("smoothstep", 2200, true, 3.0f, 0f, 1.02f, 0.98f, 0.45f, 0.9f)
        BrambleStateKey.THINKING -> BrambleMotionCurveSpec("easeInOutSine", 1600, true, 4.5f, 6f, 0.99f, 1.01f, 0.65f, 1.3f)
        BrambleStateKey.WORKING -> BrambleMotionCurveSpec("snappyPulse", 750, true, 5.0f, -4f, 1.05f, 0.95f, 1.35f, 2.7f)
        BrambleStateKey.NOTIFICATION -> BrambleMotionCurveSpec("attentionBob", 1100, true, 6.0f, -3f, 0.97f, 1.04f, 0.95f, 1.9f)
        BrambleStateKey.ATTENTION -> BrambleMotionCurveSpec("springHop", 900, true, 6.0f, 0f, 0.94f, 1.08f, 1.15f, 2.3f)
        BrambleStateKey.ERROR -> BrambleMotionCurveSpec("dampedShake", 520, true, 2.5f, -8f, 1.07f, 0.93f, 2.4f, 3.6f)
        BrambleStateKey.SLEEPING -> BrambleMotionCurveSpec("slowSineSlumber", 3200, true, 1.5f, 3f, 1.04f, 0.95f, 0.30f, 0.4f)
        BrambleStateKey.TAP_LEFT -> BrambleMotionCurveSpec("elasticRecoil", 420, false, 4.0f, 9f, 0.95f, 1.05f, 2.1f, 2.8f)
        BrambleStateKey.TAP_RIGHT -> BrambleMotionCurveSpec("elasticRecoil", 420, false, 4.0f, -9f, 0.95f, 1.05f, 2.1f, 2.8f)
        BrambleStateKey.TICKLE -> BrambleMotionCurveSpec("flutterGiggle", 620, true, 7.0f, 7.5f, 1.08f, 0.92f, 1.85f, 3.4f)
      }
    return BrambleStateEntry(
      key = key.wireKey,
      label = key.label,
      livingPetEmotion = key.livingPetEmotion.name,
      accentHex = key.defaultAccentHex,
      statusLine = key.defaultStatusLine,
      motionCurve = curve,
      svgFile = "states/${key.wireKey}.svg",
    )
  }

  private const val FALLBACK_PACK_JSON = """{"schemaVersion":1,"id":"bramble","name":"Bramble"}"""
}

private object BrambleColors {
  val Ink = Color(0xFF131A22)
  val QuillBase = Color(0xFF3A5442)
  val QuillDeep = Color(0xFF273B2D)
  val Coat = Color(0xFF6E4B3A)
  val FaceCream = Color(0xFFF5EAD6)
  val EarInner = Color(0xFFD99B66)
  val Blush = Color(0xFFFF7A9E)
  val BubbleBg = Color(0xEB101724)
  val BubbleText = Color(0xFFF4F8FF)
}

internal fun parseHexColorOrDefault(hex: String, fallback: Color = Color(0xFF6FF7C8)): Color {
  return runCatching { Color(AndroidColor.parseColor(hex)) }.getOrDefault(fallback)
}

/**
 * Composable Canvas stage for the 10-state Bramble SVG/Pixel pack with optional top-anchored speech bubble
 * respecting verified vertical clearance so speech bubbles never collide with character quills or props.
 */
@Composable
fun ProceduralBrambleCanvas(
  stateKey: BrambleStateKey,
  stateEntry: BrambleStateEntry,
  phaseRadians: Float,
  contentDesc: String,
  modifier: Modifier = Modifier,
  isQuietHoursDim: Boolean = false,
  showSpeechBubble: Boolean = false,
  packBundle: LoadedFloatingPackBundle? = null,
  stateOutput: PackStateMachineOutput? = null,
) {
  val context = LocalContext.current
  val resolvedBundle = packBundle ?: remember(context) { FloatingPackBundleLoader.loadBuiltInBrambleBundle(context) }
  val activeLine = stateOutput?.statusLine?.takeIf { it.isNotBlank() } ?: stateEntry.statusLine
  val activeAccentHex = stateOutput?.accentHex?.takeIf { it.isNotBlank() } ?: stateEntry.accentHex
  val accentColor = remember(activeAccentHex) { parseHexColorOrDefault(activeAccentHex) }

  val targetPackKey = remember(stateKey) { FloatingPackStateKey.fromWireKey(stateKey.wireKey) ?: FloatingPackStateKey.IDLE }
  val fromSvgDoc = remember(resolvedBundle, stateOutput?.settledState) {
    stateOutput?.settledState?.let { resolvedBundle.svgFor(it) }
  }
  val toSvgDoc = remember(resolvedBundle, targetPackKey) {
    resolvedBundle.svgFor(targetPackKey)
  }

  Box(
    modifier =
      modifier
        .clipToBounds()
        .alpha(if (isQuietHoursDim) 0.58f else 1f),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().clipToBounds(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      if (showSpeechBubble && activeLine.isNotBlank()) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 2.dp),
          contentAlignment = Alignment.TopCenter,
        ) {
          Crossfade(targetState = activeLine to accentColor, label = "bramble_bubble_fade") { (line, glow) ->
            Text(
              text = line,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = BrambleColors.BubbleText,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier =
                Modifier
                  .clip(RoundedCornerShape(50))
                  .background(BrambleColors.BubbleBg)
                  .border(1.dp, glow.copy(alpha = 0.72f), RoundedCornerShape(50))
                  .padding(horizontal = 10.dp, vertical = 4.dp)
                  .testTag("bramble_speech_bubble"),
            )
          }
        }
      }

      Canvas(
        modifier =
          Modifier
            .fillMaxWidth()
            .weight(1f)
            .clipToBounds()
            .semantics { contentDescription = contentDesc }
            .testTag("bramble_canvas_sprite"),
      ) {
        if (toSvgDoc != null) {
          val curve = stateEntry.motionCurve
          val bobPx = stateOutput?.bobPx ?: (sin(phaseRadians * curve.phaseHz.coerceAtLeast(0.25f) * 1.6f) * curve.bobAmplitudePx * 1.8f)
          val tiltDeg = stateOutput?.tiltDegrees ?: (curve.tiltDegrees + sin(phaseRadians) * 1.2f)
          val sx = stateOutput?.squashX ?: curve.squashX
          val sy = stateOutput?.squashY ?: curve.squashY
          val blendAlpha = stateOutput?.blendAlpha ?: 1f
          drawIntoCanvas { c ->
            if (fromSvgDoc != null && fromSvgDoc !== toSvgDoc && blendAlpha < 0.99f) {
              SvgStateCanvasRenderer.drawIntoCanvas(
                canvas = c.nativeCanvas,
                doc = fromSvgDoc,
                widthPx = size.width,
                heightPx = size.height,
                alphaMultiplier = 1f - blendAlpha,
                bobOffsetViewBoxPx = bobPx,
                tiltDeg = tiltDeg,
                squashX = sx,
                squashY = sy,
              )
            }
            SvgStateCanvasRenderer.drawIntoCanvas(
              canvas = c.nativeCanvas,
              doc = toSvgDoc,
              widthPx = size.width,
              heightPx = size.height,
              alphaMultiplier = if (fromSvgDoc != null && fromSvgDoc !== toSvgDoc) blendAlpha else 1f,
              bobOffsetViewBoxPx = bobPx,
              tiltDeg = tiltDeg,
              squashX = sx,
              squashY = sy,
            )
          }
        } else {
          drawBrambleSprite(
            stateKey = stateKey,
            stateEntry = stateEntry,
            accentColor = accentColor,
            phaseRadians = phaseRadians,
          )
        }
      }
    }
  }
}

private fun DrawScope.drawBrambleSprite(
  stateKey: BrambleStateKey,
  stateEntry: BrambleStateEntry,
  accentColor: Color,
  phaseRadians: Float,
) {
  val minDim = min(size.width, size.height)
  if (minDim <= 6f) return

  val unit = minDim / 128f
  val ox = (size.width - minDim) * 0.5f
  val oy = (size.height - minDim) * 0.5f

  val curve = stateEntry.motionCurve
  val wave = sin(phaseRadians * curve.phaseHz.coerceAtLeast(0.25f) * 1.6f)
  val bobPx = wave * curve.bobAmplitudePx
  val squashWave = sin(phaseRadians * 2f) * 0.02f
  val sx = curve.squashX + squashWave
  val sy = curve.squashY - squashWave

  val dxBase =
    when (stateKey) {
      BrambleStateKey.THINKING -> 1.0f
      BrambleStateKey.WORKING -> -1.5f
      BrambleStateKey.TAP_LEFT -> 4.5f
      BrambleStateKey.TAP_RIGHT -> -4.5f
      else -> 0f
    }
  val dyBase =
    when (stateKey) {
      BrambleStateKey.IDLE -> 2.0f
      BrambleStateKey.THINKING -> 1.0f
      BrambleStateKey.WORKING -> 1.5f
      BrambleStateKey.NOTIFICATION -> 0.5f
      BrambleStateKey.ATTENTION -> 0.5f
      BrambleStateKey.ERROR -> 3.0f + sin(phaseRadians * 4.5f) * 1.2f
      BrambleStateKey.SLEEPING -> 4.0f
      BrambleStateKey.TAP_LEFT, BrambleStateKey.TAP_RIGHT -> 1.0f
      BrambleStateKey.TICKLE -> -1.0f
    }
  val shakeTilt =
    if (stateKey == BrambleStateKey.ERROR || stateKey == BrambleStateKey.TICKLE) {
      sin(phaseRadians * 3.8f) * 3.0f
    } else {
      sin(phaseRadians) * 1.2f
    }
  val totalTilt = curve.tiltDegrees + shakeTilt

  val flare =
    when (stateKey) {
      BrambleStateKey.ERROR -> 3.5f
      BrambleStateKey.TICKLE -> 2.2f
      BrambleStateKey.WORKING -> 2.0f
      BrambleStateKey.ATTENTION -> 1.5f
      BrambleStateKey.TAP_LEFT, BrambleStateKey.TAP_RIGHT -> 1.2f
      BrambleStateKey.NOTIFICATION -> 1.0f
      BrambleStateKey.THINKING -> 0.5f
      BrambleStateKey.SLEEPING -> -1.0f
      BrambleStateKey.IDLE -> 0.0f
    }

  fun px(v: Float) = ox + v * unit
  fun py(v: Float) = oy + v * unit

  // Ambient woodland halo strictly contained inside safe margins
  val haloCenter = Offset(px(64f + dxBase), py(74f + dyBase - bobPx * 0.45f))
  drawCircle(
    brush =
      Brush.radialGradient(
        colors = listOf(accentColor.copy(alpha = 0.28f), Color.Transparent),
        center = haloCenter,
        radius = 35f * unit,
      ),
    radius = 35f * unit,
    center = haloCenter,
  )

  // Ground shadow anchored cleanly inside safe bounds
  val shadowRadiusX = (27f - bobPx * 0.35f).coerceIn(20f, 30f) * unit
  drawOval(
    color = BrambleColors.Ink.copy(alpha = 0.34f),
    topLeft = Offset(px(64f + dxBase * 0.4f) - shadowRadiusX, py(107f) - 4f * unit),
    size = Size(shadowRadiusX * 2f, 8f * unit),
  )

  val pivot = Offset(px(64f), py(74f))
  translate(left = dxBase * unit, top = (dyBase - bobPx) * unit) {
    rotate(degrees = totalTilt, pivot = pivot) {
      scale(scaleX = sx, scaleY = sy, pivot = pivot) {
        // Back moss-quill crown + 5 chunky spikes
        val spikes =
          listOf(
            Offset(px(36f - flare), py(54f - flare * 0.5f)),
            Offset(px(48f - flare * 0.4f), py(41f - flare * 0.8f)),
            Offset(px(64f), py(36f - flare)),
            Offset(px(80f + flare * 0.4f), py(41f - flare * 0.8f)),
            Offset(px(92f + flare), py(54f - flare * 0.5f)),
          )
        val quillPath =
          Path().apply {
            moveTo(px(29f), py(76f))
            quadraticTo(px(27f), py(59f), spikes[0].x, spikes[0].y)
            lineTo(px(42f), py(52f))
            quadraticTo(px(44f), py(44f), spikes[1].x, spikes[1].y)
            lineTo(px(56f), py(46f))
            quadraticTo(px(60f), py(38f), spikes[2].x, spikes[2].y)
            lineTo(px(72f), py(46f))
            quadraticTo(px(84f), py(44f), spikes[3].x, spikes[3].y)
            lineTo(px(86f), py(52f))
            quadraticTo(px(101f), py(59f), spikes[4].x, spikes[4].y)
            quadraticTo(px(101f), py(79f), px(94f), py(91f))
            quadraticTo(px(64f), py(102f), px(34f), py(91f))
            quadraticTo(px(27f), py(85f), px(29f), py(76f))
            close()
          }
        drawPath(
          path = quillPath,
          brush = Brush.verticalGradient(listOf(BrambleColors.QuillBase, BrambleColors.QuillDeep)),
        )
        drawPath(
          path = quillPath,
          color = BrambleColors.Ink,
          style = Stroke(width = 3.2f * unit, join = StrokeJoin.Round),
        )

        // Luminous accent quill tips with subtle 60/120 FPS shimmer
        val shimmerAlpha = (0.72f + 0.28f * sin(phaseRadians * curve.quillShimmerHz)).coerceIn(0.45f, 1f)
        spikes.forEachIndexed { idx, s ->
          val tipCenter = Offset(s.x, s.y + 2.5f * unit)
          drawCircle(color = accentColor.copy(alpha = shimmerAlpha), radius = 3.4f * unit, center = tipCenter)
          if (idx in 1..3) {
            drawCircle(color = Color.White.copy(alpha = 0.72f), radius = 1.4f * unit, center = tipCenter)
          }
        }

        // Round woodland ears
        for (earX in listOf(41f, 87f)) {
          drawCircle(color = BrambleColors.Coat, radius = 7.5f * unit, center = Offset(px(earX), py(57f)))
          drawCircle(
            color = BrambleColors.Ink,
            radius = 7.5f * unit,
            center = Offset(px(earX), py(57f)),
            style = Stroke(width = 2.8f * unit),
          )
          drawCircle(color = BrambleColors.EarInner, radius = 3.8f * unit, center = Offset(px(earX), py(57.5f)))
        }

        // Rounded belly & cream face dome
        drawOval(
          color = BrambleColors.Coat,
          topLeft = Offset(px(34f), py(55f)),
          size = Size(60f * unit, 48f * unit),
        )
        drawOval(
          color = BrambleColors.Ink,
          topLeft = Offset(px(34f), py(55f)),
          size = Size(60f * unit, 48f * unit),
          style = Stroke(width = 3.0f * unit),
        )
        drawOval(
          color = BrambleColors.FaceCream,
          topLeft = Offset(px(41.5f), py(62.5f)),
          size = Size(45f * unit, 36f * unit),
        )

        // Warm cheek blushes
        drawOval(
          color = BrambleColors.Blush.copy(alpha = 0.72f),
          topLeft = Offset(px(42.8f), py(79.9f)),
          size = Size(8.4f * unit, 5.2f * unit),
        )
        drawOval(
          color = BrambleColors.Blush.copy(alpha = 0.72f),
          topLeft = Offset(px(76.8f), py(79.9f)),
          size = Size(8.4f * unit, 5.2f * unit),
        )

        // Eyes by pose
        when (stateKey) {
          BrambleStateKey.SLEEPING -> {
            drawArcStroke(px(48f), py(76f), px(53f), py(80f), px(58f), py(76f), BrambleColors.Ink, 2.8f * unit)
            drawArcStroke(px(70f), py(76f), px(75f), py(80f), px(80f), py(76f), BrambleColors.Ink, 2.8f * unit)
          }
          BrambleStateKey.ATTENTION, BrambleStateKey.TICKLE -> {
            drawArcStroke(px(48f), py(77f), px(53f), py(71f), px(58f), py(77f), BrambleColors.Ink, 2.8f * unit)
            drawArcStroke(px(70f), py(77f), px(75f), py(71f), px(80f), py(77f), BrambleColors.Ink, 2.8f * unit)
          }
          BrambleStateKey.ERROR -> {
            drawLine(BrambleColors.Ink, Offset(px(49f), py(72f)), Offset(px(56f), py(79f)), 2.8f * unit, StrokeCap.Round)
            drawLine(BrambleColors.Ink, Offset(px(56f), py(72f)), Offset(px(49f), py(79f)), 2.8f * unit, StrokeCap.Round)
            drawLine(BrambleColors.Ink, Offset(px(72f), py(72f)), Offset(px(79f), py(79f)), 2.8f * unit, StrokeCap.Round)
            drawLine(BrambleColors.Ink, Offset(px(79f), py(72f)), Offset(px(72f), py(79f)), 2.8f * unit, StrokeCap.Round)
          }
          BrambleStateKey.TAP_LEFT -> {
            drawArcStroke(px(48f), py(76f), px(53f), py(71f), px(58f), py(76f), BrambleColors.Ink, 2.8f * unit)
            drawCircle(BrambleColors.Ink, 4.0f * unit, Offset(px(75f), py(75f)))
            drawCircle(Color.White, 1.4f * unit, Offset(px(76.4f), py(73.6f)))
          }
          BrambleStateKey.TAP_RIGHT -> {
            drawCircle(BrambleColors.Ink, 4.0f * unit, Offset(px(53f), py(75f)))
            drawCircle(Color.White, 1.4f * unit, Offset(px(54.4f), py(73.6f)))
            drawArcStroke(px(70f), py(76f), px(75f), py(71f), px(80f), py(76f), BrambleColors.Ink, 2.8f * unit)
          }
          else -> {
            val rEye = (if (stateKey == BrambleStateKey.NOTIFICATION) 4.4f else 3.8f) * unit
            val yOff = if (stateKey == BrambleStateKey.THINKING) -1.4f else 0f
            drawCircle(BrambleColors.Ink, rEye, Offset(px(53f), py(75f + yOff)))
            drawCircle(BrambleColors.Ink, rEye, Offset(px(75f), py(75f + yOff)))
            drawCircle(Color.White, 1.4f * unit, Offset(px(54.3f), py(73.5f + yOff)))
            drawCircle(Color.White, 1.4f * unit, Offset(px(76.3f), py(73.5f + yOff)))
            if (stateKey == BrambleStateKey.WORKING) {
              drawLine(BrambleColors.Ink, Offset(px(48f), py(69f)), Offset(px(58f), py(71f)), 2.4f * unit, StrokeCap.Round)
              drawLine(BrambleColors.Ink, Offset(px(80f), py(69f)), Offset(px(70f), py(71f)), 2.4f * unit, StrokeCap.Round)
            }
          }
        }

        // Nose & mouth
        drawOval(
          color = BrambleColors.Ink,
          topLeft = Offset(px(60.6f), py(78.1f)),
          size = Size(6.8f * unit, 4.8f * unit),
        )
        when (stateKey) {
          BrambleStateKey.ATTENTION, BrambleStateKey.TICKLE -> {
            val laugh = Path().apply {
              moveTo(px(59f), py(84f))
              quadraticTo(px(64f), py(90f), px(69f), py(84f))
              close()
            }
            drawPath(laugh, color = BrambleColors.Blush)
            drawPath(laugh, color = BrambleColors.Ink, style = Stroke(width = 2.0f * unit))
          }
          BrambleStateKey.ERROR -> {
            val wavy = Path().apply {
              moveTo(px(58f), py(86f))
              quadraticTo(px(61f), py(83f), px(64f), py(86f))
              quadraticTo(px(67f), py(89f), px(70f), py(86f))
            }
            drawPath(wavy, color = BrambleColors.Ink, style = Stroke(width = 2.2f * unit, cap = StrokeCap.Round))
          }
          BrambleStateKey.SLEEPING, BrambleStateKey.TAP_LEFT -> {
            drawCircle(BrambleColors.Ink, 2.2f * unit, Offset(px(64f), py(86f)))
          }
          else -> {
            drawArcStroke(px(59f), py(84f), px(64f), py(88.5f), px(69f), py(84f), BrambleColors.Ink, 2.2f * unit)
          }
        }

        // Paws + feet
        when (stateKey) {
          BrambleStateKey.NOTIFICATION -> {
            drawOutlinedOval(px(41.5f), py(91.5f), 11f * unit, 9f * unit, BrambleColors.Coat, 2.4f * unit)
            drawOutlinedOval(px(89.5f), py(70.2f), 11f * unit, 9.6f * unit, BrambleColors.FaceCream, 2.4f * unit)
          }
          BrambleStateKey.ATTENTION -> {
            drawOutlinedOval(px(28.8f), py(67.2f), 10.4f * unit, 9.6f * unit, BrambleColors.FaceCream, 2.4f * unit)
            drawOutlinedOval(px(88.8f), py(67.2f), 10.4f * unit, 9.6f * unit, BrambleColors.FaceCream, 2.4f * unit)
          }
          BrambleStateKey.THINKING -> {
            drawOutlinedOval(px(50f), py(86.8f), 10f * unit, 8.4f * unit, BrambleColors.FaceCream, 2.4f * unit)
            drawOutlinedOval(px(71.5f), py(94.8f), 11f * unit, 8.4f * unit, BrambleColors.Coat, 2.4f * unit)
          }
          else -> {
            drawOutlinedOval(px(43f), py(95.8f), 12f * unit, 8.4f * unit, BrambleColors.Coat, 2.5f * unit)
            drawOutlinedOval(px(73f), py(95.8f), 12f * unit, 8.4f * unit, BrambleColors.Coat, 2.5f * unit)
          }
        }

        // Distinct per-state prop inside top clearance bounds
        when (stateKey) {
          BrambleStateKey.IDLE -> {
            val sprout = Path().apply {
              moveTo(px(64f), py(36f))
              quadraticTo(px(64f), py(31f), px(70f), py(30f))
              quadraticTo(px(68f), py(35f), px(64f), py(36f))
              close()
            }
            drawPath(sprout, color = accentColor)
            drawPath(sprout, color = BrambleColors.Ink, style = Stroke(width = 1.6f * unit))
          }
          BrambleStateKey.THINKING -> {
            for ((bx, by, br) in listOf(Triple(88f, 38f, 2.4f), Triple(94f, 34f, 3.1f), Triple(100f, 31f, 3.6f))) {
              drawCircle(accentColor, br * unit, Offset(px(bx), py(by)))
              drawCircle(BrambleColors.Ink, br * unit, Offset(px(bx), py(by)), style = Stroke(width = 1.5f * unit))
            }
          }
          BrambleStateKey.WORKING -> {
            val lSpark = Path().apply {
              moveTo(px(27f), py(63f))
              lineTo(px(33f), py(57f))
              lineTo(px(31f), py(65f))
            }
            val rSpark = Path().apply {
              moveTo(px(101f), py(63f))
              lineTo(px(95f), py(57f))
              lineTo(px(97f), py(65f))
            }
            drawPath(lSpark, accentColor, style = Stroke(width = 2.6f * unit, cap = StrokeCap.Round))
            drawPath(rSpark, accentColor, style = Stroke(width = 2.6f * unit, cap = StrokeCap.Round))
          }
          BrambleStateKey.NOTIFICATION -> {
            drawCircle(accentColor, 6f * unit, Offset(px(96f), py(40f)))
            drawCircle(BrambleColors.Ink, 6f * unit, Offset(px(96f), py(40f)), style = Stroke(width = 2f * unit))
            drawCircle(Color.White, 2.2f * unit, Offset(px(96f), py(40f)))
          }
          BrambleStateKey.ATTENTION -> {
            val star = Path().apply {
              moveTo(px(64f), py(29.5f))
              lineTo(px(66.8f), py(35f))
              lineTo(px(72.5f), py(35f))
              lineTo(px(68f), py(38.8f))
              lineTo(px(69.5f), py(43.5f))
              lineTo(px(64f), py(40.5f))
              lineTo(px(58.5f), py(43.5f))
              lineTo(px(60f), py(38.8f))
              lineTo(px(55.5f), py(35f))
              lineTo(px(61.2f), py(35f))
              close()
            }
            drawPath(star, accentColor)
            drawPath(star, BrambleColors.Ink, style = Stroke(width = 1.8f * unit, join = StrokeJoin.Round))
          }
          BrambleStateKey.ERROR -> {
            drawRoundRect(
              color = accentColor,
              topLeft = Offset(px(93f), py(33f)),
              size = Size(5f * unit, 11f * unit),
              cornerRadius = CornerRadius(2.5f * unit, 2.5f * unit),
            )
            drawRoundRect(
              color = BrambleColors.Ink,
              topLeft = Offset(px(93f), py(33f)),
              size = Size(5f * unit, 11f * unit),
              cornerRadius = CornerRadius(2.5f * unit, 2.5f * unit),
              style = Stroke(width = 1.6f * unit),
            )
            drawCircle(accentColor, 2.6f * unit, Offset(px(95.5f), py(48.5f)))
            drawCircle(BrambleColors.Ink, 2.6f * unit, Offset(px(95.5f), py(48.5f)), style = Stroke(width = 1.5f * unit))
          }
          BrambleStateKey.SLEEPING -> {
            val z1 = Path().apply {
              moveTo(px(88f), py(43f))
              lineTo(px(95f), py(43f))
              lineTo(px(88f), py(50f))
              lineTo(px(95f), py(50f))
            }
            val z2 = Path().apply {
              moveTo(px(97f), py(33f))
              lineTo(px(103f), py(33f))
              lineTo(px(97f), py(39f))
              lineTo(px(103f), py(39f))
            }
            drawPath(z1, accentColor, style = Stroke(width = 2.4f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(z2, accentColor, style = Stroke(width = 2.0f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
          }
          BrambleStateKey.TAP_LEFT -> {
            drawLine(accentColor, Offset(px(24f), py(62f)), Offset(px(30f), py(68f)), 2.6f * unit, StrokeCap.Round)
            drawLine(accentColor, Offset(px(24f), py(68f)), Offset(px(30f), py(62f)), 2.6f * unit, StrokeCap.Round)
          }
          BrambleStateKey.TAP_RIGHT -> {
            drawLine(accentColor, Offset(px(98f), py(62f)), Offset(px(104f), py(68f)), 2.6f * unit, StrokeCap.Round)
            drawLine(accentColor, Offset(px(98f), py(68f)), Offset(px(104f), py(62f)), 2.6f * unit, StrokeCap.Round)
          }
          BrambleStateKey.TICKLE -> {
            drawCircle(accentColor, 3.4f * unit, Offset(px(28f), py(48f)))
            drawCircle(BrambleColors.Ink, 3.4f * unit, Offset(px(28f), py(48f)), style = Stroke(width = 1.5f * unit))
            drawCircle(accentColor, 3.4f * unit, Offset(px(100f), py(48f)))
            drawCircle(BrambleColors.Ink, 3.4f * unit, Offset(px(100f), py(48f)), style = Stroke(width = 1.5f * unit))
          }
        }
      }
    }
  }
}

private fun DrawScope.drawArcStroke(
  x0: Float,
  y0: Float,
  cx: Float,
  cy: Float,
  x1: Float,
  y1: Float,
  color: Color,
  width: Float,
) {
  val p = Path().apply {
    moveTo(x0, y0)
    quadraticTo(cx, cy, x1, y1)
  }
  drawPath(p, color = color, style = Stroke(width = width, cap = StrokeCap.Round))
}

private fun DrawScope.drawOutlinedOval(
  left: Float,
  top: Float,
  w: Float,
  h: Float,
  fill: Color,
  strokeW: Float,
) {
  drawOval(color = fill, topLeft = Offset(left, top), size = Size(w, h))
  drawOval(color = BrambleColors.Ink, topLeft = Offset(left, top), size = Size(w, h), style = Stroke(width = strokeW))
}

/**
 * Software Android Bitmap renderer for [FloatingCharacterService] overlay window (no EGL required).
 * Renders crisp transparent-background frames with speech bubble at 60/120 FPS pacing.
 */
object BrambleBitmapRenderer {
  fun renderFrameBitmap(
    stateKey: BrambleStateKey,
    stateEntry: BrambleStateEntry,
    phaseRadians: Float,
    sizePx: Int = 256,
    showSpeechBubble: Boolean = true,
  ): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val unit = sizePx / 128f
    val accentInt = runCatching { AndroidColor.parseColor(stateEntry.accentHex) }.getOrDefault(0xFF6FF7C8.toInt())
    val inkInt = 0xFF131A22.toInt()
    val coatInt = 0xFF6E4B3A.toInt()
    val creamInt = 0xFFF5EAD6.toInt()
    val earInt = 0xFFD99B66.toInt()
    val blushInt = 0xBBFF7A9E.toInt()

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
      color = inkInt
    }

    if (showSpeechBubble && stateEntry.statusLine.isNotBlank()) {
      val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF4F8FF.toInt()
        textSize = 7.4f * unit
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
      }
      val measuredW = textPaint.measureText(stateEntry.statusLine).coerceAtMost(106f * unit)
      val bubbleW = (measuredW + 14f * unit).coerceAtLeast(48f * unit)
      val left = (sizePx - bubbleW) * 0.5f
      val bubbleRect = RectF(left, 2f * unit, left + bubbleW, 17f * unit)
      fillPaint.shader = null
      fillPaint.color = 0xEB101724.toInt()
      canvas.drawRoundRect(bubbleRect, 7.5f * unit, 7.5f * unit, fillPaint)
      strokePaint.color = (accentInt and 0x00FFFFFF) or 0xB8000000.toInt()
      strokePaint.strokeWidth = 1.2f * unit
      canvas.drawRoundRect(bubbleRect, 7.5f * unit, 7.5f * unit, strokePaint)
      canvas.drawText(stateEntry.statusLine.take(30), sizePx * 0.5f, 11.8f * unit, textPaint)
    }

    val curve = stateEntry.motionCurve
    val wave = sin(phaseRadians * curve.phaseHz.coerceAtLeast(0.25f) * 1.6f)
    val bobPx = wave * curve.bobAmplitudePx
    val dxBase =
      when (stateKey) {
        BrambleStateKey.THINKING -> 1.0f
        BrambleStateKey.WORKING -> -1.5f
        BrambleStateKey.TAP_LEFT -> 4.5f
        BrambleStateKey.TAP_RIGHT -> -4.5f
        else -> 0f
      }
    val dyBase =
      when (stateKey) {
        BrambleStateKey.SLEEPING -> 4.0f
        BrambleStateKey.ERROR -> 3.0f
        BrambleStateKey.IDLE -> 2.0f
        else -> 1.0f
      }
    val flare =
      when (stateKey) {
        BrambleStateKey.ERROR -> 3.5f
        BrambleStateKey.TICKLE -> 2.2f
        BrambleStateKey.WORKING -> 2.0f
        BrambleStateKey.SLEEPING -> -1.0f
        else -> 1.0f
      }

    // Halo
    fillPaint.shader =
      RadialGradient(
        (64f + dxBase) * unit,
        (74f + dyBase - bobPx * 0.45f) * unit,
        35f * unit,
        intArrayOf((accentInt and 0x00FFFFFF) or 0x48000000, AndroidColor.TRANSPARENT),
        floatArrayOf(0f, 1f),
        Shader.TileMode.CLAMP,
      )
    canvas.drawCircle((64f + dxBase) * unit, (74f + dyBase - bobPx * 0.45f) * unit, 35f * unit, fillPaint)
    fillPaint.shader = null

    // Shadow
    fillPaint.color = 0x55131A22
    canvas.drawOval(
      RectF((64f - 26f) * unit, 103f * unit, (64f + 26f) * unit, 111f * unit),
      fillPaint,
    )

    canvas.save()
    canvas.translate(dxBase * unit, (dyBase - bobPx) * unit)
    canvas.rotate(curve.tiltDegrees, 64f * unit, 74f * unit)

    val spikePts =
      arrayOf(
        (36f - flare) to (54f - flare * 0.5f),
        (48f - flare * 0.4f) to (41f - flare * 0.8f),
        64f to (36f - flare),
        (80f + flare * 0.4f) to (41f - flare * 0.8f),
        (92f + flare) to (54f - flare * 0.5f),
      )
    val qPath =
      AndroidPath().apply {
        moveTo(29f * unit, 76f * unit)
        quadTo(27f * unit, 59f * unit, spikePts[0].first * unit, spikePts[0].second * unit)
        lineTo(42f * unit, 52f * unit)
        quadTo(44f * unit, 44f * unit, spikePts[1].first * unit, spikePts[1].second * unit)
        lineTo(56f * unit, 46f * unit)
        quadTo(60f * unit, 38f * unit, spikePts[2].first * unit, spikePts[2].second * unit)
        lineTo(72f * unit, 46f * unit)
        quadTo(84f * unit, 44f * unit, spikePts[3].first * unit, spikePts[3].second * unit)
        lineTo(86f * unit, 52f * unit)
        quadTo(101f * unit, 59f * unit, spikePts[4].first * unit, spikePts[4].second * unit)
        quadTo(101f * unit, 79f * unit, 94f * unit, 91f * unit)
        quadTo(64f * unit, 102f * unit, 34f * unit, 91f * unit)
        quadTo(27f * unit, 85f * unit, 29f * unit, 76f * unit)
        close()
      }
    fillPaint.color = 0xFF344C3B.toInt()
    canvas.drawPath(qPath, fillPaint)
    strokePaint.color = inkInt
    strokePaint.strokeWidth = 3.2f * unit
    canvas.drawPath(qPath, strokePaint)

    spikePts.forEach { (sx, sy) ->
      fillPaint.color = accentInt
      canvas.drawCircle(sx * unit, (sy + 2.5f) * unit, 3.4f * unit, fillPaint)
    }

    for (earX in floatArrayOf(41f, 87f)) {
      fillPaint.color = coatInt
      canvas.drawCircle(earX * unit, 57f * unit, 7.5f * unit, fillPaint)
      strokePaint.strokeWidth = 2.8f * unit
      canvas.drawCircle(earX * unit, 57f * unit, 7.5f * unit, strokePaint)
      fillPaint.color = earInt
      canvas.drawCircle(earX * unit, 57.5f * unit, 3.8f * unit, fillPaint)
    }

    fillPaint.color = coatInt
    canvas.drawOval(RectF(34f * unit, 55f * unit, 94f * unit, 103f * unit), fillPaint)
    strokePaint.strokeWidth = 3f * unit
    canvas.drawOval(RectF(34f * unit, 55f * unit, 94f * unit, 103f * unit), strokePaint)
    fillPaint.color = creamInt
    canvas.drawOval(RectF(41.5f * unit, 62.5f * unit, 86.5f * unit, 98.5f * unit), fillPaint)

    fillPaint.color = blushInt
    canvas.drawOval(RectF(42.8f * unit, 79.9f * unit, 51.2f * unit, 85.1f * unit), fillPaint)
    canvas.drawOval(RectF(76.8f * unit, 79.9f * unit, 85.2f * unit, 85.1f * unit), fillPaint)

    fillPaint.color = inkInt
    strokePaint.strokeWidth = 2.8f * unit
    when (stateKey) {
      BrambleStateKey.SLEEPING -> {
        canvas.drawLine(48f * unit, 76f * unit, 58f * unit, 76f * unit, strokePaint)
        canvas.drawLine(70f * unit, 76f * unit, 80f * unit, 76f * unit, strokePaint)
      }
      BrambleStateKey.ERROR -> {
        canvas.drawLine(49f * unit, 72f * unit, 56f * unit, 79f * unit, strokePaint)
        canvas.drawLine(56f * unit, 72f * unit, 49f * unit, 79f * unit, strokePaint)
        canvas.drawLine(72f * unit, 72f * unit, 79f * unit, 79f * unit, strokePaint)
        canvas.drawLine(79f * unit, 72f * unit, 72f * unit, 79f * unit, strokePaint)
      }
      else -> {
        canvas.drawCircle(53f * unit, 75f * unit, 3.8f * unit, fillPaint)
        canvas.drawCircle(75f * unit, 75f * unit, 3.8f * unit, fillPaint)
        fillPaint.color = AndroidColor.WHITE
        canvas.drawCircle(54.3f * unit, 73.5f * unit, 1.4f * unit, fillPaint)
        canvas.drawCircle(76.3f * unit, 73.5f * unit, 1.4f * unit, fillPaint)
      }
    }
    fillPaint.color = inkInt
    canvas.drawOval(RectF(60.6f * unit, 78.1f * unit, 67.4f * unit, 82.9f * unit), fillPaint)

    canvas.restore()
    return bmp
  }
}
