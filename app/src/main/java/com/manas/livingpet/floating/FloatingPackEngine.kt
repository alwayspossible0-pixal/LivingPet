/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / Unified Pack Schema, Priority State Machine & PNG/SVG Bundle Loader
 */
package com.manas.livingpet.floating

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.security.SecuritySanitizer

enum class FloatingPackStateKey(
  val wireKey: String,
  val label: String,
  val defaultPriority: Int,
  val defaultBlendMs: Long,
  val defaultTtlMs: Long,
  val defaultAccentHex: String,
  val defaultLine: String,
  val livingPetEmotion: FloatingEmotionType,
) {
  IDLE("idle", "Idle", 10, 320L, 0L, "#6FF7C8", "Warm paws & calm vibes.", FloatingEmotionType.IDLE),
  WALK("walk", "Walk", 20, 260L, 0L, "#00F0FF", "Paws trotting at 120Hz!", FloatingEmotionType.IDLE),
  THINKING("thinking", "Thinking", 35, 260L, 3_200L, "#4AE3FF", "Sniffing out a clue...", FloatingEmotionType.IDLE),
  WORKING("working", "Working", 50, 220L, 0L, "#47E5A8", "Sprinting through tasks!", FloatingEmotionType.CHARGING),
  NOTIFICATION("notification", "Waiting", 60, 200L, 4_000L, "#FFD166", "Psst—ready when you are!", FloatingEmotionType.LOW_BATTERY),
  ATTENTION("attention", "Done", 65, 180L, 2_800L, "#FFE066", "Purr-fectly done!", FloatingEmotionType.PAT),
  TAP_LEFT("tapLeft", "Tap Left", 75, 140L, 1_400L, "#FF7AC6", "Left cheek boop!", FloatingEmotionType.PAT),
  TAP_RIGHT("tapRight", "Tap Right", 75, 140L, 1_400L, "#7AD7FF", "Right ear scritch!", FloatingEmotionType.PAT),
  TICKLE("tickle", "Tickle", 80, 150L, 1_800L, "#6FF7C8", "Haha—so ticklish!", FloatingEmotionType.PAT),
  ERROR("error", "Alert", 90, 140L, 3_000L, "#FF5C7C", "Running warm—cooling down!", FloatingEmotionType.ALERT),
  SLEEPING("sleeping", "Sleeping", 100, 420L, 0L, "#8BA8FF", "Curled up for a nap...", FloatingEmotionType.SLEEP),
  ;

  companion object {
    fun fromWireKey(key: String?): FloatingPackStateKey? {
      if (key.isNullOrBlank()) return null
      return entries.firstOrNull { it.wireKey.equals(key, ignoreCase = true) }
    }

    fun fromEmotionBlend(blend: EmotionBlendOutput, preferWalkOnIdle: Boolean = true): FloatingPackStateKey {
      if (blend.isPaused) return SLEEPING
      return when (blend.targetEmotion) {
        FloatingEmotionType.IDLE -> if (preferWalkOnIdle) WALK else IDLE
        FloatingEmotionType.PAT -> ATTENTION
        FloatingEmotionType.CHARGING -> WORKING
        FloatingEmotionType.LOW_BATTERY -> NOTIFICATION
        FloatingEmotionType.ALERT -> ERROR
        FloatingEmotionType.SLEEP, FloatingEmotionType.PAUSED -> SLEEPING
      }
    }
  }
}

@Serializable
data class FloatingMotionCurveDoc(
  val easing: String = "smoothstep",
  val durationMs: Int = 1800,
  val loop: Boolean = true,
  val bobAmplitudePx: Float = 4.5f,
  val tiltDegrees: Float = 0f,
  val squashX: Float = 1.02f,
  val squashY: Float = 0.98f,
  val phaseHz: Float = 1.0f,
  val quillShimmerHz: Float = 1.2f,
)

@Serializable
data class FloatingRigStateSpec(
  val key: String,
  val label: String = "",
  val priority: Int = 10,
  val blendMs: Long = 240L,
  val ttlMs: Long = 0L,
  val livingPetEmotion: String = "IDLE",
  val accentHex: String = "#00F0FF",
  val svgFile: String? = null,
  val frameFiles: List<String> = emptyList(),
  val motionCurve: FloatingMotionCurveDoc = FloatingMotionCurveDoc(),
)

