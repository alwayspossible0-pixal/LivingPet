/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Sensors / Deferred Post-Boot & Widget Warmup Worker
 */
package com.manas.livingpet.sensors

import android.content.Context
import android.os.UserManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import com.manas.livingpet.core.DeviceHealthGuard
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.memory.SleepConsolidationWorker
import com.manas.livingpet.overlay.FloatingCharacterService
import com.manas.livingpet.widget.WidgetInstanceStore
import com.manas.livingpet.widget.WidgetSyncHelper

/**
 * Defers heavy monitor/overlay/widget warmup out of `BOOT_COMPLETED` and
 * `AppWidgetProvider.onEnabled` with a 35–45s startup grace delay so launcher and system processes
 * settle cleanly after device reboot.
 */
class BootDeferredSyncWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val app = applicationContext
    if (!isUserUnlocked(app)) {
      return Result.success()
    }

    runCatching { HabitatWatchdogWorker.schedulePeriodic(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootDeferredSync", "Periodic watchdog schedule skipped: ${err.message}")
      }

    runCatching { SleepConsolidationWorker.schedule(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootDeferredSync", "Sleep worker schedule skipped: ${err.message}")
      }

    runCatching { WidgetInstanceStore.getInstance(app).syncWithAppWidgetManager(app) }

    if (DeviceHealthGuard.isLowMemoryOrHighThermal(app)) {
      AppLogcatManager.recordWarn(
        "BootDeferredSync",
        "Skipping deferred warmup under low memory or severe thermal load.",
      )
      return Result.success()
    }

    if (!EnvironmentMonitorService.isUserPaused(app)) {
      runCatching { EnvironmentMonitorService.start(app, userInitiated = false) }
        .onFailure { err ->
          AppLogcatManager.recordWarn("BootDeferredSync", "Deferred monitor start degraded: ${err.message}")
        }
    }

    runCatching { FloatingCharacterService.startIfEnabledOnBoot(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootDeferredSync", "Deferred overlay start skipped: ${err.message}")
      }

    runCatching { WidgetSyncHelper.syncEntireEcosystem(app, forceMorph = false, immediate = false) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootDeferredSync", "Deferred widget sync skipped: ${err.message}")
      }

    return Result.success()
  }

  private fun isUserUnlocked(context: Context): Boolean {
    return runCatching {
      val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
      um?.isUserUnlocked ?: true
    }.getOrDefault(true)
  }

  companion object {
    const val UNIQUE_POST_BOOT_WORK = "living_pet_post_boot_deferred_sync"
    const val UNIQUE_WIDGET_WARMUP_WORK = "living_pet_widget_deferred_warmup"

    fun schedulePostBoot(
      context: Context,
      delaySeconds: Long = DeviceHealthGuard.BOOT_SYNC_DELAY_SECONDS,
    ) {
      val request =
        OneTimeWorkRequestBuilder<BootDeferredSyncWorker>()
          .setInitialDelay(delaySeconds.coerceIn(30L, 60L), TimeUnit.SECONDS)
          .build()
      WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
        UNIQUE_POST_BOOT_WORK,
        ExistingWorkPolicy.REPLACE,
        request,
      )
    }

    fun scheduleWidgetWarmup(
      context: Context,
      delaySeconds: Long = DeviceHealthGuard.WIDGET_WARMUP_DELAY_SECONDS,
    ) {
      val request =
        OneTimeWorkRequestBuilder<BootDeferredSyncWorker>()
          .setInitialDelay(delaySeconds.coerceIn(30L, 60L), TimeUnit.SECONDS)
          .build()
      WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
        UNIQUE_WIDGET_WARMUP_WORK,
        ExistingWorkPolicy.KEEP,
        request,
      )
    }
  }
}
