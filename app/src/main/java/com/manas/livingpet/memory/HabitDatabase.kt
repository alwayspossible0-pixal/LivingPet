// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.memory

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.util.Locale
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import com.manas.livingpet.brain.CognitiveBrain
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.PetAction

@Entity(tableName = "habit_entries")
data class HabitEntry(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long,
  val hourOfDay: Int,
  val summary: String,
  val dominantMood: String,
  val avgTempC: Float,
  val avgLux: Float,
  val totalSteps: Int,
  val isConsolidated: Boolean = false,
  val embedding: FloatArray = FloatArray(64),
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is HabitEntry) return false
    return id == other.id &&
      timestampMs == other.timestampMs &&
      hourOfDay == other.hourOfDay &&
      summary == other.summary &&
      dominantMood == other.dominantMood &&
      isConsolidated == other.isConsolidated &&
      embedding.contentEquals(other.embedding)
  }

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + timestampMs.hashCode()
    result = 31 * result + hourOfDay
    result = 31 * result + summary.hashCode()
    result = 31 * result + dominantMood.hashCode()
    result = 31 * result + isConsolidated.hashCode()
    result = 31 * result + embedding.contentHashCode()
    return result
  }
}

class FloatArrayConverters {
  @TypeConverter
  fun fromFloatArray(values: FloatArray): String {
    return values.joinToString(separator = ",") { String.format(Locale.US, "%.4f", it) }
  }

  @TypeConverter
  fun toFloatArray(raw: String): FloatArray {
    if (raw.isBlank()) return FloatArray(64)
    val parts = raw.split(",")
    val result = FloatArray(parts.size)
    for (i in parts.indices) {
      result[i] = parts[i].toFloatOrNull() ?: 0f
    }
    return result
  }
}

@Dao
interface HabitDao {
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entry: HabitEntry): Long

  @Query("SELECT * FROM habit_entries ORDER BY timestampMs DESC LIMIT :limit")
  fun observeRecent(limit: Int = 30): Flow<List<HabitEntry>>

  @Query("SELECT * FROM habit_entries ORDER BY timestampMs DESC LIMIT :limit")
  suspend fun getRecentOnce(limit: Int = 60): List<HabitEntry>

  @Query("SELECT * FROM habit_entries WHERE isConsolidated = 0 ORDER BY timestampMs ASC")
  suspend fun getUnconsolidated(): List<HabitEntry>

  @Query("UPDATE habit_entries SET isConsolidated = 1 WHERE id IN (:ids)")
  suspend fun markConsolidated(ids: List<Long>)

  @Query("DELETE FROM habit_entries WHERE timestampMs < :cutoffMs")
  suspend fun pruneOlderThan(cutoffMs: Long): Int

  @Query("SELECT * FROM habit_entries ORDER BY timestampMs DESC LIMIT 1")
  suspend fun getLatest(): HabitEntry?
}

@Entity(tableName = "habit_interactions")
data class HabitInteractionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long,
  val epochDay: Long,
  val hourOfDay: Int,
  val eventType: String,
  val batteryPct: Int,
  val chargeWatts: Float = 0f,
)

@Dao
interface HabitInteractionDao {
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entry: HabitInteractionEntity): Long

  @Query("SELECT * FROM habit_interactions ORDER BY timestampMs DESC LIMIT :limit")
  suspend fun getRecentEvents(limit: Int = 180): List<HabitInteractionEntity>

  @Query("SELECT COUNT(*) FROM habit_interactions WHERE eventType IN (:types)")
  suspend fun countByTypes(types: List<String>): Int

  @Query("DELETE FROM habit_interactions WHERE timestampMs < :cutoffMs")
  suspend fun pruneOlderThan(cutoffMs: Long): Int
}

@Database(
  entities = [HabitEntry::class, HabitInteractionEntity::class],
  version = 2,
  exportSchema = false,
)
@TypeConverters(FloatArrayConverters::class)
abstract class HabitDatabase : RoomDatabase() {
  abstract fun habitDao(): HabitDao

  abstract fun habitInteractionDao(): HabitInteractionDao

  companion object {
    @Volatile private var instance: HabitDatabase? = null

    fun getInstance(context: Context): HabitDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
              context.applicationContext,
              HabitDatabase::class.java,
              "living_pet_habits.db",
            )
              .fallbackToDestructiveMigration()
              .build()
              .also { instance = it }
        }
    }
  }
}

data class HabitMatch(
  val entry: HabitEntry,
  val similarity: Float,
)

class HabitMemoryManager(
  private val database: HabitDatabase,
) {
  private val dao = database.habitDao()

  fun observeRecentHabits(limit: Int = 25): Flow<List<HabitEntry>> = dao.observeRecent(limit)

  suspend fun recordHourlySummaryIfDue(
    snapshot: EnvironmentSnapshot,
    mood: PetAction,
    brain: CognitiveBrain,
    nowMs: Long = System.currentTimeMillis(),
    minIntervalMs: Long = ONE_HOUR_MS,
  ): HabitEntry? =
    withContext(Dispatchers.IO) {
      val latest = dao.getLatest()
      if (latest != null && (nowMs - latest.timestampMs) < minIntervalMs && latest.hourOfDay == snapshot.hr) {
        return@withContext null
      }

      val summary =
        String.format(
          Locale.US,
          "hr=%02d cat=%s mood=%s bat=%d%% temp=%.1fC lux=%.0f steps=%d",
          snapshot.hr,
          snapshot.appCat,
          mood.name,
          snapshot.bat,
          snapshot.tempC,
          snapshot.lux,
          snapshot.steps1h,
        )
      val vec = brain.embed(summary, snapshot)
      val entry =
        HabitEntry(
          timestampMs = nowMs,
          hourOfDay = snapshot.hr,
          summary = summary,
          dominantMood = mood.name,
          avgTempC = snapshot.tempC,
          avgLux = snapshot.lux,
          totalSteps = snapshot.steps1h,
          isConsolidated = false,
          embedding = vec,
        )
      val id = dao.insert(entry)
      entry.copy(id = id)
    }

  suspend fun findClosestHabit(
    snapshot: EnvironmentSnapshot,
    brain: CognitiveBrain,
  ): HabitMatch? =
    withContext(Dispatchers.IO) {
      val candidates = dao.getRecentOnce(limit = 72)
      if (candidates.isEmpty()) return@withContext null

      val probeText =
        String.format(
          Locale.US,
          "hr=%02d cat=%s bat=%d%% temp=%.1fC lux=%.0f",
          snapshot.hr,
          snapshot.appCat,
          snapshot.bat,
          snapshot.tempC,
          snapshot.lux,
        )
      val probeVec = brain.embed(probeText, snapshot)

      var best: HabitMatch? = null
      for (entry in candidates) {
        val sim = cosineSimilarity(probeVec, entry.embedding)
        if (best == null || sim > best.similarity) {
          best = HabitMatch(entry = entry, similarity = sim)
        }
      }
      best?.takeIf { it.similarity >= 0.45f }
    }

  companion object {
    private const val ONE_HOUR_MS = 60 * 60 * 1000L

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
      val len = minOf(a.size, b.size)
      if (len == 0) return 0f
      var dot = 0f
      var normA = 0f
      var normB = 0f
      for (i in 0 until len) {
        dot += a[i] * b[i]
        normA += a[i] * a[i]
        normB += b[i] * b[i]
      }
      val denom = sqrt(normA) * sqrt(normB)
      return if (denom > 1e-6f) (dot / denom).coerceIn(-1f, 1f) else 0f
    }
  }
}
