/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Diagnostics & Telemetry / In-App Logcat & Crash Recorder
 */
package com.manas.livingpet.diagnostics

import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.manas.livingpet.security.SecuritySanitizer

enum class LogLevel(val short: String, val severityRank: Int) {
  VERBOSE("V", 0),
  DEBUG("D", 1),
  INFO("I", 2),
  WARN("W", 3),
  ERROR("E", 4),
  FATAL("F", 5),
  ;

  companion object {
    fun fromChar(ch: Char): LogLevel {
      return when (ch.uppercaseChar()) {
        'V' -> VERBOSE
        'D' -> DEBUG
        'I' -> INFO
        'W' -> WARN
        'E' -> ERROR
        'F', 'A' -> FATAL
        else -> INFO
      }
    }
  }
}

enum class LogFilterMode {
  ERRORS_ONLY,
  WARN_PLUS,
  ALL,
}

data class LogEntry(
  val id: Long,
  val timestamp: String,
  val level: LogLevel,
  val tag: String,
  val message: String,
  val rawLine: String,
)

/**
 * Powered by ALWAYS POSSIBLE — Thread-safe in-app Logcat streamer, error recorder,
 * and persistent uncaught-crash logger stored under `noBackupFilesDir/logs/last_errors.log`.
 */
class AppLogcatManager private constructor(context: Context) {

  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val logsDir: File = File(appContext.noBackupFilesDir, "logs").apply { mkdirs() }
  val errorLogFile: File = File(logsDir, ERROR_LOG_FILE_NAME)

  private val bufferLock = Any()
  private val ringBuffer = ArrayDeque<LogEntry>(MAX_BUFFER_LINES)
  private val fileLock = Any()
  private val dedupLock = Any()
  private val recentDedupTimestamps = LinkedHashMap<String, Long>(16, 0.75f, true)

  private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
  val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

  private val _isPaused = MutableStateFlow(false)
  val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

  private val _isStreaming = MutableStateFlow(false)
  val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

  private val _streamSourceLabel = MutableStateFlow("Initialized")
  val streamSourceLabel: StateFlow<String> = _streamSourceLabel.asStateFlow()

  private val _previousCrashSummary = MutableStateFlow<String?>(null)
  val previousCrashSummary: StateFlow<String?> = _previousCrashSummary.asStateFlow()

  private var streamJob: Job? = null

  @Volatile private var activeProcess: java.lang.Process? = null

  init {
    installUncaughtExceptionHandler()
    loadPersistedErrorsOnStartup()
    drainEarlyRecords()
    startStreaming()
  }

