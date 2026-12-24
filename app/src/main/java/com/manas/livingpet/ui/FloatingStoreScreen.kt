/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / Dedicated Floating Store (Unified Floated Character Packs)
 */
package com.manas.livingpet.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.manas.livingpet.R
import com.manas.livingpet.floating.EmotionBlendOutput
import com.manas.livingpet.floating.FloatingEmotionType
import com.manas.livingpet.floating.FloatingFpsCap
import com.manas.livingpet.floating.FloatingRigDiagnostic
import com.manas.livingpet.floating.FloatingRigEntry
import com.manas.livingpet.floating.FloatingRigFormat
import com.manas.livingpet.floating.FloatingRigUnifiedStage
import com.manas.livingpet.floating.FloatingRigVerificationStatus
import com.manas.livingpet.floating.FloatingStoreUiState
import com.manas.livingpet.floating.PacedFpsDecision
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
import com.manas.livingpet.ui.theme.SoftBackdropBottom
import com.manas.livingpet.ui.theme.SoftBackdropTop
import com.manas.livingpet.ui.theme.TextMuted
import com.manas.livingpet.ui.theme.TextPrimary
import com.manas.livingpet.ui.theme.TextSecondary

enum class FloatingStoreFilter(val label: String) {
  ALL("All Packs"),
  WALKING_CAT("Walking Cat"),
  SVG_PACK("SVG Packs"),
  PNG_PACK("PNG Packs"),
  INSTALLED("Installed"),
}

