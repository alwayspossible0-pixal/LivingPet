/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / Dual-Mode Preview & Theme Navigation
 */
package com.manas.livingpet.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.brain.RiveInspectionInfo
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.GlobalPetSyncState
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.PetTarget
import com.manas.livingpet.core.PhotoFxMode
import com.manas.livingpet.core.PreviewViewMode
import com.manas.livingpet.core.SysfsTelemetry
import com.manas.livingpet.floating.BrambleStateKey
import com.manas.livingpet.floating.EmotionBlendOutput
import com.manas.livingpet.floating.FloatingEmotionType
import com.manas.livingpet.floating.FloatingFpsCap
import com.manas.livingpet.floating.FloatingPackStateKey
import com.manas.livingpet.floating.FloatingRigDiagnostic
import com.manas.livingpet.floating.FloatingRigEntry
import com.manas.livingpet.floating.FloatingRigFormat
import com.manas.livingpet.floating.FloatingRigRepository
import com.manas.livingpet.floating.FloatingRigUnifiedStage
import com.manas.livingpet.floating.PackStateMachineOutput
import com.manas.livingpet.floating.PacedFpsDecision
import com.manas.livingpet.store.StoredPet
import com.manas.livingpet.widget.WidgetInstanceState
import com.manas.livingpet.ui.theme.AmberGlow
import com.manas.livingpet.ui.theme.AmoledBlack
import com.manas.livingpet.ui.theme.CrimsonGlow
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.GlassBorder
import com.manas.livingpet.ui.theme.GlassBorderSubtle
import com.manas.livingpet.ui.theme.GlassSurface
import com.manas.livingpet.ui.theme.GlassSurfaceElevated
import com.manas.livingpet.ui.theme.MintGlow
import com.manas.livingpet.ui.theme.TextMuted
import com.manas.livingpet.ui.theme.TextPrimary
import com.manas.livingpet.ui.theme.TextSecondary

