/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Widget / 3x3 Large Transparent Full-Bleed Tap-to-React Provider (256x256 HD FileProvider)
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
 * Powered by ALWAYS POSSIBLE — 3x3 Large Transparent Full-Bleed Home Screen Widget Provider.
 * Renders crisp 256x256 ARGB_8888 PNG frames via FileProvider URIs (with 144x144 inline bitmap
 * fallback), owns independent per-widget pet & reaction state, and never opens MainActivity on tap.
 */
class TransparentPetLargeWidgetProvider : AppWidgetProvider() {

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
          instanceStore.ensureInstance(widgetId, WidgetKind.TRANSPARENT_3X3)
          TransparentWidgetSupport.renderAndPushWidgetId(
            context = appContext,
            appWidgetManager = appWidgetManager,
            appWidgetId = widgetId,
            kind = WidgetKind.TRANSPARENT_3X3,
            providerClass = TransparentPetLargeWidgetProvider::class.java,
          )
        }
      } catch (err: Throwable) {
        AppLogcatManager.recordError("TransparentLargeWidget", "3x3 onUpdate render failed", err)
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
            defaultW = WidgetKind.TRANSPARENT_3X3.defaultWidthDp,
            defaultH = WidgetKind.TRANSPARENT_3X3.defaultHeightDp,
          )
        WidgetInstanceStore.getInstance(appContext).updateDimensionsDp(
          appWidgetId = appWidgetId,
          kind = WidgetKind.TRANSPARENT_3X3,
          widthDp = wDp,
          heightDp = hDp,
        )
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = appContext,
          appWidgetManager = appWidgetManager,
          appWidgetId = appWidgetId,
          kind = WidgetKind.TRANSPARENT_3X3,
          providerClass = TransparentPetLargeWidgetProvider::class.java,
        )
      } catch (err: Throwable) {
        AppLogcatManager.recordError("TransparentLargeWidget", "3x3 resize render failed", err)
      } finally {
        runCatching { pendingResult?.finish() }
      }
    }
  }

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    runCatching { BootDeferredSyncWorker.scheduleWidgetWarmup(context) }
      .onFailure { err ->
        AppLogcatManager.recordWarn("TransparentLargeWidget", "Deferred warmup schedule skipped: ${err.message}")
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
        kind = WidgetKind.TRANSPARENT_3X3,
        providerClass = TransparentPetLargeWidgetProvider::class.java,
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
    ): RemoteViews {
      return TransparentWidgetSupport.buildRemoteViews(
        context = context,
        frames = frames,
        appWidgetId = appWidgetId,
        providerClass = TransparentPetLargeWidgetProvider::class.java,
        petId = petId,
        emotionTag = emotionTag,
        useFileProviderUris = useFileProviderUris,
      )
    }
  }
}
