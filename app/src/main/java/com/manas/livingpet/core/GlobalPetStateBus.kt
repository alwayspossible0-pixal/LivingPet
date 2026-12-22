/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Core State Bus / Full-System Synchronized Widget, Floating Pet & Preview State
 */
package com.manas.livingpet.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.manas.livingpet.brain.PetReactionEffect

@Serializable
data class GlobalPetSyncState(
  val activeReactionEmotion: String? = null,
  val activeReactionEffect: String = PetReactionEffect.NONE.name,
  val reactionExpiresAtMs: Long = 0L,
  val telemetryEmotion: String = PetAction.IDLE.name,
  val batteryPct: Int = 78,
  val tempC: Float = 32.0f,
  val isCharging: Boolean = false,
  val chargeWatts: Float = 0f,
  val telemetryStatusLine: String = "Pulse steady. Habitat synchronized.",
  val reactionStatusLine: String? = null,
  val lastUpdatedMs: Long = 0L,
  val tapCycleIndex: Int = 0,
  val habitAuraBoost: Float = 0f,
  val habitStreakDays: Int = 0,
  val habitHint: String? = null,
) {
  fun isReactionActive(nowMs: Long = System.currentTimeMillis()): Boolean {
    return !activeReactionEmotion.isNullOrBlank() && nowMs < reactionExpiresAtMs
  }

  fun effectiveEmotion(nowMs: Long = System.currentTimeMillis()): String {
    return if (isReactionActive(nowMs)) {
      activeReactionEmotion!!
    } else {
      telemetryEmotion
    }
  }

  fun effectiveStatusLine(nowMs: Long = System.currentTimeMillis()): String {
    return if (isReactionActive(nowMs) && !reactionStatusLine.isNullOrBlank()) {
      reactionStatusLine
    } else {
      telemetryStatusLine
    }
  }

  fun effectivePetAction(nowMs: Long = System.currentTimeMillis()): PetAction {
    return mapEmotionNameToAction(
      emotionName = effectiveEmotion(nowMs),
      fallback = mapEmotionNameToAction(telemetryEmotion, PetAction.IDLE),
    )
  }

  fun effectiveReactionEffect(nowMs: Long = System.currentTimeMillis()): PetReactionEffect {
    if (!isReactionActive(nowMs)) return PetReactionEffect.NONE
    return runCatching { PetReactionEffect.valueOf(activeReactionEffect) }
      .getOrDefault(PetReactionEffect.NONE)
  }

  companion object {
    fun mapEmotionNameToAction(emotionName: String?, fallback: PetAction): PetAction {
      return when (emotionName?.trim()?.uppercase()) {
        "LOVE", "HAPPY", "PURR" -> PetAction.HAPPY
        "EXCITED", "PLAY", "BOING" -> PetAction.PLAY
        "PLAYFUL", "EAT", "NOM" -> PetAction.EAT
        "SURPRISED", "CURIOUS" -> PetAction.CURIOUS
        "ATTITUDE", "GLARE" -> PetAction.GLARE
        "SLEEP" -> PetAction.SLEEP
        "PANT" -> PetAction.PANT
        "IDLE" -> PetAction.IDLE
        else -> fallback
      }
    }
  }
}

data class GlobalReactionPreset(
  val reactionEmotion: String,
  val action: PetAction,
  val effect: PetReactionEffect,
  val deltaEnergy: Float,
  val deltaAffection: Float,
  val intensity: Float,
  val statusLine: String,
)

/**
 * Powered by ALWAYS POSSIBLE — Single source of truth synchronizing ALL home screen widgets
 * (3x2 Habitat, 2x2 Transparent, 3x3 Transparent), FloatingCharacterService, and in-app
 * MainActivity Preview with a unified 10-second tap reaction & automatic telemetry revert.
 */
class GlobalPetStateBus private constructor(context: Context) {

  private val appContext = context.applicationContext
  private val lock = Any()
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private val _state = MutableStateFlow(loadFromPrefs())
  val state: StateFlow<GlobalPetSyncState> = _state.asStateFlow()
  private val _isInAppOverlaySuppressed = MutableStateFlow(false)
  val isInAppOverlaySuppressed: StateFlow<Boolean> = _isInAppOverlaySuppressed.asStateFlow()
  private val microReactionCooldowns = HashMap<String, Long>()

  fun setInAppOverlaySuppressed(suppressed: Boolean) {
    if (_isInAppOverlaySuppressed.value != suppressed) {
      _isInAppOverlaySuppressed.value = suppressed
    }
  }

