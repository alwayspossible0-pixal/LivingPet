/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Core / Validated Boot & Package Replacement Receiver
 */
package com.manas.livingpet.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.memory.SleepConsolidationWorker
import com.manas.livingpet.security.SecuritySanitizer
import com.manas.livingpet.sensors.BootDeferredSyncWorker
import com.manas.livingpet.sensors.HabitatWatchdogWorker

class BootReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    if (!SecuritySanitizer.isTrustedBroadcastAction(intent, TRUSTED_BOOT_ACTIONS)) return
    val action = intent.action ?: return
    val app = context.applicationContext
    if (action == Intent.ACTION_LOCKED_BOOT_COMPLETED || !isUserUnlocked(app)) {
      return
    }

    DeviceHealthGuard.markBootEvent(app, DeviceHealthGuard.DEFAULT_BOOT_GRACE_MS)

    runCatching { HabitatWatchdogWorker.schedulePeriodic(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootReceiver", "Watchdog periodic schedule skipped: ${err.message}")
      }

    runCatching { SleepConsolidationWorker.schedule(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootReceiver", "Sleep worker schedule skipped: ${err.message}")
      }

    runCatching { BootDeferredSyncWorker.schedulePostBoot(app, DeviceHealthGuard.BOOT_SYNC_DELAY_SECONDS) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootReceiver", "Deferred boot sync enqueue skipped: ${err.message}")
      }
  }

  private fun isUserUnlocked(context: Context): Boolean {
    return runCatching {
      val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
      um?.isUserUnlocked ?: true
    }.getOrDefault(true)
  }

  private companion object {
    val TRUSTED_BOOT_ACTIONS =
      setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_LOCKED_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
      )
  }
}
