// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.DeviceHealthGuard
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.WidgetFrameLimits
import com.manas.livingpet.store.PetStoreManager

/**
 * Maintains live 6-frame active windows for the 3x2 Habitat widget (and in-app preview) AND
 * dispatches per-widget HD updates (192x192 FileProvider for 2x2 Transparent, 256x256 FileProvider
 * for 3x3 Transparent) off the main thread (`Dispatchers.Default`), performing cancellable 1-by-1
 * rolling transitions ("one out, one in", 220ms per slot) whenever global state or pet changes.
 */
object WidgetRollingMorphEngine {

  const val STEP_INTERVAL_MS = WidgetFrameLimits.FLIP_INTERVAL_MS

  private val morphScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val windowLock = Any()

  private val currentWindow: MutableList<Bitmap> = mutableListOf()
  private val transparentWindow: MutableList<Bitmap> = mutableListOf()
  private var currentPetId: String? = null
  private var currentTargetKey: String? = null
  private var transitionJob: Job? = null

  private val _rollingStepStatus = MutableStateFlow("Steady: IDLE (6 frames)")
  val rollingStepStatus: StateFlow<String> = _rollingStepStatus.asStateFlow()

  private val _currentWindowFrames = MutableStateFlow<List<Bitmap>>(emptyList())
  val currentWindowFrames: StateFlow<List<Bitmap>> = _currentWindowFrames.asStateFlow()

  private val _activeWindowPetId = MutableStateFlow<String?>(null)
  val activeWindowPetId: StateFlow<String?> = _activeWindowPetId.asStateFlow()

  fun getSnapshotWindow(): List<Bitmap> = synchronized(windowLock) { currentWindow.toList() }

  fun getTransparentSnapshotWindow(): List<Bitmap> =
    synchronized(windowLock) { transparentWindow.toList() }

  fun seedTransparentWindow(frames: List<Bitmap>, label: String = "IDLE") {
    if (frames.isEmpty()) return
    synchronized(windowLock) {
      transparentWindow.clear()
      transparentWindow.addAll(frames)
      if (_rollingStepStatus.value.isBlank()) {
        _rollingStepStatus.value = "Steady: $label (${frames.size} frames)"
      }
    }
  }

  fun pauseForScreenOff() {
    transitionJob?.cancel()
    transitionJob = null
    _rollingStepStatus.value = "Paused: Screen Off (battery saver)"
  }

  /**
   * Dispatches off-main-thread rendering (`Dispatchers.Default`) for all active home-screen widgets
   * (3x2 Habitat 144px + 2x2 Transparent 192px + 3x3 Transparent 256px) and runs the 1-by-1 rolling
   * transition when state/pet changes.
   */
  fun onTargetStateChanged(
    context: Context,
    state: PetStateVector,
    snapshot: EnvironmentSnapshot?,
    reaction: PetReactionEffect,
    forceMorph: Boolean = false,
    syncTransparentToo: Boolean = true,
  ) {
    val appContext = context.applicationContext
    val isScreenOn =
      runCatching {
        (appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
      }.getOrDefault(true)
    if (!isScreenOn && !forceMorph) {
      pauseForScreenOff()
      return
    }
    if (DeviceHealthGuard.isLowMemoryOrHighThermal(appContext) ||
      (!forceMorph && DeviceHealthGuard.isWithinBootGracePeriod(appContext))
    ) {
      _rollingStepStatus.value = "Throttled: Startup/Health conservation"
      return
    }
    transitionJob?.cancel()
    transitionJob =
      morphScope.launch {
        runCatching {
          val store = PetStoreManager.getInstance(appContext)
          val initialPet = store.widgetActivePet.value
          if (initialPet.isRivPet || (!initialPet.isBuiltIn && initialPet.neonSpec == null)) {
            store.fallbackWidgetToBuiltInCat("Unsupported Widget pet reset to Neon Cyber Cat.")
          }

          val targetFrames =
            runCatching {
              WidgetPetRenderer.renderFramesForContext(
                context = appContext,
                state = state,
                reaction = reaction,
                sizePx = WidgetPetRenderer.FRAME_SIZE_PX,
                transparentFullBleed = false,
              )
            }.getOrElse {
              WidgetPetRenderer.renderFrames(
                state = state,
                reaction = reaction,
                sizePx = WidgetPetRenderer.FRAME_SIZE_PX,
                petId = PetStoreManager.BUILT_IN_PET_ID,
                transparentFullBleed = false,
              )
            }
          if (targetFrames.isEmpty()) return@launch

          val activePetAfterRender = store.widgetActivePet.value
          val emotionLabel =
            when (reaction) {
              PetReactionEffect.HEAD_PAT -> "PURR"
              PetReactionEffect.BODY_POKE -> "BOING"
              PetReactionEffect.FEED -> "NOM"
              PetReactionEffect.NONE -> state.currentAction.name
            }
          val newKey = "${activePetAfterRender.id}_${state.currentAction.name}_${reaction.name}"

          val shouldMorph: Boolean
          val immediateWindow: List<Bitmap>
          synchronized(windowLock) {
            if (currentWindow.isEmpty()) {
              currentWindow.addAll(targetFrames)
              currentPetId = activePetAfterRender.id
              currentTargetKey = newKey
              _activeWindowPetId.value = activePetAfterRender.id
              _currentWindowFrames.value = currentWindow.toList()
              _rollingStepStatus.value = "Steady: $emotionLabel (${currentWindow.size} frames)"
              immediateWindow = currentWindow.toList()
              shouldMorph = false
            } else if (!forceMorph && newKey == currentTargetKey && currentWindow.size == targetFrames.size) {
              immediateWindow = currentWindow.toList()
              shouldMorph = false
            } else {
              normalizeWindowSizeLocked(currentWindow, targetFrames.size, targetFrames)
              currentPetId = activePetAfterRender.id
              currentTargetKey = newKey
              _activeWindowPetId.value = activePetAfterRender.id
              immediateWindow = currentWindow.toList()
              shouldMorph = true
            }
          }

          // Update every placed 2x2 (192x192) & 3x3 (256x256) transparent widget when requested
          if (syncTransparentToo) {
            syncAllTransparentWidgetInstances(appContext)
          }

          if (!shouldMorph) {
            PetWidgetProvider.applyRenderedFramesToWidgets(
              context = appContext,
              frames = immediateWindow,
              state = state,
              snapshot = snapshot,
              reaction = reaction,
            )
            return@launch
          }

          executeRollingMorph(
            targetFrames = targetFrames,
            emotionLabel = emotionLabel,
            stepDelayMs = STEP_INTERVAL_MS,
          ) { updatedWindow, _, _ ->
            PetWidgetProvider.applyRenderedFramesToWidgets(
              context = appContext,
              frames = updatedWindow,
              state = state,
              snapshot = snapshot,
              reaction = reaction,
            )
          }
        }
      }
  }

  private fun syncAllTransparentWidgetInstances(context: Context) {
    runCatching {
      val manager = AppWidgetManager.getInstance(context)
      val ids2x2 = WidgetSyncHelper.getTransparentWidgetIds(context)
      val ids3x3 = WidgetSyncHelper.getLargeTransparentWidgetIds(context)
      if (ids2x2.isEmpty() && ids3x3.isEmpty()) return

      ids2x2.forEach { id ->
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = context,
          appWidgetManager = manager,
          appWidgetId = id,
          kind = WidgetKind.TRANSPARENT_2X2,
          providerClass = TransparentPetWidgetProvider::class.java,
        )
      }
      ids3x3.forEach { id ->
        TransparentWidgetSupport.renderAndPushWidgetId(
          context = context,
          appWidgetManager = manager,
          appWidgetId = id,
          kind = WidgetKind.TRANSPARENT_3X3,
          providerClass = TransparentPetLargeWidgetProvider::class.java,
        )
      }
    }
  }