@Composable
fun PetPreviewTab(
  previewViewMode: PreviewViewMode,
  petState: PetStateVector,
  globalSyncState: GlobalPetSyncState = GlobalPetSyncState(),
  snapshot: EnvironmentSnapshot?,
  telemetry: SysfsTelemetry,
  activeReaction: PetReactionEffect,
  rootModeEnabled: Boolean,
  widgetPets: List<StoredPet>,
  floatedPets: List<StoredPet>,
  widgetActivePet: StoredPet,
  floatedActivePet: StoredPet,
  widgetInstances: List<WidgetInstanceState> = emptyList(),
  selectedTargetWidgetId: Int? = null,
  widgetStoreStatus: String?,
  widgetStoreIsError: Boolean,
  startupRecoveryMessage: String?,
  floatedStoreStatus: String?,
  floatedStoreIsError: Boolean,
  isImportingFloatedPets: Boolean,
  isImportingCustomSuit: Boolean = false,
  alwaysFloatEnabled: Boolean,
  homeOnlyMode: Boolean,
  autoStartOnBoot: Boolean,
  overlayGranted: Boolean,
  floatingServiceRunning: Boolean,
  geminiApiKey: String,
  groqApiKey: String,
  autoGenerateMissingEmotions: Boolean,
  isGeneratingAiPet: Boolean,
  rollingStepStatus: String,
  rollingWindowFrames: List<android.graphics.Bitmap>,
  rollingWindowPetId: String?,
  moodColor: Color,
  favoritePetIds: Set<String> = emptySet(),
  habitMemorySnapshot: com.manas.livingpet.memory.HabitMemorySnapshot = com.manas.livingpet.memory.HabitMemorySnapshot(),
  hapticFeedbackEnabled: Boolean = true,
  isQuietHoursActive: Boolean = false,
  previousCrashSummary: String? = null,
  onCopyRedactedCrashLog: () -> Unit = {},
  onReportGitHubIssue: () -> Unit = {},
  openThemeTarget: PetTarget? = null,
  onOpenThemeStore: (PetTarget) -> Unit = {},
  onCloseThemeStore: () -> Unit = {},
  onNavigateToThemesTab: () -> Unit = {},
  onSelectPreviewMode: (PreviewViewMode) -> Unit,
  onSelectTargetWidget: (Int?) -> Unit = {},
  onDismissStartupRecovery: () -> Unit,
  onRiveInspected: (RiveInspectionInfo) -> Unit,
  hasCachedFloatedFrames: (String) -> Boolean,
  onCapturedFloatedPngDataUrls: (String, List<String>) -> Unit,
  onUploadFloatedUris: (List<Uri>) -> Unit,
  onImportCustomSuitPhoto: (Uri, String, PhotoFxMode, PetTarget) -> Unit = { _, _, _, _ -> },
  onSelectWidgetPet: (String) -> Unit,
  onSelectFloatedPet: (String) -> Unit,
  onToggleFavoritePet: (String) -> Unit = {},
  onDeleteWidgetPet: (String) -> Unit,
  onDeleteFloatedPet: (String) -> Unit,
  onUpdateGeminiApiKey: (String) -> Unit,
  onUpdateGroqApiKey: (String) -> Unit,
  onToggleAutoGenerateEmotions: (Boolean) -> Unit,
  onGenerateAiNeonPet: (String) -> Unit,
  onPatHead: () -> Unit,
  onPokeBody: () -> Unit,
  onFeed: () -> Unit,
  onThink: () -> Unit,
  onSimHeat: () -> Unit = {},
  onSimCharge: () -> Unit = {},
  onSimNight: () -> Unit = {},
  onLivePulse: () -> Unit = {},
  onToggleRoot: (Boolean) -> Unit,
  onToggleAlwaysFloat: (Boolean) -> Unit,
  onToggleHomeOnlyMode: (Boolean) -> Unit,
  onToggleAutoStartOnBoot: (Boolean) -> Unit,
  onRequestOverlayPermission: () -> Unit,
  onPinWidget: () -> Unit,
  onPinTransparentWidget: () -> Unit = {},
  onPinLargeTransparentWidget: () -> Unit = {},
  onPinTransparent6x5Widget: () -> Unit = {},
  onPinAutoResizeWidget: () -> Unit = {},
  onShowLauncherGuide: () -> Unit = {},
  activeFloatingRig: FloatingRigEntry? = null,
  floatingBlendOutput: EmotionBlendOutput = EmotionBlendOutput(),
  floatingPacedFps: PacedFpsDecision =
    PacedFpsDecision(
      displayMaxHz = 120,
      userCap = FloatingFpsCap.AUTO_120,
      targetFps = 120,
      frameIntervalNs = 1_000_000_000L / 120L,
      isPaused = false,
      throttleReason = "120Hz ready",
      badgeLabel = "120 FPS",
    ),
  floatingDiagnostic: FloatingRigDiagnostic? = null,
  floatingPackOutput: PackStateMachineOutput? = null,
  onOpenFloatingStore: () -> Unit = {},
  onTriggerFloatingEmotion: (FloatingEmotionType) -> Unit = {},
  onTriggerFloatingPackState: (FloatingPackStateKey) -> Unit = {},
  onDismissFloatingDiagnostic: () -> Unit = {},
  onFloatingRenderFailure: (String, String) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    PreviewModeSegmentedSwitcher(
      selectedMode = previewViewMode,
      moodColor = moodColor,
      onSelectMode = { mode ->
        onCloseThemeStore()
        onSelectPreviewMode(mode)
      },
    )

    when (previewViewMode) {
      PreviewViewMode.WIDGET -> {
        WidgetPreviewModeSection(
          isThemeStoreOpen = openThemeTarget == PetTarget.WIDGET,
          onOpenThemeStore = { onOpenThemeStore(PetTarget.WIDGET) },
          onCloseThemeStore = onCloseThemeStore,
          onNavigateToThemesTab = onNavigateToThemesTab,
          petState = petState,
          globalSyncState = globalSyncState,
          snapshot = snapshot,
          telemetry = telemetry,
          activeReaction = activeReaction,
          rootModeEnabled = rootModeEnabled,
          widgetActivePet = widgetActivePet,
          widgetPets = widgetPets,
          favoritePetIds = favoritePetIds,
          widgetInstances = widgetInstances,
          selectedTargetWidgetId = selectedTargetWidgetId,
          widgetStoreStatus = widgetStoreStatus,
          widgetStoreIsError = widgetStoreIsError,
          startupRecoveryMessage = startupRecoveryMessage,
          geminiApiKey = geminiApiKey,
          groqApiKey = groqApiKey,
          autoGenerateMissingEmotions = autoGenerateMissingEmotions,
          isGeneratingAiPet = isGeneratingAiPet,
          isImportingCustomSuit = isImportingCustomSuit,
          rollingStepStatus = rollingStepStatus,
          rollingWindowFrames = rollingWindowFrames,
          rollingWindowPetId = rollingWindowPetId,
          moodColor = moodColor,
          habitMemorySnapshot = habitMemorySnapshot,
          hapticFeedbackEnabled = hapticFeedbackEnabled,
          isQuietHoursActive = isQuietHoursActive,
          previousCrashSummary = previousCrashSummary,
          onCopyRedactedCrashLog = onCopyRedactedCrashLog,
          onReportGitHubIssue = onReportGitHubIssue,
          onSelectTargetWidget = onSelectTargetWidget,
          onDismissStartupRecovery = onDismissStartupRecovery,
          onImportCustomSuitPhoto = { uri, name, mode ->
            onImportCustomSuitPhoto(uri, name, mode, PetTarget.WIDGET)
          },
          onSelectWidgetPet = onSelectWidgetPet,
          onToggleFavoritePet = onToggleFavoritePet,
          onDeleteWidgetPet = onDeleteWidgetPet,
          onUpdateGeminiApiKey = onUpdateGeminiApiKey,
          onUpdateGroqApiKey = onUpdateGroqApiKey,
          onToggleAutoGenerateEmotions = onToggleAutoGenerateEmotions,
          onGenerateAiNeonPet = onGenerateAiNeonPet,
          onPatHead = onPatHead,
          onPokeBody = onPokeBody,
          onFeed = onFeed,
          onThink = onThink,
          onToggleRoot = onToggleRoot,
          onPinWidget = onPinWidget,
          onPinTransparentWidget = onPinTransparentWidget,
          onPinLargeTransparentWidget = onPinLargeTransparentWidget,
          onPinTransparent6x5Widget = onPinTransparent6x5Widget,
          onPinAutoResizeWidget = onPinAutoResizeWidget,
          onShowLauncherGuide = onShowLauncherGuide,
        )
      }

      PreviewViewMode.FLOATED -> {
        FloatedPreviewModeSection(
          isThemeStoreOpen = openThemeTarget == PetTarget.FLOATED,
          onOpenThemeStore = { onOpenThemeStore(PetTarget.FLOATED) },
          onCloseThemeStore = onCloseThemeStore,
          petState = petState,
          snapshot = snapshot,
          telemetry = telemetry,
          activeReaction = activeReaction,
          floatedActivePet = floatedActivePet,
          floatedPets = floatedPets,
          favoritePetIds = favoritePetIds,
          hapticFeedbackEnabled = hapticFeedbackEnabled,
          isQuietHoursActive = isQuietHoursActive,
          floatedStoreStatus = floatedStoreStatus,
          floatedStoreIsError = floatedStoreIsError,
          isImportingFloatedPets = isImportingFloatedPets,
          isImportingCustomSuit = isImportingCustomSuit,
          alwaysFloatEnabled = alwaysFloatEnabled,
          homeOnlyMode = homeOnlyMode,
          autoStartOnBoot = autoStartOnBoot,
          overlayGranted = overlayGranted,
          floatingServiceRunning = floatingServiceRunning,
          moodColor = moodColor,
          hasCachedFloatedFrames = hasCachedFloatedFrames,
          onRiveInspected = onRiveInspected,
          onCapturedFloatedPngDataUrls = onCapturedFloatedPngDataUrls,
          onUploadFloatedUris = onUploadFloatedUris,
          onImportCustomSuitPhoto = { uri, name, mode ->
            onImportCustomSuitPhoto(uri, name, mode, PetTarget.FLOATED)
          },
          onSelectFloatedPet = onSelectFloatedPet,
          onToggleFavoritePet = onToggleFavoritePet,
          onDeleteFloatedPet = onDeleteFloatedPet,
          onPatHead = onPatHead,
          onPokeBody = onPokeBody,
          onToggleAlwaysFloat = onToggleAlwaysFloat,
          onToggleHomeOnlyMode = onToggleHomeOnlyMode,
          onToggleAutoStartOnBoot = onToggleAutoStartOnBoot,
          onRequestOverlayPermission = onRequestOverlayPermission,
          activeFloatingRig = activeFloatingRig,
          floatingBlendOutput = floatingBlendOutput,
          floatingPacedFps = floatingPacedFps,
          floatingDiagnostic = floatingDiagnostic,
          floatingPackOutput = floatingPackOutput,
          onOpenFloatingStore = onOpenFloatingStore,
          onTriggerFloatingEmotion = onTriggerFloatingEmotion,
          onTriggerFloatingPackState = onTriggerFloatingPackState,
          onDismissFloatingDiagnostic = onDismissFloatingDiagnostic,
          onFloatingRenderFailure = onFloatingRenderFailure,
        )
      }
    }
  }
}

