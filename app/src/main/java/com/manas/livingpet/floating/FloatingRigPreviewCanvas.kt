/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / Unified Rive & 3D Preview Stage
 */
package com.manas.livingpet.floating

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Software 3D triangle rasterizer in Compose [Canvas] for:
 * - Floating Store card thumbnails (without SurfaceView z-order issues in scrollable lists)
 * - Robolectric/headless Compose UI tests & automatic fallback if hardware EGL is unavailable.
 */
@Composable
fun SoftwareGlb3dCanvas(
  mesh: GlbMeshData,
  blend: EmotionBlendOutput,
  rotationAngleDeg: Float,
  contentDesc: String,
  modifier: Modifier = Modifier,
  isQuietHoursDim: Boolean = false,
) {
  Canvas(
    modifier =
      modifier
        .clipToBounds()
        .alpha(if (isQuietHoursDim) 0.58f else 1f)
        .semantics { contentDescription = contentDesc },
  ) {
    val w = size.width
    val h = size.height
    if (w <= 2f || h <= 2f) return@Canvas

    val vis = blend.visual
    val rimColor = Color(vis.rimR.coerceIn(0f, 1f), vis.rimG.coerceIn(0f, 1f), vis.rimB.coerceIn(0f, 1f), 1f)

    // Soft ambient aura glow anchored inside bounds
    val auraRadius = min(w, h) * 0.42f
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(rimColor.copy(alpha = 0.24f * vis.rimIntensity.coerceAtMost(1.2f)), Color.Transparent),
          center = center,
          radius = auraRadius,
        ),
      radius = auraRadius,
      center = center,
    )

    val radY = rotationAngleDeg * (PI.toFloat() / 180f)
    val radZ = vis.tiltDegrees * (PI.toFloat() / 180f)
    val cosY = cos(radY)
    val sinY = sin(radY)
    val cosZ = cos(radZ)
    val sinZ = sin(radZ)

    val fovScale = min(w, h) * 0.78f
    val camDist = 3.05f
    val bobOffset = blend.bobOffsetY

    val positions = mesh.positions
    val colors = mesh.colors
    val indices = mesh.indices
    val triCount = indices.size / 3

    data class ProjectedTri(
      val depth: Float,
      val ax: Float,
      val ay: Float,
      val bx: Float,
      val by: Float,
      val cx: Float,
      val cy: Float,
      val fill: Color,
      val edge: Color,
    )

    val projected = ArrayList<ProjectedTri>(triCount)
    var i = 0
    while (i + 2 < indices.size) {
      val ia = indices[i]
      val ib = indices[i + 1]
      val ic = indices[i + 2]
      i += 3
      if (ia * 3 + 2 >= positions.size || ib * 3 + 2 >= positions.size || ic * 3 + 2 >= positions.size) continue

      fun transform(idx: Int): Triple<Float, Float, Float> {
        val px = positions[idx * 3]
        val py = positions[idx * 3 + 1] + bobOffset
        val pz = positions[idx * 3 + 2]
        // Y rotation
        val rx = px * cosY + pz * sinY
        val rz = -px * sinY + pz * cosY
        // Z tilt
        val tx = rx * cosZ - py * sinZ
        val ty = rx * sinZ + py * cosZ
        return Triple(tx, ty, rz)
      }

      val (ax, ay, az) = transform(ia)
      val (bx, by, bz) = transform(ib)
      val (cx, cy, cz) = transform(ic)

      // Face normal in view space
      val ux = bx - ax
      val uy = by - ay
      val uz = bz - az
      val vx = cx - ax
      val vy = cy - ay
      val vz = cz - az
      var nx = uy * vz - uz * vy
      var ny = uz * vx - ux * vz
      var nz = ux * vy - uy * vx
      val nLen = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
      nx /= nLen
      ny /= nLen
      nz /= nLen

      val viewFacing = max(0f, nz)
      val keyLight = max(0f, nx * 0.48f + ny * 0.65f + nz * 0.58f)
      val fresnel = (1f - viewFacing).coerceIn(0f, 1f).pow(2.1f) * vis.rimIntensity

      val rBase = if (ia * 4 + 2 < colors.size) colors[ia * 4] else mesh.baseColorRgba[0]
      val gBase = if (ia * 4 + 2 < colors.size) colors[ia * 4 + 1] else mesh.baseColorRgba[1]
      val bBase = if (ia * 4 + 2 < colors.size) colors[ia * 4 + 2] else mesh.baseColorRgba[2]

      val lit = 0.28f + keyLight * 0.72f
      val rOut = (rBase * lit + vis.rimR * fresnel * 0.65f).coerceIn(0f, 1f)
      val gOut = (gBase * lit + vis.rimG * fresnel * 0.65f).coerceIn(0f, 1f)
      val bOut = (bBase * lit + vis.rimB * fresnel * 0.65f).coerceIn(0f, 1f)

      fun projX(x: Float, z: Float): Float = center.x + (x / (camDist - z)) * fovScale
      fun projY(y: Float, z: Float): Float = center.y - (y / (camDist - z)) * fovScale

      val depth = (az + bz + cz) / 3f
      projected +=
        ProjectedTri(
          depth = depth,
          ax = projX(ax, az),
          ay = projY(ay, az),
          bx = projX(bx, bz),
          by = projY(by, bz),
          cx = projX(cx, cz),
          cy = projY(cy, cz),
          fill = Color(rOut, gOut, bOut, 0.94f),
          edge = rimColor.copy(alpha = (0.28f + fresnel * 0.35f).coerceIn(0.15f, 0.85f)),
        )
    }

    projected.sortBy { it.depth }
    val triPath = Path()
    for (tri in projected) {
      triPath.reset()
      triPath.moveTo(tri.ax, tri.ay)
      triPath.lineTo(tri.bx, tri.by)
      triPath.lineTo(tri.cx, tri.cy)
      triPath.close()
      drawPath(triPath, color = tri.fill)
      drawPath(triPath, color = tri.edge, style = Stroke(width = 1.1f))
    }
  }
}

