/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: UI / Sandboxed Rive WebView Canvas Stage
 */
package com.manas.livingpet.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import com.manas.livingpet.R
import com.manas.livingpet.brain.AiNeonPetGenerator
import com.manas.livingpet.brain.PetReactionEffect
import com.manas.livingpet.brain.RiveInspectionInfo
import com.manas.livingpet.core.NeonPetSpec
import com.manas.livingpet.core.PetAction
import com.manas.livingpet.core.PetStateVector
import com.manas.livingpet.core.WidgetFrameLimits
import com.manas.livingpet.security.SecuritySanitizer
import com.manas.livingpet.store.PetStoreManager
import com.manas.livingpet.store.StoredPet
import com.manas.livingpet.widget.WidgetPetRenderer

@Composable
fun ProceduralPetView(
  petState: PetStateVector,
  activeReaction: PetReactionEffect,
  transparentBackground: Boolean,
  modifier: Modifier = Modifier,
  petId: String = PetStoreManager.BUILT_IN_PET_ID,
  frameCount: Int = WidgetFrameLimits.BUILT_IN_FRAME_COUNT,
  neonSpec: NeonPetSpec? = null,
  overrideFrames: List<android.graphics.Bitmap>? = null,
  tempC: Float = 32.0f,
  isQuietHoursDim: Boolean = false,
) {
  val total = frameCount.coerceIn(3, WidgetFrameLimits.BUILT_IN_FRAME_COUNT)
  val effectiveSpec = neonSpec ?: PetStoreManager.builtInSpecForId(petId)
  val isClassicBuiltIn =
    petId == PetStoreManager.BUILT_IN_PET_ID ||
      petId == PetStoreManager.BUILT_IN_CYBER_FOX_ID ||
      petId == PetStoreManager.BUILT_IN_PULSE_BOT_ID ||
      petId == PetStoreManager.BUILT_IN_CORE_ORB_ID
  val frames =
    remember(petState, activeReaction, transparentBackground, petId, total, effectiveSpec, overrideFrames, tempC) {
      runCatching {
        if (!overrideFrames.isNullOrEmpty() && !transparentBackground) {
          overrideFrames.map { it.asImageBitmap() }
        } else if (!isClassicBuiltIn && effectiveSpec != null) {
          val isHdShowcase =
            effectiveSpec.archetype in
              setOf(
                com.manas.livingpet.core.NeonArchetype.IRON_MAN_FULL_BODY.name,
                com.manas.livingpet.core.NeonArchetype.STARK_HOLOGRAM_3D.name,
                com.manas.livingpet.core.NeonArchetype.CUSTOM_PHOTO_SUIT.name,
              )
          AiNeonPetGenerator.renderNeonSpecFrames(
            spec = effectiveSpec,
            state = petState,
            reaction = activeReaction,
            frameCount = total,
            sizePx = if (isHdShowcase) 288 else WidgetPetRenderer.FRAME_SIZE_PX,
            transparentBackdrop = transparentBackground || isHdShowcase,
            transparentFullBleed = isHdShowcase,
            batPct = petState.energyPct,
            tempC = tempC,
          ).map { it.asImageBitmap() }
        } else {
          (0 until total).map { idx ->
            WidgetPetRenderer.renderSingleFrame(
              state = petState,
              reaction = activeReaction,
              frameIndex = idx,
              sizePx = WidgetPetRenderer.FRAME_SIZE_PX,
              transparentBackdrop = transparentBackground,
              petId = petId,
              totalFrames = total,
            ).asImageBitmap()
          }
        }
      }.getOrElse {
        (0 until total).map { idx ->
          WidgetPetRenderer.renderSingleFrame(
            state = petState,
            reaction = activeReaction,
            frameIndex = idx,
            sizePx = WidgetPetRenderer.FRAME_SIZE_PX,
            transparentBackdrop = transparentBackground,
            petId = PetStoreManager.BUILT_IN_PET_ID,
            totalFrames = total,
          ).asImageBitmap()
        }
      }
    }
  var frameIdx by remember(petId, total) { mutableIntStateOf(0) }
  LaunchedEffect(frames.size, petId) {
    while (true) {
      delay(WidgetFrameLimits.FLIP_INTERVAL_MS)
      frameIdx = (frameIdx + 1) % frames.size.coerceAtLeast(1)
    }
  }
  Image(
    bitmap = frames[frameIdx % frames.size.coerceAtLeast(1)],
    contentDescription = stringResource(R.string.pet_avatar_desc),
    modifier = modifier.alpha(if (isQuietHoursDim) 0.58f else 1f),
    contentScale = ContentScale.Fit,
  )
}

