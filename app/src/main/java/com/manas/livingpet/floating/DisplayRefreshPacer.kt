/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / 120 FPS Display Refresh Pacer & Thermal Safety Guard
 */
package com.manas.livingpet.floating

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.view.Display
import kotlin.math.roundToInt

data class PacedFpsDecision(
  val displayMaxHz: Int,
  val userCap: FloatingFpsCap,
  val targetFps: Int,
  val frameIntervalNs: Long,
  val isPaused: Boolean,
  val throttleReason: String,
  val badgeLabel: String,
)

/**
 * Computes safe frame-pacing budgets up to 120 Hz on supported displays using [DisplayManager],
 * stepping down automatically (120 -> 60 -> 30 -> 0 FPS) on thermal throttling, power-save mode,
 * low battery, or paused/screen-off states.
 */
object DisplayRefreshPacer {

  fun queryDisplayMaxRefreshHz(context: Context): Int {
    return runCatching {
      val dm = context.applicationContext.getSystemService(DisplayManager::class.java)
      val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return 60
      val modeMax = display.supportedModes.maxOfOrNull { it.refreshRate.roundToInt() } ?: 60
      val currentHz = display.refreshRate.roundToInt()
      maxOf(modeMax, currentHz).coerceIn(60, 144)
    }.getOrDefault(60)
  }

  fun queryThermalStatus(context: Context): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      runCatching {
        val pm = context.applicationContext.getSystemService(PowerManager::class.java)
        pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
      }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
    } else {
      PowerManager.THERMAL_STATUS_NONE
    }
  }

  fun isPowerSaveEnabled(context: Context): Boolean {
    return runCatching {
      val pm = context.applicationContext.getSystemService(PowerManager::class.java)
      pm?.isPowerSaveMode ?: false
    }.getOrDefault(false)
  }

  fun computeTargetFps(
    context: Context,
    userCap: FloatingFpsCap,
    tempC: Float,
    batteryPct: Int,
    isCharging: Boolean,
    isScreenOn: Boolean,
    isPaused: Boolean,
    displayMaxOverrideHz: Int? = null,
    thermalStatusOverride: Int? = null,
    powerSaveOverride: Boolean? = null,
  ): PacedFpsDecision {
    val displayMax = (displayMaxOverrideHz ?: queryDisplayMaxRefreshHz(context)).coerceIn(60, 144)
    if (!isScreenOn || isPaused) {
      return PacedFpsDecision(
        displayMaxHz = displayMax,
        userCap = userCap,
        targetFps = 0,
        frameIntervalNs = 0L,
        isPaused = true,
        throttleReason = if (!isScreenOn) "Screen off" else "Paused",
        badgeLabel = "PAUSED · 0 FPS",
      )
    }

    val thermalStatus = thermalStatusOverride ?: queryThermalStatus(context)
    val powerSave = powerSaveOverride ?: isPowerSaveEnabled(context)
    val userMax = minOf(userCap.targetHz, displayMax)

    val (throttledFps, reason) =
      when {
        thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE || tempC >= 43.0f ->
          30 to "Thermal guard (${String.format(java.util.Locale.US, "%.1f°C", tempC)})"
        powerSave ->
          30 to "Battery Saver active"
        !isCharging && batteryPct in 1..15 ->
          30 to "Critical battery ($batteryPct%)"
        thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE || tempC >= 39.5f ->
          60 to "Warm thermal step-down"
        !isCharging && batteryPct in 16..25 ->
          60 to "Low battery save ($batteryPct%)"
        else ->
          userMax to
            if (userMax >= 120) "120Hz ProMotion/LTPO ready"
            else "${userMax}Hz capped"
      }

    val finalFps = minOf(userMax, throttledFps).coerceIn(30, 120)
    val intervalNs = 1_000_000_000L / finalFps.toLong()
    val badge =
      if (finalFps < userMax) "$finalFps FPS (Safe Fallback)"
      else "$finalFps FPS"

    return PacedFpsDecision(
      displayMaxHz = displayMax,
      userCap = userCap,
      targetFps = finalFps,
      frameIntervalNs = intervalNs,
      isPaused = false,
      throttleReason = reason,
      badgeLabel = badge,
    )
  }
}
