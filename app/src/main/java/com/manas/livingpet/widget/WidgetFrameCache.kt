/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Widget / Multi-Resolution Content-Addressed FileProvider Cache (Spec 3B)
 */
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
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.manas.livingpet.core.WidgetFrameLimits
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.SecuritySanitizer

/**
 * Powered by ALWAYS POSSIBLE — Shared content-addressed multi-resolution FileProvider frame cache
 * storing PNG frames directly inside `cacheDir/widget_frames/` using:
 * `<petId>_<emotion>_<targetWidthPx>x<targetHeightPx>_f<0..5>.png`
 *
 * Instant Retention Rule: NEVER purges prior resolution or aspect-ratio PNGs on widget resize.
 * Cache hits touch `lastModified`, skip Canvas rendering (`0ms`), grant launcher read permissions,
 * and bind FileProvider URIs immediately, while background LRU trimming enforces a 96 MB cap.
 */
object WidgetFrameCache {

  const val CACHE_ROOT_FOLDER = "widget_frames"
  const val MAX_CACHE_BYTES = 96L * 1024L * 1024L
  private const val FILE_PROVIDER_SUFFIX = ".fileprovider"

  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val writeLock = Any()

  private val EXPLICIT_LAUNCHER_PACKAGES =
    listOf(
      "com.android.launcher",
      "com.oppo.launcher",
    )

  fun authorityFor(context: Context): String = "${context.packageName}$FILE_PROVIDER_SUFFIX"

  fun cacheRootDir(context: Context): File =
    File(context.cacheDir, CACHE_ROOT_FOLDER).apply { mkdirs() }

  fun frameFileName(
    petId: String,
    emotionTag: String,
    widthPx: Int,
    heightPx: Int,
    frameIndex: Int,
  ): String {
    val safePet = sanitizeToken(petId)
    val safeEmotion = sanitizeToken(emotionTag)
    val w = widthPx.coerceAtLeast(32)
    val h = heightPx.coerceAtLeast(32)
    return "${safePet}_${safeEmotion}_${w}x${h}_f${frameIndex}.png"
  }

  fun frameFilesFor(
    context: Context,
    petId: String,
    emotionTag: String,
    widthPx: Int,
    heightPx: Int,
    frameCount: Int = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
  ): List<File> {
    val root = cacheRootDir(context)
    return (0 until frameCount).mapNotNull { idx ->
      SecuritySanitizer.resolveSafeChild(
        root,
        frameFileName(petId, emotionTag, widthPx, heightPx, idx),
      )
    }
  }

  /**
   * Resolves all active home launcher packages (`ACTION_MAIN` + `CATEGORY_HOME`, plus
   * `com.android.launcher` and `com.oppo.launcher` if installed).
   */
  fun resolveActiveLauncherPackages(context: Context): Set<String> {
    val packages = linkedSetOf<String>()
    val pm = context.packageManager
    val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    runCatching {
      pm.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        .mapNotNullTo(packages) { it.activityInfo?.packageName }
    }
    runCatching {
      pm.queryIntentActivities(homeIntent, 0)
        .mapNotNullTo(packages) { it.activityInfo?.packageName }
    }
    EXPLICIT_LAUNCHER_PACKAGES.forEach { pkg ->
      val installed =
        runCatching {
          pm.getPackageInfo(pkg, 0)
          true
        }.getOrDefault(false)
      if (installed) {
        packages.add(pkg)
      }
    }
    return packages.filter { it.isNotBlank() }.toSet()
  }

