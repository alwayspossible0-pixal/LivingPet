/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Widget / 2x2 Full-Bleed Transparent Tap-to-React Provider (192x192 FileProvider)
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
import android.os.Bundle
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.View
import android.widget.RemoteViews
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.SecuritySanitizer
import com.manas.livingpet.sensors.BootDeferredSyncWorker
import com.manas.livingpet.sensors.EnvironmentMonitorService
import com.manas.livingpet.store.PetStoreManager

/**
 * Powered by ALWAYS POSSIBLE — 2x2 Transparent Full-Bleed Home Screen Widget Provider.
 * Renders at 192x192 ARGB_8888 via FileProvider PNG URIs (with 144x144 bitmap fallback),
 * owns its own independent `petId` in [WidgetInstanceStore], syncs emotions across the entire
 * Living Pet ecosystem via [GlobalPetStateBus], and never opens MainActivity on tap.
 */
class TransparentPetWidgetProvider : AppWidgetProvider() {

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
        val instanceStore = WidgetInstanceStore.getInstance(appContext)
        appWidgetIds.forEach { widgetId ->
          instanceStore.ensureInstance(widgetId, WidgetKind.TRANSPARENT_2X2)
          TransparentWidgetSupport.renderAndPushWidgetId(
            context = appContext,
            appWidgetManager = appWidgetManager,
            appWidgetId = widgetId,
            kind = WidgetKind.TRANSPARENT_2X2,
            providerClass = TransparentPetWidgetProvider::class.java,
          )
        }
      } catch (err: Throwable) {
        AppLogcatManager.recordError("TransparentWidget", "2x2 onUpdate render failed", err)
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }

  override fun onAppWidgetOptionsChanged(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    newOptions: Bundle,
  ) {
    super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    val appContext = context.applicationContext
    val pendingResult = runCatching { goAsync() }.getOrNull()
    workerScope.launch {
      try {
        val (wDp, hDp) =
          TransparentWidgetSupport.resolveWidgetDp(
            options = newOptions,
            defaultW = WidgetKind.TRANSPARENT_2X2.defaultWidthDp,
            defaultH = WidgetKind.TRANSPARENT_2X2.defaultHeightDp,
          )
        WidgetInstanceStore.getInstance(appContext).updateDimensionsDp(
          appWidgetId = appWidgetId,
          kind = WidgetKind.TRANSPARENT_2X2,
          widthDp = wDp,
          heightDp = hDp,
        )
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = appContext,
          appWidgetManager = appWidgetManager,
          appWidgetId = appWidgetId,
          kind = WidgetKind.TRANSPARENT_2X2,
          providerClass = TransparentPetWidgetProvider::class.java,
        )
      } catch (err: Throwable) {
        AppLogcatManager.recordError("TransparentWidget", "2x2 resize render failed", err)
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    runCatching { BootDeferredSyncWorker.scheduleWidgetWarmup(context) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("TransparentWidget", "Deferred warmup schedule skipped: ${err.message}")
      }
  }

  override fun onDeleted(context: Context, appWidgetIds: IntArray) {
    super.onDeleted(context, appWidgetIds)
    TransparentWidgetSupport.cancelSettleJobs(appWidgetIds)
    WidgetInstanceStore.getInstance(context).onDeleted(context, appWidgetIds)
  }

  override fun onReceive(context: Context, intent: Intent) {
    runCatching {
      super.onReceive(context, intent)
      TransparentWidgetSupport.handleWidgetBroadcast(
        context = context,
        intent = intent,
        kind = WidgetKind.TRANSPARENT_2X2,
        providerClass = TransparentPetWidgetProvider::class.java,
        pendingResult = runCatching { goAsync() }.getOrNull(),
      )
    }
  }

  companion object {
    const val ACTION_WIDGET_PET_TAP = TransparentWidgetSupport.ACTION_WIDGET_PET_TAP
    const val ACTION_WIDGET_PULSE = TransparentWidgetSupport.ACTION_WIDGET_PULSE
    const val ACTION_WIDGET_REFRESH = TransparentWidgetSupport.ACTION_WIDGET_REFRESH

    fun applyRenderedFramesToWidgets(
      context: Context,
      frames: List<Bitmap>,
    ) {
      if (frames.isEmpty()) return
      runCatching {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, TransparentPetWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        val store = PetStoreManager.getInstance(context)
        val activePetId = store.widgetActivePet.value.id
        val dimSuffix = if (store.isQuietHoursActiveNow()) "_dim" else ""
        ids.forEach { widgetId ->
          TransparentWidgetSupport.pushFramesToWidgetId(
            context = context,
            appWidgetManager = manager,
            appWidgetId = widgetId,
            kind = WidgetKind.TRANSPARENT_2X2,
            providerClass = TransparentPetWidgetProvider::class.java,
            petId = activePetId,
            emotionTag = "${GlobalPetStateBus.getInstance(context).state.value.effectiveEmotion()}$dimSuffix",
            frames = frames,
          )
        }
      }
    }

    internal fun buildRemoteViews(
      context: Context,
      frames: List<Bitmap>,
      appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
      providerClass: Class<*> = TransparentPetWidgetProvider::class.java,
      petId: String = PetStoreManager.BUILT_IN_PET_ID,
      emotionTag: String = PetAction.IDLE.name,
      useFileProviderUris: Boolean = false,
    ): RemoteViews {
      return TransparentWidgetSupport.buildRemoteViews(
        context = context,
        frames = frames,
        appWidgetId = appWidgetId,
        providerClass = providerClass,
        petId = petId,
        emotionTag = emotionTag,
        useFileProviderUris = useFileProviderUris,
      )
    }

    internal fun buildActionPendingIntent(
      context: Context,
      actionName: String,
      requestCode: Int,
      appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
      providerClass: Class<*> = TransparentPetWidgetProvider::class.java,
    ): PendingIntent {
      return TransparentWidgetSupport.buildActionPendingIntent(
        context = context,
        actionName = actionName,
        requestCode = requestCode,
        appWidgetId = appWidgetId,
        providerClass = providerClass,
      )
    }

    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  }
}

