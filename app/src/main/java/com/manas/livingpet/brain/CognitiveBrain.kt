/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Brain / Cognitive Engine & Local Daemon Diagnostics
 */
package com.manas.livingpet.brain

import android.content.Context
import android.os.SystemClock
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.NeedleDecision
import com.manas.livingpet.core.NetworkResiliencePolicy
import com.manas.livingpet.core.OfflineQueuedTaskKind
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.SecuritySanitizer

data class BrainEvaluation(
  val decision: NeedleDecision,
  val engineUsed: String,
  val promptUsed: String,
  val rawOutput: String,
  val latencyMs: Long = 0L,
)

data class CactusDiagnostics(
  val lastNativeStatus: String = "Idle (not yet queried)",
  val lastNativeLatencyMs: Long = 0L,
  val lastRawOutputOrError: String = "Tap Restart & Test Cactus Daemon or Force Think to inspect live HTTP daemon output.",
  val daemonAlive: Boolean = false,
  val activePort: Int = CactusDaemonManager.DAEMON_PORT,
  val updatedAtMs: Long = 0L,
) {
  fun toFormattedText(): String {
    return buildString {
      append("Status: ").append(lastNativeStatus)
      append("\nDaemon :").append(activePort).append(": ").append(if (daemonAlive) "ONLINE" else "OFFLINE")
      append(" · Latency: ").append(lastNativeLatencyMs).append(" ms")
      if (lastRawOutputOrError.isNotBlank()) {
        append("\n---\n").append(lastRawOutputOrError)
      }
    }
  }
}

interface CognitiveBrain {
  val engineName: String

  suspend fun decide(
    snapshot: EnvironmentSnapshot,
    state: PetStateVector,
    habitHint: String? = null,
  ): BrainEvaluation

  suspend fun embed(text: String, snapshot: EnvironmentSnapshot? = null): FloatArray
}

class DeterministicFallbackBrain : CognitiveBrain {

  override val engineName: String = ENGINE_FALLBACK

  private val json = Json { encodeDefaults = true }

  override suspend fun decide(
    snapshot: EnvironmentSnapshot,
    state: PetStateVector,
    habitHint: String?,
  ): BrainEvaluation =
    withContext(Dispatchers.Default) {
      val start = SystemClock.elapsedRealtime()
      val prompt = buildCompactPrompt(snapshot, state, habitHint)
      val decision = evaluateEnvironment(snapshot, state, habitHint)
      val raw = json.encodeToString(decision)
      val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
      BrainEvaluation(
        decision = decision,
        engineUsed = engineName,
        promptUsed = prompt,
        rawOutput = raw,
        latencyMs = elapsed,
      )
    }

  override suspend fun embed(text: String, snapshot: EnvironmentSnapshot?): FloatArray {
    return compute64DimEmbedding(text, snapshot)
  }

  private fun evaluateEnvironment(
    s: EnvironmentSnapshot,
    state: PetStateVector,
    habitHint: String?,
  ): NeedleDecision {
    val variant = ((s.hr + s.bat + s.steps1h + s.scrMin) % 3)

    // Real battery temperature only: PANT only above 42°C (or >=43°C while charging)
    if (s.tempC >= 43.0f || (s.tempC > 42.0f && !s.chg)) {
      val line =
        when (variant) {
          0 -> String.format(Locale.US, "%.1f°C battery crest. Cooling fins open.", s.tempC)
          1 -> String.format(Locale.US, "Battery warm at %.1f°C. Venting heat.", s.tempC)
          else -> String.format(Locale.US, "Thermal crest %.1f°C. Seeking shade.", s.tempC)
        }
      return NeedleDecision(
        act = PetAction.PANT,
        dE = -0.02f,
        dA = -0.01f,
        int = (0.72f + state.heatStress * 0.25f).coerceIn(0.6f, 1.0f),
        line = line,
      )
    }

    // Prioritize EAT whenever charging is active (unless real battery >= 43°C)
    if (s.chg) {
      return NeedleDecision(
        act = PetAction.EAT,
        dE = 0.08f,
        dA = 0.04f,
        int = if (s.chargeWatts >= 30f) 0.92f else 0.68f,
        line = String.format(Locale.US, "Charging at %.1fW · %d%% battery.", s.chargeWatts, s.bat),
      )
    }

    if (s.bat <= 15 || state.energy <= 0.15f || (s.hr in 0..5 && s.lux < 12f && s.idleMin >= 10)) {
      val line =
        when {
          s.bat <= 15 -> "Battery at ${s.bat}%. Dimming core to save sparks."
          s.lux < 5f -> "Midnight hush (${s.lux.toInt()} lx). Drifting in sleep mode."
          else -> "Low reserves (${s.bat}%). Curled up in AMOLED shadow."
        }
      return NeedleDecision(
        act = PetAction.SLEEP,
        dE = 0.02f,
        dA = 0.0f,
        int = 0.34f,
        line = line,
      )
    }

    if (s.idleMin > 180 && state.affection < 0.50f) {
      return NeedleDecision(
        act = PetAction.GLARE,
        dE = -0.01f,
        dA = -0.04f,
        int = 0.78f,
        line = "Quiet for ${s.idleMin}m. Staring from the glass.",
      )
    }

    if (s.steps1h >= 300 || s.appCat == "GAME") {
      val line =
        if (s.appCat == "GAME") "Game loop active · ${s.scrMin}m session. Reflexes locked!"
        else "Pacing ${s.steps1h} steps/hr. Energy sparking!"
      return NeedleDecision(
        act = PetAction.PLAY,
        dE = -0.01f,
        dA = 0.05f,
        int = 0.86f,
        line = line,
      )
    }

    if (s.lux >= 450f || s.appCat in setOf("PRODUCTIVITY", "TOOLS", "MAPS", "NEWS")) {
      val line =
        when {
          s.lux >= 1500f -> String.format(Locale.US, "Bright sun (%.0f lx)! Scanning horizon.", s.lux)
          habitHint != null && variant == 2 -> "Habit sync: ${habitHint.take(36)}"
          else -> "Focused on ${s.appCat.lowercase()} · ${s.scrMin}m flow."
        }
      return NeedleDecision(
        act = PetAction.CURIOUS,
        dE = 0.0f,
        dA = 0.03f,
        int = 0.72f,
        line = line,
      )
    }

    if (state.affection >= 0.74f && state.energy >= 0.50f) {
      val line =
        when {
          s.appCat == "MEDIA" -> "Vibing to media stream · ${s.bat}% power."
          s.appCat == "SOCIAL" -> "Social chatter nearby. Ears perked."
          else -> String.format(Locale.US, "Bond radiant · %.1f°C · %d%%.", s.tempC, s.bat)
        }
      return NeedleDecision(
        act = PetAction.HAPPY,
        dE = 0.01f,
        dA = 0.03f,
        int = 0.76f,
        line = line,
      )
    }

    val idleLine =
      when {
        s.lux < 18f -> String.format(Locale.US, "Low light %.0f lx · quiet pulse.", s.lux)
        s.scrMin > 45 -> "Long ${s.scrMin}m screen stretch. Stay hydrated."
        else -> String.format(Locale.US, "Habitat calm · %.1f°C · %d%%.", s.tempC, s.bat)
      }
    return NeedleDecision(
      act = PetAction.IDLE,
      dE = 0.0f,
      dA = 0.01f,
      int = 0.48f,
      line = idleLine,
    )
  }

