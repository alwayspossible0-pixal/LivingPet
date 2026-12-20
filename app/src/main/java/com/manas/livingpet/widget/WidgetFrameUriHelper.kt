// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.RemoteViews
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.SecuritySanitizer

/**
 * Powered by ALWAYS POSSIBLE — HD PNG FileProvider pipeline for 2x2 (192x192) and 3x3 (256x256)
 * transparent home screen widgets, bypassing the 1 MB RemoteViews Binder limit while keeping an
 * automatic `144x144` inline-bitmap fallback.
 */
object WidgetFrameUriHelper {

  const val CACHE_ROOT_FOLDER = "widget_frames"
  private const val FILE_PROVIDER_SUFFIX = ".fileprovider"
  private val KNOWN_LAUNCHER_PACKAGES =
    listOf(
      "com.android.launcher",
      "com.oppo.launcher",
      "com.android.launcher3",
      "com.google.android.apps.nexuslauncher",
    )

  fun authorityFor(context: Context): String = "${context.packageName}$FILE_PROVIDER_SUFFIX"

  fun widgetCacheRoot(context: Context): File = File(context.cacheDir, CACHE_ROOT_FOLDER).apply { mkdirs() }

  fun widgetDirFor(context: Context, appWidgetId: Int): File =
    File(widgetCacheRoot(context), "w_$appWidgetId").apply { mkdirs() }

  fun deleteWidgetCache(context: Context, appWidgetId: Int) {
    runCatching {
      File(widgetCacheRoot(context), "w_$appWidgetId").deleteRecursively()
    }
  }

  fun resolveLauncherPackages(context: Context): Set<String> {
    val packages = linkedSetOf<String>()
    val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val pm = context.packageManager
    runCatching {
      pm.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        .mapNotNullTo(packages) { it.activityInfo?.packageName }
    }
    runCatching {
      pm.queryIntentActivities(homeIntent, 0)
        .mapNotNullTo(packages) { it.activityInfo?.packageName }
    }
    KNOWN_LAUNCHER_PACKAGES.forEach { pkg ->
      val installed =
        runCatching {
          pm.getPackageInfo(pkg, 0)
          true
        }.getOrDefault(false)
      if (installed || pkg == "com.android.launcher" || pkg == "com.oppo.launcher") {
        packages.add(pkg)
      }
    }
    return packages.filter { it.isNotBlank() }.toSet()
  }

  fun writeFramesAndGrantUris(
    context: Context,
    appWidgetId: Int,
    petId: String,
    emotionTag: String,
    frames: List<Bitmap>,
  ): List<Uri> {
    if (frames.isEmpty()) return emptyList()
    val dir = widgetDirFor(context, appWidgetId)
    val safePet = sanitizeToken(petId)
    val safeEmotion = sanitizeToken(emotionTag)
    val res = frames.first().width.coerceAtLeast(1)
    val authority = authorityFor(context)
    val launchers = resolveLauncherPackages(context)

    val uris = ArrayList<Uri>(frames.size)
    val activeFileNames = HashSet<String>(frames.size)

    for (idx in frames.indices) {
      val bmp = frames[idx]
      if (bmp.isRecycled) continue
      val fileName = "${safePet}_${safeEmotion}_${res}x${res}_f${idx}.png"
      val outFile = SecuritySanitizer.resolveSafeChild(dir, fileName) ?: continue
      activeFileNames.add(outFile.name)
      FileOutputStream(outFile).use { fos ->
        bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
        fos.flush()
      }
      val uri = FileProvider.getUriForFile(context, authority, outFile)
      launchers.forEach { pkg ->
        runCatching {
          context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      }
      uris.add(uri)
    }

    // Prune stale PNG files left over from prior emotions/pets in this widget's directory
    runCatching {
      dir.listFiles()?.forEach { child ->
        if (child.isFile && child.name !in activeFileNames) {
          child.delete()
        }
      }
    }

    return if (uris.size == frames.size) uris else emptyList()
  }

  /**
   * Binds rendered HD PNG frames via [FileProvider] URIs, or automatically falls back to
   * downscaled `144x144` inline bitmaps if URI creation or permission grant fails.
   */
  fun bindFramesToRemoteViews(
    context: Context,
    views: RemoteViews,
    slotIds: IntArray,
    appWidgetId: Int,
    petId: String,
    emotionTag: String,
    frames: List<Bitmap>,
  ): Boolean {
    if (frames.isEmpty()) return false
    val uriResult =
      runCatching {
        writeFramesAndGrantUris(
          context = context,
          appWidgetId = appWidgetId,
          petId = petId,
          emotionTag = emotionTag,
          frames = frames,
        )
      }
    val uris = uriResult.getOrNull()
    if (uris != null && uris.size == frames.size) {
      for (i in slotIds.indices) {
        views.setImageViewUri(slotIds[i], uris[i % uris.size])
      }
      return true
    }

    uriResult.exceptionOrNull()?.let { err ->
      AppLogcatManager.recordError(
        "WidgetFileUri",
        "FileProvider URI bind failed for widgetId=$appWidgetId; using 144px inline bitmap fallback",
        err,
      )
    }
    val safeBitmaps = downscaleForBinderFallback(frames, WidgetPetRenderer.FRAME_SIZE_PX)
    for (i in slotIds.indices) {
      views.setImageViewBitmap(slotIds[i], safeBitmaps[i % safeBitmaps.size])
    }
    return false
  }

  fun downscaleForBinderFallback(frames: List<Bitmap>, maxPx: Int = WidgetPetRenderer.FRAME_SIZE_PX): List<Bitmap> {
    return frames.map { bmp ->
      if (!bmp.isRecycled && (bmp.width > maxPx || bmp.height > maxPx)) {
        Bitmap.createScaledBitmap(bmp, maxPx, maxPx, true)
      } else {
        bmp
      }
    }
  }

  private fun sanitizeToken(raw: String): String {
    return raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48).ifBlank { "pet" }
  }
}
