/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / Main Dashboard Activity
 */
package com.manas.livingpet.ui

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.manas.livingpet.R
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.PetTarget
import com.manas.livingpet.core.PreviewViewMode
import com.manas.livingpet.ui.theme.AmoledBlack
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.GlassBorder
import com.manas.livingpet.ui.theme.GlassBorderSubtle
import com.manas.livingpet.ui.theme.GlassSurfaceElevated
import com.manas.livingpet.ui.theme.LivingPetTheme
import com.manas.livingpet.ui.theme.ObsidianSurface
import com.manas.livingpet.ui.theme.SoftBackdropBottom
import com.manas.livingpet.ui.theme.SoftBackdropTop
import com.manas.livingpet.ui.theme.TextMuted
import com.manas.livingpet.ui.theme.TextPrimary
import com.manas.livingpet.ui.theme.TextSecondary
import com.manas.livingpet.widget.PetWidgetProvider
import com.manas.livingpet.widget.TransparentPet6x5WidgetProvider
import com.manas.livingpet.widget.TransparentPetAutoResizeWidgetProvider
import com.manas.livingpet.widget.TransparentPetLargeWidgetProvider
import com.manas.livingpet.widget.TransparentPetWidgetProvider
import com.manas.livingpet.widget.WidgetSyncHelper

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      LivingPetTheme {
        LivingPetDashboardScreen()
      }
    }
  }
}

