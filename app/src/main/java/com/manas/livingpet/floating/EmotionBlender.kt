/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / Emotion Blender & Priority Queue
 */
package com.manas.livingpet.floating

import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.manas.livingpet.core.PetAction

enum class EmotionTriggerSource {
  TELEMETRY,
  GESTURE,
  TEST_BAR,
  LIFECYCLE,
}

data class EmotionTriggerRequest(
  val emotion: FloatingEmotionType,
  val priority: Int,
  val source: EmotionTriggerSource,
  val createdAtMs: Long,
  val expiresAtMs: Long,
)

data class EmotionVisualParams(
  val rimR: Float,
  val rimG: Float,
  val rimB: Float,
  val rimIntensity: Float,
  val pulseHz: Float,
  val bounceAmplitude: Float,
  val spinSpeedDegPerSec: Float,
  val tiltDegrees: Float,
)

data class EmotionBlendOutput(
  val settledEmotion: FloatingEmotionType = FloatingEmotionType.IDLE,
  val targetEmotion: FloatingEmotionType = FloatingEmotionType.IDLE,
  val blendAlpha: Float = 1f,
  val sourceLabel: String = "TELEMETRY",
  val visual: EmotionVisualParams = paramsFor(FloatingEmotionType.IDLE),
  val phaseRadians: Float = 0f,
  val bobOffsetY: Float = 0f,
  val queueDepth: Int = 0,
  val isPaused: Boolean = false,
) {
  companion object {
    fun paramsFor(emotion: FloatingEmotionType): EmotionVisualParams =
      when (emotion) {
        FloatingEmotionType.IDLE ->
          EmotionVisualParams(
            rimR = 0.0f, rimG = 0.94f, rimB = 1.0f,
            rimIntensity = 0.65f, pulseHz = 0.85f, bounceAmplitude = 0.045f,
            spinSpeedDegPerSec = 26f, tiltDegrees = 0f,
          )
        FloatingEmotionType.PAT ->
          EmotionVisualParams(
            rimR = 1.0f, rimG = 0.36f, rimB = 0.66f,
            rimIntensity = 1.0f, pulseHz = 2.4f, bounceAmplitude = 0.11f,
            spinSpeedDegPerSec = 68f, tiltDegrees = -7f,
          )
        FloatingEmotionType.CHARGING ->
          EmotionVisualParams(
            rimR = 0.28f, rimG = 0.90f, rimB = 0.66f,
            rimIntensity = 0.95f, pulseHz = 1.65f, bounceAmplitude = 0.075f,
            spinSpeedDegPerSec = 48f, tiltDegrees = 4f,
          )
        FloatingEmotionType.LOW_BATTERY ->
          EmotionVisualParams(
            rimR = 1.0f, rimG = 0.67f, rimB = 0.17f,
            rimIntensity = 0.45f, pulseHz = 0.45f, bounceAmplitude = 0.02f,
            spinSpeedDegPerSec = 10f, tiltDegrees = 11f,
          )
        FloatingEmotionType.ALERT ->
          EmotionVisualParams(
            rimR = 1.0f, rimG = 0.28f, rimB = 0.44f,
            rimIntensity = 1.15f, pulseHz = 3.2f, bounceAmplitude = 0.085f,
            spinSpeedDegPerSec = 92f, tiltDegrees = -10f,
          )
        FloatingEmotionType.SLEEP ->
          EmotionVisualParams(
            rimR = 0.36f, rimG = 0.55f, rimB = 1.0f,
            rimIntensity = 0.35f, pulseHz = 0.32f, bounceAmplitude = 0.018f,
            spinSpeedDegPerSec = 6f, tiltDegrees = 8f,
          )
        FloatingEmotionType.PAUSED ->
          EmotionVisualParams(
            rimR = 0.55f, rimG = 0.59f, rimB = 0.66f,
            rimIntensity = 0.15f, pulseHz = 0f, bounceAmplitude = 0f,
            spinSpeedDegPerSec = 0f, tiltDegrees = 0f,
          )
      }
  }
}

/**
 * Unified emotion blending controller with priority queue + smoothstep transition easing
 * across both 2D Rive state machines and 3D GLB/glTF floating rigs.
 */
