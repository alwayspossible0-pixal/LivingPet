/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / Brain Diagnostics & Tier 3 Habit Memory Console
 */
package com.manas.livingpet.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.manas.livingpet.R
import com.manas.livingpet.brain.BrainLogEntry
import com.manas.livingpet.brain.CactusDaemonBrain
import com.manas.livingpet.brain.RiveInspectionInfo
import com.manas.livingpet.core.EnvironmentSnapshot
import com.manas.livingpet.diagnostics.LogEntry
import com.manas.livingpet.diagnostics.LogFilterMode
import com.manas.livingpet.memory.HabitEntry
import com.manas.livingpet.ui.theme.AmberGlow
import com.manas.livingpet.ui.theme.AmoledBlack
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.GlassBorder
import com.manas.livingpet.ui.theme.GlassBorderSubtle
import com.manas.livingpet.ui.theme.GlassSurface
import com.manas.livingpet.ui.theme.TextMuted
import com.manas.livingpet.ui.theme.TextPrimary
import com.manas.livingpet.ui.theme.TextSecondary

@Composable
fun BrainConsoleTab(
  activeEngineLabel: String,
  snapshot: EnvironmentSnapshot?,
  brainLogs: List<BrainLogEntry>,
  recentHabits: List<HabitEntry>,
  riveInfo: RiveInspectionInfo,
  cactusDiagnosticsText: String,
  rollingStepStatus: String,
  logcatEntries: List<LogEntry>,
  logFilterMode: LogFilterMode,
  logSearchQuery: String,
  showSystemNoise: Boolean,
  logcatPaused: Boolean,
  logcatStreaming: Boolean,
  logcatStreamSource: String,
  previousCrashSummary: String?,
  moodColor: Color,
  onForceThink: () -> Unit,
  onConsolidateNow: () -> Unit,
  onSelectLogFilter: (LogFilterMode) -> Unit,
  onLogSearchQueryChange: (String) -> Unit,
  onToggleShowSystemNoise: () -> Unit,
  onToggleLogPause: () -> Unit,
  onClearLogs: () -> Unit,
  onDismissPreviousCrash: () -> Unit,
  onFormatLogsForCopy: (List<LogEntry>) -> String,
  onExportRedactedReport: ((List<LogEntry>, String) -> String)? = null,
) {
  val prettyJson = remember { Json { prettyPrint = true; encodeDefaults = true } }
  val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    LiquidGlassCard(accentGlow = moodColor.copy(alpha = 0.5f)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          SectionTitle("ACTIVE COGNITIVE ENGINE")
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = activeEngineLabel,
            style = MaterialTheme.typography.titleMedium,
            color =
              if (activeEngineLabel == CactusDaemonBrain.ENGINE_NEEDLE_3) CyanGlow
              else AmberGlow,
            fontWeight = FontWeight.Bold,
          )
        }
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(50))
              .background(GlassSurface)
              .border(1.dp, moodColor.copy(alpha = 0.45f), RoundedCornerShape(50))
              .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text(
            text = "${brainLogs.size}/20 LOGS",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onForceThink,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_force_think"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
        ) {
          Text(
            text = stringResource(R.string.btn_force_think),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        OutlinedButton(
          onClick = onConsolidateNow,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_consolidate_now"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, GlassBorder),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
        ) {
          Text(
            text = stringResource(R.string.btn_consolidate_now),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }

    LiquidGlassCard(accentGlow = CyanGlow.copy(alpha = 0.45f)) {
      SectionTitle("CACTUS HTTP DAEMON DIAGNOSTICS")
      Spacer(modifier = Modifier.height(8.dp))
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 96.dp, max = 220.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A1220))
            .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .padding(10.dp)
            .testTag("brain_daemon_diagnostics_box"),
      ) {
        Text(
          text = cactusDiagnosticsText,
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

    LogcatSection(
      entries = logcatEntries,
      filterMode = logFilterMode,
      searchQuery = logSearchQuery,
      showSystemNoise = showSystemNoise,
      isPaused = logcatPaused,
      isStreaming = logcatStreaming,
      streamSourceLabel = logcatStreamSource,
      previousCrashSummary = previousCrashSummary,
      onSelectFilter = onSelectLogFilter,
      onSearchQueryChange = onLogSearchQueryChange,
      onToggleShowSystemNoise = onToggleShowSystemNoise,
      onTogglePause = onToggleLogPause,
      onClearLogs = onClearLogs,
      onDismissPreviousCrash = onDismissPreviousCrash,
      onFormatLogsForCopy = onFormatLogsForCopy,
      onExportRedactedReport = onExportRedactedReport,
    )

    LiquidGlassCard(accentGlow = GlassBorder) {
      SectionTitle("RIVE & ROLLING MORPH INSPECTION")
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Widget Morph: $rollingStepStatus",
        style = MaterialTheme.typography.labelSmall,
        color = CyanGlow,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.testTag("brain_rolling_status"),
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Active Pet: ${riveInfo.activePetName} (${riveInfo.activePetId})",
        style = MaterialTheme.typography.labelSmall,
        color = TextPrimary,
      )
      Spacer(modifier = Modifier.height(4.dp))
      if (riveInfo.hasRiveResource) {
        Text(
          text =
            "Artboard: ${riveInfo.artboardName} · StateMachine: ${riveInfo.stateMachineName} · Anim: ${riveInfo.animationName}",
          style = MaterialTheme.typography.labelSmall,
          color = CyanGlow,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text =
            if (riveInfo.inputNames.isEmpty()) "Inputs: none detected"
            else "Inputs: ${riveInfo.inputNames.joinToString(", ")}",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      } else {
        Text(
          text =
            "Artboard: ${riveInfo.artboardName} · Mode: 144px 6F Rolling Morph Window (220ms/step).",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
    }

    LiquidGlassCard(accentGlow = GlassBorder) {
      SectionTitle("LIVE ENVIRONMENT SNAPSHOT JSON")
      Spacer(modifier = Modifier.height(8.dp))
      val snapshotText =
        if (snapshot != null) prettyJson.encodeToString(snapshot)
        else "{ \"status\": \"awaiting_first_sample\" }"
      Text(
        text = snapshotText,
        style = MaterialTheme.typography.labelSmall,
        color = CyanGlow,
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A1220))
            .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
            .padding(10.dp),
      )
    }

    LiquidGlassCard(accentGlow = GlassBorder) {
      SectionTitle("BRAIN DECISION LOGS (LAST 20)")
      Spacer(modifier = Modifier.height(8.dp))
      if (brainLogs.isEmpty()) {
        Text(
          text = "No brain evaluations logged yet. Tap Force Think.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          brainLogs.forEach { log ->
            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(GlassSurface)
                  .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
                  .padding(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "${log.action.name} · ${log.engine} (${log.latencyMs}ms)",
                  style = MaterialTheme.typography.labelSmall,
                  color = AmberGlow,
                )
                Text(
                  text = timeFormat.format(Date(log.timestampMs)),
                  style = MaterialTheme.typography.labelSmall,
                  color = TextMuted,
                )
              }
              if (log.habitMatchNote != null) {
                Text(
                  text = "Memory: ${log.habitMatchNote}",
                  style = MaterialTheme.typography.labelSmall,
                  color = CyanGlow,
                )
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "IN: ${log.promptJson}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = "OUT: ${log.decisionJson}",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
              )
            }
          }
        }
      }
    }

    LiquidGlassCard(accentGlow = GlassBorder) {
      SectionTitle("TIER 3 HABIT VECTORS (${recentHabits.size})")
      Spacer(modifier = Modifier.height(8.dp))
      if (recentHabits.isEmpty()) {
        Text(
          text = "No hourly habit summaries stored yet.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          recentHabits.take(12).forEach { habit ->
            val vecPreview =
              habit.embedding.take(6).joinToString(", ") {
                String.format(Locale.US, "%.2f", it)
              }
            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(GlassSurface)
                  .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
                  .padding(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = habit.dominantMood,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (habit.isConsolidated) CyanGlow else AmberGlow,
                )
                Text(
                  text = if (habit.isConsolidated) "CONSOLIDATED" else "HOURLY",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextMuted,
                )
              }
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = habit.summary,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = "vec[64]: [$vecPreview, ...]",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
              )
            }
          }
        }
      }
    }
  }
}
