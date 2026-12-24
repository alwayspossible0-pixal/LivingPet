/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / Multi-Frame PNG Pack Stage & Overlay Bitmap Renderer
 */
package com.manas.livingpet.floating

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * Software multi-frame PNG pack stage with motion curve transforms & anchored top speech bubble.
 */
@Composable
fun PngPackComposeStage(
  bundle: LoadedFloatingPackBundle,
  stateOutput: PackStateMachineOutput,
  contentDesc: String,
  modifier: Modifier = Modifier,
  isQuietHoursDim: Boolean = false,
  showSpeechBubble: Boolean = true,
) {
  val accentColor = remember(stateOutput.accentHex) { parseHexColorOrDefault(stateOutput.accentHex) }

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
      if (showSpeechBubble && stateOutput.statusLine.isNotBlank()) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 2.dp),
          contentAlignment = Alignment.TopCenter,
        ) {
          Crossfade(
            targetState = stateOutput.statusLine to accentColor,
            label = "png_pack_bubble_fade",
          ) { (line, glow) ->
            Text(
              text = line,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = Color(0xFFF4F8FF),
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier =
                Modifier
                  .clip(RoundedCornerShape(50))
                  .background(Color(0xEB101724))
                  .border(1.dp, glow.copy(alpha = 0.72f), RoundedCornerShape(50))
                  .padding(horizontal = 10.dp, vertical = 4.dp)
                  .testTag("pack_speech_bubble"),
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
            .testTag("png_pack_canvas_sprite"),
      ) {
        drawIntoCanvas { canvas ->
          PngFramePackRenderer.drawIntoCanvas(
            canvas = canvas.nativeCanvas,
            widthPx = size.width,
            heightPx = size.height,
            bundle = bundle,
            stateOutput = stateOutput,
          )
        }
      }
    }
  }
}

object PngFramePackRenderer {

  fun drawIntoCanvas(
    canvas: AndroidCanvas,
    widthPx: Float,
    heightPx: Float,
    bundle: LoadedFloatingPackBundle,
    stateOutput: PackStateMachineOutput,
  ) {
    val frames = bundle.pngFramesFor(stateOutput.targetState)
    if (frames.isEmpty() || widthPx <= 4f || heightPx <= 4f) return
    val frameIdx = ((stateOutput.strideCycles * 8f).toInt().coerceAtLeast(0)) % frames.size
    val bmp = frames[frameIdx]
    if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return

    val fitScale = min((widthPx * 0.86f) / bmp.width.toFloat(), (heightPx * 0.86f) / bmp.height.toFloat())
    val drawW = bmp.width * fitScale
    val drawH = bmp.height * fitScale
    val ox = (widthPx - drawW) * 0.5f
    val oy = (heightPx - drawH) * 0.5f

    canvas.save()
    canvas.translate(0f, -stateOutput.bobPx * (min(widthPx, heightPx) / 260f))
    canvas.rotate(stateOutput.tiltDegrees, widthPx * 0.5f, heightPx * 0.55f)
    canvas.scale(stateOutput.squashX, stateOutput.squashY, widthPx * 0.5f, heightPx * 0.55f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(bmp, null, RectF(ox, oy, ox + drawW, oy + drawH), paint)
    canvas.restore()
  }

  fun renderFrameBitmap(
    bundle: LoadedFloatingPackBundle,
    stateOutput: PackStateMachineOutput,
    sizePx: Int = 256,
    showSpeechBubble: Boolean = true,
  ): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val unit = sizePx / 260f

    val topReserve = if (showSpeechBubble && stateOutput.statusLine.isNotBlank()) 38f * unit else 0f
    val spriteHeight = (sizePx - topReserve).coerceAtLeast(16f)

    canvas.save()
    canvas.translate(0f, topReserve)
    drawIntoCanvas(
      canvas = canvas,
      widthPx = sizePx.toFloat(),
      heightPx = spriteHeight,
      bundle = bundle,
      stateOutput = stateOutput,
    )
    canvas.restore()

    if (showSpeechBubble && stateOutput.statusLine.isNotBlank()) {
      val accentInt = runCatching { AndroidColor.parseColor(stateOutput.accentHex) }.getOrDefault(0xFF00F0FF.toInt())
      val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xEB101724.toInt()
      }
      val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * unit
        color = (accentInt and 0x00FFFFFF) or 0xC4000000.toInt()
      }
      val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF4F8FF.toInt()
        textSize = 14.5f * unit
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
      }
      val measured = textPaint.measureText(stateOutput.statusLine).coerceAtMost(220f * unit)
      val bw = (measured + 28f * unit).coerceAtLeast(92f * unit)
      val left = (sizePx - bw) * 0.5f
      val rect = RectF(left, 4f * unit, left + bw, 34f * unit)
      canvas.drawRoundRect(rect, 15f * unit, 15f * unit, fillPaint)
      canvas.drawRoundRect(rect, 15f * unit, 15f * unit, borderPaint)
      canvas.drawText(stateOutput.statusLine.take(32), sizePx * 0.5f, 24f * unit, textPaint)
    }

    return bmp
  }
}
