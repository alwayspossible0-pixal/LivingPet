/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: State & Domain / Pet Coordinator & Global Sync Integration
 */
package com.manas.livingpet.brain

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.GlobalPetSyncState
import com.manas.livingpet.core.HomeostasisEngine
import com.manas.livingpet.core.NeedleDecision
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetInteraction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.memory.HabitDatabase
import com.manas.livingpet.memory.HabitEntry
import com.manas.livingpet.memory.HabitMemoryManager
import com.manas.livingpet.memory.HabitMemorySnapshot
import com.manas.livingpet.memory.LocalHabitEngine
import com.manas.livingpet.sensors.RootSysfsReader
import com.manas.livingpet.widget.WidgetRollingMorphEngine
import com.manas.livingpet.widget.WidgetSyncHelper

enum class PetReactionEffect {
  NONE,
  HEAD_PAT,
  BODY_POKE,
  FEED,
}

@Serializable
data class BrainLogEntry(
  val timestampMs: Long,
  val engine: String,
  val latencyMs: Long = 0L,
  val promptJson: String,
  val decisionJson: String,
  val action: PetAction,
  val habitMatchNote: String? = null,
)

data class RiveInspectionInfo(
  val activePetId: String = "builtin_cyber_cat",
  val activePetName: String = "Neon Cyber Cat",
  val hasRiveResource: Boolean = false,
  val artboardName: String = "-",
  val stateMachineName: String = "-",
  val animationName: String = "-",
  val inputNames: List<String> = emptyList(),
)

class PetCoordinator private constructor(context: Context) {

  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  val homeostasisEngine = HomeostasisEngine.getInstance(appContext)
  val globalStateBus = GlobalPetStateBus.getInstance(appContext)
  val sysfsReader = RootSysfsReader(appContext)
  val modelManager = CactusModelManager.getInstance(appContext)
  val petStore = com.manas.livingpet.store.PetStoreManager.getInstance(appContext)
  private val fallbackBrain = DeterministicFallbackBrain()
  private val cactusBrain =
    CactusDaemonBrain(
      context = appContext,
      modelManager = modelManager,
      fallbackBrain = fallbackBrain,
      cloudKeyProvider = { petStore.getGeminiApiKey() to petStore.getGroqApiKey() },
    )
  private val habitDatabase = HabitDatabase.getInstance(appContext)
  val habitMemory = HabitMemoryManager(habitDatabase)
  val habitEngine = LocalHabitEngine.getInstance(appContext)

  val petState: StateFlow<PetStateVector> = homeostasisEngine.state
  val globalSyncState: StateFlow<GlobalPetSyncState> = globalStateBus.state
  val lastSnapshot: StateFlow<EnvironmentSnapshot?> = homeostasisEngine.lastSnapshot
  val recentHabits: Flow<List<HabitEntry>> = habitMemory.observeRecentHabits(25)
  val habitMemorySnapshot: StateFlow<HabitMemorySnapshot> = habitEngine.snapshot
  val cactusDiagnostics: StateFlow<CactusDiagnostics> = cactusBrain.diagnostics
  val cactusDiagnosticsText: StateFlow<String> = cactusBrain.diagnosticsText

  private val _activeEngineLabel = MutableStateFlow(cactusBrain.engineName)
  val activeEngineLabel: StateFlow<String> = _activeEngineLabel.asStateFlow()

  private val _brainLogs = MutableStateFlow<List<BrainLogEntry>>(emptyList())
  val brainLogs: StateFlow<List<BrainLogEntry>> = _brainLogs.asStateFlow()

  private val _activeReaction = MutableStateFlow(PetReactionEffect.NONE)
  val activeReaction: StateFlow<PetReactionEffect> = _activeReaction.asStateFlow()

  private val _riveInfo = MutableStateFlow(RiveInspectionInfo())
  val riveInfo: StateFlow<RiveInspectionInfo> = _riveInfo.asStateFlow()

  val rollingStepStatus: StateFlow<String> = WidgetRollingMorphEngine.rollingStepStatus
  val rollingWindowFrames: StateFlow<List<android.graphics.Bitmap>> = WidgetRollingMorphEngine.currentWindowFrames

  private val inFlightEmotionKeys = ConcurrentHashMap.newKeySet<String>()

  init {
    scope.launch(Dispatchers.IO) {
      val status = modelManager.verifyReadiness()
      _activeEngineLabel.value =
        if (status.isReady) CactusDaemonBrain.ENGINE_NEEDLE_3 else DeterministicFallbackBrain.ENGINE_FALLBACK
    }
  }

  fun updateRiveInspection(info: RiveInspectionInfo) {
    _riveInfo.value = info
  }

