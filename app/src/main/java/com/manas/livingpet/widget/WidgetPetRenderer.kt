// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import com.manas.livingpet.brain.AiNeonPetGenerator
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.brain.RiveInspectionInfo
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.NeonArchetype
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.WidgetFrameLimits
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.store.StoredPet

/**
 * Widget-only 6-frame bitmap renderer strictly capped at `144x144` `ARGB_8888` per frame
 * (~82 KB raw each, ~498 KB total) to remain safely under Android's 1 MB RemoteViews Binder IPC limit:
 * - Prebuilt multi-neon pets & AI-generated neon pets always render **6 frames**.
 * - Protected by startup crash-loop guard & automatic fallback to `builtin_cyber_cat`.
 */
object WidgetPetRenderer {

  const val FRAME_SIZE_PX = 144
  const val TRANSPARENT_2X2_SIZE_PX = 192
  const val TRANSPARENT_3X3_SIZE_PX = 256
  const val TRANSPARENT_6X5_MAX_EDGE_PX = 512
  const val TRANSPARENT_6X6_AUTO_MAX_EDGE_PX = 512
  const val MAX_HD_FRAME_SIZE_PX = 512

  private fun roundTo32(value: Float): Int = ((value / 32f).roundToInt() * 32)

  /**
   * Spec 1B Dynamic Bounding-Box Fill dimension bucketing (rounded to 32px steps):
   * - `<= 115dp` (1x1 / 1x2 / 2x1): longest edge 192px
   * - `116dp..215dp` (2x2 / 3x2): longest edge 256px
   * - `216dp..300dp` (3x3 / 4x4): longest edge 384px
   * - `> 300dp` (5x5 / 6x5 / 6x6): longest edge 512px
   */
  fun computeRenderTarget(widthDp: Int, heightDp: Int): Pair<Int, Int> {
    val safeW = widthDp.coerceAtLeast(32)
    val safeH = heightDp.coerceAtLeast(32)
    val maxDp = max(safeW, safeH)
    val minDp = min(safeW, safeH)
    val longestEdge =
      when {
        maxDp <= 115 -> 192
        maxDp <= 215 -> 256
        maxDp <= 300 -> 384
        else -> 512
      }
    val shorterEdge =
      if (maxDp == minDp) {
        longestEdge
      } else {
        max(96, roundTo32(longestEdge.toFloat() * minDp.toFloat() / maxDp.toFloat()))
          .coerceAtMost(longestEdge)
      }
    return if (safeW >= safeH) longestEdge to shorterEdge else shorterEdge to longestEdge
  }

  fun resolveTargetDimensions(
    kind: WidgetKind,
    widthDp: Int = 0,
    heightDp: Int = 0,
  ): Pair<Int, Int> {
    if (!kind.isTransparent) return FRAME_SIZE_PX to FRAME_SIZE_PX
    if (widthDp > 0 && heightDp > 0) {
      return computeRenderTarget(widthDp, heightDp)
    }
    return when (kind) {
      WidgetKind.TRANSPARENT_2X2 -> TRANSPARENT_2X2_SIZE_PX to TRANSPARENT_2X2_SIZE_PX
      WidgetKind.TRANSPARENT_3X3 -> TRANSPARENT_3X3_SIZE_PX to TRANSPARENT_3X3_SIZE_PX
      WidgetKind.TRANSPARENT_6X5 ->
        computeRenderTarget(kind.defaultWidthDp, kind.defaultHeightDp)
      WidgetKind.TRANSPARENT_6X6_AUTO ->
        computeRenderTarget(kind.defaultWidthDp, kind.defaultHeightDp)
      WidgetKind.HABITAT_3X2 -> FRAME_SIZE_PX to FRAME_SIZE_PX
    }
  }

  private const val CYAN = 0xFF00F0FF.toInt()
  private const val AMBER = 0xFFFFB800.toInt()
  private const val CRIMSON = 0xFFFF3355.toInt()
  private const val SOFT_BLUE = 0xFF6BA6FF.toInt()
  private const val HEART_PINK = 0xFFFF5C8A.toInt()
  private const val FOX_MAGENTA = 0xFFFF4D9D.toInt()
  private const val BOT_MINT = 0xFF00FFA3.toInt()
  private const val ORB_VIOLET = 0xFF9D7CFF.toInt()

  fun moodAccentColor(state: PetStateVector, reaction: PetReactionEffect = PetReactionEffect.NONE): Int {
    return when {
      reaction == PetReactionEffect.HEAD_PAT -> CYAN
      reaction == PetReactionEffect.FEED -> AMBER
      reaction == PetReactionEffect.BODY_POKE -> CYAN
      state.currentAction == PetAction.PANT || state.heatStress >= 0.60f -> CRIMSON
      state.currentAction == PetAction.GLARE -> AMBER
      state.currentAction == PetAction.CURIOUS -> AMBER
      state.currentAction == PetAction.SLEEP -> SOFT_BLUE
      else -> CYAN
    }
  }

  private fun baseNeonTintForPet(petId: String, moodAccent: Int): Int {
    if (moodAccent == CRIMSON || moodAccent == SOFT_BLUE || moodAccent == AMBER) {
      return moodAccent
    }
    return when (petId) {
      PetStoreManager.BUILT_IN_CYBER_FOX_ID -> FOX_MAGENTA
      PetStoreManager.BUILT_IN_PULSE_BOT_ID -> BOT_MINT
      PetStoreManager.BUILT_IN_CORE_ORB_ID -> ORB_VIOLET
      else -> moodAccent
    }
  }

  private val CLASSIC_4_IDS =
    setOf(
      PetStoreManager.BUILT_IN_PET_ID,
      PetStoreManager.BUILT_IN_CYBER_FOX_ID,
      PetStoreManager.BUILT_IN_PULSE_BOT_ID,
      PetStoreManager.BUILT_IN_CORE_ORB_ID,
    )