  companion object {
    const val ENGINE_FALLBACK = "FALLBACK"

    private fun appCategoryCode(appCat: String): Int {
      return when (appCat.uppercase(Locale.US)) {
        "PRODUCTIVITY" -> 1
        "TOOLS" -> 2
        "GAME" -> 3
        "MEDIA" -> 4
        "SOCIAL" -> 5
        "MAPS" -> 6
        "NEWS" -> 7
        else -> 0
      }
    }

    fun buildCompactPrompt(
      s: EnvironmentSnapshot,
      state: PetStateVector,
      habitHint: String? = null,
    ): String {
      return String.format(
        Locale.US,
        "{\"h\":%d,\"l\":%d,\"b\":%d,\"c\":%d,\"w\":%d,\"t\":%.1f,\"s\":%d,\"u\":%d,\"k\":%d,\"i\":%d,\"e\":%.2f,\"a\":%.2f}",
        s.hr,
        s.lux.toInt(),
        s.bat,
        if (s.chg) 1 else 0,
        if (s.chg) s.chargeWatts.toInt() else 0,
        s.tempC,
        s.scrMin,
        appCategoryCode(s.appCat),
        s.steps1h,
        s.idleMin,
        state.energy,
        state.affection,
      )
    }

    fun compute64DimEmbedding(text: String, snapshot: EnvironmentSnapshot? = null): FloatArray {
      val vec = FloatArray(64)

      if (snapshot != null) {
        vec[0] = (snapshot.hr / 23f).coerceIn(0f, 1f)
        vec[1] = (snapshot.lux / 2000f).coerceIn(0f, 1f)
        vec[2] = (snapshot.bat / 100f).coerceIn(0f, 1f)
        vec[3] = if (snapshot.chg) 1f else 0f
        vec[4] = (snapshot.chargeWatts / 100f).coerceIn(0f, 1f)
        vec[5] = ((snapshot.tempC - 20f) / 30f).coerceIn(0f, 1f)
        vec[6] = (snapshot.scrMin / 120f).coerceIn(0f, 1f)
        vec[7] = (snapshot.steps1h / 2000f).coerceIn(0f, 1f)
        vec[8] = (snapshot.idleMin / 360f).coerceIn(0f, 1f)
        vec[9] = if (snapshot.appCat == "GAME") 1f else 0f
        vec[10] = if (snapshot.appCat == "PRODUCTIVITY") 1f else 0f
        vec[11] = if (snapshot.appCat in setOf("SOCIAL", "MEDIA")) 1f else 0f
      }

      val normalized = text.lowercase(Locale.US).trim()
      if (normalized.isNotEmpty()) {
        val tokens = normalized.split(" ", "=", ",", "·", ":", ";").filter { it.isNotBlank() }
        for (token in tokens) {
          val h1 = abs(token.hashCode()) % 52
          val h2 = abs((token.hashCode() * 31) xor 0x5A5A) % 52
          vec[12 + h1] += 1.0f
          vec[12 + h2] += 0.5f
        }
      }

      var normSq = 0f
      for (v in vec) normSq += v * v
      val norm = sqrt(normSq)
      if (norm > 1e-6f) {
        for (i in vec.indices) vec[i] /= norm
      } else {
        vec[0] = 1f
      }
      return vec
    }
  }
}

typealias CactusCliBrain = CactusDaemonBrain

/**
 * Persistent Root HTTP Daemon Client for Cactus Needle 3 (`http://127.0.0.1:18088`).
 * Auto-starts daemon via su if needed, resets session (`/reset`), queries `/complete`,
 * parses tool calls flexibly, and logs status/latency/raw errors without silent failures.
 */
