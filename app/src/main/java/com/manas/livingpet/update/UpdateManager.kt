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
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import com.manas.livingpet.BuildConfig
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
  val availableUpdate: AvailableUpdate? = null,
  val verifiedApkFile: File? = null,
  val verifiedSha256: String? = null,
  val needsUnknownAppSourcesPermission: Boolean = false,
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

  suspend fun downloadAndInstallUpdate(): InstallLaunchResult = withContext(Dispatchers.IO) {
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

    _uiState.value =
      state.copy(
        isDownloading = true,
        isVerifying = false,
        downloadProgress = 0f,
        downloadedBytes = 0L,
        totalBytes = update.apkSizeBytes.coerceAtLeast(0L),
        errorMessage = null,
        statusMessage = "Downloading ${update.apkFileName}...",
      )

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

    try {
      // Optionally fetch SHA256SUMS.txt first so checksum policy is strictly enforced
      var expectedSha256: String? = null
      val sumsUrl = update.sha256SumsUrl
      if (!sumsUrl.isNullOrBlank()) {
        _uiState.value = _uiState.value.copy(statusMessage = "Fetching SHA256SUMS.txt...")
        val sumsText = downloadTextAsset(sumsUrl)
        expectedSha256 =
          parseSha256ForAsset(sumsText, update.apkFileName)
            ?: return@withContext failDownload(
              "SHA256SUMS.txt is missing an entry for ${update.apkFileName}. Aborted for safety.",
            )
      }

      if (!SecuritySanitizer.isSafeExternalHttpsUrl(update.apkDownloadUrl)) {
        return@withContext failDownload("Blocked non-HTTPS APK download URL.")
      }

      val request =
        Request.Builder()
          .url(update.apkDownloadUrl)
          .header("Accept", "application/octet-stream")
          .header("User-Agent", "LivingPet-OTA/${BuildConfig.VERSION_NAME}")
          .get()
          .build()

      httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          return@withContext failDownload("APK download HTTP ${response.code}")
        }
        val body = response.body ?: return@withContext failDownload("Empty APK download stream")
        val contentLength =
          body.contentLength().takeIf { it > 0L } ?: update.apkSizeBytes.coerceAtLeast(0L)

        var downloaded = 0L
        var lastUiUpdateMs = 0L
        val buffer = ByteArray(16 * 1024)

        partFile.delete()
        body.byteStream().use { input ->
          FileOutputStream(partFile).use { output ->
            while (true) {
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
                    statusMessage = formatDownloadProgressText(downloaded, contentLength, progress),
                  )
              }
            }
            output.flush()
          }
        }

        _uiState.value =
          _uiState.value.copy(
            isDownloading = false,
            isVerifying = true,
            downloadProgress = 1f,
            downloadedBytes = downloaded,
            totalBytes = if (contentLength > 0L) contentLength else downloaded,
            statusMessage =
              if (expectedSha256 != null) "Verifying SHA-256 checksum..."
              else "Finalizing APK package...",
          )
      }

      if (!partFile.exists() || partFile.length() <= 0L) {
        partFile.delete()
        return@withContext failDownload("Downloaded APK file is empty.")
      }

      val actualSha256 = computeSha256(partFile)
      if (expectedSha256 != null && !actualSha256.equals(expectedSha256, ignoreCase = true)) {
        partFile.delete()
        targetFile.delete()
        return@withContext failDownload(
          "SHA-256 checksum mismatch! Expected ${expectedSha256.take(12)}…, got ${actualSha256.take(12)}…",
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
          verifiedApkFile = finalApkFile,
          verifiedSha256 = actualSha256,
          errorMessage = null,
          statusMessage =
            if (expectedSha256 != null) "SHA-256 verified (${actualSha256.take(12)}…) · Ready to install"
            else "Downloaded ${update.tagName} · Ready to install",
        )

      launchApkInstaller(finalApkFile)
    } catch (err: Throwable) {
      partFile.delete()
      val cleanMsg = SecuritySanitizer.redactSecrets(err.message ?: "Download failed")
      failDownload("Download failed: $cleanMsg")
    }
  }

  fun launchApkInstaller(apkFile: File): InstallLaunchResult {
    if (!apkFile.exists() || apkFile.length() <= 0L) {
      return InstallLaunchResult.Failed("APK file is missing; please re-download.")
    }

    val intent = buildInstallOrPermissionIntent(appContext, apkFile)
    return if (intent.action == Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) {
      pendingAutoInstallOnResume = true
      _uiState.value =
        _uiState.value.copy(
          needsUnknownAppSourcesPermission = true,
          statusMessage = "Enable 'Install unknown apps' for Living Pet, then install resumes automatically.",
        )
      runCatching { appContext.startActivity(intent) }
        .onFailure { err ->
          pendingAutoInstallOnResume = false
          _uiState.value =
            _uiState.value.copy(
              errorMessage = "Could not open Unknown App Sources settings: ${err.message}",
            )
        }
      InstallLaunchResult.RequestedUnknownSourcesPermission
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
    val apk = _uiState.value.verifiedApkFile ?: return
    if (pendingAutoInstallOnResume && canRequestPackageInstalls(appContext) && apk.exists()) {
      pendingAutoInstallOnResume = false
      launchApkInstaller(apk)
    } else {
      _uiState.value =
        _uiState.value.copy(
          needsUnknownAppSourcesPermission = !canRequestPackageInstalls(appContext),
        )
    }
  }

  private fun failDownload(message: String): InstallLaunchResult.Failed {
    _uiState.value =
      _uiState.value.copy(
        isDownloading = false,
        isVerifying = false,
        errorMessage = message,
        statusMessage = "Update aborted",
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
    private val SHA256_LINE_REGEX = Regex("^([A-Fa-f0-9]{64})(?:\\s+[*]?(.+))?$")

    @Volatile
    private var instance: UpdateManager? = null

    fun getInstance(context: Context): UpdateManager {
      return instance ?: synchronized(this) {
        instance ?: UpdateManager(context.applicationContext).also { instance = it }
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
    ): String {
      val dlMb = formatMb(downloaded)
      return if (total > 0L) {
        val pct = (progress * 100f).toInt().coerceIn(0, 100)
        "Downloading: $pct% ($dlMb / ${formatMb(total)} MB)"
      } else {
        "Downloading: $dlMb MB"
      }
    }
  }
}