/**
 * Shared off-main-thread rendering, FileProvider URI binding, haptic feedback, and ecosystem-wide
 * broadcast handling shared between [TransparentPetWidgetProvider] (2x2) and
 * [TransparentPetLargeWidgetProvider] (3x3).
 */
object TransparentWidgetSupport {

  const val ACTION_WIDGET_PET_TAP = "com.manas.livingpet.ACTION_WIDGET_PET_TAP"
  const val ACTION_WIDGET_PULSE = "com.manas.livingpet.ACTION_WIDGET_PULSE"
  const val ACTION_WIDGET_REFRESH = "com.manas.livingpet.ACTION_WIDGET_REFRESH"

  private val TRUSTED_ACTIONS =
    setOf(
      ACTION_WIDGET_PET_TAP,
      ACTION_WIDGET_PULSE,
      ACTION_WIDGET_REFRESH,
      WidgetSyncHelper.ACTION_GLOBAL_REVERT_TELEMETRY,
    )

  private val SLOT_IDS =
    intArrayOf(
      R.id.transparent_pet_frame_1,
      R.id.transparent_pet_frame_2,
      R.id.transparent_pet_frame_3,
      R.id.transparent_pet_frame_4,
      R.id.transparent_pet_frame_5,
      R.id.transparent_pet_frame_6,
    )

  private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private enum class HapticStyle {
    DOUBLE_TICK,
    SINGLE_CLICK,
    HEAVY_CLICK,
  }

  fun cancelSettleJobs(@Suppress("UNUSED_PARAMETER") appWidgetIds: IntArray) {
    // 10s resettable reaction revert is managed globally by WidgetSyncHelper
  }

