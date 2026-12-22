/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Brain / Strict App-UID PID-File & /proc Daemon Lifecycle Controller
 */
package com.manas.livingpet.brain

import android.content.Context
import android.os.Process as AndroidProcess
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Enforces zero-`pkill`, zero-`su` daemon process management strictly under LivingPet's own app UID.
 * - Persists the spawned daemon PID in `<filesDir>/cactus.pid`.
 * - Verifies `/proc/<pid>/status` (`Uid:` == `myUid()` and != 0) and `/proc/<pid>/cmdline`
 *   (must contain app package identity + `livingpet_cactus` and never contain `java`, `gradle`,
 *   or `termux`) before signalling any process.
 * - Falls back to verified `/proc/[0-9]*` inspection if `cactus.pid` is missing or stale.
 */
object CactusProcessController {

  const val PID_FILE_NAME = "cactus.pid"
  const val LOG_FILE_NAME = "livingpet_cactus.log"
  const val BINARY_FILE_NAME = "livingpet_cactus"
  const val CACTUS_DIR_NAME = "cactus"
  const val SIGTERM_SIGNAL = 15
  const val SIGKILL_SIGNAL = 9
  const val SIGTERM_GRACE_MS = 1_200L
  const val POLL_INTERVAL_MS = 100L

  const val PRIMARY_PACKAGE_ID = "com.alwayspossible.livingpet"

  private val PROC_DIR = File("/proc")
  private val FORBIDDEN_TOKENS = listOf("java", "gradle", "termux")

  fun pidFile(context: Context): File = File(context.filesDir, PID_FILE_NAME)

  fun logFile(context: Context): File = File(context.filesDir, LOG_FILE_NAME)

  fun cactusStorageDir(context: Context): File =
    File(context.noBackupFilesDir, CACTUS_DIR_NAME).apply { mkdirs() }

  fun binaryFile(context: Context): File =
    File(cactusStorageDir(context), BINARY_FILE_NAME)

  fun savePid(context: Context, pid: Long): Boolean {
    if (pid <= 1L) return false
    val file = pidFile(context)
    file.parentFile?.mkdirs()
    file.writeText("$pid\n", Charsets.UTF_8)
    return true
  }

  fun readPid(context: Context): Int? {
    val file = pidFile(context)
    if (!file.exists()) return null
    val parsed = runCatching { file.readText(Charsets.UTF_8).trim().toIntOrNull() }.getOrNull()
    return parsed?.takeIf { it > 1 }
  }

  fun clearPid(context: Context) {
    val file = pidFile(context)
    if (file.exists()) {
      runCatching { file.delete() }
    }
  }

  fun extractProcessPid(process: Process): Long {
    // Prefer Java 9+ / Android API 34+ Process.pid() via reflection so compileSdk/minSdk stay safe
    val methodPid =
      runCatching {
        val m = Process::class.java.getMethod("pid")
        (m.invoke(process) as? Long) ?: -1L
      }.getOrDefault(-1L)
    if (methodPid > 1L) return methodPid

    // Fallback to private `pid` field on UNIXProcess / ProcessImpl
    val fieldNames = listOf("pid", "handle")
    var cls: Class<*>? = process.javaClass
    while (cls != null && cls != Any::class.java) {
      for (name in fieldNames) {
        val extracted =
          runCatching {
            val f = cls.getDeclaredField(name)
            f.isAccessible = true
            when (val value = f.get(process)) {
              is Int -> value.toLong()
              is Long -> value
              null -> -1L
              else -> -1L
            }
          }.getOrDefault(-1L)
        if (extracted > 1L && name == "pid") {
          return extracted
        }
      }
      cls = cls.superclass
    }
    return -1L
  }

  fun parseUidFromProcStatus(statusText: String): Int? {
    if (statusText.isBlank()) return null
    for (line in statusText.lineSequence()) {
      val trimmed = line.trimStart()
      if (trimmed.startsWith("Uid:", ignoreCase = true)) {
        val remainder = trimmed.substringAfter(':').trim()
        val firstToken = remainder.split(Regex("\\s+")).firstOrNull() ?: return null
        return firstToken.toIntOrNull()
      }
    }
    return null
  }

  fun normalizeCmdline(rawBytes: ByteArray): String {
    if (rawBytes.isEmpty()) return ""
    val chars = CharArray(rawBytes.size)
    for (i in rawBytes.indices) {
      val b = rawBytes[i].toInt() and 0xFF
      chars[i] = if (b == 0) ' ' else b.toChar()
    }
    return String(chars).replace(Regex("\\s+"), " ").trim()
  }

