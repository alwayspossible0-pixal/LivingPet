// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.memory

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.Locale
import java.util.concurrent.TimeUnit
import com.manas.livingpet.brain.CactusCliBrain
import com.manas.livingpet.brain.CactusModelManager
import com.manas.livingpet.brain.DeterministicFallbackBrain
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.PetStateVector

class SleepConsolidationWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val db = HabitDatabase.getInstance(applicationContext)
    val dao = db.habitDao()
    val nowMs = System.currentTimeMillis()

    val pending = dao.getUnconsolidated()
    if (pending.isNotEmpty()) {
      val modelManager = CactusModelManager.getInstance(applicationContext)
      val fallbackBrain = DeterministicFallbackBrain()
      val cliBrain = CactusCliBrain(applicationContext, modelManager, fallbackBrain)
      val isNativeReady = modelManager.verifyReadiness().isReady

      val groupedByBlock = pending.groupBy { entry -> entry.hourOfDay / 6 }
      for ((blockIdx, entries) in groupedByBlock) {
        val blockLabel =
          when (blockIdx) {
            0 -> "NIGHT(00-05)"
            1 -> "MORNING(06-11)"
            2 -> "AFTERNOON(12-17)"
            else -> "EVENING(18-23)"
          }
        val topMood =
          entries.groupingBy { it.dominantMood }.eachCount().maxByOrNull { it.value }?.key
            ?: "IDLE"
        val avgTemp = entries.map { it.avgTempC }.average().toFloat()
        val avgLux = entries.map { it.avgLux }.average().toFloat()
        val totalSteps = entries.sumOf { it.totalSteps }

        val rawDigest =
          String.format(
            Locale.US,
            "ROUTINE %s mood=%s n=%d avgT=%.1fC avgLx=%.0f steps=%d",
            blockLabel,
            topMood,
            entries.size,
            avgTemp,
            avgLux,
            totalSteps,
          )

        val consolidatedSummary =
          if (isNativeReady) {
            val probeSnap =
              EnvironmentSnapshot(
                hr = blockIdx * 6,
                lux = avgLux,
                bat = 80,
                chg = true,
                chargeWatts = 20f,
                tempC = avgTemp,
                scrMin = 15,
                appCat = "SYSTEM",
                steps1h = totalSteps,
                idleMin = 60,
                prevMood = topMood,
              )
            val eval = cliBrain.decide(probeSnap, PetStateVector(), habitHint = rawDigest)
            "$rawDigest · ${eval.decision.line}"
          } else {
            rawDigest
          }

        val vec = fallbackBrain.embed(consolidatedSummary)
        dao.insert(
          HabitEntry(
            timestampMs = nowMs,
            hourOfDay = blockIdx * 6,
            summary = "CONSOLIDATED · $consolidatedSummary",
            dominantMood = topMood,
            avgTempC = avgTemp,
            avgLux = avgLux,
            totalSteps = totalSteps,
            isConsolidated = true,
            embedding = vec,
          ),
        )
      }

      dao.markConsolidated(pending.map { it.id })
    }

    val sevenDaysCutoff = nowMs - SEVEN_DAYS_MS
    dao.pruneOlderThan(sevenDaysCutoff)

    return Result.success()
  }

  companion object {
    private const val WORK_NAME = "living_pet_sleep_consolidation"
    private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L

    fun schedule(context: Context) {
      val constraints =
        Constraints.Builder()
          .setRequiresCharging(true)
          .setRequiresDeviceIdle(true)
          .build()

      val request =
        PeriodicWorkRequestBuilder<SleepConsolidationWorker>(24, TimeUnit.HOURS)
          .setConstraints(constraints)
          .build()

      WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
        WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
      )
    }

    fun runNowForDebug(context: Context) {
      val request = OneTimeWorkRequestBuilder<SleepConsolidationWorker>().build()
      WorkManager.getInstance(context.applicationContext).enqueue(request)
    }
  }
}
