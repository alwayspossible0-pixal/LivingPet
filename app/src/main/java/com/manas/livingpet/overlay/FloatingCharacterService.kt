// Powered by ALWAYS POSSIBLE — ALWAYS POSSIBLE AMOLED Liquid Glass Architecture
package com.manas.livingpet.overlay

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.UserManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Choreographer
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.view.GestureDetectorCompat
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.manas.livingpet.R
import com.manas.livingpet.brain.PetCoordinator
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.GlobalPetSyncState
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.floating.BrambleBitmapRenderer
import com.manas.livingpet.floating.BramblePackLoader
import com.manas.livingpet.floating.BrambleStateKey
import com.manas.livingpet.floating.DisplayRefreshPacer
import com.manas.livingpet.floating.FloatingFpsCap
import com.manas.livingpet.floating.FloatingPackBundleLoader
import com.manas.livingpet.floating.FloatingPackStateKey
import com.manas.livingpet.floating.FloatingPackStateMachine
import com.manas.livingpet.floating.FloatingRigEntry
import com.manas.livingpet.floating.FloatingRigFormat
import com.manas.livingpet.floating.FloatingRigRepository
import com.manas.livingpet.floating.LoadedFloatingPackBundle
import com.manas.livingpet.floating.MochiStrideBitmapRenderer
import com.manas.livingpet.floating.PacedFpsDecision
import com.manas.livingpet.floating.PackStateMachineOutput
import com.manas.livingpet.floating.PngFramePackRenderer
import com.manas.livingpet.floating.SvgStateCanvasRenderer
import com.manas.livingpet.sensors.EnvironmentMonitorService
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.ui.MainActivity
import com.manas.livingpet.widget.WidgetSyncHelper

/**
 * Facade over [PetStoreManager] for floating overlay preferences & boot helpers.
 * Keeps a single canonical source of truth in `living_pet_prefs` + device-protected storage.
 */
object FloatingOverlayPrefs {
  @Volatile private var storeRef: PetStoreManager? = null

  private val fallbackAlwaysFloat = MutableStateFlow(true)
  private val fallbackAutoStartBoot = MutableStateFlow(true)
  private val fallbackHomeOnly = MutableStateFlow(false)

  val alwaysFloatEnabled: StateFlow<Boolean>
    get() = storeRef?.alwaysFloatEnabled ?: fallbackAlwaysFloat.asStateFlow()

  val autoStartOnBoot: StateFlow<Boolean>
    get() = storeRef?.autoStartOnBoot ?: fallbackAutoStartBoot.asStateFlow()

  val homeOnlyMode: StateFlow<Boolean>
    get() = storeRef?.homeOnlyMode ?: fallbackHomeOnly.asStateFlow()

  fun ensureLoaded(context: Context): PetStoreManager {
    return PetStoreManager.getInstance(context.applicationContext).also { store ->
      storeRef = store
    }
  }

  fun setAlwaysFloatEnabled(context: Context, enabled: Boolean) {
    ensureLoaded(context).setAlwaysFloatEnabled(enabled)
  }

  fun setAutoStartOnBoot(context: Context, enabled: Boolean) {
    ensureLoaded(context).setAutoStartOnBoot(enabled)
  }

  fun setHomeOnlyMode(context: Context, enabled: Boolean) {
    ensureLoaded(context).setHomeOnlyMode(enabled)
  }

  fun getSavedPosition(context: Context, defaultX: Int, defaultY: Int): Pair<Int, Int> {
    return ensureLoaded(context).getSavedOverlayPosition(defaultX, defaultY)
  }

  fun savePosition(context: Context, x: Int, y: Int) {
    ensureLoaded(context).saveOverlayPosition(x, y)
  }

  fun shouldAutoStartOnBoot(context: Context): Boolean {
    return ensureLoaded(context).shouldAutoStartOnBoot()
  }
}

/**
 * Independent Persistent Foreground Overlay Service rendering unified Floated Character Packs
 * (`WALKING_CAT`, `SVG_PACK`, `PNG_PACK`) on a transparent `260dp x 260dp` WindowManager Canvas surface
 * with zero EGL/OpenGL contexts and clean 120 Hz pacing.
 */