class CactusDaemonBrain(
  private val context: Context,
  private val modelManager: CactusModelManager = CactusModelManager.getInstance(context),
  private val fallbackBrain: DeterministicFallbackBrain = DeterministicFallbackBrain(),
  internal val daemonClient: CactusDaemonClient = CactusDaemonClient(modelManager.daemonManager),
  private val cloudKeyProvider: () -> Pair<String, String> = { "" to "" },
  private val cloudDecisionFetcher: (suspend (String, String, String) -> AiNeonPetGenerator.ProviderTextResult)? = null,
) : CognitiveBrain {

  override val engineName: String
    get() = if (modelManager.status.value.isReady) ENGINE_NEEDLE_3 else fallbackBrain.engineName

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }

  internal fun socketConfigForVerification(): CactusDaemonClient.SocketClientConfig =
    daemonClient.socketConfigForVerification()

  private val _diagnostics = MutableStateFlow(CactusDiagnostics())
  val diagnostics: StateFlow<CactusDiagnostics> = _diagnostics.asStateFlow()

  private val _diagnosticsText = MutableStateFlow(_diagnostics.value.toFormattedText())
  val diagnosticsText: StateFlow<String> = _diagnosticsText.asStateFlow()

  private val fallbackLogLock = Any()
  private var lastFallbackLogMessage: String? = null
  private var lastFallbackLogAtMs: Long = 0L
  @Volatile private var lastBackgroundCloudAtMs: Long = 0L

  private fun recordFallbackLog(isWarnOnly: Boolean, message: String) {
    val normalized = SecuritySanitizer.redactSecrets(message.trim())
    val nowMs = System.currentTimeMillis()
    val shouldSkip =
      synchronized(fallbackLogLock) {
        if (lastFallbackLogMessage == normalized && (nowMs - lastFallbackLogAtMs) < FALLBACK_LOG_DEDUP_WINDOW_MS) {
          true
        } else {
          lastFallbackLogMessage = normalized
          lastFallbackLogAtMs = nowMs
          false
        }
      }
    if (shouldSkip) return
    if (isWarnOnly) {
      AppLogcatManager.recordWarn("CactusDaemon", normalized)
    } else {
      AppLogcatManager.recordError("CactusDaemon", normalized)
    }
  }

  private fun publishDiagnostics(
    status: String,
    latencyMs: Long,
    rawOrError: String,
    daemonAlive: Boolean,
  ) {
    val livePort = modelManager.activeDaemonPort
    val diag =
      CactusDiagnostics(
        lastNativeStatus = SecuritySanitizer.redactSecrets(status),
        lastNativeLatencyMs = latencyMs,
        lastRawOutputOrError = SecuritySanitizer.redactSecrets(rawOrError),
        daemonAlive = daemonAlive,
        activePort = livePort,
        updatedAtMs = System.currentTimeMillis(),
      )
    _diagnostics.value = diag
    _diagnosticsText.value = diag.toFormattedText()
    modelManager.updateDaemonRunning(daemonAlive)
  }

  fun refreshDiagnosticsIfDaemonHealthy(): Boolean {
    val alive = modelManager.isDaemonReachable(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)
    val prev = _diagnostics.value
    val livePort = modelManager.activeDaemonPort
    if (alive && (!prev.daemonAlive || prev.activePort != livePort || prev.lastNativeStatus.contains("fallback", ignoreCase = true) || prev.lastNativeStatus.contains("EOF", ignoreCase = true) || prev.lastNativeStatus.contains("failed", ignoreCase = true))) {
      publishDiagnostics(
        status = "NEEDLE-3 DAEMON ONLINE (:$livePort)",
        latencyMs = prev.lastNativeLatencyMs,
        rawOrError = prev.lastRawOutputOrError,
        daemonAlive = true,
      )
    }
    return alive
  }

  override suspend fun decide(
    snapshot: EnvironmentSnapshot,
    state: PetStateVector,
    habitHint: String?,
  ): BrainEvaluation = decideWithMode(snapshot, state, habitHint, isBackgroundTick = false)

  suspend fun decideWithMode(
    snapshot: EnvironmentSnapshot,
    state: PetStateVector,
    habitHint: String?,
    isBackgroundTick: Boolean,
  ): BrainEvaluation =
    withContext(Dispatchers.IO) {
      val prompt = DeterministicFallbackBrain.buildCompactPrompt(snapshot, state, habitHint)
      val status = modelManager.verifyReadiness()

      if (!status.isReady) {
        tryCloudByokFallback(
          prompt = prompt,
          snapshot = snapshot,
          state = state,
          isBackgroundTick = isBackgroundTick,
          daemonAlive = false,
          fallbackReason = "Offline daemon assets not installed",
        )?.let { return@withContext it }

        val reason = "Assets not ready (exec=${status.engineDeployedExecutable}, modelMB=${"%.1f".format(status.modelSizeMb)})"
        recordFallbackLog(isWarnOnly = true, message = "LOCAL FALLBACK: $reason")
        publishDiagnostics(
          status = "Assets not ready (download in Settings -> Offline AI or use BYOK)",
          latencyMs = 0L,
          rawOrError = reason,
          daemonAlive = false,
        )
        return@withContext fallbackBrain.decide(snapshot, state, habitHint)
      }

      val startMs = SystemClock.elapsedRealtime()
      val daemonUp = modelManager.ensureRunning()
      val activePort = modelManager.activeDaemonPort
      if (!daemonUp) {
        val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
        tryCloudByokFallback(
          prompt = prompt,
          snapshot = snapshot,
          state = state,
          isBackgroundTick = isBackgroundTick,
          daemonAlive = false,
          fallbackReason = "Daemon offline on :$activePort",
        )?.let { return@withContext it }

        val fullDiag = modelManager.readFullDaemonDiagnostics()
        recordFallbackLog(
          isWarnOnly = false,
          message = "LOCAL FALLBACK: Daemon failed to bind 127.0.0.1:$activePort",
        )
        publishDiagnostics(
          status = "Daemon failed to bind 127.0.0.1:$activePort",
          latencyMs = elapsedMs,
          rawOrError = fullDiag,
          daemonAlive = false,
        )
        return@withContext fallbackBrain.decide(snapshot, state, habitHint)
      }

      val inferStartMs = SystemClock.elapsedRealtime()
      val recovery =
        executeWithTruncationRecovery(
          initialPrompt = prompt,
          snapshot = snapshot,
          state = state,
          coalesceIfBusy = isBackgroundTick,
        )
      val httpOutcome = recovery.outcome
      if (httpOutcome.isCoalescedBusy) {
        return@withContext fallbackBrain.decide(snapshot, state, habitHint)
      }
      val latencyMs = (SystemClock.elapsedRealtime() - inferStartMs).coerceAtLeast(1L)

      if (httpOutcome.rawBody != null && httpOutcome.error == null && !recovery.stillTruncated) {
        val parsed = parseToolCallDecision(httpOutcome.rawBody, snapshot, state)
        if (parsed != null) {
          val logTail = modelManager.readDaemonLogTail()
          val statusLabel =
            when {
              recovery.recoveredFromStreamError && recovery.retriedDueToTruncation ->
                "NEEDLE-3 DAEMON OK (${parsed.act.name}, respawn + concise retry)"
              recovery.recoveredFromStreamError ->
                "NEEDLE-3 DAEMON OK (${parsed.act.name}, auto-respawned)"
              recovery.retriedDueToTruncation ->
                "NEEDLE-3 DAEMON OK (${parsed.act.name}, concise retry)"
              else -> "NEEDLE-3 DAEMON OK (${parsed.act.name})"
            }
          publishDiagnostics(
            status = statusLabel,
            latencyMs = latencyMs,
            rawOrError =
              buildString {
                append("RAW RESPONSE:\n").append(httpOutcome.rawBody.trim())
                if (logTail.isNotBlank()) {
                  append("\n\nDAEMON LOG TAIL:\n").append(logTail)
                }
              },
            daemonAlive = true,
          )
          return@withContext BrainEvaluation(
            decision = parsed,
            engineUsed = ENGINE_NEEDLE_3,
            promptUsed = recovery.promptUsed,
            rawOutput = httpOutcome.rawBody.trim(),
            latencyMs = latencyMs,
          )
        } else {
          val reachableAfter = modelManager.isDaemonReachable(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)
          recordFallbackLog(
            isWarnOnly = false,
            message = "LOCAL FALLBACK: JSON tool-call parse failed: ${httpOutcome.rawBody.take(180)}",
          )
          val fullDiag = modelManager.readFullDaemonDiagnostics()
          publishDiagnostics(
            status = "Parse failed (fallback used)",
            latencyMs = latencyMs,
            rawOrError =
              buildString {
                append("RAW RESPONSE:\n").append(httpOutcome.rawBody.trim())
                append("\n\n").append(fullDiag)
              },
            daemonAlive = reachableAfter,
          )
        }
      } else if (recovery.stillTruncated) {
        val reachableAfter = modelManager.isDaemonReachable(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)
        // Silently fall back cleanly without surfacing ERROR/FATAL noise on truncated tool calls
        val fullDiag = modelManager.readFullDaemonDiagnostics()
        publishDiagnostics(
          status = "Tool call truncated -> local fallback active",
          latencyMs = latencyMs,
          rawOrError =
            buildString {
              append("RAW RESPONSE:\n").append(httpOutcome.rawBody?.trim().orEmpty())
              append("\n\n").append(fullDiag)
            },
          daemonAlive = reachableAfter,
        )
      } else {
        val transientStream = isTransientStreamError(httpOutcome)
        val streamNote =
          if (transientStream) "Daemon stream reset (unexpected end of stream)"
          else "Daemon HTTP error (${httpOutcome.error ?: "empty response"})"
        recordFallbackLog(
          isWarnOnly = transientStream,
          message = "LOCAL FALLBACK: $streamNote",
        )
        val fullDiag = modelManager.readFullDaemonDiagnostics()
        val daemonReachable = modelManager.isDaemonReachable(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)
        val currentPort = modelManager.activeDaemonPort
        publishDiagnostics(
          status =
            when {
              daemonReachable && httpOutcome.didAutoRespawn ->
                "NEEDLE-3 DAEMON ONLINE (:$currentPort respawned; fallback on retry)"
              isTransientStreamError(httpOutcome) -> "Socket EOF/reset (fallback used)"
              else -> "HTTP error (fallback used): ${httpOutcome.error ?: "empty response"}"
            },
          latencyMs = latencyMs,
          rawOrError =
            buildString {
              if (!httpOutcome.rawBody.isNullOrBlank()) {
                append("HTTP BODY:\n").append(httpOutcome.rawBody.trim()).append("\n\n")
              }
              append("SOCKET HEALTH: ")
                .append(if (daemonReachable) "LISTENING :$currentPort" else "UNREACHABLE :$currentPort")
                .append('\n')
              append("ERROR: ").append(httpOutcome.error ?: "unknown")
              append("\n\n").append(fullDiag)
            },
          daemonAlive = daemonReachable,
        )
      }

      tryCloudByokFallback(
        prompt = prompt,
        snapshot = snapshot,
        state = state,
        isBackgroundTick = isBackgroundTick,
        daemonAlive = modelManager.isDaemonReachable(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS),
        fallbackReason = "Offline daemon unavailable",
      )?.let { return@withContext it }

      fallbackBrain.decide(snapshot, state, habitHint)
    }

  internal suspend fun tryCloudByokFallback(
    prompt: String,
    snapshot: EnvironmentSnapshot,
    state: PetStateVector,
    isBackgroundTick: Boolean,
    daemonAlive: Boolean,
    fallbackReason: String,
  ): BrainEvaluation? {
    val (geminiKey, groqKey) = cloudKeyProvider()
    if (geminiKey.isBlank() && groqKey.isBlank()) return null

    val now = System.currentTimeMillis()
    if (isBackgroundTick && (now - lastBackgroundCloudAtMs) < CLOUD_BG_COOLDOWN_MS) {
      return null
    }
    if (isBackgroundTick) {
      lastBackgroundCloudAtMs = now
    }

    if (cloudDecisionFetcher == null && !NetworkResiliencePolicy.inspectConnection(context).isConnected) {
      NetworkResiliencePolicy.enqueueOfflineTask(
        OfflineQueuedTaskKind.BRAIN_SYNC,
        "Queued mood sync (${snapshot.bat}% bat, ${snapshot.appCat})",
      )
      publishDiagnostics(
        status = "OFFLINE QUEUE -> Local brain active ($fallbackReason)",
        latencyMs = 0L,
        rawOrError = "Offline — queued BYOK brain sync without interrupting local state.",
        daemonAlive = daemonAlive,
      )
      return null
    }

    val startMs = SystemClock.elapsedRealtime()
    val cloudRes =
      runCatching {
        cloudDecisionFetcher?.invoke(prompt, geminiKey, groqKey)
          ?: AiNeonPetGenerator.requestPetDecisionDualProviders(
            compactPromptJson = prompt,
            geminiApiKey = geminiKey,
            groqApiKey = groqKey,
            isOnline = NetworkResiliencePolicy.inspectConnection(context).isConnected,
          )
      }.getOrNull() ?: return null
    val raw = cloudRes.content ?: return null
    val parsed = parseToolCallDecision(raw, snapshot, state) ?: return null
    val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
    val engineLabel = "CLOUD BYOK (${cloudRes.providerLabel})"
    publishDiagnostics(
      status = "$engineLabel -> ${parsed.act.name} ($fallbackReason)",
      latencyMs = elapsed,
      rawOrError = SecuritySanitizer.redactSecrets(raw.trim()),
      daemonAlive = daemonAlive,
    )
    return BrainEvaluation(
      decision = parsed,
      engineUsed = engineLabel,
      promptUsed = prompt,
      rawOutput = SecuritySanitizer.redactSecrets(raw.trim()),
      latencyMs = elapsed,
    )
  }

  suspend fun restartAndTestDaemon(
    snapshot: EnvironmentSnapshot,
    state: PetStateVector,
  ): BrainEvaluation =
    withContext(Dispatchers.IO) {
      val prompt = DeterministicFallbackBrain.buildCompactPrompt(snapshot, state, "test")
      val readiness = modelManager.verifyReadiness()
      if (!readiness.isReady) {
        val msg = "Assets missing (exec=${readiness.engineDeployedExecutable}, modelMB=${"%.1f".format(readiness.modelSizeMb)})"
        publishDiagnostics(status = msg, latencyMs = 0L, rawOrError = msg, daemonAlive = false)
        return@withContext fallbackBrain.decide(snapshot, state, null)
      }

      val startRestartMs = SystemClock.elapsedRealtime()
      val started = modelManager.restartDaemon()
      val activePort = modelManager.activeDaemonPort
      if (!started) {
        val fullDiag = modelManager.readFullDaemonDiagnostics()
        val elapsed = (SystemClock.elapsedRealtime() - startRestartMs).coerceAtLeast(1L)
        recordFallbackLog(
          isWarnOnly = false,
          message = "LOCAL FALLBACK: Daemon restart failed on :$activePort",
        )
        publishDiagnostics(
          status = "Daemon restart failed on :$activePort",
          latencyMs = elapsed,
          rawOrError = fullDiag,
          daemonAlive = false,
        )
        return@withContext fallbackBrain.decide(snapshot, state, null)
      }

      val startInferMs = SystemClock.elapsedRealtime()
      val recovery = executeWithTruncationRecovery(prompt, snapshot, state)
      val outcome = recovery.outcome
      val latencyMs = (SystemClock.elapsedRealtime() - startInferMs).coerceAtLeast(1L)
      val parsed =
        if (!recovery.stillTruncated) outcome.rawBody?.let { parseToolCallDecision(it, snapshot, state) }
        else null

      if (parsed != null && outcome.error == null) {
        val rawBodyText = outcome.rawBody?.trim().orEmpty()
        val logTail = modelManager.readDaemonLogTail()
        publishDiagnostics(
          status =
            when {
              recovery.retriedDueToTruncation && recovery.recoveredFromStreamError ->
                "RESTART & TEST PASSED (${parsed.act.name}, stream + concise retry)"
              recovery.retriedDueToTruncation ->
                "RESTART & TEST PASSED (${parsed.act.name}, concise retry)"
              recovery.recoveredFromStreamError ->
                "RESTART & TEST PASSED (${parsed.act.name}, stream recovered)"
              else -> "RESTART & TEST PASSED (${parsed.act.name})"
            },
          latencyMs = latencyMs,
          rawOrError =
            buildString {
              append("RAW RESPONSE:\n").append(rawBodyText)
              if (logTail.isNotBlank()) {
                append("\n\nDAEMON LOG TAIL:\n").append(logTail)
              }
            },
          daemonAlive = true,
        )
        BrainEvaluation(
          decision = parsed,
          engineUsed = ENGINE_NEEDLE_3,
          promptUsed = recovery.promptUsed,
          rawOutput = rawBodyText,
          latencyMs = latencyMs,
        )
      } else {
        val isStreamErr = isTransientStreamError(outcome)
        val reason =
          when {
            recovery.stillTruncated -> "Tool call truncated after concise retry"
            isStreamErr -> "Daemon stream reset (unexpected end of stream)"
            else -> outcome.error ?: "Unparseable JSON"
          }
        recordFallbackLog(
          isWarnOnly = recovery.stillTruncated || isStreamErr,
          message =
            if (recovery.stillTruncated) TRUNCATED_FALLBACK_LOG_MESSAGE
            else "LOCAL FALLBACK: Daemon test failed: $reason",
        )
        val daemonReachable = modelManager.isDaemonReachable()
        val fullDiag = modelManager.readFullDaemonDiagnostics()
        publishDiagnostics(
          status = "RESTART TEST FAILED: $reason",
          latencyMs = latencyMs,
          rawOrError =
            buildString {
              if (!outcome.rawBody.isNullOrBlank()) {
                append("RAW RESPONSE:\n").append(outcome.rawBody.trim()).append("\n\n")
              } else {
                append("SOCKET HEALTH: ")
                  .append(if (daemonReachable) "LISTENING :$activePort" else "UNREACHABLE :$activePort")
                  .append('\n')
                append("ERROR: ").append(outcome.error ?: reason).append("\n\n")
              }
              append(fullDiag)
            },
          daemonAlive = daemonReachable,
        )
        fallbackBrain.decide(snapshot, state, null)
      }
    }

  override suspend fun embed(text: String, snapshot: EnvironmentSnapshot?): FloatArray {
    return fallbackBrain.embed(text, snapshot)
  }

  internal data class HttpCallOutcome(
    val rawBody: String?,
    val error: String?,
    val isStreamFailure: Boolean = false,
    val isCoalescedBusy: Boolean = false,
    val didAutoRespawn: Boolean = false,
  )

  internal data class TruncationRecoveryResult(
    val outcome: HttpCallOutcome,
    val promptUsed: String,
    val retriedDueToTruncation: Boolean,
    val stillTruncated: Boolean,
    val recoveredFromStreamError: Boolean = false,
  )

  internal fun isTruncatedToolCallResponse(rawBody: String?): Boolean {
    if (rawBody.isNullOrBlank()) return false
    if (rawBody.contains("\"error_code\":\"truncated\"", ignoreCase = true) ||
      rawBody.contains("tool call truncated", ignoreCase = true)
    ) {
      return true
    }
    val startIdx = rawBody.indexOf('{')
    val endIdx = rawBody.lastIndexOf('}')
    if (startIdx < 0 || endIdx <= startIdx) return false
    val obj = runCatching {
      json.parseToJsonElement(rawBody.substring(startIdx, endIdx + 1)).jsonObject
    }.getOrNull() ?: return false
    val errCode = (obj["error_code"] as? JsonPrimitive)?.content
    val errMsg = (obj["error"] as? JsonPrimitive)?.content
    val success = (obj["success"] as? JsonPrimitive)?.booleanOrNull
    return errCode.equals("truncated", ignoreCase = true) ||
      (success == false && errMsg?.contains("truncated", ignoreCase = true) == true)
  }

  internal fun isTransientStreamError(outcome: HttpCallOutcome): Boolean {
    if (outcome.isStreamFailure) return true
    return daemonClient.isStreamOrConnectionFailure(outcome.error, outcome.isStreamFailure)
  }

  internal fun buildConciseRetryPrompt(
    snapshot: EnvironmentSnapshot,
    state: PetStateVector,
  ): String {
    return String.format(
      Locale.US,
      "{\"b\":%d,\"t\":%.1f,\"c\":%d,\"w\":%d,\"l\":%d}",
      snapshot.bat,
      snapshot.tempC,
      if (snapshot.chg) 1 else 0,
      if (snapshot.chg) snapshot.chargeWatts.toInt() else 0,
      snapshot.lux.toInt(),
    )
  }

  internal fun buildCompleteRequestBody(
    promptText: String,
    maxTokensOverride: Int? = DEFAULT_COMPLETE_MAX_TOKENS,
  ): String = daemonClient.buildCompleteRequestBody(promptText, maxTokensOverride)

  internal suspend fun executeWithStreamRetry(
    requester: suspend () -> HttpCallOutcome,
    onReconnect: suspend () -> Unit = {
      delay(STREAM_RETRY_DELAY_MS)
      if (!modelManager.isDaemonReachable(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)) {
        modelManager.daemonManager.respawnAfterCrashWithCooldown()
      }
    },
  ): Pair<HttpCallOutcome, Boolean> {
    val first = requester()
    if (!isTransientStreamError(first)) {
      return first to false
    }
    onReconnect()
    val retried = requester()
    return retried to (!isTransientStreamError(retried) && retried.error == null)
  }

  internal suspend fun executeWithTruncationRecovery(
    initialPrompt: String,
    snapshot: EnvironmentSnapshot,
    state: PetStateVector,
    coalesceIfBusy: Boolean = false,
    onReconnect: (suspend () -> Unit)? = null,
    requester: (suspend (String, Int?) -> HttpCallOutcome)? = null,
  ): TruncationRecoveryResult {
    val firstResult: HttpCallOutcome
    val recoveredStreamFirst: Boolean

    if (requester == null && onReconnect == null) {
      val clientRes =
        daemonClient.executeResetAndComplete(
          compactPromptJson = initialPrompt,
          maxTokensOverride = DEFAULT_COMPLETE_MAX_TOKENS,
          coalesceIfBusy = coalesceIfBusy,
        )
      firstResult =
        HttpCallOutcome(
          rawBody = clientRes.rawBody,
          error = clientRes.error,
          isStreamFailure = clientRes.isStreamFailure,
          isCoalescedBusy = clientRes.isCoalescedBusy,
          didAutoRespawn = clientRes.didAutoRespawn,
        )
      recoveredStreamFirst = clientRes.recoveredAfterRespawn
      if (firstResult.isCoalescedBusy) {
        return TruncationRecoveryResult(
          outcome = firstResult,
          promptUsed = initialPrompt,
          retriedDueToTruncation = false,
          stillTruncated = false,
          recoveredFromStreamError = false,
        )
      }
    } else {
      val activeRequester = requester ?: { promptInput, maxTokensOverride ->
        callDaemonResetAndComplete(promptInput, maxTokensOverride, coalesceIfBusy = coalesceIfBusy)
      }
      val activeReconnect: suspend () -> Unit = onReconnect ?: {
        delay(STREAM_RETRY_DELAY_MS)
        if (!modelManager.isDaemonReachable(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)) {
          modelManager.daemonManager.respawnAfterCrashWithCooldown()
        }
      }
      val (res, didRecover) =
        executeWithStreamRetry(
          requester = { activeRequester(initialPrompt, DEFAULT_COMPLETE_MAX_TOKENS) },
          onReconnect = activeReconnect,
        )
      firstResult = res
      recoveredStreamFirst = didRecover
    }

    if (!isTruncatedToolCallResponse(firstResult.rawBody)) {
      return TruncationRecoveryResult(
        outcome = firstResult,
        promptUsed = initialPrompt,
        retriedDueToTruncation = false,
        stillTruncated = false,
        recoveredFromStreamError = recoveredStreamFirst,
      )
    }

    val concisePrompt = buildConciseRetryPrompt(snapshot, state)
    val retryOutcome: HttpCallOutcome
    val recoveredStreamSecond: Boolean
    if (requester == null && onReconnect == null) {
      val clientRetry =
        daemonClient.executeResetAndComplete(
          compactPromptJson = concisePrompt,
          maxTokensOverride = RETRY_MAX_TOKENS,
          coalesceIfBusy = false,
        )
      retryOutcome =
        HttpCallOutcome(
          rawBody = clientRetry.rawBody,
          error = clientRetry.error,
          isStreamFailure = clientRetry.isStreamFailure,
          isCoalescedBusy = clientRetry.isCoalescedBusy,
          didAutoRespawn = clientRetry.didAutoRespawn,
        )
      recoveredStreamSecond = clientRetry.recoveredAfterRespawn
    } else {
      val activeRequester = requester ?: { promptInput, maxTokensOverride ->
        callDaemonResetAndComplete(promptInput, maxTokensOverride, coalesceIfBusy = false)
      }
      val activeReconnect: suspend () -> Unit = onReconnect ?: {
        delay(STREAM_RETRY_DELAY_MS)
        if (!modelManager.isDaemonReachable(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)) {
          modelManager.daemonManager.respawnAfterCrashWithCooldown()
        }
      }
      val (res, didRecover) =
        executeWithStreamRetry(
          requester = { activeRequester(concisePrompt, RETRY_MAX_TOKENS) },
          onReconnect = activeReconnect,
        )
      retryOutcome = res
      recoveredStreamSecond = didRecover
    }

    return TruncationRecoveryResult(
      outcome = retryOutcome,
      promptUsed = concisePrompt,
      retriedDueToTruncation = true,
      stillTruncated = isTruncatedToolCallResponse(retryOutcome.rawBody),
      recoveredFromStreamError = recoveredStreamFirst || recoveredStreamSecond,
    )
  }

  private suspend fun callDaemonResetAndComplete(
    compactPromptJson: String,
    maxTokensOverride: Int? = DEFAULT_COMPLETE_MAX_TOKENS,
    coalesceIfBusy: Boolean = false,
  ): HttpCallOutcome {
    val result =
      daemonClient.executeResetAndComplete(
        compactPromptJson = compactPromptJson,
        maxTokensOverride = maxTokensOverride,
        coalesceIfBusy = coalesceIfBusy,
      )
    return HttpCallOutcome(
      rawBody = result.rawBody,
      error = result.error,
      isStreamFailure = result.isStreamFailure,
      isCoalescedBusy = result.isCoalescedBusy,
      didAutoRespawn = result.didAutoRespawn,
    )
  }

  fun parseToolCallDecision(
    rawStdout: String,
    snapshot: EnvironmentSnapshot? = null,
    state: PetStateVector? = null,
  ): NeedleDecision? {
    val startIdx = rawStdout.indexOf('{')
    val endIdx = rawStdout.lastIndexOf('}')
    if (startIdx < 0 || endIdx <= startIdx) return null
    val jsonSlice = rawStdout.substring(startIdx, endIdx + 1)

    return runCatching {
      val rootObj = json.parseToJsonElement(jsonSlice).jsonObject

      // 1. function_calls[0].arguments
      val fromFnCalls = extractFromFunctionCalls(rootObj)
      if (fromFnCalls != null) return@runCatching fromFnCalls

      // 2. tool_calls[0].function.arguments
      val fromToolCalls = extractFromToolCalls(rootObj)
      if (fromToolCalls != null) return@runCatching fromToolCalls

      // 3. Top-level arguments field
      val fromTopArgs = rootObj["arguments"]?.let { parseArgsElement(it) }?.let { buildDecisionFromArgs(it) }
      if (fromTopArgs != null) return@runCatching fromTopArgs

      // 4. Direct JSON object containing "act"
      val direct = buildDecisionFromArgs(rootObj)
      if (direct != null) return@runCatching direct

      // 5. Embedded JSON inside content / response / reasoning / text / output / message field
      val nestedTextKeys = listOf("response", "content", "reasoning", "text", "output", "message")
      for (key in nestedTextKeys) {
        val text = (rootObj[key] as? JsonPrimitive)?.content ?: continue
        val innerStart = text.indexOf('{')
        val innerEnd = text.lastIndexOf('}')
        if (innerStart >= 0 && innerEnd > innerStart) {
          val innerSlice = text.substring(innerStart, innerEnd + 1)
          val innerObj = runCatching { json.parseToJsonElement(innerSlice).jsonObject }.getOrNull()
          if (innerObj != null) {
            val nested =
              extractFromFunctionCalls(innerObj)
                ?: extractFromToolCalls(innerObj)
                ?: buildDecisionFromArgs(innerObj)
            if (nested != null) return@runCatching nested
          }
        }
      }

      // 6. Plain-text "type":"respond" (with success=true or omitted) from content / response / reasoning
      val msgType = (rootObj["type"] as? JsonPrimitive)?.content?.trim()
      val successFlag = (rootObj["success"] as? JsonPrimitive)?.booleanOrNull
      if (msgType.equals("respond", ignoreCase = true) && successFlag != false) {
        val primaryText =
          nestedTextKeys
            .firstNotNullOfOrNull { key ->
              (rootObj[key] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotBlank() }
            }
        val reasoningText = (rootObj["reasoning"] as? JsonPrimitive)?.content?.trim()
        val chosenText = primaryText ?: reasoningText ?: ""
        if (chosenText.isNotBlank() || successFlag == true) {
          return@runCatching buildDecisionFromRespondText(
            rawText = chosenText,
            hintText = reasoningText,
            snapshot = snapshot,
            state = state,
          )
        }
      }

      null
    }.getOrNull()
  }

  private fun buildDecisionFromRespondText(
    rawText: String,
    hintText: String?,
    snapshot: EnvironmentSnapshot?,
    state: PetStateVector?,
  ): NeedleDecision {
    val cleanLine =
      rawText
        .replace("```", " ")
        .replace("\"", "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(80)
        .ifBlank { "Needle 3 respond synced." }

    val corpus = "${cleanLine.lowercase(Locale.US)} ${hintText?.lowercase(Locale.US).orEmpty()}"
    val act =
      when {
        corpus.contains("pant") || corpus.contains("overheat") || corpus.contains("thermal") ||
          corpus.contains("sweat") || corpus.contains("warm") || corpus.contains("hot") ->
          PetAction.PANT
        corpus.contains("eat") || corpus.contains("charg") || corpus.contains("supervooc") ||
          corpus.contains("watt") || corpus.contains("feed") || corpus.contains("feast") ->
          PetAction.EAT
        corpus.contains("sleep") || corpus.contains("nap") || corpus.contains("midnight") ||
          corpus.contains("dormant") || corpus.contains("low battery") || corpus.contains("rest") ->
          PetAction.SLEEP
        corpus.contains("play") || corpus.contains("game") || corpus.contains("bounce") ||
          corpus.contains("spark") || corpus.contains("step") ->
          PetAction.PLAY
        corpus.contains("glare") || corpus.contains("stare") || corpus.contains("grumpy") ||
          corpus.contains("doomscroll") || corpus.contains("ignore") ->
          PetAction.GLARE
        corpus.contains("curious") || corpus.contains("scan") || corpus.contains("bright") ||
          corpus.contains("focus") || corpus.contains("explore") ->
          PetAction.CURIOUS
        corpus.contains("happy") || corpus.contains("purr") || corpus.contains("joy") ||
          corpus.contains("love") || corpus.contains("radiant") || corpus.contains("glad") ->
          PetAction.HAPPY
        corpus.contains("idle") || corpus.contains("calm") || corpus.contains("steady") ->
          PetAction.IDLE
        snapshot != null && (snapshot.tempC >= 43.0f || (snapshot.tempC > 42.0f && !snapshot.chg)) ->
          PetAction.PANT
        snapshot != null && snapshot.chg ->
          PetAction.EAT
        snapshot != null && snapshot.bat <= 15 ->
          PetAction.SLEEP
        else -> state?.currentAction ?: PetAction.IDLE
      }

    val (dE, dA, intensity) =
      when (act) {
        PetAction.EAT -> Triple(0.08f, 0.04f, 0.80f)
        PetAction.PANT -> Triple(-0.02f, -0.01f, 0.78f)
        PetAction.SLEEP -> Triple(0.02f, 0.0f, 0.38f)
        PetAction.PLAY -> Triple(-0.01f, 0.05f, 0.84f)
        PetAction.GLARE -> Triple(-0.01f, -0.03f, 0.72f)
        PetAction.CURIOUS -> Triple(0.0f, 0.03f, 0.70f)
        PetAction.HAPPY -> Triple(0.01f, 0.03f, 0.75f)
        PetAction.IDLE -> Triple(0.0f, 0.01f, 0.50f)
      }

    return NeedleDecision(
      act = act,
      dE = dE,
      dA = dA,
      int = intensity,
      line = cleanLine,
    )
  }

  private fun extractFromFunctionCalls(rootObj: JsonObject): NeedleDecision? {
    val fnCalls = (rootObj["function_calls"] as? JsonArray) ?: return null
    if (fnCalls.isEmpty()) return null
    val firstCall = fnCalls[0].jsonObject
    val argsEl = firstCall["arguments"] ?: return null
    val argsObj = parseArgsElement(argsEl) ?: return null
    return buildDecisionFromArgs(argsObj)
  }

  private fun extractFromToolCalls(rootObj: JsonObject): NeedleDecision? {
    val toolCalls = (rootObj["tool_calls"] as? JsonArray) ?: return null
    if (toolCalls.isEmpty()) return null
    val firstCall = toolCalls[0].jsonObject
    val fnObj = (firstCall["function"] as? JsonObject) ?: firstCall
    val argsEl = fnObj["arguments"] ?: return null
    val argsObj = parseArgsElement(argsEl) ?: return null
    return buildDecisionFromArgs(argsObj)
  }

  private fun parseArgsElement(argsEl: kotlinx.serialization.json.JsonElement): JsonObject? {
    return when (argsEl) {
      is JsonObject -> argsEl
      is JsonPrimitive -> runCatching { json.parseToJsonElement(argsEl.content).jsonObject }.getOrNull()
      else -> null
    }
  }

  private fun buildDecisionFromArgs(obj: JsonObject): NeedleDecision? {
    val actStr = obj["act"]?.jsonPrimitive?.content?.uppercase(Locale.US) ?: return null
    val act = runCatching { PetAction.valueOf(actStr) }.getOrNull() ?: return null
    val dE = (obj["dE"]?.jsonPrimitive?.floatOrNull ?: 0f).coerceIn(-0.3f, 0.3f)
    val dA = (obj["dA"]?.jsonPrimitive?.floatOrNull ?: 0f).coerceIn(-0.2f, 0.2f)
    val intensity =
      (obj["intensity"]?.jsonPrimitive?.floatOrNull
        ?: obj["int"]?.jsonPrimitive?.floatOrNull
        ?: 0.65f)
        .coerceIn(0.10f, 1.0f)
    val line =
      (obj["line"]?.jsonPrimitive?.content ?: "Needle 3 pulse synced.")
        .trim()
        .take(80)
        .ifBlank { "Needle 3 pulse synced." }

    return NeedleDecision(
      act = act,
      dE = dE,
      dA = dA,
      int = intensity,
      line = line,
    )
  }

  companion object {
    const val ENGINE_NEEDLE_3 = "NEEDLE-3 NATIVE"
    const val CONNECT_TIMEOUT_SECONDS = CactusDaemonClient.CONNECT_TIMEOUT_SECONDS
    const val WRITE_TIMEOUT_SECONDS = CactusDaemonClient.WRITE_TIMEOUT_SECONDS
    const val READ_TIMEOUT_SECONDS = CactusDaemonClient.READ_TIMEOUT_SECONDS
    const val RESET_TIMEOUT_MS = 5_000
    const val COMPLETE_READ_TIMEOUT_MS = 30_000
    const val STREAM_RETRY_DELAY_MS = 120L
    const val DEFAULT_COMPLETE_MAX_TOKENS = CactusDaemonClient.DEFAULT_MAX_TOKENS
    const val RETRY_MAX_TOKENS = CactusDaemonClient.DEFAULT_MAX_TOKENS
    const val FALLBACK_LOG_DEDUP_WINDOW_MS = 5_000L
    const val CLOUD_BG_COOLDOWN_MS = 60_000L
    const val TRUNCATED_FALLBACK_LOG_MESSAGE =
      "LOCAL FALLBACK: Tool call truncated: token budget exhausted after retry"
  }
}