  fun refreshEngineLabel() {
    val healthy = cactusBrain.refreshDiagnosticsIfDaemonHealthy()
    _activeEngineLabel.value =
      if (modelManager.status.value.isReady || healthy) CactusDaemonBrain.ENGINE_NEEDLE_3
      else DeterministicFallbackBrain.ENGINE_FALLBACK
  }

  suspend fun restartAndTestDaemon(): BrainEvaluation {
    val snapshot = buildLiveSnapshot()
    val eval = cactusBrain.restartAndTestDaemon(snapshot, homeostasisEngine.state.value)
    val finalState = homeostasisEngine.applyDecision(eval.decision)
    _activeEngineLabel.value = eval.engineUsed
    globalStateBus.updateTelemetry(
      telemetryEmotion = finalState.currentAction.name,
      batteryPct = snapshot.bat,
      tempC = snapshot.tempC,
      isCharging = snapshot.chg,
      chargeWatts = snapshot.chargeWatts,
      statusLine = finalState.statusLine,
    )
    appendBrainLog(
      BrainLogEntry(
        timestampMs = System.currentTimeMillis(),
        engine = eval.engineUsed,
        latencyMs = eval.latencyMs,
        promptJson = eval.promptUsed,
        decisionJson = eval.rawOutput,
        action = finalState.currentAction,
        habitMatchNote = "Daemon test",
      ),
    )
    maybeGenerateMissingEmotionFramesAsync(finalState.currentAction, snapshot)
    scope.launch(Dispatchers.Main) {
      WidgetSyncHelper.syncEntireEcosystem(appContext)
    }
    return eval
  }

  /**
   * Tier 1 instant touch reaction (<16ms, zero LLM call) synchronized across the entire
   * Living Pet ecosystem with a resettable 10-second telemetry auto-revert.
   */
  fun onHeadPat(): PetStateVector {
    homeostasisEngine.interact(PetInteraction.PET)
    recordLocalHabitInteraction("HEAD_PAT")
    WidgetSyncHelper.triggerGlobalReaction(
      context = appContext,
      reactionEmotion = "LOVE",
      effect = PetReactionEffect.HEAD_PAT,
      statusLine = "Love resonance! Affection link boosted.",
    )
    return homeostasisEngine.state.value
  }

  /**
   * Tier 1 instant touch reaction (<16ms, zero LLM call) synchronized across the entire
   * Living Pet ecosystem with a resettable 10-second telemetry auto-revert.
   */
  fun onBodyPoke(): PetStateVector {
    homeostasisEngine.interact(PetInteraction.PLAY)
    recordLocalHabitInteraction("BODY_POKE")
    WidgetSyncHelper.triggerGlobalReaction(
      context = appContext,
      reactionEmotion = "EXCITED",
      effect = PetReactionEffect.BODY_POKE,
      statusLine = "Excited surge! Neon agility sparking.",
    )
    return homeostasisEngine.state.value
  }

  /**
   * Tier 1 instant touch reaction (<16ms, zero LLM call) synchronized across the entire
   * Living Pet ecosystem with a resettable 10-second telemetry auto-revert.
   */
  fun onFeed(): PetStateVector {
    homeostasisEngine.interact(PetInteraction.FEED)
    recordLocalHabitInteraction("FEED")
    WidgetSyncHelper.triggerGlobalReaction(
      context = appContext,
      reactionEmotion = "PLAYFUL",
      effect = PetReactionEffect.FEED,
      statusLine = "Playful feast! Absorbing energy packet.",
    )
    return homeostasisEngine.state.value
  }

  /**
   * Interactive widget/floating tap reaction cycling through HAPPY, EXCITED, PLAYFUL, LOVE,
   * ATTITUDE, SURPRISED across ALL widgets + Floating Pet + Preview with a 10s auto-revert.
   */
  fun onTransparentWidgetTap(): Pair<PetStateVector, PetReactionEffect> {
    recordLocalHabitInteraction("WIDGET_TAP")
    val syncState = WidgetSyncHelper.triggerGlobalReaction(appContext)
    return Pair(homeostasisEngine.state.value, syncState.effectiveReactionEffect())
  }

  private fun recordLocalHabitInteraction(kind: String) {
    val batPct = globalStateBus.state.value.batteryPct
    scope.launch(Dispatchers.IO) {
      val updated = habitEngine.recordInteraction(interactionKind = kind, batteryPct = batPct)
      globalStateBus.updateHabitSummary(
        streakDays = updated.interactionStreakDays,
        auraBoost = updated.auraBoostLevel,
        habitHint = updated.moodHint ?: updated.dominantPatternLabel,
      )
    }
  }