  fun handleWidgetBroadcast(
    context: Context,
    intent: Intent,
    kind: WidgetKind,
    providerClass: Class<*>,
    pendingResult: android.content.BroadcastReceiver.PendingResult?,
  ) {
    if (!SecuritySanitizer.isTrustedBroadcastAction(intent, TRUSTED_ACTIONS)) {
      runCatching { pendingResult?.finish() }
      return
    }
    val appContext = context.applicationContext
    workerScope.launch {
      try {
        val instanceStore = WidgetInstanceStore.getInstance(appContext)
        val requestedId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (requestedId != AppWidgetManager.INVALID_APPWIDGET_ID) {
          instanceStore.ensureInstance(requestedId, kind)
        }

        when (intent.action) {
          ACTION_WIDGET_PET_TAP -> {
            vibrateHaptic(appContext, HapticStyle.DOUBLE_TICK)
            // Global ecosystem reaction across 3x2 + 2x2 + 3x3 + Floating Pet + Preview with 10s auto-revert
            WidgetSyncHelper.triggerGlobalReaction(appContext)
          }

          ACTION_WIDGET_PULSE -> {
            vibrateHaptic(appContext, HapticStyle.HEAVY_CLICK)
            com.manas.livingpet.sensors.BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(appContext)
            runCatching { EnvironmentMonitorService.pulseNow(appContext) }
            runCatching { PetCoordinator.getInstance(appContext).onForceThink() }
            WidgetSyncHelper.syncEntireEcosystem(appContext)
          }

          ACTION_WIDGET_REFRESH -> {
            vibrateHaptic(appContext, HapticStyle.SINGLE_CLICK)
            com.manas.livingpet.sensors.BatteryTelemetryReader.reconcileEcosystemFromStickyBattery(appContext)
            runCatching { PetCoordinator.getInstance(appContext).onForceThink() }
            runCatching { EnvironmentMonitorService.pulseNow(appContext) }
            WidgetSyncHelper.syncEntireEcosystem(appContext)
          }

          WidgetSyncHelper.ACTION_GLOBAL_REVERT_TELEMETRY -> {
            WidgetSyncHelper.handleRevertBroadcast(appContext)
          }
        }
      } catch (err: Throwable) {
        AppLogcatManager.recordError("TransparentWidget", "${kind.shortLabel} broadcast handler error", err)
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }

  fun resolveWidgetDp(
    options: Bundle?,
    defaultW: Int,
    defaultH: Int,
  ): Pair<Int, Int> {
    if (options == null) return defaultW to defaultH
    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
    val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
    val w =
      when {
        minW > 0 && maxW > 0 -> (minW + maxW) / 2
        maxW > 0 -> maxW
        minW > 0 -> minW
        else -> defaultW
      }
    val h =
      when {
        minH > 0 && maxH > 0 -> (minH + maxH) / 2
        maxH > 0 -> maxH
        minH > 0 -> minH
        else -> defaultH
      }
    return w.coerceAtLeast(32) to h.coerceAtLeast(32)
  }

  fun resolveProviderClass(kind: WidgetKind): Class<*> {
    return when (kind) {
      WidgetKind.HABITAT_3X2 -> PetWidgetProvider::class.java
      WidgetKind.TRANSPARENT_2X2 -> TransparentPetWidgetProvider::class.java
      WidgetKind.TRANSPARENT_3X3 -> TransparentPetLargeWidgetProvider::class.java
      WidgetKind.TRANSPARENT_6X5 -> TransparentPet6x5WidgetProvider::class.java
      WidgetKind.TRANSPARENT_6X6_AUTO -> TransparentPetAutoResizeWidgetProvider::class.java
    }
  }

  fun renderAndPushWidgetId(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    kind: WidgetKind,
    @Suppress("UNUSED_PARAMETER") providerClass: Class<*>,
  ) {
    val appContext = context.applicationContext
    val coordinator = PetCoordinator.getInstance(appContext)
    val store = PetStoreManager.getInstance(appContext)
    val instanceStore = WidgetInstanceStore.getInstance(appContext)
    var instance = instanceStore.ensureInstance(appWidgetId, kind)

    val liveOptions = runCatching { appWidgetManager.getAppWidgetOptions(appWidgetId) }.getOrNull()
    val hasLiveBounds =
      liveOptions != null &&
        (liveOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) > 0 ||
          liveOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) > 0)
    if (hasLiveBounds) {
      val (liveW, liveH) = resolveWidgetDp(liveOptions, kind.defaultWidthDp, kind.defaultHeightDp)
      instance = instanceStore.updateDimensionsDp(appWidgetId, kind, liveW, liveH)
    }

    val savedW = instance.widthDp
    val savedH = instance.heightDp
    val effectiveMinDp =
      if (savedW > 0 && savedH > 0) min(savedW, savedH)
      else min(kind.defaultWidthDp, kind.defaultHeightDp)
    val showCompactControls = effectiveMinDp >= 100
    val (targetW, targetH) = WidgetPetRenderer.resolveTargetDimensions(kind, savedW, savedH)

    val now = System.currentTimeMillis()
    val syncState = GlobalPetStateBus.getInstance(appContext).state.value
    val widgetAction = syncState.effectivePetAction(now)
    val widgetReaction = syncState.effectiveReactionEffect(now)
    val resolvedPetId = instance.petId ?: store.widgetActivePet.value.id
    val widgetState =
      coordinator.petState.value.copy(
        currentAction = widgetAction,
        statusLine = syncState.effectiveStatusLine(now),
      )
    val resolvedProvider = resolveProviderClass(kind)
    val dimSuffix = if (store.isQuietHoursActiveNow()) "_dim" else ""
    val emotionTag = "${syncState.effectiveEmotion(now)}_${widgetReaction.name}$dimSuffix"
    val padPx = WidgetSyncHelper.computeAdaptiveWidgetPaddingPx(appContext, kind, savedW, savedH)
    val flipIntervalMs = WidgetSyncHelper.computeEffectiveFlipIntervalMs(appContext)

    if (kind.isTransparent && appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
      try {
        val views = RemoteViews(appContext.packageName, R.layout.widget_living_pet_transparent)
        WidgetFrameCache.bindOrRenderFramesToRemoteViews(
          context = appContext,
          views = views,
          slotIds = SLOT_IDS,
          appWidgetId = appWidgetId,
          petId = resolvedPetId,
          emotionTag = emotionTag,
          widthPx = targetW,
          heightPx = targetH,
        ) {
          WidgetPetRenderer.renderFramesForContext(
            context = appContext,
            state = widgetState,
            reaction = widgetReaction,
            sizePx = min(targetW, targetH),
            transparentFullBleed = true,
            overridePetId = resolvedPetId,
            widthPx = targetW,
            heightPx = targetH,
          )
        }
        views.setViewPadding(R.id.transparent_widget_root, padPx, padPx, padPx, padPx)
        views.setInt(R.id.transparent_pet_flipper, "setFlipInterval", flipIntervalMs)
        views.setViewVisibility(
          R.id.widget_mini_controls_row,
          if (showCompactControls) View.VISIBLE else View.GONE,
        )
        bindBroadcastIntents(appContext, views, appWidgetId, resolvedProvider)
        appWidgetManager.updateAppWidget(appWidgetId, views)
        return
      } catch (err: Throwable) {
        AppLogcatManager.recordError(
          "TransparentWidget",
          "${kind.shortLabel} cache-first update failed for widgetId=$appWidgetId",
          err,
        )
      }
    }

    val frames =
      WidgetPetRenderer.renderFramesForContext(
        context = appContext,
        state = widgetState,
        reaction = widgetReaction,
        sizePx = min(targetW, targetH),
        transparentFullBleed = true,
        overridePetId = resolvedPetId,
        widthPx = targetW,
        heightPx = targetH,
      )
    pushFramesToWidgetId(
      context = appContext,
      appWidgetManager = appWidgetManager,
      appWidgetId = appWidgetId,
      kind = kind,
      providerClass = resolvedProvider,
      petId = resolvedPetId,
      emotionTag = emotionTag,
      frames = frames,
      showCompactControls = showCompactControls,
    )
  }

