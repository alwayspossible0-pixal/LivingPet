package com.manas.livingpet

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.manas.livingpet.brain.AiNeonPetGenerator
import com.manas.livingpet.brain.CactusAssetsStatus
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.SysfsTelemetry
import com.manas.livingpet.security.IntegritySelfCheck
import com.manas.livingpet.sensors.RootSysfsReader
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.ui.ByokKeyUiState
import com.manas.livingpet.ui.OnboardingFlowScreen
import com.manas.livingpet.ui.PermissionStatus
import com.manas.livingpet.ui.SetupTab
import com.manas.livingpet.ui.theme.CyanGlow
import com.manas.livingpet.ui.theme.LivingPetTheme
import com.manas.livingpet.update.OtaUpdateUiState

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LivingPetEverydayUxTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `root sysfs defaults to disabled for non-rooted everyday phones`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("living_pet_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    val reader = RootSysfsReader(context)
    assertFalse(reader.rootModeEnabled.value)
    assertEquals("BatteryManager", SysfsTelemetry().sysfsPathUsed)
    val live = reader.readTelemetry()
    assertEquals("Android BatteryManager", live.sysfsPathUsed)
    assertFalse(live.rootVerified)
  }

  @Test
  fun `onboarding state defaults to incomplete, persists completion, and resets cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = PetStoreManager.getInstance(context)
    store.resetOnboarding()
    assertFalse(store.hasCompletedOnboarding.value)

    store.completeOnboarding()
    assertTrue(store.hasCompletedOnboarding.value)

    store.reloadFromDisk()
    assertTrue(store.hasCompletedOnboarding.value)

    store.resetOnboarding()
    assertFalse(store.hasCompletedOnboarding.value)
  }

  @Test
  fun `byok api key testers handle blank, verified responses, and redact secrets on failures`() = runTest {
    val blankGem = AiNeonPetGenerator.testGeminiApiKey("   ")
    assertFalse(blankGem.success)
    assertEquals("GEMINI", blankGem.provider)

    val okGem =
      AiNeonPetGenerator.testGeminiApiKey("AIzaFakeValidKey12345") { url ->
        assertTrue(url.contains("/v1beta/models?key="))
        AiNeonPetGenerator.HttpPostOutcome(
          body = """{"models":[{"name":"models/gemini-3.5-flash-lite"},{"name":"models/gemini-3.8-flash"}]}""",
          httpCode = 200,
        )
      }
    assertTrue(okGem.success)
    assertTrue(okGem.message.contains("2 models"))

    val secretGroq = "gsk_SuperSecretToken987654321"
    val failGroq =
      AiNeonPetGenerator.testGroqApiKey(secretGroq) { url, headers ->
        assertTrue(url.startsWith("https://api.groq.com/"))
        assertEquals("Bearer $secretGroq", headers["Authorization"])
        AiNeonPetGenerator.HttpPostOutcome(
          httpCode = 401,
          errorReason = "HTTP 401 for key $secretGroq",
        )
      }
    assertFalse(failGroq.success)
    assertFalse(failGroq.message.contains(secretGroq))
  }

  @Test
  fun `setup tab shows non-rooted badge, byok controls, and hides advanced root and daemon diagnostics until toggled`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val integrity = IntegritySelfCheck.run(context)

    composeTestRule.setContent {
      LivingPetTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          SetupTab(
            permissions = PermissionStatus(),
            serviceRunning = false,
            alwaysFloatEnabled = true,
            homeOnlyMode = false,
            autoStartOnBoot = true,
            floatingServiceRunning = false,
            telemetry = SysfsTelemetry(),
            cactusStatus = CactusAssetsStatus(),
            cactusDiagnosticsText = "READY",
            isTestingDaemon = false,
            integrityReport = integrity,
            otaUpdateState = OtaUpdateUiState(),
            moodColor = CyanGlow,
            geminiApiKey = "AIzaTest1234",
            groqApiKey = "gsk_Test5678",
            autoGenerateMissingEmotions = false,
            byokUiState = ByokKeyUiState(geminiTestMessage = "Gemini key verified", geminiTestSuccess = true),
            rootModeEnabled = false,
            onSelectOtaChannel = {},
            onCheckForUpdates = {},
            onOpenUpdateDialog = {},
            onDownloadAndInstallUpdate = {},
            onDismissUpdateDialog = {},
            onRequestOverlay = {},
            onRequestUsageStats = {},
            onRequestActivity = {},
            onRequestNotifications = {},
            onRequestBattery = {},
            onToggleService = {},
            onToggleAlwaysFloat = {},
            onToggleHomeOnlyMode = {},
            onToggleAutoStartOnBoot = {},
            onDownloadCactus = { _, _ -> },
            onRestartAndTestDaemon = {},
            onDeleteCactus = {},
            onRunIntegrityCheck = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("ota_updates_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("card_byok_settings").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_test_gemini_key").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_clear_gemini_key").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("byok_gemini_status").performScrollTo().assertTextContains("Gemini key verified")

    // Developer & Diagnostics collapsed by default -> offline AI, backup JSON, root sysfs, daemon diagnostics & logcat are NOT present
    composeTestRule.onNodeWithTag("card_offline_ai").assertDoesNotExist()
    composeTestRule.onNodeWithTag("card_backup_restore").assertDoesNotExist()
    composeTestRule.onNodeWithTag("switch_root_sysfs").assertDoesNotExist()
    composeTestRule.onNodeWithTag("setup_daemon_diagnostics_box").assertDoesNotExist()
    composeTestRule.onNodeWithTag("logcat_viewer_card").assertDoesNotExist()

    // Expand Settings -> Developer & Diagnostics
    composeTestRule.onNodeWithTag("btn_toggle_dev_diagnostics").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("card_offline_ai").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("card_backup_restore").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("switch_root_sysfs").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("setup_daemon_diagnostics_box").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_replay_onboarding").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `onboarding 3-step flow walks through welcome, starter selection, and pin fallback`() {
    var selectedPetId = PetStoreManager.BUILT_IN_PET_ID
    var fallbackVisible = false
    var finished = false
    val pets =
      listOf(
        PetStoreManager.BUILT_IN_CYBER_CAT,
        PetStoreManager.BUILT_IN_CYBER_FOX,
        PetStoreManager.BUILT_IN_PULSE_BOT,
        PetStoreManager.BUILT_IN_CORE_ORB,
      )

    composeTestRule.setContent {
      LivingPetTheme {
        OnboardingFlowScreen(
          starterPets = pets,
          activePet = pets.first { it.id == selectedPetId },
          petState = PetStateVector(energy = 0.85f),
          moodColor = CyanGlow,
          showLauncherFallback = fallbackVisible,
          onSelectStarterPet = { selectedPetId = it },
          onPinRecommendedWidget = { fallbackVisible = true },
          onPinHabitatWidget = {},
          onToggleLauncherFallback = { fallbackVisible = !fallbackVisible },
          onCompleteOnboarding = { finished = true },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("onboarding_next_step_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("starter_pet_${PetStoreManager.BUILT_IN_CYBER_FOX_ID}")
      .performScrollTo()
      .performClick()
    composeTestRule.waitForIdle()
    assertEquals(PetStoreManager.BUILT_IN_CYBER_FOX_ID, selectedPetId)

    composeTestRule.onNodeWithTag("onboarding_next_step_2").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("onboarding_pin_widget").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(fallbackVisible)

    composeTestRule.onNodeWithTag("onboarding_finish").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(finished)
  }

  @Test
  fun `onboarding step 1 gate requests only declared runtime perms and shows open settings shortcut on permanent denial`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val declared = com.manas.livingpet.ui.RuntimePermissionHelper.declaredRuntimePermissions(context)
    assertFalse(declared.contains(android.Manifest.permission.SYSTEM_ALERT_WINDOW))
    assertFalse(declared.contains(android.Manifest.permission.PACKAGE_USAGE_STATS))
    assertFalse(declared.contains(android.Manifest.permission.REQUEST_INSTALL_PACKAGES))
    assertFalse(declared.contains(android.Manifest.permission.CAMERA))
    assertFalse(declared.contains(android.Manifest.permission.READ_EXTERNAL_STORAGE))
    assertTrue(declared.contains(android.Manifest.permission.POST_NOTIFICATIONS))
    assertTrue(declared.contains(android.Manifest.permission.ACTIVITY_RECOGNITION))

    var settingsOpened = false
    var nextClicked = false
    val pets = listOf(PetStoreManager.BUILT_IN_CYBER_CAT, PetStoreManager.BUILT_IN_CYBER_FOX)
    val gate =
      com.manas.livingpet.ui.RuntimePermissionGateState(
        items =
          listOf(
            com.manas.livingpet.ui.RuntimePermissionItem(
              permission = android.Manifest.permission.POST_NOTIFICATIONS,
              label = "Notifications (Monitor & Alerts)",
              granted = false,
              permanentlyDenied = true,
            ),
            com.manas.livingpet.ui.RuntimePermissionItem(
              permission = android.Manifest.permission.ACTIVITY_RECOGNITION,
              label = "Activity Recognition (Steps)",
              granted = true,
              permanentlyDenied = false,
            ),
          ),
      )

    composeTestRule.setContent {
      LivingPetTheme {
        OnboardingFlowScreen(
          starterPets = pets,
          activePet = pets.first(),
          petState = PetStateVector(energy = 0.8f),
          moodColor = CyanGlow,
          showLauncherFallback = false,
          runtimePermissionState = gate,
          hasPromptedRuntimePermissions = true,
          onOpenAppSettings = { settingsOpened = true },
          onSelectStarterPet = {},
          onPinRecommendedWidget = {},
          onPinHabitatWidget = {},
          onToggleLauncherFallback = {},
          onCompleteOnboarding = { nextClicked = true },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("onboarding_permission_gate_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("onboarding_perm_denied_notice").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("onboarding_open_app_settings").performScrollTo().performClick()
    assertTrue(settingsOpened)

    // Non-rooted flow is never blocked: user can still proceed cleanly
    composeTestRule.onNodeWithTag("onboarding_next_step_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("onboarding_next_step_2").assertExists()
    composeTestRule.onNodeWithTag("onboarding_skip").performClick()
    assertTrue(nextClicked)
  }

  @Test
  fun `setup tab renders offline ai, backup restore, and dev diagnostics with moved simulators and logcat export`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val integrity = IntegritySelfCheck.run(context)
    var simHeatClicked = false

    composeTestRule.setContent {
      LivingPetTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          SetupTab(
            permissions = PermissionStatus(),
            serviceRunning = false,
            alwaysFloatEnabled = true,
            homeOnlyMode = false,
            autoStartOnBoot = true,
            floatingServiceRunning = false,
            telemetry = SysfsTelemetry(),
            cactusStatus = CactusAssetsStatus(freeStorageBytes = 512L * 1024L * 1024L, hasEnoughStorage = true),
            cactusDiagnosticsText = "READY",
            isTestingDaemon = false,
            integrityReport = integrity,
            otaUpdateState = OtaUpdateUiState(),
            moodColor = CyanGlow,
            hasQuickBackup = true,
            onSelectOtaChannel = {},
            onCheckForUpdates = {},
            onOpenUpdateDialog = {},
            onDownloadAndInstallUpdate = {},
            onDismissUpdateDialog = {},
            onRequestOverlay = {},
            onRequestUsageStats = {},
            onRequestActivity = {},
            onRequestNotifications = {},
            onRequestBattery = {},
            onToggleService = {},
            onToggleAlwaysFloat = {},
            onToggleHomeOnlyMode = {},
            onToggleAutoStartOnBoot = {},
            onDownloadCactus = { _, _ -> },
            onRestartAndTestDaemon = {},
            onDeleteCactus = {},
            onRunIntegrityCheck = {},
            onSimHeat = { simHeatClicked = true },
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    // Offline AI, JSON backup/restore, simulator chips, and logcat viewer are hidden until Developer & Diagnostics is toggled
    composeTestRule.onNodeWithTag("card_offline_ai").assertDoesNotExist()
    composeTestRule.onNodeWithTag("card_backup_restore").assertDoesNotExist()
    composeTestRule.onNodeWithTag("chip_sim_heat").assertDoesNotExist()
    composeTestRule.onNodeWithTag("logcat_viewer_card").assertDoesNotExist()

    composeTestRule.onNodeWithTag("btn_toggle_dev_diagnostics").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("card_offline_ai").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("card_backup_restore").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_backup_restore_snapshot").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("dev_sim_chips_row").performScrollTo()
    composeTestRule.onNodeWithTag("chip_sim_heat").performScrollTo().performClick()
    assertTrue(simHeatClicked)
    composeTestRule.onNodeWithTag("btn_logcat_export").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `home preview offers quick theme switch without simulators and store filters favorites`() {
    val pets =
      listOf(
        PetStoreManager.BUILT_IN_CYBER_CAT,
        PetStoreManager.BUILT_IN_CYBER_FOX,
        PetStoreManager.BUILT_IN_PULSE_BOT,
      )
    var selectedPet = PetStoreManager.BUILT_IN_CYBER_CAT.id
    var browseClicked = false

    composeTestRule.setContent {
      LivingPetTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          com.manas.livingpet.ui.PetPreviewTab(
            previewViewMode = com.manas.livingpet.core.PreviewViewMode.WIDGET,
            petState = PetStateVector(energy = 0.78f),
            snapshot = null,
            telemetry = SysfsTelemetry(),
            activeReaction = com.manas.livingpet.brain.PetReactionEffect.NONE,
            rootModeEnabled = false,
            widgetPets = pets,
            floatedPets = pets,
            widgetActivePet = pets.first { it.id == selectedPet },
            floatedActivePet = pets.first(),
            widgetStoreStatus = null,
            widgetStoreIsError = false,
            startupRecoveryMessage = null,
            floatedStoreStatus = null,
            floatedStoreIsError = false,
            isImportingFloatedPets = false,
            alwaysFloatEnabled = false,
            homeOnlyMode = false,
            autoStartOnBoot = false,
            overlayGranted = false,
            floatingServiceRunning = false,
            geminiApiKey = "",
            groqApiKey = "",
            autoGenerateMissingEmotions = false,
            isGeneratingAiPet = false,
            rollingStepStatus = "1/6",
            rollingWindowFrames = emptyList(),
            rollingWindowPetId = null,
            moodColor = CyanGlow,
            favoritePetIds = setOf(PetStoreManager.BUILT_IN_CYBER_FOX_ID),
            habitMemorySnapshot =
              com.manas.livingpet.memory.HabitMemorySnapshot(
                interactionStreakDays = 4,
                totalInteractions = 19,
                typicalChargeHour = 22,
                auraBoostLevel = 0.45f,
              ),
            onNavigateToThemesTab = { browseClicked = true },
            onSelectPreviewMode = {},
            onDismissStartupRecovery = {},
            onRiveInspected = {},
            hasCachedFloatedFrames = { false },
            onCapturedFloatedPngDataUrls = { _, _ -> },
            onUploadFloatedUris = {},
            onSelectWidgetPet = { selectedPet = it },
            onSelectFloatedPet = {},
            onDeleteWidgetPet = {},
            onDeleteFloatedPet = {},
            onUpdateGeminiApiKey = {},
            onUpdateGroqApiKey = {},
            onToggleAutoGenerateEmotions = {},
            onGenerateAiNeonPet = {},
            onPatHead = {},
            onPokeBody = {},
            onFeed = {},
            onThink = {},
            onToggleRoot = {},
            onToggleAlwaysFloat = {},
            onToggleHomeOnlyMode = {},
            onToggleAutoStartOnBoot = {},
            onRequestOverlayPermission = {},
            onPinWidget = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("chip_sim_heat").assertDoesNotExist()
    composeTestRule.onNodeWithTag("quick_theme_chips_row").assertDoesNotExist()
    composeTestRule.onNodeWithTag("card_habit_memory").assertDoesNotExist()
    composeTestRule.onNodeWithTag("window_widget_preview").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_pin_widget").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_toggle_more_widget_sizes").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_browse_themes_from_home").performScrollTo().performClick()
    assertTrue(browseClicked)
  }

  @Test
  fun `themes tab supports target toggle, curated packs, shareable themes, and favorites filtering`() {
    val pets =
      listOf(
        PetStoreManager.BUILT_IN_CYBER_CAT,
        PetStoreManager.BUILT_IN_CYBER_FOX,
        PetStoreManager.BUILT_IN_PULSE_BOT,
      )
    var previewMode = com.manas.livingpet.core.PreviewViewMode.WIDGET
    val favs = androidx.compose.runtime.mutableStateOf(setOf<String>())
    var exportThemesClicked = false

    composeTestRule.setContent {
      LivingPetTheme {
        com.manas.livingpet.ui.IsolatedPetStoreSection(
          target = com.manas.livingpet.core.PetTarget.WIDGET,
          pets = pets,
          activePet = pets.first(),
          petState = PetStateVector(energy = 0.8f),
          statusMessage = null,
          isErrorStatus = false,
          isImporting = false,
          moodColor = CyanGlow,
          hasCachedFloatedFrames = { false },
          onRiveInspected = {},
          onCapturedFloatedPngDataUrls = { _, _ -> },
          onUploadUris = {},
          onSelectPet = {},
          onDeletePet = {},
          favoritePetIds = favs.value,
          onToggleFavoritePet = { id ->
            favs.value = if (id in favs.value) favs.value - id else favs.value + id
          },
          showTargetToggle = true,
          previewViewMode = previewMode,
          onSelectPreviewMode = { previewMode = it },
          onExportShareableThemes = { exportThemesClicked = true },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("themes_target_floated").performClick()
    assertEquals(com.manas.livingpet.core.PreviewViewMode.FLOATED, previewMode)

    composeTestRule.onNodeWithTag("btn_share_export_themes").performScrollTo().performClick()
    assertTrue(exportThemesClicked)
    composeTestRule.onNodeWithTag("btn_share_import_themes").assertIsDisplayed()

    composeTestRule.onNodeWithTag("grid_visit_theme_store").performScrollToKey("search_and_filters")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("curated_packs_row").assertIsDisplayed()

    composeTestRule.onNodeWithTag("grid_visit_theme_store")
      .performScrollToKey("WIDGET_${PetStoreManager.BUILT_IN_CYBER_FOX_ID}")
    composeTestRule.onNodeWithTag("btn_favorite_pet_${PetStoreManager.BUILT_IN_CYBER_FOX_ID}").performClick()
    composeTestRule.waitForIdle()
    assertTrue(PetStoreManager.BUILT_IN_CYBER_FOX_ID in favs.value)

    composeTestRule.onNodeWithTag("grid_visit_theme_store").performScrollToKey("search_and_filters")
    composeTestRule.onNodeWithTag("filter_store_favorites").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("grid_visit_theme_store")
      .performScrollToKey("WIDGET_${PetStoreManager.BUILT_IN_CYBER_FOX_ID}")
    composeTestRule.onNodeWithTag("btn_favorite_pet_${PetStoreManager.BUILT_IN_CYBER_FOX_ID}").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_favorite_pet_${PetStoreManager.BUILT_IN_PULSE_BOT_ID}").assertDoesNotExist()
  }

  @Test
  fun `setup tab exposes quiet hours, haptics toggle, watchdog self-heal, and github issue reporter`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val integrity = IntegritySelfCheck.run(context)
    var hapticState = true
    var quietState = false
    var quietStart = 22
    var quietEnd = 7
    var selfHealClicked = false
    var copyCrashClicked = false
    var openIssueClicked = false

    composeTestRule.setContent {
      LivingPetTheme {
        val hapticsUi = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(hapticState) }
        val quietUi = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(quietState) }
        val startUi = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(quietStart) }
        val endUi = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(quietEnd) }
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          SetupTab(
            permissions = PermissionStatus(),
            serviceRunning = false,
            alwaysFloatEnabled = false,
            homeOnlyMode = false,
            autoStartOnBoot = false,
            floatingServiceRunning = false,
            telemetry = SysfsTelemetry(),
            cactusStatus = CactusAssetsStatus(freeStorageBytes = 512L * 1024L * 1024L, hasEnoughStorage = true),
            cactusDiagnosticsText = "READY",
            isTestingDaemon = false,
            integrityReport = integrity,
            otaUpdateState = OtaUpdateUiState(),
            moodColor = CyanGlow,
            previousCrashSummary = "Sample non-fatal warning",
            hapticFeedbackEnabled = hapticsUi.value,
            quietHoursEnabled = quietUi.value,
            quietHoursStartHour = startUi.value,
            quietHoursEndHour = endUi.value,
            launcherPolicyLabel = "OxygenOS / ColorOS",
            onToggleHapticFeedback = {
              hapticState = it
              hapticsUi.value = it
            },
            onToggleQuietHours = {
              quietState = it
              quietUi.value = it
            },
            onChangeQuietSchedule = { s, e ->
              quietStart = s
              quietEnd = e
              startUi.value = s
              endUi.value = e
            },
            onTriggerSelfHealNow = { selfHealClicked = true },
            onCopyRedactedCrashLog = { copyCrashClicked = true },
            onReportGitHubIssue = { openIssueClicked = true },
            onSelectOtaChannel = {},
            onCheckForUpdates = {},
            onOpenUpdateDialog = {},
            onDownloadAndInstallUpdate = {},
            onDismissUpdateDialog = {},
            onRequestOverlay = {},
            onRequestUsageStats = {},
            onRequestActivity = {},
            onRequestNotifications = {},
            onRequestBattery = {},
            onToggleService = {},
            onToggleAlwaysFloat = {},
            onToggleHomeOnlyMode = {},
            onToggleAutoStartOnBoot = {},
            onDownloadCactus = { _, _ -> },
            onRestartAndTestDaemon = {},
            onDeleteCactus = {},
            onRunIntegrityCheck = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("card_quiet_hours").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("switch_haptic_feedback").performScrollTo().performClick()
    assertFalse(hapticState)

    composeTestRule.onNodeWithTag("switch_quiet_hours").performScrollTo().performClick()
    assertTrue(quietState)

    composeTestRule.onNodeWithTag("btn_quiet_start_inc").performScrollTo().performClick()
    assertEquals(23, quietStart)
    composeTestRule.onNodeWithTag("btn_quiet_end_dec").performScrollTo().performClick()
    assertEquals(6, quietEnd)

    composeTestRule.onNodeWithTag("btn_self_heal_widgets").performScrollTo().performClick()
    assertTrue(selfHealClicked)

    composeTestRule.onNodeWithTag("card_crash_issue_fallback").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_copy_redacted_crash_log").performScrollTo().performClick()
    assertTrue(copyCrashClicked)
    composeTestRule.onNodeWithTag("btn_open_github_issue").performScrollTo().performClick()
    assertTrue(openIssueClicked)
  }

  @Test
  fun `setup tab shows metered download guard dialog, mobile data switch, cancel buttons, and offline queue badge`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val integrity = IntegritySelfCheck.run(context)
    var allowMetered = false
    var downloadOnceClicked = false
    var cancelOtaClicked = false
    var cancelCactusClicked = false
    var waitWifiClicked = false

    composeTestRule.setContent {
      LivingPetTheme {
        val meteredUi = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(allowMetered) }
        val showMeteredPrompt = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          SetupTab(
            permissions = PermissionStatus(),
            serviceRunning = false,
            alwaysFloatEnabled = false,
            homeOnlyMode = false,
            autoStartOnBoot = false,
            floatingServiceRunning = false,
            telemetry = SysfsTelemetry(),
            cactusStatus =
              CactusAssetsStatus(
                freeStorageBytes = 512L * 1024L * 1024L,
                hasEnoughStorage = true,
                resumablePartialBytes = 2048L,
              ),
            cactusDiagnosticsText = "READY",
            isTestingDaemon = false,
            integrityReport = integrity,
            otaUpdateState =
              OtaUpdateUiState(
                availableUpdate =
                  com.manas.livingpet.update.AvailableUpdate(
                    tagName = "v1.2.3",
                    releaseName = "Network Hardening",
                    releaseNotesMarkdown = "Range resume release",
                    apkDownloadUrl = "https://github.com/alwayspossible0-pixal/LivingPet/releases/download/v1.2.3/app.apk",
                    apkFileName = "LivingPet-v1.2.3-arm64.apk",
                    apkSizeBytes = 12L * 1024L * 1024L,
                    sha256SumsUrl = null,
                    isPrerelease = false,
                  ),
                resumablePartialBytes = 4096L,
                awaitingMeteredConfirmation = showMeteredPrompt.value,
                activeNetworkLabel = "Mobile Data (Metered)",
              ),
            moodColor = CyanGlow,
            allowMeteredDownloads = meteredUi.value,
            offlineQueueCount = 2,
            onToggleAllowMeteredDownloads = {
              allowMetered = it
              meteredUi.value = it
            },
            onDownloadUpdateWithBypass = { bypass ->
              if (bypass) {
                downloadOnceClicked = true
                showMeteredPrompt.value = false
              }
            },
            onCancelOtaDownload = { cancelOtaClicked = true },
            onDismissOtaMeteredPrompt = {
              waitWifiClicked = true
              showMeteredPrompt.value = false
            },
            onCancelCactusDownload = { cancelCactusClicked = true },
            onSelectOtaChannel = {},
            onCheckForUpdates = {},
            onOpenUpdateDialog = {},
            onDownloadAndInstallUpdate = {},
            onDismissUpdateDialog = {},
            onRequestOverlay = {},
            onRequestUsageStats = {},
            onRequestActivity = {},
            onRequestNotifications = {},
            onRequestBattery = {},
            onToggleService = {},
            onToggleAlwaysFloat = {},
            onToggleHomeOnlyMode = {},
            onToggleAutoStartOnBoot = {},
            onDownloadCactus = { _, _ -> },
            onRestartAndTestDaemon = {},
            onDeleteCactus = {},
            onRunIntegrityCheck = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    // 1. Metered guard dialog appears and supports "Download Once" or "Wait for Wi-Fi"
    composeTestRule.onNodeWithTag("dialog_metered_download_guard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("btn_metered_download_once").performClick()
    composeTestRule.waitForIdle()
    assertTrue(downloadOnceClicked)
    assertFalse(waitWifiClicked)

    // 2. Mobile data toggle, OTA/Offline AI cancel buttons, and offline queue pill are interactive
    composeTestRule.onNodeWithTag("switch_allow_metered_downloads").performScrollTo().performClick()
    assertTrue(allowMetered)

    composeTestRule.onNodeWithTag("btn_ota_cancel_download").performScrollTo().performClick()
    assertTrue(cancelOtaClicked)

    composeTestRule.onNodeWithTag("byok_offline_queue_pill").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("btn_toggle_dev_diagnostics").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("btn_offline_ai_cancel").performScrollTo().performClick()
    assertTrue(cancelCactusClicked)
  }
}