/**
 * Safe WebView + `@rive-app/canvas` renderer serving `.riv` binaries via [WebViewAssetLoader]
 * from `noBackupFilesDir/pet_store`. Supports [transparentBackground] (zero backdrop/card) and
 * captures 3 sequential `144x144` PNG frames via `canvas.toDataURL("image/png")`.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RiveWebPetView(
  pet: StoredPet,
  petState: PetStateVector,
  activeReaction: PetReactionEffect,
  shouldCaptureFrames: Boolean,
  transparentBackground: Boolean = true,
  onRiveInspected: (RiveInspectionInfo) -> Unit,
  onFramesCaptured: (String, List<String>) -> Unit,
  onLoadError: (String) -> Unit,
  isQuietHoursDim: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val mainHandler = remember { Handler(Looper.getMainLooper()) }

  val rivFileName = remember(pet.id, pet.filePath) {
    SecuritySanitizer.validateNonEmptyPath(pet.filePath)
      ?.let { File(it).name }
      ?.let { SecuritySanitizer.sanitizeFileName(it, "") }
      ?.takeIf { it.isNotBlank() }
      ?: "${pet.id}.riv"
  }

  val petStorePrefix = remember {
    SecuritySanitizer.normalizeWebAssetPathPrefix("/pet_store/") ?: "/pet_store/"
  }
  val stagePrefix = remember {
    SecuritySanitizer.normalizeWebAssetPathPrefix("/stage/") ?: "/stage/"
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  val mountedWebView = remember(pet.id) { arrayOfNulls<WebView>(1) }
  val isLifecyclePaused = remember { androidx.compose.runtime.mutableStateOf(!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }

  val bridge =
    rememberRiveBridge(
      petId = pet.id,
      petName = pet.name,
      mainHandler = mainHandler,
      onInspected = onRiveInspected,
      onFramesCaptured = onFramesCaptured,
      onError = onLoadError,
    )

  DisposableEffect(pet.id, lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      val wv = mountedWebView[0] ?: return@LifecycleEventObserver
      when (event) {
        Lifecycle.Event.ON_PAUSE,
        Lifecycle.Event.ON_STOP -> {
          isLifecyclePaused.value = true
          runCatching {
            wv.evaluateJavascript("window.pauseRive && window.pauseRive();", null)
            wv.onPause()
          }
        }
        Lifecycle.Event.ON_RESUME -> {
          isLifecyclePaused.value = false
          runCatching {
            wv.onResume()
            wv.evaluateJavascript("window.resumeRive && window.resumeRive();", null)
          }
        }
        Lifecycle.Event.ON_DESTROY -> {
          isLifecyclePaused.value = true
          runCatching {
            wv.evaluateJavascript("window.destroyRive && window.destroyRive();", null)
            wv.onPause()
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      bridge.markDisposed()
      mountedWebView[0] = null
    }
  }

  AndroidView(
    modifier = modifier.clipToBounds().alpha(if (isQuietHoursDim) 0.58f else 1f),
    factory = { ctx ->
      val storeDir = PetStoreManager.getInstance(ctx).petStoreDir
      val dirPrefix = SecuritySanitizer.canonicalDirectoryPrefix(storeDir)
      if (dirPrefix.isNullOrBlank() || rivFileName.isBlank()) {
        mainHandler.post { onLoadError("Invalid or empty .riv rig path") }
        return@AndroidView android.view.View(ctx)
      }

      runCatching {
        val assetLoader =
          WebViewAssetLoader.Builder()
            .setDomain(ASSET_DOMAIN)
            .addPathHandler(
              petStorePrefix,
              WebViewAssetLoader.PathHandler { path ->
                val safeName =
                  SecuritySanitizer.validateNonEmptyPath(path)
                    ?.let { File(it).name }
                    ?: return@PathHandler null
                val file = File(storeDir, safeName)
                if (file.exists() &&
                  file.isFile &&
                  SecuritySanitizer.isFileInsideDirectory(storeDir, file)
                ) {
                  runCatching {
                    WebResourceResponse(
                      "application/octet-stream",
                      null,
                      FileInputStream(file),
                    )
                  }.getOrNull()
                } else {
                  null
                }
              },
            )
            .addPathHandler(
              stagePrefix,
              WebViewAssetLoader.PathHandler { path ->
                if (path == "rive_stage.html" || path.isEmpty()) {
                  WebResourceResponse(
                    "text/html",
                    "UTF-8",
                    ByteArrayInputStream(RIVE_STAGE_HTML.toByteArray(Charsets.UTF_8)),
                  )
                } else {
                  null
                }
              },
            )
            .build()

        WebView(ctx).apply {
          setBackgroundColor(
            if (transparentBackground) AndroidColor.TRANSPARENT else AndroidColor.BLACK,
          )
          isVerticalScrollBarEnabled = false
          isHorizontalScrollBarEnabled = false
          overScrollMode = WebView.OVER_SCROLL_NEVER

          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          settings.allowFileAccess = false
          settings.allowContentAccess = false
          settings.cacheMode = WebSettings.LOAD_DEFAULT
          settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

          addJavascriptInterface(bridge, "AndroidRiveBridge")

          webViewClient =
            object : WebViewClient() {
              override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
              ): WebResourceResponse? {
                val url = request?.url ?: return null
                if (!url.scheme.equals("https", ignoreCase = true) ||
                  !url.host.equals(ASSET_DOMAIN, ignoreCase = true)
                ) {
                  return null
                }
                return runCatching { assetLoader.shouldInterceptRequest(url) }.getOrNull()
              }
            }

          val stageUrl =
            Uri.Builder()
              .scheme("https")
              .authority(ASSET_DOMAIN)
              .path("${stagePrefix}rive_stage.html")
              .appendQueryParameter("petId", pet.id)
              .appendQueryParameter("file", rivFileName)
              .appendQueryParameter("capture", if (shouldCaptureFrames) "1" else "0")
              .appendQueryParameter("transparent", if (transparentBackground) "1" else "0")
              .build()
              .toString()

          tag = stageUrl
          mountedWebView[0] = this
          if (isLifecyclePaused.value) {
            onPause()
          }
          loadUrl(stageUrl)
        }
      }.getOrElse { err ->
        mainHandler.post { onLoadError(err.message ?: "Unable to mount .riv WebView") }
        android.view.View(ctx)
      }
    },
    update = { view ->
      val webView = view as? WebView ?: return@AndroidView
      mountedWebView[0] = webView
      webView.alpha = if (isQuietHoursDim) 0.58f else 1f
      if (isLifecyclePaused.value) {
        webView.evaluateJavascript("window.pauseRive && window.pauseRive();", null)
        webView.onPause()
        return@AndroidView
      }
      val desiredUrl =
        Uri.Builder()
          .scheme("https")
          .authority(ASSET_DOMAIN)
          .path("${stagePrefix}rive_stage.html")
          .appendQueryParameter("petId", pet.id)
          .appendQueryParameter("file", rivFileName)
          .appendQueryParameter("capture", if (shouldCaptureFrames) "1" else "0")
          .appendQueryParameter("transparent", if (transparentBackground) "1" else "0")
          .build()
          .toString()

      if (webView.tag != desiredUrl) {
        webView.tag = desiredUrl
        webView.loadUrl(desiredUrl)
      } else {
        val isHappy =
          petState.currentAction == PetAction.HAPPY || activeReaction == PetReactionEffect.HEAD_PAT
        val isSleep = petState.currentAction == PetAction.SLEEP
        val isTap = activeReaction == PetReactionEffect.HEAD_PAT
        val isPoke = activeReaction == PetReactionEffect.BODY_POKE
        val isEat =
          activeReaction == PetReactionEffect.FEED || petState.currentAction == PetAction.EAT

        val js =
          "window.updatePetState && window.updatePetState(" +
            "${(petState.energy * 100f)}, " +
            "${(petState.heatStress * 100f)}, " +
            "${petState.currentAction.ordinal}, " +
            "$isHappy, $isSleep, $isTap, $isPoke, $isEat);"
        webView.evaluateJavascript(js, null)
      }
    },
    onRelease = { view ->
      bridge.markDisposed()
      if (mountedWebView[0] === view) mountedWebView[0] = null
      val webView = view as? WebView ?: return@AndroidView
      runCatching {
        webView.evaluateJavascript("window.destroyRive && window.destroyRive();", null)
        webView.onPause()
        webView.stopLoading()
        webView.removeJavascriptInterface("AndroidRiveBridge")
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = null
        webView.loadUrl("about:blank")
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.clearHistory()
        webView.removeAllViews()
        webView.destroy()
      }
    },
  )
}

@Composable
private fun rememberRiveBridge(
  petId: String,
  petName: String,
  mainHandler: Handler,
  onInspected: (RiveInspectionInfo) -> Unit,
  onFramesCaptured: (String, List<String>) -> Unit,
  onError: (String) -> Unit,
): RiveWebBridge {
  val latestInspected by rememberUpdatedState(onInspected)
  val latestFramesCaptured by rememberUpdatedState(onFramesCaptured)
  val latestError by rememberUpdatedState(onError)
  return remember(petId) {
    RiveWebBridge(
      petId = petId,
      petName = petName,
      mainHandler = mainHandler,
      onInspected = { info -> latestInspected(info) },
      onFramesCaptured = { id, urls -> latestFramesCaptured(id, urls) },
      onError = { err -> latestError(err) },
    )
  }
}

internal class RiveWebBridge(
  private val petId: String,
  private val petName: String,
  private val mainHandler: Handler,
  private val onInspected: (RiveInspectionInfo) -> Unit,
  private val onFramesCaptured: (String, List<String>) -> Unit,
  private val onError: (String) -> Unit,
) {
  @Volatile private var disposed = false

  fun markDisposed() {
    disposed = true
  }

  @JavascriptInterface
  fun onInspected(
    artboard: String,
    stateMachine: String,
    animation: String,
    inputsJson: String,
  ) {
    if (disposed) return
    val inputList =
      runCatching {
        Json.parseToJsonElement(inputsJson).jsonArray.mapNotNull {
          runCatching { it.jsonPrimitive.content }.getOrNull()
        }
      }.getOrDefault(emptyList())

    mainHandler.post {
      if (!disposed) {
        onInspected(
          RiveInspectionInfo(
            activePetId = petId,
            activePetName = petName,
            hasRiveResource = true,
            artboardName = artboard.ifBlank { "-" },
            stateMachineName = stateMachine.ifBlank { "-" },
            animationName = animation.ifBlank { "-" },
            inputNames = inputList,
          ),
        )
      }
    }
  }

  @JavascriptInterface
  fun onFramesCaptured4(
    capturedPetId: String,
    frame0DataUrl: String,
    frame1DataUrl: String,
    frame2DataUrl: String,
    frame3DataUrl: String,
  ) {
    if (disposed) return
    if (capturedPetId != petId ||
      !SecuritySanitizer.isValidPngDataUrl(frame0DataUrl) ||
      !SecuritySanitizer.isValidPngDataUrl(frame1DataUrl) ||
      !SecuritySanitizer.isValidPngDataUrl(frame2DataUrl) ||
      !SecuritySanitizer.isValidPngDataUrl(frame3DataUrl)
    ) {
      return
    }
    mainHandler.post {
      if (!disposed) {
        onFramesCaptured(
          petId,
          listOf(frame0DataUrl, frame1DataUrl, frame2DataUrl, frame3DataUrl),
        )
      }
    }
  }

  @JavascriptInterface
  fun onError(message: String) {
    if (disposed) return
    mainHandler.post {
      if (!disposed) {
        onError(message.ifBlank { "Unable to render .riv in WebView canvas." })
      }
    }
  }
}

private const val ASSET_DOMAIN = "appassets.androidplatform.net"

private const val RIVE_STAGE_HTML = """<!DOCTYPE html>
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
      display: flex;
      align-items: center;
      justify-content: center;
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
      var petId = params.get('petId') || '';
      var fileName = params.get('file') || '';
      var shouldCapture = params.get('capture') === '1';
      var canvas = document.getElementById('riveCanvas');
      var riveInstance = null;
      var activeInputs = [];
      var didCapture = false;
      var isPaused = false;
      var isDestroyed = false;
      var captureTimers = [];

      function clearCaptureTimers() {
        for (var i = 0; i < captureTimers.length; i++) {
          clearTimeout(captureTimers[i]);
        }
        captureTimers = [];
      }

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
        clearCaptureTimers();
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
        var w = Math.max(144, Math.floor((canvas.clientWidth || 168) * dpr));
        var h = Math.max(144, Math.floor((canvas.clientHeight || 168) * dpr));
        if (canvas.width !== w || canvas.height !== h) {
          canvas.width = w;
          canvas.height = h;
          if (riveInstance && riveInstance.resizeDrawingSurfaceToCanvas) {
            riveInstance.resizeDrawingSurfaceToCanvas();
          }
        }
      }

      function capture144PngDataUrl() {
        var cap = document.createElement('canvas');
        cap.width = 144;
        cap.height = 144;
        var ctx = cap.getContext('2d');
        ctx.clearRect(0, 0, 144, 144);
        var sw = canvas.width || 144;
        var sh = canvas.height || 144;
        var scale = Math.min(144 / sw, 144 / sh);
        var dw = Math.max(1, Math.round(sw * scale));
        var dh = Math.max(1, Math.round(sh * scale));
        var dx = Math.round((144 - dw) / 2);
        var dy = Math.round((144 - dh) / 2);
        ctx.drawImage(canvas, 0, 0, sw, sh, dx, dy, dw, dh);
        return cap.toDataURL('image/png');
      }

      function schedule4FrameCapture() {
        if (!shouldCapture || didCapture || isDestroyed) return;
        didCapture = true;
        var frames = [];
        captureTimers.push(setTimeout(function () {
          if (isDestroyed) return;
          try { frames.push(capture144PngDataUrl()); } catch (e) {}
          captureTimers.push(setTimeout(function () {
            if (isDestroyed) return;
            try { frames.push(capture144PngDataUrl()); } catch (e) {}
            captureTimers.push(setTimeout(function () {
              if (isDestroyed) return;
              try { frames.push(capture144PngDataUrl()); } catch (e) {}
              captureTimers.push(setTimeout(function () {
                if (isDestroyed) return;
                try { frames.push(capture144PngDataUrl()); } catch (e) {}
                if (frames.length === 4 && window.AndroidRiveBridge) {
                  window.AndroidRiveBridge.onFramesCaptured4(petId, frames[0], frames[1], frames[2], frames[3]);
                }
              }, 220));
            }, 220));
          }, 220));
        }, 350));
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
          if (window.AndroidRiveBridge) {
            window.AndroidRiveBridge.onError('Rive Web runtime unavailable.');
          }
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
              var animNames = riveInstance.animationNames || [];
              var smName = smNames.length > 0 ? smNames[0] : '';
              var animName = animNames.length > 0 ? animNames[0] : '';
              if (smName) {
                try {
                  riveInstance.play(smName);
                  activeInputs = riveInstance.stateMachineInputs(smName) || [];
                  if (isPaused && riveInstance.pause) riveInstance.pause();
                } catch (e) {
                  activeInputs = [];
                }
              }
              var artboardName = (riveInstance.contents && riveInstance.contents.artboards && riveInstance.contents.artboards[0])
                ? (riveInstance.contents.artboards[0].name || 'Default')
                : 'Default';
              var inputNames = activeInputs.map(function (inp) { return inp.name; });
              if (window.AndroidRiveBridge) {
                window.AndroidRiveBridge.onInspected(
                  artboardName,
                  smName || '-',
                  animName || '-',
                  JSON.stringify(inputNames)
                );
              }
              schedule4FrameCapture();
            },
            onLoadError: function (err) {
              if (window.AndroidRiveBridge) {
                window.AndroidRiveBridge.onError('Failed to load .riv: ' + (err || 'unknown'));
              }
            }
          });
        } catch (err) {
          if (window.AndroidRiveBridge) {
            window.AndroidRiveBridge.onError(String(err));
          }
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
              if (window.AndroidRiveBridge) {
                window.AndroidRiveBridge.onError('Failed to load @rive-app/canvas runtime (offline or blocked).');
              }
            }
          );
        }
      );
    })();
  </script>
</body>
</html>"""