  fun pushFramesToWidgetId(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    kind: WidgetKind,
    providerClass: Class<*>,
    petId: String,
    emotionTag: String,
    frames: List<Bitmap>,
    showCompactControls: Boolean = true,
  ) {
    try {
      val views =
        buildRemoteViews(
          context = context,
          frames = frames,
          appWidgetId = appWidgetId,
          providerClass = providerClass,
          petId = petId,
          emotionTag = emotionTag,
          useFileProviderUris = kind.isTransparent && appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID,
          showCompactControls = showCompactControls,
        )
      appWidgetManager.updateAppWidget(appWidgetId, views)
    } catch (err: Throwable) {
      AppLogcatManager.recordError(
        "TransparentWidget",
        "${kind.shortLabel} RemoteViews push failed for widgetId=$appWidgetId",
        err,
      )
      runCatching {
        val fallbackViews = RemoteViews(context.packageName, R.layout.widget_living_pet_transparent)
        fallbackViews.setViewVisibility(
          R.id.widget_mini_controls_row,
          if (showCompactControls) View.VISIBLE else View.GONE,
        )
        bindBroadcastIntents(context, fallbackViews, appWidgetId, providerClass)
        appWidgetManager.updateAppWidget(appWidgetId, fallbackViews)
      }
    }
  }

