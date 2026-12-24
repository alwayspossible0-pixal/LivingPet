// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.sensors

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.Calendar
import java.util.concurrent.TimeUnit
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.core.DeviceHealthGuard
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.HomeostasisEngine
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.widget.WidgetSyncHelper

class HabitatWatchdogWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    return try {
      val context = applicationContext
      if (EnvironmentMonitorService.isUserPaused(context)) {
        return Result.success()
      }
      if (DeviceHealthGuard.isWithinBootGracePeriod(context) || DeviceHealthGuard.isLowMemoryOrHighThermal(context)) {
        return Result.success()
      }
      val engine = HomeostasisEngine.getInstance(context)
      val sysfsReader = RootSysfsReader(context)
      val telemetry = sysfsReader.readTelemetry()
      val stickyReading = BatteryTelemetryReader.readSticky(context)
      val batPct = stickyReading?.batteryPct ?: 80
      val isCharging = stickyReading?.isCharging ?: telemetry.isCharging
      val watts = if (isCharging) telemetry.chargeWatts else 0f
      val tempC = stickyReading?.tempC ?: telemetry.tempC

      val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
      val prev = engine.lastSnapshot.value

      val snapshot =
        EnvironmentSnapshot(
          hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
          lux = prev?.lux ?: 80f,
          bat = batPct,
          chg = isCharging,
          chargeWatts = watts,
          tempC = tempC,
          scrMin = if (pm.isInteractive) (prev?.scrMin ?: 1) else 0,
          appCat = prev?.appCat ?: "SYSTEM",
          steps1h = prev?.steps1h ?: 0,
          idleMin = if (pm.isInteractive) 0 else ((prev?.idleMin ?: 0) + 15),
          prevMood = engine.state.value.currentAction.name,
        )

      PetCoordinator.getInstance(context).onEnvironmentSnapshot(snapshot)
      if (pm.isInteractive) {
        WidgetSyncHelper.selfHealStalledWidgets(context, "WORKMANAGER_WATCHDOG")
      }
      EnvironmentMonitorService.retryForegroundPromotion(context)
      Result.success()
    } catch (err: Throwable) {
      AppLogcatManager.recordWarn("HabitatWatchdog", "Watchdog pass failed cleanly: ${err.message}")
      Result.retry()
    }
  }

  companion object {
    private const val PERIODIC_WORK_NAME = "living_pet_habitat_watchdog"
    private const val QUOTA_RETRY_WORK_NAME = "living_pet_fgs_quota_retry"

    fun schedulePeriodic(context: Context) {
      val request =
        PeriodicWorkRequestBuilder<HabitatWatchdogWorker>(15, TimeUnit.MINUTES)
          .build()
      WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
        PERIODIC_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
      )
    }

    fun scheduleQuotaRecoveryRetry(context: Context) {
      val request =
        OneTimeWorkRequestBuilder<HabitatWatchdogWorker>()
          .setInitialDelay(15, TimeUnit.MINUTES)
          .build()
      WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
        QUOTA_RETRY_WORK_NAME,
        ExistingWorkPolicy.KEEP,
        request,
      )
    }

    fun triggerImmediate(context: Context) {
      val request = OneTimeWorkRequestBuilder<HabitatWatchdogWorker>().build()
      WorkManager.getInstance(context.applicationContext).enqueue(request)
    }
  }
}
