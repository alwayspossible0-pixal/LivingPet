/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Core / Validated Boot & Package Replacement Receiver
 */
package com.manas.livingpet.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
    FloatingCharacterService.startIfEnabledOnBoot(context)
    if (action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
      HabitatWatchdogWorker.schedulePeriodic(context)
      SleepConsolidationWorker.schedule(context)
      runCatching {
        EnvironmentMonitorService.start(context)
      }.onFailure {
        HabitatWatchdogWorker.triggerImmediate(context)
      }
      WidgetSyncHelper.updateAllWidgets(context)
    }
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