@Composable
fun FloatingStoreScreen(
  uiState: FloatingStoreUiState,
  pacedFpsDecision: PacedFpsDecision,
  blendOutput: EmotionBlendOutput,
  isQuietHoursActive: Boolean,
  moodColor: Color,
  onBack: () -> Unit,
  onActivateRig: (String) -> Unit,
  onInstallCatalogRig: (String, Boolean) -> Unit,
  onCancelDownload: (String) -> Unit,
  onRemoveRig: (String) -> Unit,
  onSelectUserFpsCap: (FloatingFpsCap) -> Unit,
  onOpenSingleRigPicker: () -> Unit,
  onOpenBundleRigPicker: () -> Unit,
  onDismissDiagnostic: () -> Unit,
  onDismissMeteredPrompt: () -> Unit,
  onAllowMeteredAlways: () -> Unit,
  onRenderFailure: (String, String) -> Unit,
  showTopBar: Boolean = true,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = showTopBar, onBack = onBack)

  var selectedFilter by rememberSaveable { mutableStateOf(FloatingStoreFilter.ALL) }

  val filteredRigs =
    remember(uiState.rigs, selectedFilter) {
      when (selectedFilter) {
        FloatingStoreFilter.ALL -> uiState.rigs
        FloatingStoreFilter.WALKING_CAT ->
          uiState.rigs.filter { it.format == FloatingRigFormat.WALKING_CAT }
        FloatingStoreFilter.SVG_PACK ->
          uiState.rigs.filter { it.format == FloatingRigFormat.SVG_PACK }
        FloatingStoreFilter.PNG_PACK ->
          uiState.rigs.filter { it.format == FloatingRigFormat.PNG_PACK }
        FloatingStoreFilter.INSTALLED ->
          uiState.rigs.filter { it.isInstalled }
      }
    }

  val meteredPrompt = uiState.meteredPrompt
  if (meteredPrompt != null) {
    MeteredDownloadConfirmDialog(
      networkLabel = meteredPrompt.networkLabel,
      assetSummary =
        String.format(
          Locale.US,
          "%s (%s)",
          meteredPrompt.rigName,
          formatRigSize(meteredPrompt.sizeBytes),
        ),
      onDownloadOnce = { onInstallCatalogRig(meteredPrompt.rigId, true) },
      onAllowAlways = {
        onAllowMeteredAlways()
        onInstallCatalogRig(meteredPrompt.rigId, true)
      },
      onWaitWifi = onDismissMeteredPrompt,
    )
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(Brush.verticalGradient(listOf(SoftBackdropTop, SoftBackdropBottom)))
        .testTag("screen_floating_store"),
  ) {
    if (showTopBar) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(ObsidianSurface)
            .border(0.5.dp, GlassBorderSubtle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = onBack,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_close_floating_store"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          border = BorderStroke(1.dp, moodColor.copy(alpha = 0.6f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = moodColor),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back from Floating Store",
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Back",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.floating_store_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(R.string.floating_store_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize().testTag("floating_store_list"),
      contentPadding =
        PaddingValues(
          horizontal = if (showTopBar) 16.dp else 0.dp,
          vertical = 12.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (uiState.diagnostic != null) {
        item(key = "diagnostic") {
          FloatingRigDiagnosticBanner(
            diagnostic = uiState.diagnostic,
            onDismiss = onDismissDiagnostic,
            testTag = "card_floating_rig_diagnostic",
          )
        }
      }

      if (!uiState.statusMessage.isNullOrBlank()) {
        item(key = "status") {
          val statusColor = if (uiState.isErrorStatus) CrimsonGlow else CyanGlow
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(statusColor.copy(alpha = 0.12f))
                .border(1.dp, statusColor.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                .padding(12.dp)
                .testTag("banner_floating_store_status"),
          ) {
            Text(
              text = uiState.statusMessage,
              style = MaterialTheme.typography.labelSmall,
              color = statusColor,
            )
          }
        }
      }

      // 120 FPS & Thermal Pacing Card
      item(key = "fps_pacer") {
        FloatingFpsPacingCard(
          userCap = uiState.userFpsCap,
          decision = pacedFpsDecision,
          accent = moodColor,
          onSelectCap = onSelectUserFpsCap,
        )
      }

      // Universal Rig Importer Card (.riv / .glb / .gltf+.bin / .zip)
      item(key = "importer") {
        UniversalRigImporterCard(
          isImporting = uiState.isImporting,
          accent = moodColor,
          onImportSingle = onOpenSingleRigPicker,
          onImportBundle = onOpenBundleRigPicker,
        )
      }

      // Filter chips
      item(key = "filters") {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FloatingStoreFilter.entries.forEach { filter ->
            val selected = selectedFilter == filter
            Surface(
              onClick = { selectedFilter = filter },
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .testTag("filter_floating_${filter.name.lowercase(Locale.US)}"),
              shape = RoundedCornerShape(50),
              color = if (selected) moodColor.copy(alpha = 0.2f) else GlassSurfaceElevated,
              border =
                BorderStroke(
                  1.dp,
                  if (selected) moodColor else GlassBorderSubtle,
                ),
            ) {
              Text(
                text = filter.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) moodColor else TextSecondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              )
            }
          }
        }
      }

      items(items = filteredRigs, key = { it.id }) { rig ->
        FloatingRigCard(
          rig = rig,
          isActive = rig.id == uiState.activeRigId,
          blendOutput = blendOutput,
          pacedTargetFps = pacedFpsDecision.targetFps.coerceAtLeast(30),
          isQuietHoursActive = isQuietHoursActive,
          accent = moodColor,
          onActivate = { onActivateRig(rig.id) },
          onInstall = { onInstallCatalogRig(rig.id, false) },
          onCancel = { onCancelDownload(rig.id) },
          onRemove = { onRemoveRig(rig.id) },
          onRenderFailure = onRenderFailure,
        )
      }

      item(key = "footer_space") {
        Spacer(modifier = Modifier.height(20.dp))
      }
    }
  }
}

