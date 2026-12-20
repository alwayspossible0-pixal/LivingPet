// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.core

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale
import kotlin.math.pow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class HomeostasisEngine private constructor(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private val lock = Any()

  private val _state = MutableStateFlow(loadPersistedState())
  val state: StateFlow<PetStateVector> = _state.asStateFlow()

  private val _lastSnapshot = MutableStateFlow(loadPersistedSnapshot())
  val lastSnapshot: StateFlow<EnvironmentSnapshot?> = _lastSnapshot.asStateFlow()

  private val _lastDecision = MutableStateFlow<NeedleDecision?>(null)
  val lastDecision: StateFlow<NeedleDecision?> = _lastDecision.asStateFlow()

  fun updateFromEnvironment(
    snapshot: EnvironmentSnapshot,
    nowMs: Long = System.currentTimeMillis(),
  ): PetStateVector {
    synchronized(lock) {
      val current = _state.value
      val elapsedMs = (nowMs - current.lastUpdatedMs).coerceIn(0L, MAX_OFFLINE_CLAMP_MS)
      val dtMin = elapsedMs / 60_000f

      // 1. Sync Pet energy DIRECTLY to real phone battery percentage
      val nextEnergy = (snapshot.bat / 100f).coerceIn(0.01f, 1.0f)

      // 2. Real battery heatStress curve: 33-37.5°C = 0%, 42°C+ = PANT
      val nextHeatStress = computeHeatStress(snapshot.tempC)

      // 3. Affection drift after 180 minutes idle
      val affectionDelta = computeAffectionDelta(snapshot, dtMin)
      val nextAffection = (current.affection + affectionDelta).coerceIn(0.05f, 1.0f)

      // 4. Curiosity response to ambient light, movement, and app switching
      val curiosityDelta = computeCuriosityDelta(snapshot, dtMin)
      val nextCuriosity = (current.curiosity + curiosityDelta).coerceIn(0.08f, 1.0f)

      val tempState =
        current.copy(
          energy = nextEnergy,
          curiosity = nextCuriosity,
          affection = nextAffection,
          heatStress = nextHeatStress,
          lastUpdatedMs = nowMs,
        )

      val (action, tag, line, intensity) = resolveHomeostaticAction(tempState, snapshot)
      val updated =
        tempState.copy(
          currentAction = action,
          reactionTag = tag,
          statusLine = line,
          intensity = intensity,
        )

      persist(updated, snapshot)
      _state.value = updated
      _lastSnapshot.value = snapshot
      return updated
    }
  }

  fun applyDecision(
    decision: NeedleDecision,
    nowMs: Long = System.currentTimeMillis(),
  ): PetStateVector {
    synchronized(lock) {
      val current = _state.value
      val syncedEnergy =
        _lastSnapshot.value?.let { (it.bat / 100f).coerceIn(0.01f, 1.0f) }
          ?: (current.energy + decision.dE).coerceIn(0.01f, 1.0f)
      val updated =
        current.copy(
          energy = syncedEnergy,
          affection = (current.affection + decision.dA).coerceIn(0.05f, 1.0f),
          currentAction = decision.act,
          reactionTag = "NEEDLE_${decision.act.name}",
          statusLine = decision.line,
          intensity = decision.int.coerceIn(0.1f, 1.0f),
          lastUpdatedMs = nowMs,
        )
      persist(updated, _lastSnapshot.value)
      _state.value = updated
      _lastDecision.value = decision
      return updated
    }
  }

  fun interact(interaction: PetInteraction, nowMs: Long = System.currentTimeMillis()): PetStateVector {
    synchronized(lock) {
      val current = _state.value
      val updated =
        when (interaction) {
          PetInteraction.FEED ->
            current.copy(
              energy = (current.energy + 0.18f).coerceAtMost(1.0f),
              affection = (current.affection + 0.08f).coerceAtMost(1.0f),
              currentAction = PetAction.EAT,
              reactionTag = "DIRECT_FEED",
              statusLine = "Absorbing energy packet. Core stabilized.",
              intensity = 0.82f,
              lastUpdatedMs = nowMs,
            )
          PetInteraction.PET ->
            current.copy(
              affection = (current.affection + 0.16f).coerceAtMost(1.0f),
              heatStress = (current.heatStress - 0.06f).coerceAtLeast(0f),
              currentAction = PetAction.HAPPY,
              reactionTag = "DIRECT_SOOTHE",
              statusLine = "Resonance warm. Affection link boosted.",
              intensity = 0.88f,
              lastUpdatedMs = nowMs,
            )
          PetInteraction.PLAY -> {
            val canPlay = current.energy > 0.20f && current.heatStress < 0.72f
            if (canPlay) {
              current.copy(
                energy = (current.energy - 0.06f).coerceAtLeast(0.05f),
                curiosity = (current.curiosity + 0.16f).coerceAtMost(1.0f),
                affection = (current.affection + 0.10f).coerceAtMost(1.0f),
                currentAction = PetAction.PLAY,
                reactionTag = "DIRECT_PLAY",
                statusLine = "Agile pulse active. Curiosity surging.",
                intensity = 0.90f,
                lastUpdatedMs = nowMs,
              )
            } else {
              current.copy(
                currentAction = if (current.heatStress >= 0.72f) PetAction.PANT else PetAction.SLEEP,
                reactionTag = "TOO_TIRED_OR_HOT",
                statusLine =
                  if (current.heatStress >= 0.72f) "Thermal ceiling high. Cooling down first."
                  else "Low reserves. Needs rest or SuperVOOC charge.",
                intensity = 0.65f,
                lastUpdatedMs = nowMs,
              )
            }
          }
        }
      persist(updated, _lastSnapshot.value)
      _state.value = updated
      return updated
    }
  }

  fun restoreTelemetryState(
    telemetryAction: PetAction,
    telemetryStatusLine: String,
    nowMs: Long = System.currentTimeMillis(),
  ): PetStateVector {
    synchronized(lock) {
      val current = _state.value
      val updated =
        current.copy(
          currentAction = telemetryAction,
          reactionTag = "TELEMETRY_${telemetryAction.name}",
          statusLine = telemetryStatusLine,
          lastUpdatedMs = nowMs,
        )
      persist(updated, _lastSnapshot.value)
      _state.value = updated
      return updated
    }
  }

  /**
   * Light-weight live hardware battery reconciliation (no LLM call). Ensures unplugging immediately
   * forces `chg = false`, `chargeWatts = 0f`, and clears any lingering `EAT` telemetry mood.
   */
  fun reconcileLiveBattery(
    batteryPct: Int,
    isCharging: Boolean,
    chargeWatts: Float,
    tempC: Float,
    nowMs: Long = System.currentTimeMillis(),
  ): PetStateVector {
    synchronized(lock) {
      val current = _state.value
      val prevSnap = _lastSnapshot.value
      val sanitizedWatts = if (isCharging) chargeWatts.coerceAtLeast(0f) else 0f
      val nextSnapshot =
        (prevSnap ?: EnvironmentSnapshot(
          hr = 12,
          lux = 120f,
          bat = batteryPct,
          chg = isCharging,
          chargeWatts = sanitizedWatts,
          tempC = tempC,
          scrMin = 1,
          appCat = "LIVING_PET",
          steps1h = 0,
          idleMin = 0,
          prevMood = current.currentAction.name,
        )).copy(
          bat = batteryPct.coerceIn(0, 100),
          chg = isCharging,
          chargeWatts = sanitizedWatts,
          tempC = tempC,
        )

      val nextEnergy = (nextSnapshot.bat / 100f).coerceIn(0.01f, 1.0f)
      val nextHeatStress = computeHeatStress(tempC)
      val baseState =
        current.copy(
          energy = nextEnergy,
          heatStress = nextHeatStress,
          lastUpdatedMs = nowMs,
        )
      val (resolvedAction, resolvedTag, resolvedLine, resolvedInt) =
        resolveHomeostaticAction(baseState, nextSnapshot)
      val finalLine =
        if (!isCharging && (prevSnap?.chg == true || current.currentAction == PetAction.EAT)) {
          String.format(Locale.US, "ON BATTERY • %.1f°C", tempC)
        } else {
          resolvedLine
        }
      val updated =
        baseState.copy(
          currentAction = resolvedAction,
          reactionTag = resolvedTag,
          statusLine = finalLine,
          intensity = resolvedInt,
        )
      persist(updated, nextSnapshot)
      _state.value = updated
      _lastSnapshot.value = nextSnapshot
      return updated
    }
  }

  private fun computeHeatStress(batteryTempC: Float): Float {
    return ((batteryTempC - THERMAL_THRESHOLD_C) / 7.5f).coerceIn(0f, 1f)
  }

  private fun computeAffectionDelta(snapshot: EnvironmentSnapshot, dtMin: Float): Float {
    val stepBoost = if (snapshot.steps1h >= 250) 0.0020f * dtMin else 0f
    val chargeComfort = if (snapshot.chg) 0.0005f * dtMin else 0f

    return if (snapshot.idleMin > IDLE_DRIFT_THRESHOLD_MIN) {
      val excessHours = (snapshot.idleMin - IDLE_DRIFT_THRESHOLD_MIN) / 60f
      val driftPenalty = -(0.0018f + 0.0032f * excessHours.coerceAtMost(4f)) * dtMin.coerceAtLeast(0.05f)
      driftPenalty + stepBoost
    } else {
      (-0.00025f * dtMin) + stepBoost + chargeComfort
    }
  }

  private fun computeCuriosityDelta(snapshot: EnvironmentSnapshot, dtMin: Float): Float {
    val lightStimulus =
      when {
        snapshot.lux > 600f -> 0.0045f
        snapshot.lux > 120f -> 0.0018f
        snapshot.lux < 8f -> -0.0022f
        else -> 0.0002f
      }
    val appStimulus =
      when (snapshot.appCat) {
        "PRODUCTIVITY",
        "TOOLS",
        "MAPS" -> 0.0025f
        "GAME" -> 0.0035f
        "SOCIAL",
        "MEDIA" -> 0.0012f
        else -> -0.0006f
      }
    val motionStimulus = if (snapshot.steps1h >= 200) 0.0030f else 0f
    return (lightStimulus + appStimulus + motionStimulus) * dtMin.coerceAtLeast(0.05f)
  }

  private fun resolveHomeostaticAction(
    state: PetStateVector,
    snapshot: EnvironmentSnapshot,
  ): Quad<PetAction, String, String, Float> {
    return when {
      snapshot.tempC >= 43.0f || (snapshot.tempC > 42.0f && !snapshot.chg) ->
        Quad(
          PetAction.PANT,
          "THERMAL_LOAD_${snapshot.tempC.toInt()}C",
          String.format(
            Locale.US,
            "Battery hot at %.1f°C. Venting heat.",
            snapshot.tempC,
          ),
          (0.65f + state.heatStress * 0.35f).coerceIn(0f, 1f),
        )
      snapshot.chg ->
        Quad(
          PetAction.EAT,
          if (snapshot.chargeWatts >= 20f) "SUPERVOOC_FEAST" else "CHARGING_SIP",
          String.format(
            Locale.US,
            "Charging at %.1fW · %d%% battery.",
            snapshot.chargeWatts,
            snapshot.bat,
          ),
          (0.60f + (snapshot.chargeWatts / 100f)).coerceIn(0.6f, 1f),
        )
      state.energy <= 0.18f || (snapshot.hr in 0..5 && snapshot.lux < 10f && snapshot.idleMin >= 15) ->
        Quad(
          PetAction.SLEEP,
          "CIRCADIAN_REST",
          if (state.energy <= 0.18f) "Energy depleted (${state.energyPct}%). Entering stasis."
          else "Night stillness (${snapshot.lux.toInt()} lx). Low-power dream.",
          0.32f,
        )
      snapshot.idleMin > IDLE_DRIFT_THRESHOLD_MIN && state.affection < 0.48f ->
        Quad(
          PetAction.GLARE,
          "IDLE_NEGLECT_${snapshot.idleMin}M",
          "Ignored for ${snapshot.idleMin}m. Watching silently.",
          (0.55f + (1f - state.affection) * 0.4f).coerceIn(0.55f, 0.95f),
        )
      snapshot.steps1h >= 300 || snapshot.appCat == "GAME" ->
        Quad(
          PetAction.PLAY,
          if (snapshot.appCat == "GAME") "GAMING_SYNC" else "KINETIC_BURST",
          if (snapshot.appCat == "GAME") "Game loop detected. Syncing reflexes."
          else "${snapshot.steps1h} steps/hr kinetic spark.",
          0.84f,
        )
      snapshot.lux >= 450f || snapshot.appCat in setOf("PRODUCTIVITY", "TOOLS", "MAPS") ->
        Quad(
          PetAction.CURIOUS,
          "AMBIENT_SCAN",
          String.format(
            Locale.US,
            "Scanning %.0f lx · %s context.",
            snapshot.lux,
            snapshot.appCat.lowercase().replaceFirstChar { it.uppercase() },
          ),
          0.68f,
        )
      state.affection >= 0.76f && state.energy >= 0.55f ->
        Quad(
          PetAction.HAPPY,
          "HARMONIC_BOND",
          "Vitals harmonic · ${snapshot.bat}% · ${String.format(Locale.US, "%.1f", snapshot.tempC)}°C",
          0.74f,
        )
      else ->
        Quad(
          PetAction.IDLE,
          "HOMEOSTASIS_CALM",
          String.format(
            Locale.US,
            "Calm standby · %.1f°C · %.0f lx",
            snapshot.tempC,
            snapshot.lux,
          ),
          0.42f,
        )
    }
  }

  private fun persist(state: PetStateVector, snapshot: EnvironmentSnapshot?) {
    val editor = prefs.edit().putString(KEY_STATE_JSON, json.encodeToString(state))
    if (snapshot != null) {
      editor.putString(KEY_SNAPSHOT_JSON, json.encodeToString(snapshot))
    }
    editor.apply()
  }

  private fun loadPersistedState(): PetStateVector {
    val raw = prefs.getString(KEY_STATE_JSON, null) ?: return PetStateVector()
    return runCatching { json.decodeFromString<PetStateVector>(raw) }.getOrDefault(PetStateVector())
  }

  private fun loadPersistedSnapshot(): EnvironmentSnapshot? {
    val raw = prefs.getString(KEY_SNAPSHOT_JSON, null) ?: return null
    return runCatching { json.decodeFromString<EnvironmentSnapshot>(raw) }.getOrNull()
  }

  private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

  companion object {
    private const val PREFS_NAME = "living_pet_homeostasis"
    private const val KEY_STATE_JSON = "pet_state_vector"
    private const val KEY_SNAPSHOT_JSON = "last_env_snapshot"
    private const val THERMAL_THRESHOLD_C = 37.5f
    private const val IDLE_DRIFT_THRESHOLD_MIN = 180
    private const val MAX_OFFLINE_CLAMP_MS = 12 * 60 * 60 * 1000L

    @Volatile private var instance: HomeostasisEngine? = null

    fun getInstance(context: Context): HomeostasisEngine {
      return instance
        ?: synchronized(this) {
          instance ?: HomeostasisEngine(context.applicationContext).also { instance = it }
        }
    }
  }
}
