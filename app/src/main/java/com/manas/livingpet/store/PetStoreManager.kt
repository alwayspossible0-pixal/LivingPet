/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Data & Storage / Pet Store & Emotion Frame Bank
 */
package com.manas.livingpet.store

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.manas.livingpet.brain.AiNeonPetGenerator
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.NeonArchetype
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.PetTarget
import com.manas.livingpet.core.PhotoFxMode
import com.manas.livingpet.core.PreviewViewMode
import com.manas.livingpet.core.WidgetFrameLimits
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.KeystoreSecretBox
import com.manas.livingpet.security.SecuritySanitizer
import com.manas.livingpet.widget.WidgetSyncHelper
import com.manas.livingpet.widget.WidgetPetRenderer

@Serializable
data class StoredPet(
  val id: String,
  val name: String,
  val filePath: String? = null,
  val thumbPath: String? = null,
  val isBuiltIn: Boolean = false,
  val addedAtMs: Long = 0L,
  val targets: Set<String> = emptySet(),
  val widgetFrameCount: Int = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
  val neonSpec: NeonPetSpec? = null,
  val bankFrameCount: Int = widgetFrameCount,
) {
  val isRivPet: Boolean
    get() = !isBuiltIn && neonSpec == null && filePath != null

  fun belongsTo(target: PetTarget): Boolean {
    if (target == PetTarget.WIDGET && isRivPet) return false
    if (targets.isEmpty()) return true
    return target.name in targets
  }
}

data class ImportResult(
  val importedCount: Int,
  val rejectedCount: Int,
  val importedNames: List<String>,
  val rejectedReasons: List<String>,
  val statusMessage: String,
)

@Serializable
data class PetStoreBackupPayload(
  val version: Int = 1,
  val exportedAtMs: Long = System.currentTimeMillis(),
  val previewViewMode: String = PreviewViewMode.WIDGET.name,
  val widgetActivePetId: String = PetStoreManager.BUILT_IN_PET_ID,
  val floatedActivePetId: String = PetStoreManager.BUILT_IN_PET_ID,
  val alwaysFloatEnabled: Boolean = true,
  val homeOnlyMode: Boolean = false,
  val autoStartOnBoot: Boolean = true,
  val autoGenerateMissingEmotions: Boolean = false,
  val favoritePetIds: List<String> = emptyList(),
  val otaChannel: String = "STABLE_ONLY",
)

data class BackupRestoreSummary(
  val widgetPetId: String,
  val floatedPetId: String,
  val restoredFavoritesCount: Int,
  val otaChannel: String,
  val exportedAtMs: Long,
)

@Serializable
data class ShareableThemeBundle(
  val format: String = "livingpet_theme_bundle_v1",
  val exportedAtMs: Long = System.currentTimeMillis(),
  val activeWidgetThemeId: String = PetStoreManager.BUILT_IN_PET_ID,
  val activeFloatedThemeId: String = PetStoreManager.BUILT_IN_PET_ID,
  val favoriteThemeIds: List<String> = emptyList(),
  val hapticFeedbackEnabled: Boolean = true,
  val quietHoursEnabled: Boolean = false,
  val quietHoursStartHour: Int = 22,
  val quietHoursEndHour: Int = 7,
  val customThemes: List<StoredPet> = emptyList(),
)

data class ShareableThemeImportResult(
  val activeWidgetThemeId: String,
  val activeFloatedThemeId: String,
  val favoriteCount: Int,
  val restoredCustomCount: Int,
  val quietHoursEnabled: Boolean,
  val quietHoursSchedule: String,
)

class PetStoreManager private constructor(context: Context) {

