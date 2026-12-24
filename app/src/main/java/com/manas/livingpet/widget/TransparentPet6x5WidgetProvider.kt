/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Widget / 6x5 Transparent Iron Man & Neon Showcase Provider
 */
package com.manas.livingpet.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.sensors.BootDeferredSyncWorker
import com.manas.livingpet.store.PetStoreManager

/**
 * Powered by ALWAYS POSSIBLE — 6x5 Transparent Showcase Home Screen Widget Provider.
 * Features Dynamic Bounding-Box Fill (up to 512px rectangular ARGB_8888 PNGs), shared
 * multi-resolution FileProvider caching, auto-hiding compact controls below 100dp,
 * synchronized ecosystem tap reactions, and zero MainActivity launch on tap.
 */
class TransparentPet6x5WidgetProvider : AppWidgetProvider() {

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
          val options = runCatching { appWidgetManager.getAppWidgetOptions(widgetId) }.getOrNull()
          val (wDp, hDp) =
            TransparentWidgetSupport.resolveWidgetDp(
              options = options,
              defaultW = WidgetKind.TRANSPARENT_6X5.defaultWidthDp,
              defaultH = WidgetKind.TRANSPARENT_6X5.defaultHeightDp,
            )
          instanceStore.updateDimensionsDp(widgetId, WidgetKind.TRANSPARENT_6X5, wDp, hDp)
          TransparentWidgetSupport.renderAndPushWidgetId(
            context = appContext,
            appWidgetManager = appWidgetManager,
            appWidgetId = widgetId,
            kind = WidgetKind.TRANSPARENT_6X5,
            providerClass = TransparentPet6x5WidgetProvider::class.java,
          )
        }
      } catch (err: Throwable) {
        AppLogcatManager.recordError("Transparent6x5Widget", "6x5 onUpdate render failed", err)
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
            defaultW = WidgetKind.TRANSPARENT_6X5.defaultWidthDp,
            defaultH = WidgetKind.TRANSPARENT_6X5.defaultHeightDp,
          )
        WidgetInstanceStore.getInstance(appContext).updateDimensionsDp(
          appWidgetId = appWidgetId,
          kind = WidgetKind.TRANSPARENT_6X5,
          widthDp = wDp,
          heightDp = hDp,
        )
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = appContext,
          appWidgetManager = appWidgetManager,
          appWidgetId = appWidgetId,
          kind = WidgetKind.TRANSPARENT_6X5,
          providerClass = TransparentPet6x5WidgetProvider::class.java,
        )
      } catch (err: Throwable) {
        AppLogcatManager.recordError("Transparent6x5Widget", "6x5 resize render failed", err)
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    runCatching { BootDeferredSyncWorker.scheduleWidgetWarmup(context) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("Transparent6x5Widget", "Deferred warmup schedule skipped: ${err.message}")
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
        kind = WidgetKind.TRANSPARENT_6X5,
        providerClass = TransparentPet6x5WidgetProvider::class.java,
        pendingResult = runCatching { goAsync() }.getOrNull(),
      )
    }
  }

  companion object {
    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    internal fun buildRemoteViews(
      context: Context,
      frames: List<Bitmap>,
      appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
      petId: String = PetStoreManager.BUILT_IN_PET_ID,
      emotionTag: String = PetAction.IDLE.name,
      useFileProviderUris: Boolean = true,
      showCompactControls: Boolean = true,
    ): RemoteViews {
      return TransparentWidgetSupport.buildRemoteViews(
        context = context,
        frames = frames,
        appWidgetId = appWidgetId,
        providerClass = TransparentPet6x5WidgetProvider::class.java,
        petId = petId,
        emotionTag = emotionTag,
        useFileProviderUris = useFileProviderUris,
        showCompactControls = showCompactControls,
      )
    }
  }
}
