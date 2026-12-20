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
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import kotlin.math.abs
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
import com.manas.livingpet.ui.theme.SleepBlueGlow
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
  openThemeTarget: PetTarget? = null,
  onOpenThemeStore: (PetTarget) -> Unit = {},
  onCloseThemeStore: () -> Unit = {},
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
  onSimHeat: () -> Unit,
  onSimCharge: () -> Unit,
  onSimNight: () -> Unit,
  onLivePulse: () -> Unit,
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
          petState = petState,
          globalSyncState = globalSyncState,
          snapshot = snapshot,
          telemetry = telemetry,
          activeReaction = activeReaction,
          rootModeEnabled = rootModeEnabled,
          widgetActivePet = widgetActivePet,
          widgetPets = widgetPets,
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
          onSelectTargetWidget = onSelectTargetWidget,
          onDismissStartupRecovery = onDismissStartupRecovery,
          onImportCustomSuitPhoto = { uri, name, mode ->
            onImportCustomSuitPhoto(uri, name, mode, PetTarget.WIDGET)
          },
          onSelectWidgetPet = onSelectWidgetPet,
          onDeleteWidgetPet = onDeleteWidgetPet,
          onUpdateGeminiApiKey = onUpdateGeminiApiKey,
          onUpdateGroqApiKey = onUpdateGroqApiKey,
          onToggleAutoGenerateEmotions = onToggleAutoGenerateEmotions,
          onGenerateAiNeonPet = onGenerateAiNeonPet,
          onPatHead = onPatHead,
          onPokeBody = onPokeBody,
          onFeed = onFeed,
          onThink = onThink,
          onSimHeat = onSimHeat,
          onSimCharge = onSimCharge,
          onSimNight = onSimNight,
          onLivePulse = onLivePulse,
          onToggleRoot = onToggleRoot,
          onPinWidget = onPinWidget,
          onPinTransparentWidget = onPinTransparentWidget,
          onPinLargeTransparentWidget = onPinLargeTransparentWidget,
          onPinTransparent6x5Widget = onPinTransparent6x5Widget,
          onPinAutoResizeWidget = onPinAutoResizeWidget,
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
          onDeleteFloatedPet = onDeleteFloatedPet,
          onPatHead = onPatHead,
          onPokeBody = onPokeBody,
          onToggleAlwaysFloat = onToggleAlwaysFloat,
          onToggleHomeOnlyMode = onToggleHomeOnlyMode,
          onToggleAutoStartOnBoot = onToggleAutoStartOnBoot,
          onRequestOverlayPermission = onRequestOverlayPermission,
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
  petState: PetStateVector,
  globalSyncState: GlobalPetSyncState,
  snapshot: EnvironmentSnapshot?,
  telemetry: SysfsTelemetry,
  activeReaction: PetReactionEffect,
  rootModeEnabled: Boolean,
  widgetActivePet: StoredPet,
  widgetPets: List<StoredPet>,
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
  onSelectTargetWidget: (Int?) -> Unit,
  onDismissStartupRecovery: () -> Unit,
  onImportCustomSuitPhoto: (Uri, String, PhotoFxMode) -> Unit = { _, _, _ -> },
  onSelectWidgetPet: (String) -> Unit,
  onDeleteWidgetPet: (String) -> Unit,
  onUpdateGeminiApiKey: (String) -> Unit,
  onUpdateGroqApiKey: (String) -> Unit,
  onToggleAutoGenerateEmotions: (Boolean) -> Unit,
  onGenerateAiNeonPet: (String) -> Unit,
  onPatHead: () -> Unit,
  onPokeBody: () -> Unit,
  onFeed: () -> Unit,
  onThink: () -> Unit,
  onSimHeat: () -> Unit,
  onSimCharge: () -> Unit,
  onSimNight: () -> Unit,
  onLivePulse: () -> Unit,
  onToggleRoot: (Boolean) -> Unit,
  onPinWidget: () -> Unit,
  onPinTransparentWidget: () -> Unit,
  onPinLargeTransparentWidget: () -> Unit,
  onPinTransparent6x5Widget: () -> Unit,
  onPinAutoResizeWidget: () -> Unit,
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

  // Strictly isolated Widget Preview Window (6-frame Neon & AI Home Screen Widget replica)
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .background(Color(0xEC000000))
        .border(1.dp, moodColor.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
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
          text = "${effectiveWidgetActivePet.name.uppercase(Locale.US)} · ${effectiveWidgetActivePet.bankFrameCount} BANKED",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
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
        modifier = Modifier.fillMaxWidth().height(176.dp),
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
          modifier = Modifier.size(156.dp),
        )

        Column(modifier = Modifier.fillMaxSize()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .weight(1f)
                .testTag("zone_head_pat")
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onPatHead()
                },
            contentAlignment = Alignment.TopEnd,
          ) {
            Text(
              text = "HEAD · PAT",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
              modifier = Modifier.padding(4.dp),
            )
          }
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .weight(1f)
                .testTag("zone_body_poke")
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  onPokeBody()
                },
            contentAlignment = Alignment.BottomEnd,
          ) {
            Text(
              text = "BODY · POKE",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
              modifier = Modifier.padding(4.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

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
          Row(verticalAlignment = Alignment.CenterVertically) {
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
            Text(
              text = moodTitle,
              style = MaterialTheme.typography.labelMedium,
              color = moodColor,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.width(8.dp))
            val isChg = snapshot?.chg == true || telemetry.isCharging
            val batVal = snapshot?.bat ?: petState.energyPct
            val wattsVal = snapshot?.chargeWatts ?: telemetry.chargeWatts
            val tempVal = snapshot?.tempC ?: telemetry.tempC
            val vitals =
              if (isChg) {
                String.format(Locale.US, "%d%% ⚡%.1fW · %.1f°C", batVal, wattsVal, tempVal)
              } else {
                String.format(Locale.US, "%d%% ON BAT · %.1f°C", batVal, tempVal)
              }
            Text(
              text = vitals,
              style = MaterialTheme.typography.labelSmall,
              color = if (isChg) CyanGlow else TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = petState.statusLine,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        IconButton(
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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

      Spacer(modifier = Modifier.height(10.dp))

      WidgetTargetSelectorRow(
        instances = widgetInstances,
        selectedTargetWidgetId = selectedTargetWidgetId,
        accent = moodColor,
        onSelectTargetWidget = onSelectTargetWidget,
      )

      Spacer(modifier = Modifier.height(8.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Button(
          onClick = onPinWidget,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_pin_widget"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = CyanGlow,
              contentColor = AmoledBlack,
            ),
        ) {
          Text(
            text = stringResource(R.string.btn_pin_widget_habitat),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onPinTransparentWidget,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_pin_transparent_widget"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
          border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.65f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = GlassSurface,
              contentColor = CyanGlow,
            ),
        ) {
          Text(
            text = stringResource(R.string.btn_pin_widget_transparent),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onPinLargeTransparentWidget,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_pin_transparent_3x3_widget"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
          border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.72f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = GlassSurface,
              contentColor = AmberGlow,
            ),
        ) {
          Text(
            text = stringResource(R.string.btn_pin_widget_transparent_3x3),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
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
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_pin_transparent_6x5_widget"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
          border = BorderStroke(1.dp, CrimsonGlow.copy(alpha = 0.72f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = GlassSurface,
              contentColor = CrimsonGlow,
            ),
        ) {
          Text(
            text = stringResource(R.string.btn_pin_widget_transparent_6x5),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onPinAutoResizeWidget,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_pin_auto_resize_widget"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
          border = BorderStroke(1.dp, Color(0xFF00FFA3).copy(alpha = 0.72f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = GlassSurface,
              contentColor = Color(0xFF00FFA3),
            ),
        ) {
          Text(
            text = stringResource(R.string.btn_pin_widget_auto_resize),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }

  ThemeLauncherButton(
    label = stringResource(R.string.btn_widget_theme),
    activePet = effectiveWidgetActivePet,
    accent = moodColor,
    testTag = "btn_open_widget_theme",
    onClick = onOpenThemeStore,
  )

  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    SimChip("Sim 43°C Heat", CrimsonGlow, "chip_sim_heat", onSimHeat)
    SimChip("Sim 92W Charge", CyanGlow, "chip_sim_charge", onSimCharge)
    SimChip("Sim Night Sleep", SleepBlueGlow, "chip_sim_night", onSimNight)
    SimChip("Live Pulse", AmberGlow, "chip_live_pulse", onLivePulse)
  }

  LiquidGlassCard(accentGlow = moodColor.copy(alpha = 0.5f)) {
    SectionTitle(stringResource(R.string.section_vitals))
    Spacer(modifier = Modifier.height(10.dp))
    VitalBarRow("ENERGY", petState.energy, CyanGlow)
    Spacer(modifier = Modifier.height(8.dp))
    VitalBarRow("CURIOSITY", petState.curiosity, AmberGlow)
    Spacer(modifier = Modifier.height(8.dp))
    VitalBarRow("AFFECTION", petState.affection, SleepBlueGlow)
    Spacer(modifier = Modifier.height(8.dp))
    VitalBarRow("HEAT STRESS", petState.heatStress, CrimsonGlow)
  }

  LiquidGlassCard(accentGlow = GlassBorder) {
    SectionTitle("SUPERVOOC & ROOT SYSFS")
    Spacer(modifier = Modifier.height(10.dp))

    val batNow = snapshot?.bat ?: petState.energyPct
    val chargingNow = snapshot?.chg == true || telemetry.isCharging
    val wattsNow = snapshot?.chargeWatts ?: telemetry.chargeWatts
    val tempNow = snapshot?.tempC ?: telemetry.tempC

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      CompactStatBox(
        icon = Icons.Filled.Bolt,
        label = "POWER",
        value =
          if (chargingNow) "$batNow% • CHARGING ⚡"
          else "$batNow% • ON BATTERY",
        sub =
          String.format(
            Locale.US,
            "%.1f W · %d mA",
            wattsNow,
            abs(telemetry.currentMicroAmps) / 1000L,
          ),
        accent = if (chargingNow) Color(0xFF00E676) else CyanGlow,
        modifier = Modifier.weight(1f),
      )
      CompactStatBox(
        icon = Icons.Filled.Thermostat,
        label = "BATTERY TEMP",
        value = String.format(Locale.US, "%.1f °C", tempNow),
        sub = telemetry.sysfsPathUsed,
        accent = if (tempNow > 37.5f) CrimsonGlow else AmberGlow,
        modifier = Modifier.weight(1f),
      )
    }

    Spacer(modifier = Modifier.height(12.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.Memory,
          contentDescription = null,
          tint = CyanGlow,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
          Text(
            text = stringResource(R.string.label_root_sysfs),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
          Text(
            text = telemetry.sourceMode.name,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
      }
      Switch(
        checked = rootModeEnabled,
        onCheckedChange = onToggleRoot,
        modifier = Modifier.testTag("switch_root_sysfs"),
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = AmoledBlack,
            checkedTrackColor = CyanGlow,
            uncheckedThumbColor = TextSecondary,
            uncheckedTrackColor = GlassSurfaceElevated,
          ),
      )
    }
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
  onDeleteFloatedPet: (String) -> Unit,
  onPatHead: () -> Unit,
  onPokeBody: () -> Unit,
  onToggleAlwaysFloat: (Boolean) -> Unit,
  onToggleHomeOnlyMode: (Boolean) -> Unit,
  onToggleAutoStartOnBoot: (Boolean) -> Unit,
  onRequestOverlayPermission: () -> Unit,
) {
  val haptics = LocalHapticFeedback.current
  var riveErrorMsg by remember(floatedActivePet.id) { mutableStateOf<String?>(null) }
  val useWebRive = floatedActivePet.isRivPet && riveErrorMsg == null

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
      onDeletePet = onDeleteFloatedPet,
      modifier = Modifier.weight(1f),
    )
    return
  }

  // Strictly isolated Floated Preview Window: 260dp transparent-background character with ZERO box/backdrop
  Column(
    modifier = Modifier.fillMaxWidth().testTag("window_floated_preview"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${floatedActivePet.name.uppercase(Locale.US)} · 260DP TRANSPARENT STAGE",
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      Text(
        text =
          when {
            !overlayGranted -> "NEEDS OVERLAY"
            floatingServiceRunning && homeOnlyMode -> "HOME ONLY"
            floatingServiceRunning -> "FLOATING LIVE"
            else -> "PAUSED"
          },
        style = MaterialTheme.typography.labelSmall,
        color = if (overlayGranted && floatingServiceRunning) CyanGlow else AmberGlow,
        fontWeight = FontWeight.Bold,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Zero box/backdrop/border around the 260dp transparent floating character
    Box(
      modifier =
        Modifier.size(260.dp)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
          ) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onPatHead()
          }
          .testTag("floated_transparent_stage"),
      contentAlignment = Alignment.Center,
    ) {
      if (useWebRive) {
        key("floated_${floatedActivePet.id}") {
          RiveWebPetView(
            pet = floatedActivePet,
            petState = petState,
            activeReaction = activeReaction,
            shouldCaptureFrames = !hasCachedFloatedFrames(floatedActivePet.id),
            transparentBackground = true,
            onRiveInspected = onRiveInspected,
            onFramesCaptured = onCapturedFloatedPngDataUrls,
            onLoadError = { msg -> riveErrorMsg = msg },
            modifier = Modifier.size(260.dp),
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
          modifier = Modifier.size(260.dp),
        )
      }
    }

    val isChg = snapshot?.chg == true || telemetry.isCharging
    val batVal = snapshot?.bat ?: petState.energyPct
    val tempVal = snapshot?.tempC ?: telemetry.tempC
    Text(
      text =
        if (isChg) "$batVal% ⚡ CHARGING · ${String.format(Locale.US, "%.1f°C", tempVal)} · Tap pet to pat"
        else "$batVal% ON BATTERY · ${String.format(Locale.US, "%.1f°C", tempVal)} · Tap pet to pat",
      style = MaterialTheme.typography.labelSmall,
      color = if (isChg) CyanGlow else TextSecondary,
      modifier =
        Modifier.clickable {
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          onPokeBody()
        }.padding(vertical = 4.dp),
    )

    if (!riveErrorMsg.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Rive overlay notice: $riveErrorMsg",
        style = MaterialTheme.typography.labelSmall,
        color = AmberGlow,
      )
    }
  }

  ThemeLauncherButton(
    label = stringResource(R.string.btn_floated_theme),
    activePet = floatedActivePet,
    accent = moodColor,
    testTag = "btn_open_floated_theme",
    onClick = onOpenThemeStore,
  )

  LiquidGlassCard(accentGlow = if (floatingServiceRunning) CyanGlow else AmberGlow) {
    SectionTitle("FLOATED OVERLAY CONTROLS")
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Persistent 260dp transparent character over screen (drag to reposition, tap to pat, double-tap to feed).",
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
    )

    if (!overlayGranted) {
      Spacer(modifier = Modifier.height(10.dp))
      Button(
        onClick = onRequestOverlayPermission,
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("btn_grant_overlay_preview"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AmberGlow, contentColor = AmoledBlack),
      ) {
        Text(
          text = "Grant Display Over Other Apps",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    OverlaySwitchRow(
      label = stringResource(R.string.label_always_float),
      sub = "Keep persistent foreground overlay running even if app closes",
      checked = alwaysFloatEnabled,
      testTag = "switch_always_float",
      onCheckedChange = onToggleAlwaysFloat,
    )

    Spacer(modifier = Modifier.height(8.dp))

    OverlaySwitchRow(
      label = stringResource(R.string.label_home_only_mode),
      sub = "Visible only on Home Launcher; hides immediately inside apps",
      checked = homeOnlyMode,
      testTag = "switch_home_only_mode",
      onCheckedChange = onToggleHomeOnlyMode,
    )

    Spacer(modifier = Modifier.height(8.dp))

    OverlaySwitchRow(
      label = stringResource(R.string.label_auto_start_boot),
      sub = "Launch floating character automatically on device boot",
      checked = autoStartOnBoot,
      testTag = "switch_auto_start_boot",
      onCheckedChange = onToggleAutoStartOnBoot,
    )
  }
}

@Composable
private fun ThemeLauncherButton(
  label: String,
  activePet: StoredPet,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  val frameWord = if (activePet.bankFrameCount == 1) "1 frame" else "${activePet.bankFrameCount} frames"
  Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag(testTag),
    shape = RoundedCornerShape(18.dp),
    color = GlassSurfaceElevated,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(36.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(accent.copy(alpha = 0.14f))
              .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Palette,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
          Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
          )
          Text(
            text = "${activePet.name} · $frameWord",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Box(
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Text(
          text = stringResource(R.string.visit_theme_store),
          style = MaterialTheme.typography.labelSmall,
          color = accent,
          fontWeight = FontWeight.Bold,
        )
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
private fun OverlaySwitchRow(
  label: String,
  sub: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(GlassSurface)
        .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = TextPrimary,
      )
      Text(
        text = sub,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = AmoledBlack,
          checkedTrackColor = CyanGlow,
          uncheckedThumbColor = TextSecondary,
          uncheckedTrackColor = GlassSurfaceElevated,
        ),
    )
  }
}

@Composable
private fun SimChip(
  label: String,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    modifier = Modifier.minimumInteractiveComponentSize().testTag(testTag),
    shape = RoundedCornerShape(50),
    color = GlassSurfaceElevated,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.48f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = accent,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    )
  }
}

@Composable
private fun CompactStatBox(
  icon: ImageVector,
  label: String,
  value: String,
  sub: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(14.dp))
        .background(GlassSurface)
        .border(1.dp, GlassBorderSubtle, RoundedCornerShape(14.dp))
        .padding(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(value, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
    Text(
      sub,
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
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
