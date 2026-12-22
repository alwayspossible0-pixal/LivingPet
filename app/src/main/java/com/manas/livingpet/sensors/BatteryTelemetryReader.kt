/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Sensors / Strict Live Sticky Battery Truth Source & Ecosystem Reconciler
 */
package com.manas.livingpet.sensors

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.util.Locale
import kotlin.math.abs
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.GlobalPetSyncState
import com.manas.livingpet.core.HomeostasisEngine
import com.manas.livingpet.core.PetAction

data class LiveBatteryReading(
  val batteryPct: Int,
  val plugged: Int,
  val status: Int,
  val isCharging: Boolean,
  val tempC: Float,
  val voltageMv: Int,
  val chargeWatts: Float,
)

/**
 * Single live truth source for battery/charger state across Living Pet.
 * Strictly requires BOTH `plugged != 0` AND (`BATTERY_STATUS_CHARGING` || `BATTERY_STATUS_FULL`)
 * so unplugging immediately forces `isCharging = false`, `chargeWatts = 0f`, and clears any stale `EAT`
 * telemetry mood.
 */
object BatteryTelemetryReader {

  fun isChargingStrictly(intent: Intent?, forceUnplugged: Boolean = false): Boolean {
    if (forceUnplugged || intent == null) return false
    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
    if (plugged == 0) return false
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    return status == BatteryManager.BATTERY_STATUS_CHARGING ||
      status == BatteryManager.BATTERY_STATUS_FULL
  }

  fun readSticky(
    context: Context,
    batteryIntent: Intent? = null,
    forceUnplugged: Boolean = false,
    cachedSysfsWatts: Float = 0f,
  ): LiveBatteryReading? {
    val appContext = context.applicationContext
    val intent =
      batteryIntent
        ?: runCatching {
          appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

    if (intent == null) {
      if (!forceUnplugged) return null
      val busState = GlobalPetStateBus.getInstance(appContext).state.value
      return LiveBatteryReading(
        batteryPct = busState.batteryPct,
        plugged = 0,
        status = BatteryManager.BATTERY_STATUS_DISCHARGING,
        isCharging = false,
        tempC = busState.tempC,
        voltageMv = 0,
        chargeWatts = 0f,
      )
    }

    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    val existingPct = GlobalPetStateBus.getInstance(appContext).state.value.batteryPct
    val batteryPct =
      if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100)
      else existingPct

    val plugged = if (forceUnplugged) 0 else intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
    val status =
      if (forceUnplugged) BatteryManager.BATTERY_STATUS_DISCHARGING
      else intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val isCharging =
      !forceUnplugged &&
        (plugged != 0) &&
        (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)

    val rawTenthsTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
    val tempC =
      if (rawTenthsTemp != Int.MIN_VALUE && rawTenthsTemp > 0) {
        (rawTenthsTemp / 10f).coerceIn(5f, 85f)
      } else {
        GlobalPetStateBus.getInstance(appContext).state.value.tempC
      }

    val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0).coerceAtLeast(0)
    val chargeWatts =
      if (!isCharging) {
        0f
      } else {
        computeChargeWatts(appContext, voltageMv, cachedSysfsWatts)
      }

