/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Widget / Full Ecosystem Sync, Tap Reaction & Resettable 10s Auto-Revert
 */
package com.manas.livingpet.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.widget.RemoteViews
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.DeviceHealthGuard
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.GlobalPetSyncState
import com.manas.livingpet.core.WidgetFrameLimits
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.overlay.FloatingCharacterService
import com.manas.livingpet.store.PetStoreManager

/**
 * Powered by ALWAYS POSSIBLE — Unified full-ecosystem synchronization coordinator across:
 *  1) All Home Screen Widgets (`3x2` Habitat 144px, `2x2` Transparent 192px FileProvider,
 *     `3x3` Transparent 256px FileProvider), each preserving its own assigned `petId`.
 *  2) [FloatingCharacterService] floating overlay pet (keeping its own floated pet theme while
 *     mirroring the global synchronized emotion/reaction).
 *  3) In-app `MainActivity` live preview via [GlobalPetStateBus].
 *  4) Resettable 10-second `AlarmManager` + coroutine fallback auto-revert back to live telemetry.
 */
object WidgetSyncHelper {

  const val ACTION_GLOBAL_REVERT_TELEMETRY = "com.manas.livingpet.ACTION_GLOBAL_REVERT_TELEMETRY"
  const val REACTION_DURATION_MS = GlobalPetStateBus.REACTION_DURATION_MS
  private const val REVERT_ALARM_REQUEST_CODE = 91010

  const val WIDGET_SYNC_DEBOUNCE_MS = 350L

  private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val timerLock = Any()
  private var revertCoroutineJob: Job? = null
  private val pushLock = Any()
  private val transparentSyncLock = Any()
  private var debouncedPushJob: Job? = null
  @Volatile private var lastWidgetPushAtMs: Long = 0L
  @Volatile private var lastPushedFingerprint: String = ""
  @Volatile private var lastAlarmWasNonWakeup: Boolean = true
  @Volatile internal var executedWidgetPushCountForTest: Int = 0
  @Volatile internal var coalescedSkipCountForTest: Int = 0
  @Volatile internal var selfHealCountForTest: Int = 0

  internal fun isLastScheduledRevertNonWakeupForTest(): Boolean = lastAlarmWasNonWakeup

  internal fun resetSyncThrottleForTest() {
    synchronized(pushLock) {
      debouncedPushJob?.cancel()
      debouncedPushJob = null
      lastWidgetPushAtMs = 0L
      lastPushedFingerprint = ""
      executedWidgetPushCountForTest = 0
      coalescedSkipCountForTest = 0
      selfHealCountForTest = 0
    }
  }

  fun updateAllWidgets(context: Context, forceMorph: Boolean = false) {
    syncEntireEcosystem(context, forceMorph = forceMorph, immediate = true)
  }

  /**
   * Triggers a synchronized reaction across ALL placed home widgets (`3x2`, `2x2`, `3x3`, `6x5`, `Auto`),
   * [FloatingCharacterService], and `MainActivity` preview, scheduling a resettable 10-second
   * auto-revert back to live device telemetry.
   */
  fun triggerGlobalReaction(
    context: Context,
    reactionEmotion: String? = null,
    effect: PetReactionEffect? = null,
    statusLine: String? = null,
    durationMs: Long = REACTION_DURATION_MS,
    nowMs: Long = System.currentTimeMillis(),
  ): GlobalPetSyncState {
    val appContext = context.applicationContext
    val bus = GlobalPetStateBus.getInstance(appContext)
    val coordinator = PetCoordinator.getInstance(appContext)

    val syncState: GlobalPetSyncState =
      if (reactionEmotion.isNullOrBlank()) {
        val (nextSync, preset) = bus.cycleInteractiveReaction(nowMs = nowMs, durationMs = durationMs)
        coordinator.applyExternalGlobalReaction(
          action = preset.action,
          effect = preset.effect,
          statusLine = preset.statusLine,
          deltaEnergy = preset.deltaEnergy,
          deltaAffection = preset.deltaAffection,
          intensity = preset.intensity,
        )
        nextSync
      } else {
        val resolvedEffect = effect ?: PetReactionEffect.NONE
        val resolvedLine = statusLine ?: bus.state.value.effectiveStatusLine(nowMs)
        val nextSync =
          bus.triggerReaction(
            reactionEmotion = reactionEmotion,
            effect = resolvedEffect,
            statusLine = resolvedLine,
            nowMs = nowMs,
            durationMs = durationMs,
          )
        coordinator.applyExternalGlobalReaction(
          action = nextSync.effectivePetAction(nowMs),
          effect = resolvedEffect,
          statusLine = resolvedLine,
          deltaEnergy = 0f,
          deltaAffection = 0.04f,
          intensity = 0.88f,
        )
        nextSync
      }

    scheduleResettable10sRevert(appContext, syncState.reactionExpiresAtMs)
    syncEntireEcosystem(appContext, forceMorph = false, immediate = true)
    return syncState
  }

