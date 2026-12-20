// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.PetAction

enum class WidgetKind(
  val shortLabel: String,
  val displayLabel: String,
  val targetSizePx: Int,
  val isTransparent: Boolean,
  val defaultWidthDp: Int,
  val defaultHeightDp: Int,
) {
  HABITAT_3X2(
    shortLabel = "3x2",
    displayLabel = "3x2 Habitat",
    targetSizePx = WidgetPetRenderer.FRAME_SIZE_PX,
    isTransparent = false,
    defaultWidthDp = 180,
    defaultHeightDp = 110,
  ),
  TRANSPARENT_2X2(
    shortLabel = "2x2",
    displayLabel = "2x2 Transparent",
    targetSizePx = WidgetPetRenderer.TRANSPARENT_2X2_SIZE_PX,
    isTransparent = true,
    defaultWidthDp = 140,
    defaultHeightDp = 140,
  ),
  TRANSPARENT_3X3(
    shortLabel = "3x3",
    displayLabel = "3x3 Transparent",
    targetSizePx = WidgetPetRenderer.TRANSPARENT_3X3_SIZE_PX,
    isTransparent = true,
    defaultWidthDp = 220,
    defaultHeightDp = 220,
  ),
  TRANSPARENT_6X5(
    shortLabel = "6x5",
    displayLabel = "6x5 Transparent",
    targetSizePx = WidgetPetRenderer.TRANSPARENT_6X5_MAX_EDGE_PX,
    isTransparent = true,
    defaultWidthDp = 360,
    defaultHeightDp = 300,
  ),
  TRANSPARENT_6X6_AUTO(
    shortLabel = "Auto",
    displayLabel = "Auto 1x1–6x6",
    targetSizePx = WidgetPetRenderer.TRANSPARENT_6X6_AUTO_MAX_EDGE_PX,
    isTransparent = true,
    defaultWidthDp = 360,
    defaultHeightDp = 360,
  ),
}

@Serializable
data class WidgetInstanceState(
  val appWidgetId: Int,
  val kindName: String = WidgetKind.HABITAT_3X2.name,
  val petId: String? = null,
  val emotion: String = PetAction.IDLE.name,
  val reaction: String = PetReactionEffect.NONE.name,
  val lastReactionMs: Long = 0L,
  val tapCycleIndex: Int = 0,
  val statusNote: String? = null,
  val widthDp: Int = 0,
  val heightDp: Int = 0,
) {
  fun resolvedWidthDp(): Int = if (widthDp > 0) widthDp else kind.defaultWidthDp

  fun resolvedHeightDp(): Int = if (heightDp > 0) heightDp else kind.defaultHeightDp
  val kind: WidgetKind
    get() = runCatching { WidgetKind.valueOf(kindName) }.getOrDefault(WidgetKind.HABITAT_3X2)

  fun pillLabel(): String = "${kind.shortLabel} #$appWidgetId"

  fun parsedEmotion(fallback: PetAction): PetAction {
    return runCatching { PetAction.valueOf(emotion) }.getOrDefault(fallback)
  }

  fun activeReaction(nowMs: Long = System.currentTimeMillis()): PetReactionEffect {
    if (lastReactionMs <= 0L || nowMs - lastReactionMs > REACTION_SETTLE_MS) {
      return PetReactionEffect.NONE
    }
    return runCatching { PetReactionEffect.valueOf(reaction) }.getOrDefault(PetReactionEffect.NONE)
  }

  fun hasActiveEmotionOverride(nowMs: Long = System.currentTimeMillis()): Boolean {
    return lastReactionMs > 0L && nowMs - lastReactionMs <= EMOTION_HOLD_MS
  }

  companion object {
    const val REACTION_SETTLE_MS = 3_500L
    const val EMOTION_HOLD_MS = 20_000L
  }
}

data class WidgetTapPreset(
  val action: PetAction,
  val reaction: PetReactionEffect,
  val label: String,
)

/**
 * Powered by ALWAYS POSSIBLE — Independent persistent per-widget state store keyed by
 * [appWidgetId]. Each widget can own a different `petId`, independent tap emotion/reaction cycle,
 * and automatic cleanup when deleted from the home screen.
 */
class WidgetInstanceStore private constructor(context: Context) {

  private val appContext = context.applicationContext
  private val lock = Any()
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private val instanceMap = linkedMapOf<Int, WidgetInstanceState>()

  private val _instances = MutableStateFlow<List<WidgetInstanceState>>(emptyList())
  val instances: StateFlow<List<WidgetInstanceState>> = _instances.asStateFlow()

  private val _selectedTargetWidgetId = MutableStateFlow<Int?>(null)
  val selectedTargetWidgetId: StateFlow<Int?> = _selectedTargetWidgetId.asStateFlow()

