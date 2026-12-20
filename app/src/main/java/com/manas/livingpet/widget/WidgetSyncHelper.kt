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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.GlobalPetSyncState
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.overlay.FloatingCharacterService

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

  private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val timerLock = Any()
  private var revertCoroutineJob: Job? = null

  fun updateAllWidgets(context: Context, forceMorph: Boolean = false) {
    syncEntireEcosystem(context, forceMorph = forceMorph)
  }

  /**
   * Triggers a synchronized reaction across ALL placed home widgets (`3x2`, `2x2`, `3x3`),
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
    syncEntireEcosystem(appContext)
    return syncState
  }

  /**
   * Cancels any prior pending revert alarm/coroutine timer and schedules a fresh 10-second
   * telemetry revert at [expiresAtMs], guarded for Android 15/16 exact-alarm permissions.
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
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
        try {
          alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
        } catch (_: SecurityException) {
          runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
          }
        }
      } else {
        runCatching {
          alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
        }
      }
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
    syncEntireEcosystem(appContext)
    return true
  }

  /**
   * Synchronizes the ENTIRE Living Pet ecosystem cleanly:
   *  - All `3x2` Habitat, `2x2` Transparent, and `3x3` Transparent widgets (each keeping its own `petId`
   *    while showing the unified synchronized emotion/reaction).
   *  - [FloatingCharacterService] overlay (if active) via [FloatingCharacterService.ACTION_SYNC_FLOATING_PET].
   *  - In-app `MainActivity` preview via [GlobalPetStateBus].
   */
  fun syncEntireEcosystem(context: Context, forceMorph: Boolean = false) {
    val appContext = context.applicationContext
    val nowMs = System.currentTimeMillis()
    val bus = GlobalPetStateBus.getInstance(appContext)
    bus.clearReactionIfExpired(nowMs)
    com.manas.livingpet.sensors.BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(
      context = appContext,
      nowMs = nowMs,
    )

    val syncState = bus.state.value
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

    // 2) Update all placed 2x2 (192x192) & 3x3 (256x256) Transparent HD FileProvider widgets off main thread
    syncScope.launch {
      syncAllTransparentWidgets(appContext)
    }

    // 3) Notify FloatingCharacterService overlay if currently running (never launches MainActivity)
    if (FloatingCharacterService.isRunning.value) {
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