  /**
   * Cancels any prior pending revert alarm/coroutine timer and schedules a fresh 10-second
   * telemetry revert at [expiresAtMs] using non-wakeup `AlarmManager.RTC` + in-process coroutine
   * so the device never holds aggressive wakeup alarms while asleep.
   */
  fun scheduleResettable10sRevert(context: Context, expiresAtMs: Long) {
    val appContext = context.applicationContext
    val delayMs = (expiresAtMs - System.currentTimeMillis()).coerceAtLeast(250L)

    synchronized(timerLock) {
      revertCoroutineJob?.cancel()
      revertCoroutineJob =
        syncScope.launch {
          delay(delayMs + 40L)
          handleRevertBroadcast(appContext)
        }
    }

    runCatching {
      val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
      val pending = buildRevertPendingIntent(appContext)
      runCatching { alarmManager.cancel(pending) }

      val triggerAtMs = System.currentTimeMillis() + delayMs
      // Battery-friendly non-wakeup RTC alarm (no RTC_WAKEUP / Doze wakeup abuse)
      lastAlarmWasNonWakeup = true
      alarmManager.set(AlarmManager.RTC, triggerAtMs, pending)
    }.onFailure { err ->
      AppLogcatManager.recordWarn(
        "EcosystemSync",
        "AlarmManager 10s revert fallback to coroutine: ${err.message ?: err.javaClass.simpleName}",
      )
    }
  }

  fun cancelPendingRevert(context: Context) {
    val appContext = context.applicationContext
    synchronized(timerLock) {
      revertCoroutineJob?.cancel()
      revertCoroutineJob = null
    }
    runCatching {
      val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
      alarmManager.cancel(buildRevertPendingIntent(appContext))
    }
  }

  fun handleRevertBroadcast(
    context: Context,
    nowMs: Long = System.currentTimeMillis(),
  ): Boolean {
    val appContext = context.applicationContext
    val bus = GlobalPetStateBus.getInstance(appContext)
    val cleared = bus.clearReactionIfExpired(nowMs)
    if (!cleared) {
      return false
    }
    cancelPendingRevert(appContext)
    val postState = bus.state.value
    PetCoordinator.getInstance(appContext).onGlobalReactionExpired(
      telemetryAction = postState.effectivePetAction(nowMs),
      telemetryStatusLine = postState.telemetryStatusLine,
    )
    syncEntireEcosystem(appContext, forceMorph = false, immediate = true)
    return true
  }

