/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Brain / App-UID Daemon Lifecycle & Dynamic Port Watchdog Manager
 */
package com.manas.livingpet.brain

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.manas.livingpet.core.DeviceHealthGuard

/**
 * Manages the private app-storage `livingpet_cactus` daemon lifecycle strictly under LivingPet's
 * own app UID (`android.os.Process.myUid()`), with zero `su` and zero `pkill`:
 * - Single Kotlin [daemonMutex] guarding `ensureRunning()`, `restartDaemon()`, and `stopDaemon()`
 * - Strict PID-file (`<filesDir>/cactus.pid`) + `/proc/<pid>` UID/cmdline verification
 * - Dynamic port allocation across `18088..18120` via `ServerSocket(reuseAddress = false)`
 * - Safe `--max 384` token budget & direct `ProcessBuilder` launch logging to `<filesDir>/livingpet_cactus.log`
 * - Rate-limited (`15_000ms` cooldown) automatic dead-daemon respawn for the HTTP watchdog
 */
class CactusDaemonManager private constructor(context: Context) {

  private val appContext = context.applicationContext
  private val daemonMutex = Mutex()
  val cactusDir: File = CactusProcessController.cactusStorageDir(appContext)

  val modelFile: File
    get() = File(cactusDir, MODEL_FILE_NAME)

  val localEngineFile: File
    get() = File(cactusDir, ENGINE_FILE_NAME)

  val deployedEngineFile: File
    get() = CactusProcessController.binaryFile(appContext)

  val daemonLogFile: File
    get() = CactusProcessController.logFile(appContext)

  val daemonPidFile: File
    get() = CactusProcessController.pidFile(appContext)

  val toolsFile: File
    get() = File(cactusDir, TOOLS_FILE_NAME)

  val toolIndexFile: File
    get() = File(cactusDir, TOOL_INDEX_FILE_NAME)

  val systemPromptFile: File
    get() = File(cactusDir, SYSTEM_FILE_NAME)

  @Volatile var activePort: Int = DAEMON_PORT
    private set

  @Volatile private var activeDaemonProcess: Process? = null
  @Volatile private var lastAutoRespawnAttemptMs: Long = 0L

  fun baseUrl(): String = "http://$DAEMON_HOST:$activePort"

  internal fun setActivePortForTest(port: Int) {
    activePort = port.coerceIn(PORT_RANGE_START, PORT_RANGE_END)
  }

  /**
   * Probes `18088..18120` using a temporary `ServerSocket` with `reuseAddress = false` to select
   * an unbound loopback port with zero kernel `TIME_WAIT` conflict.
   */
  internal fun findAvailablePort(
    startPort: Int = PORT_RANGE_START,
    endPort: Int = PORT_RANGE_END,
  ): Int {
    val safeStart = startPort.coerceIn(PORT_RANGE_START, PORT_RANGE_END)
    val safeEnd = endPort.coerceIn(safeStart, PORT_RANGE_END)
    val loopbackAddr = InetAddress.getByName(DAEMON_HOST)
    for (candidate in safeStart..safeEnd) {
      val boundCleanly =
        try {
          ServerSocket().use { serverSocket ->
            serverSocket.reuseAddress = false
            serverSocket.bind(InetSocketAddress(loopbackAddr, candidate), 1)
            true
          }
        } catch (_: Throwable) {
          false
        }
      if (boundCleanly) {
        return candidate
      }
    }
    return DAEMON_PORT
  }

  fun isDaemonReachable(
    timeoutMs: Int = TCP_PROBE_TIMEOUT_MS,
    port: Int = activePort,
  ): Boolean {
    return try {
      Socket().use { socket ->
        socket.connect(InetSocketAddress(DAEMON_HOST, port), timeoutMs)
        true
      }
    } catch (_: Throwable) {
      false
    }
  }

  fun ensurePromptConfigsWritten() {
    if (!cactusDir.exists()) cactusDir.mkdirs()
    if (!toolsFile.exists() || toolsFile.readText() != PET_TOOLS_SCHEMA_JSON) {
      toolsFile.writeText(PET_TOOLS_SCHEMA_JSON)
    }
    if (!toolIndexFile.exists() || toolIndexFile.readText() != PET_TOOLS_SCHEMA_JSON) {
      toolIndexFile.writeText(PET_TOOLS_SCHEMA_JSON)
    }
    if (!systemPromptFile.exists() || systemPromptFile.readText() != PET_SYSTEM_PROMPT) {
      systemPromptFile.writeText(PET_SYSTEM_PROMPT)
    }
  }

