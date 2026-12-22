/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Memory / 100% Local Adaptive Habit Memory Engine (Room + DataStore, Zero Telemetry)
 */
package com.manas.livingpet.memory

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.Calendar
import java.util.Locale
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.manas.livingpet.core.PetAction

private val Context.habitDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "living_pet_habit_datastore",
)

data class HabitMemorySnapshot(
  val interactionStreakDays: Int = 0,
  val lastInteractionEpochDay: Long = -1L,
  val totalInteractions: Int = 0,
  val chargeSessionCount: Int = 0,
  val fastChargeCount: Int = 0,
  val typicalChargeHour: Int? = null,
  val isPreferredChargeWindow: Boolean = false,
  val auraBoostLevel: Float = 0f,
  val auraColorTag: String = "NEUTRAL",
  val dominantPatternLabel: String = "Learning your daily rhythm locally",
  val moodHint: String? = null,
  val lastUpdatedMs: Long = 0L,
)

/**
 * 100% local Room + Jetpack DataStore habit memory engine (zero network calls, zero telemetry).
 * Learns daily interaction streaks and charging-hour patterns so Living Pet subtly shifts its
 * mood aura & companion hints without spammy persistent notifications.
 */
class LocalHabitEngine private constructor(context: Context) {

  private val appContext = context.applicationContext
  private val database = HabitDatabase.getInstance(appContext)
  private val interactionDao = database.habitInteractionDao()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val stateLock = Any()

  private val _snapshot = MutableStateFlow(HabitMemorySnapshot())
  val snapshot: StateFlow<HabitMemorySnapshot> = _snapshot.asStateFlow()

  private var chargingHourBuckets = IntArray(24)
  private var lastChargeEventAtMs: Long = 0L
  private var lastObservedChargingState: Boolean? = null

  init {
    scope.launch {
      loadPersistedState()
    }
  }

  suspend fun loadPersistedState(): HabitMemorySnapshot =
    withContext(Dispatchers.IO) {
      val prefs = runCatching { appContext.habitDataStore.data.first() }.getOrNull()
      val streak = prefs?.get(KEY_STREAK_DAYS) ?: 0
      val lastDay = prefs?.get(KEY_LAST_INTERACTION_DAY) ?: -1L
      val totalInteractions = prefs?.get(KEY_TOTAL_INTERACTIONS) ?: 0
      val chargeCount = prefs?.get(KEY_CHARGE_SESSIONS) ?: 0
      val fastCount = prefs?.get(KEY_FAST_CHARGE_SESSIONS) ?: 0
      val histogramRaw = prefs?.get(KEY_CHARGE_HISTOGRAM).orEmpty()
      val updatedMs = prefs?.get(KEY_LAST_UPDATED_MS) ?: 0L

      val parsedBuckets = parseHistogram(histogramRaw)
      val evaluated =
        synchronized(stateLock) {
          chargingHourBuckets = parsedBuckets
          buildSnapshotLocked(
            streakDays = streak,
            lastDay = lastDay,
            totalInteractions = totalInteractions,
            chargeCount = chargeCount,
            fastCount = fastCount,
            nowMs = System.currentTimeMillis().coerceAtLeast(updatedMs),
          )
        }
      _snapshot.value = evaluated
      evaluated
    }

  suspend fun recordInteraction(
    interactionKind: String,
    batteryPct: Int,
    nowMs: Long = System.currentTimeMillis(),
  ): HabitMemorySnapshot =
    withContext(Dispatchers.IO) {
      val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
      val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
      val epochDay = computeEpochDay(nowMs)

      runCatching {
        interactionDao.insert(
          HabitInteractionEntity(
            timestampMs = nowMs,
            epochDay = epochDay,
            hourOfDay = hour,
            eventType = "INTERACT_${interactionKind.uppercase(Locale.US)}",
            batteryPct = batteryPct.coerceIn(0, 100),
            chargeWatts = 0f,
          ),
        )
        interactionDao.pruneOlderThan(nowMs - RETENTION_WINDOW_MS)
      }

      val updatedSnapshot =
        synchronized(stateLock) {
          val prev = _snapshot.value
          val nextStreak =
            when {
              prev.lastInteractionEpochDay < 0L -> 1
              epochDay == prev.lastInteractionEpochDay -> prev.interactionStreakDays.coerceAtLeast(1)
              epochDay == prev.lastInteractionEpochDay + 1L -> prev.interactionStreakDays + 1
              epochDay > prev.lastInteractionEpochDay + 1L -> 1
              else -> prev.interactionStreakDays.coerceAtLeast(1)
            }
          val nextTotal = prev.totalInteractions + 1
          buildSnapshotLocked(
            streakDays = nextStreak,
            lastDay = maxOf(prev.lastInteractionEpochDay, epochDay),
            totalInteractions = nextTotal,
            chargeCount = prev.chargeSessionCount,
            fastCount = prev.fastChargeCount,
            nowMs = nowMs,
          )
        }

      persistSnapshot(updatedSnapshot)
      _snapshot.value = updatedSnapshot
      updatedSnapshot
    }