  /**
   * Synchronizes the ENTIRE Living Pet ecosystem cleanly with built-in battery throttling/coalescing:
   *  - Reconciles sticky battery state and clears expired tap reactions synchronously.
   *  - Coalesces rapid consecutive telemetry bursts across all 5 widgets (~350ms window) and skips
   *    duplicate unchanged state pushes to save AMOLED CPU/wakelock cycles, while running
   *    tap reactions and `forceMorph = true` immediately.
   */
  fun syncEntireEcosystem(
    context: Context,
    forceMorph: Boolean = false,
    immediate: Boolean = false,
  ) {
    val appContext = context.applicationContext
    val nowMs = System.currentTimeMillis()
    val bus = GlobalPetStateBus.getInstance(appContext)
    bus.clearReactionIfExpired(nowMs)
    com.manas.livingpet.sensors.BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(
      context = appContext,
      nowMs = nowMs,
    )

    val syncState = bus.state.value
    val activePetId =
      runCatching {
        com.manas.livingpet.store.PetStoreManager.getInstance(appContext).widgetActivePet.value.id
      }.getOrDefault("")
    val fingerprint = buildSyncFingerprint(syncState, activePetId, nowMs)

    if (forceMorph || immediate) {
      synchronized(pushLock) {
        debouncedPushJob?.cancel()
        debouncedPushJob = null
        lastWidgetPushAtMs = nowMs
        lastPushedFingerprint = fingerprint
        executedWidgetPushCountForTest++
      }
      dispatchEcosystemPushNow(appContext, syncState, nowMs, forceMorph)
      return
    }

    synchronized(pushLock) {
      val elapsed = nowMs - lastWidgetPushAtMs
      if (!syncState.isReactionActive(nowMs)) {
        if (DeviceHealthGuard.isLowMemoryOrHighThermal(appContext)) {
          coalescedSkipCountForTest++
          return
        }
        val isScreenOn =
          runCatching {
            (appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
          }.getOrDefault(true)
        val isQuiet =
          runCatching { PetStoreManager.getInstance(appContext).isQuietHoursActiveNow(nowMs) }
            .getOrDefault(false)
        val placedCount =
          runCatching { WidgetInstanceStore.getInstance(appContext).instances.value.size }.getOrDefault(1)
        val oemDecision =
          LauncherRefreshPolicy.evaluateBackgroundRefresh(
            elapsedSinceLastPushMs = elapsed,
            isScreenInteractive = isScreenOn,
            isQuietHoursActive = isQuiet,
            placedWidgetCount = placedCount,
          )
        if (lastWidgetPushAtMs > 0L && oemDecision.shouldSkipBackgroundPush) {
          coalescedSkipCountForTest++
          return
        }
      }
      if (fingerprint == lastPushedFingerprint && elapsed < 10_000L) {
        coalescedSkipCountForTest++
        return
      }
      if (elapsed < WIDGET_SYNC_DEBOUNCE_MS) {
        coalescedSkipCountForTest++
        debouncedPushJob?.cancel()
        debouncedPushJob =
          syncScope.launch {
            delay(WIDGET_SYNC_DEBOUNCE_MS)
            val deferredNow = System.currentTimeMillis()
            val latestState = GlobalPetStateBus.getInstance(appContext).state.value
            synchronized(pushLock) {
              lastWidgetPushAtMs = deferredNow
              lastPushedFingerprint = buildSyncFingerprint(latestState, activePetId, deferredNow)
              executedWidgetPushCountForTest++
            }
            dispatchEcosystemPushNow(appContext, latestState, deferredNow, forceMorph = false)
          }
        return
      }
      debouncedPushJob?.cancel()
      debouncedPushJob = null
      lastWidgetPushAtMs = nowMs
      lastPushedFingerprint = fingerprint
      executedWidgetPushCountForTest++
    }
    dispatchEcosystemPushNow(appContext, syncState, nowMs, forceMorph = false)
  }

  /**
   * Pauses ViewFlipper flip animation and morph transitions when the screen turns off.
   */
  fun pauseAllWidgetAnimationsForScreenOff(context: Context) {
    val appContext = context.applicationContext
    WidgetRollingMorphEngine.pauseForScreenOff()
    synchronized(pushLock) {
      debouncedPushJob?.cancel()
      debouncedPushJob = null
    }
    runCatching {
      val manager = AppWidgetManager.getInstance(appContext)
      val slowIntervalMs = LauncherRefreshPolicy.SCREEN_OFF_FLIP_INTERVAL_MS.toInt()
      getClassicWidgetIds(appContext).forEach { widgetId ->
        val views = RemoteViews(appContext.packageName, R.layout.widget_living_pet)
        views.setInt(R.id.pet_view_flipper, "setFlipInterval", slowIntervalMs)
        manager.partiallyUpdateAppWidget(widgetId, views)
      }
      val allTransparentIds =
        getTransparentWidgetIds(appContext) +
          getLargeTransparentWidgetIds(appContext) +
          getTransparent6x5WidgetIds(appContext) +
          getTransparentAutoResizeWidgetIds(appContext)
      allTransparentIds.forEach { widgetId ->
        val views = RemoteViews(appContext.packageName, R.layout.widget_living_pet_transparent)
        views.setInt(R.id.transparent_pet_flipper, "setFlipInterval", slowIntervalMs)
        manager.partiallyUpdateAppWidget(widgetId, views)
      }
    }
  }

  fun resumeWidgetAnimationsOnScreenOn(context: Context) {
    selfHealStalledWidgets(context = context, triggerReason = "SCREEN_ON")
  }

  /**
   * Self-healing widget watchdog: rebinds all placed RemoteViews on unlock/power/WorkManager events,
   * cleans up any pending expired reactions, and recovers stalled launcher bindings cleanly.
   */
  fun selfHealStalledWidgets(
    context: Context,
    triggerReason: String = "WATCHDOG",
    nowMs: Long = System.currentTimeMillis(),
  ): Boolean {
    val appContext = context.applicationContext
    syncPlacedWidgets(appContext, pruneMissingFromLauncher = false)
    val totalPlaced =
      getClassicWidgetIds(appContext).size +
        getTransparentWidgetIds(appContext).size +
        getLargeTransparentWidgetIds(appContext).size +
        getTransparent6x5WidgetIds(appContext).size +
        getTransparentAutoResizeWidgetIds(appContext).size
    if (totalPlaced == 0) {
      return false
    }
    val elapsedSincePush = if (lastWidgetPushAtMs == 0L) Long.MAX_VALUE else (nowMs - lastWidgetPushAtMs)
    val isUnlockOrPowerTrigger =
      triggerReason.contains("USER_PRESENT", ignoreCase = true) ||
        triggerReason.contains("SCREEN_ON", ignoreCase = true) ||
        triggerReason.contains("POWER", ignoreCase = true) ||
        triggerReason.contains("MANUAL", ignoreCase = true)
    if (!isUnlockOrPowerTrigger && elapsedSincePush < 90_000L) {
      return false
    }
    selfHealCountForTest++
    AppLogcatManager.recordInfo(
      "WidgetWatchdog",
      "Self-healing $totalPlaced widget(s) on $triggerReason (${LauncherRefreshPolicy.detectOemFamily().displayName})",
    )
    syncEntireEcosystem(appContext, forceMorph = false, immediate = true)
    return true
  }

  fun computeAdaptiveWidgetPaddingPx(
    context: Context,
    kind: WidgetKind,
    widthDp: Int = 0,
    heightDp: Int = 0,
  ): Int {
    val metrics = context.resources.displayMetrics
    val config = context.resources.configuration
    val isTablet = config.smallestScreenWidthDp >= 600
    val baseDp =
      if (kind == WidgetKind.HABITAT_3X2) {
        if (isTablet) 14f else 10f
      } else {
        val minBound = minOf(
          if (widthDp > 0) widthDp else kind.defaultWidthDp,
          if (heightDp > 0) heightDp else kind.defaultHeightDp,
        )
        when {
          isTablet && minBound >= 220 -> 10f
          isTablet -> 6f
          minBound <= 96 -> 2f
          else -> 4f
        }
      }
    return (baseDp * metrics.density).roundToInt().coerceIn(0, 48)
  }

  fun computeEffectiveFlipIntervalMs(context: Context): Int {
    val appContext = context.applicationContext
    val isScreenOn =
      runCatching {
        (appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
      }.getOrDefault(true)
    if (!isScreenOn) {
      return LauncherRefreshPolicy.SCREEN_OFF_FLIP_INTERVAL_MS.toInt()
    }
    val store = runCatching { PetStoreManager.getInstance(appContext) }.getOrNull()
    val isQuiet = store?.isQuietHoursActiveNow() ?: false
    val base = WidgetFrameLimits.FLIP_INTERVAL_MS
    val policy = LauncherRefreshPolicy.detectOemFamily()
    val factor =
      when {
        isQuiet -> 1.6f
        policy != OemLauncherFamily.STANDARD_ANDROID -> 1.15f
        else -> 1.0f
      }
    return (base * factor).roundToInt().coerceIn(200, 1_500)
  }

  private fun buildSyncFingerprint(
    syncState: GlobalPetSyncState,
    activePetId: String,
    nowMs: Long,
  ): String {
    return "${syncState.effectiveEmotion(nowMs)}|${syncState.effectiveReactionEffect(nowMs).name}|" +
      "${syncState.batteryPct}|${syncState.isCharging}|${(syncState.tempC * 2f).toInt()}|" +
      "$activePetId|${syncState.tapCycleIndex}"
  }

  private fun dispatchEcosystemPushNow(
    appContext: Context,
    syncState: GlobalPetSyncState,
    nowMs: Long,
    forceMorph: Boolean,
  ) {
    val coordinator = PetCoordinator.getInstance(appContext)
    val effectiveAction = syncState.effectivePetAction(nowMs)
    val effectiveReaction = syncState.effectiveReactionEffect(nowMs)
    val effectiveState =
      coordinator.petState.value.copy(
        currentAction = effectiveAction,
        statusLine = syncState.effectiveStatusLine(nowMs),
      )

    syncPlacedWidgets(appContext)

    // 1) Update 3x2 Habitat widget(s) with 220ms 6F rolling morph + per-widget petId
    runCatching {
      WidgetRollingMorphEngine.onTargetStateChanged(
        context = appContext,
        state = effectiveState,
        snapshot = coordinator.lastSnapshot.value,
        reaction = effectiveReaction,
        forceMorph = forceMorph,
        syncTransparentToo = false,
      )
    }

    // 2) Update all placed 2x2, 3x3, 6x5, and Auto-Resize Transparent HD FileProvider widgets off main thread
    syncScope.launch {
      synchronized(transparentSyncLock) {
        syncAllTransparentWidgets(appContext)
      }
    }

    // 3) Notify FloatingCharacterService overlay if currently running & permitted (never launches MainActivity)
    if (FloatingCharacterService.isRunning.value && FloatingCharacterService.hasOverlayPermission(appContext)) {
      runCatching {
        val syncIntent =
          Intent(appContext, FloatingCharacterService::class.java).apply {
            action = FloatingCharacterService.ACTION_SYNC_FLOATING_PET
          }
        appContext.startService(syncIntent)
      }
    }
  }

  private fun syncAllTransparentWidgets(context: Context) {
    runCatching {
      val manager = AppWidgetManager.getInstance(context)
      val ids2x2 = getTransparentWidgetIds(context)
      val ids3x3 = getLargeTransparentWidgetIds(context)
      val ids6x5 = getTransparent6x5WidgetIds(context)
      val idsAuto = getTransparentAutoResizeWidgetIds(context)
      ids2x2.forEach { widgetId ->
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = context,
          appWidgetManager = manager,
          appWidgetId = widgetId,
          kind = WidgetKind.TRANSPARENT_2X2,
          providerClass = TransparentPetWidgetProvider::class.java,
        )
      }
      ids3x3.forEach { widgetId ->
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = context,
          appWidgetManager = manager,
          appWidgetId = widgetId,
          kind = WidgetKind.TRANSPARENT_3X3,
          providerClass = TransparentPetLargeWidgetProvider::class.java,
        )
      }
      ids6x5.forEach { widgetId ->
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = context,
          appWidgetManager = manager,
          appWidgetId = widgetId,
          kind = WidgetKind.TRANSPARENT_6X5,
          providerClass = TransparentPet6x5WidgetProvider::class.java,
        )
      }
      idsAuto.forEach { widgetId ->
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = context,
          appWidgetManager = manager,
          appWidgetId = widgetId,
          kind = WidgetKind.TRANSPARENT_6X6_AUTO,
          providerClass = TransparentPetAutoResizeWidgetProvider::class.java,
        )
      }
    }
  }

  fun updateSingleWidget(context: Context, appWidgetId: Int) {
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
      syncEntireEcosystem(context)
      return
    }
    val appContext = context.applicationContext
    syncScope.launch {
      runCatching {
        val manager = AppWidgetManager.getInstance(appContext)
        val instanceStore = WidgetInstanceStore.getInstance(appContext)
        val kind =
          instanceStore.getInstanceState(appWidgetId)?.kind
            ?: resolveKindFromAppWidgetManager(appContext, manager, appWidgetId)
            ?: WidgetKind.HABITAT_3X2

        when (kind) {
          WidgetKind.HABITAT_3X2 ->
            PetWidgetProvider.renderAndPushSingleHabitatWidget(appContext, manager, appWidgetId)
          WidgetKind.TRANSPARENT_2X2,
          WidgetKind.TRANSPARENT_3X3,
          WidgetKind.TRANSPARENT_6X5,
          WidgetKind.TRANSPARENT_6X6_AUTO ->
            TransparentWidgetSupport.renderAndPushWidgetId(
              context = appContext,
              appWidgetManager = manager,
              appWidgetId = appWidgetId,
              kind = kind,
              providerClass = TransparentWidgetSupport.resolveProviderClass(kind),
            )
        }
      }
    }
  }

  fun buildRevertPendingIntent(context: Context): PendingIntent {
    val intent =
      Intent(context, PetWidgetProvider::class.java).apply {
        action = ACTION_GLOBAL_REVERT_TELEMETRY
        data = Uri.parse("livingpet://ecosystem/revert")
      }
    return PendingIntent.getBroadcast(
      context,
      REVERT_ALARM_REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  fun syncPlacedWidgets(context: Context, pruneMissingFromLauncher: Boolean = false) {
    runCatching {
      WidgetInstanceStore.getInstance(context).syncWithAppWidgetManager(
        context = context,
        pruneMissingFromLauncher = pruneMissingFromLauncher,
      )
    }
  }

  fun getClassicWidgetIds(context: Context): IntArray {
    return runCatching {
      val manager = AppWidgetManager.getInstance(context)
      manager.getAppWidgetIds(ComponentName(context, PetWidgetProvider::class.java))
    }.getOrDefault(IntArray(0))
  }

  fun getTransparentWidgetIds(context: Context): IntArray {
    return runCatching {
      val manager = AppWidgetManager.getInstance(context)
      manager.getAppWidgetIds(ComponentName(context, TransparentPetWidgetProvider::class.java))
    }.getOrDefault(IntArray(0))
  }

  fun getLargeTransparentWidgetIds(context: Context): IntArray {
    return runCatching {
      val manager = AppWidgetManager.getInstance(context)
      manager.getAppWidgetIds(ComponentName(context, TransparentPetLargeWidgetProvider::class.java))
    }.getOrDefault(IntArray(0))
  }

  fun getTransparent6x5WidgetIds(context: Context): IntArray {
    return runCatching {
      val manager = AppWidgetManager.getInstance(context)
      manager.getAppWidgetIds(ComponentName(context, TransparentPet6x5WidgetProvider::class.java))
    }.getOrDefault(IntArray(0))
  }

  fun getTransparentAutoResizeWidgetIds(context: Context): IntArray {
    return runCatching {
      val manager = AppWidgetManager.getInstance(context)
      manager.getAppWidgetIds(ComponentName(context, TransparentPetAutoResizeWidgetProvider::class.java))
    }.getOrDefault(IntArray(0))
  }

  fun hasActiveTransparentWidgets(context: Context): Boolean {
    return getTransparentWidgetIds(context).isNotEmpty() ||
      getLargeTransparentWidgetIds(context).isNotEmpty() ||
      getTransparent6x5WidgetIds(context).isNotEmpty() ||
      getTransparentAutoResizeWidgetIds(context).isNotEmpty()
  }

  private fun resolveKindFromAppWidgetManager(
    context: Context,
    manager: AppWidgetManager,
    appWidgetId: Int,
  ): WidgetKind? {
    val provider = runCatching { manager.getAppWidgetInfo(appWidgetId)?.provider?.className }.getOrNull()
    return when (provider) {
      TransparentPetAutoResizeWidgetProvider::class.java.name -> WidgetKind.TRANSPARENT_6X6_AUTO
      TransparentPet6x5WidgetProvider::class.java.name -> WidgetKind.TRANSPARENT_6X5
      TransparentPetLargeWidgetProvider::class.java.name -> WidgetKind.TRANSPARENT_3X3
      TransparentPetWidgetProvider::class.java.name -> WidgetKind.TRANSPARENT_2X2
      PetWidgetProvider::class.java.name -> WidgetKind.HABITAT_3X2
      else -> {
        when {
          appWidgetId in getTransparentAutoResizeWidgetIds(context) -> WidgetKind.TRANSPARENT_6X6_AUTO
          appWidgetId in getTransparent6x5WidgetIds(context) -> WidgetKind.TRANSPARENT_6X5
          appWidgetId in getLargeTransparentWidgetIds(context) -> WidgetKind.TRANSPARENT_3X3
          appWidgetId in getTransparentWidgetIds(context) -> WidgetKind.TRANSPARENT_2X2
          appWidgetId in getClassicWidgetIds(context) -> WidgetKind.HABITAT_3X2
          else -> null
        }
      }
    }
  }
}
