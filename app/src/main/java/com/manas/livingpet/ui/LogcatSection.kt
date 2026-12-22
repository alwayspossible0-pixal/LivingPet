/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / In-App Logcat & Diagnostics Viewer
 */
package com.manas.livingpet.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manas.livingpet.R
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.diagnostics.LogEntry
import com.manas.livingpet.diagnostics.LogFilterMode
import com.manas.livingpet.diagnostics.LogLevel
import com.manas.livingpet.ui.theme.AmberGlow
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogcatSection(
  entries: List<LogEntry>,
  filterMode: LogFilterMode,
  searchQuery: String,
  showSystemNoise: Boolean,
  isPaused: Boolean,
  isStreaming: Boolean,
  streamSourceLabel: String,
  previousCrashSummary: String?,
  onSelectFilter: (LogFilterMode) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onToggleShowSystemNoise: () -> Unit,
  onTogglePause: () -> Unit,
  onClearLogs: () -> Unit,
  onDismissPreviousCrash: () -> Unit,
  onFormatLogsForCopy: (List<LogEntry>) -> String,
  onExportRedactedReport: ((List<LogEntry>, String) -> String)? = null,
) {
  val context = LocalContext.current
  val suppressNoise = (filterMode == LogFilterMode.ERRORS_ONLY) && !showSystemNoise

  val errorCount =
    remember(entries, showSystemNoise) {
      AppLogcatManager.filterEntries(
        entries = entries,
        mode = LogFilterMode.ERRORS_ONLY,
        searchQuery = "",
        suppressFrameworkNoise = !showSystemNoise,
      ).size
    }
  val warnCount =
    remember(entries) {
      entries.count { it.level == LogLevel.WARN }
    }

  val filteredEntries =
    remember(entries, filterMode, searchQuery, suppressNoise) {
      AppLogcatManager.filterEntries(
        entries = entries,
        mode = filterMode,
        searchQuery = searchQuery,
        suppressFrameworkNoise = suppressNoise,
      )
    }

  val displayedNewestFirst =
    remember(filteredEntries) {
      filteredEntries.asReversed().take(MAX_VISIBLE_LOG_ROWS)
    }

  val cardAccent =
    when {
      errorCount > 0 || previousCrashSummary != null -> CrimsonGlow.copy(alpha = 0.65f)
      warnCount > 0 -> AmberGlow.copy(alpha = 0.55f)
      else -> CyanGlow.copy(alpha = 0.45f)
    }

  LiquidGlassCard(
    accentGlow = cardAccent,
    modifier = Modifier.testTag("logcat_viewer_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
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
          tint = if (errorCount > 0) CrimsonGlow else CyanGlow,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
          SectionTitle(stringResource(R.string.section_logcat_viewer))
          Spacer(modifier = Modifier.height(2.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier.size(7.dp)
                  .clip(CircleShape)
                  .background(
                    when {
                      isPaused -> AmberGlow
                      isStreaming -> Color(0xFF00E676)
                      else -> TextMuted
                    },
                  ),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text =
                if (isPaused) "PAUSED · $streamSourceLabel"
                else "$streamSourceLabel · ${entries.size}/${AppLogcatManager.MAX_BUFFER_LINES}",
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
          }
        }
      }

      Box(
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .background(if (errorCount > 0) CrimsonGlow.copy(alpha = 0.16f) else GlassSurface)
            .border(
              1.dp,
              if (errorCount > 0) CrimsonGlow.copy(alpha = 0.55f) else GlassBorderSubtle,
              RoundedCornerShape(50),
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text(
          text = "${errorCount}E · ${warnCount}W",
          style = MaterialTheme.typography.labelSmall,
          color = if (errorCount > 0) CrimsonGlow else CyanGlow,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    if (!previousCrashSummary.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(10.dp))
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CrimsonGlow.copy(alpha = 0.12f))
            .border(1.dp, CrimsonGlow.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("banner_previous_crash"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.logcat_previous_crash_title),
            style = MaterialTheme.typography.labelSmall,
            color = CrimsonGlow,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Dismiss",
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier =
              Modifier.clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onDismissPreviousCrash)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("btn_dismiss_previous_crash"),
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = previousCrashSummary,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = Color(0xFFFFB3C0),
        )
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Quick Filter Pills: Errors | Warn+ | All
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      LogFilterPill(
        label = "${stringResource(R.string.logcat_filter_errors)} ($errorCount)",
        selected = filterMode == LogFilterMode.ERRORS_ONLY,
        accent = CrimsonGlow,
        testTag = "filter_logcat_errors",
        modifier = Modifier.weight(1.05f),
        onClick = { onSelectFilter(LogFilterMode.ERRORS_ONLY) },
      )
      LogFilterPill(
        label = "${stringResource(R.string.logcat_filter_warn)} (${errorCount + warnCount})",
        selected = filterMode == LogFilterMode.WARN_PLUS,
        accent = AmberGlow,
        testTag = "filter_logcat_warn",
        modifier = Modifier.weight(1f),
        onClick = { onSelectFilter(LogFilterMode.WARN_PLUS) },
      )
      LogFilterPill(
        label = "${stringResource(R.string.logcat_filter_all)} (${entries.size})",
        selected = filterMode == LogFilterMode.ALL,
        accent = CyanGlow,
        testTag = "filter_logcat_all",
        modifier = Modifier.weight(0.95f),
        onClick = { onSelectFilter(LogFilterMode.ALL) },
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Surface(
      onClick = onToggleShowSystemNoise,
      modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("toggle_logcat_system_noise"),
      shape = RoundedCornerShape(10.dp),
      color = if (showSystemNoise) AmberGlow.copy(alpha = 0.14f) else GlassSurface,
      border = BorderStroke(0.75.dp, if (showSystemNoise) AmberGlow.copy(alpha = 0.55f) else GlassBorderSubtle),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Show system noise (OxygenOS / vendor tags)",
          style = MaterialTheme.typography.labelSmall,
          color = if (showSystemNoise) AmberGlow else TextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).testTag("label_logcat_system_noise"),
        )
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(50))
              .background(if (showSystemNoise) AmberGlow.copy(alpha = 0.18f) else CyanGlow.copy(alpha = 0.12f))
              .border(
                0.75.dp,
                if (showSystemNoise) AmberGlow.copy(alpha = 0.55f) else CyanGlow.copy(alpha = 0.45f),
                RoundedCornerShape(50),
              )
              .padding(horizontal = 8.dp, vertical = 3.dp)
              .testTag("badge_logcat_system_noise"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (showSystemNoise) "ON" else "FILTERED",
            style = MaterialTheme.typography.labelSmall,
            color = if (showSystemNoise) AmberGlow else CyanGlow,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Search Input (Tag / Message)
    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchQueryChange,
      placeholder = {
        Text(
          text = stringResource(R.string.logcat_search_hint),
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
      },
      leadingIcon = {
        Icon(
          imageVector = Icons.Filled.Search,
          contentDescription = null,
          tint = TextMuted,
          modifier = Modifier.size(18.dp),
        )
      },
      trailingIcon = {
        if (searchQuery.isNotEmpty()) {
          IconButton(
            onClick = { onSearchQueryChange("") },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_logcat_clear_search"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Clear search",
              tint = TextSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      },
      singleLine = true,
      textStyle = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = CyanGlow,
          unfocusedBorderColor = GlassBorderSubtle,
          focusedContainerColor = Color(0xFF05080D),
          unfocusedContainerColor = Color(0xFF05080D),
        ),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("input_logcat_search"),
    )

    Spacer(modifier = Modifier.height(10.dp))

    val exportLauncher =
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
      ) { uri ->
        if (uri != null) {
          val reportText =
            onExportRedactedReport?.invoke(filteredEntries, filterMode.name)
              ?: onFormatLogsForCopy(filteredEntries)
          val ok =
            runCatching {
              context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(reportText.toByteArray(Charsets.UTF_8))
                out.flush()
              } ?: error("Cannot open output stream")
            }.isSuccess
          Toast.makeText(
            context,
            if (ok) "Exported redacted log report." else "Could not write diagnostic file.",
            Toast.LENGTH_SHORT,
          ).show()
        }
      }

    // Action Bar: Pause/Resume | Copy | Export .txt | Clear
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        onClick = onTogglePause,
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("btn_logcat_pause_resume"),
        shape = RoundedCornerShape(12.dp),
        color = if (isPaused) AmberGlow.copy(alpha = 0.16f) else GlassSurfaceElevated,
        border = BorderStroke(1.dp, if (isPaused) AmberGlow.copy(alpha = 0.6f) else GlassBorderSubtle),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
            contentDescription = null,
            tint = if (isPaused) AmberGlow else TextPrimary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text =
              if (isPaused) stringResource(R.string.btn_logcat_resume)
              else stringResource(R.string.btn_logcat_pause),
            style = MaterialTheme.typography.labelSmall,
            color = if (isPaused) AmberGlow else TextPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }

      Surface(
        onClick = {
          val text =
            onExportRedactedReport?.invoke(filteredEntries, filterMode.name)
              ?: onFormatLogsForCopy(filteredEntries)
          if (text.isBlank()) {
            Toast.makeText(context, "No matching logs to copy.", Toast.LENGTH_SHORT).show()
          } else {
            runCatching {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("ALWAYS POSSIBLE Living Pet Logs", text))
            }
            Toast.makeText(
              context,
              "Copied ${filteredEntries.size} redacted log lines.",
              Toast.LENGTH_SHORT,
            ).show()
          }
        },
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("btn_logcat_copy"),
        shape = RoundedCornerShape(12.dp),
        color = CyanGlow.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.45f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.ContentCopy,
            contentDescription = null,
            tint = CyanGlow,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.btn_logcat_copy),
            style = MaterialTheme.typography.labelSmall,
            color = CyanGlow,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }

      Surface(
        onClick = {
          exportLauncher.launch("livingpet_diagnostics_${System.currentTimeMillis() / 1000}.txt")
        },
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("btn_logcat_export"),
        shape = RoundedCornerShape(12.dp),
        color = MintGlow.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.45f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.FileDownload,
            contentDescription = null,
            tint = MintGlow,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.btn_logcat_export),
            style = MaterialTheme.typography.labelSmall,
            color = MintGlow,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }

      Surface(
        onClick = {
          onClearLogs()
          Toast.makeText(context, "Cleared in-app log buffer.", Toast.LENGTH_SHORT).show()
        },
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("btn_logcat_clear"),
        shape = RoundedCornerShape(12.dp),
        color = CrimsonGlow.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, CrimsonGlow.copy(alpha = 0.40f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteSweep,
            contentDescription = null,
            tint = CrimsonGlow,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.btn_logcat_clear),
            style = MaterialTheme.typography.labelSmall,
            color = CrimsonGlow,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    if (filteredEntries.size > MAX_VISIBLE_LOG_ROWS) {
      Text(
        text = "Showing latest $MAX_VISIBLE_LOG_ROWS of ${filteredEntries.size} matching lines (newest first).",
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
      )
      Spacer(modifier = Modifier.height(4.dp))
    }

    // AMOLED Monospace Log Stream Box
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 180.dp, max = 340.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFF04060A))
          .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
          .verticalScroll(rememberScrollState())
          .horizontalScroll(rememberScrollState())
          .padding(10.dp)
          .testTag("logcat_terminal_output"),
    ) {
      if (displayedNewestFirst.isEmpty()) {
        Text(
          text =
            when {
              searchQuery.isNotBlank() ->
                "No logs matching \"$searchQuery\" in ${filterMode.name}."
              filterMode == LogFilterMode.ERRORS_ONLY ->
                "No ERROR or FATAL logs captured. All subsystems nominal."
              filterMode == LogFilterMode.WARN_PLUS ->
                "No WARN, ERROR, or FATAL logs captured yet."
              else ->
                "Waiting for app logcat stream..."
            },
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = TextSecondary,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
          displayedNewestFirst.forEach { entry ->
            LogEntryRow(entry = entry)
          }
        }
      }
    }
  }
}