  private val storeThumbCache: LruCache<String, Bitmap> = LruCache(120)

  fun getCachedStoreThumbnail(
    petId: String,
    action: PetAction,
    transparentBackdrop: Boolean,
  ): Bitmap? {
    val key = "${petId}_${action.name}_${if (transparentBackdrop) 1 else 0}"
    val cached = synchronized(storeThumbCache) { storeThumbCache.get(key) }
    return cached?.takeIf { !it.isRecycled }
  }

  fun evictStoreThumbnail(petId: String) {
    synchronized(storeThumbCache) {
      storeThumbCache.snapshot().keys.filter { it.startsWith("${petId}_") }.forEach {
        storeThumbCache.remove(it)
      }
    }
  }

  fun getOrRenderStoreThumbnail(
    pet: StoredPet,
    state: PetStateVector,
    transparentBackdrop: Boolean,
  ): Bitmap? {
    val keyAction = if (pet.isBuiltIn) state.currentAction else PetAction.IDLE
    getCachedStoreThumbnail(pet.id, keyAction, transparentBackdrop)?.let { return it }
    val isHdShowcase =
      pet.neonSpec?.archetype in
        setOf(
          NeonArchetype.IRON_MAN_FULL_BODY.name,
          NeonArchetype.STARK_HOLOGRAM_3D.name,
          NeonArchetype.CUSTOM_PHOTO_SUIT.name,
        )
    val rendered =
      runCatching {
        when {
          pet.thumbPath != null && File(pet.thumbPath).exists() ->
            BitmapFactory.decodeFile(pet.thumbPath)
          pet.isBuiltIn && pet.neonSpec != null && isHdShowcase ->
            AiNeonPetGenerator.renderNeonSpecFrames(
              spec = pet.neonSpec,
              state = state,
              frameCount = 3,
              sizePx = 192,
              transparentBackdrop = true,
              transparentFullBleed = true,
              widthPx = 192,
              heightPx = 192,
            ).firstOrNull()
          pet.isBuiltIn ->
            renderSingleFrame(
              state = state,
              reaction = PetReactionEffect.NONE,
              frameIndex = 0,
              sizePx = FRAME_SIZE_PX,
              transparentBackdrop = transparentBackdrop,
              petId = pet.id,
            )
          pet.neonSpec != null ->
            AiNeonPetGenerator.renderNeonSpecFrames(
              spec = pet.neonSpec,
              state = state,
              frameCount = 3,
              sizePx = if (isHdShowcase) 192 else FRAME_SIZE_PX,
              transparentBackdrop = transparentBackdrop || isHdShowcase,
              transparentFullBleed = isHdShowcase,
              widthPx = if (isHdShowcase) 192 else FRAME_SIZE_PX,
              heightPx = if (isHdShowcase) 192 else FRAME_SIZE_PX,
            ).firstOrNull()
          else -> null
        }
      }.getOrNull()
    if (rendered != null && !rendered.isRecycled) {
      val key = "${pet.id}_${keyAction.name}_${if (transparentBackdrop) 1 else 0}"
      synchronized(storeThumbCache) {
        storeThumbCache.put(key, rendered)
      }
    }
    return rendered
  }