@Composable
private fun PreviewModeSegmentedSwitcher(
  selectedMode: PreviewViewMode,
  moodColor: Color,
  onSelectMode: (PreviewViewMode) -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(GlassSurface)
        .border(1.dp, GlassBorderSubtle, RoundedCornerShape(18.dp))
        .padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    ModeSwitchSegment(
      label = stringResource(R.string.mode_widget),
      icon = Icons.Filled.Widgets,
      selected = selectedMode == PreviewViewMode.WIDGET,
      accent = moodColor,
      testTag = "mode_tab_widget",
      modifier = Modifier.weight(1f),
      onClick = { onSelectMode(PreviewViewMode.WIDGET) },
    )
    ModeSwitchSegment(
      label = stringResource(R.string.mode_floated),
      icon = Icons.AutoMirrored.Filled.OpenInNew,
      selected = selectedMode == PreviewViewMode.FLOATED,
      accent = moodColor,
      testTag = "mode_tab_floated",
      modifier = Modifier.weight(1f),
      onClick = { onSelectMode(PreviewViewMode.FLOATED) },
    )
  }
}

@Composable
private fun ModeSwitchSegment(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  accent: Color,
  testTag: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    modifier = modifier.minimumInteractiveComponentSize().testTag(testTag),
    shape = RoundedCornerShape(14.dp),
    color = if (selected) accent.copy(alpha = 0.18f) else Color.Transparent,
    border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.7f)) else null,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) accent else TextSecondary,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) accent else TextSecondary,
        maxLines = 1,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.WidgetPreviewModeSection(
  isThemeStoreOpen: Boolean,
  onOpenThemeStore: () -> Unit,
  onCloseThemeStore: () -> Unit,
  onNavigateToThemesTab: () -> Unit,
  petState: PetStateVector,
  globalSyncState: GlobalPetSyncState,
  snapshot: EnvironmentSnapshot?,
  telemetry: SysfsTelemetry,
  activeReaction: PetReactionEffect,
  rootModeEnabled: Boolean,
  widgetActivePet: StoredPet,
  widgetPets: List<StoredPet>,
  favoritePetIds: Set<String>,
  widgetInstances: List<WidgetInstanceState>,
  selectedTargetWidgetId: Int?,
  widgetStoreStatus: String?,
  widgetStoreIsError: Boolean,
  startupRecoveryMessage: String?,
  geminiApiKey: String,
  groqApiKey: String,
  autoGenerateMissingEmotions: Boolean,
  isGeneratingAiPet: Boolean,
  isImportingCustomSuit: Boolean = false,
  rollingStepStatus: String,
  rollingWindowFrames: List<android.graphics.Bitmap>,
  rollingWindowPetId: String?,
  moodColor: Color,
  habitMemorySnapshot: com.manas.livingpet.memory.HabitMemorySnapshot,
  hapticFeedbackEnabled: Boolean,
  isQuietHoursActive: Boolean,
  previousCrashSummary: String?,
  onCopyRedactedCrashLog: () -> Unit,
  onReportGitHubIssue: () -> Unit,
  onSelectTargetWidget: (Int?) -> Unit,
  onDismissStartupRecovery: () -> Unit,
  onImportCustomSuitPhoto: (Uri, String, PhotoFxMode) -> Unit = { _, _, _ -> },
  onSelectWidgetPet: (String) -> Unit,
  onToggleFavoritePet: (String) -> Unit,
  onDeleteWidgetPet: (String) -> Unit,
  onUpdateGeminiApiKey: (String) -> Unit,
  onUpdateGroqApiKey: (String) -> Unit,
  onToggleAutoGenerateEmotions: (Boolean) -> Unit,
  onGenerateAiNeonPet: (String) -> Unit,
  onPatHead: () -> Unit,
  onPokeBody: () -> Unit,
  onFeed: () -> Unit,
  onThink: () -> Unit,
  onToggleRoot: (Boolean) -> Unit,
  onPinWidget: () -> Unit,
  onPinTransparentWidget: () -> Unit,
  onPinLargeTransparentWidget: () -> Unit,
  onPinTransparent6x5Widget: () -> Unit,
  onPinAutoResizeWidget: () -> Unit,
  onShowLauncherGuide: () -> Unit,
) {
  val haptics = LocalHapticFeedback.current
  val selectedWidgetInstance =
    remember(widgetInstances, selectedTargetWidgetId) {
      if (selectedTargetWidgetId == null) null
      else widgetInstances.firstOrNull { it.appWidgetId == selectedTargetWidgetId }
    }
  val effectiveWidgetActivePet =
    remember(widgetActivePet, widgetPets, selectedWidgetInstance) {
      val overrideId = selectedWidgetInstance?.petId
      if (!overrideId.isNullOrBlank()) {
        widgetPets.firstOrNull { it.id == overrideId } ?: widgetActivePet
      } else {
        widgetActivePet
      }
    }

  BackHandler(enabled = isThemeStoreOpen) {
    onCloseThemeStore()
  }

  if (isThemeStoreOpen) {
    ThemeBackHeaderButton(
      label = stringResource(R.string.btn_back_widget_preview),
      accent = moodColor,
      testTag = "btn_back_widget_preview",
      onClick = onCloseThemeStore,
    )
    IsolatedPetStoreSection(
      target = PetTarget.WIDGET,
      pets = widgetPets,
      activePet = effectiveWidgetActivePet,
      favoritePetIds = favoritePetIds,
      petState = petState,
      statusMessage = widgetStoreStatus,
      isErrorStatus = widgetStoreIsError,
      isImporting = false,
      isImportingCustomSuit = isImportingCustomSuit,
      moodColor = moodColor,
      hasCachedFloatedFrames = { false },
      onRiveInspected = {},
      onCapturedFloatedPngDataUrls = { _, _ -> },
      onUploadUris = {},
      onImportCustomSuitPhoto = onImportCustomSuitPhoto,
      onSelectPet = onSelectWidgetPet,
      onToggleFavoritePet = onToggleFavoritePet,
      onDeletePet = onDeleteWidgetPet,
      geminiApiKey = geminiApiKey,
      groqApiKey = groqApiKey,
      autoGenerateMissingEmotions = autoGenerateMissingEmotions,
      isGeneratingAiPet = isGeneratingAiPet,
      onUpdateGeminiApiKey = onUpdateGeminiApiKey,
      onUpdateGroqApiKey = onUpdateGroqApiKey,
      onToggleAutoGenerateEmotions = onToggleAutoGenerateEmotions,
      onGenerateAiNeonPet = onGenerateAiNeonPet,
      widgetInstances = widgetInstances,
      selectedTargetWidgetId = selectedTargetWidgetId,
      onSelectTargetWidget = onSelectTargetWidget,
      modifier = Modifier.weight(1f),
    )
    return
  }

  if (!startupRecoveryMessage.isNullOrBlank()) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(AmberGlow.copy(alpha = 0.14f))
          .border(1.dp, AmberGlow.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
          .clickable { onDismissStartupRecovery() }
          .padding(12.dp)
          .testTag("banner_startup_crash_recovery"),
    ) {
      Text(
        text = "$startupRecoveryMessage (Tap to dismiss)",
        style = MaterialTheme.typography.labelSmall,
        color = AmberGlow,
      )
    }
  }

  var moreWidgetSizesExpanded by rememberSaveable { mutableStateOf(false) }

  // Clean Widget Preview Window
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .background(Color(0xE00C1322))
        .border(1.dp, moodColor.copy(alpha = 0.50f), RoundedCornerShape(24.dp))
        .padding(14.dp)
        .testTag("window_widget_preview"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = effectiveWidgetActivePet.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Text(
          text = rollingStepStatus,
          style = MaterialTheme.typography.labelSmall,
          color = moodColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("widget_rolling_status"),
        )
      }

      Spacer(modifier = Modifier.height(6.dp))

      Box(
        modifier = Modifier.fillMaxWidth().height(188.dp).clipToBounds(),
        contentAlignment = Alignment.Center,
      ) {
        val safeWidgetPet =
          if (effectiveWidgetActivePet.isRivPet) com.manas.livingpet.store.PetStoreManager.BUILT_IN_CYBER_CAT
          else effectiveWidgetActivePet
        val liveWindowForPreview =
          if (rollingWindowPetId == safeWidgetPet.id &&
            rollingWindowFrames.size == safeWidgetPet.widgetFrameCount
          ) {
            rollingWindowFrames
          } else {
            null
          }
        ProceduralPetView(
          petState = petState,
          activeReaction = activeReaction,
          transparentBackground = false,
          petId = safeWidgetPet.id,
          frameCount = safeWidgetPet.widgetFrameCount,
          neonSpec = safeWidgetPet.neonSpec,
          overrideFrames = liveWindowForPreview,
          tempC = snapshot?.tempC ?: telemetry.tempC,
          isQuietHoursDim = isQuietHoursActive,
          modifier = Modifier.size(164.dp),
        )

        Column(modifier = Modifier.fillMaxSize()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .weight(1f)
                .testTag("zone_head_pat")
                .clickable {
                  if (hapticFeedbackEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  }
                  onPatHead()
                },
          )
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .weight(1f)
                .testTag("zone_body_poke")
                .clickable {
                  if (hapticFeedbackEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  }
                  onPokeBody()
                },
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Minimal single status line + quick interact actions
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GlassSurfaceElevated)
            .border(1.dp, GlassBorderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          val nowMs = System.currentTimeMillis()
          val moodTitle =
            if (globalSyncState.isReactionActive(nowMs)) {
              globalSyncState.effectiveEmotion(nowMs)
            } else {
              when (activeReaction) {
                PetReactionEffect.HEAD_PAT -> "PURR"
                PetReactionEffect.BODY_POKE -> "BOING"
                PetReactionEffect.FEED -> "NOM"
                PetReactionEffect.NONE -> petState.currentAction.name
              }
            }
          val isChg = snapshot?.chg == true || telemetry.isCharging
          val batVal = snapshot?.bat ?: petState.energyPct
          val tempVal = snapshot?.tempC ?: telemetry.tempC
          val vitals =
            if (isChg) {
              String.format(Locale.US, "%s · %d%% Charging · %.0f°C", moodTitle, batVal, tempVal)
            } else {
              String.format(Locale.US, "%s · %d%% · %.0f°C", moodTitle, batVal, tempVal)
            }
          Text(
            text = vitals,
            style = MaterialTheme.typography.labelSmall,
            color = if (isChg) CyanGlow else moodColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = petState.statusLine,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        IconButton(
          onClick = {
            if (hapticFeedbackEnabled) {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            onFeed()
          },
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(12.dp))
              .background(GlassSurface)
              .border(1.dp, AmberGlow.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
              .testTag("btn_feed_pet"),
        ) {
          Icon(
            imageVector = Icons.Filled.Bolt,
            contentDescription = stringResource(R.string.btn_feed_pet),
            tint = AmberGlow,
          )
        }

        Spacer(modifier = Modifier.width(6.dp))

        IconButton(
          onClick = {
            if (hapticFeedbackEnabled) {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onThink()
          },
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(12.dp))
              .background(GlassSurface)
              .border(1.dp, CyanGlow.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
              .testTag("btn_think_pet"),
        ) {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = stringResource(R.string.widget_tap_refresh_desc),
            tint = CyanGlow,
          )
        }
      }

      if (widgetInstances.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        WidgetTargetSelectorRow(
          instances = widgetInstances,
          selectedTargetWidgetId = selectedTargetWidgetId,
          accent = moodColor,
          onSelectTargetWidget = onSelectTargetWidget,
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Primary Pin CTA
      Button(
        onClick = onPinTransparentWidget,
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("btn_pin_widget"),
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = CyanGlow,
            contentColor = AmoledBlack,
          ),
      ) {
        Icon(Icons.Filled.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Pin Widget to Home Screen",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onNavigateToThemesTab,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_browse_themes_from_home"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
          border = BorderStroke(1.dp, moodColor.copy(alpha = 0.55f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = moodColor),
        ) {
          Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Browse Themes",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = { moreWidgetSizesExpanded = !moreWidgetSizesExpanded },
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_toggle_more_widget_sizes"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
          border = BorderStroke(1.dp, GlassBorderSubtle),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
        ) {
          Text(
            text = if (moreWidgetSizesExpanded) "Hide Sizes" else "More Sizes",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (moreWidgetSizesExpanded) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedButton(
            onClick = onPinWidget,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_pin_habitat_widget"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
          ) {
            Text(
              text = stringResource(R.string.btn_pin_widget_habitat),
              style = MaterialTheme.typography.labelSmall,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          OutlinedButton(
            onClick = onPinLargeTransparentWidget,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_pin_transparent_3x3_widget"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow),
          ) {
            Text(
              text = stringResource(R.string.btn_pin_widget_transparent_3x3),
              style = MaterialTheme.typography.labelSmall,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedButton(
            onClick = onPinTransparent6x5Widget,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_pin_transparent_6x5_widget"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            border = BorderStroke(1.dp, CrimsonGlow.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonGlow),
          ) {
            Text(
              text = stringResource(R.string.btn_pin_widget_transparent_6x5),
              style = MaterialTheme.typography.labelSmall,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          OutlinedButton(
            onClick = onPinAutoResizeWidget,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_pin_auto_resize_widget"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MintGlow),
          ) {
            Text(
              text = stringResource(R.string.btn_pin_widget_auto_resize),
              style = MaterialTheme.typography.labelSmall,
              textAlign = TextAlign.Center,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(
          onClick = onShowLauncherGuide,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_launcher_widget_guide"),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, GlassBorderSubtle),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
        ) {
          Text(
            text = "Manual Launcher Widget Guide",
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }

  if (!previousCrashSummary.isNullOrBlank()) {
    CrashIssueFallbackCard(
      crashSummary = previousCrashSummary,
      accent = AmberGlow,
      onCopyRedactedCrashLog = onCopyRedactedCrashLog,
      onReportGitHubIssue = onReportGitHubIssue,
    )
  }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.FloatedPreviewModeSection(
  isThemeStoreOpen: Boolean,
  onOpenThemeStore: () -> Unit,
  onCloseThemeStore: () -> Unit,
  petState: PetStateVector,
  snapshot: EnvironmentSnapshot?,
  telemetry: SysfsTelemetry,
  activeReaction: PetReactionEffect,
  floatedActivePet: StoredPet,
  floatedPets: List<StoredPet>,
  favoritePetIds: Set<String>,
  hapticFeedbackEnabled: Boolean = true,
  isQuietHoursActive: Boolean = false,
  floatedStoreStatus: String?,
  floatedStoreIsError: Boolean,
  isImportingFloatedPets: Boolean,
  isImportingCustomSuit: Boolean = false,
  alwaysFloatEnabled: Boolean,
  homeOnlyMode: Boolean,
  autoStartOnBoot: Boolean,
  overlayGranted: Boolean,
  floatingServiceRunning: Boolean,
  moodColor: Color,
  hasCachedFloatedFrames: (String) -> Boolean,
  onRiveInspected: (RiveInspectionInfo) -> Unit,
  onCapturedFloatedPngDataUrls: (String, List<String>) -> Unit,
  onUploadFloatedUris: (List<Uri>) -> Unit,
  onImportCustomSuitPhoto: (Uri, String, PhotoFxMode) -> Unit = { _, _, _ -> },
  onSelectFloatedPet: (String) -> Unit,
  onToggleFavoritePet: (String) -> Unit,
  onDeleteFloatedPet: (String) -> Unit,
  onPatHead: () -> Unit,
  onPokeBody: () -> Unit,
  onToggleAlwaysFloat: (Boolean) -> Unit,
  onToggleHomeOnlyMode: (Boolean) -> Unit,
  onToggleAutoStartOnBoot: (Boolean) -> Unit,
  onRequestOverlayPermission: () -> Unit,
  activeFloatingRig: FloatingRigEntry? = null,
  floatingBlendOutput: EmotionBlendOutput = EmotionBlendOutput(),
  floatingPacedFps: PacedFpsDecision =
    PacedFpsDecision(
      displayMaxHz = 120,
      userCap = FloatingFpsCap.AUTO_120,
      targetFps = 120,
      frameIntervalNs = 1_000_000_000L / 120L,
      isPaused = false,
      throttleReason = "120Hz ready",
      badgeLabel = "120 FPS",
    ),
  floatingDiagnostic: FloatingRigDiagnostic? = null,
  floatingPackOutput: PackStateMachineOutput? = null,
  onOpenFloatingStore: () -> Unit = {},
  onTriggerFloatingEmotion: (FloatingEmotionType) -> Unit = {},
  onTriggerFloatingPackState: (FloatingPackStateKey) -> Unit = {},
  onDismissFloatingDiagnostic: () -> Unit = {},
  onFloatingRenderFailure: (String, String) -> Unit = { _, _ -> },
) {
  val haptics = LocalHapticFeedback.current
  var brambleStateOverride by rememberSaveable(activeFloatingRig?.id) { mutableStateOf<BrambleStateKey?>(null) }
  var packStateOverride by rememberSaveable(activeFloatingRig?.id) { mutableStateOf<FloatingPackStateKey?>(null) }
  val isBramblePackActive = activeFloatingRig?.id == FloatingRigRepository.STARTER_BRAMBLE_ID

  BackHandler(enabled = isThemeStoreOpen) {
    onCloseThemeStore()
  }

  if (isThemeStoreOpen) {
    ThemeBackHeaderButton(
      label = stringResource(R.string.btn_back_floated_preview),
      accent = moodColor,
      testTag = "btn_back_floated_preview",
      onClick = onCloseThemeStore,
    )
    IsolatedPetStoreSection(
      target = PetTarget.FLOATED,
      pets = floatedPets,
      activePet = floatedActivePet,
      favoritePetIds = favoritePetIds,
      petState = petState,
      statusMessage = floatedStoreStatus,
      isErrorStatus = floatedStoreIsError,
      isImporting = isImportingFloatedPets,
      isImportingCustomSuit = isImportingCustomSuit,
      moodColor = moodColor,
      hasCachedFloatedFrames = hasCachedFloatedFrames,
      onRiveInspected = onRiveInspected,
      onCapturedFloatedPngDataUrls = onCapturedFloatedPngDataUrls,
      onUploadUris = onUploadFloatedUris,
      onImportCustomSuitPhoto = onImportCustomSuitPhoto,
      onSelectPet = onSelectFloatedPet,
      onToggleFavoritePet = onToggleFavoritePet,
      onDeletePet = onDeleteFloatedPet,
      modifier = Modifier.weight(1f),
    )
    return
  }

  // Clean Floated Preview Stage: clipped 260dp character + minimal status + primary CTA + compact triggers
  Column(
    modifier = Modifier.fillMaxWidth().testTag("window_floated_preview"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val headerTitle = activeFloatingRig?.name ?: floatedActivePet.name
      Text(
        text = headerTitle,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      Text(
        text =
          when {
            !overlayGranted -> "Overlay Off"
            floatingServiceRunning && alwaysFloatEnabled -> "LIVE · ${floatingPacedFps.badgeLabel}"
            else -> floatingPacedFps.badgeLabel
          },
        style = MaterialTheme.typography.labelSmall,
        color = if (floatingPacedFps.isPaused) AmberGlow else CyanGlow,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }

    Spacer(modifier = Modifier.height(6.dp))

    Box(
      modifier =
        Modifier.size(260.dp)
          .clipToBounds()
          .testTag("floated_transparent_stage"),
      contentAlignment = Alignment.Center,
    ) {
      if (activeFloatingRig != null) {
        FloatingRigUnifiedStage(
          rig = activeFloatingRig,
          blend = floatingBlendOutput,
          targetFps = floatingPacedFps.targetFps,
          isQuietHoursDim = isQuietHoursActive,
          brambleStateOverride = if (isBramblePackActive) brambleStateOverride else null,
          packStateOutput = floatingPackOutput,
          packStateOverride = packStateOverride,
          showSpeechBubble = true,
          onRenderFailure = onFloatingRenderFailure,
          modifier = Modifier.size(260.dp).clipToBounds(),
        )
        var lastLeftTapAtMs by remember { mutableStateOf(0L) }
        var lastRightTapAtMs by remember { mutableStateOf(0L) }
        Row(modifier = Modifier.fillMaxSize()) {
          Box(
            modifier =
              Modifier.weight(1f)
                .fillMaxSize()
                .testTag(if (isBramblePackActive) "zone_bramble_tap_left" else "zone_pack_tap_left")
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                ) {
                  val now = System.currentTimeMillis()
                  val isDoubleTap = (now - lastLeftTapAtMs) in 1L..280L
                  lastLeftTapAtMs = if (isDoubleTap) 0L else now
                  lastRightTapAtMs = 0L
                  val nextPackKey =
                    if (isDoubleTap) FloatingPackStateKey.TICKLE else FloatingPackStateKey.TAP_LEFT
                  if (hapticFeedbackEnabled) {
                    haptics.performHapticFeedback(
                      if (isDoubleTap) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                    )
                  }
                  if (isBramblePackActive) {
                    brambleStateOverride =
                      if (isDoubleTap) BrambleStateKey.TICKLE else BrambleStateKey.TAP_LEFT
                  }
                  packStateOverride = nextPackKey
                  onTriggerFloatingPackState(nextPackKey)
                  onTriggerFloatingEmotion(FloatingEmotionType.PAT)
                  if (isDoubleTap) onPokeBody() else onPatHead()
                },
          )
          Box(
            modifier =
              Modifier.weight(1f)
                .fillMaxSize()
                .testTag(if (isBramblePackActive) "zone_bramble_tap_right" else "zone_pack_tap_right")
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                ) {
                  val now = System.currentTimeMillis()
                  val isDoubleTap = (now - lastRightTapAtMs) in 1L..280L
                  lastRightTapAtMs = if (isDoubleTap) 0L else now
                  lastLeftTapAtMs = 0L
                  val nextPackKey =
                    if (isDoubleTap) FloatingPackStateKey.TICKLE else FloatingPackStateKey.TAP_RIGHT
                  if (hapticFeedbackEnabled) {
                    haptics.performHapticFeedback(
                      if (isDoubleTap) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                    )
                  }
                  if (isBramblePackActive) {
                    brambleStateOverride =
                      if (isDoubleTap) BrambleStateKey.TICKLE else BrambleStateKey.TAP_RIGHT
                  }
                  packStateOverride = nextPackKey
                  onTriggerFloatingPackState(nextPackKey)
                  onTriggerFloatingEmotion(FloatingEmotionType.PAT)
                  if (isDoubleTap) onPokeBody() else onPatHead()
                },
          )
        }
      } else {
        ProceduralPetView(
          petState = petState,
          activeReaction = activeReaction,
          transparentBackground = true,
          petId = floatedActivePet.id,
          neonSpec = floatedActivePet.neonSpec,
          tempC = snapshot?.tempC ?: telemetry.tempC,
          isQuietHoursDim = isQuietHoursActive,
          modifier = Modifier.size(260.dp),
        )
      }
    }

    val isChg = snapshot?.chg == true || telemetry.isCharging
    val batVal = snapshot?.bat ?: petState.energyPct
    val tempVal = snapshot?.tempC ?: telemetry.tempC
    Text(
      text =
        if (isChg) "$batVal% Charging · ${String.format(Locale.US, "%.0f°C", tempVal)} · Tap to pat"
        else "$batVal% · ${String.format(Locale.US, "%.0f°C", tempVal)} · Tap to pat",
      style = MaterialTheme.typography.labelSmall,
      color = if (isChg) CyanGlow else TextSecondary,
      modifier =
        Modifier.clickable {
          if (hapticFeedbackEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          }
          packStateOverride = FloatingPackStateKey.TICKLE
          onTriggerFloatingPackState(FloatingPackStateKey.TICKLE)
          onPokeBody()
        }.padding(vertical = 4.dp),
    )
  }

  if (floatingDiagnostic != null) {
    FloatingRigDiagnosticBanner(
      diagnostic = floatingDiagnostic,
      onDismiss = onDismissFloatingDiagnostic,
      testTag = "card_floated_preview_diagnostic",
    )
  }

  // Primary Floated CTA + Floating Store
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (!overlayGranted) {
      Button(
        onClick = onRequestOverlayPermission,
        modifier =
          Modifier.weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("btn_grant_overlay_preview"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AmberGlow, contentColor = AmoledBlack),
      ) {
        Text(
          text = "Allow Overlay",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    } else {
      Button(
        onClick = { onToggleAlwaysFloat(!alwaysFloatEnabled) },
        modifier =
          Modifier.weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("btn_toggle_floating_cta"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (alwaysFloatEnabled) GlassSurfaceElevated else CyanGlow,
            contentColor = if (alwaysFloatEnabled) CyanGlow else AmoledBlack,
          ),
      ) {
        Text(
          text = if (alwaysFloatEnabled) "Pause Overlay" else "Start Floating Pet",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    OutlinedButton(
      onClick = onOpenFloatingStore,
      modifier =
        Modifier.weight(1f)
          .minimumInteractiveComponentSize()
          .testTag("btn_open_floating_store"),
      shape = RoundedCornerShape(14.dp),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
      border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.65f)),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
    ) {
      Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = "Floating Store",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }

  // Compact Emotion Triggers bar
  LiquidGlassCard(
    accentGlow = moodColor.copy(alpha = 0.35f),
    modifier = Modifier.testTag("card_floated_store_and_triggers"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Quick Emotions",
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = floatingBlendOutput.targetEmotion.label,
        style = MaterialTheme.typography.labelSmall,
        color = MintGlow,
        fontWeight = FontWeight.Bold,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .testTag("floated_test_trigger_bar"),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FloatingEmotionType.entries.forEach { emotion ->
        val selected = floatingBlendOutput.targetEmotion == emotion
        Surface(
          onClick = {
            if (hapticFeedbackEnabled) {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            brambleStateOverride = null
            packStateOverride = null
            onTriggerFloatingEmotion(emotion)
          },
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("btn_test_emotion_${emotion.name.lowercase(Locale.US)}"),
          shape = RoundedCornerShape(50),
          color = if (selected) CyanGlow.copy(alpha = 0.22f) else GlassSurfaceElevated,
          border = BorderStroke(1.dp, if (selected) CyanGlow else GlassBorderSubtle),
        ) {
          Text(
            text = emotion.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) CyanGlow else TextSecondary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          )
        }
      }
    }

    if (activeFloatingRig != null) {
      Spacer(modifier = Modifier.height(10.dp))
      val resolvedPackState =
        packStateOverride
          ?: floatingPackOutput?.targetState
          ?: when (activeFloatingRig.format) {
            FloatingRigFormat.WALKING_CAT -> FloatingPackStateKey.WALK
            else -> FloatingPackStateKey.IDLE
          }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Character Pack States (11)",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = resolvedPackState.label,
          style = MaterialTheme.typography.labelSmall,
          color = CyanGlow,
          fontWeight = FontWeight.Bold,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("pack_state_trigger_bar"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FloatingPackStateKey.entries.forEach { pState ->
          val activeState = resolvedPackState == pState
          Surface(
            onClick = {
              if (hapticFeedbackEnabled) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              packStateOverride = pState
              if (isBramblePackActive) {
                brambleStateOverride = BrambleStateKey.fromWireKey(pState.wireKey)
              }
              onTriggerFloatingPackState(pState)
            },
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("btn_pack_state_${pState.wireKey}"),
            shape = RoundedCornerShape(50),
            color = if (activeState) CyanGlow.copy(alpha = 0.22f) else GlassSurfaceElevated,
            border = BorderStroke(1.dp, if (activeState) CyanGlow else GlassBorderSubtle),
          ) {
            Text(
              text = pState.label,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = if (activeState) FontWeight.Bold else FontWeight.Medium,
              color = if (activeState) CyanGlow else TextSecondary,
              maxLines = 1,
              softWrap = false,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            )
          }
        }
      }
    }

    if (isBramblePackActive) {
      Spacer(modifier = Modifier.height(10.dp))
      val resolvedBramble = brambleStateOverride ?: BrambleStateKey.fromEmotionBlend(floatingBlendOutput)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Bramble Pack States (10)",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = resolvedBramble.label,
          style = MaterialTheme.typography.labelSmall,
          color = MintGlow,
          fontWeight = FontWeight.Bold,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("bramble_state_trigger_bar"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        BrambleStateKey.entries.forEach { bState ->
          val activeState = resolvedBramble == bState
          Surface(
            onClick = {
              if (hapticFeedbackEnabled) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              brambleStateOverride = bState
              packStateOverride = FloatingPackStateKey.fromWireKey(bState.wireKey)
              onTriggerFloatingPackState(packStateOverride ?: FloatingPackStateKey.IDLE)
              onTriggerFloatingEmotion(bState.livingPetEmotion)
            },
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("btn_bramble_state_${bState.wireKey}"),
            shape = RoundedCornerShape(50),
            color = if (activeState) MintGlow.copy(alpha = 0.22f) else GlassSurfaceElevated,
            border = BorderStroke(1.dp, if (activeState) MintGlow else GlassBorderSubtle),
          ) {
            Text(
              text = bState.label,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = if (activeState) FontWeight.Bold else FontWeight.Medium,
              color = if (activeState) MintGlow else TextSecondary,
              maxLines = 1,
              softWrap = false,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ThemeBackHeaderButton(
  label: String,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  OutlinedButton(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag(testTag),
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    colors =
      ButtonDefaults.outlinedButtonColors(
        containerColor = GlassSurfaceElevated,
        contentColor = accent,
      ),
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Filled.ArrowBack,
      contentDescription = null,
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = label.removePrefix("← "),
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
internal fun WidgetTargetSelectorRow(
  instances: List<WidgetInstanceState>,
  selectedTargetWidgetId: Int?,
  accent: Color,
  onSelectTargetWidget: (Int?) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().testTag("widget_target_selector_row"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val allSelected = selectedTargetWidgetId == null
      TargetWidgetPill(
        label = "All Widgets",
        selected = allSelected,
        accent = accent,
        testTag = "target_widget_pill_all",
        onClick = { onSelectTargetWidget(null) },
      )
      instances.forEach { inst ->
        TargetWidgetPill(
          label = inst.pillLabel(),
          selected = selectedTargetWidgetId == inst.appWidgetId,
          accent = accent,
          testTag = "target_widget_pill_${inst.appWidgetId}",
          onClick = { onSelectTargetWidget(inst.appWidgetId) },
        )
      }
      if (instances.isEmpty()) {
        Text(
          text = "Pin a widget to target individually",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          modifier = Modifier.padding(horizontal = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun TargetWidgetPill(
  label: String,
  selected: Boolean,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    modifier = Modifier.minimumInteractiveComponentSize().testTag(testTag),
    shape = RoundedCornerShape(50),
    color = if (selected) accent.copy(alpha = 0.22f) else GlassSurface,
    border =
      BorderStroke(
        width = 1.dp,
        color = if (selected) accent else GlassBorderSubtle,
      ),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = if (selected) accent else TextSecondary,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    )
  }
}

