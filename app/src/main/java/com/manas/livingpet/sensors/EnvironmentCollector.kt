// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.sensors

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.PowerManager
import android.os.Process
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.PetAction

class EnvironmentCollector(
  private val context: Context,
  val sysfsReader: RootSysfsReader,
  private val scope: CoroutineScope,
  private val onSignificantSnapshot: suspend (EnvironmentSnapshot) -> Unit,
) : SensorEventListener {

  private val appContext = context.applicationContext
  private val sensorManager =
    appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  private val powerManager =
    appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
  private val usageStatsManager =
    appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

  private val lightSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
  private val stepCounterSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

  private val _liveSnapshot = MutableStateFlow<EnvironmentSnapshot?>(null)
  val liveSnapshot: StateFlow<EnvironmentSnapshot?> = _liveSnapshot.asStateFlow()

  private val _isScreenOn = MutableStateFlow(powerManager.isInteractive)
  val isScreenOn: StateFlow<Boolean> = _isScreenOn.asStateFlow()

  private var isStarted = false
  private var sensorsRegistered = false
  private var periodicPollJob: Job? = null
  private val sampleLock = Any()
  private var pendingSampleJob: Job? = null
  private val sampleGeneration = AtomicLong(0L)

  @Volatile private var currentLux: Float = 120f
  @Volatile private var currentBatteryPct: Int = 80
  @Volatile private var currentCharging: Boolean = false
  @Volatile private var prevMoodName: String = PetAction.IDLE.name

  private var screenSessionStartMs: Long = System.currentTimeMillis()
  private var lastScreenOffMs: Long = System.currentTimeMillis()
  private var lastCommitMs: Long = 0L
  private var lastCommittedSnapshot: EnvironmentSnapshot? = null

  // Rolling 1-hour step tracker (timestampMs, cumulativeSensorSteps)
  private val stepHistory = ArrayDeque<Pair<Long, Long>>()
  private var latestSteps1h: Int = 0

  private val systemReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        when (intent?.action) {
          Intent.ACTION_BATTERY_CHANGED -> {
            val prevBat = currentBatteryPct
            val prevChg = currentCharging
            updateBatteryFromIntent(intent)
            val changed = (prevBat != currentBatteryPct) || (prevChg != currentCharging)
            scheduleSample(forceCommit = changed, forceHysteresisCheck = true)
          }
          Intent.ACTION_POWER_CONNECTED -> {
            BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(appContext)
            val sticky = BatteryTelemetryReader.readSticky(appContext)
            if (sticky != null) {
              currentBatteryPct = sticky.batteryPct
              currentCharging = sticky.isCharging
            }
            scheduleSample(forceCommit = true, forceHysteresisCheck = true)
          }
          Intent.ACTION_POWER_DISCONNECTED -> {
            BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(
              appContext,
              forceUnplugged = true,
            )
            currentCharging = false
            scheduleSample(forceCommit = true, forceHysteresisCheck = true)
          }
          Intent.ACTION_SCREEN_ON,
          Intent.ACTION_USER_PRESENT -> {
            val now = System.currentTimeMillis()
            _isScreenOn.value = true
            screenSessionStartMs = now
            registerLowPowerSensors()
            startActivePolling()
            scheduleSample(forceHysteresisCheck = true)
          }
          Intent.ACTION_SCREEN_OFF -> {
            val now = System.currentTimeMillis()
            _isScreenOn.value = false
            lastScreenOffMs = now
            unregisterLowPowerSensors()
            stopActivePolling()
            // Capture one final transition snapshot before entering sleep stillness
            scheduleSample(forceHysteresisCheck = true)
          }
        }
      }
    }

  fun start() {
    if (isStarted) return
    isStarted = true

    val filter =
      IntentFilter().apply {
        addAction(Intent.ACTION_BATTERY_CHANGED)
        addAction(Intent.ACTION_POWER_CONNECTED)
        addAction(Intent.ACTION_POWER_DISCONNECTED)
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_USER_PRESENT)
      }
    ContextCompat.registerReceiver(
      appContext,
      systemReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )

    val stickyBattery =
      appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    if (stickyBattery != null) {
      updateBatteryFromIntent(stickyBattery)
    }

    if (powerManager.isInteractive) {
      _isScreenOn.value = true
      screenSessionStartMs = System.currentTimeMillis()
      registerLowPowerSensors()
      startActivePolling()
    } else {
      _isScreenOn.value = false
      lastScreenOffMs = System.currentTimeMillis()
    }

    scheduleSample(forceCommit = true)
  }

  fun cancelPendingSamples() {
    sampleGeneration.incrementAndGet()
    synchronized(sampleLock) {
      pendingSampleJob?.cancel()
      pendingSampleJob = null
    }
  }

  fun stop() {
    cancelPendingSamples()
    if (!isStarted) return
    isStarted = false
    stopActivePolling()
    unregisterLowPowerSensors()
    runCatching { appContext.unregisterReceiver(systemReceiver) }
  }

  fun updatePreviousMood(action: PetAction) {
    prevMoodName = action.name
  }

  fun markUserInteraction() {
    lastScreenOffMs = System.currentTimeMillis()
    if (_isScreenOn.value) {
      scheduleSample(forceCommit = true)
    }
  }

  fun sampleNow(forceCommit: Boolean = false) {
    scheduleSample(forceCommit = forceCommit, forceHysteresisCheck = true)
  }

  private fun startActivePolling() {
    if (periodicPollJob?.isActive == true) return
    periodicPollJob =
      scope.launch(Dispatchers.IO) {
        while (isActive && _isScreenOn.value) {
          delay(ACTIVE_POLL_INTERVAL_MS)
          if (_isScreenOn.value) {
            val generation = sampleGeneration.get()
            collectAndEvaluate(forceCommit = false, expectedGeneration = generation)
          }
        }
      }
  }

  private fun stopActivePolling() {
    periodicPollJob?.cancel()
    periodicPollJob = null
  }

  private fun registerLowPowerSensors() {
    if (sensorsRegistered) return
    lightSensor?.let {
      sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
    }
    if (hasActivityRecognitionPermission()) {
      stepCounterSensor?.let {
        sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
      }
    }
    sensorsRegistered = true
  }

  private fun unregisterLowPowerSensors() {
    if (!sensorsRegistered) return
    sensorManager.unregisterListener(this)
    sensorsRegistered = false
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (event == null) return
    when (event.sensor.type) {
      Sensor.TYPE_LIGHT -> {
        val nextLux = event.values.firstOrNull()?.coerceAtLeast(0f) ?: return
        val prevLux = currentLux
        currentLux = nextLux
        if (isSignificantLuxJump(prevLux, nextLux)) {
          scheduleSample(forceHysteresisCheck = true)
        }
      }
      Sensor.TYPE_STEP_COUNTER -> {
        val totalSteps = event.values.firstOrNull()?.toLong() ?: return
        val now = System.currentTimeMillis()
        synchronized(stepHistory) {
          stepHistory.addLast(now to totalSteps)
          val cutoff = now - ONE_HOUR_MS
          while (stepHistory.size > 1 && stepHistory.first().first < cutoff) {
            stepHistory.removeFirst()
          }
          val baseline = stepHistory.firstOrNull()?.second ?: totalSteps
          latestSteps1h = (totalSteps - baseline).coerceAtLeast(0L).toInt()
        }
      }
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  private fun scheduleSample(
    forceCommit: Boolean = false,
    forceHysteresisCheck: Boolean = false,
  ) {
    val generation = sampleGeneration.incrementAndGet()
    synchronized(sampleLock) {
      pendingSampleJob?.cancel()
      pendingSampleJob =
        scope.launch(Dispatchers.IO) {
          collectAndEvaluate(
            forceCommit = forceCommit,
            forceHysteresisCheck = forceHysteresisCheck,
            expectedGeneration = generation,
          )
        }
    }
  }

  private suspend fun collectAndEvaluate(
    forceCommit: Boolean = false,
    forceHysteresisCheck: Boolean = false,
    expectedGeneration: Long? = null,
  ) {
    if (expectedGeneration != null && sampleGeneration.get() != expectedGeneration) return
    val now = System.currentTimeMillis()
    val sysfs = sysfsReader.readTelemetry()
    if (expectedGeneration != null && sampleGeneration.get() != expectedGeneration) return
    val hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    val scrMin =
      if (_isScreenOn.value) {
        ((now - screenSessionStartMs) / 60_000L).toInt().coerceAtLeast(0)
      } else {
        0
      }

    val idleMin =
      if (_isScreenOn.value) {
        0
      } else {
        ((now - lastScreenOffMs) / 60_000L).toInt().coerceAtLeast(0)
      }

    val appCategory = resolveForegroundAppCategory(now)
    if (expectedGeneration != null && sampleGeneration.get() != expectedGeneration) return

    val sticky = BatteryTelemetryReader.readSticky(appContext)
    if (expectedGeneration != null && sampleGeneration.get() != expectedGeneration) return
    if (sticky != null) {
      currentBatteryPct = sticky.batteryPct
      currentCharging = sticky.isCharging
    }
    val isChgNow = sticky?.isCharging ?: currentCharging
    val wattsNow = if (isChgNow) sysfs.chargeWatts else 0f
    val tempNow = sticky?.tempC ?: sysfs.tempC

    val snapshot =
      EnvironmentSnapshot(
        hr = hourOfDay,
        lux = currentLux,
        bat = currentBatteryPct,
        chg = isChgNow,
        chargeWatts = wattsNow,
        tempC = tempNow,
        scrMin = scrMin,
        appCat = appCategory,
        steps1h = latestSteps1h,
        idleMin = idleMin,
        prevMood = prevMoodName,
      )

    if (expectedGeneration != null && sampleGeneration.get() != expectedGeneration) return
    _liveSnapshot.value = snapshot

    if (forceCommit || shouldCommitByHysteresis(snapshot, now, forceHysteresisCheck)) {
      if (expectedGeneration != null && sampleGeneration.get() != expectedGeneration) return
      lastCommitMs = now
      lastCommittedSnapshot = snapshot
      onSignificantSnapshot(snapshot)
    }
  }

  private fun shouldCommitByHysteresis(
    next: EnvironmentSnapshot,
    nowMs: Long,
    checkDelta: Boolean,
  ): Boolean {
    val prev = lastCommittedSnapshot ?: return true
    val cooldownElapsed = (nowMs - lastCommitMs) >= ACTIVE_COOLDOWN_MS
    if (cooldownElapsed) return true
    if (!checkDelta) return false

    if (next.chg != prev.chg) return true
    if (abs(next.chargeWatts - prev.chargeWatts) >= 8.0f) return true
    if (abs(next.tempC - prev.tempC) >= 1.2f) return true
    if ((prev.tempC < 37.5f && next.tempC >= 37.5f) || (prev.tempC < 42.0f && next.tempC >= 42.0f)) {
      return true
    }
    if (isSignificantLuxJump(prev.lux, next.lux)) return true
    if (abs(next.bat - prev.bat) >= 1) return true
    if (next.appCat != prev.appCat && next.appCat != "UNKNOWN") return true
    if (abs(next.steps1h - prev.steps1h) >= 50) return true
    return false
  }

  private fun isSignificantLuxJump(prevLux: Float, nextLux: Float): Boolean {
    val delta = abs(nextLux - prevLux)
    val base = max(prevLux, 15f)
    return delta >= 45f && (nextLux / base >= 2.2f || prevLux / max(nextLux, 15f) >= 2.2f)
  }

  private fun updateBatteryFromIntent(intent: Intent) {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    if (level >= 0 && scale > 0) {
      currentBatteryPct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
    }
    currentCharging = RootSysfsReader.isChargingFromIntent(intent)
  }

  private fun resolveForegroundAppCategory(nowMs: Long): String {
    if (!hasUsageStatsPermission()) return "UNKNOWN"
    return runCatching {
      val events = usageStatsManager.queryEvents(nowMs - 120_000L, nowMs)
      val event = UsageEvents.Event()
      var latestPkg: String? = null
      var latestTs = 0L
      while (events.hasNextEvent()) {
        events.getNextEvent(event)
        if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED && event.timeStamp >= latestTs) {
          latestTs = event.timeStamp
          latestPkg = event.packageName
        }
      }
      val pkg = latestPkg ?: return@runCatching "SYSTEM"
      classifyPackage(pkg)
    }.getOrDefault("UNKNOWN")
  }

  private fun classifyPackage(packageName: String): String {
    if (packageName == appContext.packageName) return "LIVING_PET"
    val pm = appContext.packageManager
    val appInfo =
      runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull() ?: return "SYSTEM"

    return when (appInfo.category) {
      ApplicationInfo.CATEGORY_GAME -> "GAME"
      ApplicationInfo.CATEGORY_SOCIAL -> "SOCIAL"
      ApplicationInfo.CATEGORY_VIDEO,
      ApplicationInfo.CATEGORY_AUDIO -> "MEDIA"
      ApplicationInfo.CATEGORY_PRODUCTIVITY -> "PRODUCTIVITY"
      ApplicationInfo.CATEGORY_MAPS -> "MAPS"
      ApplicationInfo.CATEGORY_NEWS -> "NEWS"
      ApplicationInfo.CATEGORY_IMAGE -> "IMAGE"
      else -> {
        val lower = packageName.lowercase()
        when {
          lower.contains("launcher") || lower.contains("systemui") -> "HOME"
          lower.contains("youtube") || lower.contains("spotify") || lower.contains("netflix") ->
            "MEDIA"
          lower.contains("whatsapp") || lower.contains("instagram") || lower.contains("discord") ->
            "SOCIAL"
          lower.contains("termux") || lower.contains("docs") || lower.contains("chrome") ->
            "PRODUCTIVITY"
          else -> "SYSTEM"
        }
      }
    }
  }

  fun hasUsageStatsPermission(): Boolean {
    val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode =
      appOps.unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        appContext.packageName,
      )
    return mode == AppOpsManager.MODE_ALLOWED
  }

  fun hasActivityRecognitionPermission(): Boolean {
    return ContextCompat.checkSelfPermission(
      appContext,
      Manifest.permission.ACTIVITY_RECOGNITION,
    ) == PackageManager.PERMISSION_GRANTED
  }

  companion object {
    private const val ACTIVE_COOLDOWN_MS = 180_000L
    private const val ACTIVE_POLL_INTERVAL_MS = 30_000L
    private const val ONE_HOUR_MS = 3_600_000L
  }
}
