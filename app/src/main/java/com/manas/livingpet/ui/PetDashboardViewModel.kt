/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: State & Domain / Dashboard ViewModel
 */
package com.manas.livingpet.ui

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.manas.livingpet.brain.AiNeonPetGenerator
import com.manas.livingpet.brain.BrainLogEntry
import com.manas.livingpet.brain.CactusAssetsStatus
import com.manas.livingpet.brain.CactusDiagnostics
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.brain.RiveInspectionInfo
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.GlobalPetSyncState
import com.manas.livingpet.core.NetworkResiliencePolicy
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.PetTarget
import com.manas.livingpet.core.PhotoFxMode
import com.manas.livingpet.core.PreviewViewMode
import com.manas.livingpet.core.SysfsTelemetry
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.diagnostics.LogEntry
import com.manas.livingpet.diagnostics.LogFilterMode
import com.manas.livingpet.floating.DisplayRefreshPacer
import com.manas.livingpet.floating.EmotionBlendOutput
import com.manas.livingpet.floating.EmotionBlender
import com.manas.livingpet.floating.EmotionTriggerSource
import com.manas.livingpet.floating.FloatingEmotionType
import com.manas.livingpet.floating.FloatingFpsCap
import com.manas.livingpet.floating.FloatingPackBundleLoader
import com.manas.livingpet.floating.FloatingPackStateKey
import com.manas.livingpet.floating.FloatingPackStateMachine
import com.manas.livingpet.floating.FloatingRigEntry
import com.manas.livingpet.floating.FloatingRigRepository
import com.manas.livingpet.floating.FloatingStoreUiState
import com.manas.livingpet.floating.PackStateMachineOutput
import com.manas.livingpet.floating.PacedFpsDecision
import com.manas.livingpet.memory.HabitEntry
import com.manas.livingpet.memory.HabitMemorySnapshot
import com.manas.livingpet.memory.SleepConsolidationWorker
import com.manas.livingpet.overlay.FloatingCharacterService
import com.manas.livingpet.security.AlwaysPossibleIdentity
import com.manas.livingpet.security.IntegrityReport
import com.manas.livingpet.security.IntegritySelfCheck
import com.manas.livingpet.sensors.EnvironmentMonitorService
import com.manas.livingpet.sensors.RootSysfsReader
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.store.StoredPet
import com.manas.livingpet.update.OtaUpdateUiState
import com.manas.livingpet.update.UpdateChannel
import com.manas.livingpet.update.UpdateManager
import com.manas.livingpet.widget.LauncherRefreshPolicy
import com.manas.livingpet.widget.WidgetInstanceState
import com.manas.livingpet.widget.WidgetInstanceStore
import com.manas.livingpet.widget.WidgetSyncHelper
import com.manas.livingpet.widget.WidgetRollingMorphEngine

data class PermissionStatus(
  val usageStatsGranted: Boolean = false,
  val activityRecognitionGranted: Boolean = false,
  val notificationsGranted: Boolean = true,
  val batteryUnrestricted: Boolean = false,
  val overlayGranted: Boolean = false,
)

data class ByokKeyUiState(
  val isTestingGemini: Boolean = false,
  val isTestingGroq: Boolean = false,
  val geminiTestMessage: String? = null,
  val geminiTestSuccess: Boolean? = null,
  val groqTestMessage: String? = null,
  val groqTestSuccess: Boolean? = null,
)

class PetDashboardViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val coordinator = PetCoordinator.getInstance(appContext)
  private val sysfsReader = coordinator.sysfsReader
  private val modelManager = coordinator.modelManager
  private val petStore = PetStoreManager.getInstance(appContext)
  private val floatingRigRepo = FloatingRigRepository.getInstance(appContext)
  private val previewEmotionBlender = EmotionBlender()
  private val packStateMachine = FloatingPackStateMachine()
  private val logcatManager = AppLogcatManager.getInstance(appContext)
  private val widgetInstanceStore = WidgetInstanceStore.getInstance(appContext)
  private val updateManager = UpdateManager.getInstance(appContext)

  val otaUpdateState: StateFlow<OtaUpdateUiState> = updateManager.uiState
  val floatingStoreUiState: StateFlow<FloatingStoreUiState> = floatingRigRepo.uiState
  val activeFloatingRig: StateFlow<FloatingRigEntry?> = floatingRigRepo.activeRig
  val floatingBlendOutput: StateFlow<EmotionBlendOutput> = previewEmotionBlender.output
  val floatingPackOutput: StateFlow<PackStateMachineOutput> = packStateMachine.output

  val petState: StateFlow<PetStateVector> = coordinator.petState
  val globalSyncState: StateFlow<GlobalPetSyncState> = coordinator.globalSyncState
  val lastSnapshot: StateFlow<EnvironmentSnapshot?> = coordinator.lastSnapshot
  val activeEngineLabel: StateFlow<String> = coordinator.activeEngineLabel
  val brainLogs: StateFlow<List<BrainLogEntry>> = coordinator.brainLogs
  val activeReaction: StateFlow<PetReactionEffect> = coordinator.activeReaction
  val riveInfo: StateFlow<RiveInspectionInfo> = coordinator.riveInfo
  val cactusAssetsStatus: StateFlow<CactusAssetsStatus> = modelManager.status
  val cactusDiagnostics: StateFlow<CactusDiagnostics> = coordinator.cactusDiagnostics
  val cactusDiagnosticsText: StateFlow<String> = coordinator.cactusDiagnosticsText
  val previewViewMode: StateFlow<PreviewViewMode> = petStore.previewViewMode
  val widgetPets: StateFlow<List<StoredPet>> = petStore.widgetPets
  val floatedPets: StateFlow<List<StoredPet>> = petStore.floatedPets
  val widgetActivePet: StateFlow<StoredPet> = petStore.widgetActivePet
  val floatedActivePet: StateFlow<StoredPet> = petStore.floatedActivePet
  val widgetInstances: StateFlow<List<WidgetInstanceState>> = widgetInstanceStore.instances
  val selectedTargetWidgetId: StateFlow<Int?> = widgetInstanceStore.selectedTargetWidgetId

  private val _isTestingDaemon = MutableStateFlow(false)
  val isTestingDaemon: StateFlow<Boolean> = _isTestingDaemon.asStateFlow()

  private val _widgetStoreStatusMessage = MutableStateFlow<String?>(null)
  val widgetStoreStatusMessage: StateFlow<String?> = _widgetStoreStatusMessage.asStateFlow()

  private val _widgetStoreIsError = MutableStateFlow(false)
  val widgetStoreIsError: StateFlow<Boolean> = _widgetStoreIsError.asStateFlow()

  val startupRecoveryMessage: StateFlow<String?> = petStore.startupRecoveryMessage
  val hasCompletedOnboarding: StateFlow<Boolean> = petStore.hasCompletedOnboarding
  val favoritePetIds: StateFlow<Set<String>> = petStore.favoritePetIds
  val hasQuickBackup: StateFlow<Boolean> = petStore.hasQuickBackup
  val habitMemorySnapshot: StateFlow<HabitMemorySnapshot> = coordinator.habitMemorySnapshot
  val hapticFeedbackEnabled: StateFlow<Boolean> = petStore.hapticFeedbackEnabled
  val quietHoursEnabled: StateFlow<Boolean> = petStore.quietHoursEnabled
  val quietHoursStartHour: StateFlow<Int> = petStore.quietHoursStartHour
  val quietHoursEndHour: StateFlow<Int> = petStore.quietHoursEndHour
  val allowMeteredDownloads: StateFlow<Boolean> = NetworkResiliencePolicy.allowMeteredDownloads
  val offlineQueueCount: StateFlow<Int> = NetworkResiliencePolicy.offlineQueueCount

  private val _backupStatusMessage = MutableStateFlow<String?>(null)
  val backupStatusMessage: StateFlow<String?> = _backupStatusMessage.asStateFlow()

  private val _shareableThemeStatusMessage = MutableStateFlow<String?>(null)
  val shareableThemeStatusMessage: StateFlow<String?> = _shareableThemeStatusMessage.asStateFlow()

  private val _launcherStatusMessage = MutableStateFlow<String?>(null)
  val launcherStatusMessage: StateFlow<String?> = _launcherStatusMessage.asStateFlow()

  private val _byokUiState = MutableStateFlow(ByokKeyUiState())
  val byokUiState: StateFlow<ByokKeyUiState> = _byokUiState.asStateFlow()

  private val _floatedStoreStatusMessage = MutableStateFlow<String?>(null)
  val floatedStoreStatusMessage: StateFlow<String?> = _floatedStoreStatusMessage.asStateFlow()

  private val _floatedStoreIsError = MutableStateFlow(false)
  val floatedStoreIsError: StateFlow<Boolean> = _floatedStoreIsError.asStateFlow()

  private val _isImportingFloatedPets = MutableStateFlow(false)
  val isImportingFloatedPets: StateFlow<Boolean> = _isImportingFloatedPets.asStateFlow()

  val recentHabits: StateFlow<List<HabitEntry>> =
    coordinator.recentHabits.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = emptyList(),
    )

  val sysfsTelemetry: StateFlow<SysfsTelemetry> = sysfsReader.lastTelemetry
  val rootModeEnabled: StateFlow<Boolean> = sysfsReader.rootModeEnabled
  val serviceRunning: StateFlow<Boolean> = EnvironmentMonitorService.isRunning
  val alwaysFloatEnabled: StateFlow<Boolean> = petStore.alwaysFloatEnabled
  val autoStartOnBoot: StateFlow<Boolean> = petStore.autoStartOnBoot
  val homeOnlyMode: StateFlow<Boolean> = petStore.homeOnlyMode
  val floatingServiceRunning: StateFlow<Boolean> = FloatingCharacterService.isRunning

  val geminiApiKey: StateFlow<String> = petStore.geminiApiKey
  val groqApiKey: StateFlow<String> = petStore.groqApiKey
  val aiApiKey: StateFlow<String> = petStore.aiApiKey
  val autoGenerateMissingEmotions: StateFlow<Boolean> = petStore.autoGenerateMissingEmotions
  private val _isGeneratingAiPet = MutableStateFlow(false)
  val isGeneratingAiPet: StateFlow<Boolean> = _isGeneratingAiPet.asStateFlow()

  private val _isImportingCustomSuit = MutableStateFlow(false)
  val isImportingCustomSuit: StateFlow<Boolean> = _isImportingCustomSuit.asStateFlow()

  val rollingStepStatus: StateFlow<String> = WidgetRollingMorphEngine.rollingStepStatus
  val rollingWindowFrames: StateFlow<List<android.graphics.Bitmap>> = WidgetRollingMorphEngine.currentWindowFrames
  val rollingWindowPetId: StateFlow<String?> = WidgetRollingMorphEngine.activeWindowPetId

  private val _permissions = MutableStateFlow(readPermissions())
  val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

  val brandOwner: String = AlwaysPossibleIdentity.BRAND_OWNER
  val poweredBy: String = AlwaysPossibleIdentity.POWERED_BY

  private val _integrityReport = MutableStateFlow(IntegritySelfCheck.run(appContext))
  val integrityReport: StateFlow<IntegrityReport> = _integrityReport.asStateFlow()

  val logcatEntries: StateFlow<List<LogEntry>> = logcatManager.entries
  val logcatPaused: StateFlow<Boolean> = logcatManager.isPaused
  val logcatStreaming: StateFlow<Boolean> = logcatManager.isStreaming
  val logcatStreamSource: StateFlow<String> = logcatManager.streamSourceLabel
  val previousCrashSummary: StateFlow<String?> = logcatManager.previousCrashSummary

  private val _logFilterMode = MutableStateFlow(LogFilterMode.ERRORS_ONLY)
  val logFilterMode: StateFlow<LogFilterMode> = _logFilterMode.asStateFlow()

  private val _logSearchQuery = MutableStateFlow("")
  val logSearchQuery: StateFlow<String> = _logSearchQuery.asStateFlow()

  private val _showSystemNoise = MutableStateFlow(false)
  val showSystemNoise: StateFlow<Boolean> = _showSystemNoise.asStateFlow()

  private val _floatingPacedFps =
    MutableStateFlow(
      DisplayRefreshPacer.computeTargetFps(
        context = appContext,
        userCap = floatingRigRepo.uiState.value.userFpsCap,
        tempC = 32f,
        batteryPct = 80,
        isCharging = false,
        isScreenOn = true,
        isPaused = false,
      ),
    )
  val floatingPacedFps: StateFlow<PacedFpsDecision> = _floatingPacedFps.asStateFlow()

  init {
    NetworkResiliencePolicy.isAllowMeteredDownloads(appContext)
    if (petStore.alwaysFloatEnabled.value &&
      FloatingCharacterService.hasOverlayPermission(appContext) &&
      !FloatingCharacterService.isRunning.value &&
      !EnvironmentMonitorService.isQuotaCooldownActive()
    ) {
      FloatingCharacterService.startIfPermitted(appContext)
    }
    refreshPlacedWidgets()
    viewModelScope.launch {
      modelManager.verifyReadiness()
      coordinator.refreshEngineLabel()
    }
    viewModelScope.launch {
      packStateMachine.setBundle(FloatingPackBundleLoader.loadBuiltInMochiBundle(appContext))
      floatingRigRepo.activeRig.collect { rig ->
        if (rig != null) {
          val bundle =
            withContext(Dispatchers.IO) {
              FloatingPackBundleLoader.loadForRig(appContext, rig).getOrNull()
            } ?: FloatingPackBundleLoader.loadBuiltInMochiBundle(appContext)
          packStateMachine.setBundle(bundle)
        }
      }
    }
    viewModelScope.launch {
      while (true) {
        val snap = lastSnapshot.value
        val telemetry = sysfsTelemetry.value
        val isPaused = previewEmotionBlender.output.value.isPaused &&
          previewEmotionBlender.output.value.sourceLabel == EmotionTriggerSource.TEST_BAR.name
        val batPct = snap?.bat ?: petState.value.energyPct
        val isChg = snap?.chg ?: telemetry.isCharging
        val tempC = snap?.tempC ?: telemetry.tempC
        val decision =
          DisplayRefreshPacer.computeTargetFps(
            context = appContext,
            userCap = floatingRigRepo.uiState.value.userFpsCap,
            tempC = tempC,
            batteryPct = batPct,
            isCharging = isChg,
            isScreenOn = true,
            isPaused = isPaused,
          )
        _floatingPacedFps.value = decision
        previewEmotionBlender.updateFromTelemetry(
          batteryPct = batPct,
          isCharging = isChg,
          tempC = tempC,
          petAction = petState.value.currentAction,
          isPaused = isPaused,
        )
        previewEmotionBlender.step(33L)
        packStateMachine.updateFromTelemetry(
          batteryPct = batPct,
          isCharging = isChg,
          tempC = tempC,
          petAction = petState.value.currentAction,
          isPaused = isPaused,
          isScreenOn = true,
        )
        packStateMachine.step(33L)
        kotlinx.coroutines.delay(33L)
      }
    }
    pulseSensors()
  }

  fun refreshPlacedWidgets() {
    widgetInstanceStore.syncWithAppWidgetManager(appContext)
  }

  fun selectTargetWidgetId(appWidgetId: Int?) {
    widgetInstanceStore.selectTargetWidget(appWidgetId)
  }

  fun refreshPermissions() {
    val updated = readPermissions()
    _permissions.value = updated
    if (updated.overlayGranted &&
      petStore.alwaysFloatEnabled.value &&
      !FloatingCharacterService.isRunning.value &&
      !EnvironmentMonitorService.isQuotaCooldownActive()
    ) {
      FloatingCharacterService.startIfPermitted(appContext)
    }
    refreshPlacedWidgets()
    refreshIntegrityChecks()
  }

  fun refreshIntegrityChecks() {
    _integrityReport.value = IntegritySelfCheck.run(appContext)
  }

  fun setPreviewViewMode(mode: PreviewViewMode) {
    petStore.setPreviewViewMode(mode)
  }

  fun toggleAlwaysFloat(enabled: Boolean) {
    petStore.setAlwaysFloatEnabled(enabled)
    if (enabled) {
      FloatingCharacterService.startIfPermitted(appContext)
    } else {
      FloatingCharacterService.stop(appContext)
    }
  }

  fun toggleHomeOnlyMode(enabled: Boolean) {
    petStore.setHomeOnlyMode(enabled)
  }

  fun toggleAutoStartOnBoot(enabled: Boolean) {
    petStore.setAutoStartOnBoot(enabled)
  }

  fun dismissStartupRecovery() {
    petStore.clearStartupRecoveryMessage()
  }

  fun completeOnboarding() {
    petStore.completeOnboarding()
  }

  fun resetOnboarding() {
    petStore.resetOnboarding()
  }

  fun setOtaUpdateChannel(channel: UpdateChannel) {
    updateManager.setChannel(channel)
  }

  fun checkForUpdates() {
    viewModelScope.launch {
      updateManager.checkForUpdates()
    }
  }

  fun downloadAndInstallUpdate(bypassMeteredGuard: Boolean = false) {
    viewModelScope.launch {
      updateManager.downloadAndInstallUpdate(bypassMeteredGuard = bypassMeteredGuard)
    }
  }

  fun cancelOtaDownload() {
    updateManager.cancelDownload()
  }

  fun dismissOtaMeteredPrompt() {
    updateManager.dismissMeteredPrompt()
  }

  fun setAllowMeteredDownloads(enabled: Boolean) {
    NetworkResiliencePolicy.setAllowMeteredDownloads(appContext, enabled)
  }

  fun openUpdateDialog() {
    updateManager.openUpdateDialog()
  }

  fun dismissUpdateDialog() {
    updateManager.dismissUpdateDialog()
  }

  fun onOtaAppResumed() {
    updateManager.onAppResumed()
  }

  fun setLogFilterMode(mode: LogFilterMode) {
    _logFilterMode.value = mode
  }

  fun setLogSearchQuery(query: String) {
    _logSearchQuery.value = query
  }

  fun toggleShowSystemNoise() {
    _showSystemNoise.value = !_showSystemNoise.value
  }

  fun toggleLogPause() {
    logcatManager.togglePaused()
  }

  fun clearLogcatLogs() {
    logcatManager.clearLogs(alsoClearPersistedErrors = true)
  }

  fun dismissPreviousCrashSummary() {
    logcatManager.dismissPreviousCrashSummary()
  }

  fun formatLogcatEntries(filtered: List<LogEntry>): String {
    return logcatManager.exportFormattedText(filtered)
  }

  fun formatRedactedLogcatReport(
    filtered: List<LogEntry>,
    modeLabel: String,
  ): String {
    return logcatManager.exportRedactedReport(
      filteredEntries = filtered,
      appVersion = otaUpdateState.value.currentVersion,
      modeLabel = modeLabel,
    )
  }

  fun toggleFavoritePet(petId: String) {
    petStore.toggleFavoritePet(petId)
  }

  fun toggleHapticFeedback(enabled: Boolean) {
    petStore.setHapticFeedbackEnabled(enabled)
  }

  fun toggleQuietHours(enabled: Boolean) {
    petStore.setQuietHoursEnabled(enabled)
  }

  fun setQuietHoursSchedule(startHour: Int, endHour: Int) {
    petStore.setQuietHoursSchedule(startHour, endHour)
  }

  fun isQuietHoursActiveNow(): Boolean = petStore.isQuietHoursActiveNow()

  fun getLauncherPolicyLabel(): String = LauncherRefreshPolicy.detectOemFamily().displayName

  fun triggerSelfHealNow() {
    val healed = WidgetSyncHelper.selfHealStalledWidgets(appContext, "MANUAL_REBIND")
    _launcherStatusMessage.value =
      if (healed) "Widgets rebound & synced (${LauncherRefreshPolicy.detectOemFamily().displayName})."
      else "No pinned widgets detected yet — pin a widget or preview here."
  }

  fun buildRedactedIssueReport(extraNote: String? = null): String {
    val modeLabel = logFilterMode.value.name
    val filtered =
      AppLogcatManager.filterEntries(
        entries = logcatEntries.value,
        mode = LogFilterMode.WARN_PLUS,
        searchQuery = "",
        suppressFrameworkNoise = true,
      )
    return logcatManager.buildRedactedCrashReport(
      filteredEntries = filtered,
      appVersion = otaUpdateState.value.currentVersion,
      modeLabel = modeLabel,
      previousCrashSummary = previousCrashSummary.value ?: startupRecoveryMessage.value,
      extraNote = extraNote,
    )
  }

  fun buildPrefilledGitHubIssueUrl(extraNote: String? = null): String {
    val modeLabel = logFilterMode.value.name
    val filtered =
      AppLogcatManager.filterEntries(
        entries = logcatEntries.value,
        mode = LogFilterMode.WARN_PLUS,
        searchQuery = "",
        suppressFrameworkNoise = true,
      )
    return logcatManager.buildPrefilledGitHubIssueUrl(
      filteredEntries = filtered,
      appVersion = otaUpdateState.value.currentVersion,
      modeLabel = modeLabel,
      previousCrashSummary = previousCrashSummary.value ?: startupRecoveryMessage.value,
      extraNote = extraNote,
    )
  }

  fun exportShareableThemesToUri(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val payload = petStore.exportShareableThemesJson()
          appContext.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(payload.toByteArray(Charsets.UTF_8))
            out.flush()
          } ?: error("Cannot open destination")
        }
      }.onSuccess {
        _shareableThemeStatusMessage.value = "Shareable themes JSON exported cleanly (no API keys included)."
      }.onFailure { err ->
        _shareableThemeStatusMessage.value = "Theme export failed: ${err.message ?: "I/O error"}"
      }
    }
  }

  fun importShareableThemesFromUri(uri: Uri) {
    viewModelScope.launch {
      val readRes =
        runCatching {
          withContext(Dispatchers.IO) {
            appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
              it.readText()
            } ?: error("Cannot read selected file")
          }
        }
      readRes.onSuccess { rawJson ->
        val importRes = petStore.importShareableThemesJson(rawJson)
        importRes.onSuccess { summary ->
          WidgetSyncHelper.syncEntireEcosystem(appContext, forceMorph = true, immediate = true)
          _shareableThemeStatusMessage.value =
            "Imported ${summary.favoriteCount} favorites + ${summary.restoredCustomCount} custom themes cleanly."
        }.onFailure { err ->
          _shareableThemeStatusMessage.value = "Invalid theme JSON: ${err.message ?: "parse error"}"
        }
      }.onFailure { err ->
        _shareableThemeStatusMessage.value = "Theme import failed: ${err.message ?: "read error"}"
      }
    }
  }

  fun hasPromptedRuntimePermissions(): Boolean = petStore.hasPromptedRuntimePermissions()

  fun markRuntimePermissionsPrompted() {
    petStore.markRuntimePermissionsPrompted()
  }

  fun saveQuickBackup() {
    val ok = petStore.saveQuickBackupSnapshot(otaUpdateState.value.channel.name)
    _backupStatusMessage.value =
      if (ok) "Snapshot saved locally (favorites + active themes, API keys excluded)."
      else "Could not write local snapshot."
  }

  fun restoreQuickBackup() {
    val result = petStore.restoreQuickBackupSnapshot()
    result.onSuccess { summary ->
      val channel =
        if (summary.otaChannel == UpdateChannel.INCLUDE_PRERELEASES.name) UpdateChannel.INCLUDE_PRERELEASES
        else UpdateChannel.STABLE_ONLY
      updateManager.setChannel(channel)
      WidgetSyncHelper.syncEntireEcosystem(appContext, immediate = true)
      _backupStatusMessage.value =
        "Restored ${summary.restoredFavoritesCount} favorites & active themes cleanly."
    }.onFailure { err ->
      _backupStatusMessage.value = "Restore failed: ${err.message ?: "no snapshot found"}"
    }
  }

  fun buildBackupJson(): String = petStore.exportBackupJson(otaUpdateState.value.channel.name)

  fun exportBackupToUri(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val payload = buildBackupJson()
          appContext.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(payload.toByteArray(Charsets.UTF_8))
            out.flush()
          } ?: error("Cannot open destination")
        }
      }.onSuccess {
        _backupStatusMessage.value = "Exported backup JSON cleanly (API keys excluded)."
      }.onFailure { err ->
        _backupStatusMessage.value = "Export failed: ${err.message ?: "I/O error"}"
      }
    }
  }

  fun importBackupFromUri(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        val raw =
          withContext(Dispatchers.IO) {
            appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
              it.readText()
            } ?: error("Cannot read selected file")
          }
        val summary = petStore.importBackupJson(raw).getOrThrow()
        val channel =
          if (summary.otaChannel == UpdateChannel.INCLUDE_PRERELEASES.name) UpdateChannel.INCLUDE_PRERELEASES
          else UpdateChannel.STABLE_ONLY
        updateManager.setChannel(channel)
        WidgetSyncHelper.syncEntireEcosystem(appContext, immediate = true)
        summary
      }.onSuccess { summary ->
        _backupStatusMessage.value =
          "Imported backup (${summary.restoredFavoritesCount} favorites, widget=${summary.widgetPetId})."
      }.onFailure { err ->
        _backupStatusMessage.value = "Import failed: ${err.message ?: "invalid JSON"}"
      }
    }
  }

  fun importFloatedRivPets(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      _isImportingFloatedPets.value = true
      val result = petStore.importFloatedRivFiles(appContext, uris)
      _floatedStoreStatusMessage.value = result.statusMessage
      _floatedStoreIsError.value = result.importedCount == 0 && result.rejectedCount > 0
      _isImportingFloatedPets.value = false
    }
  }

  fun importCustomSuitPhoto(
    uri: Uri,
    suitName: String,
    fxMode: PhotoFxMode,
    target: PetTarget,
  ) {
    if (_isImportingCustomSuit.value) return
    viewModelScope.launch {
      _isImportingCustomSuit.value = true
      try {
        val targetWidgetId = if (target == PetTarget.WIDGET) selectedTargetWidgetId.value else null
        val makeActiveTarget =
          when {
            target == PetTarget.FLOATED -> PetTarget.FLOATED
            target == PetTarget.WIDGET && targetWidgetId == null -> PetTarget.WIDGET
            else -> null
          }
        val imported =
          petStore.importCustomSuitPhoto(
            context = appContext,
            sourceUri = uri,
            suitName = suitName,
            fxMode = fxMode,
            makeActiveTarget = makeActiveTarget,
          )
        if (imported == null) {
          if (target == PetTarget.WIDGET) {
            _widgetStoreIsError.value = true
            _widgetStoreStatusMessage.value = "Could not process selected photo. Try a PNG/JPG image."
          } else {
            _floatedStoreIsError.value = true
            _floatedStoreStatusMessage.value = "Could not process selected photo. Try a PNG/JPG image."
          }
        } else {
          if (target == PetTarget.WIDGET) {
            if (targetWidgetId != null) {
              widgetInstanceStore.assignPetToWidget(targetWidgetId, imported.id)
              WidgetSyncHelper.updateSingleWidget(appContext, targetWidgetId)
              val label = widgetInstanceStore.getInstanceState(targetWidgetId)?.pillLabel() ?: "#$targetWidgetId"
              _widgetStoreIsError.value = false
              _widgetStoreStatusMessage.value =
                "Created ${imported.name} (${fxMode.label}) -> $label"
            } else {
              widgetInstanceStore.clearAllIndividualPetOverrides()
              WidgetSyncHelper.updateAllWidgets(appContext)
              _widgetStoreIsError.value = false
              _widgetStoreStatusMessage.value =
                "Created ${imported.name} (${fxMode.label}) & activated across widgets"
            }
          } else {
            _floatedStoreIsError.value = false
            _floatedStoreStatusMessage.value =
              "Created ${imported.name} (${fxMode.label}) & activated in Floated Stage"
          }
        }
      } catch (err: Throwable) {
        if (target == PetTarget.WIDGET) {
          _widgetStoreIsError.value = true
          _widgetStoreStatusMessage.value = "Photo import failed: ${err.message ?: "error"}"
        } else {
          _floatedStoreIsError.value = true
          _floatedStoreStatusMessage.value = "Photo import failed: ${err.message ?: "error"}"
        }
      } finally {
        _isImportingCustomSuit.value = false
      }
    }
  }

  fun selectWidgetPet(petId: String) {
    runCatching {
      val targetWidgetId = selectedTargetWidgetId.value
      if (targetWidgetId == null) {
        val chosen = petStore.selectWidgetPet(petId)
        widgetInstanceStore.clearAllIndividualPetOverrides()
        publishBuiltInInspection(
          chosen,
          if (chosen.neonSpec != null) "AiNeon6FrameRollingMorph" else "6FrameRollingMorph220ms",
        )
        coordinator.ensureMissingEmotionForCurrentState()
        _widgetStoreIsError.value = false
        _widgetStoreStatusMessage.value =
          "All widgets switched to ${chosen.name} (${chosen.bankFrameCount} banked frames)"
      } else {
        val chosen =
          petStore.widgetPets.value.firstOrNull { it.id == petId && !it.isRivPet }
            ?: petStore.fallbackWidgetToBuiltInCat("Unsupported widget pet.")
        widgetInstanceStore.assignPetToWidget(targetWidgetId, chosen.id)
        WidgetSyncHelper.updateSingleWidget(appContext, targetWidgetId)
        val label = widgetInstanceStore.getInstanceState(targetWidgetId)?.pillLabel() ?: "#$targetWidgetId"
        _widgetStoreIsError.value = false
        _widgetStoreStatusMessage.value = "Assigned ${chosen.name} to $label"
      }
    }.onFailure { err ->
      val fallback = petStore.fallbackWidgetToBuiltInCat("Recovered pet selection error.")
      _widgetStoreIsError.value = true
      _widgetStoreStatusMessage.value =
        "Reset to ${fallback.name}: ${err.message ?: "invalid pet"}"
    }
  }

  fun updateGeminiApiKey(apiKey: String) {
    petStore.setGeminiApiKey(apiKey)
    _byokUiState.value = _byokUiState.value.copy(geminiTestMessage = null, geminiTestSuccess = null)
  }

  fun updateGroqApiKey(apiKey: String) {
    petStore.setGroqApiKey(apiKey)
    _byokUiState.value = _byokUiState.value.copy(groqTestMessage = null, groqTestSuccess = null)
  }

  fun clearGeminiApiKey() {
    petStore.setGeminiApiKey("")
    _byokUiState.value =
      _byokUiState.value.copy(
        isTestingGemini = false,
        geminiTestMessage = "Gemini key cleared from local keystore.",
        geminiTestSuccess = null,
      )
  }

  fun clearGroqApiKey() {
    petStore.setGroqApiKey("")
    _byokUiState.value =
      _byokUiState.value.copy(
        isTestingGroq = false,
        groqTestMessage = "Groq key cleared from local keystore.",
        groqTestSuccess = null,
      )
  }

  fun testGeminiApiKey() {
    if (_byokUiState.value.isTestingGemini) return
    val key = petStore.getGeminiApiKey()
    viewModelScope.launch {
      _byokUiState.value =
        _byokUiState.value.copy(
          isTestingGemini = true,
          geminiTestMessage = "Testing Gemini key...",
          geminiTestSuccess = null,
        )
      val res = AiNeonPetGenerator.testGeminiApiKey(key)
      _byokUiState.value =
        _byokUiState.value.copy(
          isTestingGemini = false,
          geminiTestMessage = res.message,
          geminiTestSuccess = res.success,
        )
    }
  }

  fun testGroqApiKey() {
    if (_byokUiState.value.isTestingGroq) return
    val key = petStore.getGroqApiKey()
    viewModelScope.launch {
      _byokUiState.value =
        _byokUiState.value.copy(
          isTestingGroq = true,
          groqTestMessage = "Testing Groq key...",
          groqTestSuccess = null,
        )
      val res = AiNeonPetGenerator.testGroqApiKey(key)
      _byokUiState.value =
        _byokUiState.value.copy(
          isTestingGroq = false,
          groqTestMessage = res.message,
          groqTestSuccess = res.success,
        )
    }
  }

  fun updateAiApiKey(apiKey: String) {
    petStore.setAiApiKey(apiKey)
  }

  fun toggleAutoGenerateMissingEmotions(enabled: Boolean) {
    petStore.setAutoGenerateMissingEmotions(enabled)
    if (enabled) {
      coordinator.ensureMissingEmotionForCurrentState()
      _widgetStoreIsError.value = false
      _widgetStoreStatusMessage.value =
        if (!petStore.hasAnyAiApiKey()) {
          "Auto-generate missing emotions ON (add Gemini or Groq key above to activate)."
        } else {
          "Auto-generate missing emotions ON · checking bank..."
        }
    } else {
      _widgetStoreIsError.value = false
      _widgetStoreStatusMessage.value = "Auto-generate missing emotions OFF (local bank only)."
    }
  }

  fun generateAiNeonPet(prompt: String) {
    if (_isGeneratingAiPet.value) return
    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isBlank()) {
      _widgetStoreIsError.value = true
      _widgetStoreStatusMessage.value = "Enter text or emoji prompt (e.g. 🦊⚡ neon fox)."
      return
    }
    viewModelScope.launch {
      _isGeneratingAiPet.value = true
      _widgetStoreIsError.value = false
      _widgetStoreStatusMessage.value = "Generating 6-frame neon pet & emotion bank..."
      try {
        val online = NetworkResiliencePolicy.inspectConnection(appContext).isConnected
        val result =
          AiNeonPetGenerator.generateCustomNeonPet(
            prompt = cleanPrompt,
            geminiApiKey = petStore.getGeminiApiKey(),
            groqApiKey = petStore.getGroqApiKey(),
            isOnline = online,
          )
        val targetWidgetId = selectedTargetWidgetId.value
        val saved =
          petStore.saveAiNeonPet(
            result.spec,
            result.frames,
            makeActiveInWidget = targetWidgetId == null,
          )
        if (saved != null) {
          if (targetWidgetId != null) {
            widgetInstanceStore.assignPetToWidget(targetWidgetId, saved.id)
            WidgetSyncHelper.updateSingleWidget(appContext, targetWidgetId)
          }
          publishBuiltInInspection(saved, "AiNeon6FrameRollingMorph")
          val usedFallback = result.engineLabel.startsWith("LOCAL FALLBACK:")
          _widgetStoreIsError.value = usedFallback
          val targetSuffix =
            if (targetWidgetId != null) {
              val label = widgetInstanceStore.getInstanceState(targetWidgetId)?.pillLabel() ?: "#$targetWidgetId"
              " -> $label"
            } else {
              ""
            }
          _widgetStoreStatusMessage.value =
            "Generated ${saved.name} (${saved.bankFrameCount} banked · 6 widget$targetSuffix · ${result.engineLabel})"
        } else {
          _widgetStoreIsError.value = true
          _widgetStoreStatusMessage.value = "Failed to save generated neon pet to vault."
        }
      } catch (err: Throwable) {
        _widgetStoreIsError.value = true
        _widgetStoreStatusMessage.value = "AI generation failed safely: ${err.message ?: "error"}"
      } finally {
        _isGeneratingAiPet.value = false
      }
    }
  }

  fun selectFloatedPet(petId: String) {
    val chosen = petStore.selectFloatedPet(petId)
    if (chosen.isBuiltIn) {
      publishBuiltInInspection(chosen, "Floating260dpOverlay")
    }
    _floatedStoreIsError.value = false
    _floatedStoreStatusMessage.value = "Floated character switched to ${chosen.name}"
  }

  fun deletePetForTarget(petId: String, target: PetTarget) {
    val pool = if (target == PetTarget.WIDGET) widgetPets.value else floatedPets.value
    val targetName = pool.firstOrNull { it.id == petId }?.name ?: "pet"
    if (petStore.deletePetForTarget(petId, target)) {
      if (target == PetTarget.WIDGET) {
        _widgetStoreIsError.value = false
        _widgetStoreStatusMessage.value = "Removed $targetName from Widget Store."
      } else {
        _floatedStoreIsError.value = false
        _floatedStoreStatusMessage.value = "Removed $targetName from Floated Store."
      }
    }
  }

  private fun publishBuiltInInspection(pet: StoredPet, animationLabel: String) {
    coordinator.updateRiveInspection(
      RiveInspectionInfo(
        activePetId = pet.id,
        activePetName = pet.name,
        hasRiveResource = false,
        artboardName = "ProceduralCanvas",
        stateMachineName = "HomeostasisState",
        animationName = animationLabel,
        inputNames = listOf("energy", "heat", "mood", "tap", "poke", "eat"),
      ),
    )
  }

  fun hasCachedFloatedFrames(petId: String): Boolean = petStore.hasCachedFloatedFrames(petId)

  fun saveFloatedCapturedPngDataUrls(petId: String, dataUrls: List<String>) {
    viewModelScope.launch {
      petStore.saveFloatedCapturedPngDataUrls(petId, dataUrls)
    }
  }

  fun toggleRootSysfs(enabled: Boolean) {
    sysfsReader.setRootModeEnabled(enabled)
    pulseSensors()
  }

  fun downloadNeedleAndEngine(
    modelUrl: String,
    engineUrl: String,
    bypassMeteredGuard: Boolean = false,
  ) {
    viewModelScope.launch {
      modelManager.downloadAllAndDeploy(modelUrl, engineUrl, bypassMeteredGuard = bypassMeteredGuard)
      coordinator.refreshEngineLabel()
    }
  }

  fun cancelCactusDownload() {
    modelManager.cancelDownload()
  }

  fun dismissCactusMeteredPrompt() {
    modelManager.dismissMeteredPrompt()
  }

  fun restartAndTestDaemon() {
    if (_isTestingDaemon.value) return
    viewModelScope.launch {
      _isTestingDaemon.value = true
      coordinator.restartAndTestDaemon()
      modelManager.verifyReadiness()
      coordinator.refreshEngineLabel()
      _isTestingDaemon.value = false
    }
  }

  fun deleteCactusAssets() {
    viewModelScope.launch {
      modelManager.deleteAssets()
      coordinator.refreshEngineLabel()
    }
  }

  fun verifyCactusReadiness() {
    viewModelScope.launch {
      modelManager.verifyReadiness()
      coordinator.refreshEngineLabel()
    }
  }

  fun updateRiveInspection(info: RiveInspectionInfo) {
    coordinator.updateRiveInspection(info)
  }

  fun patHead() {
    previewEmotionBlender.submitTrigger(FloatingEmotionType.PAT, EmotionTriggerSource.GESTURE)
    packStateMachine.submitStateTrigger(FloatingPackStateKey.TAP_LEFT, persistent = false)
    coordinator.onHeadPat()
  }

  fun pokeBody() {
    previewEmotionBlender.submitTrigger(FloatingEmotionType.ALERT, EmotionTriggerSource.GESTURE)
    packStateMachine.submitStateTrigger(FloatingPackStateKey.TICKLE, persistent = false)
    coordinator.onBodyPoke()
  }

  fun feedPet() {
    previewEmotionBlender.submitTrigger(FloatingEmotionType.CHARGING, EmotionTriggerSource.GESTURE)
    packStateMachine.submitStateTrigger(FloatingPackStateKey.WORKING, persistent = false, eventAlias = "charging")
    coordinator.onFeed()
  }

  fun forceThink() {
    coordinator.onForceThink()
  }

  // --- Dedicated Floating Store Actions (completely isolated from Widget Store) ---

  fun activateFloatingRig(rigId: String) {
    floatingRigRepo.activateRig(rigId)
  }

  fun removeFloatingRig(rigId: String) {
    floatingRigRepo.removeRig(rigId)
  }

  fun downloadFloatingRig(rigId: String, bypassMeteredGuard: Boolean = false) {
    viewModelScope.launch {
      floatingRigRepo.downloadAndInstallCatalogRig(rigId, bypassMeteredGuard = bypassMeteredGuard)
    }
  }

  fun cancelFloatingRigDownload(rigId: String) {
    floatingRigRepo.cancelDownload(rigId)
  }

  fun dismissFloatingMeteredPrompt() {
    floatingRigRepo.dismissMeteredPrompt()
  }

  fun dismissFloatingDiagnostic() {
    floatingRigRepo.dismissDiagnostic()
  }

  fun setFloatingUserFpsCap(cap: FloatingFpsCap) {
    floatingRigRepo.setUserFpsCap(cap)
    val snap = lastSnapshot.value
    val telemetry = sysfsTelemetry.value
    _floatingPacedFps.value =
      DisplayRefreshPacer.computeTargetFps(
        context = appContext,
        userCap = cap,
        tempC = snap?.tempC ?: telemetry.tempC,
        batteryPct = snap?.bat ?: petState.value.energyPct,
        isCharging = snap?.chg ?: telemetry.isCharging,
        isScreenOn = true,
        isPaused = false,
      )
  }

  fun importUniversalFloatingRigs(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      floatingRigRepo.importUniversalRigUris(appContext, uris)
    }
  }

  fun importFloatingPackFolder(treeUri: Uri) {
    viewModelScope.launch {
      floatingRigRepo.importPackFolderTreeUri(appContext, treeUri)
    }
  }

  fun triggerFloatingPackState(stateKey: FloatingPackStateKey) {
    val persistent =
      stateKey == FloatingPackStateKey.IDLE ||
        stateKey == FloatingPackStateKey.WALK ||
        stateKey == FloatingPackStateKey.WORKING ||
        stateKey == FloatingPackStateKey.SLEEPING
    if (stateKey == FloatingPackStateKey.SLEEPING) {
      previewEmotionBlender.submitTrigger(FloatingEmotionType.SLEEP, EmotionTriggerSource.TEST_BAR)
    } else {
      previewEmotionBlender.submitTrigger(stateKey.livingPetEmotion, EmotionTriggerSource.TEST_BAR)
    }
    packStateMachine.submitStateTrigger(stateKey, persistent = persistent)
  }

  fun triggerFloatingEmotionTest(emotion: FloatingEmotionType) {
    if (emotion == FloatingEmotionType.PAUSED) {
      previewEmotionBlender.submitTrigger(FloatingEmotionType.PAUSED, EmotionTriggerSource.TEST_BAR, ttlMs = 3_500L)
      packStateMachine.submitStateTrigger(FloatingPackStateKey.SLEEPING, persistent = false, eventAlias = "paused")
    } else {
      previewEmotionBlender.submitTrigger(emotion, EmotionTriggerSource.TEST_BAR)
      val mapped =
        FloatingPackStateKey.fromEmotionBlend(
          EmotionBlendOutput(targetEmotion = emotion),
          preferWalkOnIdle = true,
        )
      packStateMachine.submitStateTrigger(mapped, persistent = true)
    }
  }

  fun reportFloatingRenderFailure(rigId: String, reason: String) {
    floatingRigRepo.reportRenderFailureAndFallback(rigId, reason)
  }

  fun simulateHeat43C() {
    val sim =
      EnvironmentSnapshot(
        hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        lux = 320f,
        bat = 52,
        chg = false,
        chargeWatts = 0f,
        tempC = 43.2f,
        scrMin = 38,
        appCat = "GAME",
        steps1h = 12,
        idleMin = 0,
        prevMood = petState.value.currentAction.name,
      )
    coordinator.onForceThink(sim)
  }

  fun simulateCharge92W() {
    val sim =
      EnvironmentSnapshot(
        hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        lux = 180f,
        bat = 41,
        chg = true,
        chargeWatts = 92.4f,
        tempC = 36.4f,
        scrMin = 4,
        appCat = "LIVING_PET",
        steps1h = 40,
        idleMin = 0,
        prevMood = petState.value.currentAction.name,
      )
    coordinator.onForceThink(sim)
  }

  fun simulateNightSleep() {
    val sim =
      EnvironmentSnapshot(
        hr = 2,
        lux = 2.0f,
        bat = 26,
        chg = false,
        chargeWatts = 0f,
        tempC = 28.5f,
        scrMin = 0,
        appCat = "SYSTEM",
        steps1h = 0,
        idleMin = 42,
        prevMood = petState.value.currentAction.name,
      )
    coordinator.onForceThink(sim)
  }

  fun runConsolidationNow() {
    SleepConsolidationWorker.runNowForDebug(appContext)
  }

  fun pulseSensors() {
    viewModelScope.launch {
      val telemetry = sysfsReader.readTelemetry()
      val stickyReading =
        com.manas.livingpet.sensors.BatteryTelemetryReader.readSticky(appContext)
      val batPct = stickyReading?.batteryPct ?: 80
      val isCharging = stickyReading?.isCharging ?: telemetry.isCharging
      val watts = if (isCharging) telemetry.chargeWatts else 0f
      val tempC = stickyReading?.tempC ?: telemetry.tempC

      val prev = coordinator.lastSnapshot.value
      val snapshot =
        EnvironmentSnapshot(
          hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
          lux = prev?.lux ?: 140f,
          bat = batPct,
          chg = isCharging,
          chargeWatts = watts,
          tempC = tempC,
          scrMin = prev?.scrMin ?: 2,
          appCat = prev?.appCat ?: "LIVING_PET",
          steps1h = prev?.steps1h ?: 0,
          idleMin = 0,
          prevMood = coordinator.petState.value.currentAction.name,
        )

      coordinator.onEnvironmentSnapshot(snapshot, isExplicitUserAction = true)
      NetworkResiliencePolicy.drainOfflineQueueIfOnline(appContext)
      WidgetSyncHelper.syncEntireEcosystem(appContext)
      if (EnvironmentMonitorService.isRunning.value) {
        runCatching { EnvironmentMonitorService.pulseNow(appContext) }
      }
    }
  }

  fun toggleService() {
    if (EnvironmentMonitorService.isRunning.value) {
      EnvironmentMonitorService.stop(appContext, userInitiated = true)
    } else {
      EnvironmentMonitorService.start(appContext, userInitiated = true)
    }
  }

  private fun readPermissions(): PermissionStatus {
    val usageGranted =
      runCatching {
        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        val usageMode =
          appOps?.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName,
          )
        usageMode == AppOpsManager.MODE_ALLOWED
      }.getOrDefault(false)

    val activityGranted =
      runCatching {
        ContextCompat.checkSelfPermission(
          appContext,
          Manifest.permission.ACTIVITY_RECOGNITION,
        ) == PackageManager.PERMISSION_GRANTED
      }.getOrDefault(false)

    val notifGranted =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching {
          ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS,
          ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
      } else {
        true
      }

    val batteryUnrestricted =
      runCatching {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(appContext.packageName) ?: false
      }.getOrDefault(false)

    val overlayGranted =
      runCatching { Settings.canDrawOverlays(appContext) }.getOrDefault(false)

    return PermissionStatus(
      usageStatsGranted = usageGranted,
      activityRecognitionGranted = activityGranted,
      notificationsGranted = notifGranted,
      batteryUnrestricted = batteryUnrestricted,
      overlayGranted = overlayGranted,
    )
  }
}