@Serializable
data class FloatingRigSpecDoc(
  val schemaVersion: Int = 2,
  val rigId: String = "mochi_stride",
  val name: String = "Mochi-Stride",
  val viewBox: String = "0 0 260 260",
  val defaultState: String = "walk",
  val pausedState: String = "sleeping",
  val bubbleOffsetDp: Float = 26f,
  val fpsCap: Int = 120,
  val states: List<FloatingRigStateSpec> = emptyList(),
)

@Serializable
data class FloatingStateLineSet(
  val primary: String = "",
  val alternates: List<String> = emptyList(),
  val accentHex: String? = null,
)

@Serializable
data class FloatingLinesDoc(
  val schemaVersion: Int = 2,
  val rigId: String = "mochi_stride",
  val bubbleOffsetDp: Float = 26f,
  val states: Map<String, FloatingStateLineSet> = emptyMap(),
  val events: Map<String, String> = emptyMap(),
)

@Serializable
data class FloatingPackManifestDoc(
  val schemaVersion: Int = 2,
  val rigId: String = "",
  val name: String = "",
  val species: String = "Companion",
  val author: String = "ALWAYS POSSIBLE",
  val version: String = "1.0.0",
  val format: FloatingRigFormat = FloatingRigFormat.SVG_PACK,
  val entryFileName: String = "rig_spec.json",
  val linesFileName: String = "lines.json",
  val viewBox: String = "0 0 260 260",
  val fpsCap: Int = 120,
  val bubbleOffsetDp: Float = 24f,
  val isFeatured: Boolean = false,
  val supportedStates: List<String> = emptyList(),
  val pairedFiles: List<String> = emptyList(),
  val sha256: String = "",
  val sizeBytes: Long = 0L,
)