  suspend fun recordChargingSample(
    isCharging: Boolean,
    batteryPct: Int,
    chargeWatts: Float,
    nowMs: Long = System.currentTimeMillis(),
  ): HabitMemorySnapshot =
    withContext(Dispatchers.IO) {
      val becameCharging =
        synchronized(stateLock) {
          val prevState = lastObservedChargingState
          lastObservedChargingState = isCharging
          isCharging && prevState != true && (nowMs - lastChargeEventAtMs) >= CHARGE_SESSION_COOLDOWN_MS
        }

      if (!becameCharging) {
        val current = evaluateCurrentWindow(nowMs)
        return@withContext current
      }

      val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
      val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
      val epochDay = computeEpochDay(nowMs)
      val isFast = chargeWatts >= FAST_CHARGE_WATTS_THRESHOLD

      runCatching {
        interactionDao.insert(
          HabitInteractionEntity(
            timestampMs = nowMs,
            epochDay = epochDay,
            hourOfDay = hour,
            eventType = if (isFast) "CHARGE_FAST" else "CHARGE_START",
            batteryPct = batteryPct.coerceIn(0, 100),
            chargeWatts = chargeWatts.coerceAtLeast(0f),
          ),
        )
        interactionDao.pruneOlderThan(nowMs - RETENTION_WINDOW_MS)
      }

      val updatedSnapshot =
        synchronized(stateLock) {
          lastChargeEventAtMs = nowMs
          chargingHourBuckets[hour] = chargingHourBuckets[hour] + 1
          val prev = _snapshot.value
          buildSnapshotLocked(
            streakDays = prev.interactionStreakDays,
            lastDay = prev.lastInteractionEpochDay,
            totalInteractions = prev.totalInteractions,
            chargeCount = prev.chargeSessionCount + 1,
            fastCount = prev.fastChargeCount + if (isFast) 1 else 0,
            nowMs = nowMs,
          )
        }

      persistSnapshot(updatedSnapshot)
      _snapshot.value = updatedSnapshot
      updatedSnapshot
    }

  fun evaluateCurrentWindow(nowMs: Long = System.currentTimeMillis()): HabitMemorySnapshot {
    val evaluated =
      synchronized(stateLock) {
        val prev = _snapshot.value
        val currentEpochDay = computeEpochDay(nowMs)
        val activeStreak =
          if (prev.lastInteractionEpochDay >= 0L && (currentEpochDay - prev.lastInteractionEpochDay) > 1L) {
            0
          } else {
            prev.interactionStreakDays
          }
        buildSnapshotLocked(
          streakDays = activeStreak,
          lastDay = prev.lastInteractionEpochDay,
          totalInteractions = prev.totalInteractions,
          chargeCount = prev.chargeSessionCount,
          fastCount = prev.fastChargeCount,
          nowMs = nowMs,
        )
      }
    _snapshot.value = evaluated
    return evaluated
  }

  fun applySubtleMoodAdjustment(
    baseAction: PetAction,
    isCharging: Boolean,
    batteryPct: Int,
  ): Pair<PetAction, String?> {
    val snap = _snapshot.value
    return when {
      snap.interactionStreakDays >= 3 && baseAction == PetAction.IDLE && batteryPct > 30 ->
        PetAction.HAPPY to "Bond aura (${snap.interactionStreakDays}d streak)"
      snap.isPreferredChargeWindow && !isCharging && batteryPct <= 35 && baseAction == PetAction.IDLE ->
        PetAction.CURIOUS to "Usual charge hour (${formatHour(snap.typicalChargeHour ?: 22)})"
      else -> baseAction to snap.moodHint
    }
  }

  private fun buildSnapshotLocked(
    streakDays: Int,
    lastDay: Long,
    totalInteractions: Int,
    chargeCount: Int,
    fastCount: Int,
    nowMs: Long,
  ): HabitMemorySnapshot {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val currentHour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)

    var peakHour: Int? = null
    var peakCount = 0
    for (hr in chargingHourBuckets.indices) {
      if (chargingHourBuckets[hr] > peakCount) {
        peakCount = chargingHourBuckets[hr]
        peakHour = hr
      }
    }

    val isChargeWindow =
      peakHour != null &&
        peakCount >= 1 &&
        isHourClose(currentHour, peakHour, windowHours = 1)

    val streakBoost = min(streakDays / 7f, 1f) * 0.65f
    val chargeBoost = if (isChargeWindow) 0.25f else 0f
    val interactionBoost = min(totalInteractions / 25f, 1f) * 0.10f
    val auraBoost = (streakBoost + chargeBoost + interactionBoost).coerceIn(0f, 1f)

