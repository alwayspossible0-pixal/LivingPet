/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / Setup, Diagnostics & About Screen
 */
package com.manas.livingpet.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Locale
import com.manas.livingpet.R
import com.manas.livingpet.brain.BrainLogEntry
import com.manas.livingpet.brain.CactusAssetsStatus
import com.manas.livingpet.brain.CactusDaemonBrain
import com.manas.livingpet.brain.DeterministicFallbackBrain
import com.manas.livingpet.brain.RiveInspectionInfo
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.core.SysfsTelemetry
import com.manas.livingpet.diagnostics.LogEntry
import com.manas.livingpet.diagnostics.LogFilterMode
import com.manas.livingpet.memory.HabitEntry
import com.manas.livingpet.security.AlwaysPossibleIdentity
import com.manas.livingpet.security.IntegrityReport
import com.manas.livingpet.update.UpdateManager
import com.manas.livingpet.ui.theme.AmberGlow
import com.manas.livingpet.ui.theme.AmoledBlack
import com.manas.livingpet.ui.theme.CrimsonGlow
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.GlassBorder
import com.manas.livingpet.ui.theme.GlassBorderSubtle
import com.manas.livingpet.ui.theme.GlassSurface
import com.manas.livingpet.ui.theme.GlassSurfaceElevated
import com.manas.livingpet.ui.theme.MintGlow
import com.manas.livingpet.ui.theme.ObsidianSurface
import com.manas.livingpet.ui.theme.SleepBlueGlow
import com.manas.livingpet.ui.theme.TextMuted
import com.manas.livingpet.ui.theme.TextPrimary
import com.manas.livingpet.ui.theme.TextSecondary
import com.manas.livingpet.update.OtaUpdateUiState
import com.manas.livingpet.update.UpdateChannel

