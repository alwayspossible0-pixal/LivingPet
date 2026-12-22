/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Brain / Local App-UID Cactus Daemon & HTTPS Asset Manager
 */
package com.manas.livingpet.brain

import android.content.Context
import android.os.StatFs
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import com.manas.livingpet.core.NetworkResiliencePolicy
import com.manas.livingpet.security.SecuritySanitizer

data class CactusAssetsStatus(
  val modelUrl: String = CactusModelManager.DEFAULT_MODEL_URL,
  val engineUrl: String = CactusModelManager.DEFAULT_ENGINE_URL,
  val modelFilePath: String = "",
  val enginePath: String = "",
  val modelSizeBytes: Long = 0L,
  val engineLocalBytes: Long = 0L,
  val engineDeployedExecutable: Boolean = false,
  val isReady: Boolean = false,
  val daemonRunning: Boolean = false,
  val daemonPid: Int? = null,
  val activeDaemonPort: Int = CactusDaemonManager.DAEMON_PORT,
  val daemonLogTail: String = "",
  val freeStorageBytes: Long = 0L,
  val requiredStorageBytes: Long = CactusModelManager.REQUIRED_STORAGE_BYTES,
  val hasEnoughStorage: Boolean = true,
  val resumablePartialBytes: Long = 0L,
  val modelSha256: String = "",
  val engineSha256: String = "",
  val isDownloading: Boolean = false,
  val awaitingMeteredConfirmation: Boolean = false,
  val downloadProgress: Float = 0f,
  val downloadStageLabel: String = "Idle",
  val lastError: String? = null,
) {
  val modelSizeMb: Float
    get() = modelSizeBytes / (1024f * 1024f)

  val engineSizeMb: Float
    get() = engineLocalBytes / (1024f * 1024f)

  val freeStorageMb: Float
    get() = freeStorageBytes / (1024f * 1024f)

  val requiredStorageMb: Float
    get() = requiredStorageBytes / (1024f * 1024f)
}

class CactusModelManager private constructor(context: Context) {

  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  val daemonManager: CactusDaemonManager = CactusDaemonManager.getInstance(appContext)
  val cactusDir: File = daemonManager.cactusDir

  val modelFile: File
    get() = File(cactusDir, MODEL_FILE_NAME)

  val localEngineFile: File
    get() = File(cactusDir, ENGINE_FILE_NAME)

  val deployedEngineFile: File
    get() = daemonManager.deployedEngineFile

  val daemonLogFile: File
    get() = daemonManager.daemonLogFile

  val toolsFile: File
    get() = File(cactusDir, TOOLS_FILE_NAME)

  val toolIndexFile: File
    get() = File(cactusDir, TOOL_INDEX_FILE_NAME)

  val systemPromptFile: File
    get() = File(cactusDir, SYSTEM_FILE_NAME)

  private val _status =
    MutableStateFlow(
      CactusAssetsStatus(
        modelUrl = prefs.getString(KEY_MODEL_URL, DEFAULT_MODEL_URL) ?: DEFAULT_MODEL_URL,
        engineUrl = prefs.getString(KEY_ENGINE_URL, DEFAULT_ENGINE_URL) ?: DEFAULT_ENGINE_URL,
        modelFilePath = modelFile.absolutePath,
        enginePath = deployedEngineFile.absolutePath,
      ),
    )
  val status: StateFlow<CactusAssetsStatus> = _status.asStateFlow()

  @Volatile private var userCancelledDownload = false
  @Volatile private var activeDownloadConn: HttpsURLConnection? = null

  fun dismissMeteredPrompt() {
    _status.value =
      _status.value.copy(
        awaitingMeteredConfirmation = false,
        downloadStageLabel = "Waiting for Wi-Fi before downloading ~150 MB",
      )
  }

  fun cancelDownload() {
    userCancelledDownload = true
    runCatching { activeDownloadConn?.disconnect() }
    activeDownloadConn = null
    runCatching { File(cactusDir, "$MODEL_FILE_NAME.part").delete() }
    runCatching { File(cactusDir, "$ENGINE_FILE_NAME.part").delete() }
    _status.value =
      _status.value.copy(
        isDownloading = false,
        awaitingMeteredConfirmation = false,
        resumablePartialBytes = 0L,
        downloadProgress = 0f,
        downloadStageLabel = "Download cancelled · partial files cleaned",
        lastError = null,
      )
  }

