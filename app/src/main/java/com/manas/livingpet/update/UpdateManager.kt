/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Updates / GitHub Releases OTA Checker, Verifier & Installer
 */
package com.manas.livingpet.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import com.manas.livingpet.BuildConfig
import com.manas.livingpet.core.NetworkResiliencePolicy
import com.manas.livingpet.security.SecuritySanitizer

enum class UpdateChannel(val prefValue: String, val label: String) {
  STABLE_ONLY("stable", "Stable Only"),
  INCLUDE_PRERELEASES("prerelease", "Include Pre-releases (Alpha/Beta/RC)");

  companion object {
    fun fromPref(raw: String?): UpdateChannel {
      return entries.firstOrNull { it.prefValue.equals(raw?.trim(), ignoreCase = true) }
        ?: STABLE_ONLY
    }
  }
}

sealed class SemVerPreReleasePart : Comparable<SemVerPreReleasePart> {
  data class Numeric(val number: Long) : SemVerPreReleasePart()
  data class AlphaNum(val text: String) : SemVerPreReleasePart()

  override fun compareTo(other: SemVerPreReleasePart): Int {
    return when {
      this is Numeric && other is Numeric -> this.number.compareTo(other.number)
      this is Numeric && other is AlphaNum -> -1
      this is AlphaNum && other is Numeric -> 1
      this is AlphaNum && other is AlphaNum ->
        this.text.lowercase(Locale.US).compareTo(other.text.lowercase(Locale.US))
      else -> 0
    }
  }
}

data class SemVer(
  val major: Int,
  val minor: Int,
  val patch: Int,
  val preRelease: List<SemVerPreReleasePart> = emptyList(),
  val normalized: String = buildString {
    append(major).append('.').append(minor).append('.').append(patch)
    if (preRelease.isNotEmpty()) {
      append('-')
      append(
        preRelease.joinToString(".") { part ->
          when (part) {
            is SemVerPreReleasePart.Numeric -> part.number.toString()
            is SemVerPreReleasePart.AlphaNum -> part.text
          }
        },
      )
    }
  },
) : Comparable<SemVer> {

  val isPreRelease: Boolean
    get() = preRelease.isNotEmpty()

  override fun compareTo(other: SemVer): Int {
    if (major != other.major) return major.compareTo(other.major)
    if (minor != other.minor) return minor.compareTo(other.minor)
    if (patch != other.patch) return patch.compareTo(other.patch)

    val thisPre = preRelease
    val otherPre = other.preRelease
    if (thisPre.isEmpty() && otherPre.isEmpty()) return 0
    if (thisPre.isEmpty()) return 1
    if (otherPre.isEmpty()) return -1

    val minLen = minOf(thisPre.size, otherPre.size)
    for (i in 0 until minLen) {
      val cmp = thisPre[i].compareTo(otherPre[i])
      if (cmp != 0) return cmp
    }
    return thisPre.size.compareTo(otherPre.size)
  }

  companion object {
    fun parse(raw: String?): SemVer? {
      val cleaned =
        raw?.trim()
          ?.removePrefix("v")
          ?.removePrefix("V")
          ?.substringBefore('+')
          ?.trim()
          ?: return null
      if (cleaned.isEmpty()) return null

      val dashIdx = cleaned.indexOf('-')
      val coreStr = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
      val preStr = if (dashIdx >= 0) cleaned.substring(dashIdx + 1) else ""

      val coreParts = coreStr.split('.')
      if (coreParts.isEmpty() || coreParts.size > 4) return null
      val nums = coreParts.map { it.toIntOrNull() ?: return null }
      if (nums.any { it < 0 }) return null

      val major = nums.getOrElse(0) { 0 }
      val minor = nums.getOrElse(1) { 0 }
      val patch = nums.getOrElse(2) { 0 }

      val preParts =
        if (preStr.isBlank()) {
          emptyList()
        } else {
          preStr
            .split('.')
            .filter { it.isNotBlank() }
            .map { token ->
              val numeric = token.toLongOrNull()
              if (numeric != null && numeric >= 0L && token.all { it.isDigit() }) {
                SemVerPreReleasePart.Numeric(numeric)
              } else {
                SemVerPreReleasePart.AlphaNum(token)
              }
            }
        }

      return SemVer(major = major, minor = minor, patch = patch, preRelease = preParts)
    }

    fun isRemoteNewer(remoteTag: String?, currentVersion: String?): Boolean {
      val remote = parse(remoteTag) ?: return false
      val current = parse(currentVersion) ?: return true
      return remote > current
    }
  }
}

