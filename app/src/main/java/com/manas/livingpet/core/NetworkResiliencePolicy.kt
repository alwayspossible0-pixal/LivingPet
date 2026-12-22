/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Core / Network Resilience, Metered Guard & Offline Queue
 */
package com.manas.livingpet.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.math.min
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NetworkConnectionState(
  val isConnected: Boolean = true,
  val isMetered: Boolean = false,
  val isCellular: Boolean = false,
  val transportLabel: String = "Wi-Fi / Unmetered",
) {
  val isUnmetered: Boolean
    get() = isConnected && !isMetered
}

enum class OfflineQueuedTaskKind {
  BRAIN_SYNC,
  PET_GENERATION,
  EMOTION_REFRESH,
}

data class OfflineQueuedTask(
  val id: String,
  val kind: OfflineQueuedTaskKind,
  val detail: String,
  val queuedAtMs: Long,
)

enum class MeteredDownloadTarget {
  OTA_APK,
  CACTUS_OFFLINE_ASSETS,
}

/**
 * Shared network resilience policy providing:
 * 1) Exponential backoff math for flaky mobile connections.
 * 2) ConnectivityManager metered/cellular detection + persisted user preference.
 * 3) Bounded zero-popup offline queue for skipped Gemini/Groq BYOK calls.
 */
object NetworkResiliencePolicy {

  private const val PREFS_NAME = "living_pet_prefs"
  private const val KEY_ALLOW_METERED_DOWNLOADS = "allow_metered_downloads"
  private const val MAX_QUEUED_OFFLINE_TASKS = 16

  private val queueLock = Any()
  private val queuedTasks = ArrayList<OfflineQueuedTask>()

  private val _allowMeteredDownloads = MutableStateFlow(false)
  val allowMeteredDownloads: StateFlow<Boolean> = _allowMeteredDownloads.asStateFlow()

  private val _offlineQueueCount = MutableStateFlow(0)
  val offlineQueueCount: StateFlow<Int> = _offlineQueueCount.asStateFlow()

  @Volatile private var testNetworkOverride: NetworkConnectionState? = null
  @Volatile private var prefsLoaded: Boolean = false

  internal fun setNetworkStateOverrideForTest(override: NetworkConnectionState?) {
    testNetworkOverride = override
  }

  internal fun clearOfflineQueueForTest() {
    synchronized(queueLock) {
      queuedTasks.clear()
      _offlineQueueCount.value = 0
    }
  }

  fun isAllowMeteredDownloads(context: Context): Boolean {
    ensurePrefsLoaded(context)
    return _allowMeteredDownloads.value
  }

  fun setAllowMeteredDownloads(context: Context, allowed: Boolean) {
    val appContext = context.applicationContext
    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_ALLOW_METERED_DOWNLOADS, allowed)
      .apply()
    prefsLoaded = true
    _allowMeteredDownloads.value = allowed
  }

  private fun ensurePrefsLoaded(context: Context) {
    if (prefsLoaded) return
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    _allowMeteredDownloads.value = prefs.getBoolean(KEY_ALLOW_METERED_DOWNLOADS, false)
    prefsLoaded = true
  }

  fun inspectConnection(context: Context): NetworkConnectionState {
    ensurePrefsLoaded(context)
    testNetworkOverride?.let { return it }

    return runCatching {
      val cm =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE)
          as? ConnectivityManager
          ?: return NetworkConnectionState(isConnected = true, isMetered = false, transportLabel = "Standard")
      val activeNet = cm.activeNetwork ?: return NetworkConnectionState(
        isConnected = false,
        isMetered = false,
        isCellular = false,
        transportLabel = "Offline",
      )
      val caps = cm.getNetworkCapabilities(activeNet) ?: return NetworkConnectionState(
        isConnected = false,
        isMetered = false,
        isCellular = false,
        transportLabel = "Offline",
      )
      val hasInternet =
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
          caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
      // On Robolectric/some local virtual interfaces NET_CAPABILITY_VALIDATED may be absent while INTERNET is true
      val connected =
        if (hasInternet) true
        else caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

      val cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
      val metered =
        cm.isActiveNetworkMetered ||
          !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
          cellular

      val label =
        when {
          !connected -> "Offline"
          cellular -> "Mobile Data (Metered)"
          metered -> "Metered Network"
          else -> "Wi-Fi / Unmetered"
        }

      NetworkConnectionState(
        isConnected = connected,
        isMetered = metered,
        isCellular = cellular,
        transportLabel = label,
      )
    }.getOrDefault(
      NetworkConnectionState(
        isConnected = true,
        isMetered = false,
        isCellular = false,
        transportLabel = "Standard",
      ),
    )
  }

  fun shouldPromptBeforeLargeDownload(
    context: Context,
    bypassPromptOnce: Boolean = false,
  ): Boolean {
    if (bypassPromptOnce) return false
    if (isAllowMeteredDownloads(context)) return false
    val net = inspectConnection(context)
    return net.isConnected && net.isMetered
  }

  fun computeBackoffDelayMs(
    retryAttempt: Int,
    baseDelayMs: Long = 800L,
    maxDelayMs: Long = 8_000L,
  ): Long {
    val shift = retryAttempt.coerceIn(0, 6)
    val scaled = baseDelayMs shl shift
    return min(scaled, maxDelayMs).coerceAtLeast(baseDelayMs)
  }

  fun isTransientNetworkException(error: Throwable?): Boolean {
    var cur = error
    var depth = 0
    while (cur != null && depth < 6) {
      if (cur is UnknownHostException ||
        cur is ConnectException ||
        cur is NoRouteToHostException ||
        cur is SocketTimeoutException ||
        cur is SocketException ||
        cur is InterruptedIOException ||
        cur is SSLException
      ) {
        return true
      }
      cur = cur.cause
      depth++
    }
    val msg = error?.message?.lowercase().orEmpty()
    return "timed out" in msg ||
      "unable to resolve host" in msg ||
      "network is unreachable" in msg ||
      "connection reset" in msg ||
      "connection abort" in msg ||
      "unexpected end of stream" in msg ||
      "broken pipe" in msg
  }

  fun enqueueOfflineTask(
    kind: OfflineQueuedTaskKind,
    detail: String,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    val cleanDetail = detail.trim().take(80).ifBlank { kind.name }
    val key = "${kind.name}:$cleanDetail"
    synchronized(queueLock) {
      queuedTasks.removeAll { it.id == key }
      queuedTasks.add(
        OfflineQueuedTask(
          id = key,
          kind = kind,
          detail = cleanDetail,
          queuedAtMs = nowMs,
        ),
      )
      while (queuedTasks.size > MAX_QUEUED_OFFLINE_TASKS) {
        queuedTasks.removeAt(0)
      }
      _offlineQueueCount.value = queuedTasks.size
    }
  }

  fun snapshotOfflineQueue(): List<OfflineQueuedTask> =
    synchronized(queueLock) { queuedTasks.toList() }

  fun drainOfflineQueueIfOnline(context: Context): List<OfflineQueuedTask> {
    if (!inspectConnection(context).isConnected) return emptyList()
    return synchronized(queueLock) {
      val drained = queuedTasks.toList()
      queuedTasks.clear()
      _offlineQueueCount.value = 0
      drained
    }
  }
}
