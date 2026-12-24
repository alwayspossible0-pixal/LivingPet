// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.sensors

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.HomeostasisEngine
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.ui.MainActivity
import com.manas.livingpet.widget.WidgetSyncHelper

class EnvironmentMonitorService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private lateinit var homeostasisEngine: HomeostasisEngine
  private lateinit var sysfsReader: RootSysfsReader
  private lateinit var collector: EnvironmentCollector

  private var powerScreenReceiverRegistered = false
  @Volatile private var lastObservedCharging: Boolean? = null
  @Volatile private var lastObservedBatteryPct: Int? = null

  private val powerAndScreenReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent != null) {
          handlePowerOrScreenBroadcast(intent)
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    homeostasisEngine = HomeostasisEngine.getInstance(applicationContext)
    sysfsReader = RootSysfsReader(applicationContext)
    collector =
      EnvironmentCollector(
        context = applicationContext,
        sysfsReader = sysfsReader,
        scope = serviceScope,
        onSignificantSnapshot = { snapshot -> handleSnapshot(snapshot) },
      )
    createNotificationChannel()
    registerPowerAndScreenReceiver()
  }

  private fun registerPowerAndScreenReceiver() {
    if (powerScreenReceiverRegistered) return
    val filter =
      IntentFilter().apply {
        addAction(Intent.ACTION_POWER_CONNECTED)
        addAction(Intent.ACTION_POWER_DISCONNECTED)
        addAction(Intent.ACTION_BATTERY_CHANGED)
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_USER_PRESENT)
      }
    runCatching {
      ContextCompat.registerReceiver(
        this,
        powerAndScreenReceiver,
        filter,
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      powerScreenReceiverRegistered = true
    }
  }

  internal fun handlePowerOrScreenBroadcast(intent: Intent) {
    val app = applicationContext
    if (isUserPaused(app)) {
      if (intent.action == Intent.ACTION_SCREEN_OFF) {
        WidgetSyncHelper.pauseAllWidgetAnimationsForScreenOff(app)
      }
      return
    }
    when (intent.action) {
      Intent.ACTION_POWER_DISCONNECTED -> {
        if (::collector.isInitialized) {
          collector.cancelPendingSamples()
        }
        val reading =
          BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(
            context = app,
            forceUnplugged = true,
          )
        lastObservedCharging = false
        if (reading != null) lastObservedBatteryPct = reading.batteryPct
        serviceScope.launch(Dispatchers.IO) {
          runCatching {
            PetCoordinator.getInstance(app).habitEngine.recordChargingSample(
              isCharging = false,
              batteryPct = reading?.batteryPct ?: (lastObservedBatteryPct ?: 80),
              chargeWatts = 0f,
            )
          }
        }
        if (::collector.isInitialized) {
          collector.updatePreviousMood(homeostasisEngine.state.value.currentAction)
          collector.sampleNow(forceCommit = true)
        }
        updateNotification(homeostasisEngine.state.value, homeostasisEngine.lastSnapshot.value)
        WidgetSyncHelper.selfHealStalledWidgets(app, "POWER_DISCONNECTED")
      }
      Intent.ACTION_POWER_CONNECTED -> {
        if (::collector.isInitialized) {
          collector.cancelPendingSamples()
        }
        val reading = BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(context = app)
        if (reading != null) {
          lastObservedCharging = reading.isCharging
          lastObservedBatteryPct = reading.batteryPct
        }
        serviceScope.launch(Dispatchers.IO) {
          runCatching {
            val watts = sysfsReader.readTelemetry().chargeWatts
            PetCoordinator.getInstance(app).habitEngine.recordChargingSample(
              isCharging = true,
              batteryPct = reading?.batteryPct ?: (lastObservedBatteryPct ?: 80),
              chargeWatts = watts,
            )
          }
        }
        if (::collector.isInitialized) {
          collector.updatePreviousMood(homeostasisEngine.state.value.currentAction)
          collector.sampleNow(forceCommit = true)
        }
        updateNotification(homeostasisEngine.state.value, homeostasisEngine.lastSnapshot.value)
        WidgetSyncHelper.selfHealStalledWidgets(app, "POWER_CONNECTED")
      }
      Intent.ACTION_BATTERY_CHANGED -> {
        val reading = BatteryTelemetryReader.readSticky(app, batteryIntent = intent) ?: return
        val changed =
          lastObservedCharging != reading.isCharging || lastObservedBatteryPct != reading.batteryPct
        if (changed) {
          if (::collector.isInitialized) {
            collector.cancelPendingSamples()
          }
          lastObservedCharging = reading.isCharging
          lastObservedBatteryPct = reading.batteryPct
          BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(app, batteryIntent = intent)
          if (::collector.isInitialized) {
            collector.updatePreviousMood(homeostasisEngine.state.value.currentAction)
            collector.sampleNow(forceCommit = true)
          }
          updateNotification(homeostasisEngine.state.value, homeostasisEngine.lastSnapshot.value)
          WidgetSyncHelper.syncEntireEcosystem(app)
        }
      }
      Intent.ACTION_SCREEN_OFF -> {
        WidgetSyncHelper.pauseAllWidgetAnimationsForScreenOff(app)
      }
      Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
        if (::collector.isInitialized) {
          collector.cancelPendingSamples()
        }
        val reading = BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(app)
        if (reading != null) {
          lastObservedCharging = reading.isCharging
          lastObservedBatteryPct = reading.batteryPct
        }
        updateNotification(homeostasisEngine.state.value, homeostasisEngine.lastSnapshot.value)
        WidgetSyncHelper.selfHealStalledWidgets(app, intent.action ?: "SCREEN_ON")
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        stopFallbackCollector()
        _isRunning.value = false
        collector.stop()
        runCatching {
          ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_PULSE_NOW -> {
        if (!ensureForeground()) {
          handleForegroundStartFailure(
            context = applicationContext,
            err = null,
            source = "startForeground(PULSE_NOW)",
            triggerImmediatePoll = true,
          )
          stopSelf(startId)
          return START_NOT_STICKY
        }
        stopFallbackCollector()
        collector.start()
        collector.sampleNow(forceCommit = true)
      }
      else -> {
        if (!ensureForeground()) {
          handleForegroundStartFailure(
            context = applicationContext,
            err = null,
            source = "startForeground(START)",
            triggerImmediatePoll = true,
          )
          stopSelf(startId)
          return START_NOT_STICKY
        }
        stopFallbackCollector()
        collector.start()
        _isRunning.value = true
      }
    }
    return START_STICKY
  }

  override fun onTimeout(startId: Int, fgsType: Int) {
    handleForegroundStartFailure(
      context = applicationContext,
      err = IllegalStateException("OS onTimeout reached for fgsType=$fgsType"),
      source = "Service.onTimeout",
      triggerImmediatePoll = false,
    )
    runCatching {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
    }
    stopSelf(startId)
  }

  override fun onDestroy() {
    if (powerScreenReceiverRegistered) {
      runCatching { unregisterReceiver(powerAndScreenReceiver) }
      powerScreenReceiverRegistered = false
    }
    if (::collector.isInitialized) {
      collector.stop()
    }
    serviceScope.cancel()
    if (!isFallbackCollectorActive()) {
      _isRunning.value = false
    }
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun ensureForeground(): Boolean {
    val notification =
      buildNotification(
        state = homeostasisEngine.state.value,
        snapshot = homeostasisEngine.lastSnapshot.value,
      )
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceCompat.startForeground(
          this,
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceCompat.startForeground(
          this,
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
      _foregroundQuotaLimited.value = false
      _isRunning.value = true
      true
    } catch (e: ForegroundServiceStartNotAllowedException) {
      handleForegroundStartFailure(
        context = applicationContext,
        err = e,
        source = "ServiceCompat.startForeground",
        triggerImmediatePoll = false,
      )
      false
    } catch (e: SecurityException) {
      handleForegroundStartFailure(
        context = applicationContext,
        err = e,
        source = "ServiceCompat.startForeground(SecurityException)",
        triggerImmediatePoll = false,
      )
      false
    } catch (e: IllegalStateException) {
      handleForegroundStartFailure(
        context = applicationContext,
        err = e,
        source = "ServiceCompat.startForeground(IllegalStateException)",
        triggerImmediatePoll = false,
      )
      false
    } catch (t: Throwable) {
      handleForegroundStartFailure(
        context = applicationContext,
        err = t,
        source = "ServiceCompat.startForeground",
        triggerImmediatePoll = false,
      )
      false
    }
  }

  private suspend fun handleSnapshot(snapshot: EnvironmentSnapshot) {
    val updated = PetCoordinator.getInstance(applicationContext).onEnvironmentSnapshot(snapshot)
    collector.updatePreviousMood(updated.currentAction)
    updateNotification(updated, snapshot)
  }

  @Volatile private var lastNotifiedAtMs: Long = 0L
  @Volatile private var lastNotifiedFingerprint: String = ""

  private fun updateNotification(state: PetStateVector, snapshot: EnvironmentSnapshot?) {
    val now = System.currentTimeMillis()
    val fingerprint =
      if (snapshot != null) {
        "${state.currentAction.name}|${snapshot.bat}|${snapshot.chg}|${(snapshot.tempC * 2f).toInt()}"
      } else {
        state.currentAction.name
      }
    val actionChanged = lastNotifiedFingerprint.substringBefore('|') != state.currentAction.name
    if (fingerprint == lastNotifiedFingerprint) return
    if (!actionChanged && (now - lastNotifiedAtMs) < NOTIF_UPDATE_MIN_INTERVAL_MS) return

    lastNotifiedAtMs = now
    lastNotifiedFingerprint = fingerprint
    runCatching {
      val manager = getSystemService(NotificationManager::class.java)
      manager.notify(NOTIFICATION_ID, buildNotification(state, snapshot))
    }
  }

  private fun buildNotification(
    state: PetStateVector,
    snapshot: EnvironmentSnapshot?,
  ): Notification {
    val openIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingOpen =
      PendingIntent.getActivity(
        this,
        0,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val telemetryDetail =
      if (snapshot != null) {
        val powerText =
          if (snapshot.chg) String.format(Locale.US, "%d%% • CHARGING ⚡ %.1fW", snapshot.bat, snapshot.chargeWatts)
          else "${snapshot.bat}% • ON BATTERY"
        String.format(
          Locale.US,
          "%s · %s · %.1f°C · %s",
          state.currentAction.name,
          powerText,
          snapshot.tempC,
          state.statusLine,
        )
      } else {
        getString(R.string.notification_body_default)
      }

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_pet_status_notif)
      .setContentTitle(getString(R.string.notification_title))
      .setContentText(telemetryDetail)
      .setStyle(NotificationCompat.BigTextStyle().bigText(telemetryDetail))
      .setContentIntent(pendingOpen)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .build()
  }

  private fun createNotificationChannel() {
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        getString(R.string.notification_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = getString(R.string.notification_channel_description)
        setShowBadge(false)
      }
    val manager = getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(channel)
  }

  companion object {
    const val CHANNEL_ID = "living_pet_habitat_telemetry"
    const val NOTIFICATION_ID = 1101
    const val NOTIF_UPDATE_MIN_INTERVAL_MS = 30_000L
    const val ACTION_START = "com.manas.livingpet.ACTION_START_MONITOR"
    const val ACTION_STOP = "com.manas.livingpet.ACTION_STOP_MONITOR"
    const val ACTION_PULSE_NOW = "com.manas.livingpet.ACTION_PULSE_NOW"

    const val QUOTA_RETRY_COOLDOWN_MS = 15L * 60_000L
    const val QUOTA_LOG_COOLDOWN_MS = 5L * 60_000L
    private const val PREFS_NAME = "living_pet_prefs"
    private const val KEY_QUOTA_UNTIL_MS = "fgs_datasync_quota_until_ms"
    private const val KEY_LAST_QUOTA_LOG_MS = "fgs_datasync_last_log_ms"
    private const val KEY_MONITOR_PAUSED = "monitor_service_paused"

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _isUserPaused = MutableStateFlow(false)
    val isUserPaused: StateFlow<Boolean> = _isUserPaused.asStateFlow()

    private val _foregroundQuotaLimited = MutableStateFlow(false)
    val foregroundQuotaLimited: StateFlow<Boolean> = _foregroundQuotaLimited.asStateFlow()

    private val fallbackLock = Any()
    private var fallbackScope: CoroutineScope? = null
    private var fallbackCollector: EnvironmentCollector? = null

    @Volatile private var quotaPrefsLoaded = false
    @Volatile private var quotaExhaustedUntilMs: Long = 0L
    @Volatile private var lastQuotaLogAtMs: Long = 0L

    private fun ensureQuotaPrefsLoaded(context: Context) {
      if (quotaPrefsLoaded) return
      synchronized(fallbackLock) {
        if (quotaPrefsLoaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        quotaExhaustedUntilMs = prefs.getLong(KEY_QUOTA_UNTIL_MS, 0L)
        lastQuotaLogAtMs = prefs.getLong(KEY_LAST_QUOTA_LOG_MS, 0L)
        _isUserPaused.value = prefs.getBoolean(KEY_MONITOR_PAUSED, false)
        if (System.currentTimeMillis() < quotaExhaustedUntilMs) {
          _foregroundQuotaLimited.value = true
        }
        quotaPrefsLoaded = true
      }
    }

    fun isUserPaused(context: Context): Boolean {
      val app = context.applicationContext
      ensureQuotaPrefsLoaded(app)
      return _isUserPaused.value
    }

    private fun setUserPaused(context: Context, paused: Boolean) {
      val app = context.applicationContext
      _isUserPaused.value = paused
      runCatching {
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
          .edit()
          .putBoolean(KEY_MONITOR_PAUSED, paused)
          .apply()
      }
    }

    fun start(context: Context, userInitiated: Boolean = false) {
      val app = context.applicationContext
      if (userInitiated) {
        setUserPaused(app, false)
      } else if (isUserPaused(app)) {
        return
      }
      safeStartForegroundMonitor(app, ACTION_START)
    }

    fun pulseNow(context: Context) {
      val app = context.applicationContext
      if (isUserPaused(app)) return
      safeStartForegroundMonitor(app, ACTION_PULSE_NOW)
    }

    fun retryForegroundPromotion(context: Context) {
      val app = context.applicationContext
      ensureQuotaPrefsLoaded(app)
      if (_isUserPaused.value) return
      if (isQuotaCooldownActive()) return
      safeStartForegroundMonitor(app, ACTION_START)
    }

    fun stop(context: Context, userInitiated: Boolean = true) {
      val app = context.applicationContext
      if (userInitiated) {
        setUserPaused(app, true)
      }
      stopFallbackCollector()
      _isRunning.value = false
      val intent =
        Intent(app, EnvironmentMonitorService::class.java).apply {
          action = ACTION_STOP
        }
      runCatching { app.startService(intent) }
    }

    internal fun isQuotaCooldownActive(nowMs: Long = System.currentTimeMillis()): Boolean {
      return nowMs < quotaExhaustedUntilMs
    }

    internal fun isFallbackCollectorActive(): Boolean {
      return synchronized(fallbackLock) { fallbackCollector != null }
    }

    internal fun clearQuotaCooldownForTest(context: Context? = null) {
      quotaExhaustedUntilMs = 0L
      lastQuotaLogAtMs = 0L
      _foregroundQuotaLimited.value = false
      _isUserPaused.value = false
      context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()
        ?.remove(KEY_QUOTA_UNTIL_MS)
        ?.remove(KEY_LAST_QUOTA_LOG_MS)
        ?.remove(KEY_MONITOR_PAUSED)
        ?.commit()
      stopFallbackCollector()
      _isRunning.value = false
    }

    private fun safeStartForegroundMonitor(context: Context, action: String) {
      val app = context.applicationContext
      ensureQuotaPrefsLoaded(app)
      val triggerImmediate = action == ACTION_PULSE_NOW
      if (isQuotaCooldownActive()) {
        _foregroundQuotaLimited.value = true
        startFallbackCollector(app, triggerImmediatePoll = triggerImmediate)
        return
      }
      val intent =
        Intent(app, EnvironmentMonitorService::class.java).apply {
          this.action = action
        }
      try {
        app.startForegroundService(intent)
      } catch (e: ForegroundServiceStartNotAllowedException) {
        handleForegroundStartFailure(
          context = app,
          err = e,
          source = "startForegroundService($action)",
          triggerImmediatePoll = triggerImmediate,
        )
      } catch (e: SecurityException) {
        handleForegroundStartFailure(
          context = app,
          err = e,
          source = "startForegroundService($action)",
          triggerImmediatePoll = triggerImmediate,
        )
      } catch (e: IllegalStateException) {
        handleForegroundStartFailure(
          context = app,
          err = e,
          source = "startForegroundService($action)",
          triggerImmediatePoll = triggerImmediate,
        )
      } catch (t: Throwable) {
        handleForegroundStartFailure(
          context = app,
          err = t,
          source = "startForegroundService($action)",
          triggerImmediatePoll = triggerImmediate,
        )
      }
    }

    internal fun handleForegroundStartFailure(
      context: Context,
      err: Throwable?,
      source: String,
      triggerImmediatePoll: Boolean = true,
      nowMs: Long = System.currentTimeMillis(),
    ) {
      val app = context.applicationContext
      ensureQuotaPrefsLoaded(app)
      val nextQuotaUntil = nowMs + QUOTA_RETRY_COOLDOWN_MS
      quotaExhaustedUntilMs = nextQuotaUntil
      _foregroundQuotaLimited.value = true

      val shouldLog = (nowMs - lastQuotaLogAtMs) >= QUOTA_LOG_COOLDOWN_MS
      val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        .putLong(KEY_QUOTA_UNTIL_MS, nextQuotaUntil)
      if (shouldLog) {
        lastQuotaLogAtMs = nowMs
        prefs.putLong(KEY_LAST_QUOTA_LOG_MS, nowMs)
        val detail = err?.message ?: err?.javaClass?.simpleName ?: "dataSync FGS limit reached"
        AppLogcatManager.recordWarn(
          "EnvMonitorSvc",
          "dataSync foreground disallowed at $source ($detail); running non-foreground coroutine/WorkManager telemetry for 15m.",
        )
      }
      prefs.apply()

      startFallbackCollector(app, triggerImmediatePoll = triggerImmediatePoll)
      runCatching {
        HabitatWatchdogWorker.schedulePeriodic(app)
        HabitatWatchdogWorker.scheduleQuotaRecoveryRetry(app)
        if (triggerImmediatePoll) {
          HabitatWatchdogWorker.triggerImmediate(app)
        }
      }
    }

    private fun startFallbackCollector(context: Context, triggerImmediatePoll: Boolean) {
      val app = context.applicationContext
      synchronized(fallbackLock) {
        var collector = fallbackCollector
        if (collector == null) {
          val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
          val sysfsReader = RootSysfsReader(app)
          val coordinator = PetCoordinator.getInstance(app)
          val created =
            EnvironmentCollector(
              context = app,
              sysfsReader = sysfsReader,
              scope = scope,
              onSignificantSnapshot = { snapshot ->
                val updated = coordinator.onEnvironmentSnapshot(snapshot)
                fallbackCollector?.updatePreviousMood(updated.currentAction)
              },
            )
          fallbackScope = scope
          fallbackCollector = created
          runCatching { created.start() }
          collector = created
        }
        if (triggerImmediatePoll) {
          runCatching { collector.sampleNow(forceCommit = true) }
        }
        _isRunning.value = true
      }
    }

    private fun stopFallbackCollector() {
      synchronized(fallbackLock) {
        runCatching { fallbackCollector?.stop() }
        fallbackCollector = null
        runCatching { fallbackScope?.cancel() }
        fallbackScope = null
      }
    }
  }
}