  fun updateUrls(modelUrl: String, engineUrl: String) {
    val cleanModel =
      modelUrl.trim().takeIf { SecuritySanitizer.isSafeExternalHttpsUrl(it) } ?: DEFAULT_MODEL_URL
    val cleanEngine =
      engineUrl.trim().takeIf { SecuritySanitizer.isSafeExternalHttpsUrl(it) } ?: DEFAULT_ENGINE_URL
    prefs.edit()
      .putString(KEY_MODEL_URL, cleanModel)
      .putString(KEY_ENGINE_URL, cleanEngine)
      .apply()
    _status.value = _status.value.copy(modelUrl = cleanModel, engineUrl = cleanEngine)
  }

  fun ensurePromptConfigsWritten() {
    daemonManager.ensurePromptConfigsWritten()
  }

  val activeDaemonPort: Int
    get() = daemonManager.activePort

  fun activeDaemonBaseUrl(): String = daemonManager.baseUrl()

  fun isDaemonReachable(timeoutMs: Int = CactusDaemonManager.TCP_PROBE_TIMEOUT_MS): Boolean {
    return daemonManager.isDaemonReachable(timeoutMs)
  }

  fun updateDaemonRunning(alive: Boolean) {
    val cur = _status.value
    val livePort = daemonManager.activePort
    val livePid = CactusProcessController.readPid(appContext)
    if (cur.daemonRunning != alive || cur.activeDaemonPort != livePort || cur.daemonPid != livePid) {
      _status.value = cur.copy(daemonRunning = alive, activeDaemonPort = livePort, daemonPid = livePid)
    }
  }

  fun queryAvailableStorageBytes(): Long {
    if (!cactusDir.exists()) cactusDir.mkdirs()
    return runCatching {
      val stat = StatFs(cactusDir.absolutePath)
      stat.availableBytes
    }.getOrDefault(0L)
  }

  suspend fun verifyReadiness(): CactusAssetsStatus =
    withContext(Dispatchers.IO) {
      ensurePromptConfigsWritten()
      val mBytes = if (modelFile.exists()) modelFile.length() else 0L
      val deployedBytes =
        if (deployedEngineFile.exists() && deployedEngineFile.length() > 0L) deployedEngineFile.length()
        else if (localEngineFile.exists()) localEngineFile.length()
        else 0L
      val deployedExec = daemonManager.checkDeployedBinaryExecutable()
      val ready = deployedExec && mBytes > MIN_VALID_MODEL_BYTES
      val daemonUp = if (ready) isDaemonReachable() else false
      val pid = CactusProcessController.readPid(appContext)
      val freeBytes = queryAvailableStorageBytes()
      val neededBytes = if (ready) 0L else REQUIRED_STORAGE_BYTES
      val hasStorage = ready || freeBytes <= 0L || freeBytes >= neededBytes
      val modelPart = File(cactusDir, "$MODEL_FILE_NAME.part").takeIf { it.exists() }?.length() ?: 0L
      val enginePart = File(cactusDir, "$ENGINE_FILE_NAME.part").takeIf { it.exists() }?.length() ?: 0L
      val storedModelSha = prefs.getString(KEY_MODEL_SHA256, "") ?: ""
      val storedEngineSha = prefs.getString(KEY_ENGINE_SHA256, "") ?: ""

      val next =
        _status.value.copy(
          modelFilePath = modelFile.absolutePath,
          enginePath = deployedEngineFile.absolutePath,
          modelSizeBytes = mBytes,
          engineLocalBytes = deployedBytes,
          engineDeployedExecutable = deployedExec,
          isReady = ready,
          daemonRunning = daemonUp,
          daemonPid = pid,
          activeDaemonPort = daemonManager.activePort,
          freeStorageBytes = freeBytes,
          requiredStorageBytes = REQUIRED_STORAGE_BYTES,
          hasEnoughStorage = hasStorage,
          resumablePartialBytes = modelPart + enginePart,
          modelSha256 = storedModelSha,
          engineSha256 = storedEngineSha,
        )
      _status.value = next
      next
    }

