/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Brain / Local App-UID Cactus Daemon & HTTPS Asset Manager
 */
package com.manas.livingpet.brain

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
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
  val activeDaemonPort: Int = CactusDaemonManager.DAEMON_PORT,
  val daemonLogTail: String = "",
  val isDownloading: Boolean = false,
  val downloadProgress: Float = 0f,
  val downloadStageLabel: String = "Idle",
  val lastError: String? = null,
) {
  val modelSizeMb: Float
    get() = modelSizeBytes / (1024f * 1024f)

  val engineSizeMb: Float
    get() = engineLocalBytes / (1024f * 1024f)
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
    if (cur.daemonRunning != alive || cur.activeDaemonPort != livePort) {
      _status.value = cur.copy(daemonRunning = alive, activeDaemonPort = livePort)
    }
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

      val next =
        _status.value.copy(
          modelFilePath = modelFile.absolutePath,
          enginePath = deployedEngineFile.absolutePath,
          modelSizeBytes = mBytes,
          engineLocalBytes = deployedBytes,
          engineDeployedExecutable = deployedExec,
          isReady = ready,
          daemonRunning = daemonUp,
          activeDaemonPort = daemonManager.activePort,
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
  ): Boolean =
    withContext(Dispatchers.IO) {
      updateUrls(modelUrl, engineUrl)
      if (!cactusDir.exists()) cactusDir.mkdirs()
      ensurePromptConfigsWritten()

      _status.value =
        _status.value.copy(
          isDownloading = true,
          downloadProgress = 0.01f,
          downloadStageLabel = "Stopping active daemon safely...",
          lastError = null,
        )

      try {
        // Always stop any running LivingPet daemon via PID-file / verified /proc before updating binary
        daemonManager.stopDaemon()

        // 1. Download needle3.cact (0% -> 65%)
        downloadWithRedirects(
          urlString = _status.value.modelUrl,
          targetFile = modelFile,
          stageLabel = "Downloading needle3.cact",
          progressStart = 0.02f,
          progressEnd = 0.65f,
        )

        // 2. Download android-arm64 cactus binary (65% -> 92%)
        downloadWithRedirects(
          urlString = _status.value.engineUrl,
          targetFile = localEngineFile,
          stageLabel = "Downloading Cactus ARM64 engine",
          progressStart = 0.65f,
          progressEnd = 0.92f,
        )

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

        _status.value =
          _status.value.copy(
            isDownloading = false,
            downloadProgress = 1.0f,
            daemonRunning = daemonUp,
            activeDaemonPort = livePort,
            downloadStageLabel =
              if (daemonUp) "Ready (Needle 3 Daemon :$livePort)"
              else "Deployed (Daemon idle — tap Restart & Test)",
            lastError = null,
          )
        true
      } catch (t: Throwable) {
        val checked = verifyReadiness()
        val safeErr = SecuritySanitizer.redactSecrets(t.message ?: t.javaClass.simpleName)
        _status.value =
          checked.copy(
            isDownloading = false,
            downloadProgress = 0f,
            downloadStageLabel = "Download failed",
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

  private fun downloadWithRedirects(
    urlString: String,
    targetFile: File,
    stageLabel: String,
    progressStart: Float,
    progressEnd: Float,
  ) {
    if (!SecuritySanitizer.isSafeExternalHttpsUrl(urlString)) {
      throw IOException("Blocked non-HTTPS or unsafe download URL for ${targetFile.name}")
    }
    val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
    if (partFile.exists()) partFile.delete()

    var currentUrl = urlString
    var conn: HttpsURLConnection? = null

    try {
      var redirects = 0
      while (redirects <= MAX_REDIRECTS) {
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
        c.setRequestProperty("User-Agent", "LivingPet/1.0 ALWAYS_POSSIBLE (Android; arm64-v8a)")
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
        if (code !in 200..299) {
          c.disconnect()
          throw IOException("HTTP $code downloading ${targetFile.name}")
        }
        conn = c
        break
      }

      val activeConn = conn ?: throw IOException("Too many redirects for ${targetFile.name}")
      val totalBytes = activeConn.contentLengthLong
      if (totalBytes > MAX_ASSET_DOWNLOAD_BYTES) {
        throw IOException("Asset ${targetFile.name} exceeds max safety limit")
      }
      var downloaded = 0L

      activeConn.inputStream.use { input ->
        FileOutputStream(partFile).use { output ->
          val buffer = ByteArray(32 * 1024)
          var read: Int
          while (input.read(buffer).also { read = it } != -1) {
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
            val label =
              if (mbTotal > 0f) String.format(Locale.US, "%s (%.1f / %.1f MB)", stageLabel, mbDone, mbTotal)
              else String.format(Locale.US, "%s (%.1f MB)", stageLabel, mbDone)
            _status.value =
              _status.value.copy(
                downloadProgress = overall,
                downloadStageLabel = label,
              )
          }
          output.fd.sync()
        }
      }

      if (partFile.length() <= 0L) {
        throw IOException("Downloaded file ${targetFile.name} is empty")
      }
      if (targetFile.exists()) targetFile.delete()
      if (!partFile.renameTo(targetFile)) {
        partFile.copyTo(targetFile, overwrite = true)
        partFile.delete()
      }
    } finally {
      runCatching { conn?.disconnect() }
      if (partFile.exists()) runCatching { partFile.delete() }
    }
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
    private const val MODEL_FILE_NAME = CactusDaemonManager.MODEL_FILE_NAME
    private const val ENGINE_FILE_NAME = CactusDaemonManager.ENGINE_FILE_NAME
    private const val TOOLS_FILE_NAME = CactusDaemonManager.TOOLS_FILE_NAME
    private const val TOOL_INDEX_FILE_NAME = CactusDaemonManager.TOOL_INDEX_FILE_NAME
    private const val SYSTEM_FILE_NAME = CactusDaemonManager.SYSTEM_FILE_NAME
    private const val HTTP_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 10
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