class EmotionBlender(
  private val blendDurationMs: Long = DEFAULT_BLEND_DURATION_MS,
) {
  private val lock = Any()
  private val queue = ArrayList<EmotionTriggerRequest>()

  private var telemetryEmotion: FloatingEmotionType = FloatingEmotionType.IDLE
  private var lifecyclePaused: Boolean = false
  private var settledEmotion: FloatingEmotionType = FloatingEmotionType.IDLE
  private var targetEmotion: FloatingEmotionType = FloatingEmotionType.IDLE
  private var blendElapsedMs: Long = blendDurationMs
  private var phaseRad: Float = 0f

  private val _output = MutableStateFlow(EmotionBlendOutput())
  val output: StateFlow<EmotionBlendOutput> = _output.asStateFlow()

  fun submitTrigger(
    emotion: FloatingEmotionType,
    source: EmotionTriggerSource = EmotionTriggerSource.TEST_BAR,
    ttlMs: Long = defaultTtlFor(emotion, source),
    nowMs: Long = System.currentTimeMillis(),
  ): EmotionBlendOutput {
    synchronized(lock) {
      val priority = priorityFor(emotion, source)
      queue.removeAll { it.emotion == emotion && it.source == source }
      val expires = if (ttlMs <= 0L) Long.MAX_VALUE else nowMs + ttlMs
      queue.add(
        EmotionTriggerRequest(
          emotion = emotion,
          priority = priority,
          source = source,
          createdAtMs = nowMs,
          expiresAtMs = expires,
        ),
      )
      resolveLocked(nowMs)
      return _output.value
    }
  }

  fun clearTestAndGestureTriggers(nowMs: Long = System.currentTimeMillis()) {
    synchronized(lock) {
      queue.removeAll { it.source != EmotionTriggerSource.LIFECYCLE }
      resolveLocked(nowMs)
    }
  }

  fun updateFromTelemetry(
    batteryPct: Int,
    isCharging: Boolean,
    tempC: Float,
    petAction: PetAction = PetAction.IDLE,
    isPaused: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
  ): EmotionBlendOutput {
    synchronized(lock) {
      lifecyclePaused = isPaused
      telemetryEmotion =
        when {
          isPaused -> FloatingEmotionType.PAUSED
          tempC >= 41.0f || petAction == PetAction.PANT || petAction == PetAction.GLARE ->
            FloatingEmotionType.ALERT
          petAction == PetAction.SLEEP -> FloatingEmotionType.SLEEP
          isCharging || petAction == PetAction.EAT -> FloatingEmotionType.CHARGING
          batteryPct in 1..20 -> FloatingEmotionType.LOW_BATTERY
          else -> FloatingEmotionType.IDLE
        }
      resolveLocked(nowMs)
      return _output.value
    }
  }

  fun step(deltaMs: Long, nowMs: Long = System.currentTimeMillis()): EmotionBlendOutput {
    synchronized(lock) {
      pruneExpiredLocked(nowMs)
      resolveLocked(nowMs)
      val clampedDelta = deltaMs.coerceIn(0L, 120L)
      if (!lifecyclePaused && targetEmotion != FloatingEmotionType.PAUSED) {
        if (blendElapsedMs < blendDurationMs) {
          blendElapsedMs = (blendElapsedMs + clampedDelta).coerceAtMost(blendDurationMs)
        }
        val rawT =
          if (blendDurationMs <= 0L) 1f
          else (blendElapsedMs.toFloat() / blendDurationMs.toFloat()).coerceIn(0f, 1f)
        val smoothT = rawT * rawT * (3f - 2f * rawT)
        val fromParams = EmotionBlendOutput.paramsFor(settledEmotion)
        val toParams = EmotionBlendOutput.paramsFor(targetEmotion)
        val blended = lerpParams(fromParams, toParams, smoothT)
        phaseRad = (phaseRad + (clampedDelta / 1000f) * blended.pulseHz * 2f * Math.PI.toFloat()) %
          (200f * Math.PI.toFloat())
        val bobY = sin(phaseRad) * blended.bounceAmplitude
        if (rawT >= 1f) {
          settledEmotion = targetEmotion
        }
        val next =
          _output.value.copy(
            settledEmotion = settledEmotion,
            targetEmotion = targetEmotion,
            blendAlpha = smoothT,
            visual = blended,
            phaseRadians = phaseRad,
            bobOffsetY = bobY,
            queueDepth = queue.size,
            isPaused = false,
          )
        _output.value = next
        return next
      } else {
        val pausedParams = EmotionBlendOutput.paramsFor(FloatingEmotionType.PAUSED)
        val next =
          _output.value.copy(
            settledEmotion = FloatingEmotionType.PAUSED,
            targetEmotion = FloatingEmotionType.PAUSED,
            blendAlpha = 1f,
            visual = pausedParams,
            bobOffsetY = 0f,
            queueDepth = queue.size,
            isPaused = true,
          )
        _output.value = next
        return next
      }
    }
  }

  private fun pruneExpiredLocked(nowMs: Long) {
    queue.removeAll { it.expiresAtMs <= nowMs }
  }

  private fun resolveLocked(nowMs: Long) {
    pruneExpiredLocked(nowMs)
    val highestQueued =
      queue.maxWithOrNull(compareBy<EmotionTriggerRequest> { it.priority }.thenBy { it.createdAtMs })
    val nextTarget: FloatingEmotionType
    val nextSource: String
    if (lifecyclePaused) {
      nextTarget = FloatingEmotionType.PAUSED
      nextSource = EmotionTriggerSource.LIFECYCLE.name
    } else if (highestQueued != null && highestQueued.priority >= priorityFor(telemetryEmotion, EmotionTriggerSource.TELEMETRY)) {
      nextTarget = highestQueued.emotion
      nextSource = highestQueued.source.name
    } else {
      nextTarget = telemetryEmotion
      nextSource = EmotionTriggerSource.TELEMETRY.name
    }

    if (nextTarget != targetEmotion) {
      settledEmotion = targetEmotion
      targetEmotion = nextTarget
      blendElapsedMs = 0L
    }

    val rawT =
      if (blendDurationMs <= 0L) 1f
      else (blendElapsedMs.toFloat() / blendDurationMs.toFloat()).coerceIn(0f, 1f)
    val smoothT = rawT * rawT * (3f - 2f * rawT)
    val blended =
      lerpParams(
        EmotionBlendOutput.paramsFor(settledEmotion),
        EmotionBlendOutput.paramsFor(targetEmotion),
        smoothT,
      )
    _output.value =
      _output.value.copy(
        settledEmotion = settledEmotion,
        targetEmotion = targetEmotion,
        blendAlpha = smoothT,
        sourceLabel = nextSource,
        visual = blended,
        queueDepth = queue.size,
        isPaused = lifecyclePaused || targetEmotion == FloatingEmotionType.PAUSED,
      )
  }

  private fun lerpParams(
    a: EmotionVisualParams,
    b: EmotionVisualParams,
    t: Float,
  ): EmotionVisualParams {
    fun lerp(x: Float, y: Float): Float = x + (y - x) * t
    return EmotionVisualParams(
      rimR = lerp(a.rimR, b.rimR),
      rimG = lerp(a.rimG, b.rimG),
      rimB = lerp(a.rimB, b.rimB),
      rimIntensity = lerp(a.rimIntensity, b.rimIntensity),
      pulseHz = lerp(a.pulseHz, b.pulseHz),
      bounceAmplitude = lerp(a.bounceAmplitude, b.bounceAmplitude),
      spinSpeedDegPerSec = lerp(a.spinSpeedDegPerSec, b.spinSpeedDegPerSec),
      tiltDegrees = lerp(a.tiltDegrees, b.tiltDegrees),
    )
  }

  companion object {
    const val DEFAULT_BLEND_DURATION_MS = 280L

    fun priorityFor(emotion: FloatingEmotionType, source: EmotionTriggerSource): Int {
      val base =
        when (emotion) {
          FloatingEmotionType.PAUSED -> 100
          FloatingEmotionType.SLEEP -> 90
          FloatingEmotionType.ALERT -> 80
          FloatingEmotionType.PAT -> 70
          FloatingEmotionType.CHARGING -> 50
          FloatingEmotionType.LOW_BATTERY -> 40
          FloatingEmotionType.IDLE -> 10
        }
      return if (source == EmotionTriggerSource.TEST_BAR) base + 15 else base
    }

    fun defaultTtlFor(emotion: FloatingEmotionType, source: EmotionTriggerSource): Long {
      return when {
        source == EmotionTriggerSource.TEST_BAR -> 4_500L
        emotion == FloatingEmotionType.PAT -> 3_200L
        else -> 0L
      }
    }
  }
}