  fun renderFramesForContext(
    context: Context,
    state: PetStateVector,
    reaction: PetReactionEffect = PetReactionEffect.NONE,
    sizePx: Int = FRAME_SIZE_PX,
    transparentFullBleed: Boolean = false,
    overridePetId: String? = null,
    widthPx: Int = sizePx,
    heightPx: Int = sizePx,
  ): List<Bitmap> {
    val maxAllowedPx = if (transparentFullBleed) MAX_HD_FRAME_SIZE_PX else FRAME_SIZE_PX
    val lockedWidth = widthPx.coerceIn(96, maxAllowedPx)
    val lockedHeight = heightPx.coerceIn(96, maxAllowedPx)
    val lockedSize = min(lockedWidth, lockedHeight)
    val store = PetStoreManager.getInstance(context)
    val syncBus = GlobalPetStateBus.getInstance(context).state.value
    val liveBatPct = syncBus.batteryPct
    val liveTempC = syncBus.tempC
    val requestedPet =
      if (!overridePetId.isNullOrBlank()) {
        store.widgetPets.value.firstOrNull { it.id == overridePetId }
          ?: store.widgetActivePet.value
      } else {
        store.widgetActivePet.value
      }
    val widgetPet =
      if (requestedPet.isRivPet || (!requestedPet.isBuiltIn && requestedPet.neonSpec == null)) {
        store.fallbackWidgetToBuiltInCat("Unsupported Widget pet format reset to Neon Cyber Cat.")
      } else {
        requestedPet
      }
    val targetCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT

    store.markWidgetRenderStarted()
    return try {
      store.beginAttemptedWidgetPetLoad(widgetPet.id)

      if (!transparentFullBleed) {
        runCatching {
          PetCoordinator.getInstance(context).updateRiveInspection(
            RiveInspectionInfo(
              activePetId = widgetPet.id,
              activePetName = widgetPet.name,
              hasRiveResource = false,
              artboardName = if (!widgetPet.isBuiltIn && widgetPet.neonSpec != null) "AiNeon6F" else "NeonProcedural6F",
              stateMachineName = "HomeostasisState",
              animationName = "6FrameRollingMorph220ms",
              inputNames = listOf("energy", "heat", "mood", "tap", "poke", "eat"),
            ),
          )
        }
      }

      val frames: List<Bitmap> =
        when {
          transparentFullBleed -> {
            when {
              widgetPet.neonSpec != null &&
                widgetPet.neonSpec.archetype in
                  setOf(NeonArchetype.STARK_HOLOGRAM_3D.name, NeonArchetype.CUSTOM_PHOTO_SUIT.name) ->
                AiNeonPetGenerator.renderNeonSpecFrames(
                  spec = widgetPet.neonSpec,
                  state = state,
                  reaction = reaction,
                  frameCount = targetCount,
                  sizePx = lockedSize,
                  transparentBackdrop = true,
                  transparentFullBleed = true,
                  widthPx = lockedWidth,
                  heightPx = lockedHeight,
                  batPct = liveBatPct,
                  tempC = liveTempC,
                )
              widgetPet.isBuiltIn ->
                renderFrames(
                  state = state,
                  reaction = reaction,
                  sizePx = lockedSize,
                  petId = widgetPet.id,
                  frameCount = targetCount,
                  transparentFullBleed = true,
                  widthPx = lockedWidth,
                  heightPx = lockedHeight,
                )
              widgetPet.neonSpec != null ->
                AiNeonPetGenerator.renderNeonSpecFrames(
                  spec = widgetPet.neonSpec,
                  state = state,
                  reaction = reaction,
                  frameCount = targetCount,
                  sizePx = lockedSize,
                  transparentBackdrop = true,
                  transparentFullBleed = true,
                  widthPx = lockedWidth,
                  heightPx = lockedHeight,
                  batPct = liveBatPct,
                  tempC = liveTempC,
                )
              else ->
                renderFrames(
                  state = state,
                  reaction = reaction,
                  sizePx = lockedSize,
                  petId = widgetPet.id,
                  frameCount = targetCount,
                  transparentFullBleed = true,
                  widthPx = lockedWidth,
                  heightPx = lockedHeight,
                )
            }
          }
          reaction == PetReactionEffect.NONE -> {
            val cachedEmotion =
              runCatching {
                store.loadEmotionFrames(
                  petId = widgetPet.id,
                  emotion = state.currentAction,
                  expectedCount = targetCount,
                )
              }.getOrNull()
            if (cachedEmotion != null && cachedEmotion.size == targetCount) {
              cachedEmotion
            } else if (widgetPet.isBuiltIn) {
              renderFrames(
                state = state,
                reaction = reaction,
                sizePx = lockedSize,
                petId = widgetPet.id,
                frameCount = targetCount,
              )
            } else if (widgetPet.neonSpec != null) {
              val baseIdle =
                if (state.currentAction == PetAction.IDLE) {
                  runCatching { store.loadGeneratedBaseFrames(widgetPet.id) }.getOrNull()
                    ?.takeIf { it.size == targetCount }
                } else {
                  null
                }
              baseIdle
                ?: AiNeonPetGenerator.renderNeonSpecFrames(
                  spec = widgetPet.neonSpec,
                  state = state,
                  reaction = reaction,
                  frameCount = targetCount,
                  sizePx = lockedSize,
                )
            } else {
              renderFrames(
                state = state,
                reaction = reaction,
                sizePx = lockedSize,
                petId = widgetPet.id,
                frameCount = targetCount,
              )
            }
          }
          !widgetPet.isBuiltIn && widgetPet.neonSpec != null -> {
            AiNeonPetGenerator.renderNeonSpecFrames(
              spec = widgetPet.neonSpec,
              state = state,
              reaction = reaction,
              frameCount = targetCount,
              sizePx = lockedSize,
            )
          }
          else -> {
            renderFrames(
              state = state,
              reaction = reaction,
              sizePx = lockedSize,
              petId = widgetPet.id,
              frameCount = targetCount,
            )
          }
        }

      if (frames.size == targetCount) {
        store.markWidgetPetLoadSuccess(widgetPet.id)
        val quietDim = store.isQuietHoursActiveNow()
        val auraBoost = syncBus.habitAuraBoost
        applyHabitAuraAndQuietDimming(
          frames = frames,
          habitAuraBoost = auraBoost,
          quietHoursDim = quietDim,
        )
      } else {
        throw IllegalStateException("Expected $targetCount widget frames, got ${frames.size}")
      }
    } catch (err: Throwable) {
      AppLogcatManager.recordError("WidgetRenderer", "Widget render failed for ${widgetPet.id}; falling back to Cyber Cat", err)
      store.fallbackWidgetToBuiltInCat("Recovered from render error on ${widgetPet.name}.")
      renderFrames(
        state = state,
        reaction = reaction,
        sizePx = lockedSize,
        petId = PetStoreManager.BUILT_IN_PET_ID,
        frameCount = targetCount,
        transparentFullBleed = transparentFullBleed,
      )
    } finally {
      store.markWidgetRenderFinished()
    }
  }

