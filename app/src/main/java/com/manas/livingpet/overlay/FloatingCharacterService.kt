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
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.net.Uri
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
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.view.GestureDetectorCompat
import androidx.webkit.WebViewAssetLoader
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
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
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.core.GlobalPetStateBus
import com.manas.livingpet.core.GlobalPetSyncState
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.floating.DisplayRefreshPacer
import com.manas.livingpet.floating.EmotionBlender
import com.manas.livingpet.floating.EmotionTriggerSource
import com.manas.livingpet.floating.FloatingEmotionType
import com.manas.livingpet.floating.FloatingFpsCap
import com.manas.livingpet.floating.FloatingGl3dSurfaceView
import com.manas.livingpet.floating.FloatingRigEntry
import com.manas.livingpet.floating.FloatingRigFormat
import com.manas.livingpet.floating.FloatingRigRepository
import com.manas.livingpet.floating.PacedFpsDecision
import com.manas.livingpet.sensors.EnvironmentMonitorService
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.store.StoredPet
import com.manas.livingpet.ui.MainActivity
import com.manas.livingpet.widget.WidgetPetRenderer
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
 * Independent Persistent Foreground Overlay Service rendering the living character
 * directly on a transparent `260dp x 260dp` WindowManager surface with zero backdrop/box.
 */