  private fun prefs(): SharedPreferences {
    return runCatching {
      appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrElse {
      appContext
        .createDeviceProtectedStorageContext()
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
  }

  private fun loadFromPrefs(): GlobalPetSyncState {
    val raw = prefs().getString(KEY_STATE_JSON, null)
    val decoded =
      if (!raw.isNullOrBlank()) {
        runCatching { json.decodeFromString<GlobalPetSyncState>(raw) }.getOrNull()
      } else {
        null
      }
    val initial = decoded ?: GlobalPetSyncState(lastUpdatedMs = System.currentTimeMillis())
    val now = System.currentTimeMillis()
    return if (!initial.activeReactionEmotion.isNullOrBlank() && now >= initial.reactionExpiresAtMs) {
      initial.copy(
        activeReactionEmotion = null,
        activeReactionEffect = PetReactionEffect.NONE.name,
        reactionExpiresAtMs = 0L,
        reactionStatusLine = null,
      )
    } else {
      initial
    }
  }

  fun cycleInteractiveReaction(
    nowMs: Long = System.currentTimeMillis(),
    durationMs: Long = REACTION_DURATION_MS,
  ): Pair<GlobalPetSyncState, GlobalReactionPreset> {
    return synchronized(lock) {
      val current = _state.value
      val slot = ((current.tapCycleIndex % TAP_REACTION_PRESETS.size) + TAP_REACTION_PRESETS.size) % TAP_REACTION_PRESETS.size
      val preset = TAP_REACTION_PRESETS[slot]
      val updated =
        current.copy(
          activeReactionEmotion = preset.reactionEmotion,
          activeReactionEffect = preset.effect.name,
          reactionExpiresAtMs = nowMs + durationMs,
          reactionStatusLine = preset.statusLine,
          lastUpdatedMs = nowMs,
          tapCycleIndex = current.tapCycleIndex + 1,
        )
      persistLocked(updated)
      updated to preset
    }
  }

  fun triggerReaction(
    reactionEmotion: String,
    effect: PetReactionEffect,
    statusLine: String? = null,
    nowMs: Long = System.currentTimeMillis(),
    durationMs: Long = REACTION_DURATION_MS,
  ): GlobalPetSyncState {
    return synchronized(lock) {
      val current = _state.value
      val updated =
        current.copy(
          activeReactionEmotion = reactionEmotion,
          activeReactionEffect = effect.name,
          reactionExpiresAtMs = nowMs + durationMs,
          reactionStatusLine = statusLine ?: current.reactionStatusLine ?: "$reactionEmotion resonance active!",
          lastUpdatedMs = nowMs,
        )
      persistLocked(updated)
      updated
    }
  }

  fun triggerMicroReactionIfAllowed(
    cooldownKey: String,
    reactionEmotion: String,
    effect: PetReactionEffect,
    statusLine: String,
    nowMs: Long = System.currentTimeMillis(),
    durationMs: Long = MICRO_REACTION_DURATION_MS,
    cooldownMs: Long = MICRO_REACTION_COOLDOWN_MS,
  ): Boolean {
    return synchronized(lock) {
      val current = _state.value
      if (current.isReactionActive(nowMs)) return@synchronized false
      val lastAt = microReactionCooldowns[cooldownKey] ?: 0L
      if (lastAt > 0L && (nowMs - lastAt) < cooldownMs) return@synchronized false
      microReactionCooldowns[cooldownKey] = nowMs
      val updated =
        current.copy(
          activeReactionEmotion = reactionEmotion,
          activeReactionEffect = effect.name,
          reactionExpiresAtMs = nowMs + durationMs,
          reactionStatusLine = statusLine,
          lastUpdatedMs = nowMs,
        )
      persistLocked(updated)
      true
    }
  }

  fun updateTelemetry(
    telemetryEmotion: String,
    batteryPct: Int,
    tempC: Float,
    isCharging: Boolean,
    chargeWatts: Float = 0f,
    statusLine: String,
    nowMs: Long = System.currentTimeMillis(),
  ): GlobalPetSyncState {
    return synchronized(lock) {
      val current = _state.value
      val reactionExpired = !current.activeReactionEmotion.isNullOrBlank() && nowMs >= current.reactionExpiresAtMs
      val updated =
        current.copy(
          activeReactionEmotion = if (reactionExpired) null else current.activeReactionEmotion,
          activeReactionEffect = if (reactionExpired) PetReactionEffect.NONE.name else current.activeReactionEffect,
          reactionExpiresAtMs = if (reactionExpired) 0L else current.reactionExpiresAtMs,
          reactionStatusLine = if (reactionExpired) null else current.reactionStatusLine,
          telemetryEmotion = telemetryEmotion,
          batteryPct = batteryPct.coerceIn(0, 100),
          tempC = tempC,
          isCharging = isCharging,
          chargeWatts = chargeWatts.coerceAtLeast(0f),
          telemetryStatusLine = statusLine,
          lastUpdatedMs = nowMs,
        )
      persistLocked(updated)
      updated
    }
  }

  fun updateHabitSummary(
    streakDays: Int,
    auraBoost: Float,
    habitHint: String?,
    nowMs: Long = System.currentTimeMillis(),
  ): GlobalPetSyncState {
    return synchronized(lock) {
      val updated =
        _state.value.copy(
          habitStreakDays = streakDays.coerceAtLeast(0),
          habitAuraBoost = auraBoost.coerceIn(0f, 1f),
          habitHint = habitHint?.takeIf { it.isNotBlank() },
          lastUpdatedMs = nowMs,
        )
      persistLocked(updated)
      updated
    }
  }

  fun clearReactionIfExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
    return synchronized(lock) {
      val current = _state.value
      if (current.activeReactionEmotion.isNullOrBlank()) {
        return@synchronized false
      }
      if (nowMs < current.reactionExpiresAtMs) {
        return@synchronized false
      }
      val updated =
        current.copy(
          activeReactionEmotion = null,
          activeReactionEffect = PetReactionEffect.NONE.name,
          reactionExpiresAtMs = 0L,
          reactionStatusLine = null,
          lastUpdatedMs = nowMs,
        )
      persistLocked(updated)
      true
    }
  }

  fun forceClearReaction(nowMs: Long = System.currentTimeMillis()): GlobalPetSyncState {
    return synchronized(lock) {
      val updated =
        _state.value.copy(
          activeReactionEmotion = null,
          activeReactionEffect = PetReactionEffect.NONE.name,
          reactionExpiresAtMs = 0L,
          reactionStatusLine = null,
          lastUpdatedMs = nowMs,
        )
      persistLocked(updated)
      updated
    }
  }

  private fun persistLocked(updated: GlobalPetSyncState) {
    _state.value = updated
    runCatching {
      prefs().edit().putString(KEY_STATE_JSON, json.encodeToString(updated)).apply()
    }
  }

  companion object {
    const val REACTION_DURATION_MS = 10_000L
    const val MICRO_REACTION_DURATION_MS = 4_500L
    const val MICRO_REACTION_COOLDOWN_MS = 10L * 60_000L
    private const val PREFS_NAME = "living_pet_global_state_bus"
    private const val KEY_STATE_JSON = "global_sync_state_v1"

    val TAP_REACTION_PRESETS =
      listOf(
        GlobalReactionPreset(
          reactionEmotion = "HAPPY",
          action = PetAction.HAPPY,
          effect = PetReactionEffect.NONE,
          deltaEnergy = 0.02f,
          deltaAffection = 0.09f,
          intensity = 0.90f,
          statusLine = "Happy glow! Cyber soul humming.",
        ),
        GlobalReactionPreset(
          reactionEmotion = "EXCITED",
          action = PetAction.PLAY,
          effect = PetReactionEffect.BODY_POKE,
          deltaEnergy = -0.02f,
          deltaAffection = 0.06f,
          intensity = 0.90f,
          statusLine = "Excited surge! Neon sparks flying.",
        ),
        GlobalReactionPreset(
          reactionEmotion = "PLAYFUL",
          action = PetAction.EAT,
          effect = PetReactionEffect.FEED,
          deltaEnergy = 0.10f,
          deltaAffection = 0.07f,
          intensity = 0.88f,
          statusLine = "Playful chomp! Supercharging core.",
        ),
        GlobalReactionPreset(
          reactionEmotion = "LOVE",
          action = PetAction.HAPPY,
          effect = PetReactionEffect.HEAD_PAT,
          deltaEnergy = 0.0f,
          deltaAffection = 0.08f,
          intensity = 0.92f,
          statusLine = "Love resonance! Hearts beaming brightly.",
        ),
        GlobalReactionPreset(
          reactionEmotion = "ATTITUDE",
          action = PetAction.GLARE,
          effect = PetReactionEffect.NONE,
          deltaEnergy = 0.0f,
          deltaAffection = 0.02f,
          intensity = 0.84f,
          statusLine = "Attitude glare! Watching coolly.",
        ),
        GlobalReactionPreset(
          reactionEmotion = "SURPRISED",
          action = PetAction.CURIOUS,
          effect = PetReactionEffect.BODY_POKE,
          deltaEnergy = 0.0f,
          deltaAffection = 0.04f,
          intensity = 0.86f,
          statusLine = "Surprised pulse! Antenna locked on tap.",
        ),
      )

    @Volatile private var instance: GlobalPetStateBus? = null

    fun getInstance(context: Context): GlobalPetStateBus {
      return instance
        ?: synchronized(this) {
          instance ?: GlobalPetStateBus(context.applicationContext).also { instance = it }
        }
    }
  }
}
