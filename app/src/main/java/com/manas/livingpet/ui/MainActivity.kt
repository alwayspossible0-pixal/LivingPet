/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / Main Dashboard Activity
 */
package com.manas.livingpet.ui

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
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
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.manas.livingpet.R
import com.manas.livingpet.core.PetTarget
import com.manas.livingpet.ui.theme.AmoledBlack
import com.manas.livingpet.ui.theme.GlassBorderSubtle
import com.manas.livingpet.ui.theme.GlassSurfaceElevated
import com.manas.livingpet.ui.theme.LivingPetTheme
import com.manas.livingpet.ui.theme.ObsidianSurface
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

  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  var openThemeTarget by rememberSaveable { mutableStateOf<PetTarget?>(null) }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        WidgetSyncHelper.handleRevertBroadcast(context)
        viewModel.refreshPermissions()
        viewModel.verifyCactusReadiness()
        viewModel.onOtaAppResumed()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val activityPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshPermissions()
    }
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshPermissions()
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
          modifier = Modifier.testTag("tab_setup"),
          icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
          label = { Text(stringResource(R.string.tab_setup)) },
          colors = navItemColors(moodColor),
        )
        NavigationBarItem(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          modifier = Modifier.testTag("tab_brain_console"),
          icon = { Icon(Icons.Filled.Psychology, contentDescription = null) },
          label = { Text(stringResource(R.string.tab_brain_console)) },
          colors = navItemColors(moodColor),
        )
      }
    },
  ) { innerPadding ->
    val isStoreOpen = selectedTab == 0 && openThemeTarget != null
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(AmoledBlack)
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
              openThemeTarget = openThemeTarget,
              onOpenThemeStore = { target -> openThemeTarget = target },
              onCloseThemeStore = { openThemeTarget = null },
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
                requestPinWidget(
                  context = context,
                  providerClass = PetWidgetProvider::class.java,
                  requestCode = 301,
                  widgetTitle = "Living Pet Habitat (3x2)",
                )
              },
              onPinTransparentWidget = {
                requestPinWidget(
                  context = context,
                  providerClass = TransparentPetWidgetProvider::class.java,
                  requestCode = 302,
                  widgetTitle = "Living Pet Transparent (2x2)",
                )
              },
              onPinLargeTransparentWidget = {
                requestPinWidget(
                  context = context,
                  providerClass = TransparentPetLargeWidgetProvider::class.java,
                  requestCode = 303,
                  widgetTitle = "Living Pet Transparent (3x3)",
                )
              },
              onPinTransparent6x5Widget = {
                requestPinWidget(
                  context = context,
                  providerClass = TransparentPet6x5WidgetProvider::class.java,
                  requestCode = 304,
                  widgetTitle = "Living Pet Transparent (6x5)",
                )
              },
              onPinAutoResizeWidget = {
                requestPinWidget(
                  context = context,
                  providerClass = TransparentPetAutoResizeWidgetProvider::class.java,
                  requestCode = 305,
                  widgetTitle = "Living Pet Auto-Resize (1x1–6x6)",
                )
              },
              modifier = if (isStoreOpen) Modifier.weight(1f) else Modifier,
            )
          1 ->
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
              onSelectOtaChannel = viewModel::setOtaUpdateChannel,
              onCheckForUpdates = viewModel::checkForUpdates,
              onOpenUpdateDialog = viewModel::openUpdateDialog,
              onDownloadAndInstallUpdate = viewModel::downloadAndInstallUpdate,
              onDismissUpdateDialog = viewModel::dismissUpdateDialog,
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
              onDownloadCactus = viewModel::downloadNeedleAndEngine,
              onRestartAndTestDaemon = viewModel::restartAndTestDaemon,
              onDeleteCactus = viewModel::deleteCactusAssets,
              onRunIntegrityCheck = viewModel::refreshIntegrityChecks,
            )
          else ->
            BrainConsoleTab(
              activeEngineLabel = activeEngine,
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
              onForceThink = viewModel::forceThink,
              onConsolidateNow = viewModel::runConsolidationNow,
              onSelectLogFilter = viewModel::setLogFilterMode,
              onLogSearchQueryChange = viewModel::setLogSearchQuery,
              onToggleShowSystemNoise = viewModel::toggleShowSystemNoise,
              onToggleLogPause = viewModel::toggleLogPause,
              onClearLogs = viewModel::clearLogcatLogs,
              onDismissPreviousCrash = viewModel::dismissPreviousCrashSummary,
              onFormatLogsForCopy = viewModel::formatLogcatEntries,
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

private fun requestPinWidget(
  context: Context,
  providerClass: Class<*>,
  requestCode: Int,
  widgetTitle: String,
) {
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
    appWidgetManager.requestPinAppWidget(provider, null, successCallback)
  } else {
    Toast.makeText(
      context,
      "Add $widgetTitle from your launcher's Widgets menu.",
      Toast.LENGTH_LONG,
    ).show()
  }
}