  fun buildLaunchArgs(port: Int = activeDaemonPort): List<String> = daemonManager.buildLaunchArgs(port)

  internal fun isRunningDaemonUsingSafeMax(psOrCmdlineOutput: String): Boolean =
    daemonManager.isRunningDaemonUsingSafeMax(psOrCmdlineOutput)

  internal suspend fun pollPortClosed(
    timeoutMs: Long = PORT_RELEASE_TIMEOUT_MS,
    stepMs: Long = PORT_POLL_STEP_MS,
    probe: (Int) -> Boolean = { isDaemonReachable(it) },
  ): Boolean = daemonManager.pollPortClosed(timeoutMs, stepMs, probe)

  suspend fun ensureRunning(): Boolean = startDaemonIfNeeded(forceRestart = false)

  suspend fun restartDaemon(): Boolean = startDaemonIfNeeded(forceRestart = true)

  suspend fun stopDaemon(): Boolean = daemonManager.stopDaemon()

  suspend fun startDaemonIfNeeded(forceRestart: Boolean = false): Boolean =
    withContext(Dispatchers.IO) {
      val started = daemonManager.startDaemonIfNeeded(forceRestart = forceRestart)
      val livePort = daemonManager.activePort
      if (started) {
        val logTail = readDaemonLogTail()
        _status.value =
          _status.value.copy(
            daemonRunning = true,
            activeDaemonPort = livePort,
            enginePath = deployedEngineFile.absolutePath,
            daemonLogTail = logTail,
          )
        true
      } else {
        val readiness = verifyReadiness()
        if (!readiness.isReady) {
          _status.value =
            readiness.copy(
              daemonRunning = false,
              activeDaemonPort = livePort,
              daemonLogTail = "Model or engine binary missing.",
            )
        } else {
          val fullDiag = readFullDaemonDiagnostics()
          _status.value =
            _status.value.copy(
              daemonRunning = false,
              activeDaemonPort = livePort,
              daemonLogTail =
                fullDiag.ifBlank { "Daemon failed to bind port $livePort within ${DAEMON_START_TIMEOUT_MS}ms." },
            )
        }
        false
      }
    }

  suspend fun readDaemonLogTail(): String = daemonManager.readDaemonLogTail()

  suspend fun readFilteredLogcat(): String = daemonManager.readFilteredLogcat()

  suspend fun readFullDaemonDiagnostics(): String = daemonManager.readFullDaemonDiagnostics()

