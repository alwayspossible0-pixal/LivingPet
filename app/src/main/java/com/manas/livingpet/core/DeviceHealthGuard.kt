/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Core / Boot Grace Window, Memory & Thermal Health Guard
 */
package com.manas.livingpet.core

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock

/**
 * Lightweight device health & startup grace guard used to prevent launcher/daemon contention
 * during the post-boot window and pause heavy background work under low-memory or severe thermal load.
 */
object DeviceHealthGuard {

  const val DEFAULT_BOOT_GRACE_MS = 45_000L
  const val WIDGET_WARMUP_DELAY_SECONDS = 35L
  const val BOOT_SYNC_DELAY_SECONDS = 45L
  private const val LOW_MEM_THRESHOLD_BYTES = 128L * 1024L * 1024L
  private const val PREFS_NAME = "living_pet_prefs"
  private const val KEY_BOOT_GRACE_UNTIL_WALL_MS = "boot_grace_until_wall_ms"

  @Volatile private var bootGraceUntilElapsedMs: Long = 0L

  fun markBootEvent(
    context: Context,
    graceMs: Long = DEFAULT_BOOT_GRACE_MS,
    nowWallMs: Long = System.currentTimeMillis(),
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
  ) {
    val safeGrace = graceMs.coerceIn(5_000L, 120_000L)
    bootGraceUntilElapsedMs = nowElapsedMs + safeGrace
    runCatching {
      context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putLong(KEY_BOOT_GRACE_UNTIL_WALL_MS, nowWallMs + safeGrace)
        .apply()
    }
  }

  fun clearBootGracePeriod(context: Context? = null) {
    bootGraceUntilElapsedMs = 0L
    runCatching {
      context?.applicationContext
        ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ?.edit()
        ?.remove(KEY_BOOT_GRACE_UNTIL_WALL_MS)
        ?.commit()
    }
  }

  fun isWithinBootGracePeriod(
    context: Context,
    nowWallMs: Long = System.currentTimeMillis(),
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
  ): Boolean {
    if (bootGraceUntilElapsedMs > 0L && nowElapsedMs < bootGraceUntilElapsedMs) {
      return true
    }
    val persistedUntil =
      runCatching {
        context.applicationContext
          .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
          .getLong(KEY_BOOT_GRACE_UNTIL_WALL_MS, 0L)
      }.getOrDefault(0L)
    return persistedUntil > nowWallMs && (persistedUntil - nowWallMs) <= 120_000L
  }

  fun isLowMemory(context: Context): Boolean {
    return runCatching {
      val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        ?: return@runCatching false
      val info = ActivityManager.MemoryInfo()
      am.getMemoryInfo(info)
      info.lowMemory || (info.totalMem > 0L && info.availMem in 1L until LOW_MEM_THRESHOLD_BYTES)
    }.getOrDefault(false)
  }

  fun isHighThermal(context: Context): Boolean {
    return runCatching {
      val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        ?: return@runCatching false
      pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
    }.getOrDefault(false)
  }

  fun isLowMemoryOrHighThermal(context: Context): Boolean =
    isLowMemory(context) || isHighThermal(context)
}