data class LoadedFloatingPackBundle(
  val rigId: String,
  val format: FloatingRigFormat,
  val manifest: FloatingPackManifestDoc,
  val rigSpec: FloatingRigSpecDoc,
  val lines: FloatingLinesDoc,
  val svgDocs: Map<FloatingPackStateKey, SvgStateDocument> = emptyMap(),
  val pngFrames: Map<FloatingPackStateKey, List<Bitmap>> = emptyMap(),
) {
  fun specFor(key: FloatingPackStateKey): FloatingRigStateSpec {
    return rigSpec.states.firstOrNull { it.key.equals(key.wireKey, ignoreCase = true) }
      ?: if (key == FloatingPackStateKey.WALK) {
        rigSpec.states.firstOrNull { it.key.equals(FloatingPackStateKey.IDLE.wireKey, ignoreCase = true) }
      } else {
        null
      }
      ?: FloatingRigStateSpec(
        key = key.wireKey,
        label = key.label,
        priority = key.defaultPriority,
        blendMs = key.defaultBlendMs,
        ttlMs = key.defaultTtlMs,
        livingPetEmotion = key.livingPetEmotion.name,
        accentHex = key.defaultAccentHex,
      )
  }

  fun lineFor(key: FloatingPackStateKey, eventAlias: String? = null): String {
    if (!eventAlias.isNullOrBlank()) {
      lines.events[eventAlias]?.takeIf { it.isNotBlank() }?.let { return it }
    }
    val direct = lines.states[key.wireKey]?.primary?.takeIf { it.isNotBlank() }
    if (direct != null) return direct
    if (key == FloatingPackStateKey.WALK) {
      lines.states[FloatingPackStateKey.IDLE.wireKey]?.primary?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return key.defaultLine
  }

  fun svgFor(key: FloatingPackStateKey): SvgStateDocument? {
    return svgDocs[key]
      ?: if (key == FloatingPackStateKey.WALK) svgDocs[FloatingPackStateKey.IDLE] else null
      ?: svgDocs[FloatingPackStateKey.IDLE]
  }

  fun pngFramesFor(key: FloatingPackStateKey): List<Bitmap> {
    return pngFrames[key]?.takeIf { it.isNotEmpty() }
      ?: (if (key == FloatingPackStateKey.WALK) pngFrames[FloatingPackStateKey.IDLE]?.takeIf { it.isNotEmpty() } else null)
      ?: pngFrames[FloatingPackStateKey.IDLE].orEmpty()
  }
}

object FloatingPackBundleLoader {

  private const val MAX_PNG_BYTES = 8 * 1024 * 1024L
  private const val MAX_PNG_DIMENSION = 1024
  private val json = Json { ignoreUnknownKeys = true }
  private val bundleCache = ConcurrentHashMap<String, LoadedFloatingPackBundle>()

  fun invalidateCache(rigId: String) {
    bundleCache.remove(rigId)
  }

  fun loadBuiltInMochiBundle(context: Context): LoadedFloatingPackBundle {
    bundleCache[FloatingRigRepository.STARTER_MOCHI_CAT_ID]?.let { return it }
    val base = "floating_packs/mochi_stride"
    val manifestText =
      runCatching { context.assets.open("$base/manifest.json").bufferedReader().use { it.readText() } }
        .getOrDefault("{}")
    val rigSpecText =
      runCatching { context.assets.open("$base/rig_spec.json").bufferedReader().use { it.readText() } }
        .getOrDefault("{}")
    val linesText =
      runCatching { context.assets.open("$base/lines.json").bufferedReader().use { it.readText() } }
        .getOrDefault("{}")

    val manifest = runCatching { json.decodeFromString<FloatingPackManifestDoc>(manifestText) }
      .getOrDefault(FloatingPackManifestDoc(rigId = "mochi_stride", name = "Mochi-Stride (Walking Cat)", format = FloatingRigFormat.WALKING_CAT))
    val rigSpec = runCatching { json.decodeFromString<FloatingRigSpecDoc>(rigSpecText) }
      .getOrDefault(FloatingRigSpecDoc(states = defaultSpecs()))
    val lines = runCatching { json.decodeFromString<FloatingLinesDoc>(linesText) }
      .getOrDefault(defaultLines())

    val resolvedSpec = if (rigSpec.states.isEmpty()) rigSpec.copy(states = defaultSpecs()) else rigSpec
    return LoadedFloatingPackBundle(
      rigId = FloatingRigRepository.STARTER_MOCHI_CAT_ID,
      format = FloatingRigFormat.WALKING_CAT,
      manifest = manifest,
      rigSpec = resolvedSpec,
      lines = lines,
    ).also {
      bundleCache[FloatingRigRepository.STARTER_MOCHI_CAT_ID] = it
    }
  }

  fun loadFromDirectory(rigDir: File): Result<LoadedFloatingPackBundle> = runCatching {
    val canonicalRoot = rigDir.canonicalFile
    val manifestFile = File(canonicalRoot, "manifest.json")
    require(manifestFile.exists() && manifestFile.isFile) { "Missing manifest.json" }
    val manifest = json.decodeFromString<FloatingPackManifestDoc>(manifestFile.readText(Charsets.UTF_8))

    val rigSpecFile = File(canonicalRoot, "rig_spec.json")
    val packJsonFile = File(canonicalRoot, "pack.json")
    val rigSpec: FloatingRigSpecDoc =
      when {
        rigSpecFile.exists() && rigSpecFile.isFile ->
          json.decodeFromString<FloatingRigSpecDoc>(rigSpecFile.readText(Charsets.UTF_8))
        packJsonFile.exists() && packJsonFile.isFile ->
          json.decodeFromString<FloatingRigSpecDoc>(packJsonFile.readText(Charsets.UTF_8))
        else -> throw IllegalArgumentException("Missing rig_spec.json")
      }
    require(rigSpec.states.isNotEmpty()) { "rig_spec.json defines zero states" }

    val linesFile = File(canonicalRoot, manifest.linesFileName.ifBlank { "lines.json" })
    val lines =
      if (linesFile.exists() && linesFile.isFile) {
        json.decodeFromString<FloatingLinesDoc>(linesFile.readText(Charsets.UTF_8))
      } else {
        defaultLines()
      }

    val format = manifest.format
    val svgDocs = LinkedHashMap<FloatingPackStateKey, SvgStateDocument>()
    val pngFrames = LinkedHashMap<FloatingPackStateKey, List<Bitmap>>()

    when (format) {
      FloatingRigFormat.WALKING_CAT -> {
        require(rigSpec.states.any { it.key.equals("walk", true) || it.key.equals("idle", true) }) {
          "Walking cat pack missing walk/idle states"
        }
      }
      FloatingRigFormat.SVG_PACK -> {
        for (stSpec in rigSpec.states) {
          val key = FloatingPackStateKey.fromWireKey(stSpec.key) ?: continue
          val rel = SecuritySanitizer.validateNonEmptyPath(stSpec.svgFile)
            ?: "states/${key.wireKey}.svg"
          val svgFile = resolveSafeNested(canonicalRoot, rel)
            ?: throw SecurityException("Unsafe SVG path: $rel")
          require(svgFile.exists() && svgFile.isFile) { "Missing SVG state asset: $rel" }
          val parsed = SimpleSvgParser.parse(svgFile.readText(Charsets.UTF_8), requireViewBox260 = true).getOrThrow()
          svgDocs[key] = parsed
        }
        require(svgDocs.isNotEmpty()) { "SVG pack contains zero valid states" }
      }
      FloatingRigFormat.PNG_PACK -> {
        for (stSpec in rigSpec.states) {
          val key = FloatingPackStateKey.fromWireKey(stSpec.key) ?: continue
          val framePaths = stSpec.frameFiles.ifEmpty {
            val stateSubDir = File(canonicalRoot, "states/${key.wireKey}")
            if (stateSubDir.exists() && stateSubDir.isDirectory) {
              stateSubDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".png", ignoreCase = true) }
                ?.sortedBy { it.name }
                ?.map { "states/${key.wireKey}/${it.name}" }
                .orEmpty()
            } else {
              emptyList()
            }
          }
          val decoded = mutableListOf<Bitmap>()
          for (rel in framePaths) {
            val pngFile = resolveSafeNested(canonicalRoot, rel)
              ?: throw SecurityException("Unsafe PNG path: $rel")
            require(pngFile.exists() && pngFile.isFile && pngFile.length() in 1L..MAX_PNG_BYTES) {
              "Invalid or oversized PNG frame: $rel"
            }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(pngFile.absolutePath, opts)
            require(opts.outWidth in 1..MAX_PNG_DIMENSION && opts.outHeight in 1..MAX_PNG_DIMENSION) {
              "PNG dimensions out of safe bounds (${opts.outWidth}x${opts.outHeight}): $rel"
            }
            val bmp = BitmapFactory.decodeFile(pngFile.absolutePath)
              ?: throw IllegalArgumentException("Corrupt PNG image: $rel")
            decoded += bmp
          }
          if (decoded.isNotEmpty()) {
            pngFrames[key] = decoded
          }
        }
        if (pngFrames.isEmpty()) {
          // Fallback: scan flat frames/ directory if present
          val flatDir = File(canonicalRoot, "frames")
          val flatFiles = flatDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".png", ignoreCase = true) && it.length() in 1L..MAX_PNG_BYTES }
            ?.sortedBy { it.name }
            .orEmpty()
          val flatBitmaps = flatFiles.mapNotNull { file -> BitmapFactory.decodeFile(file.absolutePath) }
          require(flatBitmaps.isNotEmpty()) { "PNG pack contains zero valid PNG frames" }
          pngFrames[FloatingPackStateKey.IDLE] = flatBitmaps
          pngFrames[FloatingPackStateKey.WALK] = flatBitmaps
        }
      }
    }

    val rigId = manifest.rigId.ifBlank { canonicalRoot.name }
    LoadedFloatingPackBundle(
      rigId = rigId,
      format = format,
      manifest = manifest,
      rigSpec = rigSpec,
      lines = lines,
      svgDocs = svgDocs,
      pngFrames = pngFrames,
    ).also {
      bundleCache[rigId] = it
    }
  }

  fun loadForRig(context: Context, rig: FloatingRigEntry): Result<LoadedFloatingPackBundle> {
    if (rig.id == FloatingRigRepository.STARTER_MOCHI_CAT_ID) {
      return Result.success(loadBuiltInMochiBundle(context))
    }
    bundleCache[rig.id]?.let { return Result.success(it) }
    val dirPath = SecuritySanitizer.validateNonEmptyPath(rig.rigDirPath)
    if (dirPath != null) {
      val loaded = loadFromDirectory(File(dirPath))
      if (loaded.isSuccess) return loaded
      if (!rig.isBuiltIn) return loaded
    }
    return if (rig.id == FloatingRigRepository.STARTER_BRAMBLE_ID) {
      Result.success(loadBuiltInBrambleBundle(context))
    } else {
      Result.failure(IllegalStateException("Missing pack directory for ${rig.name}"))
    }
  }

  fun loadBuiltInBrambleBundle(context: Context): LoadedFloatingPackBundle {
    bundleCache[FloatingRigRepository.STARTER_BRAMBLE_ID]?.let { return it }
    val base = BramblePackLoader.ASSET_PACK_DIR
    val manifestText = runCatching {
      context.assets.open("$base/manifest.json").bufferedReader().use { it.readText() }
    }.getOrDefault("{}")
    val rigSpecText = runCatching {
      context.assets.open("$base/rig_spec.json").bufferedReader().use { it.readText() }
    }.getOrDefault("{}")
    val linesText = runCatching {
      context.assets.open("$base/lines.json").bufferedReader().use { it.readText() }
    }.getOrDefault("{}")

    val manifest = runCatching { json.decodeFromString<FloatingPackManifestDoc>(manifestText) }
      .getOrDefault(FloatingPackManifestDoc(rigId = "bramble", name = "Bramble (Moss Hedgehog)", format = FloatingRigFormat.SVG_PACK))
    val rigSpec = runCatching { json.decodeFromString<FloatingRigSpecDoc>(rigSpecText) }
      .getOrDefault(FloatingRigSpecDoc(states = defaultSpecs()))
    val lines = runCatching { json.decodeFromString<FloatingLinesDoc>(linesText) }
      .getOrDefault(defaultLines())

    val svgDocs = LinkedHashMap<FloatingPackStateKey, SvgStateDocument>()
    for (bKey in BrambleStateKey.entries) {
      val fKey = FloatingPackStateKey.fromWireKey(bKey.wireKey) ?: continue
      val svgText = runCatching {
        context.assets.open("$base/states/${bKey.wireKey}.svg").bufferedReader().use { it.readText() }
      }.getOrNull()
      if (!svgText.isNullOrBlank()) {
        SimpleSvgParser.parse(svgText, requireViewBox260 = true).getOrNull()?.let { doc ->
          svgDocs[fKey] = doc
        }
      }
    }
    return LoadedFloatingPackBundle(
      rigId = FloatingRigRepository.STARTER_BRAMBLE_ID,
      format = FloatingRigFormat.SVG_PACK,
      manifest = manifest,
      rigSpec = rigSpec,
      lines = lines,
      svgDocs = svgDocs,
    ).also {
      bundleCache[FloatingRigRepository.STARTER_BRAMBLE_ID] = it
    }
  }

  private fun resolveSafeNested(parentDir: File, rawRelative: String): File? {
    val valid = SecuritySanitizer.validateNonEmptyPath(rawRelative) ?: return null
    val norm = valid.replace('\\', '/').trimStart('/')
    if (norm.isBlank() || norm.contains("..")) return null
    val candidate = File(parentDir, norm).canonicalFile
    return if (SecuritySanitizer.isFileInsideDirectory(parentDir, candidate)) candidate else null
  }

  private fun defaultSpecs(): List<FloatingRigStateSpec> {
    return FloatingPackStateKey.entries.map { k ->
      FloatingRigStateSpec(
        key = k.wireKey,
        label = k.label,
        priority = k.defaultPriority,
        blendMs = k.defaultBlendMs,
        ttlMs = k.defaultTtlMs,
        livingPetEmotion = k.livingPetEmotion.name,
        accentHex = k.defaultAccentHex,
      )
    }
  }

  fun defaultLines(): FloatingLinesDoc {
    return FloatingLinesDoc(
      states =
        FloatingPackStateKey.entries.associate { k ->
          k.wireKey to FloatingStateLineSet(primary = k.defaultLine, accentHex = k.defaultAccentHex)
        },
    )
  }
}