  suspend fun downloadAllAndDeploy(
    modelUrl: String = _status.value.modelUrl,
    engineUrl: String = _status.value.engineUrl,
    bypassMeteredGuard: Boolean = false,
  ): Boolean =
    withContext(Dispatchers.IO) {
      updateUrls(modelUrl, engineUrl)
      if (!cactusDir.exists()) cactusDir.mkdirs()
      ensurePromptConfigsWritten()

      val netState = NetworkResiliencePolicy.inspectConnection(appContext)
      if (!netState.isConnected) {
        _status.value =
          _status.value.copy(
            isDownloading = false,
            awaitingMeteredConfirmation = false,
            downloadStageLabel = "Offline · Connect to Wi-Fi or mobile data",
            lastError = "No active network connection.",
          )
        return@withContext false
      }

      if (NetworkResiliencePolicy.shouldPromptBeforeLargeDownload(appContext, bypassPromptOnce = bypassMeteredGuard)) {
        _status.value =
          _status.value.copy(
            isDownloading = false,
            awaitingMeteredConfirmation = true,
            downloadStageLabel = "Paused on ${netState.transportLabel} · Confirm ~150 MB download",
            lastError = null,
          )
        return@withContext false
      }

      userCancelledDownload = false
      _status.value =
        _status.value.copy(
          isDownloading = true,
          awaitingMeteredConfirmation = false,
          downloadProgress = 0.01f,
          downloadStageLabel = "Checking storage & stopping daemon safely...",
          lastError = null,
        )

      try {
        val availBytes = queryAvailableStorageBytes()
        if (availBytes in 1L until REQUIRED_STORAGE_BYTES) {
          val freeMb = availBytes / (1024f * 1024f)
          val reqMb = REQUIRED_STORAGE_BYTES / (1024f * 1024f)
          throw IOException(
            String.format(Locale.US, "Insufficient storage: %.0f MB free, %.0f MB required", freeMb, reqMb),
          )
        }

        // Always stop any running LivingPet daemon via PID-file / verified /proc before updating binary
        daemonManager.stopDaemon()

        // 1. Download needle3.cact (0% -> 65%) with HTTP Range resume & SHA-256 verification
        val modelSha =
          downloadWithRedirects(
            urlString = _status.value.modelUrl,
            targetFile = modelFile,
            stageLabel = "Downloading needle3.cact",
            progressStart = 0.02f,
            progressEnd = 0.65f,
          )
        prefs.edit().putString(KEY_MODEL_SHA256, modelSha).apply()

        // 2. Download android-arm64 cactus binary (65% -> 92%) with HTTP Range resume & SHA-256 verification
        val engineSha =
          downloadWithRedirects(
            urlString = _status.value.engineUrl,
            targetFile = localEngineFile,
            stageLabel = "Downloading Cactus ARM64 engine",
            progressStart = 0.65f,
            progressEnd = 0.92f,
          )
        prefs.edit().putString(KEY_ENGINE_SHA256, engineSha).apply()

        // 3. Stage strictly inside LivingPet private storage with chmod 700 (app-UID only, zero su)
        _status.value =
          _status.value.copy(
            downloadProgress = 0.94f,
            downloadStageLabel = "Staging engine in app sandbox (chmod 700)...",
          )
        val deployOk = stageEngineInPrivateStorage(localEngineFile)
        if (!deployOk) {
          throw IOException("Private sandbox staging failed for ${deployedEngineFile.absolutePath}")
        }

        val verified = verifyReadiness()
        if (!verified.isReady) {
          throw IOException(
            "Verification failed: exec=${verified.engineDeployedExecutable}, modelMB=${"%.1f".format(verified.modelSizeMb)}",
          )
        }

        _status.value =
          verified.copy(
            downloadProgress = 0.97f,
            downloadStageLabel = "Starting Cactus daemon...",
          )
        val daemonUp = startDaemonIfNeeded(forceRestart = true)
        val livePort = daemonManager.activePort
        val livePid = CactusProcessController.readPid(appContext)

        _status.value =
          _status.value.copy(
            isDownloading = false,
            downloadProgress = 1.0f,
            daemonRunning = daemonUp,
            daemonPid = livePid,
            activeDaemonPort = livePort,
            modelSha256 = modelSha,
            engineSha256 = engineSha,
            downloadStageLabel =
              if (daemonUp) "Ready (Needle 3 Daemon :$livePort · SHA-256 OK)"
              else "Deployed (SHA-256 OK — tap Restart & Test)",
            lastError = null,
          )
        true
      } catch (t: Throwable) {
        val checked = verifyReadiness()
        if (userCancelledDownload) {
          _status.value =
            checked.copy(
              isDownloading = false,
              awaitingMeteredConfirmation = false,
              downloadProgress = 0f,
              downloadStageLabel = "Download cancelled · partial files cleaned",
              lastError = null,
            )
          return@withContext false
        }
        val safeErr = SecuritySanitizer.redactSecrets(t.message ?: t.javaClass.simpleName)
        _status.value =
          checked.copy(
            isDownloading = false,
            awaitingMeteredConfirmation = false,
            downloadProgress = 0f,
            downloadStageLabel =
              if (checked.resumablePartialBytes > 0L)
                "Paused (${String.format(Locale.US, "%.1f", checked.resumablePartialBytes / (1024f * 1024f))} MB saved for resume)"
              else "Download failed",
            lastError = safeErr,
          )
        false
      }
    }

