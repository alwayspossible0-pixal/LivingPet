/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Data & Storage / Realistic Photo-to-Neon & Hologram Suit Importer
 */
package com.manas.livingpet.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.manas.livingpet.core.NeonArchetype
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PhotoFxMode
import com.manas.livingpet.core.ThemeCategory
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.SecuritySanitizer
import com.manas.livingpet.widget.PhotoFxWidgetRenderer

data class CustomSuitImportOutput(
  val id: String,
  val photoFile: File,
  val thumbFile: File,
  val spec: NeonPetSpec,
)

/**
 * Powered by ALWAYS POSSIBLE — Safely decodes user-picked suit photos/neon art, performs
 * luminance-to-alpha black background extraction / hologram monochrome prep / full-color HUD cutout,
 * centers onto a `512x512` transparent canvas (`corners == 0 alpha`), and persists to `filesDir/custom_suits/`.
 */
object CustomSuitPhotoImporter {

  const val PROCESSED_SIZE_PX = 512
  private const val DECODE_MAX_EDGE_PX = 1024
  private const val SUIT_FILL_FRACTION = 0.90f

  fun customSuitsDir(context: Context): File {
    return File(context.applicationContext.filesDir, "custom_suits")
  }

  suspend fun importFromUri(
    context: Context,
    sourceUri: Uri,
    suitName: String,
    fxMode: PhotoFxMode,
    petStoreDir: File,
  ): CustomSuitImportOutput? =
    withContext(Dispatchers.Default) {
      val appCtx = context.applicationContext
      val decoded =
        runCatching { decodeDownsampledFromUri(appCtx, sourceUri) }
          .onFailure { AppLogcatManager.recordError("PhotoSuitImport", "Decode failed for URI", it) }
          .getOrNull() ?: return@withContext null

      try {
        importFromBitmap(
          context = appCtx,
          sourceBitmap = decoded,
          suitName = suitName,
          fxMode = fxMode,
          petStoreDir = petStoreDir,
        )
      } finally {
        if (!decoded.isRecycled) decoded.recycle()
      }
    }

  fun importFromBitmap(
    context: Context,
    sourceBitmap: Bitmap,
    suitName: String,
    fxMode: PhotoFxMode,
    petStoreDir: File,
  ): CustomSuitImportOutput? {
    val appCtx = context.applicationContext
    val suitsDir = customSuitsDir(appCtx).apply { mkdirs() }
    if (!petStoreDir.exists()) petStoreDir.mkdirs()

    val shortToken = UUID.randomUUID().toString().replace("-", "").take(10)
    val petId = "custom_suit_$shortToken"
    val cleanName =
      SecuritySanitizer.sanitizePromptInput(suitName, maxLen = 30)
        .ifBlank { "Custom Stark Suit" }

    val destFile =
      SecuritySanitizer.resolveSafeChild(suitsDir, "$petId.png") ?: return null
    val thumbFile =
      SecuritySanitizer.resolveSafeChild(petStoreDir, "thumb_$petId.png") ?: return null

    val centered = centerFitOn512Canvas(sourceBitmap)
    val processed =
      try {
        applyInitialCutout(centered, fxMode)
      } finally {
        if (!centered.isRecycled) centered.recycle()
      }

    try {
      val tmpFile = File(suitsDir, "$petId.tmp")
      FileOutputStream(tmpFile).use { out ->
        processed.compress(Bitmap.CompressFormat.PNG, 95, out)
        out.fd.sync()
      }
      if (!tmpFile.renameTo(destFile)) {
        tmpFile.copyTo(destFile, overwrite = true)
        tmpFile.delete()
      }

      // Generate clean 192x192 thumbnail preview
      val thumbBmp =
        Bitmap.createScaledBitmap(processed, 192, 192, true)
      try {
        FileOutputStream(thumbFile).use { out ->
          thumbBmp.compress(Bitmap.CompressFormat.PNG, 92, out)
          out.fd.sync()
        }
      } finally {
        if (thumbBmp !== processed && !thumbBmp.isRecycled) thumbBmp.recycle()
      }
    } catch (err: Throwable) {
      AppLogcatManager.recordError("PhotoSuitImport", "Failed writing custom suit PNG", err)
      runCatching { destFile.delete() }
      runCatching { thumbFile.delete() }
      return null
    } finally {
      if (!processed.isRecycled) processed.recycle()
    }

    PhotoFxWidgetRenderer.evictCachedPath(destFile.absolutePath)

    val (primaryHex, accentHex, glowHex, cat) =
      when (fxMode) {
        PhotoFxMode.STARK_HOLOGRAM_FX ->
          Quad("#00F2FF", "#40C4FF", "#00E5FF", ThemeCategory.STARK_HOLOGRAMS.name)
        PhotoFxMode.NEON_ALPHA_FX ->
          Quad("#FF1A2B", "#FFB800", "#00F2FF", ThemeCategory.IRON_MAN_FULL_SUITS.name)
        PhotoFxMode.HD_SUIT_HUD_FX ->
          Quad("#FFB800", "#00F2FF", "#FF3355", ThemeCategory.IRON_MAN_FULL_SUITS.name)
      }

    val spec =
      NeonPetSpec(
        name = cleanName,
        archetype = NeonArchetype.CUSTOM_PHOTO_SUIT.name,
        primaryHex = primaryHex,
        accentHex = accentHex,
        glowHex = glowHex,
        eyeStyle = "CYBER_OVAL",
        earOrCrownStyle = fxMode.name,
        motionStyle = "FLOAT_BREATHE",
        emotionLines =
          mapOf(
            PetAction.IDLE.name to "$cleanName systems online.",
            PetAction.PLAY.name to "$cleanName repulsors surging!",
            PetAction.SLEEP.name to "$cleanName standby mode.",
            PetAction.PANT.name to "$cleanName thermal vent active.",
            PetAction.GLARE.name to "$cleanName targeting lock engaged.",
            PetAction.EAT.name to "$cleanName absorbing SuperVOOC charge!",
            PetAction.CURIOUS.name to "$cleanName J.A.R.V.I.S. telemetry active.",
            PetAction.HAPPY.name to "$cleanName suit integrity 100%.",
          ),
        category = cat,
        personality = if (fxMode == PhotoFxMode.STARK_HOLOGRAM_FX) "HOLOGRAM" else "ARMOR",
        visualSeed = shortToken.hashCode(),
        chassisType = fxMode.name,
        reactorShape = "HEX_NANO",
        customPhotoPath = destFile.absolutePath,
        photoFxMode = fxMode.name,
      )

    return CustomSuitImportOutput(
      id = petId,
      photoFile = destFile,
      thumbFile = thumbFile,
      spec = spec,
    )
  }