  init {
    loadFromPrefs()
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

  fun selectTargetWidget(appWidgetId: Int?) {
    synchronized(lock) {
      val resolved =
        if (appWidgetId != null && instanceMap.containsKey(appWidgetId)) appWidgetId
        else null
      _selectedTargetWidgetId.value = resolved
    }
  }

  fun ensureInstance(appWidgetId: Int, kind: WidgetKind): WidgetInstanceState {
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
      return WidgetInstanceState(appWidgetId = appWidgetId, kindName = kind.name)
    }
    return synchronized(lock) {
      val existing = instanceMap[appWidgetId]
      val updated =
        if (existing == null) {
          WidgetInstanceState(appWidgetId = appWidgetId, kindName = kind.name)
        } else if (existing.kindName != kind.name) {
          existing.copy(kindName = kind.name)
        } else {
          return@synchronized existing
        }
      instanceMap[appWidgetId] = updated
      persistLocked()
      updated
    }
  }

  fun getInstanceState(appWidgetId: Int): WidgetInstanceState? {
    return synchronized(lock) { instanceMap[appWidgetId] }
  }

  fun assignPetToWidget(appWidgetId: Int, petId: String?) {
    synchronized(lock) {
      val existing = instanceMap[appWidgetId] ?: return
      instanceMap[appWidgetId] = existing.copy(petId = petId)
      persistLocked()
    }
  }

