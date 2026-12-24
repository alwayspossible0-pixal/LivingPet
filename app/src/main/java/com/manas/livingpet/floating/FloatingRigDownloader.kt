/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Store / Resumable Rig Bundle Downloader with SHA-256 Guard
 */
package com.manas.livingpet.floating

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import com.manas.livingpet.BuildConfig
import com.manas.livingpet.core.NetworkResiliencePolicy
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.SecuritySanitizer

data class RigDownloadResult(
  val success: Boolean,
  val file: File? = null,
  val sha256: String? = null,
  val needsMeteredPrompt: Boolean = false,
  val cancelled: Boolean = false,
  val errorMessage: String? = null,
)

class FloatingRigDownloader(
  private val appContext: Context,
  private val httpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .followRedirects(true)
      .build(),
) {
  @Volatile private var activeCall: Call? = null
  @Volatile private var cancelledByUser: Boolean = false

  fun cancel(rigId: String, downloadsDir: File) {
    cancelledByUser = true
    runCatching { activeCall?.cancel() }
    activeCall = null
    deletePartial(rigId, downloadsDir)
  }

  fun deletePartial(rigId: String, downloadsDir: File) {
    val safeId = if (SecuritySanitizer.isSafeIdentifier(rigId)) rigId else return
    File(downloadsDir, "$safeId.part").takeIf { it.exists() }?.delete()
  }

  fun partialBytes(rigId: String, downloadsDir: File): Long {
    val safeId = if (SecuritySanitizer.isSafeIdentifier(rigId)) rigId else return 0L
    return File(downloadsDir, "$safeId.part").takeIf { it.exists() && it.isFile }?.length() ?: 0L
  }

  suspend fun downloadVerifiedRigBundle(
    rig: FloatingRigEntry,
    downloadsDir: File,
    bypassMeteredGuard: Boolean,
    onProgress: (Float, Long) -> Unit,
  ): RigDownloadResult {
    val url = rig.downloadUrl?.trim().orEmpty()
    val expectedSha = rig.expectedSha256?.trim()?.lowercase().orEmpty()
    if (!SecuritySanitizer.isSafeExternalHttpsUrl(url)) {
      return RigDownloadResult(success = false, errorMessage = "Blocked non-HTTPS rig bundle URL.")
    }
    if (expectedSha.length != 64) {
      return RigDownloadResult(success = false, errorMessage = "Missing valid SHA-256 checksum metadata.")
    }

    val net = NetworkResiliencePolicy.inspectConnection(appContext)
    if (!net.isConnected) {
      return RigDownloadResult(success = false, errorMessage = "Offline — connect to Wi-Fi or mobile data to install ${rig.name}.")
    }
    if (NetworkResiliencePolicy.shouldPromptBeforeLargeDownload(appContext, bypassPromptOnce = bypassMeteredGuard)) {
      return RigDownloadResult(success = false, needsMeteredPrompt = true)
    }

    if (!downloadsDir.exists()) downloadsDir.mkdirs()
    val partFile = SecuritySanitizer.resolveSafeChild(downloadsDir, "${rig.id}.part")
      ?: return RigDownloadResult(success = false, errorMessage = "Unsafe rig identifier.")
    val finalFile = SecuritySanitizer.resolveSafeChild(downloadsDir, "${rig.id}.bundle")
      ?: return RigDownloadResult(success = false, errorMessage = "Unsafe rig target path.")

    cancelledByUser = false
    var lastError: Throwable? = null

    for (attempt in 0 until MAX_ATTEMPTS) {
      if (cancelledByUser) {
        deletePartial(rig.id, downloadsDir)
        return RigDownloadResult(success = false, cancelled = true, errorMessage = "Download cancelled.")
      }
      if (rig.sizeBytes > 0L && partFile.exists() && partFile.length() > rig.sizeBytes) {
        partFile.delete()
      }
      val attemptOutcome =
        runCatching {
          downloadRangeAttempt(
            url = url,
            expectedTotal = rig.sizeBytes,
            partFile = partFile,
            onProgress = onProgress,
          )
        }
      if (attemptOutcome.isSuccess) {
        lastError = null
        break
      }
      lastError = attemptOutcome.exceptionOrNull()
      if (cancelledByUser) {
        deletePartial(rig.id, downloadsDir)
        return RigDownloadResult(success = false, cancelled = true, errorMessage = "Download cancelled.")
      }
      val transient = NetworkResiliencePolicy.isTransientNetworkException(lastError)
      if (!transient || attempt == MAX_ATTEMPTS - 1) break
      val backoff = NetworkResiliencePolicy.computeBackoffDelayMs(attempt)
      delay(backoff)
    }

    if (lastError != null || !partFile.exists() || partFile.length() <= 0L) {
      val saved = if (partFile.exists()) partFile.length() else 0L
      val msg = SecuritySanitizer.redactSecrets(lastError?.message ?: "Network error")
      return RigDownloadResult(
        success = false,
        errorMessage =
          if (saved > 0L) "Download interrupted (${saved / 1024} KB saved for Range resume): $msg"
          else "Rig download failed: $msg",
      )
    }

    // Mandatory SHA-256 verification before installing or activating
    val actualSha = FloatingPackCrypto.computeSha256Hex(partFile)
    if (!actualSha.equals(expectedSha, ignoreCase = true)) {
      partFile.delete()
      AppLogcatManager.recordWarn(
        "FloatingStore",
        "SHA-256 mismatch for ${rig.id}: expected ${expectedSha.take(12)} got ${actualSha.take(12)}",
      )
      return RigDownloadResult(
        success = false,
        sha256 = actualSha,
        errorMessage = "SHA-256 verification failed for ${rig.name}; partial download deleted.",
      )
    }

    if (finalFile.exists()) finalFile.delete()
    if (!partFile.renameTo(finalFile)) {
      partFile.copyTo(finalFile, overwrite = true)
      partFile.delete()
    }
    return RigDownloadResult(
      success = true,
      file = finalFile,
      sha256 = actualSha,
    )
  }

  internal fun downloadRangeAttempt(
    url: String,
    expectedTotal: Long,
    partFile: File,
    onProgress: (Float, Long) -> Unit,
  ) {
    var existing = if (partFile.exists() && partFile.length() > 0L) partFile.length() else 0L
    if (expectedTotal > 0L && existing == expectedTotal) {
      onProgress(1f, existing)
      return
    }
    val reqBuilder =
      Request.Builder()
        .url(url)
        .header("Accept", "application/octet-stream")
        .header("User-Agent", "LivingPet-FloatingStore/${BuildConfig.VERSION_NAME}")
        .get()
    if (existing > 0L) {
      reqBuilder.header("Range", "bytes=$existing-")
    }
    val call = httpClient.newCall(reqBuilder.build())
    activeCall = call
    try {
      call.execute().use { resp ->
        if (resp.code == 416 && existing > 0L) {
          partFile.delete()
          existing = 0L
          val fresh =
            Request.Builder()
              .url(url)
              .header("Accept", "application/octet-stream")
              .header("User-Agent", "LivingPet-FloatingStore/${BuildConfig.VERSION_NAME}")
              .get()
              .build()
          httpClient.newCall(fresh).execute().use { retryResp ->
            if (!retryResp.isSuccessful) throw IOException("HTTP ${retryResp.code}")
            streamToPart(retryResp, 0L, expectedTotal, partFile, onProgress)
          }
          return
        }
        if (!resp.isSuccessful) {
          throw IOException("HTTP ${resp.code}")
        }
        streamToPart(resp, existing, expectedTotal, partFile, onProgress)
      }
    } finally {
      activeCall = null
    }
  }

  private fun streamToPart(
    response: okhttp3.Response,
    existingOffset: Long,
    expectedTotal: Long,
    partFile: File,
    onProgress: (Float, Long) -> Unit,
  ) {
    val body = response.body ?: throw IOException("Empty rig download body")
    val isAppend = response.code == 206 && existingOffset > 0L
    val startOffset = if (isAppend) existingOffset else 0L
    if (!isAppend && partFile.exists()) {
      partFile.delete()
    }
    val rem = body.contentLength()
    val total =
      when {
        rem > 0L -> startOffset + rem
        expectedTotal > 0L -> expectedTotal
        else -> 0L
      }
    var downloaded = startOffset
    val buf = ByteArray(16 * 1024)
    body.byteStream().use { input ->
      FileOutputStream(partFile, isAppend).use { out ->
        while (true) {
          if (cancelledByUser) throw IOException("Cancelled by user")
          val read = input.read(buf)
          if (read == -1) break
          out.write(buf, 0, read)
          downloaded += read
          val pct = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
          onProgress(pct, downloaded)
        }
        out.flush()
      }
    }
  }

  companion object {
    private const val MAX_ATTEMPTS = 3
  }
}
