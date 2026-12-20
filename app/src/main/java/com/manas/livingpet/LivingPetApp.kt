/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Application Entry: LivingPetApp
 */
package com.manas.livingpet

import android.app.Application
import androidx.work.Configuration
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.memory.SleepConsolidationWorker
import com.manas.livingpet.security.AlwaysPossibleIdentity
import com.manas.livingpet.security.IntegritySelfCheck
import com.manas.livingpet.sensors.HabitatWatchdogWorker

class LivingPetApp : Application(), Configuration.Provider {

  val brandOwner: String = AlwaysPossibleIdentity.BRAND_OWNER
  val poweredBy: String = AlwaysPossibleIdentity.POWERED_BY

  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder().build()

  override fun onCreate() {
    super.onCreate()
    AppLogcatManager.getInstance(this)
    PetCoordinator.getInstance(this)
    runCatching {
      IntegritySelfCheck.run(this)
      HabitatWatchdogWorker.schedulePeriodic(this)
      SleepConsolidationWorker.schedule(this)
    }.onFailure { err ->
      AppLogcatManager.recordError("LivingPetApp", "Startup worker/integrity initialization error", err)
    }
  }
}
