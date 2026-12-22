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
import com.manas.livingpet.overlay.FloatingCharacterService
import com.manas.livingpet.security.SecuritySanitizer
import com.manas.livingpet.sensors.EnvironmentMonitorService
import com.manas.livingpet.sensors.HabitatWatchdogWorker
import com.manas.livingpet.widget.WidgetSyncHelper

class BootReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    if (!SecuritySanitizer.isTrustedBroadcastAction(intent, TRUSTED_BOOT_ACTIONS)) return
    val action = intent.action ?: return
    val app = context.applicationContext
    if (action == Intent.ACTION_LOCKED_BOOT_COMPLETED || !isUserUnlocked(app)) {
      return
    }

    runCatching { FloatingCharacterService.startIfEnabledOnBoot(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootReceiver", "Floating overlay boot start skipped: ${err.message}")
      }

    runCatching { HabitatWatchdogWorker.schedulePeriodic(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootReceiver", "Watchdog periodic schedule skipped: ${err.message}")
      }

    runCatching { SleepConsolidationWorker.schedule(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootReceiver", "Sleep worker schedule skipped: ${err.message}")
      }

    runCatching { EnvironmentMonitorService.start(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootReceiver", "Monitor service boot start degraded: ${err.message}")
        runCatching { HabitatWatchdogWorker.triggerImmediate(app) }
      }

    runCatching { WidgetSyncHelper.updateAllWidgets(app) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("BootReceiver", "Boot widget refresh skipped: ${err.message}")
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