class FloatingCharacterService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private lateinit var windowManager: WindowManager
  private lateinit var coordinator: PetCoordinator
  private lateinit var petStore: PetStoreManager
  private lateinit var globalStateBus: GlobalPetStateBus
  private lateinit var floatingRigRepo: FloatingRigRepository
  private val packStateMachine = FloatingPackStateMachine()

  private var rootContainer: FrameLayout? = null
  private var overlayImageView: ImageView? = null
  private var touchCatcherView: View? = null
  private var layoutParams: WindowManager.LayoutParams? = null

  private var screenReceiverRegistered: Boolean = false
  private var isForegroundActive: Boolean = false
  @Volatile private var isServiceDestroyed: Boolean = false

  private var currentRigIdRendered: String? = null
  private var currentLoadedBundle: LoadedFloatingPackBundle? = null
  private var activeOverlayBitmap: Bitmap? = null
  private var isScreenOn: Boolean = true
  private var lastKnownForegroundPkg: String? = null
  private var homePackagesCache: Set<String> = emptySet()

  private var choreographer: Choreographer? = null
  private var choreographerActive: Boolean = false
  private var lastVsyncNs: Long = 0L
  private var lastPacedEvalMs: Long = 0L
  private var bundleLoadJob: Job? = null
  private var homePollJob: Job? = null

  private val vsyncCallback =
    object : Choreographer.FrameCallback {
      override fun doFrame(frameTimeNanos: Long) {
        if (!choreographerActive || isServiceDestroyed) return
        val container = rootContainer
        if (!isScreenOn || container == null || container.visibility != View.VISIBLE) {
          stopChoreographerLoop()
          return
        }

        val nowMs = System.currentTimeMillis()
        if (nowMs - lastPacedEvalMs >= 1_000L || lastPacedEvalMs == 0L) {
          lastPacedEvalMs = nowMs
          refreshPacedFpsDecision(isPaused = false)
        }
        val decision = _currentPacedFps.value
        if (decision.isPaused || decision.targetFps <= 0) {
          stopChoreographerLoop()
          return
        }

        val elapsedNs = if (lastVsyncNs == 0L) decision.frameIntervalNs else (frameTimeNanos - lastVsyncNs)
        if (elapsedNs >= (decision.frameIntervalNs - 1_200_000L).coerceAtLeast(1_000_000L)) {
          val dtMs = (elapsedNs / 1_000_000L).coerceIn(1L, 120L)
          lastVsyncNs = frameTimeNanos
          val output = packStateMachine.step(dtMs, nowMs)
          renderPackFrame(output)
        }
        if (choreographerActive && !isServiceDestroyed) {
          choreographer?.postFrameCallback(this)
        }
      }
    }

  private val screenReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (isServiceDestroyed) return
        when (intent?.action) {
          Intent.ACTION_SCREEN_OFF -> {
            isScreenOn = false
            onScreenStateChanged(screenOn = false)
          }
          Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
            isScreenOn = true
            onScreenStateChanged(screenOn = true)
          }
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    isServiceDestroyed = false
    windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    coordinator = PetCoordinator.getInstance(applicationContext)
    petStore = FloatingOverlayPrefs.ensureLoaded(applicationContext)
    globalStateBus = GlobalPetStateBus.getInstance(applicationContext)
    floatingRigRepo = FloatingRigRepository.getInstance(applicationContext)
    choreographer = runCatching { Choreographer.getInstance() }.getOrNull()

    val initialBundle = FloatingPackBundleLoader.loadBuiltInMochiBundle(applicationContext)
    currentLoadedBundle = initialBundle
    packStateMachine.setBundle(initialBundle)

    val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
    isScreenOn = pm?.isInteractive ?: true
    homePackagesCache = resolveHomePackages()
    refreshPacedFpsDecision(isPaused = !isScreenOn)

    createNotificationChannel()

    val screenFilter =
      IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_USER_PRESENT)
      }
    runCatching {
      ContextCompat.registerReceiver(
        this,
        screenReceiver,
        screenFilter,
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      screenReceiverRegistered = true
    }.onFailure { err ->
      AppLogcatManager.recordWarn("FloatingOverlaySvc", "Screen receiver reg failed: ${err.message}")
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (isServiceDestroyed || intent?.action == ACTION_STOP) {
      stopOverlayCleanly()
      return START_NOT_STICKY
    }

    if (!ensureForeground()) {
      stopOverlayCleanly()
      return START_NOT_STICKY
    }

    if (!Settings.canDrawOverlays(this) || !petStore.alwaysFloatEnabled.value) {
      stopOverlayCleanly()
      return START_NOT_STICKY
    }

    if (rootContainer == null) {
      attachOverlayWindow()
      observeReactiveState()
    }
    if (intent?.action == ACTION_SYNC_FLOATING_PET) {
      refreshFromGlobalSync(globalStateBus.state.value)
    }
    updateVisibilityAndLoops()
    return START_STICKY
  }

  override fun onTimeout(startId: Int, fgsType: Int) {
    lastQuotaBlockedAtMs = System.currentTimeMillis()
    AppLogcatManager.recordWarn(
      "FloatingOverlaySvc",
      "FGS onTimeout reached (fgsType=$fgsType); stopping overlay cleanly.",
    )
    stopOverlayCleanly()
  }

  override fun onDestroy() {
    isServiceDestroyed = true
    _isRunning.value = false
    if (screenReceiverRegistered) {
      runCatching { unregisterReceiver(screenReceiver) }
      screenReceiverRegistered = false
    }
    stopChoreographerLoop()
    bundleLoadJob?.cancel()
    bundleLoadJob = null
    homePollJob?.cancel()
    homePollJob = null
    detachOverlayWindow()
    if (isForegroundActive) {
      isForegroundActive = false
      runCatching {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
      }
    }
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun stopOverlayCleanly() {
    _isRunning.value = false
    refreshPacedFpsDecision(isPaused = true)
    stopChoreographerLoop()
    bundleLoadJob?.cancel()
    bundleLoadJob = null
    homePollJob?.cancel()
    homePollJob = null
    detachOverlayWindow()
    if (isForegroundActive) {
      isForegroundActive = false
      runCatching {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
      }
    }
    stopSelf()
  }

  private fun ensureForeground(): Boolean {
    val notification = buildNotification()
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceCompat.startForeground(
          this,
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
      isForegroundActive = true
      _isRunning.value = true
      true
    } catch (e: ForegroundServiceStartNotAllowedException) {
      lastQuotaBlockedAtMs = System.currentTimeMillis()
      EnvironmentMonitorService.handleForegroundStartFailure(
        context = applicationContext,
        err = e,
        source = "FloatingOverlay.startForeground",
        triggerImmediatePoll = false,
      )
      false
    } catch (e: SecurityException) {
      AppLogcatManager.recordWarn(
        "FloatingOverlaySvc",
        "Floating FGS blocked by SecurityException: ${e.message ?: "not allowed"}",
      )
      false
    } catch (e: IllegalStateException) {
      lastQuotaBlockedAtMs = System.currentTimeMillis()
      AppLogcatManager.recordWarn(
        "FloatingOverlaySvc",
        "Floating FGS blocked by IllegalStateException: ${e.message ?: "not allowed"}",
      )
      false
    } catch (t: Throwable) {
      AppLogcatManager.recordWarn(
        "FloatingOverlaySvc",
        "Floating FGS startForeground failed safely: ${t.message ?: t.javaClass.simpleName}",
      )
      false
    }
  }

  private fun createNotificationChannel() {
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        "Floating Character Overlay",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Keeps the transparent Living Pet floating character active on screen."
        setShowBadge(false)
      }
    getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
  }

  private fun buildNotification(): Notification {
    val openIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingOpen =
      PendingIntent.getActivity(
        this,
        12,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val modeLabel =
      if (petStore.homeOnlyMode.value) "Home Screen Only Mode"
      else "Always-Float Across Apps"

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_pet_status_notif)
      .setContentTitle("Living Pet Floating Character")
      .setContentText(modeLabel)
      .setContentIntent(pendingOpen)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .build()
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun attachOverlayWindow() {
    val sizePx = dpToPx(DEFAULT_SIZE_DP)
    val metrics = resources.displayMetrics
    val defaultX = ((metrics.widthPixels - sizePx) / 2).coerceAtLeast(0)
    val defaultY = (metrics.heightPixels * 0.42f).toInt().coerceAtLeast(0)
    val (savedX, savedY) = petStore.getSavedOverlayPosition(defaultX, defaultY)

    val lp =
      WindowManager.LayoutParams(
        sizePx,
        sizePx,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
          WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = savedX
        y = savedY
      }
    layoutParams = lp

    val container =
      FrameLayout(this).apply {
        setBackgroundColor(Color.TRANSPARENT)
        clipChildren = false
        clipToPadding = false
      }

    val imageView =
      ImageView(this).apply {
        setBackgroundColor(Color.TRANSPARENT)
        scaleType = ImageView.ScaleType.FIT_CENTER
      }
    container.addView(
      imageView,
      FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT,
      ),
    )

    val touchCatcher =
      View(this).apply {
        setBackgroundColor(Color.TRANSPARENT)
      }
    container.addView(
      touchCatcher,
      FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT,
      ),
    )

    installTouchController(container, touchCatcher, lp)

    rootContainer = container
    overlayImageView = imageView
    touchCatcherView = touchCatcher

    runCatching {
      windowManager.addView(container, lp)
    }.onFailure {
      stopOverlayCleanly()
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun installTouchController(
    container: FrameLayout,
    touchView: View,
    lp: WindowManager.LayoutParams,
  ) {
    val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
    var initialX = 0
    var initialY = 0
    var downRawX = 0f
    var downRawY = 0f
    var dragging = false

    val gestureDetector =
      GestureDetectorCompat(
        this,
        object : GestureDetector.SimpleOnGestureListener() {
          override fun onDown(e: MotionEvent): Boolean = true

          override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (!dragging) {
              triggerHapticTick(strong = false)
              touchView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
              val width = touchView.width.coerceAtLeast(1)
              val tapState =
                if (e.x < width * 0.5f) FloatingPackStateKey.TAP_LEFT
                else FloatingPackStateKey.TAP_RIGHT
              val out = packStateMachine.submitStateTrigger(tapState, persistent = false)
              renderPackFrame(out)
              WidgetSyncHelper.triggerGlobalReaction(applicationContext)
            }
            return true
          }

          override fun onDoubleTap(e: MotionEvent): Boolean {
            if (!dragging) {
              triggerHapticTick(strong = true)
              touchView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
              val out =
                packStateMachine.submitStateTrigger(
                  stateKey = FloatingPackStateKey.TICKLE,
                  persistent = false,
                )
              renderPackFrame(out)
              coordinator.onFeed()
            }
            return true
          }
        },
      )

    touchView.setOnTouchListener { _, event ->
      gestureDetector.onTouchEvent(event)
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          initialX = lp.x
          initialY = lp.y
          downRawX = event.rawX
          downRawY = event.rawY
          dragging = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = event.rawX - downRawX
          val dy = event.rawY - downRawY
          if (!dragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
            dragging = true
          }
          if (dragging) {
            lp.x = initialX + dx.toInt()
            lp.y = initialY + dy.toInt()
            runCatching { windowManager.updateViewLayout(container, lp) }
          }
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          if (dragging) {
            petStore.saveOverlayPosition(lp.x, lp.y)
          }
          dragging = false
          true
        }
        else -> false
      }
    }
  }

  private fun observeReactiveState() {
    serviceScope.launch {
      floatingRigRepo.activeRig.collectLatest { rig ->
        if (rig != null) {
          syncUnifiedFloatingRigRenderer(rig)
        }
      }
    }

    serviceScope.launch {
      floatingRigRepo.uiState.collectLatest { storeUi ->
        refreshPacedFpsDecision(isPaused = !isScreenOn || rootContainer?.visibility != View.VISIBLE)
        val rig = storeUi.rigs.firstOrNull { it.id == storeUi.activeRigId }
        if (rig != null && rig.id != currentRigIdRendered) {
          syncUnifiedFloatingRigRenderer(rig)
        }
      }
    }

    serviceScope.launch {
      globalStateBus.state.collectLatest { syncState ->
        refreshFromGlobalSync(syncState)
      }
    }

    serviceScope.launch {
      coordinator.petState.collectLatest { state ->
        val syncState = globalStateBus.state.value
        val now = System.currentTimeMillis()
        refreshPackTelemetry(
          state.copy(
            currentAction = syncState.effectivePetAction(now),
            statusLine = syncState.effectiveStatusLine(now),
          ),
        )
      }
    }

    serviceScope.launch {
      petStore.homeOnlyMode.collectLatest {
        updateForegroundNotificationText()
        updateVisibilityAndLoops()
      }
    }

    serviceScope.launch {
      petStore.alwaysFloatEnabled.collectLatest { enabled ->
        if (!enabled) {
          stopOverlayCleanly()
        }
      }
    }

    serviceScope.launch {
      petStore.quietHoursEnabled.collectLatest {
        refreshFromGlobalSync(globalStateBus.state.value)
      }
    }

    serviceScope.launch {
      globalStateBus.isInAppOverlaySuppressed.collectLatest { suppressed ->
        updateVisibilityAndLoops()
        refreshFromGlobalSync(globalStateBus.state.value)
        if (suppressed) {
          refreshPacedFpsDecision(isPaused = true)
        }
      }
    }
  }

  private fun refreshPacedFpsDecision(isPaused: Boolean) {
    val syncSnap = globalStateBus.state.value
    val userCap = floatingRigRepo.uiState.value.userFpsCap
    val decision =
      DisplayRefreshPacer.computeTargetFps(
        context = applicationContext,
        userCap = userCap,
        tempC = syncSnap.tempC,
        batteryPct = if (syncSnap.batteryPct > 0) syncSnap.batteryPct else coordinator.petState.value.energyPct,
        isCharging = syncSnap.isCharging,
        isScreenOn = isScreenOn,
        isPaused = isPaused,
      )
    _currentPacedFps.value = decision
  }

  private fun refreshFromGlobalSync(syncState: GlobalPetSyncState) {
    val now = System.currentTimeMillis()
    val effectiveState =
      coordinator.petState.value.copy(
        currentAction = syncState.effectivePetAction(now),
        statusLine = syncState.effectiveStatusLine(now),
      )
    val pausedNow = !isScreenOn || rootContainer?.visibility != View.VISIBLE
    refreshPacedFpsDecision(isPaused = pausedNow)
    refreshPackTelemetry(effectiveState, now)
  }

  private fun refreshPackTelemetry(
    state: PetStateVector,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    rootContainer?.alpha = if (petStore.isQuietHoursActiveNow()) 0.58f else 1f
    val syncSnap = globalStateBus.state.value
    val pausedNow = !isScreenOn || rootContainer?.visibility != View.VISIBLE
    val out =
      packStateMachine.updateFromTelemetry(
        batteryPct = if (syncSnap.batteryPct > 0) syncSnap.batteryPct else state.energyPct,
        isCharging = syncSnap.isCharging,
        tempC = syncSnap.tempC,
        petAction = state.currentAction,
        isPaused = pausedNow,
        isScreenOn = isScreenOn,
        nowMs = nowMs,
      )
    if (!pausedNow) {
      renderPackFrame(out)
    }
  }

  private fun updateForegroundNotificationText() {
    runCatching {
      getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }
  }

  private fun syncUnifiedFloatingRigRenderer(rig: FloatingRigEntry) {
    if (currentRigIdRendered == rig.id && currentLoadedBundle != null) {
      return
    }
    currentRigIdRendered = rig.id
    bundleLoadJob?.cancel()
    bundleLoadJob =
      serviceScope.launch {
        val loaded = withContext(Dispatchers.IO) { FloatingPackBundleLoader.loadForRig(applicationContext, rig) }
        if (isServiceDestroyed) return@launch
        loaded
          .onSuccess { bundle ->
            currentLoadedBundle = bundle
            packStateMachine.setBundle(bundle)
            refreshFromGlobalSync(globalStateBus.state.value)
          }
          .onFailure { err ->
            floatingRigRepo.reportRenderFailureAndFallback(
              rig.id,
              err.message ?: "Unable to load character pack bundle",
            )
            val fallbackBundle = FloatingPackBundleLoader.loadBuiltInMochiBundle(applicationContext)
            currentLoadedBundle = fallbackBundle
            currentRigIdRendered = FloatingRigRepository.STARTER_MOCHI_CAT_ID
            packStateMachine.setBundle(fallbackBundle)
            refreshFromGlobalSync(globalStateBus.state.value)
          }
      }
  }

  private fun renderPackFrame(output: PackStateMachineOutput) {
    val imageView = overlayImageView ?: return
    val bundle = currentLoadedBundle ?: FloatingPackBundleLoader.loadBuiltInMochiBundle(applicationContext)
    val nextBmp: Bitmap =
      when (bundle.format) {
        FloatingRigFormat.WALKING_CAT ->
          MochiStrideBitmapRenderer.renderFrameBitmap(
            stateOutput = output,
            sizePx = 256,
            showSpeechBubble = true,
          )

        FloatingRigFormat.PNG_PACK ->
          PngFramePackRenderer.renderFrameBitmap(
            bundle = bundle,
            stateOutput = output,
            sizePx = 256,
            showSpeechBubble = true,
          )

        FloatingRigFormat.SVG_PACK -> {
          val toDoc = bundle.svgFor(output.targetState)
          if (toDoc != null) {
            val fromDoc = bundle.svgFor(output.settledState)
            SvgStateCanvasRenderer.renderStateBitmap(
              fromDoc = fromDoc,
              toDoc = toDoc,
              blendAlpha = output.blendAlpha,
              statusLine = output.statusLine,
              accentHex = output.accentHex,
              bobOffsetViewBoxPx = output.bobPx,
              tiltDeg = output.tiltDegrees,
              squashX = output.squashX,
              squashY = output.squashY,
              sizePx = 256,
              showSpeechBubble = true,
            )
          } else {
            val doc = BramblePackLoader.loadDocument(applicationContext)
            val bKey = BrambleStateKey.fromWireKey(output.targetState.wireKey) ?: BrambleStateKey.IDLE
            BrambleBitmapRenderer.renderFrameBitmap(
              stateKey = bKey,
              stateEntry = BramblePackLoader.stateEntryFor(doc, bKey),
              phaseRadians = output.phaseRadians,
              sizePx = 256,
              showSpeechBubble = true,
            )
          }
        }
      }

    val prevBmp = activeOverlayBitmap
    activeOverlayBitmap = nextBmp
    imageView.setImageBitmap(nextBmp)
    if (prevBmp != null && prevBmp !== nextBmp && !prevBmp.isRecycled) {
      prevBmp.recycle()
    }
  }

  private fun startChoreographerLoop() {
    if (choreographerActive || isServiceDestroyed || !isScreenOn) return
    val ch = choreographer ?: return
    choreographerActive = true
    lastVsyncNs = 0L
    ch.removeFrameCallback(vsyncCallback)
    ch.postFrameCallback(vsyncCallback)
  }

  private fun stopChoreographerLoop() {
    choreographerActive = false
    choreographer?.removeFrameCallback(vsyncCallback)
  }

  private fun onScreenStateChanged(screenOn: Boolean) {
    if (!screenOn) {
      stopChoreographerLoop()
    }
    refreshFromGlobalSync(globalStateBus.state.value)
    updateVisibilityAndLoops()
  }

  private fun updateVisibilityAndLoops() {
    val container = rootContainer ?: return
    val isSuppressed = globalStateBus.isInAppOverlaySuppressed.value

    if (!isScreenOn || isSuppressed) {
      container.visibility = View.GONE
      stopChoreographerLoop()
      homePollJob?.cancel()
      refreshPacedFpsDecision(isPaused = true)
      return
    }

    if (petStore.homeOnlyMode.value) {
      startHomeOnlyPollingLoop()
    } else {
      homePollJob?.cancel()
      container.visibility = View.VISIBLE
    }

    val isVisible = container.visibility == View.VISIBLE
    refreshPacedFpsDecision(isPaused = !isVisible)
    if (isVisible) {
      renderPackFrame(packStateMachine.output.value)
      startChoreographerLoop()
    }
  }

  private fun startHomeOnlyPollingLoop() {
    if (homePollJob?.isActive == true) return
    homePollJob =
      serviceScope.launch {
        while (isActive && isScreenOn && petStore.homeOnlyMode.value && !globalStateBus.isInAppOverlaySuppressed.value) {
          val activePkg = withContext(Dispatchers.IO) { queryForegroundPackage() }
          if (!activePkg.isNullOrBlank()) {
            lastKnownForegroundPkg = activePkg
          }
          if (homePackagesCache.isEmpty()) {
            homePackagesCache = resolveHomePackages()
          }
          val isOnHome =
            lastKnownForegroundPkg != null && lastKnownForegroundPkg in homePackagesCache
          val desiredVisibility =
            if (isScreenOn && isOnHome && !globalStateBus.isInAppOverlaySuppressed.value) View.VISIBLE
            else View.GONE
          val container = rootContainer
          if (container != null && container.visibility != desiredVisibility) {
            container.visibility = desiredVisibility
            if (desiredVisibility == View.VISIBLE) {
              refreshPacedFpsDecision(isPaused = false)
              renderPackFrame(packStateMachine.output.value)
              startChoreographerLoop()
            } else {
              stopChoreographerLoop()
              refreshPacedFpsDecision(isPaused = true)
            }
          }
          delay(HOME_POLL_INTERVAL_MS)
        }
      }
  }

  private fun queryForegroundPackage(): String? {
    runCatching {
      val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
      if (usm != null) {
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 12_000L, now)
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTime = 0L
        while (events != null && events.hasNextEvent()) {
          events.getNextEvent(event)
          val isResumed = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
          if (isResumed && event.timeStamp >= latestTime && !event.packageName.isNullOrBlank()) {
            latestTime = event.timeStamp
            latestPkg = event.packageName
          }
        }
        if (!latestPkg.isNullOrBlank()) {
          return latestPkg
        }
      }
    }

    return queryForegroundPackageViaRoot()
  }

  private fun queryForegroundPackageViaRoot(): String? {
    var process: Process? = null
    return try {
      process =
        ProcessBuilder(
          "su",
          "-c",
          "dumpsys activity activities | grep mResumedActivity",
        )
          .redirectErrorStream(true)
          .start()
      val finished = process.waitFor(1_500L, TimeUnit.MILLISECONDS)
      if (!finished) {
        process.destroyForcibly()
        return null
      }
      val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
      RESUMED_PKG_REGEX.findAll(output).lastOrNull()?.groupValues?.getOrNull(1)
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { process?.destroy() }
    }
  }

  private fun resolveHomePackages(): Set<String> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val pkgs = mutableSetOf<String>()
    runCatching {
      val resolved = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
      resolved?.activityInfo?.packageName?.let { pkgs.add(it) }
      val matches = packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
      for (info in matches) {
        info.activityInfo?.packageName?.let { pkgs.add(it) }
      }
    }
    pkgs.remove(packageName)
    return pkgs
  }

  private fun detachOverlayWindow() {
    stopChoreographerLoop()
    val container = rootContainer ?: return
    val imageView = overlayImageView
    val touchView = touchCatcherView
    rootContainer = null
    overlayImageView = null
    touchCatcherView = null
    runCatching { touchView?.setOnTouchListener(null) }
    runCatching { imageView?.setImageDrawable(null) }
    runCatching { container.removeAllViews() }
    if (container.isAttachedToWindow || container.windowToken != null) {
      runCatching { windowManager.removeViewImmediate(container) }
    }
    val prevBmp = activeOverlayBitmap
    activeOverlayBitmap = null
    if (prevBmp != null && !prevBmp.isRecycled) {
      prevBmp.recycle()
    }
  }

  private fun triggerHapticTick(strong: Boolean) {
    runCatching {
      if (!petStore.hapticFeedbackEnabled.value) return
      val effect =
        if (strong) VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        else VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vm.defaultVibrator.vibrate(effect)
      } else {
        @Suppress("DEPRECATION")
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        vib.vibrate(effect)
      }
    }
  }

  private fun dpToPx(dp: Int): Int {
    return TypedValue.applyDimension(
      TypedValue.COMPLEX_UNIT_DIP,
      dp.toFloat(),
      resources.displayMetrics,
    ).toInt()
  }

  companion object {
    const val DEFAULT_SIZE_DP = 260
    private const val CHANNEL_ID = "living_pet_floating_character"
    private const val NOTIFICATION_ID = 1102
    private const val HOME_POLL_INTERVAL_MS = 400L

    const val ACTION_START = "com.manas.livingpet.ACTION_START_FLOATING"
    const val ACTION_STOP = "com.manas.livingpet.ACTION_STOP_FLOATING"
    const val ACTION_SYNC_FLOATING_PET = "com.manas.livingpet.ACTION_SYNC_FLOATING_PET"

    private val RESUMED_PKG_REGEX =
      Regex("""\b([a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+)/""")

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _currentPacedFps =
      MutableStateFlow(
        PacedFpsDecision(
          displayMaxHz = 120,
          userCap = FloatingFpsCap.AUTO_120,
          targetFps = 120,
          frameIntervalNs = 1_000_000_000L / 120L,
          isPaused = true,
          throttleReason = "Standby",
          badgeLabel = "PAUSED · 0 FPS",
        ),
      )
    val currentPacedFps: StateFlow<PacedFpsDecision> = _currentPacedFps.asStateFlow()

    @Volatile private var lastQuotaBlockedAtMs: Long = 0L

    fun hasOverlayPermission(context: Context): Boolean {
      return runCatching { Settings.canDrawOverlays(context.applicationContext) }.getOrDefault(false)
    }

    internal fun isUserUnlocked(context: Context): Boolean {
      return runCatching {
        val um = context.applicationContext.getSystemService(Context.USER_SERVICE) as? UserManager
        um?.isUserUnlocked ?: true
      }.getOrDefault(true)
    }

    fun startIfPermitted(context: Context) {
      val app = context.applicationContext
      if (!isUserUnlocked(app)) return
      if (!hasOverlayPermission(app)) return
      val now = System.currentTimeMillis()
      if ((now - lastQuotaBlockedAtMs) < EnvironmentMonitorService.QUOTA_RETRY_COOLDOWN_MS ||
        EnvironmentMonitorService.isQuotaCooldownActive(now)
      ) {
        return
      }
      val intent = Intent(app, FloatingCharacterService::class.java).apply { action = ACTION_START }
      try {
        app.startForegroundService(intent)
      } catch (e: ForegroundServiceStartNotAllowedException) {
        lastQuotaBlockedAtMs = now
        EnvironmentMonitorService.handleForegroundStartFailure(
          context = app,
          err = e,
          source = "FloatingOverlay.startForegroundService",
          triggerImmediatePoll = false,
        )
      } catch (e: SecurityException) {
        AppLogcatManager.recordWarn(
          "FloatingOverlaySvc",
          "Floating overlay startForegroundService SecurityException: ${e.message ?: "denied"}",
        )
      } catch (e: IllegalStateException) {
        lastQuotaBlockedAtMs = now
        AppLogcatManager.recordWarn(
          "FloatingOverlaySvc",
          "Floating overlay startForegroundService IllegalStateException: ${e.message ?: "quota/background"}",
        )
      } catch (t: Throwable) {
        AppLogcatManager.recordWarn(
          "FloatingOverlaySvc",
          "Floating overlay start skipped safely: ${t.message ?: t.javaClass.simpleName}",
        )
      }
    }

    fun startIfEnabledOnBoot(context: Context) {
      val app = context.applicationContext
      if (!isUserUnlocked(app)) return
      val enabled = runCatching { FloatingOverlayPrefs.shouldAutoStartOnBoot(app) }.getOrDefault(false)
      if (!enabled) return
      if (!hasOverlayPermission(app)) return
      startIfPermitted(app)
    }

    fun stop(context: Context) {
      val app = context.applicationContext
      if (_isRunning.value) {
        val intent = Intent(app, FloatingCharacterService::class.java).apply { action = ACTION_STOP }
        runCatching { app.startService(intent) }
          .onFailure {
            runCatching { app.stopService(Intent(app, FloatingCharacterService::class.java)) }
          }
      }
      _isRunning.value = false
    }
  }
}