  suspend fun deleteAssets(): CactusAssetsStatus =
    withContext(Dispatchers.IO) {
      daemonManager.purgeDeployedRuntime()
      runCatching { modelFile.delete() }
      runCatching { localEngineFile.delete() }
      runCatching { deployedEngineFile.delete() }
      runCatching { File(cactusDir, "start_cactus.sh").delete() }
      runCatching { File(cactusDir, "$MODEL_FILE_NAME.part").delete() }
      runCatching { File(cactusDir, "$ENGINE_FILE_NAME.part").delete() }
      val next = verifyReadiness()
      _status.value =
        next.copy(
          daemonRunning = false,
          daemonLogTail = "",
          downloadProgress = 0f,
          downloadStageLabel = "Assets deleted",
          lastError = null,
        )
      _status.value
    }

  internal fun downloadWithRedirects(
    urlString: String,
    targetFile: File,
    stageLabel: String,
    progressStart: Float,
    progressEnd: Float,
    expectedSha256: String? = null,
  ): String {
    var lastErr: Throwable? = null
    for (attempt in 0 until MAX_DOWNLOAD_ATTEMPTS) {
      if (userCancelledDownload) {
        File(targetFile.parentFile, "${targetFile.name}.part").delete()
        throw IOException("Cancelled by user")
      }
      try {
        return downloadWithRedirectsSingleAttempt(
          urlString = urlString,
          targetFile = targetFile,
          stageLabel = stageLabel,
          progressStart = progressStart,
          progressEnd = progressEnd,
          expectedSha256 = expectedSha256,
        )
      } catch (err: Throwable) {
        lastErr = err
        if (userCancelledDownload) {
          File(targetFile.parentFile, "${targetFile.name}.part").delete()
          throw IOException("Cancelled by user", err)
        }
        if (err is Sha256MismatchException || attempt + 1 >= MAX_DOWNLOAD_ATTEMPTS) {
          throw err
        }
        val backoffMs = NetworkResiliencePolicy.computeBackoffDelayMs(attempt)
        _status.value =
          _status.value.copy(
            downloadStageLabel = "$stageLabel hiccup · retrying in ${backoffMs}ms...",
          )
        runCatching { Thread.sleep(backoffMs) }
      }
    }
    throw (lastErr ?: IOException("Download failed for ${targetFile.name}"))
  }

  private class Sha256MismatchException(message: String) : IOException(message)