  internal fun applyInitialCutout(src512: Bitmap, fxMode: PhotoFxMode): Bitmap {
    val w = src512.width
    val h = src512.height
    val pixels = IntArray(w * h)
    src512.getPixels(pixels, 0, w, 0, 0, w, h)

    val out = IntArray(w * h)
    val hasPreexistingAlpha = pixels.any { ((it ushr 24) and 0xFF) < 250 }

    // Detect border color if fully opaque for HD cutout fallback
    val cornerPixel = pixels[0]
    val cornerLuma = pixelMaxLuma(cornerPixel)
    val borderIsDark = cornerLuma <= 28

    when (fxMode) {
      PhotoFxMode.NEON_ALPHA_FX -> {
        for (i in pixels.indices) {
          val p = pixels[i]
          val origA = (p ushr 24) and 0xFF
          if (origA == 0) {
            out[i] = 0
            continue
          }
          val r = (p ushr 16) and 0xFF
          val g = (p ushr 8) and 0xFF
          val b = p and 0xFF
          val luma = max(r, max(g, b)).toFloat()
          // Exact luminance-to-alpha black key: clamp(((luma - 18f) / 65f) * 255f)
          val lumaAlpha = (((luma - 18f) / 65f) * 255f).roundToInt().coerceIn(0, 255)
          val finalA = ((lumaAlpha * origA) / 255f).roundToInt().coerceIn(0, 255)
          if (finalA == 0) {
            out[i] = 0
          } else {
            out[i] = (finalA shl 24) or (r shl 16) or (g shl 8) or b
          }
        }
        smoothEdgeAlpha(out, w, h)
      }
      PhotoFxMode.STARK_HOLOGRAM_FX -> {
        for (y in 0 until h) {
          val row = y * w
          for (x in 0 until w) {
            val idx = row + x
            val p = pixels[idx]
            val origA = (p ushr 24) and 0xFF
            if (origA == 0) {
              out[idx] = 0
              continue
            }
            val luma = pixelMaxLuma(p)
            val rightLuma = if (x + 1 < w) pixelMaxLuma(pixels[row + x + 1]) else luma
            val downLuma = if (y + 1 < h) pixelMaxLuma(pixels[(y + 1) * w + x]) else luma
            val edgeBoost = (abs(luma - rightLuma) + abs(luma - downLuma)).coerceIn(0, 180)
            val holoIntensity = (luma * 0.72f + edgeBoost * 0.95f).coerceIn(0f, 255f)
            val holoAlphaRaw = (((max(luma, edgeBoost) - 16f) / 72f) * 235f).roundToInt().coerceIn(0, 235)
            val finalA = ((holoAlphaRaw * origA) / 255f).roundToInt().coerceIn(0, 235)
            if (finalA == 0) {
              out[idx] = 0
            } else {
              // Stark Cyan monochrome palette: dark cyan -> electric cyan (#00F2FF) -> white-hot edges
              val hotMix = ((holoIntensity - 170f) / 85f).coerceIn(0f, 1f)
              val outR = (hotMix * 230f).roundToInt().coerceIn(0, 255)
              val outG = (135f + holoIntensity * 0.46f).roundToInt().coerceIn(0, 255)
              val outB = (165f + holoIntensity * 0.35f).roundToInt().coerceIn(0, 255)
              out[idx] = (finalA shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
          }
        }
        smoothEdgeAlpha(out, w, h)
      }
      PhotoFxMode.HD_SUIT_HUD_FX -> {
        for (i in pixels.indices) {
          val p = pixels[i]
          val origA = (p ushr 24) and 0xFF
          if (origA == 0) {
            out[i] = 0
            continue
          }
          val r = (p ushr 16) and 0xFF
          val g = (p ushr 8) and 0xFF
          val b = p and 0xFF
          if (hasPreexistingAlpha) {
            out[i] = p
          } else if (borderIsDark) {
            val luma = max(r, max(g, b)).toFloat()
            val a = (((luma - 16f) / 40f) * 255f).roundToInt().coerceIn(0, 255)
            out[i] = if (a == 0) 0 else (a shl 24) or (r shl 16) or (g shl 8) or b
          } else {
            // Distance from uniform background corner pixel
            val cr = (cornerPixel ushr 16) and 0xFF
            val cg = (cornerPixel ushr 8) and 0xFF
            val cb = cornerPixel and 0xFF
            val dist = abs(r - cr) + abs(g - cg) + abs(b - cb)
            val a = (((dist - 24f) / 48f) * 255f).roundToInt().coerceIn(0, 255)
            out[i] = if (a == 0) 0 else (a shl 24) or (r shl 16) or (g shl 8) or b
          }
        }
        if (!hasPreexistingAlpha) smoothEdgeAlpha(out, w, h)
      }
    }

    // Strictly guarantee 4 corner pixels are transparent (alpha == 0)
    out[0] = 0
    out[w - 1] = 0
    out[(h - 1) * w] = 0
    out[h * w - 1] = 0

    return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
  }

  private fun smoothEdgeAlpha(pixels: IntArray, w: Int, h: Int) {
    val copy = pixels.copyOf()
    for (y in 1 until h - 1) {
      val row = y * w
      for (x in 1 until w - 1) {
        val idx = row + x
        val c = copy[idx]
        val a = (c ushr 24) and 0xFF
        if (a in 1..220) {
          val avgA =
            (
              ((copy[idx - 1] ushr 24) and 0xFF) +
                ((copy[idx + 1] ushr 24) and 0xFF) +
                ((copy[idx - w] ushr 24) and 0xFF) +
                ((copy[idx + w] ushr 24) and 0xFF) +
                a * 2
              ) / 6
          pixels[idx] = (avgA shl 24) or (c and 0x00FFFFFF)
        }
      }
    }
  }

  private fun pixelMaxLuma(p: Int): Int {
    val r = (p ushr 16) and 0xFF
    val g = (p ushr 8) and 0xFF
    val b = p and 0xFF
    return max(r, max(g, b))
  }

  private fun centerFitOn512Canvas(src: Bitmap): Bitmap {
    val target = Bitmap.createBitmap(PROCESSED_SIZE_PX, PROCESSED_SIZE_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(target)
    val sw = src.width.coerceAtLeast(1).toFloat()
    val sh = src.height.coerceAtLeast(1).toFloat()
    val maxDest = PROCESSED_SIZE_PX * SUIT_FILL_FRACTION
    val scale = min(maxDest / sw, maxDest / sh)
    val drawW = sw * scale
    val drawH = sh * scale
    val matrix =
      Matrix().apply {
        postScale(scale, scale)
        postTranslate((PROCESSED_SIZE_PX - drawW) / 2f, (PROCESSED_SIZE_PX - drawH) / 2f)
      }
    canvas.drawBitmap(src, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    return target
  }

  private fun decodeDownsampledFromUri(context: Context, uri: Uri): Bitmap? {
    val bounds =
      BitmapFactory.Options().apply {
        inJustDecodeBounds = true
      }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    val maxOrig = max(bounds.outWidth, bounds.outHeight)
    while (maxOrig / sample > DECODE_MAX_EDGE_PX) {
      sample *= 2
    }

    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          inMutable = false
        }
      }
    val raw =
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      } ?: return null

    if (raw.config == Bitmap.Config.ARGB_8888) return raw
    val copy = raw.copy(Bitmap.Config.ARGB_8888, false)
    raw.recycle()
    return copy
  }

  private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