data class AvailableUpdate(
  val tagName: String,
  val releaseName: String,
  val releaseNotesMarkdown: String,
  val apkDownloadUrl: String,
  val apkFileName: String,
  val apkSizeBytes: Long,
  val sha256SumsUrl: String?,
  val isPrerelease: Boolean,
  val publishedAt: String = "",
)

data class OtaUpdateUiState(
  val currentVersion: String = BuildConfig.VERSION_NAME,
  val channel: UpdateChannel = UpdateChannel.STABLE_ONLY,
  val isChecking: Boolean = false,
  val isDownloading: Boolean = false,
  val isVerifying: Boolean = false,
  val downloadProgress: Float = 0f,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 0L,
  val resumablePartialBytes: Long = 0L,
  val availableUpdate: AvailableUpdate? = null,
  val verifiedApkFile: File? = null,
  val verifiedSha256: String? = null,
  val needsUnknownAppSourcesPermission: Boolean = false,
  val awaitingMeteredConfirmation: Boolean = false,
  val activeNetworkLabel: String = "",
  val showUpdateDialog: Boolean = false,
  val statusMessage: String = "Installed v${BuildConfig.VERSION_NAME} · Ready to check GitHub Releases",
  val errorMessage: String? = null,
) {
  val downloadedMb: Double
    get() = downloadedBytes / (1024.0 * 1024.0)

  val totalMb: Double
    get() = totalBytes / (1024.0 * 1024.0)
}

sealed class InstallLaunchResult {
  data class LaunchedInstaller(val apkUri: Uri) : InstallLaunchResult()
  data object RequestedUnknownSourcesPermission : InstallLaunchResult()
  data object AwaitingMeteredConfirmation : InstallLaunchResult()
  data object CancelledByUser : InstallLaunchResult()
  data class Failed(val reason: String) : InstallLaunchResult()
}