  /**
   * Called by [WidgetSyncHelper.triggerGlobalReaction] so [petState] and [activeReaction] remain
   * aligned with [GlobalPetStateBus].
   */
  fun applyExternalGlobalReaction(
    action: PetAction,
    effect: PetReactionEffect,
    statusLine: String,
    deltaEnergy: Float = 0f,
    deltaAffection: Float = 0.04f,
    intensity: Float = 0.88f,
  ): PetStateVector {
    val decision =
      NeedleDecision(
        act = action,
        dE = deltaEnergy,
        dA = deltaAffection,
        int = intensity,
        line = statusLine,
      )
    val updated = homeostasisEngine.applyDecision(decision)
    _activeReaction.value = effect
    maybeGenerateMissingEmotionFramesAsync(updated.currentAction, homeostasisEngine.lastSnapshot.value)
    return updated
  }

  /**
   * Called by [WidgetSyncHelper.handleRevertBroadcast] when the 10-second reaction window expires.
   */
  fun onGlobalReactionExpired(
    telemetryAction: PetAction,
    telemetryStatusLine: String,
  ): PetStateVector {
    _activeReaction.value = PetReactionEffect.NONE
    return homeostasisEngine.restoreTelemetryState(
      telemetryAction = telemetryAction,
      telemetryStatusLine = telemetryStatusLine,
    )
  }

  fun onForceThink(overrideSnapshot: EnvironmentSnapshot? = null) {
    scope.launch(Dispatchers.IO) {
      val snapshot = overrideSnapshot ?: buildLiveSnapshot()
      onEnvironmentSnapshot(snapshot, isExplicitUserAction = true)
    }
  }

  suspend fun onEnvironmentSnapshot(
    snapshot: EnvironmentSnapshot,
    isExplicitUserAction: Boolean = false,
  ): PetStateVector {
    val homeoState = homeostasisEngine.updateFromEnvironment(snapshot)
    val habitMatch = habitMemory.findClosestHabit(snapshot, cactusBrain)
    val habitHint =
      habitMatch?.let {
        String.format(
          java.util.Locale.US,
          "%.0f%% match: %s",
          it.similarity * 100f,
          it.entry.dominantMood,
        )
      }

    val evaluation =
      cactusBrain.decideWithMode(
        snapshot = snapshot,
        state = homeoState,
        habitHint = habitHint,
        isBackgroundTick = !isExplicitUserAction,
      )
    val habitMem =
      habitEngine.recordChargingSample(
        isCharging = snapshot.chg,
        batteryPct = snapshot.bat,
        chargeWatts = snapshot.chargeWatts,
      )
    val (adjustedAction, adjustedHabitNote) =
      habitEngine.applySubtleMoodAdjustment(
        baseAction = evaluation.decision.act,
        isCharging = snapshot.chg,
        batteryPct = snapshot.bat,
      )
    val finalDecision =
      if (adjustedAction != evaluation.decision.act) {
        val suffix = adjustedHabitNote ?: habitMem.moodHint ?: habitMem.dominantPatternLabel
        evaluation.decision.copy(
          act = adjustedAction,
          line = "${evaluation.decision.line} · $suffix",
        )
      } else {
        evaluation.decision
      }
    val finalState = homeostasisEngine.applyDecision(finalDecision)

    globalStateBus.updateHabitSummary(
      streakDays = habitMem.interactionStreakDays,
      auraBoost = habitMem.auraBoostLevel,
      habitHint = habitMem.moodHint ?: habitMem.dominantPatternLabel,
    )

    val syncState =
      globalStateBus.updateTelemetry(
        telemetryEmotion = finalState.currentAction.name,
        batteryPct = snapshot.bat,
        tempC = snapshot.tempC,
        isCharging = snapshot.chg,
        chargeWatts = snapshot.chargeWatts,
        statusLine = finalState.statusLine,
      )

    // Preserve any active 10-second tap reaction visually while live metrics update underneath
    if (syncState.isReactionActive()) {
      homeostasisEngine.restoreTelemetryState(
        telemetryAction = syncState.effectivePetAction(),
        telemetryStatusLine = syncState.effectiveStatusLine(),
      )
    } else {
      _activeReaction.value = PetReactionEffect.NONE
    }

    habitMemory.recordHourlySummaryIfDue(
      snapshot = snapshot,
      mood = finalState.currentAction,
      brain = cactusBrain,
    )

    val healthyAfter = cactusBrain.diagnostics.value.daemonAlive || cactusBrain.refreshDiagnosticsIfDaemonHealthy()
    _activeEngineLabel.value =
      if (evaluation.engineUsed == CactusDaemonBrain.ENGINE_NEEDLE_3 || healthyAfter) {
        CactusDaemonBrain.ENGINE_NEEDLE_3
      } else {
        evaluation.engineUsed
      }
    appendBrainLog(
      BrainLogEntry(
        timestampMs = System.currentTimeMillis(),
        engine = evaluation.engineUsed,
        latencyMs = evaluation.latencyMs,
        promptJson = evaluation.promptUsed,
        decisionJson = evaluation.rawOutput,
        action = finalState.currentAction,
        habitMatchNote = habitHint,
      ),
    )

    maybeGenerateMissingEmotionFramesAsync(syncState.effectivePetAction(), snapshot)
    scope.launch(Dispatchers.Main) {
      WidgetSyncHelper.syncEntireEcosystem(appContext)
    }
    return finalState
  }