@Composable
fun LivingPetDashboardScreen(viewModel: PetDashboardViewModel = viewModel()) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val petState by viewModel.petState.collectAsStateWithLifecycle()
  val globalSyncState by viewModel.globalSyncState.collectAsStateWithLifecycle()
  val snapshot by viewModel.lastSnapshot.collectAsStateWithLifecycle()
  val telemetry by viewModel.sysfsTelemetry.collectAsStateWithLifecycle()
  val activeEngine by viewModel.activeEngineLabel.collectAsStateWithLifecycle()
  val brainLogs by viewModel.brainLogs.collectAsStateWithLifecycle()
  val activeReaction by viewModel.activeReaction.collectAsStateWithLifecycle()
  val recentHabits by viewModel.recentHabits.collectAsStateWithLifecycle()
  val rootModeEnabled by viewModel.rootModeEnabled.collectAsStateWithLifecycle()
  val serviceRunning by viewModel.serviceRunning.collectAsStateWithLifecycle()
  val alwaysFloatEnabled by viewModel.alwaysFloatEnabled.collectAsStateWithLifecycle()
  val homeOnlyMode by viewModel.homeOnlyMode.collectAsStateWithLifecycle()
  val autoStartOnBoot by viewModel.autoStartOnBoot.collectAsStateWithLifecycle()
  val floatingServiceRunning by viewModel.floatingServiceRunning.collectAsStateWithLifecycle()
  val permissions by viewModel.permissions.collectAsStateWithLifecycle()
  val cactusStatus by viewModel.cactusAssetsStatus.collectAsStateWithLifecycle()
  val cactusDiagnosticsText by viewModel.cactusDiagnosticsText.collectAsStateWithLifecycle()
  val isTestingDaemon by viewModel.isTestingDaemon.collectAsStateWithLifecycle()
  val riveInfo by viewModel.riveInfo.collectAsStateWithLifecycle()
  val previewViewMode by viewModel.previewViewMode.collectAsStateWithLifecycle()
  val widgetPets by viewModel.widgetPets.collectAsStateWithLifecycle()
  val floatedPets by viewModel.floatedPets.collectAsStateWithLifecycle()
  val widgetActivePet by viewModel.widgetActivePet.collectAsStateWithLifecycle()
  val floatedActivePet by viewModel.floatedActivePet.collectAsStateWithLifecycle()
  val widgetInstances by viewModel.widgetInstances.collectAsStateWithLifecycle()
  val selectedTargetWidgetId by viewModel.selectedTargetWidgetId.collectAsStateWithLifecycle()
  val widgetStoreStatus by viewModel.widgetStoreStatusMessage.collectAsStateWithLifecycle()
  val widgetStoreIsError by viewModel.widgetStoreIsError.collectAsStateWithLifecycle()
  val startupRecoveryMessage by viewModel.startupRecoveryMessage.collectAsStateWithLifecycle()
  val floatedStoreStatus by viewModel.floatedStoreStatusMessage.collectAsStateWithLifecycle()
  val floatedStoreIsError by viewModel.floatedStoreIsError.collectAsStateWithLifecycle()
  val isImportingFloatedPets by viewModel.isImportingFloatedPets.collectAsStateWithLifecycle()
  val geminiApiKey by viewModel.geminiApiKey.collectAsStateWithLifecycle()
  val groqApiKey by viewModel.groqApiKey.collectAsStateWithLifecycle()
  val autoGenerateMissingEmotions by viewModel.autoGenerateMissingEmotions.collectAsStateWithLifecycle()
  val isGeneratingAiPet by viewModel.isGeneratingAiPet.collectAsStateWithLifecycle()
  val isImportingCustomSuit by viewModel.isImportingCustomSuit.collectAsStateWithLifecycle()
  val rollingStepStatus by viewModel.rollingStepStatus.collectAsStateWithLifecycle()
  val rollingWindowFrames by viewModel.rollingWindowFrames.collectAsStateWithLifecycle()
  val rollingWindowPetId by viewModel.rollingWindowPetId.collectAsStateWithLifecycle()
  val integrityReport by viewModel.integrityReport.collectAsStateWithLifecycle()
  val logcatEntries by viewModel.logcatEntries.collectAsStateWithLifecycle()
  val logFilterMode by viewModel.logFilterMode.collectAsStateWithLifecycle()
  val logSearchQuery by viewModel.logSearchQuery.collectAsStateWithLifecycle()
  val showSystemNoise by viewModel.showSystemNoise.collectAsStateWithLifecycle()
  val logcatPaused by viewModel.logcatPaused.collectAsStateWithLifecycle()
  val logcatStreaming by viewModel.logcatStreaming.collectAsStateWithLifecycle()
  val logcatStreamSource by viewModel.logcatStreamSource.collectAsStateWithLifecycle()
  val previousCrashSummary by viewModel.previousCrashSummary.collectAsStateWithLifecycle()
  val otaUpdateState by viewModel.otaUpdateState.collectAsStateWithLifecycle()
  val hasCompletedOnboarding by viewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
  val byokUiState by viewModel.byokUiState.collectAsStateWithLifecycle()
  val favoritePetIds by viewModel.favoritePetIds.collectAsStateWithLifecycle()
  val hasQuickBackup by viewModel.hasQuickBackup.collectAsStateWithLifecycle()
  val backupStatusMessage by viewModel.backupStatusMessage.collectAsStateWithLifecycle()
  val habitMemorySnapshot by viewModel.habitMemorySnapshot.collectAsStateWithLifecycle()
  val hapticFeedbackEnabled by viewModel.hapticFeedbackEnabled.collectAsStateWithLifecycle()
  val quietHoursEnabled by viewModel.quietHoursEnabled.collectAsStateWithLifecycle()
  val quietHoursStartHour by viewModel.quietHoursStartHour.collectAsStateWithLifecycle()
  val quietHoursEndHour by viewModel.quietHoursEndHour.collectAsStateWithLifecycle()
  val allowMeteredDownloads by viewModel.allowMeteredDownloads.collectAsStateWithLifecycle()
  val offlineQueueCount by viewModel.offlineQueueCount.collectAsStateWithLifecycle()
  val shareableThemeStatusMessage by viewModel.shareableThemeStatusMessage.collectAsStateWithLifecycle()
  val launcherStatusMessage by viewModel.launcherStatusMessage.collectAsStateWithLifecycle()
  val floatingStoreUiState by viewModel.floatingStoreUiState.collectAsStateWithLifecycle()
  val activeFloatingRig by viewModel.activeFloatingRig.collectAsStateWithLifecycle()
  val floatingBlendOutput by viewModel.floatingBlendOutput.collectAsStateWithLifecycle()
  val floatingPackOutput by viewModel.floatingPackOutput.collectAsStateWithLifecycle()
  val floatingPacedFps by viewModel.floatingPacedFps.collectAsStateWithLifecycle()
  val isQuietHoursActive =
    remember(quietHoursEnabled, quietHoursStartHour, quietHoursEndHour) {
      viewModel.isQuietHoursActiveNow()
    }
  val launcherPolicyLabel = remember { viewModel.getLauncherPolicyLabel() }

  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  var openThemeTarget by rememberSaveable { mutableStateOf<PetTarget?>(null) }
  var showFloatingStoreModal by rememberSaveable { mutableStateOf(false) }
  var showLauncherGuideDialog by rememberSaveable { mutableStateOf(false) }
  var onboardingLauncherFallback by rememberSaveable { mutableStateOf(false) }
  var hasPromptedRuntimePerms by remember { mutableStateOf(viewModel.hasPromptedRuntimePermissions()) }
  var permissionRefreshTick by remember { mutableIntStateOf(0) }

  var isActivityResumed by remember {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
  }
  val shouldSuppressFloatingOverlay =
    !hasCompletedOnboarding ||
      showFloatingStoreModal ||
      selectedTab == 1 ||
      openThemeTarget != null ||
      showLauncherGuideDialog

  LaunchedEffect(isActivityResumed, shouldSuppressFloatingOverlay) {
    GlobalPetStateBus.getInstance(context).setInAppOverlaySuppressed(
      isActivityResumed && shouldSuppressFloatingOverlay,
    )
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          isActivityResumed = true
          WidgetSyncHelper.handleRevertBroadcast(context)
          viewModel.refreshPermissions()
          hasPromptedRuntimePerms = viewModel.hasPromptedRuntimePermissions()
          permissionRefreshTick++
          viewModel.verifyCactusReadiness()
          viewModel.onOtaAppResumed()
        }
        Lifecycle.Event.ON_PAUSE,
        Lifecycle.Event.ON_STOP,
        Lifecycle.Event.ON_DESTROY -> {
          isActivityResumed = false
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      GlobalPetStateBus.getInstance(context).setInAppOverlaySuppressed(false)
    }
  }

  val activityPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.markRuntimePermissionsPrompted()
      hasPromptedRuntimePerms = true
      viewModel.refreshPermissions()
      permissionRefreshTick++
    }
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.markRuntimePermissionsPrompted()
      hasPromptedRuntimePerms = true
      viewModel.refreshPermissions()
      permissionRefreshTick++
    }
  val batchRuntimePermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.markRuntimePermissionsPrompted()
      hasPromptedRuntimePerms = true
      viewModel.refreshPermissions()
      permissionRefreshTick++
    }
  val backupExportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        viewModel.exportBackupToUri(uri)
      }
    }
  val backupImportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.importBackupFromUri(uri)
      }
    }
  val shareThemesExportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        viewModel.exportShareableThemesToUri(uri)
      }
    }
  val shareThemesImportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.importShareableThemesFromUri(uri)
      }
    }
  val floatingRigPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isNotEmpty()) {
        viewModel.importUniversalFloatingRigs(uris)
      }
    }
  val floatingFolderTreeLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
      if (treeUri != null) {
        viewModel.importFloatingPackFolder(treeUri)
      }
    }
  val onCopyRedactedCrashLog: () -> Unit = {
    val report = viewModel.buildRedactedIssueReport()
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("livingpet_redacted_log", report))
    Toast.makeText(context, "Redacted log copied to clipboard.", Toast.LENGTH_SHORT).show()
  }
  val onReportGitHubIssue: () -> Unit = {
    val url = viewModel.buildPrefilledGitHubIssueUrl()
    val opened =
      runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
      }.isSuccess
    if (!opened) {
      Toast.makeText(context, "No browser app found to open GitHub.", Toast.LENGTH_SHORT).show()
    }
  }

  val effectivePetState =
    remember(petState, globalSyncState) {
      val now = System.currentTimeMillis()
      petState.copy(
        currentAction = globalSyncState.effectivePetAction(now),
        statusLine = globalSyncState.effectiveStatusLine(now),
      )
    }
  val effectiveReaction =
    remember(activeReaction, globalSyncState) {
      val now = System.currentTimeMillis()
      if (globalSyncState.isReactionActive(now)) globalSyncState.effectiveReactionEffect(now)
      else activeReaction
    }

  val moodColor by
    animateColorAsState(
      targetValue = moodAccentColor(effectivePetState, effectiveReaction),
      animationSpec = tween(durationMillis = 320),
      label = "moodColor",
    )

  if (showLauncherGuideDialog) {
    LauncherWidgetGuideDialog(onDismiss = { showLauncherGuideDialog = false })
  }

  if (!hasCompletedOnboarding) {
    val runtimeGateState =
      remember(context, permissions, hasPromptedRuntimePerms, permissionRefreshTick) {
        RuntimePermissionHelper.evaluateGateState(
          context = context,
          activity = context.findActivityOrNull(),
          hasPromptedBefore = hasPromptedRuntimePerms,
        )
      }
    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = AmoledBlack,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxSize()) {
          OnboardingFlowScreen(
            starterPets = widgetPets,
            activePet = widgetActivePet,
            petState = effectivePetState,
            moodColor = moodColor,
            showLauncherFallback = onboardingLauncherFallback,
            runtimePermissionState = runtimeGateState,
            hasPromptedRuntimePermissions = hasPromptedRuntimePerms,
            onRequestRuntimePermissions = { perms ->
              if (perms.isNotEmpty()) {
                batchRuntimePermissionLauncher.launch(perms.toTypedArray())
              }
            },
            onOpenAppSettings = {
              val intent =
                Intent(
                  Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                  Uri.parse("package:${context.packageName}"),
                )
              runCatching { context.startActivity(intent) }
            },
            onSelectStarterPet = viewModel::selectWidgetPet,
            onPinRecommendedWidget = {
              val pinned =
                requestPinWidget(
                  context = context,
                  providerClass = TransparentPetWidgetProvider::class.java,
                  requestCode = 302,
                  widgetTitle = "Living Pet Transparent (2x2)",
                )
              if (!pinned) onboardingLauncherFallback = true
            },
            onPinHabitatWidget = {
              val pinned =
                requestPinWidget(
                  context = context,
                  providerClass = PetWidgetProvider::class.java,
                  requestCode = 301,
                  widgetTitle = "Living Pet Habitat (3x2)",
                )
              if (!pinned) onboardingLauncherFallback = true
            },
            onToggleLauncherFallback = {
              onboardingLauncherFallback = !onboardingLauncherFallback
            },
            onCompleteOnboarding = viewModel::completeOnboarding,
          )
        }
      }
    }
    return
  }

  if (showFloatingStoreModal) {
    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = AmoledBlack,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { storePadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(storePadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxSize()) {
          FloatingStoreScreen(
            uiState = floatingStoreUiState,
            pacedFpsDecision = floatingPacedFps,
            blendOutput = floatingBlendOutput,
            isQuietHoursActive = isQuietHoursActive,
            moodColor = moodColor,
            onBack = { showFloatingStoreModal = false },
            onActivateRig = viewModel::activateFloatingRig,
            onInstallCatalogRig = viewModel::downloadFloatingRig,
            onCancelDownload = viewModel::cancelFloatingRigDownload,
            onRemoveRig = viewModel::removeFloatingRig,
            onSelectUserFpsCap = viewModel::setFloatingUserFpsCap,
            onOpenSingleRigPicker = {
              floatingRigPickerLauncher.launch(arrayOf("*/*"))
            },
            onOpenBundleRigPicker = {
              floatingFolderTreeLauncher.launch(null)
            },
            onDismissDiagnostic = viewModel::dismissFloatingDiagnostic,
            onDismissMeteredPrompt = viewModel::dismissFloatingMeteredPrompt,
            onAllowMeteredAlways = { viewModel.setAllowMeteredDownloads(true) },
            onRenderFailure = viewModel::reportFloatingRenderFailure,
          )
        }
      }
    }
    return
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = AmoledBlack,
    contentWindowInsets = WindowInsets.safeDrawing,
    bottomBar = {
      NavigationBar(
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        windowInsets = WindowInsets.navigationBars,
        modifier = Modifier.border(width = 0.5.dp, color = GlassBorderSubtle),
      ) {
        NavigationBarItem(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          modifier = Modifier.testTag("tab_pet_preview"),
          icon = { Icon(Icons.Filled.Pets, contentDescription = null) },
          label = { Text(stringResource(R.string.tab_pet_preview)) },
          colors = navItemColors(moodColor),
        )
        NavigationBarItem(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          modifier = Modifier.testTag("tab_themes"),
          icon = { Icon(Icons.Filled.Palette, contentDescription = null) },
          label = { Text(stringResource(R.string.tab_themes)) },
          colors = navItemColors(moodColor),
        )
        NavigationBarItem(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          modifier = Modifier.testTag("tab_setup"),
          icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
          label = { Text(stringResource(R.string.tab_setup)) },
          colors = navItemColors(moodColor),
        )
      }
    },
  ) { innerPadding ->
    val isStoreOpen = selectedTab == 1 || (selectedTab == 0 && openThemeTarget != null)
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Brush.verticalGradient(listOf(SoftBackdropTop, SoftBackdropBottom)))
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 600.dp)
            .fillMaxWidth()
            .then(
              if (isStoreOpen) Modifier.fillMaxSize()
              else Modifier.verticalScroll(rememberScrollState()),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
      ) {
        HeaderBar(
          activeEngine = activeEngine,
          moodColor = moodColor,
        )

        Spacer(modifier = Modifier.height(14.dp))

        when (selectedTab) {
          0 ->
            PetPreviewTab(
              previewViewMode = previewViewMode,
              petState = effectivePetState,
              globalSyncState = globalSyncState,
              snapshot = snapshot,
              telemetry = telemetry,
              activeReaction = effectiveReaction,
              rootModeEnabled = rootModeEnabled,
              widgetPets = widgetPets,
              floatedPets = floatedPets,
              widgetActivePet = widgetActivePet,
              floatedActivePet = floatedActivePet,
              widgetInstances = widgetInstances,
              selectedTargetWidgetId = selectedTargetWidgetId,
              widgetStoreStatus = widgetStoreStatus,
              widgetStoreIsError = widgetStoreIsError,
              startupRecoveryMessage = startupRecoveryMessage,
              floatedStoreStatus = floatedStoreStatus,
              floatedStoreIsError = floatedStoreIsError,
              isImportingFloatedPets = isImportingFloatedPets,
              isImportingCustomSuit = isImportingCustomSuit,
              alwaysFloatEnabled = alwaysFloatEnabled,
              homeOnlyMode = homeOnlyMode,
              autoStartOnBoot = autoStartOnBoot,
              overlayGranted = permissions.overlayGranted,
              floatingServiceRunning = floatingServiceRunning,
              geminiApiKey = geminiApiKey,
              groqApiKey = groqApiKey,
              autoGenerateMissingEmotions = autoGenerateMissingEmotions,
              isGeneratingAiPet = isGeneratingAiPet,
              rollingStepStatus = rollingStepStatus,
              rollingWindowFrames = rollingWindowFrames,
              rollingWindowPetId = rollingWindowPetId,
              moodColor = moodColor,
              favoritePetIds = favoritePetIds,
              habitMemorySnapshot = habitMemorySnapshot,
              hapticFeedbackEnabled = hapticFeedbackEnabled,
              isQuietHoursActive = isQuietHoursActive,
              previousCrashSummary = previousCrashSummary,
              onCopyRedactedCrashLog = onCopyRedactedCrashLog,
              onReportGitHubIssue = onReportGitHubIssue,
              openThemeTarget = openThemeTarget,
              onOpenThemeStore = { target -> openThemeTarget = target },
              onCloseThemeStore = { openThemeTarget = null },
              onNavigateToThemesTab = { selectedTab = 1 },
              onSelectPreviewMode = viewModel::setPreviewViewMode,
              onSelectTargetWidget = viewModel::selectTargetWidgetId,
              onDismissStartupRecovery = viewModel::dismissStartupRecovery,
              onRiveInspected = viewModel::updateRiveInspection,
              hasCachedFloatedFrames = viewModel::hasCachedFloatedFrames,
              onCapturedFloatedPngDataUrls = viewModel::saveFloatedCapturedPngDataUrls,
              onUploadFloatedUris = viewModel::importFloatedRivPets,
              onImportCustomSuitPhoto = viewModel::importCustomSuitPhoto,
              onSelectWidgetPet = viewModel::selectWidgetPet,
              onSelectFloatedPet = viewModel::selectFloatedPet,
              onToggleFavoritePet = viewModel::toggleFavoritePet,
              onDeleteWidgetPet = { id -> viewModel.deletePetForTarget(id, PetTarget.WIDGET) },
              onDeleteFloatedPet = { id -> viewModel.deletePetForTarget(id, PetTarget.FLOATED) },
              onUpdateGeminiApiKey = viewModel::updateGeminiApiKey,
              onUpdateGroqApiKey = viewModel::updateGroqApiKey,
              onToggleAutoGenerateEmotions = viewModel::toggleAutoGenerateMissingEmotions,
              onGenerateAiNeonPet = viewModel::generateAiNeonPet,
              onPatHead = viewModel::patHead,
              onPokeBody = viewModel::pokeBody,
              onFeed = viewModel::feedPet,
              onThink = viewModel::forceThink,
              onSimHeat = viewModel::simulateHeat43C,
              onSimCharge = viewModel::simulateCharge92W,
              onSimNight = viewModel::simulateNightSleep,
              onLivePulse = viewModel::pulseSensors,
              onToggleRoot = viewModel::toggleRootSysfs,
              onToggleAlwaysFloat = viewModel::toggleAlwaysFloat,
              onToggleHomeOnlyMode = viewModel::toggleHomeOnlyMode,
              onToggleAutoStartOnBoot = viewModel::toggleAutoStartOnBoot,
              onRequestOverlayPermission = {
                val intent =
                  Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                  )
                runCatching { context.startActivity(intent) }
              },
              onPinWidget = {
                val pinned =
                  requestPinWidget(
                    context = context,
                    providerClass = PetWidgetProvider::class.java,
                    requestCode = 301,
                    widgetTitle = "Living Pet Habitat (3x2)",
                  )
                if (!pinned) showLauncherGuideDialog = true
              },
              onPinTransparentWidget = {
                val pinned =
                  requestPinWidget(
                    context = context,
                    providerClass = TransparentPetWidgetProvider::class.java,
                    requestCode = 302,
                    widgetTitle = "Living Pet Transparent (2x2)",
                  )
                if (!pinned) showLauncherGuideDialog = true
              },
              onPinLargeTransparentWidget = {
                val pinned =
                  requestPinWidget(
                    context = context,
                    providerClass = TransparentPetLargeWidgetProvider::class.java,
                    requestCode = 303,
                    widgetTitle = "Living Pet Transparent (3x3)",
                  )
                if (!pinned) showLauncherGuideDialog = true
              },
              onPinTransparent6x5Widget = {
                val pinned =
                  requestPinWidget(
                    context = context,
                    providerClass = TransparentPet6x5WidgetProvider::class.java,
                    requestCode = 304,
                    widgetTitle = "Living Pet Transparent (6x5)",
                  )
                if (!pinned) showLauncherGuideDialog = true
              },
              onPinAutoResizeWidget = {
                val pinned =
                  requestPinWidget(
                    context = context,
                    providerClass = TransparentPetAutoResizeWidgetProvider::class.java,
                    requestCode = 305,
                    widgetTitle = "Living Pet Auto-Resize (1x1–6x6)",
                  )
                if (!pinned) showLauncherGuideDialog = true
              },
              onShowLauncherGuide = { showLauncherGuideDialog = true },
              activeFloatingRig = activeFloatingRig,
              floatingBlendOutput = floatingBlendOutput,
              floatingPacedFps = floatingPacedFps,
              floatingDiagnostic = floatingStoreUiState.diagnostic,
              floatingPackOutput = floatingPackOutput,
              onOpenFloatingStore = { showFloatingStoreModal = true },
              onTriggerFloatingEmotion = viewModel::triggerFloatingEmotionTest,
              onTriggerFloatingPackState = viewModel::triggerFloatingPackState,
              onDismissFloatingDiagnostic = viewModel::dismissFloatingDiagnostic,
              onFloatingRenderFailure = viewModel::reportFloatingRenderFailure,
              modifier = if (isStoreOpen) Modifier.weight(1f) else Modifier,
            )
          1 -> {
            if (previewViewMode == PreviewViewMode.FLOATED) {
              Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(16.dp))
                      .background(GlassSurfaceElevated)
                      .border(1.dp, GlassBorderSubtle, RoundedCornerShape(16.dp))
                      .padding(4.dp),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  val widgetSelected = false
                  val floatedSelected = true
                  listOf(
                    Triple("Widget Themes", widgetSelected, "themes_target_widget" to PreviewViewMode.WIDGET),
                    Triple("Floating Rigs", floatedSelected, "themes_target_floated" to PreviewViewMode.FLOATED),
                  ).forEach { (label, isSelected, tagAndMode) ->
                    val (tag, mode) = tagAndMode
                    androidx.compose.material3.Surface(
                      onClick = { viewModel.setPreviewViewMode(mode) },
                      modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag(tag),
                      shape = RoundedCornerShape(12.dp),
                      color = if (isSelected) moodColor.copy(alpha = 0.2f) else Color.Transparent,
                      border =
                        if (isSelected) BorderStroke(1.dp, moodColor.copy(alpha = 0.7f))
                        else null,
                    ) {
                      Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                      ) {
                        Text(
                          text = label,
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                          color = if (isSelected) moodColor else TextSecondary,
                          maxLines = 1,
                        )
                      }
                    }
                  }
                }
                Spacer(modifier = Modifier.height(10.dp))
                FloatingStoreScreen(
                  uiState = floatingStoreUiState,
                  pacedFpsDecision = floatingPacedFps,
                  blendOutput = floatingBlendOutput,
                  isQuietHoursActive = isQuietHoursActive,
                  moodColor = moodColor,
                  onBack = { selectedTab = 0 },
                  onActivateRig = viewModel::activateFloatingRig,
                  onInstallCatalogRig = viewModel::downloadFloatingRig,
                  onCancelDownload = viewModel::cancelFloatingRigDownload,
                  onRemoveRig = viewModel::removeFloatingRig,
                  onSelectUserFpsCap = viewModel::setFloatingUserFpsCap,
                  onOpenSingleRigPicker = { floatingRigPickerLauncher.launch(arrayOf("*/*")) },
                  onOpenBundleRigPicker = { floatingFolderTreeLauncher.launch(null) },
                  onDismissDiagnostic = viewModel::dismissFloatingDiagnostic,
                  onDismissMeteredPrompt = viewModel::dismissFloatingMeteredPrompt,
                  onAllowMeteredAlways = { viewModel.setAllowMeteredDownloads(true) },
                  onRenderFailure = viewModel::reportFloatingRenderFailure,
                  showTopBar = false,
                  modifier = Modifier.weight(1f),
                )
              }
            } else {
              val storeTarget = PetTarget.WIDGET
              val effectiveWidgetActive =
                remember(widgetActivePet, widgetPets, widgetInstances, selectedTargetWidgetId) {
                  val inst = widgetInstances.firstOrNull { it.appWidgetId == selectedTargetWidgetId }
                  val overrideId = inst?.petId
                  if (!overrideId.isNullOrBlank()) {
                    widgetPets.firstOrNull { it.id == overrideId } ?: widgetActivePet
                  } else {
                    widgetActivePet
                  }
                }
              IsolatedPetStoreSection(
                target = storeTarget,
                pets = widgetPets,
                activePet = effectiveWidgetActive,
                petState = effectivePetState,
                statusMessage = widgetStoreStatus,
                isErrorStatus = widgetStoreIsError,
                isImporting = false,
                isImportingCustomSuit = isImportingCustomSuit,
                moodColor = moodColor,
                hasCachedFloatedFrames = viewModel::hasCachedFloatedFrames,
                onRiveInspected = viewModel::updateRiveInspection,
                onCapturedFloatedPngDataUrls = viewModel::saveFloatedCapturedPngDataUrls,
                onUploadUris = {},
                onImportCustomSuitPhoto = { uri, name, mode ->
                  viewModel.importCustomSuitPhoto(uri, name, mode, storeTarget)
                },
                onSelectPet = viewModel::selectWidgetPet,
                onDeletePet = { id -> viewModel.deletePetForTarget(id, storeTarget) },
                favoritePetIds = favoritePetIds,
                onToggleFavoritePet = viewModel::toggleFavoritePet,
                showTargetToggle = true,
                previewViewMode = previewViewMode,
                onSelectPreviewMode = viewModel::setPreviewViewMode,
                geminiApiKey = geminiApiKey,
                groqApiKey = groqApiKey,
                autoGenerateMissingEmotions = autoGenerateMissingEmotions,
                isGeneratingAiPet = isGeneratingAiPet,
                onUpdateGeminiApiKey = viewModel::updateGeminiApiKey,
                onUpdateGroqApiKey = viewModel::updateGroqApiKey,
                onToggleAutoGenerateEmotions = viewModel::toggleAutoGenerateMissingEmotions,
                onGenerateAiNeonPet = viewModel::generateAiNeonPet,
                widgetInstances = widgetInstances,
                selectedTargetWidgetId = selectedTargetWidgetId,
                onSelectTargetWidget = viewModel::selectTargetWidgetId,
                shareableThemeStatusMessage = shareableThemeStatusMessage,
                onExportShareableThemes = {
                  shareThemesExportLauncher.launch("livingpet_themes_${System.currentTimeMillis() / 1000}.json")
                },
                onImportShareableThemes = {
                  shareThemesImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                modifier = Modifier.weight(1f),
              )
            }
          }
          else ->
            SetupTab(
              permissions = permissions,
              serviceRunning = serviceRunning,
              alwaysFloatEnabled = alwaysFloatEnabled,
              homeOnlyMode = homeOnlyMode,
              autoStartOnBoot = autoStartOnBoot,
              floatingServiceRunning = floatingServiceRunning,
              telemetry = telemetry,
              cactusStatus = cactusStatus,
              cactusDiagnosticsText = cactusDiagnosticsText,
              isTestingDaemon = isTestingDaemon,
              integrityReport = integrityReport,
              otaUpdateState = otaUpdateState,
              moodColor = moodColor,
              geminiApiKey = geminiApiKey,
              groqApiKey = groqApiKey,
              autoGenerateMissingEmotions = autoGenerateMissingEmotions,
              byokUiState = byokUiState,
              rootModeEnabled = rootModeEnabled,
              hasQuickBackup = hasQuickBackup,
              backupStatusMessage = backupStatusMessage,
              activeEngineLabel = activeEngine,
              snapshot = snapshot,
              brainLogs = brainLogs,
              recentHabits = recentHabits,
              riveInfo = riveInfo,
              rollingStepStatus = rollingStepStatus,
              logcatEntries = logcatEntries,
              logFilterMode = logFilterMode,
              logSearchQuery = logSearchQuery,
              showSystemNoise = showSystemNoise,
              logcatPaused = logcatPaused,
              logcatStreaming = logcatStreaming,
              logcatStreamSource = logcatStreamSource,
              previousCrashSummary = previousCrashSummary,
              hapticFeedbackEnabled = hapticFeedbackEnabled,
              quietHoursEnabled = quietHoursEnabled,
              quietHoursStartHour = quietHoursStartHour,
              quietHoursEndHour = quietHoursEndHour,
              launcherPolicyLabel = launcherPolicyLabel,
              launcherStatusMessage = launcherStatusMessage,
              onToggleHapticFeedback = viewModel::toggleHapticFeedback,
              onToggleQuietHours = viewModel::toggleQuietHours,
              onChangeQuietSchedule = viewModel::setQuietHoursSchedule,
              onTriggerSelfHealNow = viewModel::triggerSelfHealNow,
              onCopyRedactedCrashLog = onCopyRedactedCrashLog,
              onReportGitHubIssue = onReportGitHubIssue,
              allowMeteredDownloads = allowMeteredDownloads,
              offlineQueueCount = offlineQueueCount,
              onToggleAllowMeteredDownloads = viewModel::setAllowMeteredDownloads,
              onDownloadUpdateWithBypass = viewModel::downloadAndInstallUpdate,
              onCancelOtaDownload = viewModel::cancelOtaDownload,
              onDismissOtaMeteredPrompt = viewModel::dismissOtaMeteredPrompt,
              onDownloadCactusWithBypass = viewModel::downloadNeedleAndEngine,
              onCancelCactusDownload = viewModel::cancelCactusDownload,
              onDismissCactusMeteredPrompt = viewModel::dismissCactusMeteredPrompt,
              onSelectOtaChannel = viewModel::setOtaUpdateChannel,
              onCheckForUpdates = viewModel::checkForUpdates,
              onOpenUpdateDialog = viewModel::openUpdateDialog,
              onDownloadAndInstallUpdate = { viewModel.downloadAndInstallUpdate(bypassMeteredGuard = false) },
              onDismissUpdateDialog = viewModel::dismissUpdateDialog,
              onUpdateGeminiApiKey = viewModel::updateGeminiApiKey,
              onClearGeminiApiKey = viewModel::clearGeminiApiKey,
              onTestGeminiApiKey = viewModel::testGeminiApiKey,
              onUpdateGroqApiKey = viewModel::updateGroqApiKey,
              onClearGroqApiKey = viewModel::clearGroqApiKey,
              onTestGroqApiKey = viewModel::testGroqApiKey,
              onToggleAutoGenerateEmotions = viewModel::toggleAutoGenerateMissingEmotions,
              onSaveQuickBackup = viewModel::saveQuickBackup,
              onRestoreQuickBackup = viewModel::restoreQuickBackup,
              onExportBackupJson = {
                backupExportLauncher.launch("livingpet_backup_${System.currentTimeMillis() / 1000}.json")
              },
              onImportBackupJson = {
                backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
              },
              onToggleRoot = viewModel::toggleRootSysfs,
              onReplayOnboarding = viewModel::resetOnboarding,
              onShowLauncherGuide = { showLauncherGuideDialog = true },
              onRequestOverlay = {
                val intent =
                  Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                  )
                runCatching { context.startActivity(intent) }
              },
              onRequestUsageStats = {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
              },
              onRequestActivity = {
                activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
              },
              onRequestNotifications = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              },
              onRequestBattery = {
                val intent =
                  Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                  }
                runCatching { context.startActivity(intent) }
              },
              onToggleService = viewModel::toggleService,
              onToggleAlwaysFloat = viewModel::toggleAlwaysFloat,
              onToggleHomeOnlyMode = viewModel::toggleHomeOnlyMode,
              onToggleAutoStartOnBoot = viewModel::toggleAutoStartOnBoot,
              onDownloadCactus = { modelUrl, engineUrl ->
                viewModel.downloadNeedleAndEngine(modelUrl, engineUrl, bypassMeteredGuard = false)
              },
              onRestartAndTestDaemon = viewModel::restartAndTestDaemon,
              onDeleteCactus = viewModel::deleteCactusAssets,
              onRunIntegrityCheck = viewModel::refreshIntegrityChecks,
              onForceThink = viewModel::forceThink,
              onConsolidateNow = viewModel::runConsolidationNow,
              onSimHeat = viewModel::simulateHeat43C,
              onSimCharge = viewModel::simulateCharge92W,
              onSimNight = viewModel::simulateNightSleep,
              onLivePulse = viewModel::pulseSensors,
              onSelectLogFilter = viewModel::setLogFilterMode,
              onLogSearchQueryChange = viewModel::setLogSearchQuery,
              onToggleShowSystemNoise = viewModel::toggleShowSystemNoise,
              onToggleLogPause = viewModel::toggleLogPause,
              onClearLogs = viewModel::clearLogcatLogs,
              onDismissPreviousCrash = viewModel::dismissPreviousCrashSummary,
              onFormatLogsForCopy = viewModel::formatLogcatEntries,
              onFormatRedactedReport = viewModel::formatRedactedLogcatReport,
              activeFloatingRigName = activeFloatingRig?.name ?: "Mochi-Stride (Walking Cat)",
              activeFloatingRigFormatBadge = activeFloatingRig?.format?.badgeLabel ?: "Walking Cat",
              activeFloatingRigFpsBadge = floatingPacedFps.badgeLabel,
              onOpenFloatingStore = { showFloatingStoreModal = true },
            )
        }

        if (!isStoreOpen) {
          Spacer(modifier = Modifier.height(16.dp))
          AlwaysPossibleFooterBadge(accentColor = moodColor)
          Spacer(modifier = Modifier.height(10.dp))
        }
      }
    }
  }
}