  fun installUncaughtExceptionHandler() {
    if (!crashHandlerInstalled.compareAndSet(false, true)) return
    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      runCatching {
        val nowTs = fullTimestampFormat.get()?.format(Date()) ?: "00-00 00:00:00.000"
        val stack = SecuritySanitizer.redactSecrets(Log.getStackTraceString(throwable))
        val crashBlock =
          buildString {
            append("=== UNCAUGHT CRASH ").append(nowTs).append(" [thread=").append(thread.name).append("] ===\n")
            append(nowTs).append(" F/UncaughtException(").append(Process.myPid()).append("): ")
            append(SecuritySanitizer.redactSecrets(throwable.javaClass.name + ": " + (throwable.message ?: "crash")))
            append('\n')
            if (stack.isNotBlank()) {
              append(stack.trimEnd()).append('\n')
            }
          }
        appendToErrorLogFile(crashBlock)
        val entry =
          LogEntry(
            id = nextId.incrementAndGet(),
            timestamp = nowTs,
            level = LogLevel.FATAL,
            tag = "UncaughtException",
            message =
              SecuritySanitizer.redactSecrets(
                "${throwable.javaClass.simpleName}: ${throwable.message ?: "Fatal crash"}\n${stack.take(900)}",
              ),
            rawLine = "$nowTs F/UncaughtException: ${throwable.message}",
          )
        appendEntry(entry, forceBypassPause = true)
      }
      previousHandler?.uncaughtException(thread, throwable)
    }
  }

  private fun loadPersistedErrorsOnStartup() {
    val lines =
      synchronized(fileLock) {
        if (!errorLogFile.exists() || errorLogFile.length() == 0L) return
        runCatching { errorLogFile.readLines() }.getOrDefault(emptyList())
      }
    if (lines.isEmpty()) return

    val lastCrashStart = lines.indexOfLast { it.startsWith("=== UNCAUGHT CRASH ") }
    if (lastCrashStart >= 0) {
      val crashExcerpt =
        lines
          .drop(lastCrashStart)
          .take(12)
          .joinToString("\n")
      _previousCrashSummary.value = SecuritySanitizer.redactSecrets(crashExcerpt)
    }

    val recentPersisted = lines.takeLast(80)
    val parsedEntries = ArrayList<LogEntry>(recentPersisted.size)
    for (line in recentPersisted) {
      if (line.isBlank()) continue
      val parsed = parsePersistedOrRawLine(line)
      parsedEntries.add(parsed)
    }
    if (parsedEntries.isNotEmpty()) {
      synchronized(bufferLock) {
        parsedEntries.forEach { entry ->
          if (ringBuffer.size >= MAX_BUFFER_LINES) ringBuffer.removeFirst()
          ringBuffer.addLast(entry)
        }
        _entries.value = ringBuffer.toList()
      }
    }
  }

  private fun parsePersistedOrRawLine(line: String): LogEntry {
    parseLogcatLine(line)?.let { return it }
    val trimmed = SecuritySanitizer.redactSecrets(line.trim())
    val level =
      when {
        trimmed.startsWith("=== UNCAUGHT CRASH") || trimmed.contains("FATAL", ignoreCase = true) -> LogLevel.FATAL
        trimmed.startsWith("Caused by:") || trimmed.startsWith("at ") || trimmed.contains("Exception") -> LogLevel.ERROR
        else -> LogLevel.ERROR
      }
    return LogEntry(
      id = nextId.incrementAndGet(),
      timestamp = currentShortTime(),
      level = level,
      tag = "SavedErrorLog",
      message = trimmed,
      rawLine = trimmed,
    )
  }

  private fun drainEarlyRecords() {
    val drained =
      synchronized(earlyRecordsLock) {
        val copy = earlyRecords.toList()
        earlyRecords.clear()
        copy
      }
    drained.forEach { (level, tag, message, throwable) ->
      recordInternal(level, tag, message, throwable)
    }
  }

  fun dismissPreviousCrashSummary() {
    _previousCrashSummary.value = null
  }

  fun setPaused(paused: Boolean) {
    _isPaused.value = paused
  }

  fun togglePaused(): Boolean {
    val next = !_isPaused.value
    _isPaused.value = next
    return next
  }

  fun clearLogs(alsoClearPersistedErrors: Boolean = true) {
    synchronized(bufferLock) {
      ringBuffer.clear()
      _entries.value = emptyList()
    }
    synchronized(dedupLock) {
      recentDedupTimestamps.clear()
    }
    _previousCrashSummary.value = null
    if (alsoClearPersistedErrors) {
      synchronized(fileLock) {
        runCatching {
          if (errorLogFile.exists()) {
            errorLogFile.writeText("")
          }
        }
      }
    }
  }

  fun recordLocalError(tag: String, message: String, throwable: Throwable? = null) {
    recordInternal(LogLevel.ERROR, tag, message, throwable)
  }

  fun recordLocalWarn(tag: String, message: String, throwable: Throwable? = null) {
    recordInternal(LogLevel.WARN, tag, message, throwable)
  }

  fun recordLocalInfo(tag: String, message: String) {
    recordInternal(LogLevel.INFO, tag, message, null)
  }

  private fun recordInternal(
    level: LogLevel,
    tag: String,
    message: String,
    throwable: Throwable?,
  ) {
    val safeTag = tag.trim().take(48).ifBlank { "LivingPet" }
    val cleanMsg = SecuritySanitizer.redactSecrets(message.trim())
    val stackText =
      throwable?.let { t ->
        SecuritySanitizer.redactSecrets(Log.getStackTraceString(t)).trimEnd()
      }.orEmpty()
    val fullMessage =
      if (stackText.isNotBlank()) "$cleanMsg\n$stackText"
      else cleanMsg

    if (isDuplicateWithinCooldown(level, safeTag, fullMessage)) {
      return
    }

    when (level) {
      LogLevel.FATAL, LogLevel.ERROR -> runCatching { Log.e(safeTag, cleanMsg, throwable) }
      LogLevel.WARN -> runCatching { Log.w(safeTag, cleanMsg, throwable) }
      LogLevel.INFO -> runCatching { Log.i(safeTag, cleanMsg) }
      LogLevel.DEBUG -> runCatching { Log.d(safeTag, cleanMsg) }
      LogLevel.VERBOSE -> runCatching { Log.v(safeTag, cleanMsg) }
    }

    val ts = fullTimestampFormat.get()?.format(Date()) ?: "00-00 00:00:00.000"
    val raw = "$ts ${level.short}/$safeTag(${Process.myPid()}): $fullMessage"
    val entry =
      LogEntry(
        id = nextId.incrementAndGet(),
        timestamp = ts,
        level = level,
        tag = safeTag,
        message = fullMessage,
        rawLine = raw,
      )

    val isCritical = level == LogLevel.ERROR || level == LogLevel.FATAL
    if (isCritical) {
      appendToErrorLogFile(raw + "\n")
    }
    appendEntry(entry, forceBypassPause = isCritical)
  }

  private fun isDuplicateWithinCooldown(level: LogLevel, tag: String, message: String): Boolean {
    val dedupKey = "${level.name}|${tag.trim()}|${message.trim()}"
    val nowMs = System.currentTimeMillis()
    return synchronized(dedupLock) {
      val prevAt = recentDedupTimestamps[dedupKey]
      if (prevAt != null && (nowMs - prevAt) < DEDUP_WINDOW_MS) {
        true
      } else {
        recentDedupTimestamps[dedupKey] = nowMs
        if (recentDedupTimestamps.size > 48) {
          val it = recentDedupTimestamps.entries.iterator()
          while (it.hasNext() && recentDedupTimestamps.size > 32) {
            it.next()
            it.remove()
          }
        }
        false
      }
    }
  }

  private fun appendEntry(
    entry: LogEntry,
    forceBypassPause: Boolean = false,
    checkDedup: Boolean = false,
  ) {
    if (_isPaused.value && !forceBypassPause) return
    if (checkDedup && isDuplicateWithinCooldown(entry.level, entry.tag, entry.message)) return
    synchronized(bufferLock) {
      if (ringBuffer.size >= MAX_BUFFER_LINES) {
        ringBuffer.removeFirst()
      }
      ringBuffer.addLast(entry)
      _entries.value = ringBuffer.toList()
    }
  }

  private fun appendToErrorLogFile(block: String) {
    synchronized(fileLock) {
      runCatching {
        if (!logsDir.exists()) logsDir.mkdirs()
        if (errorLogFile.exists() && errorLogFile.length() > MAX_ERROR_LOG_BYTES) {
          val keptTail =
            runCatching { errorLogFile.readLines().takeLast(200).joinToString("\n") + "\n" }
              .getOrDefault("")
          errorLogFile.writeText(keptTail)
        }
        FileOutputStream(errorLogFile, true).use { out ->
          out.write(block.toByteArray(Charsets.UTF_8))
          out.fd.sync()
        }
      }
    }
  }

  fun startStreaming() {
    if (isRobolectricRuntime()) {
      _streamSourceLabel.value = "In-App Ring Buffer (Test)"
      _isStreaming.value = false
      return
    }
    if (streamJob?.isActive == true) return
    streamJob =
      scope.launch {
        _isStreaming.value = true
        val pid = Process.myPid()
        var useRootFallback = false

        while (isActive) {
          var receivedAnyLine = false
          val cmd =
            if (!useRootFallback) {
              arrayOf("logcat", "-v", "time", "--pid=$pid", "-T", "150")
            } else {
              arrayOf("su", "-c", "logcat -v time --pid=$pid -T 150")
            }
          _streamSourceLabel.value =
            if (useRootFallback) "su logcat (pid=$pid)" else "logcat (pid=$pid)"

          val exitCode =
            try {
              val proc =
                ProcessBuilder(*cmd)
                  .redirectErrorStream(true)
                  .start()
              activeProcess = proc
              BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { reader ->
                while (isActive) {
                  val text = reader.readLine() ?: break
                  if (text.startsWith("--------- beginning of")) continue
                  receivedAnyLine = true
                  val parsed = parseLogcatLine(text) ?: continue
                  if (!_isPaused.value) {
                    appendEntry(parsed, forceBypassPause = false, checkDedup = true)
                  }
                }
              }
              proc.waitFor()
            } catch (_: Throwable) {
              -1
            } finally {
              runCatching { activeProcess?.destroy() }
              activeProcess = null
            }

          if (!isActive) break
          if (!useRootFallback && (!receivedAnyLine || exitCode != 0)) {
            useRootFallback = true
            delay(400L)
          } else {
            delay(1_500L)
          }
        }
        _isStreaming.value = false
      }
  }

  fun stopStreaming() {
    streamJob?.cancel()
    streamJob = null
    runCatching { activeProcess?.destroy() }
    activeProcess = null
    _isStreaming.value = false
  }

  fun exportFormattedText(filteredEntries: List<LogEntry>): String {
    return SecuritySanitizer.redactSecrets(
      filteredEntries.joinToString("\n") { entry ->
        "${entry.timestamp} ${entry.level.short}/${entry.tag}: ${entry.message}"
      },
    )
  }

  fun exportRedactedReport(
    filteredEntries: List<LogEntry>,
    appVersion: String,
    modeLabel: String,
  ): String {
    val header =
      buildString {
        appendLine("# Living Pet Diagnostics Logcat Export (Redacted)")
        appendLine("# AppVersion: $appVersion | Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("# Filter: $modeLabel | Entries: ${filteredEntries.size} | Source: ${_streamSourceLabel.value}")
        appendLine()
      }
    val body =
      if (filteredEntries.isEmpty()) "(No matching logcat entries)"
      else exportFormattedText(filteredEntries)
    return SecuritySanitizer.redactSecrets(header + body)
  }

  fun buildRedactedCrashReport(
    filteredEntries: List<LogEntry>,
    appVersion: String,
    modeLabel: String,
    previousCrashSummary: String? = null,
    extraNote: String? = null,
  ): String {
    val errorEntries =
      filteredEntries
        .filter { it.level.severityRank >= LogLevel.WARN.severityRank }
        .takeLast(25)
        .ifEmpty { filteredEntries.takeLast(20) }
    val report =
      buildString {
        appendLine("### Living Pet Issue / Crash Report (Redacted)")
        appendLine("- AppVersion: $appVersion")
        appendLine("- Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
        appendLine("- ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
        if (!previousCrashSummary.isNullOrBlank()) {
          appendLine("- Crash / Recovery Summary: ${SecuritySanitizer.redactSecrets(previousCrashSummary)}")
        }
        if (!extraNote.isNullOrBlank()) {
          appendLine("- Context: ${SecuritySanitizer.redactSecrets(extraNote)}")
        }
        appendLine()
        appendLine("```")
        appendLine(exportRedactedReport(errorEntries, appVersion, modeLabel).take(3500))
        appendLine("```")
      }
    return SecuritySanitizer.redactSecrets(report)
  }

  fun buildPrefilledGitHubIssueUrl(
    filteredEntries: List<LogEntry>,
    appVersion: String,
    modeLabel: String,
    previousCrashSummary: String? = null,
    extraNote: String? = null,
  ): String {
    val title =
      if (!previousCrashSummary.isNullOrBlank()) {
        "[Bug] ${SecuritySanitizer.redactSecrets(previousCrashSummary).take(72)}"
      } else {
        "[Bug] Issue report on ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
      }
    val body =
      buildRedactedCrashReport(
        filteredEntries = filteredEntries,
        appVersion = appVersion,
        modeLabel = modeLabel,
        previousCrashSummary = previousCrashSummary,
        extraNote = extraNote,
      ).take(2200)
    return "$REPO_NEW_ISSUE_BASE_URL?title=${android.net.Uri.encode(title)}&body=${android.net.Uri.encode(body)}"
  }

  companion object {
    const val REPO_NEW_ISSUE_BASE_URL = "https://github.com/alwayspossible0-pixal/LivingPet/issues/new"
    const val MAX_BUFFER_LINES = 1_500
    const val MAX_ERROR_LOG_BYTES = 256L * 1024L
    const val DEDUP_WINDOW_MS = 5_000L
    const val ERROR_LOG_FILE_NAME = "last_errors.log"

    private val LOGCAT_TIME_REGEX =
      Regex("""^(\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3})\s+([VDIWEFA])/([^\s(:]+)\s*(?:\(\s*\d+\))?:\s*(.*)$""")

    private val nextId = AtomicLong(0L)
    private val crashHandlerInstalled = AtomicBoolean(false)
    private val earlyRecordsLock = Any()
    private val earlyRecords = ArrayList<EarlyRecord>()

    private data class EarlyRecord(
      val level: LogLevel,
      val tag: String,
      val message: String,
      val throwable: Throwable?,
    )

    private val fullTimestampFormat =
      object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat {
          return SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        }
      }

    @Volatile private var instance: AppLogcatManager? = null

    fun getInstance(context: Context): AppLogcatManager {
      return instance
        ?: synchronized(this) {
          instance ?: AppLogcatManager(context.applicationContext).also { instance = it }
        }
    }

    fun recordError(tag: String, message: String, throwable: Throwable? = null) {
      val inst = instance
      if (inst != null) {
        inst.recordLocalError(tag, message, throwable)
      } else {
        runCatching { Log.e(tag, SecuritySanitizer.redactSecrets(message), throwable) }
        synchronized(earlyRecordsLock) {
          if (earlyRecords.size < 100) {
            earlyRecords.add(EarlyRecord(LogLevel.ERROR, tag, message, throwable))
          }
        }
      }
    }

    fun recordWarn(tag: String, message: String, throwable: Throwable? = null) {
      val inst = instance
      if (inst != null) {
        inst.recordLocalWarn(tag, message, throwable)
      } else {
        runCatching { Log.w(tag, SecuritySanitizer.redactSecrets(message), throwable) }
        synchronized(earlyRecordsLock) {
          if (earlyRecords.size < 100) {
            earlyRecords.add(EarlyRecord(LogLevel.WARN, tag, message, throwable))
          }
        }
      }
    }

    fun recordInfo(tag: String, message: String) {
      val inst = instance
      if (inst != null) {
        inst.recordLocalInfo(tag, message)
      } else {
        runCatching { Log.i(tag, SecuritySanitizer.redactSecrets(message)) }
      }
    }

    fun parseLogcatLine(rawLine: String): LogEntry? {
      val trimmed = rawLine.trimEnd()
      if (trimmed.isBlank()) return null
      val match = LOGCAT_TIME_REGEX.matchEntire(trimmed)
      if (match != null) {
        val ts = match.groupValues[1]
        val level = LogLevel.fromChar(match.groupValues[2].firstOrNull() ?: 'I')
        val tag = match.groupValues[3].trim()
        val msg = SecuritySanitizer.redactSecrets(match.groupValues[4])
        return LogEntry(
          id = nextId.incrementAndGet(),
          timestamp = ts,
          level = level,
          tag = tag,
          message = msg,
          rawLine = SecuritySanitizer.redactSecrets(trimmed),
        )
      }
      val fallbackLevel =
        when {
          trimmed.contains("FATAL EXCEPTION", ignoreCase = true) ||
            trimmed.startsWith("E/") -> LogLevel.ERROR
          trimmed.startsWith("W/") -> LogLevel.WARN
          else -> LogLevel.DEBUG
        }
      val safeLine = SecuritySanitizer.redactSecrets(trimmed)
      return LogEntry(
        id = nextId.incrementAndGet(),
        timestamp = currentShortTime(),
        level = fallbackLevel,
        tag = "Logcat",
        message = safeLine,
        rawLine = safeLine,
      )
    }

    val NOISY_FRAMEWORK_TAGS: Set<String> =
      setOf(
        "IJankManager",
        "SchedAssist",
        "OplusBracketLog",
        "OplusPredictiveBackController",
        "UAH_CLIENT",
      )

    fun isNoisyFrameworkTag(tag: String): Boolean {
      val trimmed = tag.trim()
      return NOISY_FRAMEWORK_TAGS.any { noisy -> trimmed.equals(noisy, ignoreCase = true) }
    }

    fun filterEntries(
      entries: List<LogEntry>,
      mode: LogFilterMode,
      searchQuery: String,
      suppressFrameworkNoise: Boolean = (mode == LogFilterMode.ERRORS_ONLY),
    ): List<LogEntry> {
      val q = searchQuery.trim().lowercase(Locale.US)
      return entries.filter { entry ->
        val levelOk =
          when (mode) {
            LogFilterMode.ERRORS_ONLY -> entry.level.severityRank >= LogLevel.ERROR.severityRank
            LogFilterMode.WARN_PLUS -> entry.level.severityRank >= LogLevel.WARN.severityRank
            LogFilterMode.ALL -> true
          }
        if (!levelOk) return@filter false
        if (suppressFrameworkNoise && isNoisyFrameworkTag(entry.tag)) return@filter false
        if (q.isEmpty()) return@filter true
        entry.tag.lowercase(Locale.US).contains(q) ||
          entry.message.lowercase(Locale.US).contains(q)
      }
    }

    private fun currentShortTime(): String {
      return fullTimestampFormat.get()?.format(Date()) ?: "00-00 00:00:00.000"
    }

    private fun isRobolectricRuntime(): Boolean {
      return Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
        System.getProperty("java.vm.name")?.contains("Dalvik", ignoreCase = true) == false
    }
  }
}