  fun isVerifiedLivingPetCactusEntry(
    pid: Int,
    myPid: Int = AndroidProcess.myPid(),
    myUid: Int = AndroidProcess.myUid(),
    uid: Int?,
    cmdline: String?,
    expectedPackageName: String = PRIMARY_PACKAGE_ID,
    expectedBinaryPath: String = "",
    requireAppDataDirPrefix: Boolean = false,
  ): Boolean {
    if (pid <= 1 || pid == myPid) return false
    if (uid == null || uid == 0 || uid != myUid) return false
    if (cmdline.isNullOrBlank()) return false

    val lower = cmdline.lowercase(Locale.US)
    if (FORBIDDEN_TOKENS.any { lower.contains(it) }) {
      return false
    }
    if (!cmdline.contains(BINARY_FILE_NAME)) {
      return false
    }

    val matchesPackage =
      cmdline.contains(PRIMARY_PACKAGE_ID) ||
        (expectedPackageName.isNotBlank() && cmdline.contains(expectedPackageName))
    if (!requireAppDataDirPrefix) {
      return matchesPackage || (expectedBinaryPath.isNotBlank() && cmdline.contains(expectedBinaryPath))
    }

    val hasPrimaryAppPath = cmdline.contains("/data/user/0/$PRIMARY_PACKAGE_ID/")
    val hasRuntimePkgPath =
      expectedPackageName.isNotBlank() && cmdline.contains("/data/user/0/$expectedPackageName/")
    val hasExpectedBinaryPath =
      expectedBinaryPath.isNotBlank() && cmdline.contains(expectedBinaryPath)
    return hasPrimaryAppPath || hasRuntimePkgPath || hasExpectedBinaryPath
  }

  fun isVerifiedLivingPetCactus(
    pid: Int,
    context: Context,
    procRoot: File = PROC_DIR,
    myPid: Int = AndroidProcess.myPid(),
    myUid: Int = AndroidProcess.myUid(),
  ): Boolean {
    if (pid <= 1 || pid == myPid) return false
    val pidDir = File(procRoot, pid.toString())
    if (!pidDir.isDirectory) return false

    val statusText = runCatching { File(pidDir, "status").readText(Charsets.UTF_8) }.getOrNull() ?: return false
    val uid = parseUidFromProcStatus(statusText)
    val cmdBytes = runCatching { File(pidDir, "cmdline").readBytes() }.getOrNull() ?: return false
    val cmdline = normalizeCmdline(cmdBytes)

    return isVerifiedLivingPetCactusEntry(
      pid = pid,
      myPid = myPid,
      myUid = myUid,
      uid = uid,
      cmdline = cmdline,
      expectedPackageName = context.packageName,
      expectedBinaryPath = binaryFile(context).absolutePath,
      requireAppDataDirPrefix = false,
    )
  }

  fun readRunningDaemonCmdlinesSafely(
    context: Context,
    procRoot: File = PROC_DIR,
    myPid: Int = AndroidProcess.myPid(),
    myUid: Int = AndroidProcess.myUid(),
  ): List<String> {
    val entries = procRoot.listFiles() ?: return emptyList()
    val result = mutableListOf<String>()
    val expectedBinaryPath = binaryFile(context).absolutePath
    for (dir in entries) {
      if (!dir.isDirectory) continue
      val pid = dir.name.toIntOrNull() ?: continue
      if (pid <= 1 || pid == myPid) continue
      val statusText = runCatching { File(dir, "status").readText(Charsets.UTF_8) }.getOrNull() ?: continue
      val uid = parseUidFromProcStatus(statusText)
      val cmdBytes = runCatching { File(dir, "cmdline").readBytes() }.getOrNull() ?: continue
      val cmdline = normalizeCmdline(cmdBytes)
      if (
        isVerifiedLivingPetCactusEntry(
          pid = pid,
          myPid = myPid,
          myUid = myUid,
          uid = uid,
          cmdline = cmdline,
          expectedPackageName = context.packageName,
          expectedBinaryPath = expectedBinaryPath,
          requireAppDataDirPrefix = true,
        )
      ) {
        result.add(cmdline)
      }
    }
    return result
  }

