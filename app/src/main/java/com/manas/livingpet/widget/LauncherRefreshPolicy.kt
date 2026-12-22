/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Widget / OEM Launcher Adaptive Refresh Policy (OxygenOS / HyperOS / OneUI)
 */
package com.manas.livingpet.widget

import android.os.Build
import java.util.Locale

enum class OemLauncherFamily(
  val displayName: String,
  val baseBackgroundMinIntervalMs: Long,
  val flipIntervalMs: Long,
  val prefersStaggeredPush: Boolean,
) {
  OXYGEN_OS(
    displayName = "OxygenOS / ColorOS",
    baseBackgroundMinIntervalMs = 2_400L,
    flipIntervalMs = 240L,
    prefersStaggeredPush = true,
  ),
  HYPER_OS(
    displayName = "HyperOS / MIUI",
    baseBackgroundMinIntervalMs = 3_200L,
    flipIntervalMs = 260L,
    prefersStaggeredPush = true,
  ),
  ONE_UI(
    displayName = "Samsung OneUI",
    baseBackgroundMinIntervalMs = 1_800L,
    flipIntervalMs = 220L,
    prefersStaggeredPush = false,
  ),
  STANDARD_ANDROID(
    displayName = "Standard Android",
    baseBackgroundMinIntervalMs = 900L,
    flipIntervalMs = 220L,
    prefersStaggeredPush = false,
  ),
}

data class LauncherThrottleDecision(
  val family: OemLauncherFamily,
  val effectiveMinIntervalMs: Long,
  val flipIntervalMs: Long,
  val shouldSkipBackgroundPush: Boolean,
  val reason: String,
)

/**
 * Adaptive refresh throttling policy tailored for OxygenOS, HyperOS, OneUI, and stock launchers.
 * Prevents background RemoteViews binder saturation and OEM battery-killer strikes without
 * blocking explicit user taps or unlock/power self-healing events.
 */
object LauncherRefreshPolicy {

  fun detectOemFamily(
    manufacturer: String = Build.MANUFACTURER.orEmpty(),
    brand: String = Build.BRAND.orEmpty(),
    display: String = Build.DISPLAY.orEmpty(),
    miuiVersion: String = readSystemProp("ro.miui.ui.version.name"),
    oplusVersion: String = readSystemProp("ro.build.version.oplusrom"),
  ): OemLauncherFamily {
    val combined =
      "$manufacturer $brand $display".lowercase(Locale.US)
    return when {
      miuiVersion.isNotBlank() ||
        "xiaomi" in combined ||
        "redmi" in combined ||
        "poco" in combined ||
        "hyperos" in combined ||
        "miui" in combined -> OemLauncherFamily.HYPER_OS

      oplusVersion.isNotBlank() ||
        "oneplus" in combined ||
        "oppo" in combined ||
        "realme" in combined ||
        "oxygen" in combined ||
        "coloros" in combined -> OemLauncherFamily.OXYGEN_OS

      "samsung" in combined || "oneui" in combined -> OemLauncherFamily.ONE_UI

      else -> OemLauncherFamily.STANDARD_ANDROID
    }
  }

  fun evaluateBackgroundRefresh(
    elapsedSinceLastPushMs: Long,
    isScreenInteractive: Boolean,
    isQuietHoursActive: Boolean,
    placedWidgetCount: Int,
    family: OemLauncherFamily = detectOemFamily(),
  ): LauncherThrottleDecision {
    val countScale =
      when {
        placedWidgetCount >= 4 -> 1.5f
        placedWidgetCount >= 2 -> 1.2f
        else -> 1.0f
      }
    val quietMultiplier = if (isQuietHoursActive) 2.5f else 1.0f
    val screenMultiplier = if (isScreenInteractive) 1.0f else 12.0f
    val effectiveInterval =
      (family.baseBackgroundMinIntervalMs * countScale * quietMultiplier * screenMultiplier)
        .toLong()
        .coerceAtLeast(family.baseBackgroundMinIntervalMs)

    val flipMs =
      if (!isScreenInteractive) {
        SCREEN_OFF_FLIP_INTERVAL_MS
      } else if (isQuietHoursActive) {
        (family.flipIntervalMs * 2L).coerceAtLeast(440L)
      } else {
        family.flipIntervalMs
      }

    val skip = elapsedSinceLastPushMs in 0 until effectiveInterval
    val reason =
      when {
        !isScreenInteractive -> "Screen off -> paused animations & throttled refresh (${effectiveInterval}ms)"
        isQuietHoursActive -> "${family.displayName} Quiet Hours dim cadence (${effectiveInterval}ms)"
        skip -> "${family.displayName} cooldown active (${elapsedSinceLastPushMs}/${effectiveInterval}ms)"
        else -> "${family.displayName} ready (${effectiveInterval}ms window)"
      }

    return LauncherThrottleDecision(
      family = family,
      effectiveMinIntervalMs = effectiveInterval,
      flipIntervalMs = flipMs,
      shouldSkipBackgroundPush = skip,
      reason = reason,
    )
  }

  const val SCREEN_OFF_FLIP_INTERVAL_MS = 3_600_000L

  private fun readSystemProp(key: String): String {
    return runCatching {
      val cls = Class.forName("android.os.SystemProperties")
      val get = cls.getMethod("get", String::class.java, String::class.java)
      (get.invoke(null, key, "") as? String).orEmpty().trim()
    }.getOrDefault("")
  }
}