    val auraTag =
      when {
        streakDays >= 5 -> "BOND_RADIANT"
        streakDays >= 2 -> "STREAK_WARM"
        isChargeWindow -> "CHARGE_RHYTHM"
        chargeCount > 0 || totalInteractions > 0 -> "LEARNING"
        else -> "NEUTRAL"
      }

    val patternLabel =
      buildString {
        if (streakDays > 0) {
          append("${streakDays}d interaction streak · $totalInteractions taps")
        } else {
          append("$totalInteractions local interactions")
        }
        if (peakHour != null && chargeCount > 0) {
          append(" · Usual charge ~${formatHour(peakHour)}")
        }
      }

    val hint =
      when {
        isChargeWindow && streakDays >= 2 ->
          "${streakDays}d bond + usual ${formatHour(peakHour ?: currentHour)} charge rhythm"
        streakDays >= 3 ->
          "${streakDays}-day companion bond aura active"
        isChargeWindow ->
          "Matched your usual ${formatHour(peakHour ?: currentHour)} charge habit"
        chargeCount > 0 ->
          "$chargeCount charge sessions learned locally"
        else -> null
      }

    return HabitMemorySnapshot(
      interactionStreakDays = streakDays,
      lastInteractionEpochDay = lastDay,
      totalInteractions = totalInteractions,
      chargeSessionCount = chargeCount,
      fastChargeCount = fastCount,
      typicalChargeHour = peakHour,
      isPreferredChargeWindow = isChargeWindow,
      auraBoostLevel = auraBoost,
      auraColorTag = auraTag,
      dominantPatternLabel = patternLabel,
      moodHint = hint,
      lastUpdatedMs = nowMs,
    )
  }

  private suspend fun persistSnapshot(snapshot: HabitMemorySnapshot) {
    val serializedBuckets =
      synchronized(stateLock) {
        chargingHourBuckets.joinToString(",")
      }
    runCatching {
      appContext.habitDataStore.edit { prefs ->
        prefs[KEY_STREAK_DAYS] = snapshot.interactionStreakDays
        prefs[KEY_LAST_INTERACTION_DAY] = snapshot.lastInteractionEpochDay
        prefs[KEY_TOTAL_INTERACTIONS] = snapshot.totalInteractions
        prefs[KEY_CHARGE_SESSIONS] = snapshot.chargeSessionCount
        prefs[KEY_FAST_CHARGE_SESSIONS] = snapshot.fastChargeCount
        prefs[KEY_CHARGE_HISTOGRAM] = serializedBuckets
        prefs[KEY_LAST_UPDATED_MS] = snapshot.lastUpdatedMs
      }
    }
  }

  companion object {
    private val KEY_STREAK_DAYS = intPreferencesKey("habit_streak_days")
    private val KEY_LAST_INTERACTION_DAY = longPreferencesKey("habit_last_interaction_day")
    private val KEY_TOTAL_INTERACTIONS = intPreferencesKey("habit_total_interactions")
    private val KEY_CHARGE_SESSIONS = intPreferencesKey("habit_charge_sessions")
    private val KEY_FAST_CHARGE_SESSIONS = intPreferencesKey("habit_fast_charge_sessions")
    private val KEY_CHARGE_HISTOGRAM = stringPreferencesKey("habit_charge_hour_histogram")
    private val KEY_LAST_UPDATED_MS = longPreferencesKey("habit_last_updated_ms")

    private const val CHARGE_SESSION_COOLDOWN_MS = 10 * 60 * 1000L
    private const val FAST_CHARGE_WATTS_THRESHOLD = 18.0f
    private const val RETENTION_WINDOW_MS = 30L * 24 * 60 * 60 * 1000L

    internal fun computeEpochDay(timestampMs: Long): Long {
      val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
      val year = cal.get(Calendar.YEAR)
      val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
      return (year.toLong() * 366L) + dayOfYear.toLong()
    }

    internal fun isHourClose(currentHour: Int, targetHour: Int, windowHours: Int = 1): Boolean {
      val diff = kotlin.math.abs(currentHour - targetHour)
      val wrapped = min(diff, 24 - diff)
      return wrapped <= windowHours
    }

    private fun formatHour(hour: Int): String {
      return String.format(Locale.US, "%02d:00", hour.coerceIn(0, 23))
    }

    private fun parseHistogram(raw: String): IntArray {
      val out = IntArray(24)
      if (raw.isBlank()) return out
      val parts = raw.split(",")
      for (i in 0 until min(parts.size, 24)) {
        out[i] = parts[i].toIntOrNull()?.coerceAtLeast(0) ?: 0
      }
      return out
    }

    @Volatile private var instance: LocalHabitEngine? = null

    fun getInstance(context: Context): LocalHabitEngine {
      val app = context.applicationContext
      return instance
        ?: synchronized(this) {
          instance ?: LocalHabitEngine(app).also { instance = it }
        }
    }
  }
}