@Composable
internal fun FloatingRigDiagnosticBanner(
  diagnostic: FloatingRigDiagnostic,
  onDismiss: () -> Unit,
  testTag: String,
) {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(AmberGlow.copy(alpha = 0.14f))
        .border(1.dp, AmberGlow.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
        .padding(12.dp)
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Filled.WarningAmber,
        contentDescription = stringResource(R.string.floating_rig_fallback_title),
        tint = AmberGlow,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${diagnostic.failedRigName}: Fell back safely to starter rig",
          style = MaterialTheme.typography.labelMedium,
          color = AmberGlow,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = diagnostic.reason,
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      OutlinedButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_dismiss_floating_diagnostic"),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow),
      ) {
        Text("Dismiss", style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}

@Composable
private fun FloatingFpsPacingCard(
  userCap: FloatingFpsCap,
  decision: PacedFpsDecision,
  accent: Color,
  onSelectCap: (FloatingFpsCap) -> Unit,
) {
  LiquidGlassCard(
    accentGlow = accent.copy(alpha = 0.45f),
    modifier = Modifier.testTag("card_floating_fps_pacer"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.Speed,
          contentDescription = null,
          tint = CyanGlow,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        SectionTitle(stringResource(R.string.section_fps_pacing))
      }
      Text(
        text = "${decision.badgeLabel} · ${decision.displayMaxHz}Hz",
        style = MaterialTheme.typography.labelSmall,
        color = if (decision.isPaused) AmberGlow else MintGlow,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "${decision.throttleReason} · Auto steps down 120 -> 60 -> 30 FPS on thermal or battery saver.",
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FloatingFpsCap.entries.forEach { cap ->
        val selected = cap == userCap
        Surface(
          onClick = { onSelectCap(cap) },
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("fps_cap_${cap.name.lowercase(Locale.US)}"),
          shape = RoundedCornerShape(12.dp),
          color = if (selected) CyanGlow.copy(alpha = 0.20f) else GlassSurfaceElevated,
          border = BorderStroke(1.dp, if (selected) CyanGlow else GlassBorderSubtle),
        ) {
          Text(
            text = cap.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) CyanGlow else TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UniversalRigImporterCard(
  isImporting: Boolean,
  accent: Color,
  onImportSingle: () -> Unit,
  onImportBundle: () -> Unit,
) {
  LiquidGlassCard(
    accentGlow = accent.copy(alpha = 0.45f),
    modifier = Modifier.testTag("card_universal_rig_importer"),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = Icons.Filled.Pets,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      SectionTitle(stringResource(R.string.section_universal_rig_importer))
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.desc_universal_rig_importer),
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
    )
    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = onImportSingle,
        enabled = !isImporting,
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("btn_import_single_rig"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
      ) {
        if (isImporting) {
          CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = AmoledBlack)
        } else {
          Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.btn_import_single_rig),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
      OutlinedButton(
        onClick = onImportBundle,
        enabled = !isImporting,
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .testTag("btn_import_bundle_rig"),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.7f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow),
      ) {
        Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.btn_import_bundle_rig),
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
private fun FloatingRigCard(
  rig: FloatingRigEntry,
  isActive: Boolean,
  blendOutput: EmotionBlendOutput,
  pacedTargetFps: Int,
  isQuietHoursActive: Boolean,
  accent: Color,
  onActivate: () -> Unit,
  onInstall: () -> Unit,
  onCancel: () -> Unit,
  onRemove: () -> Unit,
  onRenderFailure: (String, String) -> Unit,
) {
  var previewEmotionOverride by remember(rig.id) { mutableStateOf<FloatingEmotionType?>(null) }
  val cardBlend =
    remember(blendOutput, previewEmotionOverride) {
      val overrideEmo = previewEmotionOverride
      if (overrideEmo == null) {
        blendOutput
      } else {
        blendOutput.copy(
          settledEmotion = overrideEmo,
          targetEmotion = overrideEmo,
          blendAlpha = 1f,
          visual = EmotionBlendOutput.paramsFor(overrideEmo),
          isPaused = overrideEmo == FloatingEmotionType.PAUSED,
        )
      }
    }

  val cardBorder = if (isActive) CyanGlow else GlassBorderSubtle
  LiquidGlassCard(
    accentGlow = if (isActive) CyanGlow.copy(alpha = 0.7f) else accent.copy(alpha = 0.28f),
    modifier = Modifier.testTag("floating_rig_card_${rig.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Live/static emotion thumbnail strictly clipped inside card bounds
      Box(
        modifier =
          Modifier.size(88.dp)
            .clip(RoundedCornerShape(18.dp))
            .clipToBounds()
            .background(Color(0xFF070C18))
            .border(1.dp, cardBorder.copy(alpha = 0.65f), RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center,
      ) {
        FloatingRigUnifiedStage(
          rig = rig,
          blend = cardBlend,
          targetFps = pacedTargetFps.coerceAtMost(rig.fpsCap),
          isQuietHoursDim = isQuietHoursActive,
          onRenderFailure = onRenderFailure,
          modifier = Modifier.size(80.dp).clipToBounds(),
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = rig.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${rig.author} · ${rig.source.label} · ${formatRigSize(rig.sizeBytes)}",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        // Badges row: Format, FPS cap, SHA-256 verification status
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          RigMetaPill(
            text = rig.format.badgeLabel,
            color =
              when (rig.format) {
                FloatingRigFormat.WALKING_CAT -> CyanGlow
                FloatingRigFormat.SVG_PACK -> MintGlow
                FloatingRigFormat.PNG_PACK -> AmberGlow
              },
          )
          RigMetaPill(
            text = "${rig.fpsCap} FPS",
            color = MintGlow,
          )
          val shaColor =
            when (rig.verificationStatus) {
              FloatingRigVerificationStatus.VERIFIED,
              FloatingRigVerificationStatus.BUILTIN_VERIFIED -> MintGlow
              FloatingRigVerificationStatus.UNVERIFIED -> AmberGlow
              FloatingRigVerificationStatus.FAILED -> CrimsonGlow
            }
          RigMetaPill(
            text = rig.verificationStatus.badgeLabel,
            color = shaColor,
          )
        }

        Text(
          text = "SHA-256: ${rig.sha256.take(14)}…",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = rig.description,
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )

    // Mini card emotion preview switcher
    Spacer(modifier = Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      listOf(
        FloatingEmotionType.IDLE,
        FloatingEmotionType.PAT,
        FloatingEmotionType.CHARGING,
        FloatingEmotionType.ALERT,
      ).forEach { emo ->
        val emoSelected = previewEmotionOverride == emo
        Surface(
          onClick = { previewEmotionOverride = if (emoSelected) null else emo },
          modifier = Modifier.minimumInteractiveComponentSize(),
          shape = RoundedCornerShape(10.dp),
          color = if (emoSelected) CyanGlow.copy(alpha = 0.16f) else GlassSurface,
          border = BorderStroke(0.8.dp, if (emoSelected) CyanGlow else GlassBorderSubtle),
        ) {
          Text(
            text = emo.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (emoSelected) CyanGlow else TextMuted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
    }

    if (rig.isDownloading) {
      Spacer(modifier = Modifier.height(8.dp))
      LinearProgressIndicator(
        progress = { rig.downloadProgress.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
        color = CyanGlow,
        trackColor = GlassSurface,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "${(rig.downloadProgress * 100).toInt()}% · Resumable SHA-256 bundle download",
        style = MaterialTheme.typography.labelSmall,
        color = CyanGlow,
      )
    }

    Spacer(modifier = Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (!rig.isInstalled) {
        if (rig.isDownloading) {
          OutlinedButton(
            onClick = onCancel,
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("btn_floating_cancel_${rig.id}"),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGlow),
          ) {
            Text(
              text = "Cancel Download",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }
        } else {
          Button(
            onClick = onInstall,
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("btn_floating_install_${rig.id}"),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
          ) {
            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text =
                if (rig.resumablePartialBytes > 0L) "Resume (${formatRigSize(rig.sizeBytes)})"
                else "Install (${formatRigSize(rig.sizeBytes)})",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      } else {
        Button(
          onClick = onActivate,
          enabled = !isActive,
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("btn_floating_activate_${rig.id}"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = if (isActive) MintGlow.copy(alpha = 0.22f) else CyanGlow,
              contentColor = if (isActive) MintGlow else AmoledBlack,
              disabledContainerColor = MintGlow.copy(alpha = 0.18f),
              disabledContentColor = MintGlow,
            ),
        ) {
          Icon(
            imageVector = if (isActive) Icons.Filled.CheckCircle else Icons.Filled.VerifiedUser,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (isActive) "Active in Floated" else "Activate Rig",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (!rig.isBuiltIn) {
          IconButton(
            onClick = onRemove,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(GlassSurface)
                .border(1.dp, CrimsonGlow.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .testTag("btn_floating_remove_${rig.id}"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = "Remove rig ${rig.name}",
              tint = CrimsonGlow,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun RigMetaPill(text: String, color: Color) {
  Box(
    modifier =
      Modifier.clip(RoundedCornerShape(50))
        .background(color.copy(alpha = 0.13f))
        .border(0.75.dp, color.copy(alpha = 0.55f), RoundedCornerShape(50))
        .padding(horizontal = 8.dp, vertical = 3.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

private fun formatRigSize(bytes: Long): String {
  return when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
  }
}