  fun buildLaunchArgs(port: Int = activePort): List<String> =
    listOf(
      deployedEngineFile.absolutePath,
      "--model",
      modelFile.absolutePath,
      "--tools",
      toolsFile.absolutePath,
      "--tool-index",
      toolIndexFile.absolutePath,
      "--system",
      systemPromptFile.absolutePath,
      "--depth",
      "6",
      "--max",
      DEFAULT_MAX_TOKENS.toString(),
      "--threads",
      "4",
      "--forced",
      "--serve",
      "--port",
      port.toString(),
    )

  fun buildLaunchCommandPreview(port: Int = activePort): String =
    buildLaunchArgs(port).joinToString(" ") { arg ->
      if (arg.contains(' ')) shellQuote(arg) else arg
    }

  internal fun isRunningDaemonUsingSafeMax(
    psOrCmdlineOutput: String,
    expectedPort: Int? = null,
  ): Boolean {
    if (psOrCmdlineOutput.isBlank()) return false
    val lines =
      psOrCmdlineOutput.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && it.contains(CactusProcessController.BINARY_FILE_NAME) && !it.contains("grep") }
    if (lines.isEmpty()) return false
    val hasLegacyMax =
      lines.any {
        it.contains("--max 96") || it.contains("--max 256") || it.contains("--max 512")
      }
    if (hasLegacyMax) return false
    return lines.any { line ->
      line.contains("--max $DEFAULT_MAX_TOKENS") &&
        (expectedPort == null || line.contains("--port $expectedPort"))
    }
  }

  internal fun readRunningDaemonCmdline(): String {
    return CactusProcessController.readRunningDaemonCmdlinesSafely(appContext).joinToString("\n")
  }

  internal suspend fun pollPortClosed(
    timeoutMs: Long = PORT_RELEASE_TIMEOUT_MS,
    stepMs: Long = PORT_POLL_STEP_MS,
    probe: (Int) -> Boolean = { isDaemonReachable(it) },
  ): Boolean {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      if (!probe(120)) return true
      delay(stepMs)
    }
    return !probe(120)
  }

  internal fun checkDeployedBinaryExecutable(): Boolean {
    if (!deployedEngineFile.exists() && localEngineFile.exists() && localEngineFile.length() > 0L) {
      runCatching {
        localEngineFile.copyTo(deployedEngineFile, overwrite = true)
        deployedEngineFile.setReadable(true, true)
        deployedEngineFile.setWritable(true, true)
        deployedEngineFile.setExecutable(true, true)
      }
    }
    return deployedEngineFile.exists() && deployedEngineFile.canExecute() && deployedEngineFile.length() > 0L
  }

  internal fun hasReadyAssets(): Boolean {
    val mBytes = if (modelFile.exists()) modelFile.length() else 0L
    return checkDeployedBinaryExecutable() && mBytes > MIN_VALID_MODEL_BYTES
  }

  suspend fun ensureRunning(): Boolean = startDaemonIfNeeded(forceRestart = false)

  suspend fun restartDaemon(): Boolean = startDaemonIfNeeded(forceRestart = true)

  suspend fun stopDaemon(): Boolean =
    withContext(Dispatchers.IO) {
      daemonMutex.withLock {
        val stopped = stopCurrentDaemonLocked()
        stopped
      }
    }

  private suspend fun stopCurrentDaemonLocked(): Boolean {
    val proc = activeDaemonProcess
    activeDaemonProcess = null
    val stoppedViaProc = CactusProcessController.stopDaemonSafely(appContext)
    if (proc != null && proc.isAlive) {
      runCatching { proc.destroy() }
      val deadline = System.currentTimeMillis() + 600L
      while (proc.isAlive && System.currentTimeMillis() < deadline) {
        delay(50L)
      }
      if (proc.isAlive) {
        runCatching { proc.destroyForcibly() }
      }
    }
    return stoppedViaProc
  }

  internal fun canTriggerAutoRespawn(nowMs: Long = System.currentTimeMillis()): Boolean {
    val elapsed = nowMs - lastAutoRespawnAttemptMs
    return lastAutoRespawnAttemptMs == 0L || elapsed >= RESTART_COOLDOWN_MS
  }

  internal fun resetAutoRespawnCooldownForTest() {
    lastAutoRespawnAttemptMs = 0L
  }

  /**
   * Rate-limited watchdog restart invoked when `/reset` or `/complete` encounters a broken stream /
   * dead daemon. Prevents rapid restart thrashing with a strict 15-second cooldown window.
   */
  suspend fun respawnAfterCrashWithCooldown(
    nowMs: Long = System.currentTimeMillis(),
    reachabilityProbe: (Int) -> Boolean = { isDaemonReachable(it) },
    restartAction: suspend () -> Boolean = { restartDaemon() },
  ): Boolean {
    if (!canTriggerAutoRespawn(nowMs)) {
      return reachabilityProbe(TCP_PROBE_TIMEOUT_MS)
    }
    lastAutoRespawnAttemptMs = nowMs
    return restartAction()
  }

  suspend fun startDaemonIfNeeded(forceRestart: Boolean = false): Boolean =
    withContext(Dispatchers.IO) {
      daemonMutex.withLock {
        if (!forceRestart && DeviceHealthGuard.isLowMemoryOrHighThermal(appContext)) {
          return@withLock false
        }
        ensurePromptConfigsWritten()

        if (!forceRestart && isDaemonReachable(TCP_PROBE_TIMEOUT_MS, activePort)) {
          val runningCmd = readRunningDaemonCmdline()
          if (isRunningDaemonUsingSafeMax(runningCmd, expectedPort = activePort)) {
            return@withLock true
          }
        }

        if (!hasReadyAssets()) {
          return@withLock false
        }

        // 1. Safely stop only verified app-UID LivingPet daemon (PID-file + /proc verification)
        val previousPort = activePort
        stopCurrentDaemonLocked()
        pollPortClosed(
          timeoutMs = PORT_RELEASE_TIMEOUT_MS,
          stepMs = PORT_POLL_STEP_MS,
          probe = { timeout -> isDaemonReachable(timeout, previousPort) },
        )

        // 2. Dynamically allocate guaranteed unbound port in 18088..18120 (zero TIME_WAIT collision)
        val chosenPort = findAvailablePort(PORT_RANGE_START, PORT_RANGE_END)
        activePort = chosenPort

        // 3. Stage private permissions (chmod 700 owner-only) and launch directly under app UID
        ensurePromptConfigsWritten()
        deployedEngineFile.setExecutable(true, true)
        val logFile = daemonLogFile
        logFile.parentFile?.mkdirs()
        val launchArgs = buildLaunchArgs(chosenPort)
        runCatching {
          logFile.writeText("[CMD] ${launchArgs.joinToString(" ")}\n", Charsets.UTF_8)
        }

        val spawnedProcess =
          try {
            val pb =
              ProcessBuilder(launchArgs)
                .directory(cactusDir)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile))
            pb.environment()["NEEDLE_TELEMETRY"] = "0"
            pb.start()
          } catch (t: Throwable) {
            runCatching {
              logFile.appendText("[ERR] ProcessBuilder failed: ${t.javaClass.simpleName}: ${t.message}\n")
            }
            return@withLock false
          }

        activeDaemonProcess = spawnedProcess
        val spawnedPid = CactusProcessController.extractProcessPid(spawnedProcess)
        if (spawnedPid > 1L) {
          CactusProcessController.savePid(appContext, spawnedPid)
        }

        // 4. Poll 127.0.0.1:$chosenPort up to 5000ms until ONLINE
        val deadline = System.currentTimeMillis() + DAEMON_START_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
          if (isDaemonReachable(TCP_PROBE_TIMEOUT_MS, chosenPort)) {
            return@withLock true
          }
          if (!spawnedProcess.isAlive) {
            break
          }
          delay(PORT_POLL_STEP_MS)
        }

        if (!isDaemonReachable(TCP_PROBE_TIMEOUT_MS, chosenPort)) {
          stopCurrentDaemonLocked()
          return@withLock false
        }
        true
      }
    }

  suspend fun purgeDeployedRuntime(): Boolean =
    withContext(Dispatchers.IO) {
      daemonMutex.withLock {
        stopCurrentDaemonLocked()
        val d1 = !deployedEngineFile.exists() || deployedEngineFile.delete()
        val d2 = !daemonLogFile.exists() || daemonLogFile.delete()
        val d3 = !daemonPidFile.exists() || daemonPidFile.delete()
        CactusProcessController.clearPid(appContext)
        d1 && d2 && d3
      }
    }

  suspend fun readDaemonLogTail(): String =
    withContext(Dispatchers.IO) {
      val logFile = daemonLogFile
      if (!logFile.exists()) return@withContext ""
      runCatching {
        val lines = logFile.readLines(Charsets.UTF_8)
        lines.takeLast(35).joinToString("\n").trim()
      }.getOrDefault("")
    }

  suspend fun readFilteredLogcat(): String =
    withContext(Dispatchers.IO) {
      var process: Process? = null
      try {
        process =
          ProcessBuilder(
            "logcat",
            "-d",
            "-t",
            "40",
            "--pid=${android.os.Process.myPid()}",
          ).redirectErrorStream(true).start()
        val finished = process.waitFor(LOGCAT_CMD_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        if (!finished) {
          process.destroyForcibly()
          return@withContext ""
        }
        val regex = Regex("cactus|needle|1808|1809|1810|1811|1812|linker|dlopen|abort|segfault", RegexOption.IGNORE_CASE)
        BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
          reader.lineSequence()
            .filter { regex.containsMatchIn(it) }
            .toList()
            .takeLast(25)
            .joinToString("\n")
            .trim()
        }
      } catch (_: Throwable) {
        ""
      } finally {
        runCatching { process?.destroy() }
      }
    }

  suspend fun readFullDaemonDiagnostics(): String =
    withContext(Dispatchers.IO) {
      val logTail = readDaemonLogTail()
      val logcatTail = readFilteredLogcat()
      val trackedPid = CactusProcessController.readPid(appContext)
      buildString {
        append("DAEMON PORT: :$activePort · UID: ${android.os.Process.myUid()}")
        if (trackedPid != null) {
          append(" · PID: $trackedPid")
        }
        append("\nDAEMON LOG (${daemonLogFile.absolutePath}):\n")
        append(logTail.ifBlank { "(empty or unavailable)" })
        append("\n\nLOGCAT (cactus|needle|port|linker|dlopen|abort|segfault):\n")
        append(logcatTail.ifBlank { "(no matching logcat lines)" })
      }.trim()
    }

  internal fun shellQuote(raw: String): String {
    return "'" + raw.replace("'", "'\\''") + "'"
  }

  companion object {
    const val MODEL_FILE_NAME = "needle3.cact"
    const val ENGINE_FILE_NAME = "cactus"
    const val TOOLS_FILE_NAME = "pet_tools.json"
    const val TOOL_INDEX_FILE_NAME = "pet_tool_index.json"
    const val SYSTEM_FILE_NAME = "pet_system.txt"

    const val LOGCAT_CMD_TIMEOUT_MS = 2_500L
    const val TCP_PROBE_TIMEOUT_MS = 600
    const val PORT_RELEASE_TIMEOUT_MS = 3_000L
    const val PORT_POLL_STEP_MS = 150L
    const val DAEMON_START_TIMEOUT_MS = 5_000L
    const val RESTART_COOLDOWN_MS = 15_000L
    const val MIN_VALID_MODEL_BYTES = 5L * 1024L * 1024L

    const val DAEMON_HOST = "127.0.0.1"
    const val DAEMON_PORT = 18088
    const val PORT_RANGE_START = 18088
    const val PORT_RANGE_END = 18120
    const val DEFAULT_MAX_TOKENS = 384
    const val DAEMON_BASE_URL = "http://$DAEMON_HOST:$DAEMON_PORT"

    const val PET_TOOLS_SCHEMA_JSON =
      """[{"name":"set_pet_state","description":"Set pet mood","parameters":{"type":"object","properties":{"act":{"type":"string","enum":["IDLE","PLAY","SLEEP","PANT","GLARE","EAT","CURIOUS","HAPPY"]},"dE":{"type":"number"},"dA":{"type":"number"},"intensity":{"type":"number"},"line":{"type":"string"}},"required":["act","line"]}}]"""

    const val PET_SYSTEM_PROMPT =
      "Call set_pet_state from telemetry. No prose. Keep line <= 6 words."

    @Volatile private var instance: CactusDaemonManager? = null

    fun getInstance(context: Context): CactusDaemonManager {
      return instance
        ?: synchronized(this) {
          instance ?: CactusDaemonManager(context.applicationContext).also { instance = it }
        }
    }
  }
}
