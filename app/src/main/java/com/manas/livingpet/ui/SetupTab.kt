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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import com.manas.livingpet.R
import com.manas.livingpet.brain.CactusAssetsStatus
import com.manas.livingpet.brain.CactusDaemonBrain
import com.manas.livingpet.brain.CactusModelManager
import com.manas.livingpet.brain.DeterministicFallbackBrain
import com.manas.livingpet.core.SysfsTelemetry
import com.manas.livingpet.security.AlwaysPossibleIdentity
import com.manas.livingpet.security.IntegrityReport
import com.manas.livingpet.ui.theme.AmberGlow
import com.manas.livingpet.ui.theme.AmoledBlack
import com.manas.livingpet.ui.theme.CrimsonGlow
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.GlassBorder
import com.manas.livingpet.ui.theme.GlassBorderSubtle
import com.manas.livingpet.ui.theme.GlassSurface
import com.manas.livingpet.ui.theme.GlassSurfaceElevated
import com.manas.livingpet.ui.theme.TextMuted
import com.manas.livingpet.ui.theme.TextPrimary
import com.manas.livingpet.ui.theme.TextSecondary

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
  moodColor: Color,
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
) {
  var modelUrlInput by remember(cactusStatus.modelUrl) { mutableStateOf(cactusStatus.modelUrl) }
  var engineUrlInput by remember(cactusStatus.engineUrl) { mutableStateOf(cactusStatus.engineUrl) }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    // 1-Click Cactus Needle 3 + Persistent HTTP Daemon Runtime Diagnostics
    LiquidGlassCard(accentGlow = if (cactusStatus.daemonRunning) CyanGlow else AmberGlow) {
      SectionTitle("CACTUS NEEDLE 3 · HTTP DAEMON (:${cactusStatus.activeDaemonPort})")
      Spacer(modifier = Modifier.height(8.dp))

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
        valueColor = if (cactusStatus.daemonRunning) Color(0xFF00E676) else AmberGlow,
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
      DiagnosticRow(
        label = "Telemetry Path",
        value = "${telemetry.sysfsPathUsed} (${if (telemetry.rootVerified) "su" else "fallback"})",
        valueColor = TextSecondary,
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

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { onDownloadCactus(modelUrlInput, engineUrlInput) },
          enabled = !cactusStatus.isDownloading && !isTestingDaemon,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_download_needle"),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = CyanGlow,
              contentColor = AmoledBlack,
            ),
        ) {
          Icon(
            imageVector = Icons.Filled.CloudDownload,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text =
              if (cactusStatus.isReady) "Re-download Needle 3"
              else "Download Needle 3 + Engine (~36 MB)",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
          )
        }

        if (cactusStatus.modelSizeBytes > 0L || cactusStatus.engineLocalBytes > 0L) {
          OutlinedButton(
            onClick = onDeleteCactus,
            enabled = !cactusStatus.isDownloading && !isTestingDaemon,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_delete_needle"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, CrimsonGlow.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonGlow),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = "Delete downloaded model and binary",
              modifier = Modifier.size(18.dp),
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
            .background(Color(0xFF05080D))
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

    AboutAlwaysPossibleCard(
      integrityReport = integrityReport,
      moodColor = moodColor,
      onRunIntegrityCheck = onRunIntegrityCheck,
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