  fun updateDimensionsDp(
    appWidgetId: Int,
    kind: WidgetKind,
    widthDp: Int,
    heightDp: Int,
  ): WidgetInstanceState {
    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
      return WidgetInstanceState(
        appWidgetId = appWidgetId,
        kindName = kind.name,
        widthDp = widthDp,
        heightDp = heightDp,
      )
    }
    return synchronized(lock) {
      val existing = instanceMap[appWidgetId]
      val cleanW = widthDp.coerceAtLeast(32)
      val cleanH = heightDp.coerceAtLeast(32)
      if (existing != null &&
        existing.kindName == kind.name &&
        existing.widthDp == cleanW &&
        existing.heightDp == cleanH
      ) {
        return@synchronized existing
      }
      val updated =
        (existing ?: WidgetInstanceState(appWidgetId = appWidgetId, kindName = kind.name)).copy(
          kindName = kind.name,
          widthDp = cleanW,
          heightDp = cleanH,
        )
      instanceMap[appWidgetId] = updated
      persistLocked()
      updated
    }
  }

  fun clearAllIndividualPetOverrides() {
    synchronized(lock) {
      var changed = false
      instanceMap.keys.toList().forEach { id ->
        val current = instanceMap[id] ?: return@forEach
        if (current.petId != null) {
          instanceMap[id] = current.copy(petId = null)
          changed = true
        }
      }
      if (changed) {
        persistLocked()
      }
    }
  }

  fun advanceTransparentTap(appWidgetId: Int, kind: WidgetKind): WidgetInstanceState {
    return synchronized(lock) {
      val current = instanceMap[appWidgetId] ?: WidgetInstanceState(appWidgetId, kind.name)
      val slot = current.tapCycleIndex % TRANSPARENT_TAP_PRESETS.size
      val preset = TRANSPARENT_TAP_PRESETS[slot]
      val updated =
        current.copy(
          kindName = kind.name,
          emotion = preset.action.name,
          reaction = preset.reaction.name,
          lastReactionMs = System.currentTimeMillis(),
          tapCycleIndex = current.tapCycleIndex + 1,
          statusNote = preset.label,
        )
      instanceMap[appWidgetId] = updated
      persistLocked()
      updated
    }
  }

  fun recordLocalInteraction(
    appWidgetId: Int,
    kind: WidgetKind,
    emotion: PetAction,
    reaction: PetReactionEffect,
    statusNote: String? = null,
  ): WidgetInstanceState {
    return synchronized(lock) {
      val current = instanceMap[appWidgetId] ?: WidgetInstanceState(appWidgetId, kind.name)
      val updated =
        current.copy(
          kindName = kind.name,
          emotion = emotion.name,
          reaction = reaction.name,
          lastReactionMs = System.currentTimeMillis(),
          statusNote = statusNote ?: emotion.name,
        )
      instanceMap[appWidgetId] = updated
      persistLocked()
      updated
    }
  }

  fun clearWidgetReaction(appWidgetId: Int): WidgetInstanceState? {
    return synchronized(lock) {
      val current = instanceMap[appWidgetId] ?: return@synchronized null
      if (current.reaction == PetReactionEffect.NONE.name) return@synchronized current
      val updated = current.copy(reaction = PetReactionEffect.NONE.name)
      instanceMap[appWidgetId] = updated
      persistLocked()
      updated
    }
  }

  fun onDeleted(context: Context, appWidgetIds: IntArray) {
    if (appWidgetIds.isEmpty()) return
    val appCtx = context.applicationContext
    synchronized(lock) {
      var changed = false
      appWidgetIds.forEach { id ->
        if (instanceMap.remove(id) != null) {
          changed = true
        }
        if (_selectedTargetWidgetId.value == id) {
          _selectedTargetWidgetId.value = null
        }
        WidgetFrameUriHelper.deleteWidgetCache(appCtx, id)
      }
      if (changed) {
        persistLocked()
      }
    }
  }

  fun syncWithAppWidgetManager(context: Context, pruneMissingFromLauncher: Boolean = false) {
    val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return
    val habitatIds =
      runCatching { manager.getAppWidgetIds(ComponentName(context, PetWidgetProvider::class.java)) }
        .getOrDefault(IntArray(0))
    val transparent2x2Ids =
      runCatching { manager.getAppWidgetIds(ComponentName(context, TransparentPetWidgetProvider::class.java)) }
        .getOrDefault(IntArray(0))
    val transparent3x3Ids =
      runCatching { manager.getAppWidgetIds(ComponentName(context, TransparentPetLargeWidgetProvider::class.java)) }
        .getOrDefault(IntArray(0))
    val transparent6x5Ids =
      runCatching { manager.getAppWidgetIds(ComponentName(context, TransparentPet6x5WidgetProvider::class.java)) }
        .getOrDefault(IntArray(0))
    val transparentAutoIds =
      runCatching { manager.getAppWidgetIds(ComponentName(context, TransparentPetAutoResizeWidgetProvider::class.java)) }
        .getOrDefault(IntArray(0))

    val activeIds = LinkedHashSet<Int>()
    synchronized(lock) {
      var changed = false
      val providerGroups =
        listOf(
          habitatIds to WidgetKind.HABITAT_3X2,
          transparent2x2Ids to WidgetKind.TRANSPARENT_2X2,
          transparent3x3Ids to WidgetKind.TRANSPARENT_3X3,
          transparent6x5Ids to WidgetKind.TRANSPARENT_6X5,
          transparentAutoIds to WidgetKind.TRANSPARENT_6X6_AUTO,
        )
      providerGroups.forEach { (ids, kind) ->
        ids.forEach { id ->
          activeIds.add(id)
          val current = instanceMap[id]
          if (current?.kind != kind) {
            instanceMap[id] =
              (current ?: WidgetInstanceState(id)).copy(kindName = kind.name)
            changed = true
          }
        }
      }
      if (pruneMissingFromLauncher) {
        val toRemove = instanceMap.keys.filter { it !in activeIds }
        toRemove.forEach { id ->
          instanceMap.remove(id)
          if (_selectedTargetWidgetId.value == id) {
            _selectedTargetWidgetId.value = null
          }
          WidgetFrameUriHelper.deleteWidgetCache(context, id)
          changed = true
        }
      }
      if (changed) {
        persistLocked()
      }
    }
  }

  private fun loadFromPrefs() {
    synchronized(lock) {
      instanceMap.clear()
      val raw = prefs().getString(KEY_INSTANCES_JSON, null)
      if (!raw.isNullOrBlank()) {
        val decoded =
          runCatching { json.decodeFromString<List<WidgetInstanceState>>(raw) }
            .getOrDefault(emptyList())
        decoded.forEach { item ->
          if (item.appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            instanceMap[item.appWidgetId] = item
          }
        }
      }
      publishLocked()
    }
  }

  private fun persistLocked() {
    val list = instanceMap.values.sortedWith(compareBy({ it.kind.ordinal }, { it.appWidgetId }))
    runCatching {
      prefs().edit().putString(KEY_INSTANCES_JSON, json.encodeToString(list)).apply()
    }
    _instances.value = list
  }

  private fun publishLocked() {
    _instances.value = instanceMap.values.sortedWith(compareBy({ it.kind.ordinal }, { it.appWidgetId }))
  }

  companion object {
    private const val PREFS_NAME = "living_pet_widget_instances"
    private const val KEY_INSTANCES_JSON = "instances_v1"

    val TRANSPARENT_TAP_PRESETS =
      listOf(
        WidgetTapPreset(PetAction.HAPPY, PetReactionEffect.HEAD_PAT, "LOVE"),
        WidgetTapPreset(PetAction.PLAY, PetReactionEffect.BODY_POKE, "EXCITED"),
        WidgetTapPreset(PetAction.EAT, PetReactionEffect.FEED, "PLAYFUL"),
        WidgetTapPreset(PetAction.CURIOUS, PetReactionEffect.BODY_POKE, "SURPRISED"),
        WidgetTapPreset(PetAction.GLARE, PetReactionEffect.NONE, "ATTITUDE"),
        WidgetTapPreset(PetAction.HAPPY, PetReactionEffect.NONE, "HAPPY"),
      )

    @Volatile private var instance: WidgetInstanceStore? = null

    fun getInstance(context: Context): WidgetInstanceStore {
      return instance
        ?: synchronized(this) {
          instance ?: WidgetInstanceStore(context.applicationContext).also { instance = it }
        }
    }
  }
}