class FloatingCharacterService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private lateinit var windowManager: WindowManager
  private lateinit var coordinator: PetCoordinator
  private lateinit var petStore: PetStoreManager
  private lateinit var globalStateBus: GlobalPetStateBus
  private lateinit var floatingRigRepo: FloatingRigRepository
  private val emotionBlender = EmotionBlender()

  private var rootContainer: FrameLayout? = null
  private var fallbackImageView: ImageView? = null
  private var overlayGl3dView: FloatingGl3dSurfaceView? = null
  private var overlayWebView: WebView? = null
  private var overlayRiveBridge: OverlayRiveBridge? = null
  private var touchCatcherView: View? = null
  private var layoutParams: WindowManager.LayoutParams? = null

  private var screenReceiverRegistered: Boolean = false
  private var isForegroundActive: Boolean = false
  @Volatile private var isServiceDestroyed: Boolean = false

  private var currentPetIdRendered: String? = null
  private var currentRigIdRendered: String? = null
  private var currentRivError: Boolean = false
  private var currentGl3dError: Boolean = false
  private var isScreenOn: Boolean = true
  private var lastKnownForegroundPkg: String? = null
  private var homePackagesCache: Set<String> = emptySet()

  private var choreographer: Choreographer? = null
  private var choreographerActive: Boolean = false
  private var lastVsyncNs: Long = 0L
  private var lastPacedEvalMs: Long = 0L
  private var lastBitmapStepMs: Long = 0L
  private var glYawDeg: Float = 18f
  private var meshLoadJob: Job? = null
  private var frameAnimJob: Job? = null
  private var homePollJob: Job? = null
  private var cachedBitmaps: List<Bitmap> = emptyList()
  private var animFrameIdx: Int = 0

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
          val blend = emotionBlender.step(dtMs, nowMs)
          glYawDeg = (glYawDeg + blend.visual.spinSpeedDegPerSec * (dtMs / 1000f)) % 360f

          val glView = overlayGl3dView
          if (glView != null && !currentGl3dError) {
            val dimAlpha = if (petStore.isQuietHoursActiveNow()) 0.58f else 1f
            glView.updateBlend(blend = blend, rotationAngleDeg = glYawDeg, dimAlpha = dimAlpha)
          } else if (overlayWebView == null || currentRivError) {
            if (nowMs - lastBitmapStepMs >= FRAME_INTERVAL_MS) {
              lastBitmapStepMs = nowMs
              val frames = cachedBitmaps
              if (frames.isNotEmpty()) {
                animFrameIdx = (animFrameIdx + 1) % frames.size
                fallbackImageView?.setImageBitmap(frames[animFrameIdx])
              }
            }
          }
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
    meshLoadJob?.cancel()
    meshLoadJob = null
    frameAnimJob?.cancel()
    frameAnimJob = null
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
    meshLoadJob?.cancel()
    meshLoadJob = null
    frameAnimJob?.cancel()
    frameAnimJob = null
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

  @SuppressLint("ClickableViewAccessibility", "SetJavaScriptEnabled")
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
    fallbackImageView = imageView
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
              emotionBlender.submitTrigger(FloatingEmotionType.PAT, EmotionTriggerSource.GESTURE)
              WidgetSyncHelper.triggerGlobalReaction(applicationContext)
            }
            return true
          }

          override fun onDoubleTap(e: MotionEvent): Boolean {
            if (!dragging) {
              triggerHapticTick(strong = true)
              touchView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
              emotionBlender.submitTrigger(FloatingEmotionType.CHARGING, EmotionTriggerSource.GESTURE)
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
      petStore.floatedActivePet.collectLatest { pet ->
        // Fallback compatibility if active Floating Store rig is unset
        if (floatingRigRepo.activeRig.value == null) {
          syncActivePetRenderer(pet)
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
        refreshRenderedState(
          state.copy(
            currentAction = syncState.effectivePetAction(now),
            statusLine = syncState.effectiveStatusLine(now),
          ),
          syncState.effectiveReactionEffect(now),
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
    emotionBlender.updateFromTelemetry(
      batteryPct = if (syncState.batteryPct > 0) syncState.batteryPct else effectiveState.energyPct,
      isCharging = syncState.isCharging,
      tempC = syncState.tempC,
      petAction = effectiveState.currentAction,
      isPaused = pausedNow,
      nowMs = now,
    )
    refreshPacedFpsDecision(isPaused = pausedNow)
    refreshRenderedState(effectiveState, syncState.effectiveReactionEffect(now))
  }

  private fun updateForegroundNotificationText() {
    runCatching {
      getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }
  }

  private fun syncUnifiedFloatingRigRenderer(rig: FloatingRigEntry) {
    if (currentRigIdRendered == rig.id && !currentRivError && !currentGl3dError) {
      return
    }
    currentRigIdRendered = rig.id
    currentPetIdRendered = rig.id
    currentRivError = false
    currentGl3dError = false
    meshLoadJob?.cancel()

    if (rig.format == FloatingRigFormat.GLB_3D || rig.format == FloatingRigFormat.GLTF_BUNDLE) {
      removeOverlayWebView()
      val validEntry = com.manas.livingpet.security.SecuritySanitizer.validateNonEmptyPath(rig.entryFilePath)
      if (validEntry == null) {
        currentGl3dError = true
        floatingRigRepo.reportRenderFailureAndFallback(rig.id, "Empty or invalid 3D rig entry path")
        fallbackImageView?.visibility = View.VISIBLE
        rebuildBitmaps(coordinator.petState.value, coordinator.activeReaction.value)
        return
      }
      mountOverlayGl3dRig(rig)
    } else {
      removeOverlayGl3dView()
      val entryPath = com.manas.livingpet.security.SecuritySanitizer.validateNonEmptyPath(rig.entryFilePath)
      val rigDirPath = com.manas.livingpet.security.SecuritySanitizer.validateNonEmptyPath(rig.rigDirPath)
      if (!rig.isBuiltIn) {
        val customDir = rigDirPath?.let { File(it) }
        val customFile = entryPath?.let { File(it) }
        val pathValid =
          customDir != null &&
            customFile != null &&
            com.manas.livingpet.security.SecuritySanitizer.isFileInsideDirectory(customDir, customFile) &&
            customFile.exists() &&
            customFile.isFile
        if (!pathValid) {
          currentRivError = true
          floatingRigRepo.reportRenderFailureAndFallback(rig.id, "Malformed or missing custom .riv rig path")
          fallbackImageView?.visibility = View.VISIBLE
          rebuildBitmaps(coordinator.petState.value, coordinator.activeReaction.value)
          return
        }
        mountOverlayWebView(
          pet =
            StoredPet(
              id = rig.id,
              name = rig.name,
              filePath = customFile.absolutePath,
            ),
          customRivDir = customDir,
          onCustomFailure = { reason ->
            floatingRigRepo.reportRenderFailureAndFallback(rig.id, reason)
          },
        )
      } else {
        removeOverlayWebView()
        fallbackImageView?.visibility = View.VISIBLE
        rebuildBitmaps(coordinator.petState.value, coordinator.activeReaction.value)
      }
    }
  }

  private fun mountOverlayGl3dRig(rig: FloatingRigEntry) {
    removeOverlayGl3dView()
    val container = rootContainer ?: return
    meshLoadJob =
      serviceScope.launch {
        val meshRes = withContext(Dispatchers.IO) { floatingRigRepo.loadOrParse3dMesh(rig) }
        if (isServiceDestroyed) return@launch
        meshRes
          .onSuccess { mesh ->
            val glView =
              FloatingGl3dSurfaceView(
                context = this@FloatingCharacterService,
                zOrderOnTopForOverlay = true,
                onRenderError = { reason ->
                  if (!isServiceDestroyed) {
                    serviceScope.launch {
                      if (isServiceDestroyed) return@launch
                      currentGl3dError = true
                      removeOverlayGl3dView()
                      floatingRigRepo.reportRenderFailureAndFallback(rig.id, reason)
                      fallbackImageView?.visibility = View.VISIBLE
                      rebuildBitmaps(coordinator.petState.value, coordinator.activeReaction.value)
                    }
                  }
                },
              ).apply {
                setMesh(mesh)
                updateBlend(
                  blend = emotionBlender.output.value,
                  rotationAngleDeg = glYawDeg,
                  dimAlpha = if (petStore.isQuietHoursActiveNow()) 0.58f else 1f,
                )
              }
            fallbackImageView?.visibility = View.GONE
            val touchIdx = touchCatcherView?.let { container.indexOfChild(it) } ?: -1
            val insertIdx = if (touchIdx >= 0) touchIdx else container.childCount
            container.addView(
              glView,
              insertIdx,
              FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
              ),
            )
            overlayGl3dView = glView
            if (!isScreenOn || globalStateBus.isInAppOverlaySuppressed.value || container.visibility != View.VISIBLE) {
              glView.onPause()
            } else {
              glView.onResume()
            }
          }
          .onFailure { err ->
            currentGl3dError = true
            floatingRigRepo.reportRenderFailureAndFallback(
              rig.id,
              err.message ?: "Unable to parse 3D rig mesh",
            )
            fallbackImageView?.visibility = View.VISIBLE
            rebuildBitmaps(coordinator.petState.value, coordinator.activeReaction.value)
          }
      }
  }

  private fun removeOverlayGl3dView() {
    val gv = overlayGl3dView ?: return
    overlayGl3dView = null
    runCatching {
      gv.releaseResources()
      (gv.parent as? ViewGroup)?.removeView(gv)
    }
  }

  private fun syncActivePetRenderer(pet: StoredPet) {
    if (currentPetIdRendered == pet.id && (pet.isRivPet && overlayWebView != null && !currentRivError)) {
      return
    }
    currentPetIdRendered = pet.id
    currentRivError = false
    removeOverlayGl3dView()

    val wantWebRive = pet.isRivPet
    if (wantWebRive) {
      mountOverlayWebView(pet)
    } else {
      removeOverlayWebView()
      fallbackImageView?.visibility = View.VISIBLE
      rebuildBitmaps(coordinator.petState.value, coordinator.activeReaction.value)
    }
  }

  @SuppressLint("SetJavaScriptEnabled")
  private fun mountOverlayWebView(
    pet: StoredPet,
    customRivDir: File? = null,
    onCustomFailure: ((String) -> Unit)? = null,
  ) {
    removeOverlayWebView()
    val container = rootContainer ?: return
    val storeDir = customRivDir ?: petStore.petStoreDir
    val storeDirPrefix = com.manas.livingpet.security.SecuritySanitizer.canonicalDirectoryPrefix(storeDir)
    val rivFileName =
      com.manas.livingpet.security.SecuritySanitizer.validateNonEmptyPath(pet.filePath)
        ?.let { File(it).name }
        ?.let { com.manas.livingpet.security.SecuritySanitizer.sanitizeFileName(it, "") }
        ?.takeIf { it.isNotBlank() }
        ?: "${pet.id}.riv".takeIf { com.manas.livingpet.security.SecuritySanitizer.isSafeIdentifier(pet.id) }

    if (storeDirPrefix.isNullOrBlank() || rivFileName.isNullOrBlank()) {
      currentRivError = true
      onCustomFailure?.invoke("Invalid or empty .riv rig path")
      fallbackImageView?.visibility = View.VISIBLE
      rebuildBitmaps(coordinator.petState.value, coordinator.activeReaction.value)
      return
    }

    val petStorePathPrefix =
      com.manas.livingpet.security.SecuritySanitizer.normalizeWebAssetPathPrefix("/pet_store/") ?: "/pet_store/"
    val stagePathPrefix =
      com.manas.livingpet.security.SecuritySanitizer.normalizeWebAssetPathPrefix("/stage/") ?: "/stage/"

    runCatching {
      val assetLoader =
        WebViewAssetLoader.Builder()
          .setDomain(OVERLAY_ASSET_DOMAIN)
          .addPathHandler(
            petStorePathPrefix,
            WebViewAssetLoader.PathHandler { path ->
              val safeName =
                com.manas.livingpet.security.SecuritySanitizer.validateNonEmptyPath(path)
                  ?.let { File(it).name }
                  ?: return@PathHandler null
              val file = File(storeDir, safeName)
              if (file.exists() &&
                file.isFile &&
                com.manas.livingpet.security.SecuritySanitizer.isFileInsideDirectory(storeDir, file)
              ) {
                runCatching {
                  WebResourceResponse("application/octet-stream", null, FileInputStream(file))
                }.getOrNull()
              } else {
                null
              }
            },
          )
          .addPathHandler(
            stagePathPrefix,
            WebViewAssetLoader.PathHandler { path ->
              if (path == "overlay_stage.html" || path.isEmpty()) {
                WebResourceResponse(
                  "text/html",
                  "UTF-8",
                  ByteArrayInputStream(OVERLAY_RIVE_HTML.toByteArray(Charsets.UTF_8)),
                )
              } else {
                null
              }
            },
          )
          .build()

      val webView =
        WebView(this).apply {
          setBackgroundColor(Color.TRANSPARENT)
          isVerticalScrollBarEnabled = false
          isHorizontalScrollBarEnabled = false
          overScrollMode = WebView.OVER_SCROLL_NEVER
          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          settings.allowFileAccess = false
          settings.allowContentAccess = false
          settings.cacheMode = WebSettings.LOAD_DEFAULT
          settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

          val bridge =
            OverlayRiveBridge(
              onError = {
                if (!isServiceDestroyed) {
                  serviceScope.launch {
                    if (isServiceDestroyed) return@launch
                    currentRivError = true
                    removeOverlayWebView()
                    onCustomFailure?.invoke("Custom .riv failed to parse or load")
                    fallbackImageView?.visibility = View.VISIBLE
                    rebuildBitmaps(coordinator.petState.value, coordinator.activeReaction.value)
                  }
                }
              },
            )
          overlayRiveBridge = bridge
          addJavascriptInterface(bridge, "OverlayRiveBridge")

          webViewClient =
            object : WebViewClient() {
              override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
              ): WebResourceResponse? {
                if (isServiceDestroyed) return null
                val url = request?.url ?: return null
                if (!url.scheme.equals("https", ignoreCase = true) ||
                  !url.host.equals(OVERLAY_ASSET_DOMAIN, ignoreCase = true)
                ) {
                  return null
                }
                return runCatching { assetLoader.shouldInterceptRequest(url) }.getOrNull()
              }
            }
        }

      // Place WebView above fallbackImageView, below touchCatcherView
      fallbackImageView?.visibility = View.GONE
      val touchIdx = touchCatcherView?.let { container.indexOfChild(it) } ?: -1
      val insertIdx = if (touchIdx >= 0) touchIdx else container.childCount
      container.addView(
        webView,
        insertIdx,
        FrameLayout.LayoutParams(
          FrameLayout.LayoutParams.MATCH_PARENT,
          FrameLayout.LayoutParams.MATCH_PARENT,
        ),
      )
      overlayWebView = webView

      val url =
        Uri.Builder()
          .scheme("https")
          .authority(OVERLAY_ASSET_DOMAIN)
          .path("${stagePathPrefix}overlay_stage.html")
          .appendQueryParameter("file", rivFileName)
          .build()
          .toString()
      webView.loadUrl(url)
    }.onFailure { err ->
      currentRivError = true
      removeOverlayWebView()
      AppLogcatManager.recordWarn("FloatingRigEngine", "WebView overlay fallback triggered", err)
      onCustomFailure?.invoke(err.message ?: "Unable to mount .riv WebView overlay")
      fallbackImageView?.visibility = View.VISIBLE
      rebuildBitmaps(coordinator.petState.value, coordinator.activeReaction.value)
    }
  }

  private fun removeOverlayWebView() {
    overlayRiveBridge?.markDisposed()
    overlayRiveBridge = null
    val wv = overlayWebView ?: return
    overlayWebView = null
    runCatching {
      wv.evaluateJavascript("window.destroyRive && window.destroyRive();", null)
      wv.onPause()
      wv.stopLoading()
      wv.removeJavascriptInterface("OverlayRiveBridge")
      wv.webViewClient = WebViewClient()
      wv.webChromeClient = null
      wv.loadUrl("about:blank")
      (wv.parent as? ViewGroup)?.removeView(wv)
      wv.clearHistory()
      wv.removeAllViews()
      wv.destroy()
    }
  }

  private fun refreshRenderedState(state: PetStateVector, reaction: PetReactionEffect) {
    rootContainer?.alpha = if (petStore.isQuietHoursActiveNow()) 0.58f else 1f
    val wv = overlayWebView
    val overlayVisible = rootContainer?.visibility == View.VISIBLE
    if (wv != null && !currentRivError && isScreenOn && overlayVisible && !globalStateBus.isInAppOverlaySuppressed.value) {
      val isHappy = state.currentAction == PetAction.HAPPY || reaction == PetReactionEffect.HEAD_PAT
      val isSleep = state.currentAction == PetAction.SLEEP
      val isTap = reaction == PetReactionEffect.HEAD_PAT
      val isPoke = reaction == PetReactionEffect.BODY_POKE
      val isEat = reaction == PetReactionEffect.FEED || state.currentAction == PetAction.EAT
      val js =
        "window.updatePetState && window.updatePetState(" +
          "${state.energy * 100f}, ${state.heatStress * 100f}, ${state.currentAction.ordinal}, " +
          "$isHappy, $isSleep, $isTap, $isPoke, $isEat);"
      wv.evaluateJavascript(js, null)
    } else {
      rebuildBitmaps(state, reaction)
    }
  }

  private fun rebuildBitmaps(state: PetStateVector, reaction: PetReactionEffect) {
    val floatedPet = petStore.floatedActivePet.value
    val cachedCustom =
      if (floatedPet.isRivPet) {
        runCatching { petStore.loadFloatedFallbackFrames(floatedPet.id) }.getOrNull()
      } else {
        null
      }
    val syncSnap = globalStateBus.state.value
    val batPct = if (syncSnap.batteryPct > 0) syncSnap.batteryPct else state.energyPct
    val tempC = syncSnap.tempC
    val isHdShowcase =
      floatedPet.neonSpec?.archetype in
        setOf(
          com.manas.livingpet.core.NeonArchetype.IRON_MAN_FULL_BODY.name,
          com.manas.livingpet.core.NeonArchetype.STARK_HOLOGRAM_3D.name,
          com.manas.livingpet.core.NeonArchetype.CUSTOM_PHOTO_SUIT.name,
        )
    val renderSizePx = if (isHdShowcase) 256 else WidgetPetRenderer.FRAME_SIZE_PX
    val nextFrames =
      cachedCustom ?: if (floatedPet.neonSpec != null) {
        com.manas.livingpet.brain.AiNeonPetGenerator.renderNeonSpecFrames(
          spec = floatedPet.neonSpec,
          state = state,
          reaction = reaction,
          frameCount = com.manas.livingpet.core.WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
          sizePx = renderSizePx,
          transparentBackdrop = true,
          transparentFullBleed = isHdShowcase,
          batPct = batPct,
          tempC = tempC,
        )
      } else {
        (0 until com.manas.livingpet.core.WidgetFrameLimits.BUILT_IN_FRAME_COUNT).map { idx ->
          WidgetPetRenderer.renderSingleFrame(
            state = state,
            reaction = reaction,
            frameIndex = idx,
            sizePx = renderSizePx,
            transparentBackdrop = true,
            petId = floatedPet.id,
          )
        }
      }
    val old = cachedBitmaps
    cachedBitmaps = nextFrames
    animFrameIdx = 0
    if (nextFrames.isNotEmpty()) {
      fallbackImageView?.setImageBitmap(nextFrames[0])
    } else {
      fallbackImageView?.setImageDrawable(null)
    }
    old.forEach { if (it !in nextFrames && !it.isRecycled) it.recycle() }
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
    if (screenOn && !globalStateBus.isInAppOverlaySuppressed.value) {
      overlayWebView?.onResume()
      overlayWebView?.evaluateJavascript("window.resumeRive && window.resumeRive();", null)
      overlayGl3dView?.onResume()
    } else {
      overlayWebView?.evaluateJavascript("window.pauseRive && window.pauseRive();", null)
      overlayWebView?.onPause()
      overlayGl3dView?.onPause()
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
      frameAnimJob?.cancel()
      homePollJob?.cancel()
      overlayWebView?.evaluateJavascript("window.pauseRive && window.pauseRive();", null)
      overlayWebView?.onPause()
      overlayGl3dView?.onPause()
      refreshPacedFpsDecision(isPaused = true)
      return
    }

    if (petStore.homeOnlyMode.value) {
      startHomeOnlyPollingLoop()
    } else {
      homePollJob?.cancel()
      container.visibility = View.VISIBLE
      overlayWebView?.onResume()
      overlayWebView?.evaluateJavascript("window.resumeRive && window.resumeRive();", null)
      overlayGl3dView?.onResume()
    }

    refreshPacedFpsDecision(isPaused = container.visibility != View.VISIBLE)
    if (container.visibility == View.VISIBLE) {
      startChoreographerLoop()
    }
    startFrameAnimationLoopIfNeeded()
  }

  private fun startFrameAnimationLoopIfNeeded() {
    if (frameAnimJob?.isActive == true) return
    frameAnimJob =
      serviceScope.launch {
        while (isActive) {
          delay(FRAME_INTERVAL_MS)
          val container = rootContainer
          val usingFallbackImage =
            (overlayWebView == null || currentRivError) &&
              (overlayGl3dView == null || currentGl3dError)
          if (isScreenOn && !globalStateBus.isInAppOverlaySuppressed.value && container != null && container.visibility == View.VISIBLE && usingFallbackImage) {
            val frames = cachedBitmaps
            if (frames.isNotEmpty()) {
              animFrameIdx = (animFrameIdx + 1) % frames.size
              fallbackImageView?.setImageBitmap(frames[animFrameIdx])
            }
          }
        }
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
              overlayWebView?.onResume()
              overlayWebView?.evaluateJavascript("window.resumeRive && window.resumeRive();", null)
              overlayGl3dView?.onResume()
              refreshPacedFpsDecision(isPaused = false)
              startChoreographerLoop()
            } else {
              overlayWebView?.evaluateJavascript("window.pauseRive && window.pauseRive();", null)
              overlayWebView?.onPause()
              overlayGl3dView?.onPause()
              stopChoreographerLoop()
              refreshPacedFpsDecision(isPaused = true)
            }
          }
          delay(HOME_POLL_INTERVAL_MS)
        }
      }
  }

  private fun queryForegroundPackage(): String? {
    // Primary: UsageStatsManager.queryEvents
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

    // Rooted fallback when UsageStats has no events in the window or permission isn't granted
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
    // Never treat Living Pet itself as Home Launcher
    pkgs.remove(packageName)
    return pkgs
  }

  private fun detachOverlayWindow() {
    stopChoreographerLoop()
    removeOverlayWebView()
    removeOverlayGl3dView()
    val container = rootContainer ?: return
    val imageView = fallbackImageView
    val touchView = touchCatcherView
    rootContainer = null
    fallbackImageView = null
    touchCatcherView = null
    runCatching { touchView?.setOnTouchListener(null) }
    runCatching { imageView?.setImageDrawable(null) }
    runCatching { container.removeAllViews() }
    if (container.isAttachedToWindow || container.windowToken != null) {
      runCatching { windowManager.removeViewImmediate(container) }
    }
    val oldBitmaps = cachedBitmaps
    cachedBitmaps = emptyList()
    oldBitmaps.forEach { if (!it.isRecycled) it.recycle() }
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

  private class OverlayRiveBridge(
    private val onError: () -> Unit,
  ) {
    @Volatile private var disposed: Boolean = false

    fun markDisposed() {
      disposed = true
    }

    @JavascriptInterface
    fun onError(@Suppress("UNUSED_PARAMETER") msg: String) {
      if (!disposed) {
        onError()
      }
    }
  }

  companion object {
    const val DEFAULT_SIZE_DP = 260
    private const val CHANNEL_ID = "living_pet_floating_character"
    private const val NOTIFICATION_ID = 1102
    private const val FRAME_INTERVAL_MS = 420L
    private const val HOME_POLL_INTERVAL_MS = 400L
    private const val OVERLAY_ASSET_DOMAIN = "appassets.androidplatform.net"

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

private const val OVERLAY_RIVE_HTML = """<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
  <style>
    html, body {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      background: transparent;
      overflow: hidden;
    }
    canvas {
      width: 100%;
      height: 100%;
      display: block;
      background: transparent;
    }
  </style>
</head>
<body>
  <canvas id="riveCanvas"></canvas>
  <script>
    (function () {
      var params = new URLSearchParams(window.location.search);
      var fileName = params.get('file') || '';
      var canvas = document.getElementById('riveCanvas');
      var riveInstance = null;
      var activeInputs = [];
      var isPaused = false;
      var isDestroyed = false;

      window.pauseRive = function () {
        isPaused = true;
        try { if (riveInstance && riveInstance.pause) riveInstance.pause(); } catch (e) {}
      };

      window.resumeRive = function () {
        if (isDestroyed) return;
        isPaused = false;
        try { if (riveInstance && riveInstance.play) riveInstance.play(); } catch (e) {}
      };

      window.destroyRive = function () {
        isDestroyed = true;
        isPaused = true;
        try {
          if (riveInstance) {
            if (riveInstance.pause) riveInstance.pause();
            if (riveInstance.cleanup) riveInstance.cleanup();
          }
        } catch (e) {}
        riveInstance = null;
        activeInputs = [];
      };

      document.addEventListener('visibilitychange', function () {
        if (document.hidden) window.pauseRive();
        else window.resumeRive();
      });
      window.addEventListener('pagehide', window.destroyRive);
      window.addEventListener('beforeunload', window.destroyRive);

      function sizeCanvas() {
        if (isDestroyed) return;
        var dpr = Math.min(window.devicePixelRatio || 1, 2);
        var w = Math.max(260, Math.floor((canvas.clientWidth || 260) * dpr));
        var h = Math.max(260, Math.floor((canvas.clientHeight || 260) * dpr));
        if (canvas.width !== w || canvas.height !== h) {
          canvas.width = w;
          canvas.height = h;
          if (riveInstance && riveInstance.resizeDrawingSurfaceToCanvas) {
            riveInstance.resizeDrawingSurfaceToCanvas();
          }
        }
      }

      window.updatePetState = function (energy, heat, mood, isHappy, isSleep, isTap, isPoke, isEat) {
        if (isPaused || isDestroyed || !riveInstance || !activeInputs || !activeInputs.length) return;
        for (var i = 0; i < activeInputs.length; i++) {
          var inp = activeInputs[i];
          var key = (inp.name || '').toLowerCase();
          try {
            if (key.indexOf('energy') >= 0) {
              if (typeof inp.value === 'number') inp.value = energy;
              else if (typeof inp.value === 'boolean') inp.value = energy > 25;
            } else if (key.indexOf('heat') >= 0) {
              if (typeof inp.value === 'number') inp.value = heat;
              else if (typeof inp.value === 'boolean') inp.value = heat > 50;
            } else if (key.indexOf('mood') >= 0) {
              if (typeof inp.value === 'number') inp.value = mood;
              else if (typeof inp.value === 'boolean') inp.value = isHappy;
            } else if (key.indexOf('happy') >= 0) {
              if (typeof inp.value === 'boolean') inp.value = isHappy;
              else if (typeof inp.fire === 'function' && isHappy) inp.fire();
              else if (typeof inp.value === 'number') inp.value = isHappy ? 1 : 0;
            } else if (key.indexOf('sleep') >= 0) {
              if (typeof inp.value === 'boolean') inp.value = isSleep;
              else if (typeof inp.fire === 'function' && isSleep) inp.fire();
            } else if (key.indexOf('tap') >= 0) {
              if (typeof inp.fire === 'function' && isTap) inp.fire();
              else if (typeof inp.value === 'boolean') inp.value = isTap;
            } else if (key.indexOf('poke') >= 0) {
              if (typeof inp.fire === 'function' && isPoke) inp.fire();
              else if (typeof inp.value === 'boolean') inp.value = isPoke;
            } else if (key.indexOf('eat') >= 0) {
              if (typeof inp.fire === 'function' && isEat) inp.fire();
              else if (typeof inp.value === 'boolean') inp.value = isEat;
            }
          } catch (e) {}
        }
      };

      function startRive() {
        if (isDestroyed) return;
        if (!window.rive || !fileName) {
          if (window.OverlayRiveBridge) window.OverlayRiveBridge.onError('missing runtime');
          return;
        }
        sizeCanvas();
        var rivUrl = 'https://appassets.androidplatform.net/pet_store/' + encodeURIComponent(fileName);
        try {
          riveInstance = new window.rive.Rive({
            src: rivUrl,
            canvas: canvas,
            autoplay: !isPaused,
            layout: new window.rive.Layout({
              fit: window.rive.Fit.Contain,
              alignment: window.rive.Alignment.Center
            }),
            onLoad: function () {
              if (isDestroyed) { window.destroyRive(); return; }
              sizeCanvas();
              var smNames = riveInstance.stateMachineNames || [];
              if (smNames.length > 0) {
                try {
                  riveInstance.play(smNames[0]);
                  activeInputs = riveInstance.stateMachineInputs(smNames[0]) || [];
                  if (isPaused && riveInstance.pause) riveInstance.pause();
                } catch (e) {
                  activeInputs = [];
                }
              }
            },
            onLoadError: function (err) {
              if (window.OverlayRiveBridge) window.OverlayRiveBridge.onError(String(err || 'load error'));
            }
          });
        } catch (err) {
          if (window.OverlayRiveBridge) window.OverlayRiveBridge.onError(String(err));
        }
      }

      function loadScript(src, onload, onerror) {
        var s = document.createElement('script');
        s.src = src;
        s.crossOrigin = 'anonymous';
        s.onload = onload;
        s.onerror = onerror;
        document.head.appendChild(s);
      }

      window.addEventListener('resize', sizeCanvas);
      loadScript(
        'https://unpkg.com/@rive-app/canvas@2.24.0',
        startRive,
        function () {
          loadScript(
            'https://cdn.jsdelivr.net/npm/@rive-app/canvas@2.24.0',
            startRive,
            function () {
              if (window.OverlayRiveBridge) window.OverlayRiveBridge.onError('offline');
            }
          );
        }
      );
    })();
  </script>
</body>
</html>"""
