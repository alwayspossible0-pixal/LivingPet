/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Widget / Free Auto-Resize (1x1–6x6) Transparent Provider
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
 * Powered by ALWAYS POSSIBLE — Free Auto-Resize (1x1–6x6) Transparent Home Screen Widget Provider.
 * Dynamically adapts canvas aspect ratio from 1x1 (192x192) and 1x2/2x1 (128x256 / 256x128)
 * up to 6x6 (512x512) with 32px step bucketing, instant multi-resolution FileProvider cache hits,
 * auto-hiding compact controls below 100dp, and synchronized ecosystem tap reactions.
 */
class TransparentPetAutoResizeWidgetProvider : AppWidgetProvider() {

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
              defaultW = WidgetKind.TRANSPARENT_6X6_AUTO.defaultWidthDp,
              defaultH = WidgetKind.TRANSPARENT_6X6_AUTO.defaultHeightDp,
            )
          instanceStore.updateDimensionsDp(widgetId, WidgetKind.TRANSPARENT_6X6_AUTO, wDp, hDp)
          TransparentWidgetSupport.renderAndPushWidgetId(
            context = appContext,
            appWidgetManager = appWidgetManager,
            appWidgetId = widgetId,
            kind = WidgetKind.TRANSPARENT_6X6_AUTO,
            providerClass = TransparentPetAutoResizeWidgetProvider::class.java,
          )
        }
      } catch (err: Throwable) {
        AppLogcatManager.recordError("TransparentAutoWidget", "Auto-resize onUpdate render failed", err)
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
            defaultW = WidgetKind.TRANSPARENT_6X6_AUTO.defaultWidthDp,
            defaultH = WidgetKind.TRANSPARENT_6X6_AUTO.defaultHeightDp,
          )
        WidgetInstanceStore.getInstance(appContext).updateDimensionsDp(
          appWidgetId = appWidgetId,
          kind = WidgetKind.TRANSPARENT_6X6_AUTO,
          widthDp = wDp,
          heightDp = hDp,
        )
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = appContext,
          appWidgetManager = appWidgetManager,
          appWidgetId = appWidgetId,
          kind = WidgetKind.TRANSPARENT_6X6_AUTO,
          providerClass = TransparentPetAutoResizeWidgetProvider::class.java,
        )
      } catch (err: Throwable) {
        AppLogcatManager.recordError("TransparentAutoWidget", "Auto-resize options change failed", err)
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    runCatching { BootDeferredSyncWorker.scheduleWidgetWarmup(context) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("TransparentAutoWidget", "Deferred warmup schedule skipped: ${err.message}")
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
        kind = WidgetKind.TRANSPARENT_6X6_AUTO,
        providerClass = TransparentPetAutoResizeWidgetProvider::class.java,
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
        providerClass = TransparentPetAutoResizeWidgetProvider::class.java,
        petId = petId,
        emotionTag = emotionTag,
        useFileProviderUris = useFileProviderUris,
        showCompactControls = showCompactControls,
      )
    }
  }
}