  /**
   * Executes the cancellable 1-by-1 rolling replacement loop across `0 until targetFrames.size`,
   * updating ONLY `currentWindow[i]` at each step and invoking [onStepApplied].
   */
  suspend fun executeRollingMorph(
    targetFrames: List<Bitmap>,
    emotionLabel: String,
    stepDelayMs: Long = STEP_INTERVAL_MS,
    onStepApplied: suspend (updatedWindow: List<Bitmap>, stepIndex: Int, totalSteps: Int) -> Unit = { _, _, _ -> },
  ) {
    if (targetFrames.isEmpty()) return
    val totalSteps = targetFrames.size
    synchronized(windowLock) {
      normalizeWindowSizeLocked(currentWindow, totalSteps, targetFrames)
    }

    for (i in 0 until totalSteps) {
      kotlinx.coroutines.currentCoroutineContext().ensureActive()
      val updatedSnapshot =
        synchronized(windowLock) {
          if (i < currentWindow.size) {
            currentWindow[i] = targetFrames[i]
          }
          currentWindow.toList()
        }
      _currentWindowFrames.value = updatedSnapshot
      _rollingStepStatus.value = "Morphing $emotionLabel: slot ${i + 1}/$totalSteps"
      onStepApplied(updatedSnapshot, i, totalSteps)
      if (i < totalSteps - 1 && stepDelayMs > 0L) {
        delay(stepDelayMs)
      }
    }

    kotlinx.coroutines.currentCoroutineContext().ensureActive()
    _rollingStepStatus.value = "Steady: $emotionLabel ($totalSteps frames)"
  }

  fun seedWindowForTest(frames: List<Bitmap>, petId: String = PetStoreManager.BUILT_IN_PET_ID, label: String = "IDLE") {
    synchronized(windowLock) {
      transitionJob?.cancel()
      currentWindow.clear()
      currentWindow.addAll(frames)
      currentPetId = petId
      currentTargetKey = "${petId}_${label}_NONE"
      _activeWindowPetId.value = petId
      _currentWindowFrames.value = currentWindow.toList()
      _rollingStepStatus.value = "Steady: $label (${currentWindow.size} frames)"
    }
  }

  private fun normalizeWindowSizeLocked(
    targetWindow: MutableList<Bitmap>,
    desiredSize: Int,
    fallbackSeed: List<Bitmap>,
  ) {
    if (desiredSize <= 0) return
    if (targetWindow.isEmpty()) {
      for (i in 0 until desiredSize) {
        targetWindow.add(fallbackSeed[i % fallbackSeed.size])
      }
      return
    }
    while (targetWindow.size < desiredSize) {
      targetWindow.add(targetWindow.last())
    }
    while (targetWindow.size > desiredSize) {
      targetWindow.removeAt(targetWindow.lastIndex)
    }
  }
}