  internal fun applyQuietHoursDimming(
    bitmap: Bitmap,
    brightnessScale: Float = 0.58f,
    saturationScale: Float = 0.65f,
  ): Bitmap {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return bitmap
    val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val satMatrix = ColorMatrix().apply { setSaturation(saturationScale.coerceIn(0f, 1f)) }
    val scale = brightnessScale.coerceIn(0.25f, 1f)
    val lumMatrix =
      ColorMatrix(
        floatArrayOf(
          scale, 0f, 0f, 0f, 0f,
          0f, scale, 0f, 0f, 0f,
          0f, 0f, scale, 0f, 0f,
          0f, 0f, 0f, 0.90f, 0f,
        ),
      )
    satMatrix.postConcat(lumMatrix)
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(satMatrix)
      }
    canvas.drawBitmap(bitmap, 0f, 0f, paint)
    return out
  }

  internal fun applyHabitAuraAndQuietDimming(
    frames: List<Bitmap>,
    habitAuraBoost: Float,
    quietHoursDim: Boolean,
  ): List<Bitmap> {
    if (habitAuraBoost < 0.25f && !quietHoursDim) return frames
    return frames.map { src ->
      if (src.isRecycled) return@map src
      var working = src
      if (habitAuraBoost >= 0.25f) {
        val mutable = src.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(mutable)
        val alpha = (42 + (habitAuraBoost * 75f)).toInt().coerceIn(36, 125)
        val strokeW = max(1.5f, min(src.width, src.height) * 0.018f)
        val ringPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = Color.argb(alpha, 0, 240, 255)
          }
        val inset = strokeW * 2.5f
        c.drawCircle(
          src.width / 2f,
          src.height / 2f,
          (min(src.width, src.height) / 2f) - inset,
          ringPaint,
        )
        working = mutable
      }
      if (quietHoursDim) {
        val dimmed = applyQuietHoursDimming(working)
        if (working !== src) working.recycle()
        dimmed
      } else {
        working
      }
    }
  }

  /**
   * Multi-neon procedural renderer: strictly 144x144 raw pixels ARGB_8888, 6 frames.
   */
  fun renderFrames(
    state: PetStateVector,
    reaction: PetReactionEffect = PetReactionEffect.NONE,
    sizePx: Int = FRAME_SIZE_PX,
    petId: String = PetStoreManager.BUILT_IN_PET_ID,
    frameCount: Int = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
    transparentFullBleed: Boolean = false,
    widthPx: Int = sizePx,
    heightPx: Int = sizePx,
  ): List<Bitmap> {
    val maxAllowedPx = if (transparentFullBleed) MAX_HD_FRAME_SIZE_PX else FRAME_SIZE_PX
    val lockedWidth = widthPx.coerceIn(96, maxAllowedPx)
    val lockedHeight = heightPx.coerceIn(96, maxAllowedPx)
    val lockedSize = min(lockedWidth, lockedHeight)
    val clampedCount = frameCount.coerceIn(3, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)
    return (0 until clampedCount).map { idx ->
      renderSingleFrame(
        state = state,
        reaction = reaction,
        frameIndex = idx,
        sizePx = lockedSize,
        transparentBackdrop = transparentFullBleed,
        petId = petId,
        totalFrames = clampedCount,
        transparentFullBleed = transparentFullBleed,
        widthPx = lockedWidth,
        heightPx = lockedHeight,
      )
    }
  }

  fun renderSingleFrame(
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIndex: Int,
    sizePx: Int = FRAME_SIZE_PX,
    transparentBackdrop: Boolean = false,
    petId: String = PetStoreManager.BUILT_IN_PET_ID,
    totalFrames: Int = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
    transparentFullBleed: Boolean = false,
    widthPx: Int = sizePx,
    heightPx: Int = sizePx,
  ): Bitmap {
    val maxAllowedPx = if (transparentFullBleed) MAX_HD_FRAME_SIZE_PX else FRAME_SIZE_PX
    val safeW = widthPx.coerceIn(96, maxAllowedPx)
    val safeH = heightPx.coerceIn(96, maxAllowedPx)
    val px = min(safeW, safeH)
    val count = totalFrames.coerceAtLeast(3)
    val normalizedIdx = ((frameIndex % count) + count) % count

    if (petId !in CLASSIC_4_IDS) {
      PetStoreManager.builtInSpecForId(petId)?.let { spec ->
        return NeonArchetypeArtist.renderSingleSpecFrame(
          spec = spec,
          state = state,
          reaction = reaction,
          frameIndex = normalizedIdx,
          totalFrames = count,
          px = px,
          transparentBackdrop = transparentBackdrop,
          transparentFullBleed = transparentFullBleed,
          widthPx = safeW,
          heightPx = safeH,
        )
      }
    }

    val phase = (normalizedIdx.toFloat() / count.toFloat()) * (2f * PI.toFloat())

    val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
    val rawCanvas = Canvas(bitmap)

    val wave = sin(phase)
    val breathScale = 1.00f + 0.045f * wave
    val bobOffsetY =
      if (transparentFullBleed) -px * 0.012f * cos(phase)
      else -px * 0.025f * cos(phase)
    val cx = safeW / 2f
    val cy = safeH / 2f + bobOffsetY
    val r =
      if (transparentFullBleed) px * 0.42f * breathScale
      else px * 0.31f * breathScale

    val moodAccent = moodAccentColor(state, reaction)
    val accent = baseNeonTintForPet(petId, moodAccent)

    if (transparentFullBleed) {
      drawBoundingBoxAmbientField(
        rawCanvas = rawCanvas,
        widthPx = safeW,
        heightPx = safeH,
        cx = cx,
        cy = safeH / 2f,
        primary = accent,
        accent = moodAccent,
        intensity = state.intensity,
        frameIdx = normalizedIdx,
        totalFrames = count,
        wave = wave,
      )
    } else {
      val auraAlpha = ((0.22f + state.intensity * 0.22f + 0.06f * (wave + 1f) * 0.5f) * 255)
        .toInt()
        .coerceIn(32, 155)
      val auraColor = Color.argb(auraAlpha, Color.red(accent), Color.green(accent), Color.blue(accent))
      val auraPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          shader =
            RadialGradient(
              cx,
              safeH / 2f,
              px * 0.47f,
              intArrayOf(auraColor, Color.TRANSPARENT),
              floatArrayOf(0.15f, 1f),
              Shader.TileMode.CLAMP,
            )
        }
      rawCanvas.drawCircle(cx, safeH / 2f, px * 0.47f, auraPaint)

      if (!transparentBackdrop) {
        val ringPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = px * 0.014f
            color = Color.argb(if (normalizedIdx % 2 == 0) 110 else 72, 255, 255, 255)
          }
        rawCanvas.drawCircle(cx, safeH / 2f, px * 0.39f, ringPaint)
      }
    }
    val canvas =
      ContrastCanvas(
        delegate = rawCanvas,
        universalContrast = transparentFullBleed,
        scaleFactor = px.toFloat() / FRAME_SIZE_PX.toFloat(),
      )

    val isBlinkFrame = normalizedIdx == (count - 1) && reaction == PetReactionEffect.NONE &&
      state.currentAction in setOf(PetAction.IDLE, PetAction.CURIOUS, PetAction.HAPPY)

    when (petId) {
      PetStoreManager.BUILT_IN_CYBER_FOX_ID ->
        drawCyberFox(canvas, px, cx, cy, r, accent, state, reaction, normalizedIdx, wave, isBlinkFrame)
      PetStoreManager.BUILT_IN_PULSE_BOT_ID ->
        drawPulseBot(canvas, px, cx, cy, r, accent, state, reaction, normalizedIdx, count, isBlinkFrame)
      PetStoreManager.BUILT_IN_CORE_ORB_ID ->
        drawAmoledCoreOrb(canvas, px, cx, cy, r, accent, state, reaction, normalizedIdx, count, isBlinkFrame)
      else ->
        drawCyberCat(canvas, px, cx, cy, r, accent, state, reaction, normalizedIdx, wave, isBlinkFrame)
    }

    if (state.heatStress > 0.5f) {
      drawSweatDrops(canvas, cx, cy, r, normalizedIdx % 3)
    }

    when (reaction) {
      PetReactionEffect.HEAD_PAT -> drawFloatingHearts(canvas, cx, cy, r, normalizedIdx % 3)
      PetReactionEffect.FEED -> drawChompParticles(canvas, cx, cy, r, normalizedIdx % 3)
      PetReactionEffect.BODY_POKE -> drawPokeSparks(canvas, cx, cy, r, normalizedIdx % 3)
      PetReactionEffect.NONE -> Unit
    }

    return bitmap
  }

  private fun drawCyberCat(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    wave: Float,
    isBlinkFrame: Boolean,
  ) {
    val earShift =
      when {
        reaction == PetReactionEffect.BODY_POKE && frameIdx % 2 == 1 -> -r * 0.14f
        state.currentAction == PetAction.CURIOUS -> -r * 0.10f
        else -> r * 0.04f * wave
      }
    val headPath =
      Path().apply {
        moveTo(cx - r * 0.72f, cy - r * 0.14f)
        lineTo(cx - r * 0.86f, cy - r * 1.02f + earShift)
        lineTo(cx - r * 0.24f, cy - r * 0.62f)
        quadTo(cx, cy - r * 0.74f, cx + r * 0.24f, cy - r * 0.62f)
        lineTo(cx + r * 0.86f, cy - r * 1.02f - earShift * 0.5f)
        lineTo(cx + r * 0.72f, cy - r * 0.14f)
        cubicTo(cx + r * 0.88f, cy + r * 0.48f, cx + r * 0.42f, cy + r * 0.82f, cx, cy + r * 0.84f)
        cubicTo(cx - r * 0.42f, cy + r * 0.82f, cx - r * 0.88f, cy + r * 0.48f, cx - r * 0.72f, cy - r * 0.14f)
        close()
      }

    drawObsidianShell(canvas, headPath, px, accent)

    val facetPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.011f
        color = Color.argb(145, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
    canvas.drawLine(cx - r * 0.68f, cy - r * 0.34f, cx - r * 0.74f, cy - r * 0.80f + earShift, facetPaint)
    canvas.drawLine(cx + r * 0.68f, cy - r * 0.34f, cx + r * 0.74f, cy - r * 0.80f, facetPaint)

    drawReactiveEyes(canvas, px, cx, cy, r, accent, state, reaction, frameIdx, isBlinkFrame)
    drawReactiveMouth(canvas, px, cx, cy, r, accent, state, reaction, frameIdx)
  }

  private fun drawCyberFox(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    wave: Float,
    isBlinkFrame: Boolean,
  ) {
    val leftEarFlick = if (frameIdx == 1 || frameIdx == 2) -r * 0.10f else r * 0.03f * wave
    val rightEarFlick = if (frameIdx == 4) -r * 0.10f else -r * 0.03f * wave

    val foxHead =
      Path().apply {
        moveTo(cx - r * 0.76f, cy - r * 0.10f)
        lineTo(cx - r * 0.96f, cy - r * 1.15f + leftEarFlick)
        lineTo(cx - r * 0.22f, cy - r * 0.60f)
        quadTo(cx, cy - r * 0.68f, cx + r * 0.22f, cy - r * 0.60f)
        lineTo(cx + r * 0.96f, cy - r * 1.15f + rightEarFlick)
        lineTo(cx + r * 0.76f, cy - r * 0.10f)
        lineTo(cx + r * 0.92f, cy + r * 0.24f)
        lineTo(cx, cy + r * 0.88f)
        lineTo(cx - r * 0.92f, cy + r * 0.24f)
        close()
      }

    drawObsidianShell(canvas, foxHead, px, accent)

    // Fox whisker chevrons + forehead kitsune diamond
    val trimPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.015f
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(185, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
    canvas.drawLine(cx - r * 0.84f, cy + r * 0.14f, cx - r * 0.48f, cy + r * 0.22f, trimPaint)
    canvas.drawLine(cx - r * 0.78f, cy + r * 0.30f, cx - r * 0.44f, cy + r * 0.34f, trimPaint)
    canvas.drawLine(cx + r * 0.84f, cy + r * 0.14f, cx + r * 0.48f, cy + r * 0.22f, trimPaint)
    canvas.drawLine(cx + r * 0.78f, cy + r * 0.30f, cx + r * 0.44f, cy + r * 0.34f, trimPaint)

    val crest =
      Path().apply {
        moveTo(cx, cy - r * 0.54f)
        lineTo(cx + r * 0.12f, cy - r * 0.38f)
        lineTo(cx, cy - r * 0.22f)
        lineTo(cx - r * 0.12f, cy - r * 0.38f)
        close()
      }
    canvas.drawPath(crest, trimPaint)

    drawReactiveEyes(canvas, px, cx, cy, r, accent, state, reaction, frameIdx, isBlinkFrame)
    drawReactiveMouth(canvas, px, cx, cy, r, accent, state, reaction, frameIdx)
  }

  private fun drawPulseBot(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    totalFrames: Int,
    isBlinkFrame: Boolean,
  ) {
    // Antenna + pulsing beacon node
    val antennaTipY = cy - r * 1.12f
    val stemPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.022f
        strokeCap = Paint.Cap.ROUND
        color = accent
      }
    canvas.drawLine(cx, cy - r * 0.72f, cx, antennaTipY, stemPaint)
    val beaconAlpha = if (frameIdx % 2 == 0) 255 else 130
    val beaconPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(beaconAlpha, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
    canvas.drawCircle(cx, antennaTipY, r * 0.12f, beaconPaint)

    // Rounded-chassis helmet
    val botBody =
      Path().apply {
        addRoundRect(
          RectF(cx - r * 0.86f, cy - r * 0.70f, cx + r * 0.86f, cy + r * 0.74f),
          r * 0.34f,
          r * 0.34f,
          Path.Direction.CW,
        )
      }
    drawObsidianShell(canvas, botBody, px, accent)

    // Side ear thruster pods
    val podPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(200, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
    canvas.drawRoundRect(
      RectF(cx - r * 1.02f, cy - r * 0.25f, cx - r * 0.86f, cy + r * 0.25f),
      r * 0.08f,
      r * 0.08f,
      podPaint,
    )
    canvas.drawRoundRect(
      RectF(cx + r * 0.86f, cy - r * 0.25f, cx + r * 1.02f, cy + r * 0.25f),
      r * 0.08f,
      r * 0.08f,
      podPaint,
    )

    // Visor screen frame + animated scanline
    val visorRect = RectF(cx - r * 0.64f, cy - r * 0.36f, cx + r * 0.64f, cy + r * 0.28f)
    val visorFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xFF020408.toInt() }
    val visorStroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.012f
        color = Color.argb(145, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
    canvas.drawRoundRect(visorRect, r * 0.18f, r * 0.18f, visorFill)
    canvas.drawRoundRect(visorRect, r * 0.18f, r * 0.18f, visorStroke)

    val scanY = visorRect.top + visorRect.height() * ((frameIdx + 0.5f) / totalFrames.toFloat())
    val scanPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.01f
        color = Color.argb(85, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
    canvas.drawLine(visorRect.left + r * 0.08f, scanY, visorRect.right - r * 0.08f, scanY, scanPaint)

    drawReactiveEyes(canvas, px, cx, cy - r * 0.02f, r, accent, state, reaction, frameIdx, isBlinkFrame)
    drawReactiveMouth(canvas, px, cx, cy + r * 0.12f, r, accent, state, reaction, frameIdx)
  }

  private fun drawAmoledCoreOrb(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    totalFrames: Int,
    isBlinkFrame: Boolean,
  ) {
    // Rotating outer orbital ring + satellite spark across 6 frames (60° per frame)
    val rotDeg = (frameIdx.toFloat() / totalFrames.toFloat()) * 360f
    canvas.save()
    canvas.rotate(rotDeg, cx, cy)
    val orbitPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.016f
        color = Color.argb(185, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
    canvas.drawOval(RectF(cx - r * 1.12f, cy - r * 0.44f, cx + r * 1.12f, cy + r * 0.44f), orbitPaint)
    val satPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = accent }
    canvas.drawCircle(cx + r * 1.12f, cy, r * 0.10f, satPaint)
    canvas.restore()

    // Counter-rotating secondary ring
    canvas.save()
    canvas.rotate(-rotDeg * 0.5f + 55f, cx, cy)
    val orbit2Paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.011f
        color = Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent))
      }
    canvas.drawOval(RectF(cx - r * 1.02f, cy - r * 0.34f, cx + r * 1.02f, cy + r * 0.34f), orbit2Paint)
    canvas.restore()

    val corePath = Path().apply { addCircle(cx, cy, r * 0.68f, Path.Direction.CW) }
    drawObsidianShell(canvas, corePath, px, accent)

    drawReactiveEyes(canvas, px, cx, cy, r * 0.88f, accent, state, reaction, frameIdx, isBlinkFrame)
    drawReactiveMouth(canvas, px, cx, cy, r * 0.86f, accent, state, reaction, frameIdx)
  }

  private fun drawObsidianShell(canvas: ContrastCanvas, path: Path, px: Int, accent: Int) {
    val fillPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xF205080D.toInt()
      }
    canvas.drawPath(path, fillPaint)

    val strokePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.024f
        strokeJoin = Paint.Join.ROUND
        color = accent
      }
    canvas.drawPath(path, strokePaint)
  }

  private fun drawReactiveEyes(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
    isBlinkFrame: Boolean,
  ) {
    val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = accent }
    val detailStroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.022f
        strokeCap = Paint.Cap.ROUND
        color = accent
      }
    val eyeY = cy - r * 0.04f
    val eyeDx = r * 0.34f

    when {
      reaction == PetReactionEffect.HEAD_PAT ||
        state.currentAction == PetAction.HAPPY ||
        (state.currentAction == PetAction.EAT && frameIdx % 2 == 0) -> {
        drawHappyArcEye(canvas, cx - eyeDx, eyeY, r, detailStroke)
        drawHappyArcEye(canvas, cx + eyeDx, eyeY, r, detailStroke)
      }
      state.currentAction == PetAction.SLEEP || isBlinkFrame -> {
        drawClosedArcEye(canvas, cx - eyeDx, eyeY, r, detailStroke)
        drawClosedArcEye(canvas, cx + eyeDx, eyeY, r, detailStroke)
      }
      state.currentAction == PetAction.GLARE -> {
        canvas.drawLine(cx - eyeDx - r * 0.16f, eyeY - r * 0.15f, cx - eyeDx + r * 0.14f, eyeY - r * 0.04f, detailStroke)
        canvas.drawLine(cx + eyeDx + r * 0.16f, eyeY - r * 0.15f, cx + eyeDx - r * 0.14f, eyeY - r * 0.04f, detailStroke)
        canvas.drawCircle(cx - eyeDx, eyeY + r * 0.05f, r * 0.10f, eyePaint)
        canvas.drawCircle(cx + eyeDx, eyeY + r * 0.05f, r * 0.10f, eyePaint)
      }
      reaction == PetReactionEffect.BODY_POKE -> {
        val radius = if (frameIdx % 2 == 1) r * 0.15f else r * 0.12f
        canvas.drawCircle(cx - eyeDx, eyeY, radius, eyePaint)
        canvas.drawCircle(cx + eyeDx, eyeY, radius, eyePaint)
      }
      state.currentAction == PetAction.CURIOUS -> {
        val leftR = if (frameIdx % 2 == 1) r * 0.15f else r * 0.13f
        val rightR = if (frameIdx % 2 == 1) r * 0.10f else r * 0.12f
        canvas.drawCircle(cx - eyeDx, eyeY, leftR, eyePaint)
        canvas.drawCircle(cx + eyeDx, eyeY, rightR, eyePaint)
      }
      else -> {
        canvas.drawOval(RectF(cx - eyeDx - r * 0.11f, eyeY - r * 0.13f, cx - eyeDx + r * 0.11f, eyeY + r * 0.13f), eyePaint)
        canvas.drawOval(RectF(cx + eyeDx - r * 0.11f, eyeY - r * 0.13f, cx + eyeDx + r * 0.11f, eyeY + r * 0.13f), eyePaint)
      }
    }
  }

  private fun drawReactiveMouth(
    canvas: ContrastCanvas,
    px: Int,
    cx: Float,
    cy: Float,
    r: Float,
    accent: Int,
    state: PetStateVector,
    reaction: PetReactionEffect,
    frameIdx: Int,
  ) {
    val detailStroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = px * 0.022f
        strokeCap = Paint.Cap.ROUND
        color = accent
      }

    if (state.currentAction == PetAction.PANT) {
      val pantOpen = if (frameIdx % 2 == 0) r * 0.20f else r * 0.14f
      val mouthRect = RectF(cx - r * 0.13f, cy + r * 0.22f, cx + r * 0.13f, cy + r * 0.22f + pantOpen)
      canvas.drawArc(mouthRect, 0f, 180f, false, detailStroke)
    } else if (reaction == PetReactionEffect.FEED) {
      val chompR = if (frameIdx % 2 == 1) r * 0.15f else r * 0.09f
      canvas.drawCircle(cx, cy + r * 0.34f, chompR, detailStroke)
    } else {
      val mouthY = cy + r * 0.32f
      canvas.drawLine(cx - r * 0.10f, mouthY, cx, mouthY + r * 0.07f, detailStroke)
      canvas.drawLine(cx, mouthY + r * 0.07f, cx + r * 0.10f, mouthY, detailStroke)
    }
  }

  private fun drawHappyArcEye(canvas: ContrastCanvas, x: Float, y: Float, r: Float, paint: Paint) {
    val rect = RectF(x - r * 0.14f, y - r * 0.10f, x + r * 0.14f, y + r * 0.12f)
    canvas.drawArc(rect, 195f, 150f, false, paint)
  }

  private fun drawClosedArcEye(canvas: ContrastCanvas, x: Float, y: Float, r: Float, paint: Paint) {
    val rect = RectF(x - r * 0.14f, y - r * 0.05f, x + r * 0.14f, y + r * 0.13f)
    canvas.drawArc(rect, 15f, 150f, false, paint)
  }

  private fun drawSweatDrops(canvas: ContrastCanvas, cx: Float, cy: Float, r: Float, frameIndex: Int) {
    val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = CRIMSON }
    val dy = frameIndex * r * 0.10f
    val dropX = cx + r * 0.72f
    val dropY = cy - r * 0.42f + dy
    val drop =
      Path().apply {
        moveTo(dropX, dropY - r * 0.10f)
        lineTo(dropX + r * 0.08f, dropY + r * 0.06f)
        arcTo(RectF(dropX - r * 0.08f, dropY, dropX + r * 0.08f, dropY + r * 0.14f), 0f, 180f, false)
        close()
      }
    canvas.drawPath(drop, dropPaint)
  }

  private fun drawFloatingHearts(canvas: ContrastCanvas, cx: Float, cy: Float, r: Float, frameIndex: Int) {
    val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = HEART_PINK }
    val rise = frameIndex * r * 0.12f
    drawMiniHeart(canvas, cx - r * 0.68f, cy - r * 0.78f - rise, r * 0.16f, heartPaint)
    drawMiniHeart(canvas, cx + r * 0.62f, cy - r * 0.66f - rise * 0.8f, r * 0.13f, heartPaint)
  }

  private fun drawMiniHeart(canvas: ContrastCanvas, hx: Float, hy: Float, s: Float, paint: Paint) {
    val path =
      Path().apply {
        moveTo(hx, hy + s * 0.6f)
        cubicTo(hx - s, hy, hx - s * 0.8f, hy - s * 0.8f, hx, hy - s * 0.25f)
        cubicTo(hx + s * 0.8f, hy - s * 0.8f, hx + s, hy, hx, hy + s * 0.6f)
        close()
      }
    canvas.drawPath(path, paint)
  }

  private fun drawChompParticles(canvas: ContrastCanvas, cx: Float, cy: Float, r: Float, frameIndex: Int) {
    val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = AMBER }
    val spread = (frameIndex + 1) * r * 0.14f
    canvas.drawCircle(cx - r * 0.45f - spread * 0.4f, cy + r * 0.28f - spread * 0.2f, r * 0.07f, sparkPaint)
    canvas.drawCircle(cx + r * 0.45f + spread * 0.4f, cy + r * 0.28f - spread * 0.3f, r * 0.06f, sparkPaint)
    canvas.drawCircle(cx, cy + r * 0.58f + spread * 0.25f, r * 0.055f, sparkPaint)
  }

  private fun drawPokeSparks(canvas: ContrastCanvas, cx: Float, cy: Float, r: Float, frameIndex: Int) {
    val sparkPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = r * 0.06f
        strokeCap = Paint.Cap.ROUND
        color = CYAN
      }
    val offset = r * (0.88f + frameIndex * 0.08f)
    canvas.drawLine(cx - offset, cy - r * 0.1f, cx - offset - r * 0.16f, cy - r * 0.22f, sparkPaint)
    canvas.drawLine(cx + offset, cy - r * 0.1f, cx + offset + r * 0.16f, cy - r * 0.22f, sparkPaint)
  }

  /**
   * Spec 1B Dynamic Bounding-Box Fill: expands ambient dark drop-shadow, repulsor/glow fields,
   * and elliptical neon energy arcs organically across rectangular `widthPx x heightPx` canvases
   * while leaving corner pixels strictly transparent (`alpha == 0`).
   */
  internal fun drawBoundingBoxAmbientField(
    rawCanvas: Canvas,
    widthPx: Int,
    heightPx: Int,
    cx: Float,
    cy: Float,
    primary: Int,
    accent: Int,
    intensity: Float,
    frameIdx: Int,
    totalFrames: Int,
    wave: Float,
  ) {
    val isRectangular = widthPx != heightPx
    val minEdge = min(widthPx, heightPx).toFloat()
    val scale = minEdge / FRAME_SIZE_PX.toFloat()
    val rx = widthPx * 0.44f
    val ry = heightPx * 0.44f

    // 1. Soft elliptical dark ambient drop-shadow for universal wallpaper contrast
    rawCanvas.save()
    rawCanvas.translate(cx, cy)
    rawCanvas.scale(rx / 100f, ry / 100f)
    val shadowPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            0f,
            0f,
            100f,
            intArrayOf(0x8804060A.toInt(), 0x4204060A, Color.TRANSPARENT),
            floatArrayOf(0.45f, 0.78f, 0.96f),
            Shader.TileMode.CLAMP,
          )
      }
    rawCanvas.drawCircle(0f, 0f, 100f, shadowPaint)

    // 2. Elliptical ambient neon repulsor/glow field filling rectangular extents
    val glowAlpha = ((0.18f + intensity * 0.16f + 0.05f * (wave + 1f) * 0.5f) * 255)
      .toInt()
      .coerceIn(28, 128)
    val glowEdgeAlpha = (glowAlpha * 0.35f).toInt().coerceIn(10, 48)
    val glowColor = Color.argb(glowAlpha, Color.red(primary), Color.green(primary), Color.blue(primary))
    val glowEdgeColor = Color.argb(glowEdgeAlpha, Color.red(accent), Color.green(accent), Color.blue(accent))
    val auraPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          RadialGradient(
            0f,
            0f,
            100f,
            intArrayOf(glowColor, glowEdgeColor, Color.TRANSPARENT),
            floatArrayOf(0.28f, 0.70f, 0.94f),
            Shader.TileMode.CLAMP,
          )
      }
    rawCanvas.drawCircle(0f, 0f, 100f, auraPaint)
    rawCanvas.restore()

    // 3. Organic bounding-box energy arcs & orbital sparks for rectangular or large HD frames
    if (isRectangular || minEdge >= 256f) {
      val orbitRect = RectF(cx - widthPx * 0.43f, cy - heightPx * 0.41f, cx + widthPx * 0.43f, cy + heightPx * 0.41f)
      val arcAlpha = if (isRectangular) 128 else 72
      val shadowArcPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = 3.2f * scale
          strokeCap = Paint.Cap.ROUND
          color = Color.argb(120, 5, 8, 13)
        }
      val neonArcPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          style = Paint.Style.STROKE
          strokeWidth = 1.4f * scale
          strokeCap = Paint.Cap.ROUND
          color = Color.argb(arcAlpha, Color.red(primary), Color.green(primary), Color.blue(primary))
        }
      val startA = (frameIdx.toFloat() / totalFrames.toFloat()) * 60f - 28f
      rawCanvas.drawArc(orbitRect, startA, 56f, false, shadowArcPaint)
      rawCanvas.drawArc(orbitRect, startA, 56f, false, neonArcPaint)
      rawCanvas.drawArc(orbitRect, startA + 180f, 56f, false, shadowArcPaint)
      rawCanvas.drawArc(orbitRect, startA + 180f, 56f, false, neonArcPaint)

      if (isRectangular) {
        val sparkPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(190, Color.red(accent), Color.green(accent), Color.blue(accent))
          }
        val rad = Math.toRadians((startA + 28f).toDouble())
        val sx1 = cx + (widthPx * 0.43f) * cos(rad).toFloat()
        val sy1 = cy + (heightPx * 0.41f) * sin(rad).toFloat()
        val sx2 = cx - (widthPx * 0.43f) * cos(rad).toFloat()
        val sy2 = cy - (heightPx * 0.41f) * sin(rad).toFloat()
        rawCanvas.drawCircle(sx1, sy1, 2.2f * scale, sparkPaint)
        rawCanvas.drawCircle(sx2, sy2, 2.2f * scale, sparkPaint)
      }
    }
  }
}