  internal val appContext = context.applicationContext
  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
  }

  private val bankScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val petStoreDir: File = File(appContext.noBackupFilesDir, "pet_store").apply { mkdirs() }
  val frameBankDir: File = File(petStoreDir, "frame_bank").apply { mkdirs() }
  val emotionsDir: File = File(petStoreDir, "emotions").apply { mkdirs() }
  private val indexFile: File = File(petStoreDir, INDEX_FILE_NAME)

  private val _previewViewMode = MutableStateFlow(PreviewViewMode.WIDGET)
  val previewViewMode: StateFlow<PreviewViewMode> = _previewViewMode.asStateFlow()

  private val _pets = MutableStateFlow<List<StoredPet>>(listOf(BUILT_IN_CYBER_CAT))
  val pets: StateFlow<List<StoredPet>> = _pets.asStateFlow()

  private val _widgetPets = MutableStateFlow<List<StoredPet>>(listOf(BUILT_IN_CYBER_CAT))
  val widgetPets: StateFlow<List<StoredPet>> = _widgetPets.asStateFlow()

  private val _floatedPets = MutableStateFlow<List<StoredPet>>(listOf(BUILT_IN_CYBER_CAT))
  val floatedPets: StateFlow<List<StoredPet>> = _floatedPets.asStateFlow()

  private val _widgetActivePet = MutableStateFlow(BUILT_IN_CYBER_CAT)
  val widgetActivePet: StateFlow<StoredPet> = _widgetActivePet.asStateFlow()

  private val _floatedActivePet = MutableStateFlow(BUILT_IN_CYBER_CAT)
  val floatedActivePet: StateFlow<StoredPet> = _floatedActivePet.asStateFlow()

  val activePet: StateFlow<StoredPet>
    get() = widgetActivePet

  private val _alwaysFloatEnabled = MutableStateFlow(true)
  val alwaysFloatEnabled: StateFlow<Boolean> = _alwaysFloatEnabled.asStateFlow()

  private val _homeOnlyMode = MutableStateFlow(false)
  val homeOnlyMode: StateFlow<Boolean> = _homeOnlyMode.asStateFlow()

  private val _autoStartOnBoot = MutableStateFlow(true)
  val autoStartOnBoot: StateFlow<Boolean> = _autoStartOnBoot.asStateFlow()

  private val _geminiApiKey = MutableStateFlow("")
  val geminiApiKey: StateFlow<String> = _geminiApiKey.asStateFlow()

  private val _groqApiKey = MutableStateFlow("")
  val groqApiKey: StateFlow<String> = _groqApiKey.asStateFlow()

  val aiApiKey: StateFlow<String>
    get() = geminiApiKey

  private val _autoGenerateMissingEmotions = MutableStateFlow(false)
  val autoGenerateMissingEmotions: StateFlow<Boolean> = _autoGenerateMissingEmotions.asStateFlow()

  private val _startupRecoveryMessage = MutableStateFlow<String?>(null)
  val startupRecoveryMessage: StateFlow<String?> = _startupRecoveryMessage.asStateFlow()

  private val _hasCompletedOnboarding = MutableStateFlow(false)
  val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

  private val _favoritePetIds = MutableStateFlow<Set<String>>(emptySet())
  val favoritePetIds: StateFlow<Set<String>> = _favoritePetIds.asStateFlow()

  private val _hasQuickBackup = MutableStateFlow(false)
  val hasQuickBackup: StateFlow<Boolean> = _hasQuickBackup.asStateFlow()

  private val _hapticFeedbackEnabled = MutableStateFlow(true)
  val hapticFeedbackEnabled: StateFlow<Boolean> = _hapticFeedbackEnabled.asStateFlow()

  private val _quietHoursEnabled = MutableStateFlow(false)
  val quietHoursEnabled: StateFlow<Boolean> = _quietHoursEnabled.asStateFlow()

  private val _quietHoursStartHour = MutableStateFlow(DEFAULT_QUIET_START_HOUR)
  val quietHoursStartHour: StateFlow<Int> = _quietHoursStartHour.asStateFlow()

  private val _quietHoursEndHour = MutableStateFlow(DEFAULT_QUIET_END_HOUR)
  val quietHoursEndHour: StateFlow<Int> = _quietHoursEndHour.asStateFlow()

  private val activeWidgetRenderCount = java.util.concurrent.atomic.AtomicInteger(0)

  init {
    reloadFromDisk()
    bankScope.launch {
      runCatching { ensureBuiltInBankOnDemand(_widgetActivePet.value.id) }
    }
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

  private fun deviceProtectedPrefs(): SharedPreferences? {
    return runCatching {
      appContext
        .createDeviceProtectedStorageContext()
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrNull()
  }

  @Synchronized
  fun reloadFromDisk() {
    runCatching {
      if (!petStoreDir.exists()) petStoreDir.mkdirs()
      if (!frameBankDir.exists()) frameBankDir.mkdirs()
      if (!emotionsDir.exists()) emotionsDir.mkdirs()

      val p = prefs()
      val savedModeName = p.getString(KEY_PREVIEW_VIEW_MODE, PreviewViewMode.WIDGET.name)
      _previewViewMode.value =
        runCatching { PreviewViewMode.valueOf(savedModeName ?: PreviewViewMode.WIDGET.name) }
          .getOrDefault(PreviewViewMode.WIDGET)

      val dp = deviceProtectedPrefs()
      _alwaysFloatEnabled.value =
        p.getBoolean(KEY_ALWAYS_FLOAT, dp?.getBoolean(KEY_ALWAYS_FLOAT, true) ?: true)
      _homeOnlyMode.value = p.getBoolean(KEY_HOME_ONLY_MODE, false)
      _autoStartOnBoot.value =
        p.getBoolean(KEY_AUTO_START_ON_BOOT, dp?.getBoolean(KEY_AUTO_START_ON_BOOT, true) ?: true)
      var loadedGemini = KeystoreSecretBox.decrypt(appContext, p.getString(KEY_GEMINI_API_KEY_ENC, null))
      var loadedGroq = KeystoreSecretBox.decrypt(appContext, p.getString(KEY_GROQ_API_KEY_ENC, null))

      // Migrate any legacy combined key into the dedicated Gemini or Groq slot and scrub plaintext
      val legacyCombined = SecuritySanitizer.sanitizeSingleLineHeaderValue(
        p.getString(KEY_ONLINE_AI_KEY, "") ?: "",
        256,
      )
      if (legacyCombined.isNotBlank()) {
        if (legacyCombined.startsWith("gsk_") && loadedGroq.isBlank()) {
          loadedGroq = legacyCombined
          p.edit().putString(KEY_GROQ_API_KEY_ENC, KeystoreSecretBox.encrypt(appContext, legacyCombined)).apply()
        } else if (!legacyCombined.startsWith("gsk_") && loadedGemini.isBlank()) {
          loadedGemini = legacyCombined
          p.edit().putString(KEY_GEMINI_API_KEY_ENC, KeystoreSecretBox.encrypt(appContext, legacyCombined)).apply()
        }
        p.edit().remove(KEY_ONLINE_AI_KEY).apply()
      }

      _geminiApiKey.value = loadedGemini
      _groqApiKey.value = loadedGroq
      _autoGenerateMissingEmotions.value = p.getBoolean(KEY_AUTO_GENERATE_EMOTIONS, false)
      _hasCompletedOnboarding.value = p.getBoolean(KEY_ONBOARDING_COMPLETED, false)
      _favoritePetIds.value =
        p.getStringSet(KEY_FAVORITE_PET_IDS, emptySet())
          ?.filter { SecuritySanitizer.isSafeIdentifier(it) }
          ?.toSet()
          ?: emptySet()
      _hasQuickBackup.value = quickBackupFile().let { it.exists() && it.length() > 0L }
      _hapticFeedbackEnabled.value = p.getBoolean(KEY_HAPTIC_FEEDBACK_ENABLED, true)
      _quietHoursEnabled.value = p.getBoolean(KEY_QUIET_HOURS_ENABLED, false)
      _quietHoursStartHour.value = p.getInt(KEY_QUIET_HOURS_START_HOUR, DEFAULT_QUIET_START_HOUR).coerceIn(0, 23)
      _quietHoursEndHour.value = p.getInt(KEY_QUIET_HOURS_END_HOUR, DEFAULT_QUIET_END_HOUR).coerceIn(0, 23)

      // Startup crash-loop guard: if a previous load crashed before clearing KEY_LAST_ATTEMPTED_PET_ID,
      // automatically recover to builtin_cyber_cat so the app and widget never lock in a crash loop.
      val crashedPetId =
        if (activeWidgetRenderCount.get() == 0) {
          p.getString(KEY_LAST_ATTEMPTED_PET_ID, null)?.takeIf { it.isNotBlank() }
        } else {
          null
        }
      if (crashedPetId != null) {
        p.edit()
          .remove(KEY_LAST_ATTEMPTED_PET_ID)
          .putString(KEY_WIDGET_ACTIVE_PET_ID, BUILT_IN_PET_ID)
          .commit()
        if (crashedPetId != BUILT_IN_PET_ID) {
          val msg = "Crash guard: fell back to Neon Cyber Cat after failed load of $crashedPetId."
          AppLogcatManager.recordError("PetStore", msg)
          _startupRecoveryMessage.value = msg
        }
      }

      val loadedCustom =
        if (indexFile.exists()) {
          runCatching {
            json.decodeFromString<List<StoredPet>>(indexFile.readText())
              .mapNotNull { pet ->
                if (pet.isBuiltIn || !SecuritySanitizer.isSafeIdentifier(pet.id)) {
                  return@mapNotNull null
                }
                if (pet.isRivPet) {
                  val pathInsideStore =
                    SecuritySanitizer.validateNonEmptyPath(pet.filePath)?.let { fp ->
                      runCatching {
                        val f = File(fp).canonicalFile
                        f.exists() && f.isFile && SecuritySanitizer.isFileInsideDirectory(petStoreDir, f)
                      }.getOrDefault(false)
                    } ?: false
                  if (!pathInsideStore) return@mapNotNull null
                  val floatedTargets = pet.targets.filter { it == PetTarget.FLOATED.name }.toSet()
                  if (floatedTargets.isEmpty()) return@mapNotNull null
                  val normalized =
                    pet.copy(
                      targets = floatedTargets,
                      widgetFrameCount = FLOATED_RIV_PREVIEW_FRAMES,
                    )
                  normalized.copy(bankFrameCount = computeBankFrameCount(normalized))
                } else if (pet.neonSpec != null &&
                  pet.neonSpec.archetype == NeonArchetype.CUSTOM_PHOTO_SUIT.name
                ) {
                  val suitsDir = CustomSuitPhotoImporter.customSuitsDir(appContext)
                  val suitPath = SecuritySanitizer.validateNonEmptyPath(pet.neonSpec.customPhotoPath ?: pet.filePath)
                  val suitExists =
                    suitPath?.let { sp ->
                      runCatching {
                        val f = File(sp).canonicalFile
                        f.exists() && f.isFile && SecuritySanitizer.isFileInsideDirectory(suitsDir, f)
                      }.getOrDefault(false)
                    } ?: false
                  if (!suitExists) return@mapNotNull null
                  val targets =
                    if (pet.targets.isEmpty()) setOf(PetTarget.WIDGET.name, PetTarget.FLOATED.name)
                    else pet.targets
                  pet.copy(
                    targets = targets,
                    widgetFrameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
                    bankFrameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
                  )
                } else if (pet.neonSpec != null &&
                  (hasGeneratedBaseFrames(pet.id) ||
                    hasEmotionFrames(pet.id, PetAction.IDLE, WidgetFrameLimits.BUILT_IN_FRAME_COUNT))
                ) {
                  val normalized = pet.copy(widgetFrameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT)
                  normalized.copy(bankFrameCount = computeBankFrameCount(normalized))
                } else {
                  null
                }
              }
          }.getOrDefault(emptyList())
        } else {
          emptyList()
        }

      val existingBankDirs = frameBankDir.list()?.toHashSet().orEmpty()
      val builtInsWithBankCount =
        BUILT_IN_NEON_PETS.map { pet ->
          if (pet.id in existingBankDirs) {
            pet.copy(bankFrameCount = computeBankFrameCount(pet))
          } else {
            pet.copy(bankFrameCount = pet.widgetFrameCount.coerceAtLeast(1))
          }
        }

      val merged = builtInsWithBankCount + loadedCustom
      publishPetListsLocked(merged)

      val savedWidgetId =
        if (crashedPetId != null) BUILT_IN_PET_ID
        else p.getString(KEY_WIDGET_ACTIVE_PET_ID, BUILT_IN_PET_ID) ?: BUILT_IN_PET_ID
      val resolvedWidget =
        merged.firstOrNull {
          it.id == savedWidgetId && !it.isRivPet && it.belongsTo(PetTarget.WIDGET)
        }
          ?: merged.firstOrNull { it.id == BUILT_IN_PET_ID }
          ?: BUILT_IN_CYBER_CAT
      if (resolvedWidget.id != savedWidgetId) {
        p.edit().putString(KEY_WIDGET_ACTIVE_PET_ID, resolvedWidget.id).apply()
      }
      _widgetActivePet.value = resolvedWidget

      val savedFloatedId = p.getString(KEY_FLOATED_ACTIVE_PET_ID, BUILT_IN_PET_ID) ?: BUILT_IN_PET_ID
      val resolvedFloated =
        merged.firstOrNull { it.id == savedFloatedId && it.belongsTo(PetTarget.FLOATED) }
          ?: merged.firstOrNull { it.id == BUILT_IN_PET_ID }
          ?: BUILT_IN_CYBER_CAT
      if (resolvedFloated.id != savedFloatedId) {
        p.edit().putString(KEY_FLOATED_ACTIVE_PET_ID, resolvedFloated.id).apply()
      }
      _floatedActivePet.value = resolvedFloated
    }.onFailure { err ->
      AppLogcatManager.recordError("PetStore", "reloadFromDisk failed; falling back to built-in Neon pets", err)
      publishPetListsLocked(BUILT_IN_NEON_PETS)
      _widgetActivePet.value = BUILT_IN_CYBER_CAT
      _floatedActivePet.value = BUILT_IN_CYBER_CAT
    }
  }

  internal fun markWidgetRenderStarted() {
    activeWidgetRenderCount.incrementAndGet()
  }

  internal fun markWidgetRenderFinished() {
    activeWidgetRenderCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
  }

  fun beginAttemptedWidgetPetLoad(petId: String) {
    runCatching {
      prefs().edit().putString(KEY_LAST_ATTEMPTED_PET_ID, petId).commit()
    }
  }

  fun markWidgetPetLoadSuccess(petId: String) {
    runCatching {
      val p = prefs()
      if (p.contains(KEY_LAST_ATTEMPTED_PET_ID)) {
        p.edit().remove(KEY_LAST_ATTEMPTED_PET_ID).commit()
      }
    }
  }

  fun getLastAttemptedWidgetPetId(): String? {
    if (activeWidgetRenderCount.get() > 0) return null
    return runCatching {
      prefs().getString(KEY_LAST_ATTEMPTED_PET_ID, null)?.takeIf { it.isNotBlank() }
    }.getOrNull()
  }

  @Synchronized
  fun fallbackWidgetToBuiltInCat(reason: String? = null): StoredPet {
    runCatching {
      prefs()
        .edit()
        .putString(KEY_WIDGET_ACTIVE_PET_ID, BUILT_IN_PET_ID)
        .remove(KEY_LAST_ATTEMPTED_PET_ID)
        .commit()
    }
    val cat = _pets.value.firstOrNull { it.id == BUILT_IN_PET_ID } ?: BUILT_IN_CYBER_CAT
    _widgetActivePet.value = cat
    if (!reason.isNullOrBlank()) {
      AppLogcatManager.recordError("PetStore", "Widget fallback -> ${cat.id}: $reason")
      _startupRecoveryMessage.value = reason
    }
    return cat
  }

  fun clearStartupRecoveryMessage() {
    _startupRecoveryMessage.value = null
  }

  private fun publishPetListsLocked(merged: List<StoredPet>) {
    _pets.value = merged
    _widgetPets.value = merged.filter { it.belongsTo(PetTarget.WIDGET) }
    _floatedPets.value = merged.filter { it.belongsTo(PetTarget.FLOATED) }
    val curWidget = _widgetActivePet.value
    merged.firstOrNull { it.id == curWidget.id }?.let { _widgetActivePet.value = it }
    val curFloated = _floatedActivePet.value
    merged.firstOrNull { it.id == curFloated.id }?.let { _floatedActivePet.value = it }
  }

  @Synchronized
  fun refreshBankCounts(petId: String? = null) {
    val updated =
      _pets.value.map { pet ->
        if (petId == null || pet.id == petId) {
          pet.copy(bankFrameCount = computeBankFrameCount(pet))
        } else {
          pet
        }
      }
    publishPetListsLocked(updated)
  }

  fun computeBankFrameCount(pet: StoredPet): Int {
    val bankDir = petFrameBankDir(pet.id)
    var bankCount = 0
    if (bankDir.exists() && bankDir.isDirectory) {
      bankDir.listFiles()?.forEach { sub ->
        if (sub.isDirectory) {
          bankCount +=
            sub.listFiles { f ->
              f.isFile && f.name.endsWith(".png", ignoreCase = true) && f.length() > 0L
            }?.size ?: 0
        } else if (sub.isFile && sub.name.endsWith(".png", ignoreCase = true) && sub.length() > 0L) {
          bankCount += 1
        }
      }
    }
    if (bankCount > 0) return bankCount

    val legacyTopCount =
      petStoreDir.listFiles { f ->
        f.isFile &&
          f.name.startsWith("frames_${pet.id}_") &&
          f.name.endsWith(".png", ignoreCase = true) &&
          f.length() > 0L
      }?.size ?: 0
    val aiSubCount =
      aiBaseFrameDir(pet.id)
        .takeIf { it.exists() && it.isDirectory }
        ?.listFiles { f ->
          f.isFile && f.name.endsWith(".png", ignoreCase = true) && f.length() > 0L
        }?.size ?: 0
    val diskFallback = maxOf(legacyTopCount, aiSubCount)
    if (diskFallback > 0) return diskFallback

    return pet.widgetFrameCount.coerceAtLeast(1)
  }

  fun setPreviewViewMode(mode: PreviewViewMode) {
    _previewViewMode.value = mode
    prefs().edit().putString(KEY_PREVIEW_VIEW_MODE, mode.name).apply()
  }

  fun setAlwaysFloatEnabled(enabled: Boolean) {
    _alwaysFloatEnabled.value = enabled
    prefs().edit().putBoolean(KEY_ALWAYS_FLOAT, enabled).apply()
    deviceProtectedPrefs()?.edit()?.putBoolean(KEY_ALWAYS_FLOAT, enabled)?.apply()
  }

  fun setHomeOnlyMode(enabled: Boolean) {
    _homeOnlyMode.value = enabled
    prefs().edit().putBoolean(KEY_HOME_ONLY_MODE, enabled).apply()
  }

  fun setAutoStartOnBoot(enabled: Boolean) {
    _autoStartOnBoot.value = enabled
    prefs().edit().putBoolean(KEY_AUTO_START_ON_BOOT, enabled).apply()
    deviceProtectedPrefs()?.edit()?.putBoolean(KEY_AUTO_START_ON_BOOT, enabled)?.apply()
  }

  fun toggleFavoritePet(petId: String): Boolean {
    if (!SecuritySanitizer.isSafeIdentifier(petId)) return false
    val current = _favoritePetIds.value
    val next = if (petId in current) current - petId else current + petId
    _favoritePetIds.value = next
    prefs().edit().putStringSet(KEY_FAVORITE_PET_IDS, next).apply()
    return petId in next
  }

  fun isFavoritePet(petId: String): Boolean = petId in _favoritePetIds.value

  fun hasPromptedRuntimePermissions(): Boolean {
    return runCatching { prefs().getBoolean(KEY_RUNTIME_PERMS_PROMPTED, false) }.getOrDefault(false)
  }

  fun markRuntimePermissionsPrompted() {
    runCatching { prefs().edit().putBoolean(KEY_RUNTIME_PERMS_PROMPTED, true).apply() }
  }

  private fun quickBackupFile(): File = File(appContext.filesDir, QUICK_BACKUP_FILE_NAME)

  fun exportBackupJson(otaChannelName: String? = null): String {
    val resolvedChannel =
      otaChannelName
        ?: runCatching { prefs().getString(KEY_UPDATE_CHANNEL_PREF, "STABLE_ONLY") }.getOrNull()
        ?: "STABLE_ONLY"
    val payload =
      PetStoreBackupPayload(
        version = 1,
        exportedAtMs = System.currentTimeMillis(),
        previewViewMode = _previewViewMode.value.name,
        widgetActivePetId = _widgetActivePet.value.id,
        floatedActivePetId = _floatedActivePet.value.id,
        alwaysFloatEnabled = _alwaysFloatEnabled.value,
        homeOnlyMode = _homeOnlyMode.value,
        autoStartOnBoot = _autoStartOnBoot.value,
        autoGenerateMissingEmotions = _autoGenerateMissingEmotions.value,
        favoritePetIds = _favoritePetIds.value.sorted(),
        otaChannel = resolvedChannel,
      )
    return json.encodeToString(payload)
  }

  fun saveQuickBackupSnapshot(otaChannelName: String? = null): Boolean {
    return runCatching {
      val payloadJson = exportBackupJson(otaChannelName)
      quickBackupFile().writeText(payloadJson, Charsets.UTF_8)
      _hasQuickBackup.value = true
      true
    }.getOrDefault(false)
  }

  fun importBackupJson(rawJson: String): Result<BackupRestoreSummary> {
    return runCatching {
      val payload = json.decodeFromString<PetStoreBackupPayload>(rawJson.trim())
      val mode =
        runCatching { PreviewViewMode.valueOf(payload.previewViewMode) }
          .getOrDefault(PreviewViewMode.WIDGET)
      setPreviewViewMode(mode)
      setAlwaysFloatEnabled(payload.alwaysFloatEnabled)
      setHomeOnlyMode(payload.homeOnlyMode)
      setAutoStartOnBoot(payload.autoStartOnBoot)
      setAutoGenerateMissingEmotions(payload.autoGenerateMissingEmotions)

      val cleanFavs =
        payload.favoritePetIds
          .filter { SecuritySanitizer.isSafeIdentifier(it) }
          .take(256)
          .toSet()
      _favoritePetIds.value = cleanFavs
      prefs().edit().putStringSet(KEY_FAVORITE_PET_IDS, cleanFavs).apply()

      if (SecuritySanitizer.isSafeIdentifier(payload.widgetActivePetId)) {
        selectWidgetPet(payload.widgetActivePetId)
      }
      if (SecuritySanitizer.isSafeIdentifier(payload.floatedActivePetId)) {
        selectFloatedPet(payload.floatedActivePetId)
      }
      val safeChannel =
        if (payload.otaChannel == "INCLUDE_PRERELEASES") "INCLUDE_PRERELEASES" else "STABLE_ONLY"
      prefs().edit().putString(KEY_UPDATE_CHANNEL_PREF, safeChannel).apply()

      BackupRestoreSummary(
        widgetPetId = _widgetActivePet.value.id,
        floatedPetId = _floatedActivePet.value.id,
        restoredFavoritesCount = cleanFavs.size,
        otaChannel = safeChannel,
        exportedAtMs = payload.exportedAtMs,
      )
    }
  }

  fun restoreQuickBackupSnapshot(): Result<BackupRestoreSummary> {
    val file = quickBackupFile()
    if (!file.exists() || file.length() <= 0L) {
      return Result.failure(IllegalStateException("No local backup snapshot found yet."))
    }
    return importBackupJson(file.readText(Charsets.UTF_8))
  }

  fun setHapticFeedbackEnabled(enabled: Boolean) {
    _hapticFeedbackEnabled.value = enabled
    prefs().edit().putBoolean(KEY_HAPTIC_FEEDBACK_ENABLED, enabled).apply()
  }

  fun setQuietHoursEnabled(enabled: Boolean) {
    _quietHoursEnabled.value = enabled
    prefs().edit().putBoolean(KEY_QUIET_HOURS_ENABLED, enabled).apply()
    runCatching { WidgetSyncHelper.syncEntireEcosystem(appContext, forceMorph = true) }
  }

  fun setQuietHoursSchedule(startHour: Int, endHour: Int) {
    val cleanStart = ((startHour % 24) + 24) % 24
    val cleanEnd = ((endHour % 24) + 24) % 24
    _quietHoursStartHour.value = cleanStart
    _quietHoursEndHour.value = cleanEnd
    prefs()
      .edit()
      .putInt(KEY_QUIET_HOURS_START_HOUR, cleanStart)
      .putInt(KEY_QUIET_HOURS_END_HOUR, cleanEnd)
      .apply()
    if (_quietHoursEnabled.value) {
      runCatching { WidgetSyncHelper.syncEntireEcosystem(appContext, forceMorph = true) }
    }
  }

  fun isQuietHoursActiveNow(nowMs: Long = System.currentTimeMillis()): Boolean {
    if (!_quietHoursEnabled.value) return false
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
    val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
    return isHourInQuietWindow(
      hour = hour,
      enabled = _quietHoursEnabled.value,
      startHour = _quietHoursStartHour.value,
      endHour = _quietHoursEndHour.value,
    )
  }

  fun exportShareableThemesJson(): String {
    // Strictly exclude API keys, secrets, and local filesystem paths.
    val shareableCustomThemes =
      _pets.value
        .filter { !it.isBuiltIn && !it.isRivPet && it.neonSpec != null && it.neonSpec.archetype != NeonArchetype.CUSTOM_PHOTO_SUIT.name }
        .map { pet ->
          pet.copy(
            filePath = null,
            thumbPath = null,
            neonSpec = pet.neonSpec?.copy(customPhotoPath = null),
          )
        }
    val bundle =
      ShareableThemeBundle(
        exportedAtMs = System.currentTimeMillis(),
        activeWidgetThemeId = _widgetActivePet.value.id,
        activeFloatedThemeId = _floatedActivePet.value.id,
        favoriteThemeIds = _favoritePetIds.value.sorted(),
        hapticFeedbackEnabled = _hapticFeedbackEnabled.value,
        quietHoursEnabled = _quietHoursEnabled.value,
        quietHoursStartHour = _quietHoursStartHour.value,
        quietHoursEndHour = _quietHoursEndHour.value,
        customThemes = shareableCustomThemes,
      )
    return json.encodeToString(bundle)
  }

  fun importShareableThemesJson(rawJson: String): Result<ShareableThemeImportResult> {
    return runCatching {
      val trimmed = rawJson.trim()
      if (trimmed.isBlank()) {
        throw IllegalArgumentException("Theme JSON is empty.")
      }
      val bundle = json.decodeFromString<ShareableThemeBundle>(trimmed)
      val restoredCustom =
        bundle.customThemes
          .filter { pet ->
            !pet.isBuiltIn &&
              SecuritySanitizer.isSafeIdentifier(pet.id) &&
              pet.neonSpec != null &&
              pet.neonSpec.archetype != NeonArchetype.CUSTOM_PHOTO_SUIT.name
          }
          .take(24)
          .map { pet ->
            val sanitizedName = SecuritySanitizer.sanitizeSingleLineHeaderValue(pet.name, 48).ifBlank { "Shared Theme" }
            val safeSpec = pet.neonSpec!!.copy(
              name = sanitizedName,
              customPhotoPath = null,
            )
            pet.copy(
              name = sanitizedName,
              filePath = null,
              thumbPath = null,
              isBuiltIn = false,
              targets =
                if (pet.targets.isEmpty()) setOf(PetTarget.WIDGET.name, PetTarget.FLOATED.name)
                else pet.targets.filter { it == PetTarget.WIDGET.name || it == PetTarget.FLOATED.name }.toSet()
                  .ifEmpty { setOf(PetTarget.WIDGET.name, PetTarget.FLOATED.name) },
              widgetFrameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
              bankFrameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
              neonSpec = safeSpec,
            )
          }

      var restoredCustomCount = 0
      if (restoredCustom.isNotEmpty()) {
        synchronized(this) {
          val existingIds = _pets.value.map { it.id }.toSet()
          val newItems = restoredCustom.filter { it.id !in existingIds }
          restoredCustomCount = newItems.size
          if (newItems.isNotEmpty()) {
            val updated = (_pets.value + newItems).distinctBy { it.id }
            persistIndex(updated)
            publishPetListsLocked(updated)
          }
        }
      }

      val cleanFavs =
        bundle.favoriteThemeIds
          .filter { SecuritySanitizer.isSafeIdentifier(it) }
          .take(256)
          .toSet()
      val mergedFavs = (_favoritePetIds.value + cleanFavs).toSet()
      _favoritePetIds.value = mergedFavs
      prefs().edit().putStringSet(KEY_FAVORITE_PET_IDS, mergedFavs).apply()

      setHapticFeedbackEnabled(bundle.hapticFeedbackEnabled)
      setQuietHoursSchedule(bundle.quietHoursStartHour, bundle.quietHoursEndHour)
      setQuietHoursEnabled(bundle.quietHoursEnabled)

      if (SecuritySanitizer.isSafeIdentifier(bundle.activeWidgetThemeId)) {
        selectWidgetPet(bundle.activeWidgetThemeId)
      }
      if (SecuritySanitizer.isSafeIdentifier(bundle.activeFloatedThemeId)) {
        selectFloatedPet(bundle.activeFloatedThemeId)
      }

      ShareableThemeImportResult(
        activeWidgetThemeId = _widgetActivePet.value.id,
        activeFloatedThemeId = _floatedActivePet.value.id,
        favoriteCount = mergedFavs.size,
        restoredCustomCount = restoredCustomCount,
        quietHoursEnabled = _quietHoursEnabled.value,
        quietHoursSchedule = String.format(Locale.US, "%02d:00 - %02d:00", _quietHoursStartHour.value, _quietHoursEndHour.value),
      )
    }
  }

  fun setGeminiApiKey(apiKey: String) {
    val sanitized = SecuritySanitizer.sanitizeSingleLineHeaderValue(apiKey, 256)
    _geminiApiKey.value = sanitized
    val editor = prefs().edit()
    if (sanitized.isBlank()) {
      editor.remove(KEY_GEMINI_API_KEY_ENC)
    } else {
      editor.putString(KEY_GEMINI_API_KEY_ENC, KeystoreSecretBox.encrypt(appContext, sanitized))
    }
    editor.apply()
  }

  fun getGeminiApiKey(): String {
    return _geminiApiKey.value.ifBlank {
      KeystoreSecretBox.decrypt(appContext, prefs().getString(KEY_GEMINI_API_KEY_ENC, null))
    }
  }

  fun setGroqApiKey(apiKey: String) {
    val sanitized = SecuritySanitizer.sanitizeSingleLineHeaderValue(apiKey, 256)
    _groqApiKey.value = sanitized
    val editor = prefs().edit()
    if (sanitized.isBlank()) {
      editor.remove(KEY_GROQ_API_KEY_ENC)
    } else {
      editor.putString(KEY_GROQ_API_KEY_ENC, KeystoreSecretBox.encrypt(appContext, sanitized))
    }
    editor.apply()
  }

  fun getGroqApiKey(): String {
    return _groqApiKey.value.ifBlank {
      KeystoreSecretBox.decrypt(appContext, prefs().getString(KEY_GROQ_API_KEY_ENC, null))
    }
  }

  fun hasAnyAiApiKey(): Boolean {
    return getGeminiApiKey().isNotBlank() || getGroqApiKey().isNotBlank()
  }

  fun setAiApiKey(apiKey: String) {
    val sanitized = SecuritySanitizer.sanitizeSingleLineHeaderValue(apiKey, 256)
    if (sanitized.startsWith("gsk_")) {
      setGroqApiKey(sanitized)
    } else {
      setGeminiApiKey(sanitized)
    }
  }

  fun getAiApiKey(): String {
    return getGeminiApiKey().ifBlank { getGroqApiKey() }
  }

  fun setAutoGenerateMissingEmotions(enabled: Boolean) {
    _autoGenerateMissingEmotions.value = enabled
    prefs().edit().putBoolean(KEY_AUTO_GENERATE_EMOTIONS, enabled).apply()
  }

  fun completeOnboarding() {
    _hasCompletedOnboarding.value = true
    prefs().edit().putBoolean(KEY_ONBOARDING_COMPLETED, true).commit()
  }

  fun resetOnboarding() {
    _hasCompletedOnboarding.value = false
    prefs().edit().putBoolean(KEY_ONBOARDING_COMPLETED, false).commit()
  }

  fun shouldAutoStartOnBoot(): Boolean {
    val p = prefs()
    val dp = deviceProtectedPrefs()
    val floatOn = p.getBoolean(KEY_ALWAYS_FLOAT, dp?.getBoolean(KEY_ALWAYS_FLOAT, true) ?: true)
    val bootOn =
      p.getBoolean(KEY_AUTO_START_ON_BOOT, dp?.getBoolean(KEY_AUTO_START_ON_BOOT, true) ?: true)
    return floatOn && bootOn
  }

  fun getSavedOverlayPosition(defaultX: Int, defaultY: Int): Pair<Int, Int> {
    val p = prefs()
    return Pair(p.getInt(KEY_OVERLAY_X, defaultX), p.getInt(KEY_OVERLAY_Y, defaultY))
  }

  fun saveOverlayPosition(x: Int, y: Int) {
    prefs().edit().putInt(KEY_OVERLAY_X, x).putInt(KEY_OVERLAY_Y, y).apply()
  }

  fun selectWidgetPet(id: String): StoredPet {
    val chosen =
      synchronized(this) {
        val target =
          _pets.value.firstOrNull {
            it.id == id && !it.isRivPet && it.belongsTo(PetTarget.WIDGET)
          } ?: _pets.value.firstOrNull { it.id == BUILT_IN_PET_ID } ?: BUILT_IN_CYBER_CAT
        prefs().edit().putString(KEY_WIDGET_ACTIVE_PET_ID, target.id).commit()
        _widgetActivePet.value = target
        target
      }
    if (chosen.isBuiltIn) {
      ensureBuiltInBankOnDemandAsync(chosen.id)
    }
    runCatching { WidgetSyncHelper.updateAllWidgets(appContext) }
    return chosen
  }

  fun selectFloatedPet(id: String): StoredPet {
    val chosen =
      synchronized(this) {
        val target =
          _pets.value.firstOrNull { it.id == id && it.belongsTo(PetTarget.FLOATED) }
            ?: BUILT_IN_CYBER_CAT
        prefs().edit().putString(KEY_FLOATED_ACTIVE_PET_ID, target.id).commit()
        _floatedActivePet.value = target
        target
      }
    if (chosen.isBuiltIn) {
      ensureBuiltInBankOnDemandAsync(chosen.id)
    }
    return chosen
  }

  fun selectPet(id: String): StoredPet {
    return selectWidgetPet(id)
  }

  /**
   * Imports `.riv` binaries strictly for **Floated Mode** (`PetTarget.FLOATED`) on Dispatchers.IO.
   * Widget Mode & Widget Store no longer accept `.riv` binaries (Neon & AI 6-frame pets only).
   */
  suspend fun importFloatedRivFiles(
    context: Context,
    uris: List<Uri>,
  ): ImportResult =
    withContext(Dispatchers.IO) {
      if (uris.isEmpty()) {
        return@withContext ImportResult(
          importedCount = 0,
          rejectedCount = 0,
          importedNames = emptyList(),
          rejectedReasons = emptyList(),
          statusMessage = "No files selected.",
        )
      }

      if (!petStoreDir.exists()) petStoreDir.mkdirs()

      val importedNames = mutableListOf<String>()
      val rejectedReasons = mutableListOf<String>()
      val newlyAdded = mutableListOf<StoredPet>()

      for (uri in uris) {
        val rawFileName =
          SecuritySanitizer.sanitizeFileName(
            queryDisplayName(context, uri) ?: "pet_${System.currentTimeMillis()}.riv",
          )
        val bytes =
          runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
              val buffer = ByteArrayOutputStream()
              val chunk = ByteArray(16 * 1024)
              var total = 0
              var read: Int
              while (stream.read(chunk).also { read = it } != -1) {
                total += read
                if (total > MAX_RIV_IMPORT_BYTES) return@use null
                buffer.write(chunk, 0, read)
              }
              buffer.toByteArray()
            }
          }.getOrNull()

        if (bytes == null || bytes.isEmpty()) {
          rejectedReasons.add("$rawFileName: unreadable, empty, or exceeds size limit")
          continue
        }

        if (!isValidRiveHeader(bytes)) {
          rejectedReasons.add("$rawFileName: invalid header (not a RIVE binary)")
          continue
        }

        val uuid = UUID.randomUUID().toString()
        val petFile = SecuritySanitizer.resolveSafeChild(petStoreDir, "$uuid.riv")
        if (petFile == null) {
          rejectedReasons.add("$rawFileName: unsafe target path")
          continue
        }

        val writeOk =
          runCatching {
            FileOutputStream(petFile).use { out ->
              out.write(bytes)
              out.fd.sync()
            }
            true
          }.getOrDefault(false)

        if (!writeOk) {
          rejectedReasons.add("$rawFileName: failed to save to vault")
          continue
        }

        val cleanName = extractCleanDisplayName(rawFileName)
        val stored =
          StoredPet(
            id = uuid,
            name = cleanName,
            filePath = petFile.absolutePath,
            thumbPath = null,
            isBuiltIn = false,
            addedAtMs = System.currentTimeMillis(),
            targets = setOf(PetTarget.FLOATED.name),
            widgetFrameCount = FLOATED_RIV_PREVIEW_FRAMES,
          )
        newlyAdded.add(stored)
        importedNames.add(cleanName)
      }

      if (newlyAdded.isNotEmpty()) {
        synchronized(this@PetStoreManager) {
          val updatedList = (_pets.value + newlyAdded).distinctBy { it.id }
          persistIndex(updatedList)
          publishPetListsLocked(updatedList)
        }
        selectFloatedPet(newlyAdded.first().id)
      }

      val statusMsg =
        buildString {
          if (importedNames.isNotEmpty()) {
            append("Imported ${importedNames.size}: ${importedNames.joinToString(", ")}")
          }
          if (rejectedReasons.isNotEmpty()) {
            if (isNotEmpty()) append(" · ")
            append("Rejected ${rejectedReasons.size}: ${rejectedReasons.first()}")
          }
          if (isEmpty()) append("No Rive pets imported.")
        }

      ImportResult(
        importedCount = importedNames.size,
        rejectedCount = rejectedReasons.size,
        importedNames = importedNames,
        rejectedReasons = rejectedReasons,
        statusMessage = statusMsg,
      )
    }

  fun floatedPreviewFrameFile(petId: String, frameIndex: Int): File {
    return File(petStoreDir, "frames_${petId}_${frameIndex}.png")
  }

  fun hasCachedFloatedFrames(petId: String): Boolean {
    return (0 until FLOATED_RIV_PREVIEW_FRAMES).all { idx ->
      val f = floatedPreviewFrameFile(petId, idx)
      f.exists() && f.length() > 0L
    }
  }

  suspend fun saveFloatedCapturedPngDataUrls(petId: String, dataUrls: List<String>): Boolean =
    withContext(Dispatchers.IO) {
      if (dataUrls.size < FLOATED_RIV_PREVIEW_FRAMES) return@withContext false
      val bitmaps = dataUrls.take(FLOATED_RIV_PREVIEW_FRAMES).mapNotNull { decodePngDataUrl(it) }
      if (bitmaps.size != FLOATED_RIV_PREVIEW_FRAMES) {
        bitmaps.forEach { it.recycle() }
        return@withContext false
      }
      val saved = saveFloatedCapturedFrames(petId, bitmaps)
      bitmaps.forEach { it.recycle() }
      saved
    }

  private fun saveFloatedCapturedFrames(petId: String, frames: List<Bitmap>): Boolean {
    if (frames.size != FLOATED_RIV_PREVIEW_FRAMES) return false
    if (!petStoreDir.exists()) petStoreDir.mkdirs()

    var thumbFilePath: String? = null
    val saveOk =
      runCatching {
        for (idx in 0 until FLOATED_RIV_PREVIEW_FRAMES) {
          val frame = frames[idx]
          val scaled =
            if (frame.width == WidgetPetRenderer.FRAME_SIZE_PX &&
              frame.height == WidgetPetRenderer.FRAME_SIZE_PX
            ) {
              frame
            } else {
              Bitmap.createScaledBitmap(
                frame,
                WidgetPetRenderer.FRAME_SIZE_PX,
                WidgetPetRenderer.FRAME_SIZE_PX,
                true,
              )
            }
          val target = floatedPreviewFrameFile(petId, idx)
          FileOutputStream(target).use { out ->
            scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
            out.fd.sync()
          }
          if (idx == 0) {
            val thumbFile = File(petStoreDir, "thumb_$petId.png")
            FileOutputStream(thumbFile).use { out ->
              scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
              out.fd.sync()
            }
            thumbFilePath = thumbFile.absolutePath
          }
          if (scaled !== frame) scaled.recycle()
        }
        true
      }.getOrDefault(false)

    if (saveOk && thumbFilePath != null) {
      synchronized(this) {
        val updated =
          _pets.value.map { pet ->
            if (pet.id == petId) {
              val next = pet.copy(thumbPath = thumbFilePath)
              next.copy(bankFrameCount = computeBankFrameCount(next))
            } else {
              pet
            }
          }
        persistIndex(updated)
        publishPetListsLocked(updated)
      }
    }
    return saveOk
  }

  fun petFrameBankDir(petId: String): File {
    val safeId = if (SecuritySanitizer.isSafeIdentifier(petId)) petId else "invalid_pet"
    return SecuritySanitizer.resolveSafeChild(frameBankDir, safeId) ?: File(frameBankDir, "invalid_pet")
  }

  fun petEmotionBankDir(petId: String, emotion: PetAction): File =
    File(petFrameBankDir(petId), emotion.name)

  fun bankFrameFile(petId: String, emotion: PetAction, frameIndex: Int): File =
    File(petEmotionBankDir(petId, emotion), "frame_${frameIndex.coerceIn(0, 15)}.png")

  fun aiBaseFrameDir(petId: String): File {
    val safeId = if (SecuritySanitizer.isSafeIdentifier(petId)) petId else "invalid_pet"
    return SecuritySanitizer.resolveSafeChild(petStoreDir, safeId) ?: File(petStoreDir, "invalid_pet")
  }

  fun aiBaseFrameFile(petId: String, frameIndex: Int): File =
    File(aiBaseFrameDir(petId), "frame_${frameIndex.coerceIn(0, 15)}.png")

  fun hasGeneratedBaseFrames(petId: String): Boolean {
    return (0 until WidgetFrameLimits.BUILT_IN_FRAME_COUNT).all { idx ->
      val f = aiBaseFrameFile(petId, idx)
      f.exists() && f.length() > 0L
    } || hasEmotionFrames(petId, PetAction.IDLE, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)
  }

  fun loadGeneratedBaseFrames(petId: String): List<Bitmap>? {
    loadEmotionFrames(petId, PetAction.IDLE, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)?.let {
      return it
    }
    val legacyOk =
      (0 until WidgetFrameLimits.BUILT_IN_FRAME_COUNT).all { idx ->
        val f = aiBaseFrameFile(petId, idx)
        f.exists() && f.length() > 0L
      }
    if (!legacyOk) return null
    val out = ArrayList<Bitmap>(WidgetFrameLimits.BUILT_IN_FRAME_COUNT)
    return try {
      for (idx in 0 until WidgetFrameLimits.BUILT_IN_FRAME_COUNT) {
        val f = aiBaseFrameFile(petId, idx)
        val decoded = BitmapFactory.decodeFile(f.absolutePath) ?: return null
        out.add(normalizeBitmap(decoded))
      }
      out
    } catch (_: Throwable) {
      out.forEach { it.recycle() }
      null
    }
  }

  fun ensureBuiltInBankOnDemandAsync(petId: String) {
    if (!BUILT_IN_IDS.contains(petId)) return
    bankScope.launch {
      runCatching { ensureBuiltInBankOnDemand(petId) }
    }
  }

  suspend fun ensureBuiltInBankOnDemand(petId: String) =
    withContext(Dispatchers.IO) {
      if (!BUILT_IN_IDS.contains(petId)) return@withContext
      if (!frameBankDir.exists()) frameBankDir.mkdirs()
      var anyAdded = false
      PetAction.entries.forEach { emotion ->
        if (!hasEmotionFrames(petId, emotion, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)) {
          val synthState = syntheticStateForEmotion(emotion)
          val frames =
            WidgetPetRenderer.renderFrames(
              state = synthState,
              reaction = PetReactionEffect.NONE,
              sizePx = WidgetPetRenderer.FRAME_SIZE_PX,
              petId = petId,
              frameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
            )
          if (writeEmotionFramesInternal(petId, emotion, frames)) {
            anyAdded = true
          }
          frames.forEach { if (!it.isRecycled) it.recycle() }
        }
      }
      if (anyAdded) {
        refreshBankCounts(petId)
      }
    }

  suspend fun prePopulateBuiltInEmotionBanks(petIds: Collection<String> = FLAGSHIP_BANK_IDS) =
    withContext(Dispatchers.IO) {
      if (!frameBankDir.exists()) frameBankDir.mkdirs()
      val targetIds = petIds.filter { BUILT_IN_IDS.contains(it) }
      targetIds.forEach { targetId ->
        ensureBuiltInBankOnDemand(targetId)
      }
    }

  suspend fun prePopulateNeonSpecEmotionBank(
    petId: String,
    spec: NeonPetSpec,
    idleFrames: List<Bitmap>? = null,
  ) =
    withContext(Dispatchers.IO) {
      if (!frameBankDir.exists()) frameBankDir.mkdirs()
      var changed = false
      PetAction.entries.forEach { emotion ->
        if (!hasEmotionFrames(petId, emotion, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)) {
          val frames =
            if (emotion == PetAction.IDLE &&
              idleFrames != null &&
              idleFrames.size == WidgetFrameLimits.BUILT_IN_FRAME_COUNT
            ) {
              idleFrames
            } else {
              AiNeonPetGenerator.renderNeonSpecFrames(
                spec = spec,
                state = syntheticStateForEmotion(emotion),
                reaction =
                  when (emotion) {
                    PetAction.EAT -> PetReactionEffect.FEED
                    PetAction.HAPPY -> PetReactionEffect.HEAD_PAT
                    PetAction.PLAY -> PetReactionEffect.BODY_POKE
                    else -> PetReactionEffect.NONE
                  },
                frameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
                sizePx = WidgetPetRenderer.FRAME_SIZE_PX,
              )
            }
          if (writeEmotionFramesInternal(petId, emotion, frames)) {
            changed = true
          }
        }
      }
      if (changed) {
        refreshBankCounts(petId)
      }
    }

  private fun syntheticStateForEmotion(emotion: PetAction): PetStateVector {
    return PetStateVector(
      energy = if (emotion == PetAction.SLEEP) 0.24f else 0.82f,
      curiosity = if (emotion == PetAction.CURIOUS) 0.90f else 0.62f,
      affection = if (emotion == PetAction.HAPPY) 0.92f else 0.74f,
      heatStress = if (emotion == PetAction.PANT) 0.86f else 0.05f,
      currentAction = emotion,
      intensity = if (emotion == PetAction.PLAY || emotion == PetAction.EAT) 0.82f else 0.58f,
    )
  }

  suspend fun saveAiNeonPet(
    spec: NeonPetSpec,
    baseFrames: List<Bitmap>,
    makeActiveInWidget: Boolean = true,
  ): StoredPet? =
    withContext(Dispatchers.IO) {
      if (baseFrames.size != WidgetFrameLimits.BUILT_IN_FRAME_COUNT) return@withContext null
      if (!petStoreDir.exists()) petStoreDir.mkdirs()
      if (!frameBankDir.exists()) frameBankDir.mkdirs()

      val uuid = "ai_${UUID.randomUUID()}"
      val frameDir = aiBaseFrameDir(uuid).apply { mkdirs() }
      var thumbFilePath: String? = null

      val writeOk =
        runCatching {
          for (idx in 0 until WidgetFrameLimits.BUILT_IN_FRAME_COUNT) {
            val scaled = normalizeBitmap(baseFrames[idx])
            val frameTarget = File(frameDir, "frame_${idx}.png")
            FileOutputStream(frameTarget).use { out ->
              scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
              out.fd.sync()
            }
            val bankTarget = bankFrameFile(uuid, PetAction.IDLE, idx)
            bankTarget.parentFile?.mkdirs()
            FileOutputStream(bankTarget).use { out ->
              scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
              out.fd.sync()
            }
            if (idx == 0) {
              val thumbFile = File(petStoreDir, "thumb_$uuid.png")
              FileOutputStream(thumbFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
                out.fd.sync()
              }
              thumbFilePath = thumbFile.absolutePath
            }
            if (scaled !== baseFrames[idx]) scaled.recycle()
          }
          true
        }.getOrDefault(false)

      if (!writeOk || thumbFilePath == null) {
        runCatching { frameDir.deleteRecursively() }
        runCatching { petFrameBankDir(uuid).deleteRecursively() }
        return@withContext null
      }

      // Pre-populate all common emotion packs into frame_bank/<uuid>/<EMOTION>/ without extra API calls
      PetAction.entries.forEach { emotion ->
        if (emotion != PetAction.IDLE) {
          val emoFrames =
            AiNeonPetGenerator.renderNeonSpecFrames(
              spec = spec,
              state = syntheticStateForEmotion(emotion),
              reaction =
                when (emotion) {
                  PetAction.EAT -> PetReactionEffect.FEED
                  PetAction.HAPPY -> PetReactionEffect.HEAD_PAT
                  PetAction.PLAY -> PetReactionEffect.BODY_POKE
                  else -> PetReactionEffect.NONE
                },
              frameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
              sizePx = WidgetPetRenderer.FRAME_SIZE_PX,
            )
          writeEmotionFramesInternal(uuid, emotion, emoFrames)
        }
      }

      val tempStored =
        StoredPet(
          id = uuid,
          name = spec.name.trim().take(28).ifBlank { "Neon Spirit" },
          filePath = null,
          thumbPath = thumbFilePath,
          isBuiltIn = false,
          addedAtMs = System.currentTimeMillis(),
          targets = setOf(PetTarget.WIDGET.name),
          widgetFrameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
          neonSpec = spec,
        )
      val stored = tempStored.copy(bankFrameCount = computeBankFrameCount(tempStored))

      synchronized(this@PetStoreManager) {
        val updatedList = (_pets.value + stored).distinctBy { it.id }
        persistIndex(updatedList)
        publishPetListsLocked(updatedList)
      }
      if (makeActiveInWidget) {
        selectWidgetPet(stored.id)
      }
      stored
    }

  suspend fun importCustomSuitPhoto(
    context: Context,
    sourceUri: Uri,
    suitName: String,
    fxMode: PhotoFxMode,
    makeActiveTarget: PetTarget? = null,
  ): StoredPet? =
    withContext(Dispatchers.IO) {
      val imported =
        CustomSuitPhotoImporter.importFromUri(
          context = context,
          sourceUri = sourceUri,
          suitName = suitName,
          fxMode = fxMode,
          petStoreDir = petStoreDir,
        ) ?: return@withContext null
      registerImportedCustomSuit(imported, makeActiveTarget)
    }

  suspend fun importCustomSuitBitmap(
    context: Context,
    sourceBitmap: Bitmap,
    suitName: String,
    fxMode: PhotoFxMode,
    makeActiveTarget: PetTarget? = null,
  ): StoredPet? =
    withContext(Dispatchers.IO) {
      val imported =
        CustomSuitPhotoImporter.importFromBitmap(
          context = context,
          sourceBitmap = sourceBitmap,
          suitName = suitName,
          fxMode = fxMode,
          petStoreDir = petStoreDir,
        ) ?: return@withContext null
      registerImportedCustomSuit(imported, makeActiveTarget)
    }

  private fun registerImportedCustomSuit(
    imported: CustomSuitImportOutput,
    makeActiveTarget: PetTarget?,
  ): StoredPet {
    val stored =
      StoredPet(
        id = imported.id,
        name = imported.spec.name,
        filePath = null,
        thumbPath = imported.thumbFile.absolutePath,
        isBuiltIn = false,
        addedAtMs = System.currentTimeMillis(),
        targets = setOf(PetTarget.WIDGET.name, PetTarget.FLOATED.name),
        widgetFrameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
        bankFrameCount = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
        neonSpec = imported.spec,
      )
    synchronized(this@PetStoreManager) {
      val updatedList = (_pets.value + stored).distinctBy { it.id }
      persistIndex(updatedList)
      publishPetListsLocked(updatedList)
    }
    when (makeActiveTarget) {
      PetTarget.WIDGET -> selectWidgetPet(stored.id)
      PetTarget.FLOATED -> selectFloatedPet(stored.id)
      null -> Unit
    }
    return stored
  }

  fun emotionFrameFile(petId: String, emotion: PetAction, frameIndex: Int): File {
    return bankFrameFile(petId, emotion, frameIndex)
  }

  fun hasEmotionFrames(petId: String, emotion: PetAction, expectedCount: Int): Boolean {
    val count = expectedCount.coerceIn(1, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)
    val bankHit =
      (0 until count).all { idx ->
        val f = bankFrameFile(petId, emotion, idx)
        f.exists() && f.length() > 0L
      }
    if (bankHit) return true

    return (0 until count).all { idx ->
      val legacy = File(emotionsDir, "frames_${petId}_${emotion.name}_${idx}.png")
      legacy.exists() && legacy.length() > 0L
    }
  }

  private fun writeEmotionFramesInternal(
    petId: String,
    emotion: PetAction,
    frames: List<Bitmap>,
  ): Boolean {
    if (frames.isEmpty()) return false
    val dir = petEmotionBankDir(petId, emotion).apply { mkdirs() }
    return runCatching {
      frames.take(WidgetFrameLimits.BUILT_IN_FRAME_COUNT).forEachIndexed { idx, frame ->
        val scaled = normalizeBitmap(frame)
        val target = File(dir, "frame_${idx}.png")
        FileOutputStream(target).use { out ->
          scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        if (scaled !== frame) scaled.recycle()
      }
      true
    }.getOrDefault(false)
  }

  suspend fun saveEmotionFrames(
    petId: String,
    emotion: PetAction,
    frames: List<Bitmap>,
  ): Boolean =
    withContext(Dispatchers.IO) {
      if (frames.isEmpty()) return@withContext false
      if (!frameBankDir.exists()) frameBankDir.mkdirs()

      val ok = writeEmotionFramesInternal(petId, emotion, frames)
      if (ok) {
        refreshBankCounts(petId)
      }
      ok
    }

  fun loadEmotionFrames(petId: String, emotion: PetAction, expectedCount: Int): List<Bitmap>? {
    val count = expectedCount.coerceIn(1, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)
    val dir = petEmotionBankDir(petId, emotion)
    val bankFiles =
      (0 until count).map { idx -> File(dir, "frame_${idx}.png") }.filter { it.exists() && it.length() > 0L }

    if (bankFiles.size >= count) {
      return decodeBitmapFiles(bankFiles.take(count))
    }

    // Legacy fallback if older files exist under emotionsDir
    val legacyFiles =
      (0 until count).map { idx -> File(emotionsDir, "frames_${petId}_${emotion.name}_${idx}.png") }
        .filter { it.exists() && it.length() > 0L }
    if (legacyFiles.size >= count) {
      return decodeBitmapFiles(legacyFiles.take(count))
    }

    // Check any banked PNGs in the emotion directory (supports arbitrary numbered bank packs)
    val arbitraryPngs =
      dir.takeIf { it.exists() && it.isDirectory }
        ?.listFiles { f -> f.isFile && f.name.endsWith(".png", ignoreCase = true) && f.length() > 0L }
        ?.sortedBy { it.name }
        .orEmpty()
    if (arbitraryPngs.isNotEmpty()) {
      val decoded = decodeBitmapFiles(arbitraryPngs.take(count))
      if (!decoded.isNullOrEmpty()) {
        return padToCount(decoded, count)
      }
    }

    return null
  }

  private fun decodeBitmapFiles(files: List<File>): List<Bitmap>? {
    val out = ArrayList<Bitmap>(files.size)
    return try {
      for (f in files) {
        val decoded = BitmapFactory.decodeFile(f.absolutePath) ?: return null
        out.add(normalizeBitmap(decoded))
      }
      out
    } catch (_: Throwable) {
      out.forEach { it.recycle() }
      null
    }
  }

  private fun padToCount(frames: List<Bitmap>, targetCount: Int): List<Bitmap> {
    if (frames.size >= targetCount) return frames.take(targetCount)
    val out = ArrayList<Bitmap>(targetCount)
    for (i in 0 until targetCount) {
      out.add(frames[i % frames.size])
    }
    return out
  }

  private fun normalizeBitmap(decoded: Bitmap): Bitmap {
    return if (decoded.width == WidgetPetRenderer.FRAME_SIZE_PX &&
      decoded.height == WidgetPetRenderer.FRAME_SIZE_PX &&
      decoded.config == Bitmap.Config.ARGB_8888
    ) {
      decoded
    } else {
      val resized =
        Bitmap.createScaledBitmap(
          decoded,
          WidgetPetRenderer.FRAME_SIZE_PX,
          WidgetPetRenderer.FRAME_SIZE_PX,
          true,
        )
      if (resized !== decoded) decoded.recycle()
      resized
    }
  }

  fun loadFloatedFallbackFrames(petId: String): List<Bitmap>? {
    if (!hasCachedFloatedFrames(petId)) return null
    val out = ArrayList<Bitmap>(FLOATED_RIV_PREVIEW_FRAMES)
    return try {
      for (idx in 0 until FLOATED_RIV_PREVIEW_FRAMES) {
        val f = floatedPreviewFrameFile(petId, idx)
        val decoded = BitmapFactory.decodeFile(f.absolutePath) ?: return null
        out.add(normalizeBitmap(decoded))
      }
      out
    } catch (_: Throwable) {
      out.forEach { it.recycle() }
      null
    }
  }

  fun deletePetForTarget(id: String, target: PetTarget): Boolean {
    if (BUILT_IN_IDS.contains(id)) return false
    var shouldRefreshWidget = false
    val changed =
      synchronized(this) {
        val existing = _pets.value.firstOrNull { it.id == id && !it.isBuiltIn } ?: return false
        val currentTargets =
          if (existing.targets.isEmpty()) setOf(PetTarget.WIDGET.name, PetTarget.FLOATED.name)
          else existing.targets
        val remainingTargets = currentTargets - target.name

        if (target == PetTarget.WIDGET && _widgetActivePet.value.id == id) {
          prefs().edit().putString(KEY_WIDGET_ACTIVE_PET_ID, BUILT_IN_PET_ID).apply()
          _widgetActivePet.value = BUILT_IN_CYBER_CAT
          shouldRefreshWidget = true
        }
        if (target == PetTarget.FLOATED && _floatedActivePet.value.id == id) {
          prefs().edit().putString(KEY_FLOATED_ACTIVE_PET_ID, BUILT_IN_PET_ID).apply()
          _floatedActivePet.value = BUILT_IN_CYBER_CAT
        }

        val otherInUse =
          (target == PetTarget.WIDGET && _floatedActivePet.value.id == id) ||
            (target == PetTarget.FLOATED && _widgetActivePet.value.id == id)

        val updatedList =
          if (remainingTargets.isNotEmpty() || otherInUse) {
            val keptTargets =
              if (remainingTargets.isNotEmpty()) remainingTargets
              else setOf(if (target == PetTarget.WIDGET) PetTarget.FLOATED.name else PetTarget.WIDGET.name)
            _pets.value.map { pet ->
              if (pet.id == id) pet.copy(targets = keptTargets) else pet
            }
          } else {
            deletePetFilesOnDisk(existing)
            _pets.value.filterNot { it.id == id }
          }

        persistIndex(updatedList)
        publishPetListsLocked(updatedList)
        true
      }
    if (shouldRefreshWidget) {
      WidgetSyncHelper.updateAllWidgets(appContext)
    }
    return changed
  }

  fun deletePet(id: String): Boolean {
    if (BUILT_IN_IDS.contains(id)) return false
    var shouldRefreshWidget = false
    val removed =
      synchronized(this) {
        val target = _pets.value.firstOrNull { it.id == id && !it.isBuiltIn } ?: return false
        deletePetFilesOnDisk(target)

        val updatedList = _pets.value.filterNot { it.id == id }
        persistIndex(updatedList)
        publishPetListsLocked(updatedList)

        if (_widgetActivePet.value.id == id) {
          prefs().edit().putString(KEY_WIDGET_ACTIVE_PET_ID, BUILT_IN_PET_ID).apply()
          _widgetActivePet.value = BUILT_IN_CYBER_CAT
          shouldRefreshWidget = true
        }
        if (_floatedActivePet.value.id == id) {
          prefs().edit().putString(KEY_FLOATED_ACTIVE_PET_ID, BUILT_IN_PET_ID).apply()
          _floatedActivePet.value = BUILT_IN_CYBER_CAT
        }
        true
      }
    if (shouldRefreshWidget) {
      WidgetSyncHelper.updateAllWidgets(appContext)
    }
    return removed
  }

  private fun deletePetFilesOnDisk(pet: StoredPet) {
    pet.filePath?.let { path -> runCatching { File(path).delete() } }
    pet.thumbPath?.let { path -> runCatching { File(path).delete() } }
    pet.neonSpec?.customPhotoPath?.let { path ->
      com.manas.livingpet.widget.PhotoFxWidgetRenderer.evictCachedPath(path)
      runCatching { File(path).delete() }
    }
    WidgetPetRenderer.evictStoreThumbnail(pet.id)
    runCatching { aiBaseFrameDir(pet.id).deleteRecursively() }
    runCatching { petFrameBankDir(pet.id).deleteRecursively() }
    for (idx in 0 until WidgetFrameLimits.BUILT_IN_FRAME_COUNT) {
      runCatching { floatedPreviewFrameFile(pet.id, idx).delete() }
    }
    runCatching {
      emotionsDir.listFiles { f -> f.name.startsWith("frames_${pet.id}_") }?.forEach { it.delete() }
    }
  }

  fun getActivePetBytes(target: PetTarget = PetTarget.WIDGET): ByteArray? {
    val active = if (target == PetTarget.WIDGET) _widgetActivePet.value else _floatedActivePet.value
    if (active.isBuiltIn) return null
    val path = active.filePath ?: return null
    val file = File(path)
    if (!file.exists() || !file.canRead()) return null
    val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
    return if (isValidRiveHeader(bytes)) bytes else null
  }

  private fun persistIndex(allPets: List<StoredPet>) {
    val customOnly = allPets.filter { !it.isBuiltIn }
    runCatching {
      if (!petStoreDir.exists()) petStoreDir.mkdirs()
      indexFile.writeText(json.encodeToString(customOnly))
    }.onFailure { err ->
      AppLogcatManager.recordError("PetStore", "Failed persisting pet_store_index.json", err)
    }
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? {
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
              val value = cursor.getString(idx)
              if (!value.isNullOrBlank()) return value
            }
          }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
  }

  companion object {
    const val BUILT_IN_PET_ID = "builtin_cyber_cat"
    const val BUILT_IN_CYBER_FOX_ID = "builtin_cyber_fox"
    const val BUILT_IN_PULSE_BOT_ID = "builtin_pulse_bot"
    const val BUILT_IN_CORE_ORB_ID = "builtin_core_orb"
    const val BUILTIN_VENOM_VIPER_ID = "builtin_venom_viper"
    const val BUILTIN_SOLAR_COBRA_ID = "builtin_solar_cobra"
    const val BUILTIN_INFERNO_DRAGON_ID = "builtin_inferno_dragon"
    const val BUILTIN_FROST_WYVERN_ID = "builtin_frost_wyvern"
    const val BUILTIN_CYBER_WOLF_ID = "builtin_cyber_wolf"
    const val BUILTIN_NEON_TIGER_ID = "builtin_neon_tiger"
    const val BUILTIN_SHADOW_PANTHER_ID = "builtin_shadow_panther"
    const val BUILTIN_ARCTIC_FOX_ID = "builtin_arctic_fox"
    const val BUILTIN_PHOENIX_BLAZE_ID = "builtin_phoenix_blaze"
    const val BUILTIN_VOID_SPECTER_ID = "builtin_void_specter"
    const val BUILTIN_NEON_JELLYFISH_ID = "builtin_neon_jellyfish"
    const val BUILTIN_CYBER_ARACHNID_ID = "builtin_cyber_arachnid"
    const val BUILTIN_NEON_OWL_ID = "builtin_neon_owl"
    const val BUILTIN_PLASMA_REX_ID = "builtin_plasma_rex"
    const val BUILTIN_CYBER_BEAR_ID = "builtin_cyber_bear"
    const val BUILTIN_VOLT_BUNNY_ID = "builtin_volt_bunny"
    const val BUILTIN_NOVA_FALCON_ID = "builtin_nova_falcon"
    const val BUILTIN_QUANTUM_ORB_ID = "builtin_quantum_orb"

    const val MARVEL_CUTE_ARC_REACTOR_ID = "marvel_cute_arc_reactor"
    const val MARVEL_ARC_REACTOR_ID = "marvel_arc_reactor"
    const val MARVEL_NEON_SPIDER_ID = "marvel_neon_spider"
    const val MARVEL_SYMBIOTE_ID = "marvel_symbiote"
    const val MARVEL_NANO_CORE_ID = "marvel_nano_core"
    const val MARVEL_VIBRANIUM_SHIELD_ID = "marvel_vibranium_shield"
    const val MARVEL_MJOLNIR_ID = "marvel_mjolnir"
    const val MARVEL_STORMBREAKER_ID = "marvel_stormbreaker"
    const val MARVEL_TESSERACT_ID = "marvel_tesseract"
    const val MARVEL_GAMMA_CORE_ID = "marvel_gamma_core"
    const val MARVEL_PANTHER_CORE_ID = "marvel_panther_core"
    const val MARVEL_WEB_CORE_ID = "marvel_web_core"
    const val MARVEL_INFINITY_CORE_ID = "marvel_infinity_core"

    val FLAGSHIP_BANK_IDS: List<String> =
      listOf(
        BUILT_IN_PET_ID,
        BUILT_IN_CYBER_FOX_ID,
        BUILT_IN_PULSE_BOT_ID,
        BUILT_IN_CORE_ORB_ID,
        MARVEL_CUTE_ARC_REACTOR_ID,
      )

    private const val PREFS_NAME = "living_pet_prefs"
    private const val KEY_PREVIEW_VIEW_MODE = "preview_view_mode"
    private const val KEY_WIDGET_ACTIVE_PET_ID = "widget_active_pet_id"
    private const val KEY_FLOATED_ACTIVE_PET_ID = "floated_active_pet_id"
    private const val KEY_ALWAYS_FLOAT = "always_float_enabled"
    private const val KEY_HOME_ONLY_MODE = "home_only_mode"
    private const val KEY_AUTO_START_ON_BOOT = "auto_start_on_boot"
    private const val KEY_OVERLAY_X = "overlay_pos_x"
    private const val KEY_OVERLAY_Y = "overlay_pos_y"
    private const val KEY_ONLINE_AI_KEY = "online_ai_api_key"
    private const val KEY_GEMINI_API_KEY_ENC = "gemini_api_key_enc"
    private const val KEY_GROQ_API_KEY_ENC = "groq_api_key_enc"
    private const val KEY_AUTO_GENERATE_EMOTIONS = "auto_generate_missing_emotions"
    private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    private const val KEY_RUNTIME_PERMS_PROMPTED = "runtime_permissions_prompted"
    private const val KEY_FAVORITE_PET_IDS = "favorite_pet_ids"
    private const val KEY_UPDATE_CHANNEL_PREF = "ota_update_channel"
    private const val KEY_LAST_ATTEMPTED_PET_ID = "last_attempted_pet_id"
    private const val KEY_HAPTIC_FEEDBACK_ENABLED = "haptic_feedback_enabled"
    private const val KEY_QUIET_HOURS_ENABLED = "quiet_hours_enabled"
    private const val KEY_QUIET_HOURS_START_HOUR = "quiet_hours_start_hour"
    private const val KEY_QUIET_HOURS_END_HOUR = "quiet_hours_end_hour"
    const val DEFAULT_QUIET_START_HOUR = 22
    const val DEFAULT_QUIET_END_HOUR = 7

    fun isHourInQuietWindow(
      hour: Int,
      enabled: Boolean,
      startHour: Int,
      endHour: Int,
    ): Boolean {
      if (!enabled) return false
      val h = ((hour % 24) + 24) % 24
      val start = ((startHour % 24) + 24) % 24
      val end = ((endHour % 24) + 24) % 24
      return if (start == end) {
        true
      } else if (start < end) {
        h in start until end
      } else {
        h >= start || h < end
      }
    }
    private const val INDEX_FILE_NAME = "pet_store_index.json"
    private const val QUICK_BACKUP_FILE_NAME = "livingpet_prefs_backup.json"
    private const val MAX_RIV_IMPORT_BYTES = 15 * 1024 * 1024
    const val FLOATED_RIV_PREVIEW_FRAMES = 4

    val BUILT_IN_CYBER_CAT: StoredPet = BuiltInPetCatalog.BUILT_IN_CYBER_CAT
    val BUILT_IN_CYBER_FOX: StoredPet = BuiltInPetCatalog.BUILT_IN_CYBER_FOX
    val BUILT_IN_PULSE_BOT: StoredPet = BuiltInPetCatalog.BUILT_IN_PULSE_BOT
    val BUILT_IN_CORE_ORB: StoredPet = BuiltInPetCatalog.BUILT_IN_CORE_ORB

    val PREBUILT_NEON_PETS: List<StoredPet> = BuiltInPetCatalog.PREBUILT_NEON_PETS
    val MARVEL_NEON_ITEMS: List<StoredPet> = BuiltInPetCatalog.MARVEL_NEON_ITEMS
    val BUILT_IN_NEON_PETS: List<StoredPet> = BuiltInPetCatalog.ALL_BUILT_IN_NEON_PETS
    val BUILT_IN_IDS: Set<String> = BUILT_IN_NEON_PETS.map { it.id }.toSet()

    fun builtInSpecForId(petId: String): NeonPetSpec? = BuiltInPetCatalog.specForId(petId)

    fun decodePngDataUrl(dataUrl: String): Bitmap? {
      if (!SecuritySanitizer.isValidPngDataUrl(dataUrl)) return null
      val base64Part = dataUrl.substringAfter("base64,", "")
      if (base64Part.isBlank()) return null
      return runCatching {
        val raw = Base64.decode(base64Part, Base64.DEFAULT)
        if (raw.size > 512 * 1024) return null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0 ||
          boundsOpts.outWidth > 1024 || boundsOpts.outHeight > 1024
        ) {
          return null
        }
        BitmapFactory.decodeByteArray(raw, 0, raw.size)
      }.getOrNull()
    }

    fun isValidRiveHeader(bytes: ByteArray): Boolean {
      return bytes.size >= 4 &&
        bytes[0] == 0x52.toByte() &&
        bytes[1] == 0x49.toByte() &&
        bytes[2] == 0x56.toByte() &&
        bytes[3] == 0x45.toByte()
    }

    fun extractCleanDisplayName(fileName: String): String {
      val base = fileName.substringAfterLast('/').substringAfterLast('\\')
      val withoutExt = base.replace(Regex("(?i)\\.riv$"), "")
      val withoutNumericPrefix =
        withoutExt.replace(Regex("^(?:\\d+[-_\\s]+)+"), "").ifBlank { withoutExt }
      val words =
        withoutNumericPrefix
          .replace('_', ' ')
          .replace('-', ' ')
          .trim()
          .split(Regex("\\s+"))
          .filter { it.isNotBlank() }
      if (words.isEmpty()) return "Rive Pet"
      return words.joinToString(" ") { word ->
        word.replaceFirstChar { ch ->
          if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
        }
      }
    }

    @Volatile private var instance: PetStoreManager? = null

    fun getInstance(context: Context): PetStoreManager {
      val app = context.applicationContext
      val current = instance
      if (current != null && current.appContext === app) return current
      return synchronized(this) {
        val synced = instance
        if (synced != null && synced.appContext === app) {
          synced
        } else {
          synced?.let { old -> runCatching { old.bankScope.cancel() } }
          PetStoreManager(app).also { instance = it }
        }
      }
    }
  }
}