  fun getCachedFrameUrisIfHit(
    context: Context,
    petId: String,
    emotionTag: String,
    widthPx: Int,
    heightPx: Int,
    frameCount: Int = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
  ): List<Uri>? {
    val files = frameFilesFor(context, petId, emotionTag, widthPx, heightPx, frameCount)
    if (files.size != frameCount) return null
    if (!files.all { it.isFile && it.length() > 0L }) return null

    val now = System.currentTimeMillis()
    val authority = authorityFor(context)
    val launchers = resolveActiveLauncherPackages(context)

    return runCatching {
      files.map { file ->
        runCatching { file.setLastModified(now) }
        val uri = FileProvider.getUriForFile(context, authority, file)
        launchers.forEach { pkg ->
          runCatching {
            context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
        }
        uri
      }
    }.getOrNull()
  }

  fun storeRenderedFramesAndGetUris(
    context: Context,
    petId: String,
    emotionTag: String,
    widthPx: Int,
    heightPx: Int,
    frames: List<Bitmap>,
  ): List<Uri> {
    if (frames.isEmpty()) return emptyList()
    val root = cacheRootDir(context)
    val authority = authorityFor(context)
    val launchers = resolveActiveLauncherPackages(context)
    val now = System.currentTimeMillis()
    val uris = ArrayList<Uri>(frames.size)
    val writtenFiles = HashSet<String>(frames.size)

    synchronized(writeLock) {
      for (idx in frames.indices) {
        val bmp = frames[idx]
        if (bmp.isRecycled) continue
        val targetW = bmp.width.coerceAtLeast(32).takeIf { widthPx <= 0 } ?: widthPx
        val targetH = bmp.height.coerceAtLeast(32).takeIf { heightPx <= 0 } ?: heightPx
        val name = frameFileName(petId, emotionTag, targetW, targetH, idx)
        val outFile = SecuritySanitizer.resolveSafeChild(root, name) ?: continue
        val tmpFile = SecuritySanitizer.resolveSafeChild(root, "${name}.tmp") ?: outFile
        writtenFiles.add(outFile.name)

        FileOutputStream(tmpFile).use { fos ->
          bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
          fos.flush()
        }
        if (tmpFile != outFile) {
          if (!tmpFile.renameTo(outFile)) {
            tmpFile.copyTo(outFile, overwrite = true)
            tmpFile.delete()
          }
        }
        runCatching { outFile.setLastModified(now) }
        val uri = FileProvider.getUriForFile(context, authority, outFile)
        launchers.forEach { pkg ->
          runCatching {
            context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
        }
        uris.add(uri)
      }
    }

    // Background LRU eviction to keep cacheDir/widget_frames/ bounded under 96 MB
    val appContext = context.applicationContext
    ioScope.launch {
      evictLruIfNeeded(appContext, protectedFileNames = writtenFiles)
    }

    return if (uris.size == frames.size) uris else emptyList()
  }

  /**
   * Instant cache-first resolution + RemoteViews URI binding.
   * On cache hit, returns immediately without invoking [renderFrames].
   * On failure to bind FileProvider URIs, downscales to <= 144px inline bitmaps cleanly.
   */
  fun bindOrRenderFramesToRemoteViews(
    context: Context,
    views: RemoteViews,
    slotIds: IntArray,
    appWidgetId: Int,
    petId: String,
    emotionTag: String,
    widthPx: Int,
    heightPx: Int,
    frameCount: Int = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
    renderFrames: () -> List<Bitmap>,
  ): Boolean {
    // 1. Instant 0ms cache hit check
    val cachedUris =
      getCachedFrameUrisIfHit(
        context = context,
        petId = petId,
        emotionTag = emotionTag,
        widthPx = widthPx,
        heightPx = heightPx,
        frameCount = frameCount,
      )
    if (cachedUris != null && cachedUris.size == frameCount) {
      for (i in slotIds.indices) {
        views.setImageViewUri(slotIds[i], cachedUris[i % cachedUris.size])
      }
      return true
    }

    // 2. Render off main thread & write into multi-resolution cache (retaining prior sizes)
    val rendered = renderFrames()
    if (rendered.isEmpty()) return false

    val uriResult =
      runCatching {
        storeRenderedFramesAndGetUris(
          context = context,
          petId = petId,
          emotionTag = emotionTag,
          widthPx = widthPx,
          heightPx = heightPx,
          frames = rendered,
        )
      }
    val uris = uriResult.getOrNull()
    if (uris != null && uris.size == rendered.size) {
      for (i in slotIds.indices) {
        views.setImageViewUri(slotIds[i], uris[i % uris.size])
      }
      return true
    }

    uriResult.exceptionOrNull()?.let { err ->
      AppLogcatManager.recordError(
        "WidgetFrameCache",
        "FileProvider URI bind failed for widgetId=$appWidgetId (${widthPx}x${heightPx}); falling back to <=144px bitmap",
        err,
      )
    }
    val safeBitmaps = downscaleAspectForBinderFallback(rendered, WidgetPetRenderer.FRAME_SIZE_PX)
    for (i in slotIds.indices) {
      views.setImageViewBitmap(slotIds[i], safeBitmaps[i % safeBitmaps.size])
    }
    return false
  }

  fun evictLruIfNeeded(
    context: Context,
    maxBytes: Long = MAX_CACHE_BYTES,
    protectedFileNames: Set<String> = emptySet(),
  ): Long {
    return runCatching {
      val root = cacheRootDir(context)
      val allFiles =
        root.listFiles()
          ?.filter { it.isFile && !it.name.endsWith(".tmp") }
          .orEmpty()
      var totalBytes = allFiles.sumOf { it.length() }
      if (totalBytes <= maxBytes) return@runCatching 0L

      var removedBytes = 0L
      val candidates =
        allFiles
          .filter { it.name !in protectedFileNames }
          .sortedBy { it.lastModified() }
      for (file in candidates) {
        if (totalBytes <= maxBytes) break
        val len = file.length()
        if (file.delete()) {
          totalBytes -= len
          removedBytes += len
        }
      }
      removedBytes
    }.getOrDefault(0L)
  }

  fun totalCacheBytes(context: Context): Long {
    val root = cacheRootDir(context)
    return root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
  }

  fun downscaleAspectForBinderFallback(
    frames: List<Bitmap>,
    maxEdgePx: Int = WidgetPetRenderer.FRAME_SIZE_PX,
  ): List<Bitmap> {
    return frames.map { bmp ->
      if (bmp.isRecycled) return@map bmp
      val maxDim = max(bmp.width, bmp.height)
      if (maxDim <= maxEdgePx) return@map bmp
      val scale = maxEdgePx.toFloat() / maxDim.toFloat()
      val targetW = (bmp.width * scale).roundToInt().coerceAtLeast(32)
      val targetH = (bmp.height * scale).roundToInt().coerceAtLeast(32)
      Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
    }
  }

  private fun sanitizeToken(raw: String): String {
    return raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48).ifBlank { "pet" }
  }
}