    return LiveBatteryReading(
      batteryPct = batteryPct,
      plugged = plugged,
      status = status,
      isCharging = isCharging,
      tempC = tempC,
      voltageMv = voltageMv,
      chargeWatts = chargeWatts,
    )
  }

  /**
   * Reconciles BOTH [HomeostasisEngine] and [GlobalPetStateBus] from the live sticky battery intent
   * BEFORE widget rendering or after power connect/disconnect/screen-on broadcasts.
   */
  fun reconcileEcosystemFromStickyBattery(
    context: Context,
    batteryIntent: Intent? = null,
    forceUnplugged: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
  ): LiveBatteryReading? {
    val appContext = context.applicationContext
    val homeostasis = HomeostasisEngine.getInstance(appContext)
    val prevWatts = homeostasis.lastSnapshot.value?.chargeWatts ?: 0f
    val reading =
      readSticky(
        context = appContext,
        batteryIntent = batteryIntent,
        forceUnplugged = forceUnplugged,
        cachedSysfsWatts = prevWatts,
      ) ?: return null

    val bus = GlobalPetStateBus.getInstance(appContext)
    val prevBus = bus.state.value
    val wasCharging = prevBus.isCharging || (homeostasis.lastSnapshot.value?.chg == true)

    val reconciledState =
      homeostasis.reconcileLiveBattery(
        batteryPct = reading.batteryPct,
        isCharging = reading.isCharging,
        chargeWatts = reading.chargeWatts,
        tempC = reading.tempC,
        nowMs = nowMs,
      )

    val currentTelemetryAction =
      GlobalPetSyncState.mapEmotionNameToAction(prevBus.telemetryEmotion, PetAction.IDLE)

    val nextAction: PetAction
    val nextStatusLine: String

    if (!reading.isCharging) {
      nextAction =
        when {
          reading.tempC > 42.0f -> PetAction.PANT
          reading.batteryPct <= 15 -> PetAction.SLEEP
          wasCharging || currentTelemetryAction == PetAction.EAT -> reconciledState.currentAction
          else -> reconciledState.currentAction
        }
      nextStatusLine =
        if (wasCharging || currentTelemetryAction == PetAction.EAT) {
          String.format(Locale.US, "ON BATTERY • %.1f°C", reading.tempC)
        } else {
          reconciledState.statusLine
        }
      homeostasis.restoreTelemetryState(
        telemetryAction = nextAction,
        telemetryStatusLine = nextStatusLine,
        nowMs = nowMs,
      )
    } else {
      nextAction =
        if (reading.tempC >= 43.0f) PetAction.PANT else PetAction.EAT
      nextStatusLine =
        if (nextAction == PetAction.PANT) {
          String.format(Locale.US, "Battery hot at %.1f°C. Venting heat.", reading.tempC)
        } else {
          String.format(Locale.US, "Charging at %.1fW · %d%% battery.", reading.chargeWatts, reading.batteryPct)
        }
      homeostasis.restoreTelemetryState(
        telemetryAction = nextAction,
        telemetryStatusLine = nextStatusLine,
        nowMs = nowMs,
      )
    }

    // Also clear lingering charging EAT/FEED reaction if power was unplugged
    if (!reading.isCharging && prevBus.activeReactionEmotion == PetAction.EAT.name) {
      bus.forceClearReaction(nowMs)
    }

    bus.updateTelemetry(
      telemetryEmotion = nextAction.name,
      batteryPct = reading.batteryPct,
      tempC = reading.tempC,
      isCharging = reading.isCharging,
      chargeWatts = if (reading.isCharging) reading.chargeWatts else 0f,
      statusLine = nextStatusLine,
      nowMs = nowMs,
    )

    maybeEmitSubtleMicroReaction(
      bus = bus,
      prevBus = prevBus,
      wasCharging = wasCharging,
      reading = reading,
      nowMs = nowMs,
    )

    return reading
  }

  private fun maybeEmitSubtleMicroReaction(
    bus: GlobalPetStateBus,
    prevBus: GlobalPetSyncState,
    wasCharging: Boolean,
    reading: LiveBatteryReading,
    nowMs: Long,
  ) {
    if (prevBus.lastUpdatedMs <= 0L) return
    when {
      !wasCharging && reading.isCharging -> {
        bus.triggerMicroReactionIfAllowed(
          cooldownKey = "power_plug",
          reactionEmotion = "PLAYFUL",
          effect = com.manas.livingpet.brain.PetReactionEffect.FEED,
          statusLine = "Power cable linked! Sipping charge smoothly.",
          nowMs = nowMs,
        )
      }
      wasCharging && !reading.isCharging -> {
        bus.triggerMicroReactionIfAllowed(
          cooldownKey = "power_unplug",
          reactionEmotion = "CURIOUS",
          effect = com.manas.livingpet.brain.PetReactionEffect.NONE,
          statusLine = "Unplugged! Cruising cleanly on battery.",
          nowMs = nowMs,
        )
      }
      !reading.isCharging && prevBus.batteryPct > 20 && reading.batteryPct <= 20 -> {
        bus.triggerMicroReactionIfAllowed(
          cooldownKey = "battery_low_20",
          reactionEmotion = "SLEEP",
          effect = com.manas.livingpet.brain.PetReactionEffect.NONE,
          statusLine = "Battery at ${reading.batteryPct}%. Switching to cozy power-save.",
          nowMs = nowMs,
        )
      }
    }
  }

  private fun computeChargeWatts(
    context: Context,
    voltageMv: Int,
    cachedSysfsWatts: Float,
  ): Float {
    val bm = runCatching { context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager }.getOrNull()
    val rawCurrent =
      runCatching { bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrNull()
        ?: 0L
    val validCurrent =
      if (rawCurrent == Long.MIN_VALUE || rawCurrent == Long.MAX_VALUE) 0L else rawCurrent
    val microAmps =
      when {
        abs(validCurrent) == 0L -> 0L
        abs(validCurrent) < 25_000L -> validCurrent * 1_000L
        else -> validCurrent
      }
    val amps = abs(microAmps) / 1_000_000.0
    val volts = (if (voltageMv > 0) voltageMv else 4_100) / 1_000.0
    val computed = (amps * volts).toFloat().coerceIn(0f, 150f)
    return if (computed > 0.1f) computed else cachedSysfsWatts.coerceIn(0f, 150f)
  }
}