  fun buildRemoteViews(
    context: Context,
    frames: List<Bitmap>,
    appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    providerClass: Class<*> = TransparentPetWidgetProvider::class.java,
    petId: String = PetStoreManager.BUILT_IN_PET_ID,
    emotionTag: String = PetAction.IDLE.name,
    useFileProviderUris: Boolean = false,
    showCompactControls: Boolean = true,
  ): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_living_pet_transparent)
    val validFrames = frames.filter { !it.isRecycled && it.width > 0 && it.height > 0 }
    if (validFrames.isNotEmpty()) {
      val firstW = validFrames.first().width.coerceAtLeast(32)
      val firstH = validFrames.first().height.coerceAtLeast(32)
      if (useFileProviderUris && appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
        WidgetFrameCache.bindOrRenderFramesToRemoteViews(
          context = context,
          views = views,
          slotIds = SLOT_IDS,
          appWidgetId = appWidgetId,
          petId = petId,
          emotionTag = emotionTag,
          widthPx = firstW,
          heightPx = firstH,
          frameCount = validFrames.size,
        ) { validFrames }
      } else {
        val safeBitmaps = WidgetFrameCache.downscaleAspectForBinderFallback(validFrames, WidgetPetRenderer.FRAME_SIZE_PX)
        if (safeBitmaps.isNotEmpty()) {
          for (i in SLOT_IDS.indices) {
            views.setImageViewBitmap(SLOT_IDS[i], safeBitmaps[i % safeBitmaps.size])
          }
        }
      }
    }
    val padPx = WidgetSyncHelper.computeAdaptiveWidgetPaddingPx(context, WidgetKind.TRANSPARENT_2X2)
    views.setViewPadding(R.id.transparent_widget_root, padPx, padPx, padPx, padPx)
    views.setInt(
      R.id.transparent_pet_flipper,
      "setFlipInterval",
      WidgetSyncHelper.computeEffectiveFlipIntervalMs(context),
    )
    views.setViewVisibility(
      R.id.widget_mini_controls_row,
      if (showCompactControls) View.VISIBLE else View.GONE,
    )
    bindBroadcastIntents(context, views, appWidgetId, providerClass)
    return views
  }

  private fun bindBroadcastIntents(
    context: Context,
    views: RemoteViews,
    appWidgetId: Int,
    providerClass: Class<*>,
  ) {
    val safeId = if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) 20 else appWidgetId
    val tapIntent =
      buildActionPendingIntent(
        context = context,
        actionName = ACTION_WIDGET_PET_TAP,
        requestCode = safeId * 10 + 1,
        appWidgetId = appWidgetId,
        providerClass = providerClass,
      )
    val pulseIntent =
      buildActionPendingIntent(
        context = context,
        actionName = ACTION_WIDGET_PULSE,
        requestCode = safeId * 10 + 2,
        appWidgetId = appWidgetId,
        providerClass = providerClass,
      )
    val refreshIntent =
      buildActionPendingIntent(
        context = context,
        actionName = ACTION_WIDGET_REFRESH,
        requestCode = safeId * 10 + 3,
        appWidgetId = appWidgetId,
        providerClass = providerClass,
      )

    // Pet & control clicks are strictly broadcast-based (never open MainActivity)
    views.setOnClickPendingIntent(R.id.transparent_pet_flipper, tapIntent)
    views.setOnClickPendingIntent(R.id.transparent_pet_tap_target, tapIntent)
    views.setOnClickPendingIntent(R.id.transparent_btn_pulse, pulseIntent)
    views.setOnClickPendingIntent(R.id.transparent_btn_refresh, refreshIntent)
  }

  fun buildActionPendingIntent(
    context: Context,
    actionName: String,
    requestCode: Int,
    appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    providerClass: Class<*> = TransparentPetWidgetProvider::class.java,
  ): PendingIntent {
    val intent =
      Intent(context, providerClass).apply {
        action = actionName
        data = Uri.parse("livingpet://widget/${providerClass.simpleName}/$appWidgetId/$actionName")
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

  private fun vibrateHaptic(context: Context, style: HapticStyle) {
    runCatching {
      if (!PetStoreManager.getInstance(context).hapticFeedbackEnabled.value) return
      val vibratorManager =
        context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
      val vibrator = vibratorManager.defaultVibrator
      if (!vibrator.hasVibrator()) return
      val effect =
        when (style) {
          HapticStyle.DOUBLE_TICK ->
            VibrationEffect.createWaveform(
              longArrayOf(0L, 18L, 45L, 22L),
              intArrayOf(0, 110, 0, 140),
              -1,
            )
          HapticStyle.SINGLE_CLICK ->
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
          HapticStyle.HEAVY_CLICK ->
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        }
      vibrator.vibrate(effect)
    }
  }
}