/**
 * Procedural Symbiote / Neon Rive Companion preview & offline-safe fallback canvas
 * animated directly by [EmotionBlendOutput].
 */
@Composable
fun ProceduralSymbioteRiveCanvas(
  blend: EmotionBlendOutput,
  phaseRadians: Float,
  contentDesc: String,
  modifier: Modifier = Modifier,
  isQuietHoursDim: Boolean = false,
) {
  Canvas(
    modifier =
      modifier
        .clipToBounds()
        .alpha(if (isQuietHoursDim) 0.58f else 1f)
        .semantics { contentDescription = contentDesc },
  ) {
    val minDim = min(size.width, size.height)
    if (minDim <= 4f) return@Canvas

    val vis = blend.visual
    val accent = Color(vis.rimR.coerceIn(0f, 1f), vis.rimG.coerceIn(0f, 1f), vis.rimB.coerceIn(0f, 1f), 1f)
    val bobPx = blend.bobOffsetY * minDim * 0.22f
    val c = Offset(center.x, center.y - bobPx)
    val r = minDim * 0.26f

    // Outer neon halo fitted cleanly inside card/stage bounds
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
          center = c,
          radius = r * 1.55f,
        ),
      radius = r * 1.55f,
      center = c,
    )

    // Orbiting Rive symbiote tendrils
    for (k in 0 until 3) {
      val ang = phaseRadians * 0.8f + (k * 2f * PI.toFloat() / 3f)
      val ox = c.x + cos(ang) * r * 1.18f
      val oy = c.y + sin(ang * 1.3f) * r * 0.72f
      drawCircle(color = accent.copy(alpha = 0.78f), radius = minDim * 0.032f, center = Offset(ox, oy))
    }

    // Symbiote obsidian-neon body
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(Color(0xFF17223B), Color(0xFF070B14)),
          center = Offset(c.x - r * 0.22f, c.y - r * 0.25f),
          radius = r * 1.25f,
        ),
      radius = r,
      center = c,
    )
    drawCircle(
      color = accent.copy(alpha = 0.85f),
      radius = r,
      center = c,
      style = Stroke(width = minDim * 0.025f),
    )

    // Expressive eyes driven by active emotion
    val eyeY = c.y - r * 0.08f
    val eyeDx = r * 0.34f
    val eyeTilt = vis.tiltDegrees
    when (blend.targetEmotion) {
      FloatingEmotionType.SLEEP, FloatingEmotionType.PAUSED -> {
        drawLine(
          color = accent,
          start = Offset(c.x - eyeDx - r * 0.14f, eyeY),
          end = Offset(c.x - eyeDx + r * 0.14f, eyeY),
          strokeWidth = minDim * 0.025f,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = accent,
          start = Offset(c.x + eyeDx - r * 0.14f, eyeY),
          end = Offset(c.x + eyeDx + r * 0.14f, eyeY),
          strokeWidth = minDim * 0.025f,
          cap = StrokeCap.Round,
        )
      }
      FloatingEmotionType.ALERT -> {
        drawLine(
          color = accent,
          start = Offset(c.x - eyeDx - r * 0.14f, eyeY - r * 0.08f),
          end = Offset(c.x - eyeDx + r * 0.14f, eyeY + r * 0.06f),
          strokeWidth = minDim * 0.03f,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = accent,
          start = Offset(c.x + eyeDx - r * 0.14f, eyeY + r * 0.06f),
          end = Offset(c.x + eyeDx + r * 0.14f, eyeY - r * 0.08f),
          strokeWidth = minDim * 0.03f,
          cap = StrokeCap.Round,
        )
      }
      else -> {
        val eyeR = r * (0.14f + (sin(phaseRadians) * 0.015f))
        drawCircle(color = accent, radius = eyeR, center = Offset(c.x - eyeDx, eyeY + eyeTilt * 0.25f))
        drawCircle(color = accent, radius = eyeR, center = Offset(c.x + eyeDx, eyeY - eyeTilt * 0.25f))
      }
    }
  }
}

