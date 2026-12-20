// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.sensors

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import com.manas.livingpet.core.SysfsTelemetry
import com.manas.livingpet.core.TelemetrySourceMode

class RootSysfsReader(private val context: Context) {

  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val batteryManager =
    appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

  private val _rootModeEnabled =
    MutableStateFlow(prefs.getBoolean(KEY_ROOT_ENABLED, false))
  val rootModeEnabled: StateFlow<Boolean> = _rootModeEnabled.asStateFlow()

  private val _lastTelemetry = MutableStateFlow(SysfsTelemetry())
  val lastTelemetry: StateFlow<SysfsTelemetry> = _lastTelemetry.asStateFlow()

  fun setRootModeEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_ROOT_ENABLED, enabled).apply()
    _rootModeEnabled.value = enabled
  }

  suspend fun readTelemetry(): SysfsTelemetry =
    withContext(Dispatchers.IO) {
      val stickyBattery =
        runCatching {
          appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
      val isCharging = isChargingFromIntent(stickyBattery)

      if (_rootModeEnabled.value) {
        val rootReading = tryReadSysfsViaSu(isCharging)
        if (rootReading != null) {
          _lastTelemetry.value = rootReading
          return@withContext rootReading
        }
      }

      val fallback = readBatteryManagerFallback(stickyBattery, isCharging)
      _lastTelemetry.value = fallback
      fallback
    }

  private fun tryReadSysfsViaSu(isCharging: Boolean): SysfsTelemetry? {
    var process: Process? = null
    return try {
      val cmd =
        "cat $SYSFS_CURRENT_NOW 2>/dev/null || echo NA; echo '---'; " +
          "cat $SYSFS_VOLTAGE_NOW 2>/dev/null || echo NA; echo '---'; " +
          "cat $SYSFS_BATTERY_TEMP 2>/dev/null || echo NA; echo '---'; " +
          "cat $SYSFS_BATTERY_STATUS 2>/dev/null || echo NA"

      process = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
      val finished = process.waitFor(SU_TIMEOUT_MS, TimeUnit.MILLISECONDS)
      if (!finished) {
        process.destroyForcibly()
        return null
      }
      if (process.exitValue() != 0) {
        return null
      }

      val output =
        BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
          reader.readText()
        }
      val parts = output.split("---").map { it.trim() }
      if (parts.size < 4) return null

      val rawCurrent = parts[0].lineSequence().firstOrNull()?.trim()?.toLongOrNull() ?: return null
      val rawVoltage = parts[1].lineSequence().firstOrNull()?.trim()?.toLongOrNull() ?: return null
      val rawTemp = parts[2].lineSequence().firstOrNull()?.trim()?.toLongOrNull()
      val sysfsStatus = parts[3].lineSequence().firstOrNull()?.trim().orEmpty()

      val effectiveCharging = isCharging

      val currentMicroAmps = normalizeToMicroAmps(rawCurrent)
      val voltageMicroVolts = normalizeToMicroVolts(rawVoltage)
      val amps = abs(currentMicroAmps) / 1_000_000.0
      val volts = voltageMicroVolts / 1_000_000.0
      val watts =
        if (effectiveCharging) {
          (amps * volts).toFloat().coerceIn(0f, 150f)
        } else {
          0f
        }

      val tempC =
        rawTemp?.let { normalizeBatteryTempCelsius(it) } ?: readBatteryIntentTempC()

      SysfsTelemetry(
        currentMicroAmps = currentMicroAmps,
        voltageMicroVolts = voltageMicroVolts,
        chargeWatts = watts,
        tempC = tempC,
        isCharging = effectiveCharging,
        sourceMode = TelemetrySourceMode.ROOT_SYSFS,
        rootVerified = true,
        sysfsPathUsed = "battery/temp + current_now",
      )
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { process?.destroy() }
    }
  }

  private fun readBatteryManagerFallback(
    stickyBattery: Intent?,
    isCharging: Boolean,
  ): SysfsTelemetry {
    val rawCurrent =
      runCatching {
        batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
      }.getOrDefault(0L)
    val validCurrent =
      if (rawCurrent == Long.MIN_VALUE || rawCurrent == Long.MAX_VALUE) 0L else rawCurrent
    val currentMicroAmps = normalizeToMicroAmps(validCurrent)

    val voltageMv = stickyBattery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
    val voltageMicroVolts = if (voltageMv > 0) voltageMv.toLong() * 1_000L else 0L

    val amps = abs(currentMicroAmps) / 1_000_000.0
    val volts = voltageMicroVolts / 1_000_000.0
    val watts =
      if (isCharging && amps > 0.0 && volts > 0.0) {
        (amps * volts).toFloat().coerceIn(0f, 150f)
      } else {
        0f
      }

    val tempC = readBatteryIntentTempC(stickyBattery)

    return SysfsTelemetry(
      currentMicroAmps = currentMicroAmps,
      voltageMicroVolts = voltageMicroVolts,
      chargeWatts = watts,
      tempC = tempC,
      isCharging = isCharging,
      sourceMode = TelemetrySourceMode.BATTERY_MANAGER_FALLBACK,
      rootVerified = false,
      sysfsPathUsed = "Android BatteryManager",
    )
  }

  private fun readBatteryIntentTempC(existingIntent: Intent? = null): Float {
    val intent =
      existingIntent
        ?: runCatching {
          appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
    val tenthsC = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 310) ?: 310
    return (tenthsC / 10f).coerceIn(5f, 85f)
  }

  private fun normalizeToMicroAmps(raw: Long): Long {
    val mag = abs(raw)
    return when {
      mag == 0L -> 0L
      mag < 25_000L -> raw * 1_000L // value reported in mA
      else -> raw // value already in µA
    }
  }

  private fun normalizeToMicroVolts(raw: Long): Long {
    return when {
      raw <= 0L -> 0L
      raw < 20_000L -> raw * 1_000L // value reported in mV
      else -> raw // value already in µV
    }
  }

  private fun normalizeBatteryTempCelsius(raw: Long): Float {
    return when {
      raw > 1_000L -> (raw / 1_000f).coerceIn(5f, 85f)
      raw > 100L -> (raw / 10f).coerceIn(5f, 85f)
      else -> raw.toFloat().coerceIn(5f, 85f)
    }
  }

  companion object {
    private const val PREFS_NAME = "living_pet_sysfs_prefs"
    private const val KEY_ROOT_ENABLED = "root_sysfs_enabled"
    private const val SU_TIMEOUT_MS = 1_400L

    const val SYSFS_CURRENT_NOW = "/sys/class/power_supply/battery/current_now"
    const val SYSFS_VOLTAGE_NOW = "/sys/class/power_supply/battery/voltage_now"
    const val SYSFS_BATTERY_TEMP = "/sys/class/power_supply/battery/temp"
    const val SYSFS_BATTERY_STATUS = "/sys/class/power_supply/battery/status"

    fun isChargingFromIntent(intent: Intent?): Boolean {
      return BatteryTelemetryReader.isChargingStrictly(intent)
    }
  }
}