  suspend fun stopDaemonSafely(
    context: Context,
    procRoot: File = PROC_DIR,
    myPid: Int = AndroidProcess.myPid(),
    myUid: Int = AndroidProcess.myUid(),
    sigtermGraceMs: Long = SIGTERM_GRACE_MS,
    signalSender: (Int, Int) -> Boolean = { pid, sig -> sendSignalViaOs(pid, sig) },
  ): Boolean {
    var stoppedAny = false
    val trackedPid = readPid(context)
    var handledPid: Int? = null
    if (trackedPid != null) {
      if (isVerifiedLivingPetCactus(trackedPid, context, procRoot, myPid, myUid)) {
        terminateVerifiedPid(
          pid = trackedPid,
          context = context,
          procRoot = procRoot,
          myPid = myPid,
          myUid = myUid,
          sigtermGraceMs = sigtermGraceMs,
          signalSender = signalSender,
        )
        stoppedAny = true
        handledPid = trackedPid
      }
      clearPid(context)
    }

    // Fallback safe /proc cleanup for any remaining orphan LivingPet daemon belonging strictly to this app UID
    val orphanCount =
      cleanupOrphanDaemonsSafely(
        context = context,
        procRoot = procRoot,
        myPid = myPid,
        myUid = myUid,
        sigtermGraceMs = sigtermGraceMs,
        excludePid = handledPid,
        signalSender = signalSender,
      )
    return stoppedAny || orphanCount > 0
  }

  suspend fun cleanupOrphanDaemonsSafely(
    context: Context,
    procRoot: File = PROC_DIR,
    myPid: Int = AndroidProcess.myPid(),
    myUid: Int = AndroidProcess.myUid(),
    sigtermGraceMs: Long = SIGTERM_GRACE_MS,
    excludePid: Int? = null,
    signalSender: (Int, Int) -> Boolean = { pid, sig -> sendSignalViaOs(pid, sig) },
  ): Int {
    val entries = procRoot.listFiles() ?: return 0
    val expectedBinaryPath = binaryFile(context).absolutePath
    val verifiedPids = mutableListOf<Int>()

    for (dir in entries) {
      if (!dir.isDirectory) continue
      val pid = dir.name.toIntOrNull() ?: continue
      if (pid <= 1 || pid == myPid || pid == excludePid) continue
      val statusText = runCatching { File(dir, "status").readText(Charsets.UTF_8) }.getOrNull() ?: continue
      val uid = parseUidFromProcStatus(statusText)
      val cmdBytes = runCatching { File(dir, "cmdline").readBytes() }.getOrNull() ?: continue
      val cmdline = normalizeCmdline(cmdBytes)
      if (
        isVerifiedLivingPetCactusEntry(
          pid = pid,
          myPid = myPid,
          myUid = myUid,
          uid = uid,
          cmdline = cmdline,
          expectedPackageName = context.packageName,
          expectedBinaryPath = expectedBinaryPath,
          requireAppDataDirPrefix = true,
        )
      ) {
        verifiedPids.add(pid)
      }
    }

    var signalled = 0
    for (pid in verifiedPids) {
      terminateVerifiedPid(
        pid = pid,
        context = context,
        procRoot = procRoot,
        myPid = myPid,
        myUid = myUid,
        sigtermGraceMs = sigtermGraceMs,
        signalSender = signalSender,
      )
      signalled++
    }
    return signalled
  }

  private suspend fun terminateVerifiedPid(
    pid: Int,
    context: Context,
    procRoot: File,
    myPid: Int,
    myUid: Int,
    sigtermGraceMs: Long,
    signalSender: (Int, Int) -> Boolean,
  ) {
    signalSender(pid, SIGTERM_SIGNAL)
    val deadline = System.currentTimeMillis() + sigtermGraceMs
    val pidDir = File(procRoot, pid.toString())
    while (System.currentTimeMillis() < deadline) {
      if (!pidDir.exists()) return
      delay(POLL_INTERVAL_MS)
    }
    if (pidDir.exists() && isVerifiedLivingPetCactus(pid, context, procRoot, myPid, myUid)) {
      signalSender(pid, SIGKILL_SIGNAL)
    }
  }

  private fun sendSignalViaOs(pid: Int, signal: Int): Boolean {
    return runCatching {
      val osSig = if (signal == SIGKILL_SIGNAL) OsConstants.SIGKILL else OsConstants.SIGTERM
      Os.kill(pid, osSig)
      true
    }.getOrElse {
      if (signal == SIGKILL_SIGNAL) {
        runCatching {
          AndroidProcess.killProcess(pid)
          true
        }.getOrDefault(false)
      } else {
        false
      }
    }
  }
}
