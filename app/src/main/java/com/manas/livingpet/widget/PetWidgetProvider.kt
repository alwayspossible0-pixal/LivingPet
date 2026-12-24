/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Widget / Home Screen 3x2 Classic Habitat Card 6F ViewFlipper Provider
 */
package com.manas.livingpet.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.VibrationEffect
import android.os.VibratorManager
import android.widget.RemoteViews
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.DeviceHealthGuard
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.SecuritySanitizer
import com.manas.livingpet.sensors.BootDeferredSyncWorker
import com.manas.livingpet.sensors.EnvironmentMonitorService
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.ui.MainActivity

class PetWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    if (appWidgetIds.isEmpty()) return
    val appContext = context.applicationContext
    val pendingResult = runCatching { goAsync() }.getOrNull()
    workerScope.launch {
      try {
        val coordinator = PetCoordinator.getInstance(appContext)
        val instanceStore = WidgetInstanceStore.getInstance(appContext)
        val globalPetId = PetStoreManager.getInstance(appContext).widgetActivePet.value.id
        val syncState = GlobalPetStateBus.getInstance(appContext).state.value
        val now = System.currentTimeMillis()
        val effectiveAction = syncState.effectivePetAction(now)
        val effectiveReaction = syncState.effectiveReactionEffect(now)
        val state =
          coordinator.petState.value.copy(
            currentAction = effectiveAction,
            statusLine = syncState.effectiveStatusLine(now),
          )
        val snapshot = coordinator.lastSnapshot.value
        val window = WidgetRollingMorphEngine.getSnapshotWindow()
          .filter { !it.isRecycled && it.width > 0 && it.height > 0 }

        appWidgetIds.forEach { widgetId ->
          val inst = instanceStore.ensureInstance(widgetId, WidgetKind.HABITAT_3X2)
          if (inst.petId != null && inst.petId != globalPetId) {
            renderAndPushSingleHabitatWidget(appContext, appWidgetManager, widgetId)
          } else if (window.isNotEmpty()) {
            pushFramesToWidgetId(appContext, appWidgetManager, widgetId, window, state, snapshot, effectiveReaction)
          } else {
            renderAndPushSingleHabitatWidget(appContext, appWidgetManager, widgetId)
          }
        }

        if (!DeviceHealthGuard.isWithinBootGracePeriod(appContext) &&
          !DeviceHealthGuard.isLowMemoryOrHighThermal(appContext)
        ) {
          WidgetRollingMorphEngine.onTargetStateChanged(
            context = appContext,
            state = state,
            snapshot = snapshot,
            reaction = effectiveReaction,
            syncTransparentToo = false,
          )
        }
      } catch (err: Throwable) {
        AppLogcatManager.recordError("PetWidget", "3x2 onUpdate render failed", err)
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    runCatching { BootDeferredSyncWorker.scheduleWidgetWarmup(context) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("PetWidget", "Deferred warmup schedule skipped: ${err.message}")
      }
  }

  override fun onDeleted(context: Context, appWidgetIds: IntArray) {
    super.onDeleted(context, appWidgetIds)
    WidgetInstanceStore.getInstance(context).onDeleted(context, appWidgetIds)
  }

  override fun onReceive(context: Context, intent: Intent) {
    runCatching {
      super.onReceive(context, intent)
      if (!SecuritySanitizer.isTrustedBroadcastAction(intent, TRUSTED_INTERACTION_ACTIONS)) {
        return
      }
      val appContext = context.applicationContext
      val coordinator = PetCoordinator.getInstance(appContext)

      when (intent.action) {
        ACTION_HEAD_PAT -> {
          vibrateHaptic(appContext, HapticPattern.DOUBLE_TICK)
          coordinator.onHeadPat()
        }
        ACTION_BODY_POKE -> {
          vibrateHaptic(appContext, HapticPattern.SINGLE_CLICK)
          coordinator.onBodyPoke()
        }
        ACTION_FEED -> {
          vibrateHaptic(appContext, HapticPattern.HEAVY_SOFT)
          coordinator.onFeed()
          runCatching { EnvironmentMonitorService.pulseNow(appContext) }
        }
        ACTION_THINK,
        TransparentWidgetSupport.ACTION_WIDGET_PULSE,
        TransparentWidgetSupport.ACTION_WIDGET_REFRESH -> {
          vibrateHaptic(
            appContext,
            if (intent.action == TransparentWidgetSupport.ACTION_WIDGET_PULSE) HapticPattern.HEAVY_SOFT
            else HapticPattern.SINGLE_CLICK,
          )
          com.manas.livingpet.sensors.BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(appContext)
          coordinator.onForceThink()
          runCatching { EnvironmentMonitorService.pulseNow(appContext) }
          WidgetSyncHelper.syncEntireEcosystem(appContext)
        }
        TransparentWidgetSupport.ACTION_WIDGET_PET_TAP -> {
          vibrateHaptic(appContext, HapticPattern.DOUBLE_TICK)
          WidgetSyncHelper.triggerGlobalReaction(appContext)
        }
        WidgetSyncHelper.ACTION_GLOBAL_REVERT_TELEMETRY -> {
          WidgetSyncHelper.handleRevertBroadcast(appContext)
        }
      }
    }
  }

  private enum class HapticPattern {
    DOUBLE_TICK,
    SINGLE_CLICK,
    HEAVY_SOFT,
  }

  private fun vibrateHaptic(context: Context, pattern: HapticPattern) {
    runCatching {
      if (!PetStoreManager.getInstance(context).hapticFeedbackEnabled.value) return
      val vibratorManager =
        context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
      val vibrator = vibratorManager.defaultVibrator
      if (!vibrator.hasVibrator()) return

      val effect =
        when (pattern) {
          HapticPattern.DOUBLE_TICK ->
            VibrationEffect.createWaveform(
              longArrayOf(0L, 18L, 45L, 22L),
              intArrayOf(0, 110, 0, 140),
              -1,
            )
          HapticPattern.SINGLE_CLICK ->
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
          HapticPattern.HEAVY_SOFT ->
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        }
      vibrator.vibrate(effect)
    }
  }

  companion object {
    const val ACTION_HEAD_PAT = "com.manas.livingpet.ACTION_HEAD_PAT"
    const val ACTION_BODY_POKE = "com.manas.livingpet.ACTION_BODY_POKE"
    const val ACTION_FEED = "com.manas.livingpet.ACTION_FEED"
    const val ACTION_THINK = "com.manas.livingpet.ACTION_THINK"
    private val TRUSTED_INTERACTION_ACTIONS =
      setOf(
        ACTION_HEAD_PAT,
        ACTION_BODY_POKE,
        ACTION_FEED,
        ACTION_THINK,
        TransparentWidgetSupport.ACTION_WIDGET_PET_TAP,
        TransparentWidgetSupport.ACTION_WIDGET_PULSE,
        TransparentWidgetSupport.ACTION_WIDGET_REFRESH,
        WidgetSyncHelper.ACTION_GLOBAL_REVERT_TELEMETRY,
      )

    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun requestUpdate(context: Context, forceMorph: Boolean = false) {
      WidgetSyncHelper.syncEntireEcosystem(context, forceMorph = forceMorph)
    }

    fun requestWidgetUpdate(context: Context) = WidgetSyncHelper.syncEntireEcosystem(context)

    fun applyRenderedFramesToWidgets(
      context: Context,
      frames: List<Bitmap>,
      state: PetStateVector,
      snapshot: EnvironmentSnapshot?,
      reaction: PetReactionEffect,
    ) {
      runCatching {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, PetWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        val instanceStore = WidgetInstanceStore.getInstance(context)
        val globalPetId = PetStoreManager.getInstance(context).widgetActivePet.value.id

        ids.forEach { widgetId ->
          val inst = instanceStore.ensureInstance(widgetId, WidgetKind.HABITAT_3X2)
          if (inst.petId == null || inst.petId == globalPetId) {
            pushFramesToWidgetId(context, manager, widgetId, frames, state, snapshot, reaction)
          } else {
            val customFrames =
              WidgetPetRenderer.renderFramesForContext(
                context = context,
                state = state,
                reaction = reaction,
                sizePx = WidgetPetRenderer.FRAME_SIZE_PX,
                transparentFullBleed = false,
                overridePetId = inst.petId,
              )
            pushFramesToWidgetId(context, manager, widgetId, customFrames, state, snapshot, reaction)
          }
        }
      }
    }

    fun renderAndPushSingleHabitatWidget(
      context: Context,
      appWidgetManager: AppWidgetManager,
      appWidgetId: Int,
    ) {
      val coordinator = PetCoordinator.getInstance(context)
      val instance = WidgetInstanceStore.getInstance(context).ensureInstance(appWidgetId, WidgetKind.HABITAT_3X2)
      val syncState = GlobalPetStateBus.getInstance(context).state.value
      val now = System.currentTimeMillis()
      val effectiveAction = syncState.effectivePetAction(now)
      val effectiveReaction = syncState.effectiveReactionEffect(now)
      val state =
        coordinator.petState.value.copy(
          currentAction = effectiveAction,
          statusLine = syncState.effectiveStatusLine(now),
        )
      val snapshot = coordinator.lastSnapshot.value
      val frames =
        WidgetPetRenderer.renderFramesForContext(
          context = context,
          state = state,
          reaction = effectiveReaction,
          sizePx = WidgetPetRenderer.FRAME_SIZE_PX,
          transparentFullBleed = false,
          overridePetId = instance.petId,
        )
      pushFramesToWidgetId(context, appWidgetManager, appWidgetId, frames, state, snapshot, effectiveReaction)
    }

    private fun pushFramesToWidgetId(
      context: Context,
      appWidgetManager: AppWidgetManager,
      appWidgetId: Int,
      frames: List<Bitmap>,
      state: PetStateVector,
      snapshot: EnvironmentSnapshot?,
      reaction: PetReactionEffect,
    ) {
      try {
        val accent = WidgetPetRenderer.moodAccentColor(state, reaction)
        val views = RemoteViews(context.packageName, R.layout.widget_living_pet)
        val validFrames = frames.filter { !it.isRecycled && it.width > 0 && it.height > 0 }
        if (validFrames.isNotEmpty()) {
          val slotIds =
            intArrayOf(
              R.id.pet_frame_1,
              R.id.pet_frame_2,
              R.id.pet_frame_3,
              R.id.pet_frame_4,
              R.id.pet_frame_5,
              R.id.pet_frame_6,
            )
          val safeBitmaps = WidgetFrameUriHelper.downscaleForBinderFallback(validFrames, WidgetPetRenderer.FRAME_SIZE_PX)
          if (safeBitmaps.isNotEmpty()) {
            for (i in slotIds.indices) {
              views.setImageViewBitmap(slotIds[i], safeBitmaps[i % safeBitmaps.size])
            }
          }
        }
        val padPx = WidgetSyncHelper.computeAdaptiveWidgetPaddingPx(context, WidgetKind.HABITAT_3X2)
        views.setViewPadding(R.id.widget_root, padPx, padPx, padPx, padPx)
        views.setInt(
          R.id.pet_view_flipper,
          "setFlipInterval",
          WidgetSyncHelper.computeEffectiveFlipIntervalMs(context),
        )
        bindTextAndIntents(context, views, appWidgetId, state, snapshot, reaction, accent)
        appWidgetManager.updateAppWidget(appWidgetId, views)
      } catch (err: Throwable) {
        AppLogcatManager.recordError("PetWidget", "RemoteViews bitmap push failed for widgetId=$appWidgetId", err)
        runCatching {
          val fallbackViews = RemoteViews(context.packageName, R.layout.widget_living_pet)
          bindTextAndIntents(
            context = context,
            views = fallbackViews,
            appWidgetId = appWidgetId,
            state = state,
            snapshot = snapshot,
            reaction = reaction,
            accent = 0xFF00E5FF.toInt(),
          )
          appWidgetManager.updateAppWidget(appWidgetId, fallbackViews)
        }
      }
    }

    private fun bindTextAndIntents(
      context: Context,
      views: RemoteViews,
      appWidgetId: Int,
      state: PetStateVector,
      snapshot: EnvironmentSnapshot?,
      reaction: PetReactionEffect,
      accent: Int,
    ) {
      val syncState = GlobalPetStateBus.getInstance(context).state.value
      val now = System.currentTimeMillis()
      val moodLabel =
        if (syncState.isReactionActive(now)) {
          syncState.effectiveEmotion(now)
        } else {
          when (reaction) {
            PetReactionEffect.HEAD_PAT -> "PURR"
            PetReactionEffect.BODY_POKE -> "BOING"
            PetReactionEffect.FEED -> "NOM"
            PetReactionEffect.NONE -> state.currentAction.name
          }
        }
      views.setTextViewText(R.id.widget_mood_badge, moodLabel)
      views.setTextColor(R.id.widget_mood_badge, accent)

      val batNow = snapshot?.bat ?: syncState.batteryPct
      val chgNow = snapshot?.chg ?: syncState.isCharging
      val wattsNow = snapshot?.chargeWatts ?: syncState.chargeWatts
      val tempNow = snapshot?.tempC ?: syncState.tempC

      val vitalsLabel =
        if (chgNow) {
          String.format(
            Locale.US,
            "%d%% • CHARGING ⚡ %.1fW · %.1f°C",
            batNow,
            wattsNow,
            tempNow,
          )
        } else {
          String.format(
            Locale.US,
            "%d%% • ON BATTERY · %.1f°C",
            batNow,
            tempNow,
          )
        }
      views.setTextViewText(R.id.widget_vitals_pill, vitalsLabel)
      views.setTextViewText(R.id.widget_status_line, state.statusLine)

      val safeId = if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) 10 else appWidgetId
      views.setOnClickPendingIntent(
        R.id.touch_zone_head_pat,
        buildActionPendingIntent(context, ACTION_HEAD_PAT, requestCode = safeId * 10 + 1, appWidgetId = appWidgetId),
      )
      views.setOnClickPendingIntent(
        R.id.touch_zone_body_poke,
        buildActionPendingIntent(context, ACTION_BODY_POKE, requestCode = safeId * 10 + 2, appWidgetId = appWidgetId),
      )
      views.setOnClickPendingIntent(
        R.id.widget_btn_feed,
        buildActionPendingIntent(context, ACTION_FEED, requestCode = safeId * 10 + 3, appWidgetId = appWidgetId),
      )
      views.setOnClickPendingIntent(
        R.id.widget_btn_think,
        buildActionPendingIntent(context, ACTION_THINK, requestCode = safeId * 10 + 4, appWidgetId = appWidgetId),
      )

      val openAppIntent =
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
      val openPending =
        PendingIntent.getActivity(
          context,
          safeId * 10 + 5,
          openAppIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      views.setOnClickPendingIntent(R.id.widget_text_cluster, openPending)
    }

    private fun buildActionPendingIntent(
      context: Context,
      actionName: String,
      requestCode: Int,
      appWidgetId: Int,
    ): PendingIntent {
      val intent =
        Intent(context, PetWidgetProvider::class.java).apply {
          action = actionName
          data = Uri.parse("livingpet://widget/3x2/$appWidgetId/$actionName")
          if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
          }
        }
      return PendingIntent.getBroadcast(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }
  }
}