@Composable
fun SetupTab(
  permissions: PermissionStatus,
  serviceRunning: Boolean,
  alwaysFloatEnabled: Boolean,
  homeOnlyMode: Boolean,
  autoStartOnBoot: Boolean,
  floatingServiceRunning: Boolean,
  telemetry: SysfsTelemetry,
  cactusStatus: CactusAssetsStatus,
  cactusDiagnosticsText: String,
  isTestingDaemon: Boolean,
  integrityReport: IntegrityReport,
  otaUpdateState: OtaUpdateUiState,
  moodColor: Color,
  geminiApiKey: String = "",
  groqApiKey: String = "",
  autoGenerateMissingEmotions: Boolean = false,
  byokUiState: ByokKeyUiState = ByokKeyUiState(),
  rootModeEnabled: Boolean = false,
  hasQuickBackup: Boolean = false,
  backupStatusMessage: String? = null,
  activeEngineLabel: String = "FALLBACK",
  snapshot: EnvironmentSnapshot? = null,
  brainLogs: List<BrainLogEntry> = emptyList(),
  recentHabits: List<HabitEntry> = emptyList(),
  riveInfo: RiveInspectionInfo = RiveInspectionInfo(),
  rollingStepStatus: String = "Standby",
  logcatEntries: List<LogEntry> = emptyList(),
  logFilterMode: LogFilterMode = LogFilterMode.ERRORS_ONLY,
  logSearchQuery: String = "",
  showSystemNoise: Boolean = false,
  logcatPaused: Boolean = false,
  logcatStreaming: Boolean = false,
  logcatStreamSource: String = "App Buffer",
  previousCrashSummary: String? = null,
  hapticFeedbackEnabled: Boolean = true,
  quietHoursEnabled: Boolean = false,
  quietHoursStartHour: Int = 22,
  quietHoursEndHour: Int = 7,
  launcherPolicyLabel: String = "Standard Android",
  launcherStatusMessage: String? = null,
  onToggleHapticFeedback: (Boolean) -> Unit = {},
  onToggleQuietHours: (Boolean) -> Unit = {},
  onChangeQuietSchedule: (Int, Int) -> Unit = { _, _ -> },
  onTriggerSelfHealNow: () -> Unit = {},
  onCopyRedactedCrashLog: () -> Unit = {},
  onReportGitHubIssue: () -> Unit = {},
  allowMeteredDownloads: Boolean = false,
  offlineQueueCount: Int = 0,
  onToggleAllowMeteredDownloads: (Boolean) -> Unit = {},
  onDownloadUpdateWithBypass: (Boolean) -> Unit = {},
  onCancelOtaDownload: () -> Unit = {},
  onDismissOtaMeteredPrompt: () -> Unit = {},
  onDownloadCactusWithBypass: (String, String, Boolean) -> Unit = { _, _, _ -> },
  onCancelCactusDownload: () -> Unit = {},
  onDismissCactusMeteredPrompt: () -> Unit = {},
  onSelectOtaChannel: (UpdateChannel) -> Unit,
  onCheckForUpdates: () -> Unit,
  onOpenUpdateDialog: () -> Unit,
  onDownloadAndInstallUpdate: () -> Unit,
  onDismissUpdateDialog: () -> Unit,
  onUpdateGeminiApiKey: (String) -> Unit = {},
  onClearGeminiApiKey: () -> Unit = {},
  onTestGeminiApiKey: () -> Unit = {},
  onUpdateGroqApiKey: (String) -> Unit = {},
  onClearGroqApiKey: () -> Unit = {},
  onTestGroqApiKey: () -> Unit = {},
  onToggleAutoGenerateEmotions: (Boolean) -> Unit = {},
  onSaveQuickBackup: () -> Unit = {},
  onRestoreQuickBackup: () -> Unit = {},
  onExportBackupJson: () -> Unit = {},
  onImportBackupJson: () -> Unit = {},
  onToggleRoot: (Boolean) -> Unit = {},
  onReplayOnboarding: () -> Unit = {},
  onShowLauncherGuide: () -> Unit = {},
  onRequestOverlay: () -> Unit,
  onRequestUsageStats: () -> Unit,
  onRequestActivity: () -> Unit,
  onRequestNotifications: () -> Unit,
  onRequestBattery: () -> Unit,
  onToggleService: () -> Unit,
  onToggleAlwaysFloat: (Boolean) -> Unit,
  onToggleHomeOnlyMode: (Boolean) -> Unit,
  onToggleAutoStartOnBoot: (Boolean) -> Unit,
  onDownloadCactus: (String, String) -> Unit,
  onRestartAndTestDaemon: () -> Unit,
  onDeleteCactus: () -> Unit,
  onRunIntegrityCheck: () -> Unit,
  onForceThink: () -> Unit = {},
  onConsolidateNow: () -> Unit = {},
  onSimHeat: () -> Unit = {},
  onSimCharge: () -> Unit = {},
  onSimNight: () -> Unit = {},
  onLivePulse: () -> Unit = {},
  onSelectLogFilter: (LogFilterMode) -> Unit = {},
  onLogSearchQueryChange: (String) -> Unit = {},
  onToggleShowSystemNoise: () -> Unit = {},
  onToggleLogPause: () -> Unit = {},
  onClearLogs: () -> Unit = {},
  onDismissPreviousCrash: () -> Unit = {},
  onFormatLogsForCopy: (List<LogEntry>) -> String = { "" },
  onFormatRedactedReport: (List<LogEntry>, String) -> String = { entries, _ -> onFormatLogsForCopy(entries) },
  activeFloatingRigName: String = "Mochi-Stride (Walking Cat)",
  activeFloatingRigFormatBadge: String = "Walking Cat",
  activeFloatingRigFpsBadge: String = "120 FPS",
  onOpenFloatingStore: () -> Unit = {},
) {
  var modelUrlInput by remember(cactusStatus.modelUrl) { mutableStateOf(cactusStatus.modelUrl) }
  var engineUrlInput by remember(cactusStatus.engineUrl) { mutableStateOf(cactusStatus.engineUrl) }
  var devDiagnosticsExpanded by rememberSaveable { mutableStateOf(false) }

  val triggerOtaDownload: (Boolean) -> Unit = { bypass ->
    if (bypass) onDownloadUpdateWithBypass(true)
    else onDownloadAndInstallUpdate()
  }
  val triggerCactusDownload: (String, String, Boolean) -> Unit = { modelUrl, engineUrl, bypass ->
    if (bypass) onDownloadCactusWithBypass(modelUrl, engineUrl, true)
    else onDownloadCactus(modelUrl, engineUrl)
  }

  if (otaUpdateState.awaitingMeteredConfirmation) {
    MeteredDownloadConfirmDialog(
      networkLabel = otaUpdateState.activeNetworkLabel.ifBlank { "Mobile Data (Metered)" },
      assetSummary =
        otaUpdateState.availableUpdate?.let { u ->
          String.format(Locale.US, "%s (%.1f MB)", u.apkFileName, u.apkSizeBytes / (1024.0 * 1024.0))
        } ?: "App Update APK",
      onDownloadOnce = { triggerOtaDownload(true) },
      onAllowAlways = {
        onToggleAllowMeteredDownloads(true)
        triggerOtaDownload(true)
      },
      onWaitWifi = onDismissOtaMeteredPrompt,
    )
  } else if (cactusStatus.awaitingMeteredConfirmation) {
    MeteredDownloadConfirmDialog(
      networkLabel = "Mobile Data (Metered)",
      assetSummary = "Offline Needle 3 Model & Binary (~150 MB)",
      onDownloadOnce = { triggerCactusDownload(modelUrlInput, engineUrlInput, true) },
      onAllowAlways = {
        onToggleAllowMeteredDownloads(true)
        triggerCactusDownload(modelUrlInput, engineUrlInput, true)
      },
      onWaitWifi = onDismissCactusMeteredPrompt,
    )
  }

  if (otaUpdateState.showUpdateDialog && otaUpdateState.availableUpdate != null) {
    OtaUpdateDialog(
      state = otaUpdateState,
      onDownloadAndInstall = onDownloadAndInstallUpdate,
      onCancelDownload = onCancelOtaDownload,
      onDismiss = onDismissUpdateDialog,
    )
  }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    OtaUpdatesCard(
      state = otaUpdateState,
      rootModeEnabled = rootModeEnabled,
      allowMeteredDownloads = allowMeteredDownloads,
      moodColor = moodColor,
      onToggleAllowMeteredDownloads = onToggleAllowMeteredDownloads,
      onSelectChannel = onSelectOtaChannel,
      onCheckForUpdates = onCheckForUpdates,
      onOpenUpdateDialog = onOpenUpdateDialog,
      onDownloadAndInstall = onDownloadAndInstallUpdate,
      onCancelDownload = onCancelOtaDownload,
    )

    ByokSettingsCard(
      geminiApiKey = geminiApiKey,
      groqApiKey = groqApiKey,
      autoGenerateMissingEmotions = autoGenerateMissingEmotions,
      offlineQueueCount = offlineQueueCount,
      byokUiState = byokUiState,
      moodColor = moodColor,
      onUpdateGeminiApiKey = onUpdateGeminiApiKey,
      onClearGeminiApiKey = onClearGeminiApiKey,
      onTestGeminiApiKey = onTestGeminiApiKey,
      onUpdateGroqApiKey = onUpdateGroqApiKey,
      onClearGroqApiKey = onClearGroqApiKey,
      onTestGroqApiKey = onTestGroqApiKey,
      onToggleAutoGenerateEmotions = onToggleAutoGenerateEmotions,
    )

    DailyInteractionsAndQuietHoursCard(
      hapticFeedbackEnabled = hapticFeedbackEnabled,
      quietHoursEnabled = quietHoursEnabled,
      quietHoursStartHour = quietHoursStartHour,
      quietHoursEndHour = quietHoursEndHour,
      launcherPolicyLabel = launcherPolicyLabel,
      launcherStatusMessage = launcherStatusMessage,
      moodColor = moodColor,
      onToggleHapticFeedback = onToggleHapticFeedback,
      onToggleQuietHours = onToggleQuietHours,
      onChangeQuietSchedule = onChangeQuietSchedule,
      onTriggerSelfHealNow = onTriggerSelfHealNow,
    )

    if (!previousCrashSummary.isNullOrBlank()) {
      CrashIssueFallbackCard(
        crashSummary = previousCrashSummary,
        accent = moodColor,
        onCopyRedactedCrashLog = onCopyRedactedCrashLog,
        onReportGitHubIssue = onReportGitHubIssue,
      )
    }

    // Permissions, Overlay & Monitor Service cards appear above Developer & Diagnostics

    LiquidGlassCard(accentGlow = moodColor.copy(alpha = 0.45f)) {
      SectionTitle(stringResource(R.string.section_permissions))
      Spacer(modifier = Modifier.height(10.dp))

      PermissionRow(
        icon = Icons.Outlined.Shield,
        label = stringResource(R.string.perm_overlay),
        granted = permissions.overlayGranted,
        testTag = "perm_overlay",
        onClick = onRequestOverlay,
      )
      Spacer(modifier = Modifier.height(8.dp))
      PermissionRow(
        icon = Icons.Outlined.PhoneAndroid,
        label = stringResource(R.string.perm_usage_stats),
        granted = permissions.usageStatsGranted,
        testTag = "perm_usage_stats",
        onClick = onRequestUsageStats,
      )
      Spacer(modifier = Modifier.height(8.dp))
      PermissionRow(
        icon = Icons.Filled.Sensors,
        label = stringResource(R.string.perm_activity_rec),
        granted = permissions.activityRecognitionGranted,
        testTag = "perm_activity",
        onClick = onRequestActivity,
      )
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Spacer(modifier = Modifier.height(8.dp))
        PermissionRow(
          icon = Icons.Outlined.Notifications,
          label = stringResource(R.string.perm_notifications),
          granted = permissions.notificationsGranted,
          testTag = "perm_notifications",
          onClick = onRequestNotifications,
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      PermissionRow(
        icon = Icons.Outlined.Shield,
        label = stringResource(R.string.perm_battery_opt),
        granted = permissions.batteryUnrestricted,
        testTag = "perm_battery_opt",
        onClick = onRequestBattery,
      )
    }

    LiquidGlassCard(accentGlow = if (floatingServiceRunning) CyanGlow else GlassBorder) {
      SectionTitle("FLOATING CHARACTER OVERLAY")
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text =
          if (floatingServiceRunning) "Running persistently (260dp transparent overlay)."
          else "Stopped or awaiting Display Over Other Apps permission.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
      Spacer(modifier = Modifier.height(10.dp))
      SetupSwitchRow(
        label = stringResource(R.string.label_always_float),
        checked = alwaysFloatEnabled,
        testTag = "setup_switch_always_float",
        onCheckedChange = onToggleAlwaysFloat,
      )
      Spacer(modifier = Modifier.height(8.dp))
      SetupSwitchRow(
        label = stringResource(R.string.label_home_only_mode),
        checked = homeOnlyMode,
        testTag = "setup_switch_home_only",
        onCheckedChange = onToggleHomeOnlyMode,
      )
      Spacer(modifier = Modifier.height(8.dp))
      SetupSwitchRow(
        label = stringResource(R.string.label_auto_start_boot),
        checked = autoStartOnBoot,
        testTag = "setup_switch_auto_boot",
        onCheckedChange = onToggleAutoStartOnBoot,
      )
    }

    LiquidGlassCard(accentGlow = GlassBorder) {
      SectionTitle("ENVIRONMENT MONITOR SERVICE")
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text =
          if (serviceRunning)
            "Active (foregroundServiceType=dataSync). Sensors pause automatically when screen turns off."
          else
            "Paused. Start monitor for low-power event-driven light, step, thermal, and app context tracking.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
      Spacer(modifier = Modifier.height(12.dp))
      Button(
        onClick = onToggleService,
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("btn_toggle_service"),
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (serviceRunning) GlassSurfaceElevated else CyanGlow,
            contentColor = if (serviceRunning) TextPrimary else AmoledBlack,
          ),
        border = if (serviceRunning) BorderStroke(1.dp, GlassBorder) else null,
      ) {
        Text(
          text =
            if (serviceRunning) stringResource(R.string.btn_stop_service)
            else stringResource(R.string.btn_start_service),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    LiquidGlassCard(
      accentGlow = CyanGlow.copy(alpha = 0.55f),
      modifier = Modifier.testTag("card_setup_floating_store"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SectionTitle(stringResource(R.string.section_floating_store))
        Text(
          text = "$activeFloatingRigFormatBadge · $activeFloatingRigFpsBadge",
          style = MaterialTheme.typography.labelSmall,
          color = MintGlow,
          fontWeight = FontWeight.Bold,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = stringResource(R.string.desc_floating_store),
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
      Spacer(modifier = Modifier.height(6.dp))
      DiagnosticRow(
        label = "Active Floating Rig",
        value = activeFloatingRigName,
        valueColor = CyanGlow,
      )
      Spacer(modifier = Modifier.height(10.dp))
      Button(
        onClick = onOpenFloatingStore,
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("btn_setup_open_floating_store"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.btn_open_floating_store),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    // Settings -> Developer & Diagnostics (collapsed by default so everyday users see a clean interface)
    LiquidGlassCard(
      accentGlow = if (devDiagnosticsExpanded) CyanGlow.copy(alpha = 0.65f) else GlassBorder,
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable { devDiagnosticsExpanded = !devDiagnosticsExpanded }
            .padding(vertical = 4.dp)
            .testTag("btn_toggle_dev_diagnostics"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.BugReport,
            contentDescription = null,
            tint = CyanGlow,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            SectionTitle(stringResource(R.string.section_dev_diagnostics))
            Text(
              text =
                if (devDiagnosticsExpanded) "Cactus daemon, sysfs reader, Habit Vectors, JSON snapshots & Logcat"
                else "Tap for Cactus daemon, sysfs, Habit Vectors, JSON snapshots & Logcat",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
          }
        }
        Icon(
          imageVector =
            if (devDiagnosticsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
          contentDescription = if (devDiagnosticsExpanded) "Collapse Developer Diagnostics" else "Expand Developer Diagnostics",
          tint = CyanGlow,
        )
      }

      if (devDiagnosticsExpanded) {
        Spacer(modifier = Modifier.height(12.dp))

        OfflineAiDaemonCard(
          cactusStatus = cactusStatus,
          isTestingDaemon = isTestingDaemon,
          hasByokKeys = geminiApiKey.isNotBlank() || groqApiKey.isNotBlank(),
          moodColor = moodColor,
          onDownloadCactus = { onDownloadCactus(modelUrlInput, engineUrlInput) },
          onCancelDownload = onCancelCactusDownload,
          onRestartAndTestDaemon = onRestartAndTestDaemon,
          onDeleteCactus = onDeleteCactus,
        )

        Spacer(modifier = Modifier.height(12.dp))

        BackupRestoreCard(
          hasQuickBackup = hasQuickBackup,
          backupStatusMessage = backupStatusMessage,
          moodColor = moodColor,
          onSaveQuickBackup = onSaveQuickBackup,
          onRestoreQuickBackup = onRestoreQuickBackup,
          onExportBackupJson = onExportBackupJson,
          onImportBackupJson = onImportBackupJson,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Optional Root Sysfs Reader (OFF by default)
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(16.dp))
              .background(GlassSurface)
              .border(1.dp, if (rootModeEnabled) AmberGlow.copy(alpha = 0.5f) else GlassBorderSubtle, RoundedCornerShape(16.dp))
              .padding(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
              Text(
                text = stringResource(R.string.label_root_sysfs),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
              )
              Text(
                text = stringResource(R.string.desc_root_sysfs),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
            }
            Switch(
              checked = rootModeEnabled,
              onCheckedChange = onToggleRoot,
              modifier = Modifier.testTag("switch_root_sysfs"),
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = AmoledBlack,
                  checkedTrackColor = AmberGlow,
                  uncheckedThumbColor = TextSecondary,
                  uncheckedTrackColor = GlassSurfaceElevated,
                ),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          DiagnosticRow(
            label = "Telemetry Source",
            value = "${telemetry.sysfsPathUsed} (${if (telemetry.rootVerified) "su" else "standard"})",
            valueColor = if (telemetry.rootVerified) AmberGlow else MintGlow,
          )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Cactus Needle 3 + HTTP Daemon Diagnostics
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(16.dp))
              .background(GlassSurface)
              .border(1.dp, GlassBorderSubtle, RoundedCornerShape(16.dp))
              .padding(12.dp),
        ) {
          SectionTitle("CACTUS NEEDLE 3 · HTTP DAEMON (:${cactusStatus.activeDaemonPort})")
          Spacer(modifier = Modifier.height(6.dp))

          val activeMode =
            if (cactusStatus.isReady) CactusDaemonBrain.ENGINE_NEEDLE_3
            else DeterministicFallbackBrain.ENGINE_FALLBACK

          DiagnosticRow(
            label = "Active Mode",
            value = activeMode,
            valueColor = if (cactusStatus.isReady) CyanGlow else AmberGlow,
          )
          DiagnosticRow(
            label = "HTTP Daemon (127.0.0.1:${cactusStatus.activeDaemonPort})",
            value = if (cactusStatus.daemonRunning) "ONLINE" else "OFFLINE",
            valueColor = if (cactusStatus.daemonRunning) MintGlow else AmberGlow,
          )
          DiagnosticRow(
            label = "Engine Binary (${cactusStatus.enginePath.ifBlank { "no_backup/cactus/livingpet_cactus" }})",
            value =
              if (cactusStatus.engineDeployedExecutable)
                String.format(Locale.US, "READY (%.1f MB)", cactusStatus.engineSizeMb)
              else "NOT DEPLOYED",
            valueColor = if (cactusStatus.engineDeployedExecutable) CyanGlow else AmberGlow,
          )
          DiagnosticRow(
            label = "Model Weights (needle3.cact)",
            value =
              if (cactusStatus.modelSizeBytes > 0L)
                String.format(Locale.US, "%.1f MB", cactusStatus.modelSizeMb)
              else "NOT DOWNLOADED",
            valueColor = if (cactusStatus.modelSizeBytes > 5L * 1024L * 1024L) CyanGlow else AmberGlow,
          )

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedTextField(
            value = modelUrlInput,
            onValueChange = { modelUrlInput = it },
            label = { Text("Needle 3 Model URL (.cact)", style = MaterialTheme.typography.labelSmall) },
            singleLine = true,
            textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanGlow,
                unfocusedBorderColor = GlassBorderSubtle,
                focusedLabelColor = CyanGlow,
                unfocusedLabelColor = TextMuted,
              ),
            modifier = Modifier.fillMaxWidth().testTag("input_model_url"),
          )

          Spacer(modifier = Modifier.height(8.dp))

          OutlinedTextField(
            value = engineUrlInput,
            onValueChange = { engineUrlInput = it },
            label = { Text("Cactus ARM64 Binary URL", style = MaterialTheme.typography.labelSmall) },
            singleLine = true,
            textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanGlow,
                unfocusedBorderColor = GlassBorderSubtle,
                focusedLabelColor = CyanGlow,
                unfocusedLabelColor = TextMuted,
              ),
            modifier = Modifier.fillMaxWidth().testTag("input_engine_url"),
          )

          if (cactusStatus.isDownloading) {
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
              progress = { cactusStatus.downloadProgress.coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
              color = CyanGlow,
              trackColor = GlassSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text =
                "${(cactusStatus.downloadProgress * 100).toInt()}% · ${cactusStatus.downloadStageLabel}",
              style = MaterialTheme.typography.labelSmall,
              color = CyanGlow,
            )
          }

          if (cactusStatus.lastError != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Error: ${cactusStatus.lastError}",
              style = MaterialTheme.typography.labelSmall,
              color = CrimsonGlow,
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          @OptIn(ExperimentalLayoutApi::class)
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { onDownloadCactus(modelUrlInput, engineUrlInput) },
              enabled = !cactusStatus.isDownloading && !isTestingDaemon,
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .testTag("btn_download_needle"),
              shape = RoundedCornerShape(14.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = CyanGlow,
                  contentColor = AmoledBlack,
                ),
            ) {
              Icon(
                imageVector = Icons.Filled.CloudDownload,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text =
                  if (cactusStatus.isReady) "Re-download Needle 3"
                  else "Download Needle 3 + Engine",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }

            if (cactusStatus.modelSizeBytes > 0L || cactusStatus.engineLocalBytes > 0L) {
              OutlinedButton(
                onClick = onDeleteCactus,
                enabled = !cactusStatus.isDownloading && !isTestingDaemon,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_delete_needle"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                border = BorderStroke(1.dp, CrimsonGlow.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonGlow),
              ) {
                Icon(
                  imageVector = Icons.Filled.DeleteOutline,
                  contentDescription = "Delete downloaded model and binary",
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          OutlinedButton(
            onClick = onRestartAndTestDaemon,
            enabled = cactusStatus.isReady && !cactusStatus.isDownloading && !isTestingDaemon,
            modifier =
              Modifier.fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("btn_restart_test_daemon"),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
          ) {
            if (isTestingDaemon) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = CyanGlow,
              )
            } else {
              Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text =
                if (isTestingDaemon) "Testing /reset + /complete..."
                else "Restart & Test Cactus Daemon",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "DAEMON DIAGNOSTICS (/reset · /complete · log)",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 96.dp, max = 220.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0A1220))
                .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
                .verticalScroll(rememberScrollState())
                .padding(10.dp)
                .testTag("setup_daemon_diagnostics_box"),
          ) {
            val displayLog =
              buildString {
                append(cactusDiagnosticsText)
                if (cactusStatus.daemonLogTail.isNotBlank() &&
                  !cactusDiagnosticsText.contains(cactusStatus.daemonLogTail)
                ) {
                  append("\n\nLOG TAIL:\n").append(cactusStatus.daemonLogTail)
                }
              }
            Text(
              text = displayLog,
              softWrap = true,
              overflow = TextOverflow.Clip,
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontFamily = FontFamily.Monospace,
                  lineHeight = 16.sp,
                ),
              color = CyanGlow,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = "TELEMETRY & MOOD SIMULATORS",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("dev_sim_chips_row"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DevSimChip("Live Pulse", AmberGlow, "chip_live_pulse", onLivePulse)
          DevSimChip("Test Warm (43°C)", CrimsonGlow, "chip_sim_heat", onSimHeat)
          DevSimChip("Test Charge", CyanGlow, "chip_sim_charge", onSimCharge)
          DevSimChip("Test Sleep", SleepBlueGlow, "chip_sim_night", onSimNight)
        }

        Spacer(modifier = Modifier.height(14.dp))
        BrainConsoleTab(
          activeEngineLabel = activeEngineLabel,
          snapshot = snapshot,
          brainLogs = brainLogs,
          recentHabits = recentHabits,
          riveInfo = riveInfo,
          cactusDiagnosticsText = cactusDiagnosticsText,
          rollingStepStatus = rollingStepStatus,
          logcatEntries = logcatEntries,
          logFilterMode = logFilterMode,
          logSearchQuery = logSearchQuery,
          showSystemNoise = showSystemNoise,
          logcatPaused = logcatPaused,
          logcatStreaming = logcatStreaming,
          logcatStreamSource = logcatStreamSource,
          previousCrashSummary = previousCrashSummary,
          moodColor = moodColor,
          onForceThink = onForceThink,
          onConsolidateNow = onConsolidateNow,
          onSelectLogFilter = onSelectLogFilter,
          onLogSearchQueryChange = onLogSearchQueryChange,
          onToggleShowSystemNoise = onToggleShowSystemNoise,
          onToggleLogPause = onToggleLogPause,
          onClearLogs = onClearLogs,
          onDismissPreviousCrash = onDismissPreviousCrash,
          onFormatLogsForCopy = onFormatLogsForCopy,
          onExportRedactedReport = onFormatRedactedReport,
        )

        Spacer(modifier = Modifier.height(12.dp))

        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onReplayOnboarding,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("btn_replay_onboarding"),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            border = BorderStroke(1.dp, GlassBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
          ) {
            Text(
              text = "Replay 3-Step Welcome",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }

          OutlinedButton(
            onClick = onShowLauncherGuide,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .testTag("btn_advanced_launcher_guide"),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
          ) {
            Text(
              text = "Launcher Widget Guide",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        AboutAlwaysPossibleCard(
          integrityReport = integrityReport,
          moodColor = moodColor,
          onRunIntegrityCheck = onRunIntegrityCheck,
        )

        if (previousCrashSummary.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(12.dp))
          CrashIssueFallbackCard(
            crashSummary = null,
            accent = moodColor,
            onCopyRedactedCrashLog = onCopyRedactedCrashLog,
            onReportGitHubIssue = onReportGitHubIssue,
          )
        }
      }
    }
  }
}

@Composable
private fun DevSimChip(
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
      maxLines = 1,
      softWrap = false,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
    )
  }
}

@Composable
private fun OfflineAiDaemonCard(
  cactusStatus: CactusAssetsStatus,
  isTestingDaemon: Boolean,
  hasByokKeys: Boolean,
  moodColor: Color,
  onDownloadCactus: () -> Unit,
  onCancelDownload: () -> Unit,
  onRestartAndTestDaemon: () -> Unit,
  onDeleteCactus: () -> Unit,
) {
  val accent =
    when {
      cactusStatus.lastError != null -> CrimsonGlow
      !cactusStatus.hasEnoughStorage && !cactusStatus.isReady -> AmberGlow
      cactusStatus.daemonRunning -> MintGlow
      else -> moodColor.copy(alpha = 0.65f)
    }

  LiquidGlassCard(
    accentGlow = accent,
    modifier = Modifier.testTag("card_offline_ai"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
        Icon(Icons.Filled.Memory, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        SectionTitle(stringResource(R.string.section_offline_ai))
      }
      val stateLabel =
        when {
          cactusStatus.daemonRunning && cactusStatus.daemonPid != null ->
            "PID ${cactusStatus.daemonPid} · :${cactusStatus.activeDaemonPort}"
          cactusStatus.daemonRunning -> "RUNNING :${cactusStatus.activeDaemonPort}"
          cactusStatus.isReady -> "INSTALLED"
          else -> "OFFLINE"
        }
      Box(
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .background(GlassSurfaceElevated)
            .border(0.75.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
      ) {
        Text(
          text = stateLabel,
          style = MaterialTheme.typography.labelSmall,
          color = if (cactusStatus.daemonRunning) MintGlow else CyanGlow,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    DiagnosticRow(
      label = "Local Model + Engine",
      value =
        if (cactusStatus.isReady)
          String.format(Locale.US, "%.1f MB + %.1f MB ready", cactusStatus.modelSizeMb, cactusStatus.engineSizeMb)
        else if (cactusStatus.resumablePartialBytes > 0L)
          String.format(Locale.US, "Paused (%.1f MB partial)", cactusStatus.resumablePartialBytes / (1024f * 1024f))
        else "Not installed",
      valueColor = if (cactusStatus.isReady) CyanGlow else AmberGlow,
    )
    DiagnosticRow(
      label = "Storage Check (StatFs)",
      value =
        if (cactusStatus.freeStorageBytes > 0L)
          String.format(Locale.US, "%.0f MB free (need %.0f MB)", cactusStatus.freeStorageMb, cactusStatus.requiredStorageMb)
        else "Checking storage…",
      valueColor = if (cactusStatus.hasEnoughStorage) MintGlow else CrimsonGlow,
    )
    DiagnosticRow(
      label = "Checksum & Fallback",
      value =
        buildString {
          append(if (cactusStatus.modelSha256.isNotBlank()) "SHA-256 Verified · " else "Checksum Ready · ")
          append(if (hasByokKeys) "Auto BYOK Gemini/Groq" else "Local Brain Fallback")
        },
      valueColor = if (hasByokKeys) CyanGlow else TextSecondary,
    )

    if (cactusStatus.isDownloading) {
      Spacer(modifier = Modifier.height(8.dp))
      LinearProgressIndicator(
        progress = { cactusStatus.downloadProgress.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
        color = CyanGlow,
        trackColor = GlassSurface,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "${(cactusStatus.downloadProgress * 100).toInt()}% · ${cactusStatus.downloadStageLabel}",
        style = MaterialTheme.typography.labelSmall,
        color = CyanGlow,
      )
    } else if (cactusStatus.downloadStageLabel.isNotBlank() && cactusStatus.downloadStageLabel != "Idle") {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = cactusStatus.downloadStageLabel,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
    }

    if (cactusStatus.lastError != null) {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = cactusStatus.lastError,
        style = MaterialTheme.typography.labelSmall,
        color = CrimsonGlow,
      )
    }

    Spacer(modifier = Modifier.height(10.dp))
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = onDownloadCactus,
        enabled = !cactusStatus.isDownloading && !isTestingDaemon,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_offline_ai_download"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
      ) {
        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text =
            when {
              cactusStatus.isReady -> "Update / Verify"
              cactusStatus.resumablePartialBytes > 0L -> "Resume Download"
              else -> "Install Offline AI"
            },
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (cactusStatus.isDownloading || cactusStatus.resumablePartialBytes > 0L) {
        OutlinedButton(
          onClick = onCancelDownload,
          enabled = !isTestingDaemon,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_offline_ai_cancel"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.6f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow),
        ) {
          Text(
            text = stringResource(R.string.btn_cancel_download),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (cactusStatus.isReady) {
        OutlinedButton(
          onClick = onRestartAndTestDaemon,
          enabled = !cactusStatus.isDownloading && !isTestingDaemon,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_offline_ai_test"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.6f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = MintGlow),
        ) {
          Text(
            text = if (isTestingDaemon) "Testing…" else "Test PID",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (cactusStatus.modelSizeBytes > 0L || cactusStatus.engineLocalBytes > 0L || cactusStatus.resumablePartialBytes > 0L) {
        OutlinedButton(
          onClick = onDeleteCactus,
          enabled = !cactusStatus.isDownloading && !isTestingDaemon,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_offline_ai_delete"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          border = BorderStroke(1.dp, CrimsonGlow.copy(alpha = 0.55f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonGlow),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = "Delete offline AI assets",
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun BackupRestoreCard(
  hasQuickBackup: Boolean,
  backupStatusMessage: String?,
  moodColor: Color,
  onSaveQuickBackup: () -> Unit,
  onRestoreQuickBackup: () -> Unit,
  onExportBackupJson: () -> Unit,
  onImportBackupJson: () -> Unit,
) {
  LiquidGlassCard(
    accentGlow = moodColor.copy(alpha = 0.55f),
    modifier = Modifier.testTag("card_backup_restore"),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Filled.Backup, contentDescription = null, tint = CyanGlow, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      SectionTitle(stringResource(R.string.section_backup_restore))
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Save or export your favorites, active themes, overlay mode & OTA channel. API keys are never exported.",
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
    )
    Spacer(modifier = Modifier.height(10.dp))

    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = onSaveQuickBackup,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_backup_save_snapshot"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
      ) {
        Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.btn_backup_now),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }

      OutlinedButton(
        onClick = onRestoreQuickBackup,
        enabled = hasQuickBackup,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_backup_restore_snapshot"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, if (hasQuickBackup) MintGlow.copy(alpha = 0.65f) else GlassBorderSubtle),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (hasQuickBackup) MintGlow else TextMuted),
      ) {
        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.btn_restore_now),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }

      OutlinedButton(
        onClick = onExportBackupJson,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_backup_export_json"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, GlassBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
      ) {
        Text(
          text = stringResource(R.string.btn_backup_export_json),
          style = MaterialTheme.typography.labelSmall,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }

      OutlinedButton(
        onClick = onImportBackupJson,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_backup_import_json"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, GlassBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
      ) {
        Text(
          text = stringResource(R.string.btn_backup_import_json),
          style = MaterialTheme.typography.labelSmall,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (!backupStatusMessage.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = backupStatusMessage,
        style = MaterialTheme.typography.labelSmall,
        color = CyanGlow,
        modifier = Modifier.testTag("backup_status_message"),
      )
    }
  }
}

@Composable
private fun ByokSettingsCard(
  geminiApiKey: String,
  groqApiKey: String,
  autoGenerateMissingEmotions: Boolean,
  offlineQueueCount: Int,
  byokUiState: ByokKeyUiState,
  moodColor: Color,
  onUpdateGeminiApiKey: (String) -> Unit,
  onClearGeminiApiKey: () -> Unit,
  onTestGeminiApiKey: () -> Unit,
  onUpdateGroqApiKey: (String) -> Unit,
  onClearGroqApiKey: () -> Unit,
  onTestGroqApiKey: () -> Unit,
  onToggleAutoGenerateEmotions: (Boolean) -> Unit,
) {
  var showGemini by remember { mutableStateOf(false) }
  var showGroq by remember { mutableStateOf(false) }

  LiquidGlassCard(accentGlow = moodColor.copy(alpha = 0.55f)) {
    Row(
      modifier = Modifier.fillMaxWidth().testTag("card_byok_settings"),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
        Icon(
          imageVector = Icons.Filled.Key,
          contentDescription = null,
          tint = CyanGlow,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        SectionTitle(stringResource(R.string.section_byok_keys))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (offlineQueueCount > 0) {
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .background(AmberGlow.copy(alpha = 0.14f))
                .border(0.75.dp, AmberGlow.copy(alpha = 0.5f), RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .testTag("byok_offline_queue_pill"),
          ) {
            Text(
              text = "QUEUED: $offlineQueueCount",
              style = MaterialTheme.typography.labelSmall,
              color = AmberGlow,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(50))
              .background(GlassSurfaceElevated)
              .border(0.75.dp, MintGlow.copy(alpha = 0.45f), RoundedCornerShape(50))
              .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(
            text = "LOCAL ONLY",
            style = MaterialTheme.typography.labelSmall,
            color = MintGlow,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text =
        if (offlineQueueCount > 0)
          "${stringResource(R.string.byok_privacy_note)} ($offlineQueueCount offline task(s) queued cleanly; local fallback active.)"
        else stringResource(R.string.byok_privacy_note),
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
    )

    Spacer(modifier = Modifier.height(10.dp))
    OutlinedTextField(
      value = geminiApiKey,
      onValueChange = onUpdateGeminiApiKey,
      label = { Text(stringResource(R.string.label_gemini_api_key), style = MaterialTheme.typography.labelSmall) },
      placeholder = { Text(stringResource(R.string.hint_gemini_api_key), style = MaterialTheme.typography.labelSmall, color = TextMuted) },
      singleLine = true,
      visualTransformation = if (showGemini) VisualTransformation.None else PasswordVisualTransformation(),
      trailingIcon = {
        IconButton(
          onClick = { showGemini = !showGemini },
          modifier = Modifier.testTag("toggle_settings_gemini_visibility"),
        ) {
          Icon(
            imageVector = if (showGemini) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            contentDescription = if (showGemini) "Hide Gemini key" else "Show Gemini key",
            tint = TextSecondary,
          )
        }
      },
      textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = CyanGlow,
          unfocusedBorderColor = GlassBorderSubtle,
          focusedLabelColor = CyanGlow,
          unfocusedLabelColor = TextMuted,
        ),
      modifier = Modifier.fillMaxWidth().testTag("input_settings_gemini_key"),
    )

    Spacer(modifier = Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = onTestGeminiApiKey,
        enabled = !byokUiState.isTestingGemini && geminiApiKey.isNotBlank(),
        modifier =
          Modifier.weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("btn_test_gemini_key"),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
      ) {
        if (byokUiState.isTestingGemini) {
          CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = CyanGlow)
          Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
          text = if (byokUiState.isTestingGemini) "Testing..." else stringResource(R.string.btn_key_test),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }

      OutlinedButton(
        onClick = onClearGeminiApiKey,
        enabled = geminiApiKey.isNotBlank() && !byokUiState.isTestingGemini,
        modifier =
          Modifier.weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("btn_clear_gemini_key"),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CrimsonGlow.copy(alpha = 0.5f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonGlow),
      ) {
        Text(
          text = stringResource(R.string.btn_key_clear),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (!byokUiState.geminiTestMessage.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = byokUiState.geminiTestMessage,
        style = MaterialTheme.typography.labelSmall,
        color =
          when (byokUiState.geminiTestSuccess) {
            true -> MintGlow
            false -> CrimsonGlow
            null -> TextSecondary
          },
        modifier = Modifier.testTag("byok_gemini_status"),
      )
    }

    Spacer(modifier = Modifier.height(10.dp))
    OutlinedTextField(
      value = groqApiKey,
      onValueChange = onUpdateGroqApiKey,
      label = { Text(stringResource(R.string.label_groq_api_key), style = MaterialTheme.typography.labelSmall) },
      placeholder = { Text(stringResource(R.string.hint_groq_api_key), style = MaterialTheme.typography.labelSmall, color = TextMuted) },
      singleLine = true,
      visualTransformation = if (showGroq) VisualTransformation.None else PasswordVisualTransformation(),
      trailingIcon = {
        IconButton(
          onClick = { showGroq = !showGroq },
          modifier = Modifier.testTag("toggle_settings_groq_visibility"),
        ) {
          Icon(
            imageVector = if (showGroq) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            contentDescription = if (showGroq) "Hide Groq key" else "Show Groq key",
            tint = TextSecondary,
          )
        }
      },
      textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = AmberGlow,
          unfocusedBorderColor = GlassBorderSubtle,
          focusedLabelColor = AmberGlow,
          unfocusedLabelColor = TextMuted,
        ),
      modifier = Modifier.fillMaxWidth().testTag("input_settings_groq_key"),
    )

    Spacer(modifier = Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = onTestGroqApiKey,
        enabled = !byokUiState.isTestingGroq && groqApiKey.isNotBlank(),
        modifier =
          Modifier.weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("btn_test_groq_key"),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow),
      ) {
        if (byokUiState.isTestingGroq) {
          CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AmberGlow)
          Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
          text = if (byokUiState.isTestingGroq) "Testing..." else stringResource(R.string.btn_key_test),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }

      OutlinedButton(
        onClick = onClearGroqApiKey,
        enabled = groqApiKey.isNotBlank() && !byokUiState.isTestingGroq,
        modifier =
          Modifier.weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("btn_clear_groq_key"),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CrimsonGlow.copy(alpha = 0.5f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonGlow),
      ) {
        Text(
          text = stringResource(R.string.btn_key_clear),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (!byokUiState.groqTestMessage.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = byokUiState.groqTestMessage,
        style = MaterialTheme.typography.labelSmall,
        color =
          when (byokUiState.groqTestSuccess) {
            true -> MintGlow
            false -> CrimsonGlow
            null -> TextSecondary
          },
        modifier = Modifier.testTag("byok_groq_status"),
      )
    }

    Spacer(modifier = Modifier.height(10.dp))
    SetupSwitchRow(
      label = stringResource(R.string.label_auto_generate_emotions),
      checked = autoGenerateMissingEmotions,
      testTag = "setup_switch_auto_generate_emotions",
      onCheckedChange = onToggleAutoGenerateEmotions,
    )
  }
}

@Composable
private fun AboutAlwaysPossibleCard(
  integrityReport: IntegrityReport,
  moodColor: Color,
  onRunIntegrityCheck: () -> Unit,
) {
  LiquidGlassCard(accentGlow = if (integrityReport.passed) CyanGlow else AmberGlow) {
    Row(
      modifier = Modifier.fillMaxWidth().testTag("about_always_possible_card"),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.VerifiedUser,
          contentDescription = null,
          tint = if (integrityReport.passed) CyanGlow else AmberGlow,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        SectionTitle(stringResource(R.string.about_always_possible_title))
      }
      Surface(
        onClick = onRunIntegrityCheck,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_verify_integrity"),
        shape = RoundedCornerShape(10.dp),
        color = moodColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, moodColor.copy(alpha = 0.55f)),
      ) {
        Text(
          text = stringResource(R.string.btn_verify_integrity),
          style = MaterialTheme.typography.labelSmall,
          color = moodColor,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.about_always_possible_desc),
      style = MaterialTheme.typography.bodyMedium,
      color = TextSecondary,
    )

    Spacer(modifier = Modifier.height(10.dp))
    DiagnosticRow(
      label = "Brand Owner",
      value = AlwaysPossibleIdentity.BRAND_OWNER,
      valueColor = CyanGlow,
    )
    DiagnosticRow(
      label = "Attribution",
      value = AlwaysPossibleIdentity.POWERED_BY,
      valueColor = CyanGlow,
    )
    DiagnosticRow(
      label = "Runtime Integrity",
      value = if (integrityReport.passed) "VERIFIED" else "ATTENTION",
      valueColor = if (integrityReport.passed) Color(0xFF00E676) else AmberGlow,
    )

    Spacer(modifier = Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      integrityReport.checks.forEach { item ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(GlassSurface)
              .border(0.75.dp, GlassBorderSubtle, RoundedCornerShape(10.dp))
              .padding(horizontal = 10.dp, vertical = 7.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = item.label,
              style = MaterialTheme.typography.labelSmall,
              color = TextPrimary,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = item.detail,
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
          }
          Text(
            text = if (item.passed) "PASS" else "FAIL",
            style = MaterialTheme.typography.labelSmall,
            color = if (item.passed) CyanGlow else CrimsonGlow,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun PermissionRow(
  icon: ImageVector,
  label: String,
  granted: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(GlassSurface)
        .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (granted) CyanGlow else TextSecondary,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = TextPrimary,
      )
    }
    if (granted) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = stringResource(R.string.label_granted),
          tint = CyanGlow,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = stringResource(R.string.label_granted),
          style = MaterialTheme.typography.labelSmall,
          color = CyanGlow,
        )
      }
    } else {
      Surface(
        onClick = onClick,
        modifier = Modifier.minimumInteractiveComponentSize().testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = AmberGlow.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.55f)),
      ) {
        Text(
          text = stringResource(R.string.btn_grant),
          style = MaterialTheme.typography.labelSmall,
          color = AmberGlow,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
      }
    }
  }
}

@Composable
private fun DiagnosticRow(label: String, value: String, valueColor: Color = CyanGlow) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    Text(text = value, style = MaterialTheme.typography.labelSmall, color = valueColor)
  }
}

@Composable
private fun SetupSwitchRow(
  label: String,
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
        .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = TextPrimary,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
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
private fun OtaUpdatesCard(
  state: OtaUpdateUiState,
  rootModeEnabled: Boolean,
  allowMeteredDownloads: Boolean,
  moodColor: Color,
  onToggleAllowMeteredDownloads: (Boolean) -> Unit,
  onSelectChannel: (UpdateChannel) -> Unit,
  onCheckForUpdates: () -> Unit,
  onOpenUpdateDialog: () -> Unit,
  onDownloadAndInstall: () -> Unit,
  onCancelDownload: () -> Unit,
) {
  val accent =
    when {
      state.errorMessage != null -> CrimsonGlow
      state.availableUpdate != null -> CyanGlow
      else -> moodColor.copy(alpha = 0.7f)
    }

  LiquidGlassCard(accentGlow = accent) {
    Row(
      modifier = Modifier.fillMaxWidth().testTag("ota_updates_card"),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.SystemUpdate,
          contentDescription = null,
          tint = CyanGlow,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        SectionTitle(stringResource(R.string.section_updates))
      }
      Box(
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .background(GlassSurfaceElevated)
            .border(0.75.dp, CyanGlow.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text(
          text = "v${state.currentVersion}",
          style = MaterialTheme.typography.labelSmall,
          color = CyanGlow,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
    DiagnosticRow(
      label = "Device Mode",
      value =
        if (rootModeEnabled) "Root Enhancements Active · arm64 APK"
        else "${stringResource(R.string.ota_non_rooted_badge)} · arm64 APK",
      valueColor = if (rootModeEnabled) AmberGlow else MintGlow,
    )
    DiagnosticRow(
      label = "GitHub Source",
      value = "${UpdateManager.GITHUB_OWNER}/${UpdateManager.GITHUB_REPO}",
      valueColor = TextSecondary,
    )
    DiagnosticRow(
      label = "Release Channel",
      value =
        if (state.channel == UpdateChannel.STABLE_ONLY) "Stable Only"
        else "Alpha / Beta / RC + Stable",
      valueColor = if (state.channel == UpdateChannel.STABLE_ONLY) CyanGlow else AmberGlow,
    )

    Spacer(modifier = Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      UpdateChannel.entries.forEach { ch ->
        val selected = state.channel == ch
        val chipColor = if (ch == UpdateChannel.STABLE_ONLY) CyanGlow else AmberGlow
        val tag =
          if (ch == UpdateChannel.STABLE_ONLY) "ota_channel_stable"
          else "ota_channel_prerelease"
        Surface(
          onClick = { onSelectChannel(ch) },
          enabled = !state.isChecking && !state.isDownloading && !state.isVerifying,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag(tag),
          shape = RoundedCornerShape(12.dp),
          color = if (selected) chipColor.copy(alpha = 0.18f) else GlassSurface,
          border =
            BorderStroke(
              width = if (selected) 1.25.dp else 0.75.dp,
              color = if (selected) chipColor else GlassBorderSubtle,
            ),
        ) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text =
                if (ch == UpdateChannel.STABLE_ONLY) stringResource(R.string.ota_channel_stable)
                else stringResource(R.string.ota_channel_prerelease),
              style = MaterialTheme.typography.labelSmall,
              color = if (selected) chipColor else TextSecondary,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))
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
          text = stringResource(R.string.label_allow_metered_downloads),
          style = MaterialTheme.typography.bodySmall,
          color = TextPrimary,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(R.string.desc_allow_metered_downloads),
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
      Switch(
        checked = allowMeteredDownloads,
        onCheckedChange = onToggleAllowMeteredDownloads,
        modifier = Modifier.testTag("switch_allow_metered_downloads"),
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = AmoledBlack,
            checkedTrackColor = AmberGlow,
            uncheckedThumbColor = TextSecondary,
            uncheckedTrackColor = GlassSurfaceElevated,
          ),
      )
    }

    if (state.isDownloading || state.isVerifying) {
      Spacer(modifier = Modifier.height(10.dp))
      LinearProgressIndicator(
        progress = { state.downloadProgress.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
        color = CyanGlow,
        trackColor = GlassSurface,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = state.statusMessage,
        style = MaterialTheme.typography.labelSmall,
        color = CyanGlow,
      )
    } else {
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = state.errorMessage ?: state.statusMessage,
        style = MaterialTheme.typography.labelSmall,
        color = if (state.errorMessage != null) CrimsonGlow else TextSecondary,
        modifier = Modifier.testTag("ota_status_text"),
      )
    }

    if (state.resumablePartialBytes > 0L && !state.isDownloading) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = String.format(Locale.US, "Resumable APK part: %.2f MB saved", state.resumablePartialBytes / (1024.0 * 1024.0)),
        style = MaterialTheme.typography.labelSmall,
        color = MintGlow,
        modifier = Modifier.testTag("ota_resumable_bytes_text"),
      )
    }

    Spacer(modifier = Modifier.height(12.dp))
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = onCheckForUpdates,
        enabled = !state.isChecking && !state.isDownloading && !state.isVerifying,
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("btn_check_updates"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = CyanGlow,
            contentColor = AmoledBlack,
          ),
      ) {
        if (state.isChecking) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = AmoledBlack,
          )
        } else {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text =
            if (state.isChecking) "Checking..."
            else stringResource(R.string.btn_check_updates),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (state.isDownloading || state.resumablePartialBytes > 0L) {
        OutlinedButton(
          onClick = onCancelDownload,
          enabled = !state.isVerifying,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("btn_ota_cancel_download"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.65f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow),
        ) {
          Text(
            text = stringResource(R.string.btn_cancel_download),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      val available = state.availableUpdate
      if (available != null) {
        OutlinedButton(
          onClick = {
            if (state.verifiedApkFile != null) onDownloadAndInstall() else onOpenUpdateDialog()
          },
          enabled = !state.isDownloading && !state.isVerifying,
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag(
                if (state.verifiedApkFile != null) "btn_install_verified_apk"
                else "btn_open_update_dialog",
              ),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.65f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
        ) {
          Icon(
            imageVector = Icons.Filled.InstallMobile,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text =
              when {
                state.verifiedApkFile != null -> "Install ${available.tagName}"
                state.resumablePartialBytes > 0L -> "Resume"
                else -> "View ${available.tagName}"
              },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
fun OtaUpdateDialog(
  state: OtaUpdateUiState,
  onDownloadAndInstall: () -> Unit,
  onCancelDownload: () -> Unit = {},
  onDismiss: () -> Unit,
) {
  val update = state.availableUpdate ?: return
  val isVerifiedReady = state.verifiedApkFile != null && state.verifiedApkFile.exists()
  val releaseSizeMb = String.format(Locale.US, "%.2f", update.apkSizeBytes / (1024.0 * 1024.0))

  Dialog(onDismissRequest = onDismiss) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(24.dp))
          .background(
            Brush.verticalGradient(
              listOf(ObsidianSurface, AmoledBlack),
            ),
          )
          .border(
            width = 1.25.dp,
            brush =
              Brush.linearGradient(
                listOf(CyanGlow.copy(alpha = 0.75f), GlassBorder),
              ),
            shape = RoundedCornerShape(24.dp),
          )
          .padding(18.dp)
          .testTag("ota_update_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.SystemUpdate,
              contentDescription = null,
              tint = CyanGlow,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = update.tagName,
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
              fontWeight = FontWeight.Bold,
            )
          }

          val badgeColor = if (update.isPrerelease) AmberGlow else CyanGlow
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .background(badgeColor.copy(alpha = 0.16f))
                .border(1.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Text(
              text = if (update.isPrerelease) "PRE-RELEASE" else "STABLE",
              style = MaterialTheme.typography.labelSmall,
              color = badgeColor,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = update.releaseName,
          style = MaterialTheme.typography.bodyMedium,
          color = CyanGlow,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            buildString {
              append("${update.apkFileName} · $releaseSizeMb MB")
              if (update.sha256SumsUrl != null) append(" · SHA-256 Protected")
            },
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )

        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "RELEASE NOTES",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 96.dp, max = 230.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(GlassSurface)
              .border(1.dp, GlassBorderSubtle, RoundedCornerShape(14.dp))
              .verticalScroll(rememberScrollState())
              .padding(12.dp),
        ) {
          Text(
            text = formatMarkdownReleaseNotes(update.releaseNotesMarkdown),
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = TextPrimary,
          )
        }

        if (state.isDownloading || state.isVerifying || state.downloadProgress > 0f) {
          Spacer(modifier = Modifier.height(12.dp))
          LinearProgressIndicator(
            progress = { state.downloadProgress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
            color = CyanGlow,
            trackColor = GlassSurfaceElevated,
          )
          Spacer(modifier = Modifier.height(6.dp))
          val pct = (state.downloadProgress * 100f).toInt().coerceIn(0, 100)
          val totalMb =
            if (state.totalBytes > 0L) String.format(Locale.US, "%.2f", state.totalMb)
            else releaseSizeMb
          val dlMb = String.format(Locale.US, "%.2f", state.downloadedMb)
          Text(
            text =
              when {
                state.isVerifying -> state.statusMessage
                state.isDownloading -> "$pct% · $dlMb / $totalMb MB"
                isVerifiedReady -> state.statusMessage
                else -> state.statusMessage
              },
            style = MaterialTheme.typography.labelSmall,
            color = CyanGlow,
          )
        }

        if (state.errorMessage != null) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = state.errorMessage,
            style = MaterialTheme.typography.labelSmall,
            color = CrimsonGlow,
          )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = {
              if (state.isDownloading || state.resumablePartialBytes > 0L) onCancelDownload()
              else onDismiss()
            },
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("btn_ota_dismiss"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, GlassBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
          ) {
            Text(
              text =
                if (state.isDownloading || state.resumablePartialBytes > 0L)
                  stringResource(R.string.btn_cancel_download)
                else stringResource(R.string.btn_ota_later),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Button(
            onClick = onDownloadAndInstall,
            enabled = !state.isDownloading && !state.isVerifying,
            modifier =
              Modifier.weight(1.4f)
                .minimumInteractiveComponentSize()
                .testTag("btn_ota_download_install"),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = CyanGlow,
                contentColor = AmoledBlack,
              ),
          ) {
            Icon(
              imageVector =
                if (isVerifiedReady) Icons.Filled.InstallMobile
                else Icons.Filled.CloudDownload,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text =
                when {
                  state.isDownloading -> "Downloading..."
                  state.isVerifying -> "Verifying..."
                  isVerifiedReady -> stringResource(R.string.btn_ota_install_now)
                  state.resumablePartialBytes > 0L -> "Resume Download"
                  else -> stringResource(R.string.btn_ota_download_install)
                },
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

private fun formatMarkdownReleaseNotes(markdown: String): String {
  return markdown
    .lineSequence()
    .map { rawLine ->
      val line = rawLine.trimEnd()
      when {
        line.startsWith("### ") -> "\n▸ ${line.removePrefix("### ").trim()}"
        line.startsWith("## ") -> "\n◆ ${line.removePrefix("## ").trim()}"
        line.startsWith("# ") -> "${line.removePrefix("# ").trim()}"
        line.startsWith("- ") -> "• ${line.removePrefix("- ").trim()}"
        line.startsWith("* ") -> "• ${line.removePrefix("* ").trim()}"
        else -> line
      }
    }
    .joinToString("\n")
    .replace("**", "")
    .replace("`", "")
    .trim()
}

@Composable
internal fun DailyInteractionsAndQuietHoursCard(
  hapticFeedbackEnabled: Boolean,
  quietHoursEnabled: Boolean,
  quietHoursStartHour: Int,
  quietHoursEndHour: Int,
  launcherPolicyLabel: String,
  launcherStatusMessage: String?,
  moodColor: Color,
  onToggleHapticFeedback: (Boolean) -> Unit,
  onToggleQuietHours: (Boolean) -> Unit,
  onChangeQuietSchedule: (Int, Int) -> Unit,
  onTriggerSelfHealNow: () -> Unit,
) {
  LiquidGlassCard(
    accentGlow = (if (quietHoursEnabled) SleepBlueGlow else moodColor).copy(alpha = 0.48f),
    modifier = Modifier.testTag("card_quiet_hours"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
        Icon(
          imageVector = Icons.Filled.NightlightRound,
          contentDescription = null,
          tint = if (quietHoursEnabled) SleepBlueGlow else CyanGlow,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        SectionTitle(stringResource(R.string.section_daily_interactions))
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
        Text(
          text = stringResource(R.string.label_haptic_feedback),
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(R.string.desc_haptic_feedback),
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
      Switch(
        checked = hapticFeedbackEnabled,
        onCheckedChange = onToggleHapticFeedback,
        modifier = Modifier.testTag("switch_haptic_feedback"),
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = AmoledBlack,
            checkedTrackColor = CyanGlow,
            uncheckedThumbColor = TextSecondary,
            uncheckedTrackColor = GlassSurfaceElevated,
          ),
      )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
        Text(
          text = stringResource(R.string.label_quiet_hours),
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(R.string.desc_quiet_hours),
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
      Switch(
        checked = quietHoursEnabled,
        onCheckedChange = onToggleQuietHours,
        modifier = Modifier.testTag("switch_quiet_hours"),
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = AmoledBlack,
            checkedTrackColor = SleepBlueGlow,
            uncheckedThumbColor = TextSecondary,
            uncheckedTrackColor = GlassSurfaceElevated,
          ),
      )
    }

    if (quietHoursEnabled) {
      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GlassSurfaceElevated)
            .border(1.dp, SleepBlueGlow.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
          Text(
            text = "START",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = {
                val prev = (quietHoursStartHour + 23) % 24
                onChangeQuietSchedule(prev, quietHoursEndHour)
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_quiet_start_dec"),
            ) {
              Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = "Decrease quiet start hour",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
            Text(
              text = String.format(Locale.US, "%02d:00", quietHoursStartHour),
              style = MaterialTheme.typography.titleMedium,
              color = SleepBlueGlow,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.testTag("txt_quiet_start_hour"),
            )
            IconButton(
              onClick = {
                val next = (quietHoursStartHour + 1) % 24
                onChangeQuietSchedule(next, quietHoursEndHour)
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_quiet_start_inc"),
            ) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Increase quiet start hour",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
          Text(
            text = "WAKE",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = {
                val prev = (quietHoursEndHour + 23) % 24
                onChangeQuietSchedule(quietHoursStartHour, prev)
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_quiet_end_dec"),
            ) {
              Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = "Decrease quiet wake hour",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
            Text(
              text = String.format(Locale.US, "%02d:00", quietHoursEndHour),
              style = MaterialTheme.typography.titleMedium,
              color = CyanGlow,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.testTag("txt_quiet_end_hour"),
            )
            IconButton(
              onClick = {
                val next = (quietHoursEndHour + 1) % 24
                onChangeQuietSchedule(quietHoursStartHour, next)
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_quiet_end_inc"),
            ) {
              Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Increase quiet wake hour",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = stringResource(R.string.section_launcher_reliability),
      style = MaterialTheme.typography.labelSmall,
      color = TextMuted,
      fontWeight = FontWeight.Bold,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = "Adaptive profile: $launcherPolicyLabel (screen-off animation pause + unlock watchdog)",
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      modifier = Modifier.testTag("txt_launcher_policy"),
    )
    if (!launcherStatusMessage.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = launcherStatusMessage,
        style = MaterialTheme.typography.labelSmall,
        color = MintGlow,
        modifier = Modifier.testTag("txt_launcher_watchdog_status"),
      )
    }
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(
      onClick = onTriggerSelfHealNow,
      modifier =
        Modifier.fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("btn_self_heal_widgets"),
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.55f)),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
    ) {
      Icon(
        imageVector = Icons.Filled.Refresh,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = stringResource(R.string.btn_self_heal_widgets),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
internal fun CrashIssueFallbackCard(
  crashSummary: String?,
  accent: Color,
  onCopyRedactedCrashLog: () -> Unit,
  onReportGitHubIssue: () -> Unit,
) {
  LiquidGlassCard(
    accentGlow = (if (!crashSummary.isNullOrBlank()) AmberGlow else accent).copy(alpha = 0.5f),
    modifier = Modifier.testTag("card_crash_issue_fallback"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Filled.BugReport,
        contentDescription = null,
        tint = if (!crashSummary.isNullOrBlank()) AmberGlow else CyanGlow,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      SectionTitle(stringResource(R.string.section_crash_issue_fallback))
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.desc_crash_issue_fallback),
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
    )
    if (!crashSummary.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = crashSummary,
        style = MaterialTheme.typography.labelSmall,
        color = AmberGlow,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AmberGlow.copy(alpha = 0.10f))
            .border(1.dp, AmberGlow.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
            .padding(8.dp),
      )
    }
    Spacer(modifier = Modifier.height(10.dp))
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = onCopyRedactedCrashLog,
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("btn_copy_redacted_crash_log"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
      ) {
        Icon(
          imageVector = Icons.Filled.ContentCopy,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.btn_copy_redacted_crash_log),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Button(
        onClick = onReportGitHubIssue,
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("btn_open_github_issue"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AmberGlow, contentColor = AmoledBlack),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.btn_open_github_issue),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
internal fun MeteredDownloadConfirmDialog(
  networkLabel: String,
  assetSummary: String,
  onDownloadOnce: () -> Unit,
  onAllowAlways: () -> Unit,
  onWaitWifi: () -> Unit,
) {
  Dialog(onDismissRequest = onWaitWifi) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(24.dp))
          .background(Brush.verticalGradient(listOf(ObsidianSurface, AmoledBlack)))
          .border(1.25.dp, AmberGlow.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
          .padding(18.dp)
          .testTag("dialog_metered_download_guard"),
    ) {
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.dialog_metered_title),
          style = MaterialTheme.typography.titleMedium,
          color = AmberGlow,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "$networkLabel · $assetSummary",
          style = MaterialTheme.typography.labelSmall,
          color = CyanGlow,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(R.string.dialog_metered_body),
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
          onClick = onDownloadOnce,
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("btn_metered_download_once"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
        ) {
          Text(
            text = stringResource(R.string.btn_metered_download_once),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        OutlinedButton(
          onClick = onAllowAlways,
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("btn_metered_allow_always"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.65f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow),
        ) {
          Text(
            text = stringResource(R.string.btn_metered_allow_always),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
        OutlinedButton(
          onClick = onWaitWifi,
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("btn_metered_wait_wifi"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, GlassBorder),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
        ) {
          Text(
            text = stringResource(R.string.btn_metered_wait_wifi),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
  }
}