/**
 * Unified stage adapter for Floated Mode preview & Floating Store thumbnails:
 * - Renders parsed & normalized 3D `.glb`/`.gltf` rigs (with OpenGL ES 3.0 on real devices when
 *   [preferHardwareGl] = true and automatic fallback to [SoftwareGlb3dCanvas]).
 * - Renders `.riv` rigs via Sandboxed WebView (`files/floating_rigs/<rig_id>/`) when custom imported
 *   or [ProceduralSymbioteRiveCanvas] safely offline/headless, firing [onRenderFailure] on corrupt rigs.
 */
@Composable
fun FloatingRigUnifiedStage(
  rig: FloatingRigEntry,
  blend: EmotionBlendOutput,
  targetFps: Int,
  isQuietHoursDim: Boolean = false,
  preferHardwareGl: Boolean = false,
  modifier: Modifier = Modifier,
  onRenderFailure: (String, String) -> Unit = { _, _ -> },
) {
  val context = LocalContext.current
  val repo = remember(context) { FloatingRigRepository.getInstance(context) }
  var meshData by remember(rig.id, rig.entryFilePath) { mutableStateOf<GlbMeshData?>(null) }
  var glFailed by remember(rig.id) { mutableStateOf(false) }
  var webRiveFailed by remember(rig.id) { mutableStateOf(false) }
  var yawDeg by remember(rig.id) { mutableFloatStateOf(18f) }

  val isRobolectric = remember {
    Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
      Build.MODEL.contains("robolectric", ignoreCase = true)
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  var isLifecycleResumed by remember {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
  }
  var activeGlView by remember(rig.id) { mutableStateOf<FloatingGl3dSurfaceView?>(null) }

  DisposableEffect(lifecycleOwner, rig.id) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          isLifecycleResumed = true
          if (!blend.isPaused) {
            activeGlView?.onResume()
          }
        }
        Lifecycle.Event.ON_PAUSE,
        Lifecycle.Event.ON_STOP -> {
          isLifecycleResumed = false
          activeGlView?.onPause()
        }
        Lifecycle.Event.ON_DESTROY -> {
          isLifecycleResumed = false
          activeGlView?.releaseResources()
          activeGlView = null
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      activeGlView?.releaseResources()
      activeGlView = null
    }
  }

  val isRenderingPaused = blend.isPaused || !isLifecycleResumed

  // Frame-paced animation clock honoring DisplayRefreshPacer targetFps
  LaunchedEffect(rig.id, targetFps, isRenderingPaused, isRobolectric) {
    if (isRobolectric || isRenderingPaused || targetFps <= 0) return@LaunchedEffect
    val stepMs = (1000L / targetFps.coerceIn(15, 120)).coerceAtLeast(8L)
    while (true) {
      delay(stepMs)
      yawDeg = (yawDeg + blend.visual.spinSpeedDegPerSec * (stepMs / 1000f)) % 360f
    }
  }

  // Load 3D mesh asynchronously for GLB/glTF rigs
  LaunchedEffect(rig.id, rig.format, rig.entryFilePath) {
    if (rig.format != FloatingRigFormat.RIVE_RIV && rig.isInstalled) {
      val loaded =
        withContext(Dispatchers.IO) {
          repo.loadOrParse3dMesh(rig)
        }
      loaded
        .onSuccess { mesh -> meshData = mesh }
        .onFailure { err ->
          onRenderFailure(rig.id, err.message ?: "Corrupt 3D rig mesh")
        }
    } else if (rig.format != FloatingRigFormat.RIVE_RIV && !rig.isInstalled) {
      // Static/live catalog card preview uses synthesized sample preview geometry cleanly
      meshData = withContext(Dispatchers.Default) {
        GltfAndRivParser.parseGlbBytes(GltfAndRivParser.generateBuiltInNeonCoreGlb(), rig.name).getOrNull()
      }
    }
  }

  Box(modifier = modifier.clipToBounds(), contentAlignment = Alignment.Center) {
    if (rig.format == FloatingRigFormat.RIVE_RIV) {
      val useCustomWebRive =
        rig.isInstalled &&
          !rig.isBuiltIn &&
          !webRiveFailed &&
          !isRobolectric &&
          !rig.entryFilePath.isNullOrBlank()
      if (useCustomWebRive) {
        FloatingRiveCustomWebView(
          rig = rig,
          blend = blend,
          isPaused = isRenderingPaused,
          isQuietHoursDim = isQuietHoursDim,
          onLoadError = { err ->
            webRiveFailed = true
            onRenderFailure(rig.id, err)
          },
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        ProceduralSymbioteRiveCanvas(
          blend = blend,
          phaseRadians = blend.phaseRadians + (yawDeg * 0.04f),
          contentDesc = "${rig.name} ${blend.targetEmotion.label} preview",
          isQuietHoursDim = isQuietHoursDim,
          modifier = Modifier.fillMaxSize(),
        )
      }
    } else {
      val loadedMesh = meshData
      if (loadedMesh != null) {
        if (preferHardwareGl && !glFailed && !isRobolectric) {
          AndroidView(
            modifier = Modifier.fillMaxSize().clipToBounds().alpha(if (isQuietHoursDim) 0.58f else 1f),
            factory = { ctx ->
              FloatingGl3dSurfaceView(
                context = ctx,
                zOrderOnTopForOverlay = false,
                onRenderError = { reason ->
                  glFailed = true
                  onRenderFailure(rig.id, reason)
                },
              ).apply {
                setMesh(loadedMesh)
                if (isRenderingPaused) {
                  onPause()
                }
                activeGlView = this
              }
            },
            update = { glView ->
              activeGlView = glView
              if (isRenderingPaused) {
                glView.onPause()
              } else {
                glView.onResume()
                glView.updateBlend(
                  blend = blend,
                  rotationAngleDeg = yawDeg,
                  dimAlpha = if (isQuietHoursDim) 0.58f else 1f,
                )
              }
            },
            onRelease = { glView ->
              if (activeGlView === glView) activeGlView = null
              glView.releaseResources()
              (glView.parent as? ViewGroup)?.removeView(glView)
            },
          )
        } else {
          SoftwareGlb3dCanvas(
            mesh = loadedMesh,
            blend = blend,
            rotationAngleDeg = yawDeg,
            contentDesc = "${rig.name} 3D ${blend.targetEmotion.label} preview",
            isQuietHoursDim = isQuietHoursDim,
            modifier = Modifier.fillMaxSize(),
          )
        }
      } else {
        ProceduralSymbioteRiveCanvas(
          blend = blend,
          phaseRadians = blend.phaseRadians,
          contentDesc = "${rig.name} loading preview",
          isQuietHoursDim = isQuietHoursDim,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
private fun FloatingRiveCustomWebView(
  rig: FloatingRigEntry,
  blend: EmotionBlendOutput,
  isPaused: Boolean,
  isQuietHoursDim: Boolean,
  onLoadError: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val lifecycleOwner = LocalLifecycleOwner.current
  var mountedWebView by remember(rig.id) { mutableStateOf<WebView?>(null) }
  val bridge =
    rememberFloatingWebRiveBridge(
      rigId = rig.id,
      mainHandler = mainHandler,
      onError = onLoadError,
    )

  DisposableEffect(rig.id, lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      val wv = mountedWebView ?: return@LifecycleEventObserver
      when (event) {
        Lifecycle.Event.ON_PAUSE,
        Lifecycle.Event.ON_STOP -> {
          runCatching {
            wv.evaluateJavascript("window.pauseRive && window.pauseRive();", null)
            wv.onPause()
          }
        }
        Lifecycle.Event.ON_RESUME -> {
          if (!isPaused) {
            runCatching {
              wv.onResume()
              wv.evaluateJavascript("window.resumeRive && window.resumeRive();", null)
            }
          }
        }
        Lifecycle.Event.ON_DESTROY -> {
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
      mountedWebView = null
    }
  }

  val rigDir = remember(rig.rigDirPath) {
    com.manas.livingpet.security.SecuritySanitizer.validateNonEmptyPath(rig.rigDirPath)?.let { File(it) }
  }
  val entryName = remember(rig.entryFilePath, rig.id) {
    com.manas.livingpet.security.SecuritySanitizer.validateNonEmptyPath(rig.entryFilePath)
      ?.let { File(it).name }
      ?.let { com.manas.livingpet.security.SecuritySanitizer.sanitizeFileName(it, "") }
      ?.takeIf { it.isNotBlank() }
      ?: "${rig.id}.riv"
  }

  AndroidView(
    modifier = modifier.alpha(if (isQuietHoursDim) 0.58f else 1f),
    factory = { ctx ->
      val rootDir = rigDir ?: FloatingRigRepository.getInstance(ctx).floatingRigsRootDir
      val dirPrefix = com.manas.livingpet.security.SecuritySanitizer.canonicalDirectoryPrefix(rootDir)
      val rigPackPrefix =
        com.manas.livingpet.security.SecuritySanitizer.normalizeWebAssetPathPrefix("/rig_pack/") ?: "/rig_pack/"
      val stagePrefix =
        com.manas.livingpet.security.SecuritySanitizer.normalizeWebAssetPathPrefix("/stage/") ?: "/stage/"

      if (dirPrefix.isNullOrBlank() || entryName.isBlank()) {
        mainHandler.post { onLoadError("Invalid or empty .riv rig path") }
        return@AndroidView android.view.View(ctx)
      }

      runCatching {
        val assetLoader =
          WebViewAssetLoader.Builder()
            .setDomain(FLOATING_ASSET_DOMAIN)
            .addPathHandler(
              rigPackPrefix,
              WebViewAssetLoader.PathHandler { path ->
                val safeName =
                  com.manas.livingpet.security.SecuritySanitizer.validateNonEmptyPath(path)
                    ?.let { File(it).name }
                    ?: return@PathHandler null
                val file = File(rootDir, safeName)
                if (file.exists() &&
                  file.isFile &&
                  com.manas.livingpet.security.SecuritySanitizer.isFileInsideDirectory(rootDir, file)
                ) {
                  runCatching { WebResourceResponse("application/octet-stream", null, FileInputStream(file)) }.getOrNull()
                } else null
              },
            )
            .addPathHandler(
              stagePrefix,
              WebViewAssetLoader.PathHandler { path ->
                if (path == "floating_rive.html" || path.isEmpty()) {
                  WebResourceResponse(
                    "text/html",
                    "UTF-8",
                    ByteArrayInputStream(FLOATING_RIVE_HTML.toByteArray(Charsets.UTF_8)),
                  )
                } else {
                  null
                }
              },
            )
            .build()

        WebView(ctx).apply {
          setBackgroundColor(AndroidColor.TRANSPARENT)
          isVerticalScrollBarEnabled = false
          isHorizontalScrollBarEnabled = false
          overScrollMode = WebView.OVER_SCROLL_NEVER
          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          settings.allowFileAccess = false
          settings.allowContentAccess = false
          settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
          addJavascriptInterface(bridge, "FloatingRiveBridge")
          webViewClient =
            object : WebViewClient() {
              override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
              ): WebResourceResponse? {
                val url = request?.url ?: return null
                if (!url.scheme.equals("https", ignoreCase = true) ||
                  !url.host.equals(FLOATING_ASSET_DOMAIN, ignoreCase = true)
                ) return null
                return runCatching { assetLoader.shouldInterceptRequest(url) }.getOrNull()
              }
            }
          val url =
            Uri.Builder()
              .scheme("https")
              .authority(FLOATING_ASSET_DOMAIN)
              .path("${stagePrefix}floating_rive.html")
              .appendQueryParameter("file", entryName)
              .build()
              .toString()
          tag = url
          mountedWebView = this
          if (isPaused) {
            onPause()
          }
          loadUrl(url)
        }
      }.getOrElse { err ->
        mainHandler.post { onLoadError(err.message ?: "Unable to mount .riv WebView") }
        android.view.View(ctx)
      }
    },
    update = { view ->
      val wv = view as? WebView ?: return@AndroidView
      mountedWebView = wv
      if (isPaused) {
        wv.evaluateJavascript("window.pauseRive && window.pauseRive();", null)
        wv.onPause()
        return@AndroidView
      } else {
        wv.onResume()
        wv.evaluateJavascript("window.resumeRive && window.resumeRive();", null)
      }
      val emo = blend.targetEmotion.name.lowercase()
      val isPat = blend.targetEmotion == FloatingEmotionType.PAT
      val isCharging = blend.targetEmotion == FloatingEmotionType.CHARGING
      val isLowBat = blend.targetEmotion == FloatingEmotionType.LOW_BATTERY
      val isAlert = blend.targetEmotion == FloatingEmotionType.ALERT
      val isSleep = blend.targetEmotion == FloatingEmotionType.SLEEP || blend.isPaused
      wv.evaluateJavascript(
        "window.updateEmotionBlend && window.updateEmotionBlend('$emo',$isPat,$isCharging,$isLowBat,$isAlert,$isSleep);",
        null,
      )
    },
    onRelease = { view ->
      bridge.markDisposed()
      if (mountedWebView === view) mountedWebView = null
      val wv = view as? WebView ?: return@AndroidView
      runCatching {
        wv.evaluateJavascript("window.destroyRive && window.destroyRive();", null)
        wv.onPause()
        wv.stopLoading()
        wv.removeJavascriptInterface("FloatingRiveBridge")
        wv.webViewClient = WebViewClient()
        wv.loadUrl("about:blank")
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.removeAllViews()
        wv.destroy()
      }
    },
  )
}

@Composable
private fun rememberFloatingWebRiveBridge(
  rigId: String,
  mainHandler: Handler,
  onError: (String) -> Unit,
): FloatingWebRiveBridge {
  val latestError by rememberUpdatedState(onError)
  return remember(rigId) {
    FloatingWebRiveBridge(
      mainHandler = mainHandler,
      onError = { msg -> latestError(msg) },
    )
  }
}

private class FloatingWebRiveBridge(
  private val mainHandler: Handler,
  private val onError: (String) -> Unit,
) {
  @Volatile private var disposed = false
  fun markDisposed() { disposed = true }

  @JavascriptInterface
  fun onError(msg: String) {
    if (disposed) return
    mainHandler.post { if (!disposed) onError(msg.ifBlank { "Custom .riv runtime error" }) }
  }
}

private const val FLOATING_ASSET_DOMAIN = "appassets.androidplatform.net"

private const val FLOATING_RIVE_HTML = """<!DOCTYPE html>
<html><head><meta charset="utf-8" />
<style>html,body,canvas{margin:0;padding:0;width:100%;height:100%;background:transparent;overflow:hidden;display:block;}</style>
</head><body><canvas id="c"></canvas>
<script>
(function(){
  var params = new URLSearchParams(window.location.search);
  var file = params.get('file') || '';
  var canvas = document.getElementById('c');
  var riveInst = null; var inputs = []; var isPaused = false; var isDestroyed = false;
  function resize(){
    if (isDestroyed) return;
    var dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.max(260, Math.floor((canvas.clientWidth || 260) * dpr));
    canvas.height = Math.max(260, Math.floor((canvas.clientHeight || 260) * dpr));
    if (riveInst && riveInst.resizeDrawingSurfaceToCanvas) riveInst.resizeDrawingSurfaceToCanvas();
  }
  window.pauseRive = function(){
    isPaused = true;
    try { if (riveInst && riveInst.pause) riveInst.pause(); } catch(e){}
  };
  window.resumeRive = function(){
    if (isDestroyed) return;
    isPaused = false;
    try { if (riveInst && riveInst.play) riveInst.play(); } catch(e){}
  };
  window.destroyRive = function(){
    isDestroyed = true;
    isPaused = true;
    try {
      if (riveInst) {
        if (riveInst.pause) riveInst.pause();
        if (riveInst.cleanup) riveInst.cleanup();
      }
    } catch(e){}
    riveInst = null;
    inputs = [];
  };
  document.addEventListener('visibilitychange', function(){
    if (document.hidden) window.pauseRive();
    else window.resumeRive();
  });
  window.addEventListener('pagehide', window.destroyRive);
  window.addEventListener('beforeunload', window.destroyRive);
  window.updateEmotionBlend = function(emo, isPat, isCharging, isLowBat, isAlert, isSleep){
    if (isPaused || isDestroyed || !riveInst || !inputs.length) return;
    for (var i = 0; i < inputs.length; i++){
      var inp = inputs[i]; var k = (inp.name || '').toLowerCase();
      try {
        if (k.indexOf('pat') >= 0 || k.indexOf('tap') >= 0) {
          if (typeof inp.fire === 'function' && isPat) inp.fire();
          else if (typeof inp.value === 'boolean') inp.value = isPat;
        } else if (k.indexOf('charg') >= 0 || k.indexOf('eat') >= 0) {
          if (typeof inp.value === 'boolean') inp.value = isCharging;
          else if (typeof inp.fire === 'function' && isCharging) inp.fire();
        } else if (k.indexOf('low') >= 0) {
          if (typeof inp.value === 'boolean') inp.value = isLowBat;
        } else if (k.indexOf('alert') >= 0 || k.indexOf('heat') >= 0) {
          if (typeof inp.value === 'boolean') inp.value = isAlert;
        } else if (k.indexOf('sleep') >= 0 || k.indexOf('paus') >= 0) {
          if (typeof inp.value === 'boolean') inp.value = isSleep;
        }
      } catch(e){}
    }
  };
  function start(){
    if (isDestroyed) return;
    if (!window.rive || !file) {
      if (window.FloatingRiveBridge) window.FloatingRiveBridge.onError('Rive Web runtime unavailable');
      return;
    }
    resize();
    try {
      riveInst = new window.rive.Rive({
        src: 'https://appassets.androidplatform.net/rig_pack/' + encodeURIComponent(file),
        canvas: canvas, autoplay: !isPaused,
        layout: new window.rive.Layout({fit: window.rive.Fit.Contain, alignment: window.rive.Alignment.Center}),
        onLoad: function(){
          if (isDestroyed) { window.destroyRive(); return; }
          resize();
          var sms = riveInst.stateMachineNames || [];
          if (sms.length) {
            riveInst.play(sms[0]);
            inputs = riveInst.stateMachineInputs(sms[0]) || [];
            if (isPaused && riveInst.pause) riveInst.pause();
          }
        },
        onLoadError: function(err){
          if (window.FloatingRiveBridge) window.FloatingRiveBridge.onError(String(err || 'Unable to decode .riv'));
        }
      });
    } catch(e) {
      if (window.FloatingRiveBridge) window.FloatingRiveBridge.onError(String(e));
    }
  }
  var s = document.createElement('script');
  s.src = 'https://unpkg.com/@rive-app/canvas@2.24.0';
  s.crossOrigin = 'anonymous';
  s.onload = start;
  s.onerror = function(){
    if (window.FloatingRiveBridge) window.FloatingRiveBridge.onError('Offline Rive runtime unavailable');
  };
  document.head.appendChild(s);
})();
</script></body></html>"""
