/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Brain / Dual-Key Online Neon Pet Generation (Gemini + Groq, HTTPS-Only)
 */
package com.manas.livingpet.brain

import android.graphics.Bitmap
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.NeonArchetype
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.NetworkResiliencePolicy
import com.manas.livingpet.core.OfflineQueuedTaskKind
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.WidgetFrameLimits
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.SecuritySanitizer
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.store.StoredPet
import com.manas.livingpet.widget.NeonArchetypeArtist
import com.manas.livingpet.widget.WidgetPetRenderer

data class AiPetGenerationResult(
  val spec: NeonPetSpec,
  val frames: List<Bitmap>,
  val engineLabel: String,
)

data class EmotionGenerationResult(
  val frames: List<Bitmap>,
  val emotionLine: String?,
  val engineLabel: String,
)

data class ApiKeyTestResult(
  val success: Boolean,
  val provider: String,
  val message: String,
)

/**
 * Powered by ALWAYS POSSIBLE — Generates custom 6-frame neon pets from text/emoji prompts
 * and on-demand missing emotion frame sets for Widget Mode using independent Gemini and Groq
 * API keys (trying ordered Gemini chain `gemini-3.5-flash-lite` -> `gemini-3.8-flash` ->
 * `gemini-flash-latest` with single 800ms 503 retry on primary only, immediate 429 advance,
 * and cached 404 model discovery, then Groq `llama-3.3-70b-versatile`), with deterministic
 * local fallback when offline or errored.
 */
object AiNeonPetGenerator {

  const val GEMINI_PRIMARY_MODEL = "gemini-3.5-flash-lite"
  const val GEMINI_SECONDARY_MODEL = "gemini-3.8-flash"
  const val GEMINI_FALLBACK_MODEL = "gemini-flash-latest"
  const val GEMINI_MODELS_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
  const val GEMINI_PRIMARY_ENDPOINT =
    "$GEMINI_MODELS_BASE_URL/$GEMINI_PRIMARY_MODEL:generateContent"
  const val GEMINI_SECONDARY_ENDPOINT =
    "$GEMINI_MODELS_BASE_URL/$GEMINI_SECONDARY_MODEL:generateContent"
  const val GEMINI_FALLBACK_ENDPOINT =
    "$GEMINI_MODELS_BASE_URL/$GEMINI_FALLBACK_MODEL:generateContent"
  const val GROQ_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"

  const val GROQ_MODEL = "llama-3.3-70b-versatile"
  const val GEMINI_RETRY_BACKOFF_MS = 800L

  val GEMINI_MODEL_CHAIN =
    listOf(
      GEMINI_PRIMARY_MODEL,
      GEMINI_SECONDARY_MODEL,
      GEMINI_FALLBACK_MODEL,
    )

  private const val CONNECT_TIMEOUT_MS = 6_000
  private const val READ_TIMEOUT_MS = 12_000

  val PUBLIC_ENDPOINTS =
    listOf(
      GEMINI_PRIMARY_ENDPOINT,
      GEMINI_SECONDARY_ENDPOINT,
      GEMINI_FALLBACK_ENDPOINT,
      GROQ_ENDPOINT,
    )

  private val discoveryLock = Any()
  @Volatile private var cachedDiscoveredFlashModel: String? = null