class UpdateManager private constructor(private val context: Context) {

  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(false)
      .addNetworkInterceptor { chain ->
        val reqUrl = chain.request().url.toString()
        if (!SecuritySanitizer.isSafeExternalHttpsUrl(reqUrl)) {
          throw IllegalStateException("Blocked unsafe redirect/URL: $reqUrl")
        }
        chain.proceed(chain.request())
      }
      .build()
  }

  private val _uiState =
    MutableStateFlow(
      OtaUpdateUiState(
        currentVersion = BuildConfig.VERSION_NAME,
        channel = UpdateChannel.fromPref(prefs.getString(KEY_UPDATE_CHANNEL, null)),
        statusMessage = "Installed v${BuildConfig.VERSION_NAME} · Ready to check GitHub Releases",
      ),
    )
  val uiState: StateFlow<OtaUpdateUiState> = _uiState.asStateFlow()

  private var pendingAutoInstallOnResume = false
  @Volatile private var userCancelledDownload = false
  @Volatile private var activeDownloadCall: Call? = null

  fun setChannel(channel: UpdateChannel) {
    prefs.edit().putString(KEY_UPDATE_CHANNEL, channel.prefValue).apply()
    val current = _uiState.value
    _uiState.value =
      current.copy(
        channel = channel,
        errorMessage = null,
        statusMessage =
          "Channel: ${channel.label} · Installed v${current.currentVersion}",
      )
  }

  fun openUpdateDialog() {
    if (_uiState.value.availableUpdate != null) {
      _uiState.value = _uiState.value.copy(showUpdateDialog = true)
    }
  }

  fun dismissUpdateDialog() {
    _uiState.value = _uiState.value.copy(showUpdateDialog = false)
  }

  internal fun seedVerifiedApkForTest(apkFile: File?, sha256: String? = null) {
    pendingAutoInstallOnResume = false
    _uiState.value =
      _uiState.value.copy(
        verifiedApkFile = apkFile,
        verifiedSha256 = sha256,
        needsUnknownAppSourcesPermission = false,
        errorMessage = null,
      )
  }

  fun dismissMeteredPrompt() {
    _uiState.value =
      _uiState.value.copy(
        awaitingMeteredConfirmation = false,
        statusMessage = "Waiting for Wi-Fi before downloading APK.",
      )
  }

  fun cancelDownload() {
    userCancelledDownload = true
    pendingAutoInstallOnResume = false
    runCatching { activeDownloadCall?.cancel() }
    activeDownloadCall = null
    val removed = deletePartialApks()
    _uiState.value =
      _uiState.value.copy(
        isDownloading = false,
        isVerifying = false,
        awaitingMeteredConfirmation = false,
        downloadProgress = 0f,
        downloadedBytes = 0L,
        resumablePartialBytes = 0L,
        errorMessage = null,
        statusMessage =
          if (removed > 0) "Download cancelled · partial APK cleaned"
          else "Download cancelled",
      )
  }

  fun refreshPartialBytesState() {
    val downloadsDir = getOtaDownloadsDir(appContext)
    val partialBytes =
      downloadsDir.listFiles()
        ?.filter { it.isFile && it.name.endsWith(".apk.part", ignoreCase = true) }
        ?.sumOf { it.length() }
        ?: 0L
    if (partialBytes != _uiState.value.resumablePartialBytes) {
      _uiState.value = _uiState.value.copy(resumablePartialBytes = partialBytes)
    }
  }

  suspend fun checkForUpdates(): AvailableUpdate? = withContext(Dispatchers.IO) {
    val channel = _uiState.value.channel
    val currentVersion = _uiState.value.currentVersion
    _uiState.value =
      _uiState.value.copy(
        isChecking = true,
        errorMessage = null,
        statusMessage = "Checking $GITHUB_OWNER/$GITHUB_REPO (${channel.label})...",
      )

    try {
      if (!SecuritySanitizer.isSafeExternalHttpsUrl(GITHUB_RELEASES_API_URL)) {
        throw IllegalStateException("Releases API URL failed HTTPS safety check.")
      }

      val request =
        Request.Builder()
          .url(GITHUB_RELEASES_API_URL)
          .header("Accept", "application/vnd.github+json")
          .header("X-GitHub-Api-Version", "2022-11-28")
          .header("User-Agent", "LivingPet-OTA/${BuildConfig.VERSION_NAME}")
          .get()
          .build()

      val rawJson =
        httpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            throw IllegalStateException("GitHub API HTTP ${response.code}")
          }
          response.body?.string() ?: throw IllegalStateException("Empty GitHub Releases response")
        }

      val latestUpdate =
        selectBestRelease(
          releasesJson = rawJson,
          currentVersion = currentVersion,
          channel = channel,
        )

      if (latestUpdate != null) {
        _uiState.value =
          _uiState.value.copy(
            isChecking = false,
            availableUpdate = latestUpdate,
            verifiedApkFile = null,
            verifiedSha256 = null,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            totalBytes = latestUpdate.apkSizeBytes,
            showUpdateDialog = true,
            errorMessage = null,
            statusMessage = "Update available: ${latestUpdate.tagName} (${formatMb(latestUpdate.apkSizeBytes)} MB)",
          )
      } else {
        _uiState.value =
          _uiState.value.copy(
            isChecking = false,
            availableUpdate = null,
            showUpdateDialog = false,
            errorMessage = null,
            statusMessage = "Up to date on v$currentVersion (${channel.label})",
          )
      }
      latestUpdate
    } catch (err: Throwable) {
      val cleanMsg = SecuritySanitizer.redactSecrets(err.message ?: "Network error")
      _uiState.value =
        _uiState.value.copy(
          isChecking = false,
          errorMessage = "Update check failed: $cleanMsg",
          statusMessage = "Update check failed",
        )
      null
    }
  }

  suspend fun downloadAndInstallUpdate(
    bypassMeteredGuard: Boolean = false,
  ): InstallLaunchResult = withContext(Dispatchers.IO) {
    val state = _uiState.value
    val existingVerified = state.verifiedApkFile
    if (existingVerified != null && existingVerified.exists() && existingVerified.length() > 0L) {
      return@withContext launchApkInstaller(existingVerified)
    }

    val update = state.availableUpdate
      ?: return@withContext InstallLaunchResult.Failed("No update metadata loaded.")

    if (state.isDownloading || state.isVerifying) {
      return@withContext InstallLaunchResult.Failed("Download already in progress.")
    }

    val netState = NetworkResiliencePolicy.inspectConnection(appContext)
    if (!netState.isConnected) {
      _uiState.value =
        state.copy(
          awaitingMeteredConfirmation = false,
          activeNetworkLabel = netState.transportLabel,
          errorMessage = "No internet connection. Connect to Wi-Fi or mobile data and retry.",
          statusMessage = "Offline · Update paused",
        )
      return@withContext InstallLaunchResult.Failed("Device offline.")
    }

    if (NetworkResiliencePolicy.shouldPromptBeforeLargeDownload(appContext, bypassPromptOnce = bypassMeteredGuard)) {
      _uiState.value =
        state.copy(
          awaitingMeteredConfirmation = true,
          activeNetworkLabel = netState.transportLabel,
          errorMessage = null,
          statusMessage = "Paused on ${netState.transportLabel} · Confirm to download (${formatMb(update.apkSizeBytes)} MB)",
        )
      return@withContext InstallLaunchResult.AwaitingMeteredConfirmation
    }

    userCancelledDownload = false

    val downloadsDir = getOtaDownloadsDir(appContext)
    val safeFileName =
      SecuritySanitizer.sanitizeFileName(
        update.apkFileName,
        fallback = "LivingPet-${update.tagName}-arm64.apk",
      )
    val targetFile =
      SecuritySanitizer.resolveSafeChild(downloadsDir, safeFileName)
        ?: return@withContext failDownload("Invalid APK file path.")
    val partFile =
      SecuritySanitizer.resolveSafeChild(downloadsDir, "$safeFileName.part")
        ?: return@withContext failDownload("Invalid staging file path.")

    val initialPartial = if (partFile.exists() && partFile.length() > 0L) partFile.length() else 0L
    _uiState.value =
      state.copy(
        isDownloading = true,
        isVerifying = false,
        awaitingMeteredConfirmation = false,
        activeNetworkLabel = netState.transportLabel,
        downloadProgress =
          if (update.apkSizeBytes > 0L && initialPartial > 0L) {
            (initialPartial.toFloat() / update.apkSizeBytes.toFloat()).coerceIn(0f, 0.99f)
          } else {
            0f
          },
        downloadedBytes = initialPartial,
        totalBytes = update.apkSizeBytes.coerceAtLeast(0L),
        resumablePartialBytes = initialPartial,
        errorMessage = null,
        statusMessage =
          if (initialPartial > 0L) "Resuming ${update.apkFileName} (${formatMb(initialPartial)} MB saved)..."
          else "Downloading ${update.apkFileName}...",
      )

    try {
      var expectedSha256: String? = null
      val sumsUrl = update.sha256SumsUrl
      if (!sumsUrl.isNullOrBlank()) {
        _uiState.value = _uiState.value.copy(statusMessage = "Fetching SHA256SUMS.txt...")
        val sumsText = downloadTextAsset(sumsUrl)
        expectedSha256 =
          parseSha256ForAsset(sumsText, update.apkFileName)
            ?: return@withContext failDownload(
              "SHA256SUMS.txt is missing an entry for ${update.apkFileName}. Aborted for safety.",
              preservePartialFile = false,
              specificTarget = targetFile,
            )
      }

      if (!SecuritySanitizer.isSafeExternalHttpsUrl(update.apkDownloadUrl)) {
        return@withContext failDownload("Blocked non-HTTPS APK download URL.", preservePartialFile = false, specificTarget = targetFile)
      }

      if (update.apkSizeBytes > 0L && partFile.exists() && partFile.length() > update.apkSizeBytes) {
        partFile.delete()
      }

      var lastErr: Throwable? = null
      var completed =
        update.apkSizeBytes > 0L &&
          partFile.exists() &&
          partFile.length() == update.apkSizeBytes

      for (attempt in 0 until MAX_DOWNLOAD_ATTEMPTS) {
        if (completed) break
        if (userCancelledDownload) {
          deletePartialApks(targetFile)
          return@withContext InstallLaunchResult.CancelledByUser
        }
        try {
          downloadApkRangeAttempt(
            downloadUrl = update.apkDownloadUrl,
            expectedTotalBytes = update.apkSizeBytes,
            partFile = partFile,
          )
          completed = true
          break
        } catch (err: Throwable) {
          lastErr = err
          if (userCancelledDownload) {
            deletePartialApks(targetFile)
            return@withContext InstallLaunchResult.CancelledByUser
          }
          val isRetryable =
            attempt + 1 < MAX_DOWNLOAD_ATTEMPTS &&
              (NetworkResiliencePolicy.isTransientNetworkException(err) || err is IOException)
          if (!isRetryable) {
            throw err
          }
          val backoffMs = NetworkResiliencePolicy.computeBackoffDelayMs(attempt)
          val savedNow = if (partFile.exists()) partFile.length() else 0L
          _uiState.value =
            _uiState.value.copy(
              isDownloading = true,
              resumablePartialBytes = savedNow,
              downloadedBytes = savedNow,
              statusMessage =
                "Connection hiccup (${formatMb(savedNow)} MB saved) · retrying in ${backoffMs}ms (${attempt + 1}/$MAX_DOWNLOAD_ATTEMPTS)...",
            )
          delay(backoffMs)
        }
      }

      if (!completed) {
        throw (lastErr ?: IOException("APK download failed after $MAX_DOWNLOAD_ATTEMPTS attempts"))
      }

      if (userCancelledDownload) {
        deletePartialApks(targetFile)
        return@withContext InstallLaunchResult.CancelledByUser
      }

      if (!partFile.exists() || partFile.length() <= 0L) {
        deletePartialApks(targetFile)
        return@withContext failDownload("Downloaded APK file is empty.", preservePartialFile = false, specificTarget = targetFile)
      }

      val finalSize = partFile.length()
      _uiState.value =
        _uiState.value.copy(
          isDownloading = false,
          isVerifying = true,
          downloadProgress = 1f,
          downloadedBytes = finalSize,
          totalBytes = finalSize,
          statusMessage =
            if (expectedSha256 != null) "Verifying SHA-256 checksum..."
            else "Finalizing APK package...",
        )

      val actualSha256 = computeSha256(partFile)
      if (expectedSha256 != null && !actualSha256.equals(expectedSha256, ignoreCase = true)) {
        // Policy: Clean partial APK on SHA-256 mismatch
        deletePartialApks(targetFile)
        return@withContext failDownload(
          "SHA-256 checksum mismatch! Expected ${expectedSha256.take(12)}…, got ${actualSha256.take(12)}…",
          preservePartialFile = false,
          specificTarget = targetFile,
        )
      }

      if (targetFile.exists()) targetFile.delete()
      val renamed = partFile.renameTo(targetFile)
      val finalApkFile =
        if (renamed) {
          targetFile
        } else {
          partFile.copyTo(targetFile, overwrite = true)
          partFile.delete()
          targetFile
        }

      _uiState.value =
        _uiState.value.copy(
          isDownloading = false,
          isVerifying = false,
          downloadProgress = 1f,
          resumablePartialBytes = 0L,
          verifiedApkFile = finalApkFile,
          verifiedSha256 = actualSha256,
          errorMessage = null,
          statusMessage =
            if (expectedSha256 != null) "SHA-256 verified (${actualSha256.take(12)}…) · Ready to install"
            else "Downloaded ${update.tagName} · Ready to install",
        )

      launchApkInstaller(finalApkFile)
    } catch (err: Throwable) {
      if (userCancelledDownload) {
        deletePartialApks(targetFile)
        return@withContext InstallLaunchResult.CancelledByUser
      }
      // Policy: Preserve partial .apk.part across flaky network interruptions so user can resume!
      val savedPartial = if (partFile.exists()) partFile.length() else 0L
      val cleanMsg = SecuritySanitizer.redactSecrets(err.message ?: "Network error")
      val resumeHint =
        if (savedPartial > 0L) "Download interrupted (${formatMb(savedPartial)} MB saved for Range resume): $cleanMsg"
        else "Download failed: $cleanMsg"
      failDownload(
        message = resumeHint,
        preservePartialFile = savedPartial > 0L,
        specificTarget = targetFile,
      )
    }
  }

  internal fun downloadApkRangeAttempt(
    downloadUrl: String,
    expectedTotalBytes: Long,
    partFile: File,
    callClient: OkHttpClient = httpClient,
  ) {
    var existingBytes = if (partFile.exists() && partFile.length() > 0L) partFile.length() else 0L
    val reqBuilder =
      Request.Builder()
        .url(downloadUrl)
        .header("Accept", "application/octet-stream")
        .header("User-Agent", "LivingPet-OTA/${BuildConfig.VERSION_NAME}")
        .get()
    if (existingBytes > 0L) {
      reqBuilder.header("Range", "bytes=$existingBytes-")
    }
    val call = callClient.newCall(reqBuilder.build())
    activeDownloadCall = call
    try {
      call.execute().use { response ->
        if (response.code == 416 && existingBytes > 0L) {
          // Remote file changed or offset exceeded length -> restart cleanly from byte 0
          partFile.delete()
          existingBytes = 0L
          val freshReq =
            Request.Builder()
              .url(downloadUrl)
              .header("Accept", "application/octet-stream")
              .header("User-Agent", "LivingPet-OTA/${BuildConfig.VERSION_NAME}")
              .get()
              .build()
          val freshCall = callClient.newCall(freshReq)
          activeDownloadCall = freshCall
          freshCall.execute().use { retryResp ->
            if (!retryResp.isSuccessful) {
              throw IOException("APK download HTTP ${retryResp.code}")
            }
            streamApkBody(retryResp, existingOffset = 0L, expectedTotalBytes = expectedTotalBytes, partFile = partFile)
          }
          return
        }
        if (!response.isSuccessful) {
          throw IOException("APK download HTTP ${response.code}")
        }
        streamApkBody(response, existingOffset = existingBytes, expectedTotalBytes = expectedTotalBytes, partFile = partFile)
      }
    } finally {
      activeDownloadCall = null
    }
  }

  private fun streamApkBody(
    response: okhttp3.Response,
    existingOffset: Long,
    expectedTotalBytes: Long,
    partFile: File,
  ) {
    val body = response.body ?: throw IOException("Empty APK download stream")
    val isAppend = response.code == 206 && existingOffset > 0L
    val startOffset = if (isAppend) existingOffset else 0L
    val totalFromRange = parseContentRangeTotal(response.header("Content-Range"))
    val remainingLen = body.contentLength()
    val contentLength =
      when {
        totalFromRange != null && totalFromRange > 0L -> totalFromRange
        remainingLen > 0L -> startOffset + remainingLen
        expectedTotalBytes > 0L -> expectedTotalBytes
        else -> 0L
      }

    var downloaded = startOffset
    var lastUiUpdateMs = 0L
    val buffer = ByteArray(16 * 1024)
    if (!isAppend && partFile.exists()) {
      partFile.delete()
    }

    body.byteStream().use { input ->
      FileOutputStream(partFile, isAppend).use { output ->
        while (true) {
          if (userCancelledDownload) {
            throw IOException("Cancelled by user")
          }
          val read = input.read(buffer)
          if (read == -1) break
          output.write(buffer, 0, read)
          downloaded += read

          val now = System.currentTimeMillis()
          if (now - lastUiUpdateMs >= 80L) {
            lastUiUpdateMs = now
            val progress =
              if (contentLength > 0L) (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
              else 0f
            _uiState.value =
              _uiState.value.copy(
                isDownloading = true,
                downloadProgress = progress,
                downloadedBytes = downloaded,
                totalBytes = contentLength,
                resumablePartialBytes = downloaded,
                statusMessage = formatDownloadProgressText(downloaded, contentLength, progress, isResumed = isAppend),
              )
          }
        }
        output.flush()
      }
    }
  }

  fun deletePartialApks(specificTarget: File? = null): Int {
    var removed = 0
    val downloadsDir = getOtaDownloadsDir(appContext)
    specificTarget?.let { target ->
      val specificPart = File(target.parentFile ?: downloadsDir, "${target.name}.part")
      if (specificPart.exists() && specificPart.delete()) removed++
      if (target.exists() && target.delete()) removed++
    }
    downloadsDir.listFiles()?.forEach { file ->
      if (file.isFile && file.name.endsWith(".apk.part", ignoreCase = true)) {
        if (file.delete()) removed++
      }
    }
    return removed
  }

  fun launchApkInstaller(apkFile: File): InstallLaunchResult {
    if (!apkFile.exists() || apkFile.length() <= 0L) {
      _uiState.value =
        _uiState.value.copy(
          verifiedApkFile = null,
          verifiedSha256 = null,
        )
      return InstallLaunchResult.Failed("APK file is missing; please re-download.")
    }

    val intent =
      runCatching { buildInstallOrPermissionIntent(appContext, apkFile) }
        .getOrElse { err ->
          val reason = "Unable to prepare APK installer intent: ${err.message ?: "FileProvider error"}"
          _uiState.value = _uiState.value.copy(errorMessage = reason)
          return InstallLaunchResult.Failed(reason)
        }
    return if (intent.action == Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) {
      pendingAutoInstallOnResume = true
      _uiState.value =
        _uiState.value.copy(
          needsUnknownAppSourcesPermission = true,
          statusMessage = "Enable 'Install unknown apps' for Living Pet, then return to auto-install.",
        )
      runCatching {
        appContext.startActivity(intent)
        InstallLaunchResult.RequestedUnknownSourcesPermission
      }.getOrElse { err ->
        pendingAutoInstallOnResume = false
        val reason = "Could not open Unknown App Sources settings: ${err.message ?: "unavailable"}"
        _uiState.value = _uiState.value.copy(errorMessage = reason)
        InstallLaunchResult.Failed(reason)
      }
    } else {
      pendingAutoInstallOnResume = false
      _uiState.value =
        _uiState.value.copy(
          needsUnknownAppSourcesPermission = false,
          statusMessage = "Launching Android package installer...",
        )
      runCatching {
        appContext.startActivity(intent)
        InstallLaunchResult.LaunchedInstaller(intent.data ?: Uri.EMPTY)
      }.getOrElse { err ->
        val reason = "Unable to launch package installer: ${err.message ?: "unknown error"}"
        _uiState.value = _uiState.value.copy(errorMessage = reason)
        InstallLaunchResult.Failed(reason)
      }
    }
  }

  fun onAppResumed() {
    val canInstall = canRequestPackageInstalls(appContext)
    val apk = _uiState.value.verifiedApkFile
    if (apk == null || !apk.exists() || apk.length() <= 0L) {
      pendingAutoInstallOnResume = false
      _uiState.value =
        _uiState.value.copy(
          needsUnknownAppSourcesPermission = !canInstall,
          verifiedApkFile = if (apk != null && !apk.exists()) null else apk,
          verifiedSha256 = if (apk != null && !apk.exists()) null else _uiState.value.verifiedSha256,
        )
      return
    }
    if (pendingAutoInstallOnResume && canInstall) {
      pendingAutoInstallOnResume = false
      launchApkInstaller(apk)
    } else {
      _uiState.value =
        _uiState.value.copy(
          needsUnknownAppSourcesPermission = !canInstall,
          statusMessage =
            if (!canInstall && pendingAutoInstallOnResume) {
              "Install unknown apps still disabled. Enable it in Settings or tap Install again."
            } else {
              _uiState.value.statusMessage
            },
        )
    }
  }

  private fun failDownload(
    message: String,
    preservePartialFile: Boolean = false,
    specificTarget: File? = null,
  ): InstallLaunchResult.Failed {
    pendingAutoInstallOnResume = false
    val savedPartial =
      if (preservePartialFile && specificTarget != null) {
        File(specificTarget.parentFile ?: getOtaDownloadsDir(appContext), "${specificTarget.name}.part")
          .takeIf { it.exists() }
          ?.length() ?: 0L
      } else {
        0L
      }
    _uiState.value =
      _uiState.value.copy(
        isDownloading = false,
        isVerifying = false,
        awaitingMeteredConfirmation = false,
        downloadProgress =
          if (savedPartial > 0L && _uiState.value.totalBytes > 0L) {
            (savedPartial.toFloat() / _uiState.value.totalBytes.toFloat()).coerceIn(0f, 0.99f)
          } else {
            0f
          },
        downloadedBytes = savedPartial,
        resumablePartialBytes = savedPartial,
        verifiedApkFile = null,
        verifiedSha256 = null,
        errorMessage = message,
        statusMessage = if (savedPartial > 0L) "Paused (${formatMb(savedPartial)} MB saved)" else "Update aborted",
      )
    return InstallLaunchResult.Failed(message)
  }

  private fun downloadTextAsset(url: String): String {
    if (!SecuritySanitizer.isSafeExternalHttpsUrl(url)) {
      throw IllegalStateException("Blocked non-HTTPS checksum URL")
    }
    val req =
      Request.Builder()
        .url(url)
        .header("Accept", "text/plain, application/octet-stream")
        .header("User-Agent", "LivingPet-OTA/${BuildConfig.VERSION_NAME}")
        .get()
        .build()
    httpClient.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) {
        throw IllegalStateException("SHA256SUMS.txt HTTP ${resp.code}")
      }
      return resp.body?.string() ?: throw IllegalStateException("Empty SHA256SUMS.txt")
    }
  }

  companion object {
    const val GITHUB_OWNER = "alwayspossible0-pixal"
    const val GITHUB_REPO = "LivingPet"
    const val GITHUB_RELEASES_API_URL =
      "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases"

    private const val PREFS_NAME = "living_pet_prefs"
    private const val KEY_UPDATE_CHANNEL = "ota_update_channel"
    private const val MAX_DOWNLOAD_ATTEMPTS = 3
    private val SHA256_LINE_REGEX = Regex("^([A-Fa-f0-9]{64})(?:\\s+[*]?(.+))?$")
    private val CONTENT_RANGE_TOTAL_REGEX = Regex("bytes\\s+\\d+-\\d+/(\\d+)", RegexOption.IGNORE_CASE)

    fun parseContentRangeTotal(header: String?): Long? {
      val clean = header?.trim() ?: return null
      val m = CONTENT_RANGE_TOTAL_REGEX.find(clean) ?: return null
      return m.groupValues[1].toLongOrNull()
    }

    @Volatile
    private var instance: UpdateManager? = null

    fun getInstance(context: Context): UpdateManager {
      val appCtx = context.applicationContext
      val current = instance
      if (current != null && current.appContext === appCtx) {
        return current
      }
      return synchronized(this) {
        val checked = instance
        if (checked != null && checked.appContext === appCtx) {
          checked
        } else {
          UpdateManager(appCtx).also { instance = it }
        }
      }
    }

    fun getOtaDownloadsDir(context: Context): File {
      val extDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
      return (extDir ?: File(context.filesDir, "Download")).apply { mkdirs() }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
      return context.packageManager.canRequestPackageInstalls()
    }

    fun buildInstallOrPermissionIntent(context: Context, apkFile: File): Intent {
      if (!canRequestPackageInstalls(context)) {
        return Intent(
          Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
          Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      val authority = "${context.packageName}.fileprovider"
      val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
      return Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }

    fun selectBestRelease(
      releasesJson: String,
      currentVersion: String,
      channel: UpdateChannel,
    ): AvailableUpdate? {
      val array = JSONArray(releasesJson)
      var bestPair: Pair<SemVer, AvailableUpdate>? = null

      for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        if (obj.optBoolean("draft", false)) continue

        val tagName = obj.optString("tag_name", "").trim()
        val parsedVer = SemVer.parse(tagName) ?: continue
        val isPre = obj.optBoolean("prerelease", false) || parsedVer.isPreRelease

        if (channel == UpdateChannel.STABLE_ONLY && isPre) continue
        if (!SemVer.isRemoteNewer(tagName, currentVersion)) continue

        val assets = obj.optJSONArray("assets") ?: continue
        val apkAsset = findArm64ApkAsset(assets) ?: continue
        val apkUrl = apkAsset.optString("browser_download_url", "").trim()
        if (!SecuritySanitizer.isSafeExternalHttpsUrl(apkUrl)) continue

        val apkName = apkAsset.optString("name", "").trim()
        val apkSize = apkAsset.optLong("size", 0L)

        val shaAsset = findSha256SumsAsset(assets)
        val shaUrl =
          shaAsset
            ?.optString("browser_download_url", "")
            ?.trim()
            ?.takeIf { SecuritySanitizer.isSafeExternalHttpsUrl(it) }

        val releaseName = obj.optString("name", "").trim().ifBlank { tagName }
        val body = obj.optString("body", "").trim()
        val publishedAt = obj.optString("published_at", "").trim()

        val candidate =
          AvailableUpdate(
            tagName = tagName,
            releaseName = releaseName,
            releaseNotesMarkdown = body.ifBlank { "No release notes provided." },
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            sha256SumsUrl = shaUrl,
            isPrerelease = isPre,
            publishedAt = publishedAt,
          )

        if (bestPair == null || parsedVer > bestPair.first) {
          bestPair = parsedVer to candidate
        }
      }

      return bestPair?.second
    }

    private fun findArm64ApkAsset(assets: JSONArray): JSONObject? {
      for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name", "").trim()
        if (name.endsWith("-arm64.apk", ignoreCase = true)) {
          return asset
        }
      }
      return null
    }

    private fun findSha256SumsAsset(assets: JSONArray): JSONObject? {
      for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name", "").trim()
        if (name.equals("SHA256SUMS.txt", ignoreCase = true)) {
          return asset
        }
      }
      return null
    }

    fun parseSha256ForAsset(sumsText: String, assetFileName: String): String? {
      val targetLeaf = assetFileName.substringAfterLast('/').trim()
      val lines =
        sumsText
          .lineSequence()
          .map { it.trim() }
          .filter { it.isNotEmpty() && !it.startsWith("#") }
          .toList()

      var singleBareHash: String? = null
      for (line in lines) {
        val match = SHA256_LINE_REGEX.matchEntire(line) ?: continue
        val hash = match.groupValues[1].lowercase(Locale.US)
        val rawFile = match.groupValues[2].trim().removePrefix("./")
        if (rawFile.isEmpty()) {
          if (lines.size == 1) singleBareHash = hash
          continue
        }
        val leaf = rawFile.substringAfterLast('/').trim()
        if (leaf.equals(targetLeaf, ignoreCase = true)) {
          return hash
        }
      }
      return singleBareHash
    }

    fun computeSha256(file: File): String {
      val digest = MessageDigest.getInstance("SHA-256")
      val buffer = ByteArray(16 * 1024)
      FileInputStream(file).use { input ->
        while (true) {
          val read = input.read(buffer)
          if (read == -1) break
          digest.update(buffer, 0, read)
        }
      }
      return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }

    private fun formatMb(bytes: Long): String {
      return String.format(Locale.US, "%.2f", bytes.coerceAtLeast(0L) / (1024.0 * 1024.0))
    }

    private fun formatDownloadProgressText(
      downloaded: Long,
      total: Long,
      progress: Float,
      isResumed: Boolean = false,
    ): String {
      val dlMb = formatMb(downloaded)
      val prefix = if (isResumed) "Resuming" else "Downloading"
      return if (total > 0L) {
        val pct = (progress * 100f).toInt().coerceIn(0, 100)
        "$prefix: $pct% ($dlMb / ${formatMb(total)} MB)"
      } else {
        "$prefix: $dlMb MB"
      }
    }
  }
}