  fun ensureMissingEmotionForCurrentState() {
    maybeGenerateMissingEmotionFramesAsync(
      emotion = globalStateBus.state.value.effectivePetAction(),
      snapshot = homeostasisEngine.lastSnapshot.value,
    )
  }

  private fun maybeGenerateMissingEmotionFramesAsync(
    emotion: PetAction,
    snapshot: EnvironmentSnapshot?,
  ) {
    if (!petStore.autoGenerateMissingEmotions.value) return
    val geminiKey = petStore.getGeminiApiKey()
    val groqKey = petStore.getGroqApiKey()
    if (geminiKey.isBlank() && groqKey.isBlank()) return

    val widgetPet = petStore.widgetActivePet.value
    if (widgetPet.isRivPet || (!widgetPet.isBuiltIn && widgetPet.neonSpec == null)) return
    if (petStore.hasEmotionFrames(widgetPet.id, emotion, widgetPet.widgetFrameCount)) return

    val key = "${widgetPet.id}_${emotion.name}"
    if (!inFlightEmotionKeys.add(key)) return

    scope.launch(Dispatchers.IO) {
      try {
        val online = com.manas.livingpet.core.NetworkResiliencePolicy.inspectConnection(appContext).isConnected
        val result =
          AiNeonPetGenerator.generateEmotionFrames(
            pet = widgetPet,
            emotion = emotion,
            snapshot = snapshot,
            geminiApiKey = geminiKey,
            groqApiKey = groqKey,
            isOnline = online,
          )
        val saved = petStore.saveEmotionFrames(widgetPet.id, emotion, result.frames)
        if (saved) {
          scope.launch(Dispatchers.Main) {
            WidgetSyncHelper.syncEntireEcosystem(appContext, forceMorph = true)
          }
        }
      } catch (err: Throwable) {
        if (com.manas.livingpet.core.NetworkResiliencePolicy.isTransientNetworkException(err)) {
          AppLogcatManager.recordWarn(
            "PetCoordinator",
            "Offline/transient emotion refresh deferred for ${widgetPet.id}",
            err,
          )
        } else {
          AppLogcatManager.recordError(
            "PetCoordinator",
            "Auto-generate missing emotion ${emotion.name} failed for ${widgetPet.id}",
            err,
          )
        }
      } finally {
        inFlightEmotionKeys.remove(key)
      }
    }
  }

  private suspend fun buildLiveSnapshot(): EnvironmentSnapshot {
    val telemetry = sysfsReader.readTelemetry()
    val stickyReading = com.manas.livingpet.sensors.BatteryTelemetryReader.readSticky(appContext)
    val batPct = stickyReading?.batteryPct ?: 80
    val isCharging = stickyReading?.isCharging ?: telemetry.isCharging
    val watts = if (isCharging) telemetry.chargeWatts else 0f
    val tempC = stickyReading?.tempC ?: telemetry.tempC

    val prev = homeostasisEngine.lastSnapshot.value
    return EnvironmentSnapshot(
      hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
      lux = prev?.lux ?: 140f,
      bat = batPct,
      chg = isCharging,
      chargeWatts = watts,
      tempC = tempC,
      scrMin = prev?.scrMin ?: 2,
      appCat = prev?.appCat ?: "LIVING_PET",
      steps1h = prev?.steps1h ?: 0,
      idleMin = 0,
      prevMood = homeostasisEngine.state.value.currentAction.name,
    )
  }

  private fun appendBrainLog(entry: BrainLogEntry) {
    val current = _brainLogs.value
    _brainLogs.value = (listOf(entry) + current).take(MAX_BRAIN_LOGS)
  }

  companion object {
    private const val MAX_BRAIN_LOGS = 20

    @Volatile private var instance: PetCoordinator? = null

    fun getInstance(context: Context): PetCoordinator {
      return instance
        ?: synchronized(this) {
          instance ?: PetCoordinator(context.applicationContext).also { instance = it }
        }
    }
  }
}