  internal fun clearDiscoveredModelCacheForTest() {
    synchronized(discoveryLock) {
      cachedDiscoveredFlashModel = null
    }
  }

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }

  internal data class HttpPostOutcome(
    val body: String? = null,
    val httpCode: Int? = null,
    val errorReason: String? = null,
    val isTransientNetwork: Boolean = false,
  )

  data class ProviderTextResult(
    val content: String? = null,
    val providerLabel: String = "",
    val failureReason: String? = null,
    val isTransientNetwork: Boolean = false,
  )

  suspend fun generateCustomNeonPet(
    prompt: String,
    apiKey: String,
  ): AiPetGenerationResult {
    val clean = SecuritySanitizer.sanitizeSingleLineHeaderValue(apiKey, 256)
    return if (clean.startsWith("gsk_")) {
      generateCustomNeonPet(prompt = prompt, geminiApiKey = "", groqApiKey = clean)
    } else {
      generateCustomNeonPet(prompt = prompt, geminiApiKey = clean, groqApiKey = "")
    }
  }

  internal suspend fun testGeminiApiKey(
    apiKey: String,
    getter: ((String) -> HttpPostOutcome)? = null,
  ): ApiKeyTestResult =
    withContext(Dispatchers.IO) {
      val cleanKey = SecuritySanitizer.sanitizeSingleLineHeaderValue(apiKey, 256)
      if (cleanKey.isBlank()) {
        return@withContext ApiKeyTestResult(false, PROVIDER_GEMINI, "Enter a Gemini API key first.")
      }
      val listUrl = buildGeminiRestUrl(GEMINI_MODELS_BASE_URL, cleanKey)
      val outcome = getter?.invoke(listUrl) ?: executeHttpsGetWithHeaders(listUrl, emptyMap())
      if (outcome.body != null && outcome.httpCode in 200..299) {
        val modelCount =
          runCatching {
            (json.parseToJsonElement(outcome.body).jsonObject["models"] as? JsonArray)?.size ?: 0
          }.getOrDefault(0)
        ApiKeyTestResult(
          success = true,
          provider = PROVIDER_GEMINI,
          message = "Gemini key verified ($modelCount models accessible).",
        )
      } else {
        val err = SecuritySanitizer.redactSecrets(outcome.errorReason ?: "HTTP ${outcome.httpCode ?: "error"}")
        ApiKeyTestResult(false, PROVIDER_GEMINI, err)
      }
    }

  internal suspend fun testGroqApiKey(
    apiKey: String,
    getter: ((String, Map<String, String>) -> HttpPostOutcome)? = null,
  ): ApiKeyTestResult =
    withContext(Dispatchers.IO) {
      val cleanKey = SecuritySanitizer.sanitizeSingleLineHeaderValue(apiKey, 256)
      if (cleanKey.isBlank()) {
        return@withContext ApiKeyTestResult(false, PROVIDER_GROQ, "Enter a Groq API key first.")
      }
      val url = "https://api.groq.com/openai/v1/models"
      val headers = mapOf("Authorization" to "Bearer $cleanKey")
      val outcome = getter?.invoke(url, headers) ?: executeHttpsGetWithHeaders(url, headers)
      if (outcome.body != null && outcome.httpCode in 200..299) {
        ApiKeyTestResult(
          success = true,
          provider = PROVIDER_GROQ,
          message = "Groq key verified (API reachable).",
        )
      } else {
        val err = SecuritySanitizer.redactSecrets(outcome.errorReason ?: "HTTP ${outcome.httpCode ?: "error"}")
        ApiKeyTestResult(false, PROVIDER_GROQ, err)
      }
    }

  suspend fun generateCustomNeonPet(
    prompt: String,
    geminiApiKey: String,
    groqApiKey: String,
    isOnline: Boolean = true,
  ): AiPetGenerationResult =
    withContext(Dispatchers.IO) {
      val cleanPrompt = SecuritySanitizer.sanitizePromptInput(prompt).ifBlank { "Neon cyber spirit" }
      val trimmedGemini = SecuritySanitizer.sanitizeSingleLineHeaderValue(geminiApiKey, 256)
      val trimmedGroq = SecuritySanitizer.sanitizeSingleLineHeaderValue(groqApiKey, 256)

      var chosenSpec: NeonPetSpec? = null
      var engineUsed = "LOCAL NEON"

      if (trimmedGemini.isNotBlank() || trimmedGroq.isNotBlank()) {
        val (aiSpec, statusLabel) =
          requestPetSpecDualProviders(
            prompt = cleanPrompt,
            geminiApiKey = trimmedGemini,
            groqApiKey = trimmedGroq,
            isOnline = isOnline,
          )
        if (aiSpec != null) {
          chosenSpec = aiSpec
          engineUsed = statusLabel
        } else {
          engineUsed = statusLabel
          if (!statusLabel.contains("503", ignoreCase = true)) {
            if (statusLabel.startsWith("LOCAL OFFLINE")) {
              AppLogcatManager.recordWarn("AiNeonGen", statusLabel)
            } else {
              AppLogcatManager.recordError("AiNeonGen", statusLabel)
            }
          }
        }
      }

      val finalSpec = chosenSpec ?: buildDeterministicSpec(cleanPrompt)
      val baseState =
        PetStateVector(
          energy = 0.84f,
          curiosity = 0.72f,
          affection = 0.78f,
          heatStress = 0.04f,
          currentAction = PetAction.IDLE,
          statusLine = finalSpec.emotionLines[PetAction.IDLE.name] ?: "${finalSpec.name} synced.",
          intensity = 0.65f,
        )

      val frames =
        renderNeonSpecFrames(
          spec = finalSpec,
          state = baseState,
          reaction = PetReactionEffect.NONE,
          frameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
        )

      AiPetGenerationResult(
        spec = finalSpec,
        frames = frames,
        engineLabel = engineUsed,
      )
    }

  suspend fun generateEmotionFrames(
    pet: StoredPet,
    emotion: PetAction,
    snapshot: EnvironmentSnapshot?,
    apiKey: String,
  ): EmotionGenerationResult {
    val clean = SecuritySanitizer.sanitizeSingleLineHeaderValue(apiKey, 256)
    return if (clean.startsWith("gsk_")) {
      generateEmotionFrames(pet, emotion, snapshot, geminiApiKey = "", groqApiKey = clean)
    } else {
      generateEmotionFrames(pet, emotion, snapshot, geminiApiKey = clean, groqApiKey = "")
    }
  }

  suspend fun generateEmotionFrames(
    pet: StoredPet,
    emotion: PetAction,
    snapshot: EnvironmentSnapshot?,
    geminiApiKey: String,
    groqApiKey: String,
    isOnline: Boolean = true,
  ): EmotionGenerationResult =
    withContext(Dispatchers.IO) {
      val baseSpec = resolveSpecForPet(pet)
      val trimmedGemini = SecuritySanitizer.sanitizeSingleLineHeaderValue(geminiApiKey, 256)
      val trimmedGroq = SecuritySanitizer.sanitizeSingleLineHeaderValue(groqApiKey, 256)

      var emotionGlowHex = moodFallbackGlowHex(emotion, baseSpec.glowHex)
      var emotionLine = baseSpec.emotionLines[emotion.name]
      var engineUsed = "LOCAL NEON"

      if (trimmedGemini.isNotBlank() || trimmedGroq.isNotBlank()) {
        val (directive, statusLabel) =
          requestEmotionDirectiveDualProviders(
            petName = pet.name,
            archetype = baseSpec.archetype,
            emotion = emotion,
            snapshot = snapshot,
            geminiApiKey = trimmedGemini,
            groqApiKey = trimmedGroq,
            isOnline = isOnline,
          )
        if (directive != null) {
          emotionGlowHex = directive.glowHex
          if (!directive.line.isNullOrBlank()) {
            emotionLine = directive.line
          }
          engineUsed = statusLabel
        } else {
          engineUsed = statusLabel
          if (!statusLabel.contains("503", ignoreCase = true)) {
            if (statusLabel.startsWith("LOCAL OFFLINE")) {
              AppLogcatManager.recordWarn("AiNeonGen", statusLabel)
            } else {
              AppLogcatManager.recordError("AiNeonGen", statusLabel)
            }
          }
        }
      }

      val adjustedSpec =
        baseSpec.copy(
          glowHex = emotionGlowHex,
          accentHex =
            if (emotion == PetAction.PANT) "#FF3355"
            else if (emotion == PetAction.EAT) "#FFB800"
            else baseSpec.accentHex,
        )

      val targetCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT

      val targetState =
        PetStateVector(
          energy = ((snapshot?.bat ?: 78) / 100f).coerceIn(0f, 1f),
          curiosity = if (emotion == PetAction.CURIOUS) 0.90f else 0.60f,
          affection = if (emotion == PetAction.HAPPY) 0.92f else 0.72f,
          heatStress = if (emotion == PetAction.PANT) 0.85f else 0.05f,
          currentAction = emotion,
          statusLine = emotionLine ?: "${pet.name} · ${emotion.name}",
          intensity = 0.75f,
        )

      val reaction =
        when (emotion) {
          PetAction.EAT -> PetReactionEffect.FEED
          PetAction.HAPPY -> PetReactionEffect.HEAD_PAT
          PetAction.PLAY -> PetReactionEffect.BODY_POKE
          else -> PetReactionEffect.NONE
        }

      val frames =
        renderNeonSpecFrames(
          spec = adjustedSpec,
          state = targetState,
          reaction = reaction,
          frameCount = targetCount,
        )

      EmotionGenerationResult(
        frames = frames,
        emotionLine = emotionLine,
        engineLabel = engineUsed,
      )
    }

  fun resolveSpecForPet(pet: StoredPet): NeonPetSpec {
    pet.neonSpec?.let { return it }
    PetStoreManager.builtInSpecForId(pet.id)?.let { return it }
    return NeonPetSpec(
      name = pet.name,
      archetype = NeonArchetype.CAT.name,
      primaryHex = "#00F0FF",
      accentHex = "#7C4DFF",
      glowHex = "#00E5FF",
      eyeStyle = "CYBER_OVAL",
      earOrCrownStyle = "SHARP",
      motionStyle = "FLOAT_BREATHE",
    )
  }

  fun renderNeonSpecFrames(
    spec: NeonPetSpec,
    state: PetStateVector,
    reaction: PetReactionEffect = PetReactionEffect.NONE,
    frameCount: Int = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
    sizePx: Int = WidgetPetRenderer.FRAME_SIZE_PX,
    transparentBackdrop: Boolean = false,
    transparentFullBleed: Boolean = false,
    widthPx: Int = sizePx,
    heightPx: Int = sizePx,
    batPct: Int = state.energyPct,
    tempC: Float = 32.0f,
  ): List<Bitmap> {
    val maxAllowedPx =
      if (transparentFullBleed) WidgetPetRenderer.MAX_HD_FRAME_SIZE_PX
      else WidgetPetRenderer.FRAME_SIZE_PX
    val safeW = widthPx.coerceIn(96, maxAllowedPx)
    val safeH = heightPx.coerceIn(96, maxAllowedPx)
    val count = frameCount.coerceIn(3, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)
    return (0 until count).map { idx ->
      NeonArchetypeArtist.renderSingleSpecFrame(
        spec = spec,
        state = state,
        reaction = reaction,
        frameIndex = idx,
        totalFrames = count,
        px = minOf(safeW, safeH),
        transparentBackdrop = transparentBackdrop,
        transparentFullBleed = transparentFullBleed,
        widthPx = safeW,
        heightPx = safeH,
        batPct = batPct,
        tempC = tempC,
      )
    }
  }

  private fun moodFallbackGlowHex(emotion: PetAction, defaultGlow: String): String {
    return when (emotion) {
      PetAction.PANT -> "#FF3355"
      PetAction.SLEEP -> "#6BA6FF"
      PetAction.EAT -> "#FFB800"
      PetAction.HAPPY -> "#00F0FF"
      PetAction.PLAY -> "#00FFA3"
      PetAction.GLARE -> "#FFB800"
      PetAction.CURIOUS -> "#9D7CFF"
      PetAction.IDLE -> defaultGlow
    }
  }

  fun buildDeterministicSpec(prompt: String): NeonPetSpec {
    val lower = prompt.lowercase(Locale.US)
    val compact = lower.replace(".", "")
    val archetype =
      when {
        lower.contains("3d hologram") || lower.contains("stark hologram") || lower.contains("exploded suit") || lower.contains("exploded schematic") ->
          NeonArchetype.STARK_HOLOGRAM_3D
        lower.contains("full suit") || lower.contains("full body") || lower.contains("full-body") || lower.contains("full armor") || lower.contains("winged neon") || lower.contains("winged bleeding edge") || (lower.contains("wing") && (lower.contains("mark l") || lower.contains("mark 50") || lower.contains("iron man"))) ->
          NeonArchetype.IRON_MAN_FULL_BODY
        lower.contains("hulkbuster") || lower.contains("igor") || lower.contains("mark 44") || lower.contains("mark xliv") ->
          NeonArchetype.HULKBUSTER_SUIT
        compact.contains("edith") || lower.contains("glasses") || lower.contains("shades") ->
          NeonArchetype.EDITH_GLASSES
        compact.contains("jarvis") || compact.contains("friday") || lower.contains("hologram") ->
          NeonArchetype.JARVIS_CORE
        lower.contains("briefcase") || lower.contains("veronica") ->
          NeonArchetype.STARK_BRIEFCASE
        lower.contains("repulsor") || lower.contains("uni-beam") || lower.contains("unibeam") || lower.contains("proton cannon") ->
          NeonArchetype.REPULSOR_PALM
        lower.contains("nano-gauntlet") || lower.contains("nano gauntlet") ->
          NeonArchetype.NANO_GAUNTLET
        lower.contains("nano shield") || lower.contains("nano energy shield") ->
          NeonArchetype.NANO_SHIELD
        lower.contains("plasma blade") || lower.contains("laser cutter") || lower.contains("nano hammer") ->
          NeonArchetype.NANO_BLADE
        lower.contains("missile") || lower.contains("gatling") || lower.contains("thruster") || lower.contains("boot jet") ->
          NeonArchetype.MISSILE_POD
        lower.contains("dum-e") || lower.contains("iron legion") || lower.contains("sentry") ->
          NeonArchetype.STARK_BOT
        lower.contains("triangle") && (lower.contains("arc") || lower.contains("reactor") || lower.contains("mark 6") || lower.contains("mark vi")) ->
          NeonArchetype.ARC_REACTOR_TRIANGLE
        lower.contains("iron man") || lower.contains("war machine") || lower.contains("iron patriot") || lower.contains("rescue") || lower.contains("endo-sym") || lower.contains("model-prime") || lower.contains("bleeding edge") ->
          NeonArchetype.IRON_MAN_HELMET
        lower.contains("frog") || lower.contains("🐸") || lower.contains("toad") || lower.contains("ribbit") || lower.contains("amphibian") ->
          NeonArchetype.FROG
        lower.contains("arc") || lower.contains("reactor") || lower.contains("iron") || lower.contains("nano") ->
          NeonArchetype.ARC_REACTOR
        lower.contains("spider") || lower.contains("🕷") || lower.contains("web") ->
          NeonArchetype.SPIDER
        lower.contains("symbiote") || lower.contains("venom") && !lower.contains("viper") ->
          NeonArchetype.SYMBIOTE
        lower.contains("shield") || lower.contains("vibranium") || lower.contains("captain") ->
          NeonArchetype.SHIELD
        lower.contains("mjolnir") || lower.contains("hammer") || lower.contains("stormbreaker") || lower.contains("thor") ->
          NeonArchetype.HAMMER
        lower.contains("tesseract") || lower.contains("cube") || lower.contains("box") || lower.contains("📦") || lower.contains("block") ->
          NeonArchetype.CUBE
        lower.contains("snake") || lower.contains("viper") || lower.contains("cobra") || lower.contains("🐍") ->
          NeonArchetype.SNAKE
        lower.contains("phoenix") || lower.contains("falcon") || lower.contains("hawk") ->
          NeonArchetype.PHOENIX
        lower.contains("ghost") || lower.contains("specter") || lower.contains("👻") ->
          NeonArchetype.GHOST
        lower.contains("jelly") || lower.contains("🪼") ->
          NeonArchetype.JELLYFISH
        lower.contains("owl") || lower.contains("🦉") ->
          NeonArchetype.OWL
        lower.contains("dino") || lower.contains("rex") || lower.contains("🦖") ->
          NeonArchetype.DINO
        lower.contains("fox") || lower.contains("🦊") || lower.contains("kitsune") ->
          NeonArchetype.FOX
        lower.contains("dragon") || lower.contains("🐉") || lower.contains("drake") || lower.contains("wyvern") ->
          NeonArchetype.DRAGON
        lower.contains("wolf") || lower.contains("🐺") || lower.contains("hound") || lower.contains("bear") ->
          NeonArchetype.WOLF
        lower.contains("bot") || lower.contains("🤖") || lower.contains("mech") || lower.contains("droid") || lower.contains("arachnid") ->
          NeonArchetype.BOT
        lower.contains("orb") || lower.contains("✨") || lower.contains("🌙") || lower.contains("spirit") || lower.contains("gamma") || lower.contains("infinity") ->
          NeonArchetype.ORB
        else -> NeonArchetype.CAT
      }

    val isWingedBleedingEdge =
      archetype == NeonArchetype.IRON_MAN_FULL_BODY &&
        (lower.contains("wing") || lower.contains("shield crest") || lower.contains("mk50 flagship"))

    val chassisType =
      when {
        isWingedBleedingEdge -> "WINGED_BLEEDING_EDGE"
        lower.contains("hulkbuster") || lower.contains("igor") || lower.contains("heavy") || lower.contains("striker") -> "HEAVY_BUSTER"
        lower.contains("war machine") || lower.contains("patriot") -> "WAR_MACHINE_ORDNANCE"
        lower.contains("bones") || lower.contains("skeleton") || lower.contains("mark i") -> "SKELETON_BONES"
        lower.contains("nano") || lower.contains("bleeding edge") || lower.contains("endo-sym") || lower.contains("mark 85") || lower.contains("mark lxxxv") || lower.contains("rescue") -> "NANO_SLEEK"
        else -> "STANDARD_SLIM"
      }

    val reactorShape =
      when {
        isWingedBleedingEdge || lower.contains("triangle") || lower.contains("mark vi") || lower.contains("mark 6") -> "TRIANGLE"
        lower.contains("nano") || lower.contains("hex") || lower.contains("mark l") || lower.contains("mark 50") -> "HEX_NANO"
        lower.contains("heartbreaker") || lower.contains("wide") || lower.contains("hulkbuster") -> "WIDE_RT"
        lower.contains("patriot") || lower.contains("star") -> "STAR_CORE"
        lower.contains("godbuster") || lower.contains("crimson") -> "REACTOR_RED"
        else -> "CIRCLE"
      }

    val (primaryHex, accentHex, glowHex) =
      when {
        isWingedBleedingEdge -> Triple("#FF1A2B", "#FFB800", "#00F2FF")
        archetype in setOf(NeonArchetype.IRON_MAN_HELMET, NeonArchetype.IRON_MAN_FULL_BODY, NeonArchetype.HULKBUSTER_SUIT, NeonArchetype.REPULSOR_PALM, NeonArchetype.NANO_GAUNTLET, NeonArchetype.NANO_SHIELD, NeonArchetype.NANO_BLADE) ->
          Triple("#FF1E2D", "#FFD147", "#00F0FF")
        archetype == NeonArchetype.EDITH_GLASSES || archetype == NeonArchetype.JARVIS_CORE ->
          Triple("#FFD147", "#00F0FF", "#00F0FF")
        lower.contains("fire") || lower.contains("🔥") || lower.contains("crimson") || lower.contains("red") || lower.contains("spider") ->
          Triple("#FF3355", "#FFB800", "#FF3355")
        lower.contains("gold") || lower.contains("amber") || lower.contains("⚡") || lower.contains("sun") || lower.contains("infinity") ->
          Triple("#FFB800", "#00F0FF", "#FFB800")
        lower.contains("emerald") || lower.contains("mint") || lower.contains("green") || lower.contains("🍀") || lower.contains("gamma") || lower.contains("viper") || archetype == NeonArchetype.FROG ->
          Triple("#00FFA3", "#00E5FF", "#00FFA3")
        lower.contains("night") || lower.contains("moon") || lower.contains("🌙") || lower.contains("violet") || lower.contains("purple") || lower.contains("panther") ->
          Triple("#9D7CFF", "#6BA6FF", "#9D7CFF")
        lower.contains("pink") || lower.contains("🌸") || lower.contains("sakura") || lower.contains("magenta") ->
          Triple("#FF4D9D", "#9D7CFF", "#FF4D9D")
        else -> Triple("#00F0FF", "#7C4DFF", "#00E5FF")
      }

    val crownStyle =
      when {
        isWingedBleedingEdge -> "MK50_WINGED_FLAGSHIP"
        lower.contains("dum-e") -> "DUM_E_BOT"
        lower.contains("veronica") -> "VERONICA_POD"
        lower.contains("unibeam") || lower.contains("uni-beam") -> "UNI_BEAM"
        lower.contains("proton") -> "PROTON_CANNON"
        compact.contains("friday") -> "FRIDAY_HUD"
        lower.contains("wing thruster") -> "WING_THRUSTER"
        lower.contains("nano hammer") -> "NANO_HAMMER"
        lower.contains("cobra") -> "COBRA_HOOD"
        lower.contains("nano") -> "NANO_CORE"
        lower.contains("stormbreaker") -> "STORMBREAKER"
        lower.contains("web") -> "WEB_FILAMENT"
        lower.contains("infinity") -> "INFINITY_STONES"
        lower.contains("tiger") -> "TIGER_STRIPES"
        lower.contains("panther") -> "PANTHER_MASK"
        lower.contains("bunny") -> "BUNNY_EARS"
        lower.contains("bear") -> "BEAR_EARS"
        else -> "NEON_CREST"
      }

    val cleanedWords =
      prompt
        .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(3)
    val baseName =
      if (cleanedWords.isNotEmpty()) {
        cleanedWords.joinToString(" ") { w ->
          w.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString() }
        }
      } else {
        "Neon ${archetype.name.lowercase(Locale.US).replace('_', ' ').replaceFirstChar { it.titlecase(Locale.US) }}"
      }

    val eyeStyle =
      when (archetype) {
        NeonArchetype.BOT, NeonArchetype.IRON_MAN_HELMET, NeonArchetype.HULKBUSTER_SUIT, NeonArchetype.STARK_BOT -> "VISOR_BAR"
        NeonArchetype.FOX, NeonArchetype.DRAGON, NeonArchetype.WOLF, NeonArchetype.SNAKE, NeonArchetype.SPIDER -> "SHARP_SLIT"
        NeonArchetype.FROG -> "CUTE_KAWAII"
        else -> "CYBER_OVAL"
      }

    val motionStyle =
      when (archetype) {
        NeonArchetype.ORB, NeonArchetype.BOT, NeonArchetype.ARC_REACTOR, NeonArchetype.ARC_REACTOR_TRIANGLE, NeonArchetype.JARVIS_CORE, NeonArchetype.REPULSOR_PALM, NeonArchetype.SHIELD, NeonArchetype.NANO_SHIELD, NeonArchetype.CUBE -> "PULSE_ORBIT"
        NeonArchetype.FROG, NeonArchetype.NANO_BLADE, NeonArchetype.MISSILE_POD -> "ENERGETIC_BOUNCE"
        else -> "FLOAT_BREATHE"
      }

    val lines =
      mapOf(
        PetAction.IDLE.name to "$baseName glowing softly.",
        PetAction.PLAY.name to "$baseName surging with sparks!",
        PetAction.SLEEP.name to "$baseName resting in AMOLED shadow.",
        PetAction.PANT.name to "$baseName venting thermal energy.",
        PetAction.GLARE.name to "$baseName watching the glass.",
        PetAction.EAT.name to "$baseName absorbing power!",
        PetAction.CURIOUS.name to "$baseName scanning ambient signals.",
        PetAction.HAPPY.name to "$baseName humming happily!",
      )

    return NeonPetSpec(
      name = baseName.take(28),
      archetype = archetype.name,
      primaryHex = primaryHex,
      accentHex = accentHex,
      glowHex = glowHex,
      eyeStyle = eyeStyle,
      earOrCrownStyle = crownStyle,
      motionStyle = motionStyle,
      emotionLines = lines,
      chassisType = chassisType,
      reactorShape = reactorShape,
    )
  }

  internal suspend fun executeDualProviderText(
    geminiApiKey: String,
    groqApiKey: String,
    isOnline: Boolean = true,
    offlineTaskKind: OfflineQueuedTaskKind? = null,
    offlineTaskDetail: String = "",
    geminiCaller: suspend (String) -> ProviderTextResult,
    groqCaller: suspend (String) -> ProviderTextResult,
  ): ProviderTextResult {
    val cleanGemini = SecuritySanitizer.sanitizeSingleLineHeaderValue(geminiApiKey, 256)
    val cleanGroq = SecuritySanitizer.sanitizeSingleLineHeaderValue(groqApiKey, 256)
    if ((cleanGemini.isNotBlank() || cleanGroq.isNotBlank()) && !isOnline) {
      if (offlineTaskKind != null) {
        NetworkResiliencePolicy.enqueueOfflineTask(offlineTaskKind, offlineTaskDetail)
      }
      return ProviderTextResult(
        content = null,
        providerLabel = "LOCAL OFFLINE: Queued locally for sync",
        failureReason = "Offline — queued locally",
        isTransientNetwork = true,
      )
    }

    val errors = mutableListOf<String>()
    var sawTransientNetwork = false

    if (cleanGemini.isNotBlank()) {
      val gemAttempt = runCatching { geminiCaller(cleanGemini) }
      val gemRes = gemAttempt.getOrNull()
      if (gemRes != null && !gemRes.content.isNullOrBlank()) {
        return gemRes.copy(providerLabel = PROVIDER_GEMINI)
      }
      val err = gemAttempt.exceptionOrNull()
      if (gemRes?.isTransientNetwork == true || NetworkResiliencePolicy.isTransientNetworkException(err)) {
        sawTransientNetwork = true
      }
      errors.add(gemRes?.failureReason ?: err?.message ?: "Gemini failed")
    }

    if (cleanGroq.isNotBlank()) {
      val groqAttempt = runCatching { groqCaller(cleanGroq) }
      val groqRes = groqAttempt.getOrNull()
      if (groqRes != null && !groqRes.content.isNullOrBlank()) {
        return groqRes.copy(providerLabel = PROVIDER_GROQ)
      }
      val err = groqAttempt.exceptionOrNull()
      if (groqRes?.isTransientNetwork == true || NetworkResiliencePolicy.isTransientNetworkException(err)) {
        sawTransientNetwork = true
      }
      errors.add(groqRes?.failureReason ?: err?.message ?: "Groq failed")
    }

    val combinedReason =
      errors.joinToString("; ")
        .ifBlank { "No Gemini or Groq API key configured" }
        .let { SecuritySanitizer.redactSecrets(it) }
        .take(180)
    if (sawTransientNetwork && offlineTaskKind != null) {
      NetworkResiliencePolicy.enqueueOfflineTask(offlineTaskKind, offlineTaskDetail)
    }
    return ProviderTextResult(
      content = null,
      providerLabel =
        if (sawTransientNetwork) "LOCAL OFFLINE: Queued locally for sync"
        else "LOCAL FALLBACK: $combinedReason",
      failureReason = combinedReason,
      isTransientNetwork = sawTransientNetwork,
    )
  }

  internal suspend fun requestPetDecisionDualProviders(
    compactPromptJson: String,
    geminiApiKey: String,
    groqApiKey: String,
    isOnline: Boolean = true,
    geminiCaller: (suspend (String, String, String) -> ProviderTextResult)? = null,
    groqCaller: (suspend (String, String, String) -> ProviderTextResult)? = null,
  ): ProviderTextResult {
    val systemInstruction =
      "You are the Living Pet brain. Given compact telemetry JSON, reply with JSON ONLY containing: " +
        "act (IDLE|PLAY|SLEEP|PANT|GLARE|EAT|CURIOUS|HAPPY), dE (float -0.2..0.2), dA (float -0.2..0.2), " +
        "intensity (float 0.2..1.0), line (short <=60 char status)."
    return executeDualProviderText(
      geminiApiKey = geminiApiKey,
      groqApiKey = groqApiKey,
      isOnline = isOnline,
      offlineTaskKind = OfflineQueuedTaskKind.BRAIN_SYNC,
      offlineTaskDetail = compactPromptJson.take(60),
      geminiCaller = { key ->
        geminiCaller?.invoke(systemInstruction, compactPromptJson, key)
          ?: callGeminiRestWith404Fallback(
            systemInstruction = systemInstruction,
            userPrompt = compactPromptJson,
            apiKey = key,
          )
      },
      groqCaller = { key ->
        groqCaller?.invoke(systemInstruction, compactPromptJson, key)
          ?: callGroqOpenAi(
            systemInstruction = systemInstruction,
            userPrompt = compactPromptJson,
            apiKey = key,
          )
      },
    )
  }

  private suspend fun requestPetSpecDualProviders(
    prompt: String,
    geminiApiKey: String,
    groqApiKey: String,
    isOnline: Boolean = true,
  ): Pair<NeonPetSpec?, String> {
    val systemInstruction =
      "Design a minimalist AMOLED neon cyber-pet JSON ONLY. Output keys: " +
        "name (string <=24 chars), archetype (CAT|FOX|BOT|ORB|DRAGON|WOLF|SNAKE|PHOENIX|GHOST|JELLYFISH|OWL|DINO|FROG|ARC_REACTOR|IRON_MAN_HELMET|IRON_MAN_FULL_BODY|HULKBUSTER_SUIT|REPULSOR_PALM|ARC_REACTOR_TRIANGLE|NANO_GAUNTLET|NANO_SHIELD|NANO_BLADE|EDITH_GLASSES|JARVIS_CORE|STARK_BRIEFCASE|MISSILE_POD|STARK_BOT|SPIDER|SYMBIOTE|SHIELD|HAMMER|CUBE), " +
        "map frog/toad/amphibian to FROG, box/cube/block to CUBE, and full-body iron man armor suit to IRON_MAN_FULL_BODY, " +
        "primaryHex (#RRGGBB), accentHex (#RRGGBB), glowHex (#RRGGBB), " +
        "eyeStyle (CYBER_OVAL|VISOR_BAR|SHARP_SLIT|CUTE_KAWAII), earOrCrownStyle (string), " +
        "motionStyle (FLOAT_BREATHE|PULSE_ORBIT|ENERGETIC_BOUNCE), " +
        "chassisType (STANDARD_SLIM|NANO_SLEEK|HEAVY_BUSTER|WAR_MACHINE_ORDNANCE|SKELETON_BONES), " +
        "reactorShape (CIRCLE|TRIANGLE|HEX_NANO|WIDE_RT|STAR_CORE|REACTOR_RED), " +
        "emotionLines (object with keys IDLE,PLAY,SLEEP,PANT,GLARE,EAT,CURIOUS,HAPPY)."
    val userMsg = "Create a futuristic AMOLED neon pet matching: \"$prompt\""

    var parsedSpec: NeonPetSpec? = null
    val result =
      executeDualProviderText(
        geminiApiKey = geminiApiKey,
        groqApiKey = groqApiKey,
        isOnline = isOnline,
        offlineTaskKind = OfflineQueuedTaskKind.PET_GENERATION,
        offlineTaskDetail = prompt,
        geminiCaller = { key ->
          val res = callGeminiRestWith404Fallback(systemInstruction, userMsg, key)
          if (!res.content.isNullOrBlank()) {
            val spec = parseNeonPetSpecJson(res.content, fallbackPrompt = prompt)
            if (spec != null) {
              parsedSpec = spec
              res
            } else {
              res.copy(content = null, failureReason = "Gemini JSON parse error")
            }
          } else {
            res
          }
        },
        groqCaller = { key ->
          val res = callGroqOpenAi(systemInstruction, userMsg, key)
          if (!res.content.isNullOrBlank()) {
            val spec = parseNeonPetSpecJson(res.content, fallbackPrompt = prompt)
            if (spec != null) {
              parsedSpec = spec
              res
            } else {
              res.copy(content = null, failureReason = "Groq JSON parse error")
            }
          } else {
            res
          }
        },
      )
    return Pair(parsedSpec, result.providerLabel)
  }

  private data class EmotionDirective(val glowHex: String, val line: String?)

  private suspend fun requestEmotionDirectiveDualProviders(
    petName: String,
    archetype: String,
    emotion: PetAction,
    snapshot: EnvironmentSnapshot?,
    geminiApiKey: String,
    groqApiKey: String,
    isOnline: Boolean = true,
  ): Pair<EmotionDirective?, String> {
    val systemInstruction =
      "Return strict JSON ONLY with keys: glowHex (#RRGGBB neon color matching emotion), line (short <=45 chars pet status)."
    val userMsg =
      "Pet '$petName' ($archetype) entered emotion ${emotion.name}. bat=${snapshot?.bat ?: 75}%, temp=${snapshot?.tempC ?: 32f}C, chg=${snapshot?.chg ?: false}."

    var parsedDirective: EmotionDirective? = null
    val result =
      executeDualProviderText(
        geminiApiKey = geminiApiKey,
        groqApiKey = groqApiKey,
        isOnline = isOnline,
        offlineTaskKind = OfflineQueuedTaskKind.EMOTION_REFRESH,
        offlineTaskDetail = "$petName:${emotion.name}",
        geminiCaller = { key ->
          val res = callGeminiRestWith404Fallback(systemInstruction, userMsg, key)
          val d = res.content?.let { parseEmotionDirective(it, emotion) }
          if (d != null) {
            parsedDirective = d
            res
          } else {
            res.copy(content = null, failureReason = res.failureReason ?: "Gemini emotion JSON error")
          }
        },
        groqCaller = { key ->
          val res = callGroqOpenAi(systemInstruction, userMsg, key)
          val d = res.content?.let { parseEmotionDirective(it, emotion) }
          if (d != null) {
            parsedDirective = d
            res
          } else {
            res.copy(content = null, failureReason = res.failureReason ?: "Groq emotion JSON error")
          }
        },
      )
    return Pair(parsedDirective, result.providerLabel)
  }

  private fun parseEmotionDirective(rawText: String, emotion: PetAction): EmotionDirective? {
    val slice = extractJsonSlice(rawText) ?: return null
    val obj = runCatching { json.parseToJsonElement(slice).jsonObject }.getOrNull() ?: return null
    val glow = sanitizeHex(obj["glowHex"]?.jsonPrimitive?.content, moodFallbackGlowHex(emotion, "#00F0FF"))
    val line = obj["line"]?.jsonPrimitive?.content?.trim()?.take(60)
    return EmotionDirective(glowHex = glow, line = line)
  }

  internal fun buildGeminiRestUrl(baseEndpoint: String, apiKey: String): String {
    val encodedKey = URLEncoder.encode(apiKey, StandardCharsets.UTF_8.name())
    return "$baseEndpoint?key=$encodedKey"
  }

  internal fun buildGeminiGenerateUrl(modelId: String, apiKey: String): String {
    val cleanModel = modelId.removePrefix("models/").trim()
    return buildGeminiRestUrl("$GEMINI_MODELS_BASE_URL/$cleanModel:generateContent", apiKey)
  }

  internal fun selectLatestFlashModelFromModelsJson(rawJson: String): String? {
    val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
    val modelsArr = root["models"] as? JsonArray ?: return null

    data class CandidateModel(
      val id: String,
      val isPrimaryStyle: Boolean,
      val isNonLite: Boolean,
      val major: Int,
      val minor: Int,
      val patch: Int,
      val isLatestAlias: Boolean,
    )

    val versionRegex = Regex("gemini-(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?")
    val candidates = mutableListOf<CandidateModel>()

    for (el in modelsArr) {
      val obj = el as? JsonObject ?: continue
      val rawName = (obj["name"] as? JsonPrimitive)?.content ?: continue
      val modelId = rawName.removePrefix("models/").trim()
      val lowerId = modelId.lowercase(Locale.US)
      if (!lowerId.contains("flash")) continue

      val methodsArr = obj["supportedGenerationMethods"] as? JsonArray
      if (methodsArr != null) {
        val supportsGen =
          methodsArr.any { m ->
            (m as? JsonPrimitive)?.content?.equals("generateContent", ignoreCase = true) == true
          }
        if (!supportsGen) continue
      }

      val isNonTextVariant =
        lowerId.contains("tts") ||
          lowerId.contains("image") ||
          lowerId.contains("live") ||
          lowerId.contains("native-audio") ||
          lowerId.contains("customtools")
      val match = versionRegex.find(lowerId)
      val major = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
      val minor = match?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
      val patch = match?.groupValues?.getOrNull(3)?.toIntOrNull() ?: 0
      candidates.add(
        CandidateModel(
          id = modelId,
          isPrimaryStyle = !isNonTextVariant,
          isNonLite = !lowerId.contains("lite"),
          major = major,
          minor = minor,
          patch = patch,
          isLatestAlias = lowerId.contains("latest"),
        ),
      )
    }

    val best =
      candidates.maxWithOrNull(
        compareBy<CandidateModel>(
          { it.isPrimaryStyle },
          { it.major },
          { it.minor },
          { it.patch },
          { it.isNonLite },
          { it.isLatestAlias },
          { it.id },
        ),
      )
    return best?.id
  }

  internal suspend fun callGeminiRestWith404Fallback(
    systemInstruction: String,
    userPrompt: String,
    apiKey: String,
    backoffDelayMs: Long = GEMINI_RETRY_BACKOFF_MS,
    getter: (String) -> HttpPostOutcome = { url -> executeHttpsGet(url) },
    poster: (String, String, Map<String, String>) -> HttpPostOutcome = { url, body, hdrs ->
      executeHttpsPost(url, body, hdrs)
    },
  ): ProviderTextResult {
    val payload =
      buildJsonObject {
        put(
          "contents",
          buildJsonArray {
            add(
              buildJsonObject {
                put("role", "user")
                put(
                  "parts",
                  buildJsonArray {
                    add(buildJsonObject { put("text", "$systemInstruction\n$userPrompt") })
                  },
                )
              },
            )
          },
        )
      }.toString()

    suspend fun postWithTransientRetry(modelId: String): HttpPostOutcome {
      val url = buildGeminiGenerateUrl(modelId, apiKey)
      val first = poster(url, payload, emptyMap())
      // On 429 (quota exceeded): zero retry on same model -> immediately advance.
      // On 503 (high demand): at most 1 short 800ms retry ONLY on primary gemini-3.5-flash-lite.
      if (first.httpCode == 503 && modelId == GEMINI_PRIMARY_MODEL) {
        if (backoffDelayMs > 0L) {
          delay(backoffDelayMs)
        }
        return poster(url, payload, emptyMap())
      }
      return first
    }

    var finalOutcome: HttpPostOutcome? = null
    var allHardcoded404 = true

    for (modelId in GEMINI_MODEL_CHAIN) {
      val outcome = postWithTransientRetry(modelId)
      finalOutcome = outcome
      if (outcome.body != null) {
        allHardcoded404 = false
        break
      }
      if (outcome.httpCode != 404) {
        allHardcoded404 = false
        // On auth/invalid-request stop immediately; on 503/429/5xx advance to next model in chain
        if (outcome.httpCode in setOf(400, 401, 403)) {
          break
        }
      }
    }

    if (finalOutcome?.body == null && allHardcoded404) {
      var discoveredModel = synchronized(discoveryLock) { cachedDiscoveredFlashModel }
      if (discoveredModel == null) {
        val listUrl = buildGeminiRestUrl(GEMINI_MODELS_BASE_URL, apiKey)
        val listOutcome = getter(listUrl)
        val selected = listOutcome.body?.let { selectLatestFlashModelFromModelsJson(it) }
        if (!selected.isNullOrBlank()) {
          synchronized(discoveryLock) {
            cachedDiscoveredFlashModel = selected
          }
          discoveredModel = selected
        }
      }
      if (!discoveredModel.isNullOrBlank() && discoveredModel !in GEMINI_MODEL_CHAIN) {
        finalOutcome = postWithTransientRetry(discoveredModel)
      }
    }

    if (finalOutcome?.body == null) {
      val code = finalOutcome?.httpCode
      val isTransient =
        finalOutcome?.isTransientNetwork == true || code == 503 || code == 429 || (code != null && code in 500..599)
      return ProviderTextResult(
        content = null,
        providerLabel = PROVIDER_GEMINI,
        failureReason = finalOutcome?.errorReason ?: "Gemini HTTP ${code ?: "error"}",
        isTransientNetwork = isTransient,
      )
    }

    val extracted =
      runCatching {
        val root = json.parseToJsonElement(finalOutcome.body).jsonObject
        val cands = (root["candidates"] as? JsonArray) ?: return@runCatching null
        val content = cands.firstOrNull()?.jsonObject?.get("content")?.jsonObject ?: return@runCatching null
        val parts = (content["parts"] as? JsonArray) ?: return@runCatching null
        parts.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
      }.getOrNull()

    return if (!extracted.isNullOrBlank()) {
      ProviderTextResult(content = extracted, providerLabel = PROVIDER_GEMINI)
    } else {
      ProviderTextResult(
        content = null,
        providerLabel = PROVIDER_GEMINI,
        failureReason = "Gemini empty candidate",
      )
    }
  }

  private fun callGroqOpenAi(
    systemInstruction: String,
    userPrompt: String,
    apiKey: String,
  ): ProviderTextResult {
    val payload =
      buildJsonObject {
        put("model", GROQ_MODEL)
        put("temperature", 0.7)
        put(
          "messages",
          buildJsonArray {
            add(
              buildJsonObject {
                put("role", "system")
                put("content", systemInstruction)
              },
            )
            add(
              buildJsonObject {
                put("role", "user")
                put("content", userPrompt)
              },
            )
          },
        )
      }.toString()

    val outcome =
      executeHttpsPost(
        urlString = GROQ_ENDPOINT,
        jsonBody = payload,
        headers = mapOf("Authorization" to "Bearer $apiKey"),
      )

    if (outcome.body == null) {
      val code = outcome.httpCode
      val isTransient =
        outcome.isTransientNetwork || code == 503 || code == 429 || (code != null && code in 500..599)
      return ProviderTextResult(
        content = null,
        providerLabel = PROVIDER_GROQ,
        failureReason = outcome.errorReason ?: "Groq HTTP ${code ?: "error"}",
        isTransientNetwork = isTransient,
      )
    }

    val extracted =
      runCatching {
        val root = json.parseToJsonElement(outcome.body).jsonObject
        val choices = (root["choices"] as? JsonArray) ?: return@runCatching null
        val msg = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject ?: return@runCatching null
        msg["content"]?.jsonPrimitive?.content
      }.getOrNull()

    return if (!extracted.isNullOrBlank()) {
      ProviderTextResult(content = extracted, providerLabel = PROVIDER_GROQ)
    } else {
      ProviderTextResult(
        content = null,
        providerLabel = PROVIDER_GROQ,
        failureReason = "Groq empty choice",
      )
    }
  }

  private fun executeHttpsGet(urlString: String): HttpPostOutcome {
    return executeHttpsGetWithHeaders(urlString, emptyMap())
  }

  private fun executeHttpsGetWithHeaders(
    urlString: String,
    headers: Map<String, String>,
  ): HttpPostOutcome {
    var conn: HttpsURLConnection? = null
    val safeEndpointName = SecuritySanitizer.redactSecrets(urlString)
    val providerPrefix = if (safeEndpointName.contains("groq", ignoreCase = true)) "Groq" else "Gemini"
    return try {
      val verifiedConn =
        SecuritySanitizer.openVerifiedHttpsConnection(
          rawUrl = urlString,
          method = "GET",
          connectTimeoutMs = CONNECT_TIMEOUT_MS,
          readTimeoutMs = READ_TIMEOUT_MS,
        ) ?: return HttpPostOutcome(errorReason = "Blocked non-HTTPS URL")
      conn = verifiedConn
      verifiedConn.setRequestProperty("Connection", "close")
      headers.forEach { (k, v) ->
        val safeKey = SecuritySanitizer.sanitizeSingleLineHeaderValue(k, 64)
        val safeVal = SecuritySanitizer.sanitizeSingleLineHeaderValue(v, 512)
        if (safeKey.isNotBlank() && safeVal.isNotBlank()) {
          verifiedConn.setRequestProperty(safeKey, safeVal)
        }
      }
      val code = verifiedConn.responseCode
      if (code !in 200..299) {
        val errBody =
          runCatching {
            verifiedConn.errorStream?.let { s ->
              BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText().take(200) }
            }
          }.getOrNull()
        val cleanErr = SecuritySanitizer.redactSecrets(errBody ?: "").replace(Regex("\\s+"), " ").take(90)
        val reason = if (cleanErr.isNotBlank()) "$providerPrefix HTTP $code: $cleanErr" else "$providerPrefix HTTP $code"
        val isTransient = code == 503 || code == 429 || code in 500..599
        if (code == 503) {
          // Handle temporary HTTP 503 service unavailability silently without surfacing an error
        } else if (isTransient) {
          AppLogcatManager.recordWarn("AiNeonGen", "HTTPS GET $safeEndpointName returned $reason")
        } else {
          AppLogcatManager.recordError("AiNeonGen", "HTTPS GET $safeEndpointName returned $reason")
        }
        return HttpPostOutcome(httpCode = code, errorReason = reason, isTransientNetwork = isTransient)
      }
      val body = BufferedReader(InputStreamReader(verifiedConn.inputStream, Charsets.UTF_8)).use { it.readText() }
      HttpPostOutcome(body = body, httpCode = code)
    } catch (t: Throwable) {
      val reason = "$providerPrefix ${t.javaClass.simpleName}: ${t.message ?: "network error"}"
      val transient = NetworkResiliencePolicy.isTransientNetworkException(t)
      if (transient) {
        AppLogcatManager.recordWarn("AiNeonGen", "HTTPS GET offline/transient for $safeEndpointName", t)
      } else {
        AppLogcatManager.recordError("AiNeonGen", "HTTPS GET failed for $safeEndpointName", t)
      }
      HttpPostOutcome(
        errorReason = SecuritySanitizer.redactSecrets(reason),
        isTransientNetwork = transient,
      )
    } finally {
      runCatching { conn?.disconnect() }
    }
  }

  private fun executeHttpsPost(
    urlString: String,
    jsonBody: String,
    headers: Map<String, String>,
  ): HttpPostOutcome {
    var conn: HttpsURLConnection? = null
    val safeEndpointName = SecuritySanitizer.redactSecrets(urlString)
    return try {
      val verifiedConn =
        SecuritySanitizer.openVerifiedHttpsConnection(
          rawUrl = urlString,
          method = "POST",
          connectTimeoutMs = CONNECT_TIMEOUT_MS,
          readTimeoutMs = READ_TIMEOUT_MS,
        ) ?: return HttpPostOutcome(errorReason = "Blocked non-HTTPS URL")
      conn = verifiedConn
      val bytes = jsonBody.toByteArray(Charsets.UTF_8)
      verifiedConn.doOutput = true
      verifiedConn.setRequestProperty("Content-Type", "application/json")
      verifiedConn.setRequestProperty("Connection", "close")
      headers.forEach { (k, v) ->
        val safeKey = SecuritySanitizer.sanitizeSingleLineHeaderValue(k, 64)
        val safeVal = SecuritySanitizer.sanitizeSingleLineHeaderValue(v, 512)
        if (safeKey.isNotBlank() && safeVal.isNotBlank()) {
          verifiedConn.setRequestProperty(safeKey, safeVal)
        }
      }
      verifiedConn.setFixedLengthStreamingMode(bytes.size)
      verifiedConn.outputStream.use { it.write(bytes) }
      val code = verifiedConn.responseCode
      if (code !in 200..299) {
        val errBody =
          runCatching {
            verifiedConn.errorStream?.let { s ->
              BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText().take(200) }
            }
          }.getOrNull()
        val providerPrefix = if (safeEndpointName.contains("groq", ignoreCase = true)) "Groq" else "Gemini"
        val cleanErr = SecuritySanitizer.redactSecrets(errBody ?: "").replace(Regex("\\s+"), " ").take(90)
        val reason =
          if (cleanErr.isNotBlank()) "$providerPrefix HTTP $code: $cleanErr"
          else "$providerPrefix HTTP $code"
        val isTransient = code == 503 || code == 429 || code in 500..599
        if (code == 503) {
          // Handle temporary HTTP 503 service unavailability silently without surfacing an error
        } else if (isTransient) {
          AppLogcatManager.recordWarn("AiNeonGen", "HTTPS POST $safeEndpointName returned $reason")
        } else {
          AppLogcatManager.recordError("AiNeonGen", "HTTPS POST $safeEndpointName returned $reason")
        }
        return HttpPostOutcome(httpCode = code, errorReason = reason, isTransientNetwork = isTransient)
      }
      val body = BufferedReader(InputStreamReader(verifiedConn.inputStream, Charsets.UTF_8)).use { it.readText() }
      HttpPostOutcome(body = body, httpCode = code)
    } catch (t: Throwable) {
      val providerPrefix = if (safeEndpointName.contains("groq", ignoreCase = true)) "Groq" else "Gemini"
      val reason = "$providerPrefix ${t.javaClass.simpleName}: ${t.message ?: "network error"}"
      val transient = NetworkResiliencePolicy.isTransientNetworkException(t)
      if (transient) {
        AppLogcatManager.recordWarn("AiNeonGen", "HTTPS request offline/transient for $safeEndpointName", t)
      } else {
        AppLogcatManager.recordError("AiNeonGen", "HTTPS request failed for $safeEndpointName", t)
      }
      HttpPostOutcome(
        errorReason = SecuritySanitizer.redactSecrets(reason),
        isTransientNetwork = transient,
      )
    } finally {
      runCatching { conn?.disconnect() }
    }
  }

  fun parseNeonPetSpecJson(rawText: String, fallbackPrompt: String): NeonPetSpec? {
    val slice = extractJsonSlice(rawText) ?: return null
    val fallback = buildDeterministicSpec(fallbackPrompt)
    return runCatching {
      val obj = json.parseToJsonElement(slice).jsonObject
      val name = (obj["name"]?.jsonPrimitive?.content ?: fallback.name).trim().take(28).ifBlank { fallback.name }
      val rawArch = (obj["archetype"]?.jsonPrimitive?.content ?: fallback.archetype).trim().uppercase(Locale.US)
      val normalizedArch =
        when (rawArch) {
          "BOX", "BLOCK", "TESSERACT" -> NeonArchetype.CUBE.name
          "FROG", "TOAD", "AMPHIBIAN" -> NeonArchetype.FROG.name
          else -> rawArch
        }
      val parsedArch =
        runCatching { NeonArchetype.valueOf(normalizedArch).name }.getOrDefault(fallback.archetype)
      val lowerPrompt = fallbackPrompt.lowercase(Locale.US)
      val arch =
        if (parsedArch == NeonArchetype.CAT.name &&
          fallback.archetype in setOf(NeonArchetype.FROG.name, NeonArchetype.CUBE.name) &&
          !lowerPrompt.contains("cat")
        ) {
          fallback.archetype
        } else {
          parsedArch
        }
      val primaryHex = sanitizeHex(obj["primaryHex"]?.jsonPrimitive?.content, fallback.primaryHex)
      val accentHex = sanitizeHex(obj["accentHex"]?.jsonPrimitive?.content, fallback.accentHex)
      val glowHex = sanitizeHex(obj["glowHex"]?.jsonPrimitive?.content, primaryHex)
      val eyeStyle = (obj["eyeStyle"]?.jsonPrimitive?.content ?: fallback.eyeStyle).uppercase(Locale.US).take(24)
      val crownStyle = (obj["earOrCrownStyle"]?.jsonPrimitive?.content ?: fallback.earOrCrownStyle).take(24)
      val motionStyle = (obj["motionStyle"]?.jsonPrimitive?.content ?: fallback.motionStyle).uppercase(Locale.US).take(24)
      val chassisType = (obj["chassisType"]?.jsonPrimitive?.content ?: fallback.chassisType).uppercase(Locale.US).take(28)
      val reactorShape = (obj["reactorShape"]?.jsonPrimitive?.content ?: fallback.reactorShape).uppercase(Locale.US).take(24)

      val linesObj = obj["emotionLines"] as? JsonObject
      val parsedLines =
        PetAction.entries.associate { action ->
          val txt =
            (linesObj?.get(action.name) as? JsonPrimitive)?.content?.trim()?.take(60)
              ?: fallback.emotionLines[action.name]
              ?: "$name · ${action.name}"
          action.name to txt
        }

      NeonPetSpec(
        name = name,
        archetype = arch,
        primaryHex = primaryHex,
        accentHex = accentHex,
        glowHex = glowHex,
        eyeStyle = eyeStyle,
        earOrCrownStyle = crownStyle,
        motionStyle = motionStyle,
        emotionLines = parsedLines,
        chassisType = chassisType,
        reactorShape = reactorShape,
      )
    }.getOrNull()
  }

  private fun extractJsonSlice(raw: String): String? {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return raw.substring(start, end + 1)
  }

  private fun sanitizeHex(raw: String?, fallback: String): String {
    if (raw.isNullOrBlank()) return fallback
    val cleaned = raw.trim().let { if (it.startsWith("#")) it else "#$it" }
    return if (Regex("^#[0-9A-Fa-f]{6}$").matches(cleaned)) cleaned.uppercase(Locale.US) else fallback
  }

  const val PROVIDER_GEMINI = "GEMINI"
  const val PROVIDER_GROQ = "GROQ"
}