@Composable
private fun HeaderBar(
  activeEngine: String,
  moodColor: Color,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineMedium,
        color = TextPrimary,
      )
      Text(
        text = stringResource(R.string.header_subtitle),
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
      )
    }
    Box(
      modifier =
        Modifier.clip(RoundedCornerShape(50))
          .background(GlassSurfaceElevated)
          .border(1.dp, moodColor.copy(alpha = 0.45f), RoundedCornerShape(50))
          .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
      Text(
        text = activeEngine,
        style = MaterialTheme.typography.labelSmall,
        color = moodColor,
      )
    }
  }
}

@Composable
private fun navItemColors(accent: Color) =
  NavigationBarItemDefaults.colors(
    selectedIconColor = accent,
    selectedTextColor = accent,
    indicatorColor = accent.copy(alpha = 0.14f),
    unselectedIconColor = TextSecondary,
    unselectedTextColor = TextSecondary,
  )

@Composable
private fun LauncherWidgetGuideDialog(onDismiss: () -> Unit) {
  Dialog(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(24.dp))
          .background(Brush.verticalGradient(listOf(ObsidianSurface, AmoledBlack)))
          .border(BorderStroke(1.dp, CyanGlow.copy(alpha = 0.65f)), RoundedCornerShape(24.dp))
          .padding(20.dp)
          .testTag("dialog_launcher_widget_guide"),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Filled.Widgets,
          contentDescription = null,
          tint = CyanGlow,
        )
        Spacer(modifier = Modifier.widthIn(min = 8.dp))
        Text(
          text = stringResource(R.string.launcher_fallback_title),
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          fontWeight = FontWeight.Bold,
        )
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = stringResource(R.string.launcher_fallback_steps),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
      Spacer(modifier = Modifier.height(16.dp))
      Button(
        onClick = onDismiss,
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("btn_close_launcher_guide"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = AmoledBlack),
      ) {
        Text(
          text = "Got It",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

private fun requestPinWidget(
  context: Context,
  providerClass: Class<*>,
  requestCode: Int,
  widgetTitle: String,
): Boolean {
  val appWidgetManager = AppWidgetManager.getInstance(context)
  val provider = ComponentName(context, providerClass)
  if (appWidgetManager.isRequestPinAppWidgetSupported) {
    val callbackIntent = Intent(context, providerClass)
    val successCallback =
      PendingIntent.getBroadcast(
        context,
        requestCode,
        callbackIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val accepted = runCatching {
      appWidgetManager.requestPinAppWidget(provider, null, successCallback)
    }.getOrDefault(false)
    if (accepted) return true
  }
  Toast.makeText(
    context,
    "Add $widgetTitle from your launcher's Widgets menu.",
    Toast.LENGTH_LONG,
  ).show()
  return false
}