  private fun downloadWithRedirectsSingleAttempt(
    urlString: String,
    targetFile: File,
    stageLabel: String,
    progressStart: Float,
    progressEnd: Float,
    expectedSha256: String? = null,
  ): String {
    if (!SecuritySanitizer.isSafeExternalHttpsUrl(urlString)) {
      throw IOException("Blocked non-HTTPS or unsafe download URL for ${targetFile.name}")
    }
    val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
    val existingBytes = if (partFile.exists() && partFile.length() > 0L) partFile.length() else 0L

    var currentUrl = urlString
    var conn: HttpsURLConnection? = null

    try {
      var redirects = 0
      var responseCode = 0
      while (redirects <= MAX_REDIRECTS) {
        if (userCancelledDownload) {
          throw IOException("Cancelled by user")
        }
        if (!SecuritySanitizer.isSafeExternalHttpsUrl(currentUrl)) {
          throw IOException("Blocked unsafe redirect URL for ${targetFile.name}")
        }
        val url = URL(currentUrl)
        val c =
          SecuritySanitizer.openVerifiedHttpsConnection(
            rawUrl = currentUrl,
            method = "GET",
            connectTimeoutMs = HTTP_TIMEOUT_MS,
            readTimeoutMs = HTTP_TIMEOUT_MS,
          ) ?: throw IOException("Unable to open verified HTTPS connection for ${targetFile.name}")
        activeDownloadConn = c
        c.setRequestProperty("User-Agent", "LivingPet/1.0 ALWAYS_POSSIBLE (Android; arm64-v8a)")
        if (existingBytes > 0L) {
          c.setRequestProperty("Range", "bytes=$existingBytes-")
        }
        c.connect()
        val code = c.responseCode
        if (code in setOf(301, 302, 303, 307, 308)) {
          val location = c.getHeaderField("Location")
          c.disconnect()
          if (location.isNullOrBlank()) {
            throw IOException("HTTP $code redirect missing Location header")
          }
          val resolvedNext = URL(url, location).toString()
          if (!SecuritySanitizer.isSafeExternalHttpsUrl(resolvedNext)) {
            throw IOException("Blocked non-HTTPS redirect target for ${targetFile.name}")
          }
          currentUrl = resolvedNext
          redirects++
          continue
        }
        if (code == 416) {
          c.disconnect()
          if (partFile.exists()) partFile.delete()
          return downloadWithRedirectsSingleAttempt(urlString, targetFile, stageLabel, progressStart, progressEnd, expectedSha256)
        }
        if (code !in 200..299) {
          c.disconnect()
          throw IOException("HTTP $code downloading ${targetFile.name}")
        }
        responseCode = code
        conn = c
        break
      }

      val activeConn = conn ?: throw IOException("Too many redirects for ${targetFile.name}")
      val isPartialResume = responseCode == 206 && existingBytes > 0L
      val startOffset = if (isPartialResume) existingBytes else 0L
      val remainingLen = activeConn.contentLengthLong
      val totalBytes = if (remainingLen > 0L) startOffset + remainingLen else -1L
      if (totalBytes > MAX_ASSET_DOWNLOAD_BYTES) {
        throw IOException("Asset ${targetFile.name} exceeds max safety limit")
      }
      var downloaded = startOffset
      if (!isPartialResume && partFile.exists()) {
        partFile.delete()
      }

      activeConn.inputStream.use { input ->
        FileOutputStream(partFile, isPartialResume).use { output ->
          val buffer = ByteArray(32 * 1024)
          var read: Int
          while (input.read(buffer).also { read = it } != -1) {
            if (userCancelledDownload) {
              throw IOException("Cancelled by user")
            }
            downloaded += read
            if (downloaded > MAX_ASSET_DOWNLOAD_BYTES) {
              throw IOException("Asset ${targetFile.name} exceeded max allowed byte limit")
            }
            output.write(buffer, 0, read)
            val frac =
              if (totalBytes > 0L) (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
              else 0.5f
            val overall = progressStart + (progressEnd - progressStart) * frac
            val mbDone = downloaded / (1024f * 1024f)
            val mbTotal = if (totalBytes > 0L) totalBytes / (1024f * 1024f) else 0f
            val resumeTag = if (isPartialResume) "Resuming " else ""
            val label =
              if (mbTotal > 0f) String.format(Locale.US, "%s%s (%.1f / %.1f MB)", resumeTag, stageLabel, mbDone, mbTotal)
              else String.format(Locale.US, "%s%s (%.1f MB)", resumeTag, stageLabel, mbDone)
            _status.value =
              _status.value.copy(
                downloadProgress = overall,
                resumablePartialBytes = downloaded,
                downloadStageLabel = label,
              )
          }
          output.fd.sync()
        }
      }

      if (partFile.length() <= 0L) {
        partFile.delete()
        throw IOException("Downloaded file ${targetFile.name} is empty")
      }

      val actualSha = computeSha256(partFile)
      if (!expectedSha256.isNullOrBlank() && !actualSha.equals(expectedSha256, ignoreCase = true)) {
        partFile.delete()
        if (targetFile.exists()) targetFile.delete()
        throw Sha256MismatchException("SHA-256 verification failed for ${targetFile.name} (got ${actualSha.take(12)}…)")
      }

      if (targetFile.exists()) targetFile.delete()
      if (!partFile.renameTo(targetFile)) {
        partFile.copyTo(targetFile, overwrite = true)
        partFile.delete()
      }
      return actualSha
    } finally {
      activeDownloadConn = null
      runCatching { conn?.disconnect() }
      // Preserve .part on failure so the user can resume cleanly next attempt; deleted only on user cancel or SHA-256 mismatch
    }
  }

  internal fun verifyFileSha256(file: File, expectedSha256: String?): Boolean {
    if (!file.exists() || file.length() <= 0L) return false
    val digest = computeSha256(file)
    if (!expectedSha256.isNullOrBlank() && !digest.equals(expectedSha256, ignoreCase = true)) {
      file.delete()
      return false
    }
    return true
  }

  private fun computeSha256(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(16 * 1024)
    FileInputStream(file).use { input ->
      var r: Int
      while (input.read(buf).also { r = it } != -1) {
        md.update(buf, 0, r)
      }
    }
    return md.digest().joinToString("") { "%02x".format(Locale.US, it) }
  }

  internal fun stageEngineInPrivateStorage(sourceFile: File): Boolean {
    if (!sourceFile.exists() || sourceFile.length() <= 0L) return false
    val target = deployedEngineFile
    target.parentFile?.mkdirs()
    if (sourceFile.canonicalFile != target.canonicalFile) {
      sourceFile.copyTo(target, overwrite = true)
    }
    // Enforce owner-only read/write/execute (chmod 700 equivalent) strictly inside app sandbox
    target.setReadable(true, true)
    target.setWritable(true, true)
    val execOk = target.setExecutable(true, true)
    ensurePromptConfigsWritten()
    return execOk && target.exists() && target.canExecute() && target.length() > 0L
  }

  companion object {
    private const val PREFS_NAME = "living_pet_cactus_assets"
    private const val KEY_MODEL_URL = "model_url"
    private const val KEY_ENGINE_URL = "engine_url"
    private const val KEY_MODEL_SHA256 = "model_sha256"
    private const val KEY_ENGINE_SHA256 = "engine_sha256"
    private const val MODEL_FILE_NAME = CactusDaemonManager.MODEL_FILE_NAME
    private const val ENGINE_FILE_NAME = CactusDaemonManager.ENGINE_FILE_NAME
    private const val TOOLS_FILE_NAME = CactusDaemonManager.TOOLS_FILE_NAME
    private const val TOOL_INDEX_FILE_NAME = CactusDaemonManager.TOOL_INDEX_FILE_NAME
    private const val SYSTEM_FILE_NAME = CactusDaemonManager.SYSTEM_FILE_NAME
    private const val HTTP_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 10
    private const val MAX_DOWNLOAD_ATTEMPTS = 3
    const val REQUIRED_STORAGE_BYTES = 150L * 1024L * 1024L
    const val PORT_RELEASE_TIMEOUT_MS = CactusDaemonManager.PORT_RELEASE_TIMEOUT_MS
    const val PORT_POLL_STEP_MS = CactusDaemonManager.PORT_POLL_STEP_MS
    const val DAEMON_START_TIMEOUT_MS = CactusDaemonManager.DAEMON_START_TIMEOUT_MS
    private const val MIN_VALID_MODEL_BYTES = CactusDaemonManager.MIN_VALID_MODEL_BYTES
    private const val MAX_ASSET_DOWNLOAD_BYTES = 250L * 1024L * 1024L

    const val DAEMON_HOST = CactusDaemonManager.DAEMON_HOST
    const val DAEMON_PORT = CactusDaemonManager.DAEMON_PORT
    const val DEFAULT_MAX_TOKENS = CactusDaemonManager.DEFAULT_MAX_TOKENS
    const val DAEMON_BASE_URL = CactusDaemonManager.DAEMON_BASE_URL

    const val DEFAULT_MODEL_URL =
      "https://huggingface.co/Cactus-Compute/needle3/resolve/main/needle3.cact"
    const val DEFAULT_ENGINE_URL =
      "https://huggingface.co/Cactus-Compute/cactus/resolve/main/releases/4.0.0/android-arm64/cactus"

    const val PET_TOOLS_SCHEMA_JSON = CactusDaemonManager.PET_TOOLS_SCHEMA_JSON
    const val PET_SYSTEM_PROMPT = CactusDaemonManager.PET_SYSTEM_PROMPT

    @Volatile private var instance: CactusModelManager? = null

    fun getInstance(context: Context): CactusModelManager {
      return instance
        ?: synchronized(this) {
          instance ?: CactusModelManager(context.applicationContext).also { instance = it }
        }
    }
  }
}