@Composable
private fun LogFilterPill(
  label: String,
  selected: Boolean,
  accent: Color,
  testTag: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    modifier = modifier.minimumInteractiveComponentSize().testTag(testTag),
    shape = RoundedCornerShape(12.dp),
    color = if (selected) accent.copy(alpha = 0.20f) else GlassSurface,
    border =
      BorderStroke(
        width = if (selected) 1.25.dp else 0.75.dp,
        color = if (selected) accent else GlassBorderSubtle,
      ),
  ) {
    Box(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (selected) accent else TextSecondary,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun LogEntryRow(entry: LogEntry) {
  val isCritical = entry.level.severityRank >= LogLevel.ERROR.severityRank
  val badgeColor =
    when (entry.level) {
      LogLevel.FATAL -> Color(0xFFFF1744)
      LogLevel.ERROR -> CrimsonGlow
      LogLevel.WARN -> AmberGlow
      LogLevel.INFO -> CyanGlow
      LogLevel.DEBUG -> TextSecondary
      LogLevel.VERBOSE -> TextMuted
    }
  val rowBg =
    when (entry.level) {
      LogLevel.FATAL -> CrimsonGlow.copy(alpha = 0.14f)
      LogLevel.ERROR -> CrimsonGlow.copy(alpha = 0.08f)
      LogLevel.WARN -> AmberGlow.copy(alpha = 0.06f)
      else -> Color.Transparent
    }
  val messageColor =
    when {
      isCritical -> Color(0xFFFFBAC6)
      entry.level == LogLevel.WARN -> Color(0xFFFFDF8E)
      entry.level == LogLevel.INFO -> TextPrimary
      else -> TextSecondary
    }

  Row(
    modifier =
      Modifier.clip(RoundedCornerShape(6.dp))
        .background(rowBg)
        .padding(horizontal = 6.dp, vertical = 4.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = "${entry.timestamp} [${entry.level.short}] ${entry.tag}: ",
      style =
        MaterialTheme.typography.labelSmall.copy(
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          fontWeight = if (isCritical || entry.level == LogLevel.WARN) FontWeight.Bold else FontWeight.Medium,
        ),
      color = badgeColor,
    )
    Text(
      text = entry.message,
      style =
        MaterialTheme.typography.labelSmall.copy(
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
        ),
      color = messageColor,
    )
  }
}

private const val MAX_VISIBLE_LOG_ROWS = 250