data class PackStateMachineOutput(
  val settledState: FloatingPackStateKey = FloatingPackStateKey.WALK,
  val targetState: FloatingPackStateKey = FloatingPackStateKey.WALK,
  val blendAlpha: Float = 1f,
  val phaseRadians: Float = 0f,
  val strideCycles: Float = 0f,
  val statusLine: String = FloatingPackStateKey.WALK.defaultLine,
  val accentHex: String = FloatingPackStateKey.WALK.defaultAccentHex,
  val bubbleOffsetDp: Float = 26f,
  val bobPx: Float = 0f,
  val tiltDegrees: Float = 0f,
  val squashX: Float = 1f,
  val squashY: Float = 1f,
  val isPaused: Boolean = false,
)

/**
 * Priority-ordered, `blendMs`-smoothed 11-state companion state machine driven by `rig_spec.json` + `lines.json`.
 * Immediately suspends TTL timers & animation advancement when `isPaused || !isScreenOn`.
 */
class FloatingPackStateMachine(
  initialBundle: LoadedFloatingPackBundle? = null,
) {
  private val lock = Any()
  private var bundle: LoadedFloatingPackBundle? = initialBundle
  private var activeOverrideState: FloatingPackStateKey? = null
  private var activeOverrideEvent: String? = null
  private var overrideExpiresAtMs: Long = Long.MAX_VALUE
  private var overridePersistent: Boolean = false
  private var telemetryState: FloatingPackStateKey = FloatingPackStateKey.WALK
  private var telemetryEventAlias: String? = null
  private var isLifecyclePaused: Boolean = false

  private var settledState: FloatingPackStateKey = FloatingPackStateKey.WALK
  private var targetState: FloatingPackStateKey = FloatingPackStateKey.WALK
  private var blendElapsedMs: Long = 260L
  private var currentBlendDurationMs: Long = 260L
  private var phaseRad: Float = 0f
  private var strideCycles: Float = 0f

  private val _output = MutableStateFlow(PackStateMachineOutput())
  val output: StateFlow<PackStateMachineOutput> = _output.asStateFlow()

  fun setBundle(nextBundle: LoadedFloatingPackBundle) {
    synchronized(lock) {
      bundle = nextBundle
      val preferredDefault =
        FloatingPackStateKey.fromWireKey(nextBundle.rigSpec.defaultState) ?: FloatingPackStateKey.WALK
      if (activeOverrideState == null && telemetryEventAlias == null) {
        telemetryState = preferredDefault
      }
      resolveLocked(System.currentTimeMillis(), deltaMs = 0L)
    }
  }

  fun submitStateTrigger(
    stateKey: FloatingPackStateKey,
    persistent: Boolean = false,
    eventAlias: String? = null,
    nowMs: Long = System.currentTimeMillis(),
  ): PackStateMachineOutput {
    synchronized(lock) {
      val b = bundle
      val spec = b?.specFor(stateKey)
      val ttl = spec?.ttlMs ?: stateKey.defaultTtlMs
      activeOverrideState = stateKey
      activeOverrideEvent = eventAlias
      overridePersistent = persistent || ttl <= 0L
      overrideExpiresAtMs = if (overridePersistent) Long.MAX_VALUE else nowMs + ttl
      resolveLocked(nowMs, deltaMs = 0L)
      return _output.value
    }
  }

  fun clearOverride(nowMs: Long = System.currentTimeMillis()) {
    synchronized(lock) {
      activeOverrideState = null
      activeOverrideEvent = null
      overridePersistent = false
      overrideExpiresAtMs = Long.MAX_VALUE
      resolveLocked(nowMs, deltaMs = 0L)
    }
  }

  fun updateFromTelemetry(
    batteryPct: Int,
    isCharging: Boolean,
    tempC: Float,
    petAction: PetAction,
    isPaused: Boolean,
    isScreenOn: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
  ): PackStateMachineOutput {
    synchronized(lock) {
      isLifecyclePaused = isPaused || !isScreenOn
      val defaultWalking =
        FloatingPackStateKey.fromWireKey(bundle?.rigSpec?.defaultState) ?: FloatingPackStateKey.WALK
      val (mapped, alias) =
        when {
          isLifecyclePaused -> FloatingPackStateKey.SLEEPING to "paused"
          tempC >= 41.0f || petAction == PetAction.PANT || petAction == PetAction.GLARE ->
            FloatingPackStateKey.ERROR to "thermalAlert"
          petAction == PetAction.SLEEP -> FloatingPackStateKey.SLEEPING to "paused"
          isCharging || petAction == PetAction.EAT -> FloatingPackStateKey.WORKING to "charging"
          batteryPct in 1..20 -> FloatingPackStateKey.NOTIFICATION to "lowBattery"
          petAction == PetAction.CURIOUS -> FloatingPackStateKey.THINKING to null
          petAction == PetAction.HAPPY -> FloatingPackStateKey.ATTENTION to null
          else -> defaultWalking to if (defaultWalking == FloatingPackStateKey.WALK) "walking" else null
        }
      telemetryState = mapped
      telemetryEventAlias = alias
      resolveLocked(nowMs, deltaMs = 0L)
      return _output.value
    }
  }

  fun step(deltaMs: Long, nowMs: Long = System.currentTimeMillis()): PackStateMachineOutput {
    synchronized(lock) {
      if (isLifecyclePaused) {
        // Freeze TTL expiration & motion curve progress immediately while paused or screen off
        resolveLocked(nowMs, deltaMs = 0L)
        return _output.value
      }
      if (activeOverrideState != null && !overridePersistent && nowMs >= overrideExpiresAtMs) {
        activeOverrideState = null
        activeOverrideEvent = null
      }
      resolveLocked(nowMs, deltaMs = deltaMs.coerceIn(0L, 120L))
      return _output.value
    }
  }

  private fun priorityOf(stateKey: FloatingPackStateKey): Int {
    return bundle?.specFor(stateKey)?.priority ?: stateKey.defaultPriority
  }

  private fun resolveLocked(nowMs: Long, deltaMs: Long) {
    val b = bundle
    val ov = activeOverrideState
    val (desired, eventAlias) =
      when {
        isLifecyclePaused -> FloatingPackStateKey.SLEEPING to "paused"
        ov != null && (overridePersistent || nowMs < overrideExpiresAtMs) &&
          (priorityOf(ov) >= priorityOf(telemetryState) || telemetryState == FloatingPackStateKey.WALK || telemetryState == FloatingPackStateKey.IDLE) ->
          ov to activeOverrideEvent
        else -> telemetryState to telemetryEventAlias
      }

    if (desired != targetState) {
      settledState = targetState
      targetState = desired
      blendElapsedMs = 0L
      val specBlend = b?.specFor(desired)?.blendMs ?: desired.defaultBlendMs
      currentBlendDurationMs = specBlend.coerceAtLeast(1L)
    }

    if (!isLifecyclePaused && deltaMs > 0L) {
      blendElapsedMs = (blendElapsedMs + deltaMs).coerceAtMost(currentBlendDurationMs)
    }

    val rawT =
      if (currentBlendDurationMs <= 0L) 1f
      else (blendElapsedMs.toFloat() / currentBlendDurationMs.toFloat()).coerceIn(0f, 1f)
    val smoothT = rawT * rawT * (3f - 2f * rawT)
    if (rawT >= 1f) {
      settledState = targetState
    }

    val fromCurve = b?.specFor(settledState)?.motionCurve ?: FloatingMotionCurveDoc()
    val toCurve = b?.specFor(targetState)?.motionCurve ?: FloatingMotionCurveDoc()

    fun lerp(a: Float, c: Float): Float = a + (c - a) * smoothT
    val phaseHz = lerp(fromCurve.phaseHz, toCurve.phaseHz).coerceAtLeast(0.1f)
    if (!isLifecyclePaused && deltaMs > 0L) {
      val stepRad = (deltaMs / 1000f) * phaseHz * 2f * PI.toFloat()
      phaseRad = (phaseRad + stepRad) % (200f * PI.toFloat())
      val strideHz = if (targetState == FloatingPackStateKey.WORKING) 2.0f else 1.35f
      strideCycles = (strideCycles + (deltaMs / 1000f) * strideHz) % 1000f
    }

    val bobAmp = lerp(fromCurve.bobAmplitudePx, toCurve.bobAmplitudePx)
    val wave = kotlin.math.sin(phaseRad)
    val bobPx = if (isLifecyclePaused) 0f else wave * bobAmp
    val tilt = lerp(fromCurve.tiltDegrees, toCurve.tiltDegrees)
    val sx = lerp(fromCurve.squashX, toCurve.squashX)
    val sy = lerp(fromCurve.squashY, toCurve.squashY)

    val line = b?.lineFor(targetState, eventAlias) ?: targetState.defaultLine
    val accent =
      b?.lines?.states?.get(targetState.wireKey)?.accentHex
        ?: b?.specFor(targetState)?.accentHex
        ?: targetState.defaultAccentHex
    val bubbleOffset = b?.rigSpec?.bubbleOffsetDp ?: 26f

    _output.value =
      PackStateMachineOutput(
        settledState = settledState,
        targetState = targetState,
        blendAlpha = smoothT,
        phaseRadians = phaseRad,
        strideCycles = strideCycles,
        statusLine = line,
        accentHex = accent,
        bubbleOffsetDp = bubbleOffset,
        bobPx = bobPx,
        tiltDegrees = tilt,
        squashX = sx,
        squashY = sy,
        isPaused = isLifecyclePaused,
      )
  }
}
