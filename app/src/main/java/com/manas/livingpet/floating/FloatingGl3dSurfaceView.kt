/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / OpenGL ES 3.0 Translucent 3D Renderer
 */
package com.manas.livingpet.floating

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.EGL14
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.SurfaceHolder
import androidx.annotation.VisibleForTesting
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Lightweight OpenGL ES 3.0 translucent surface renderer for auto-normalized GLB / glTF 3D character rigs.
 * Supports frame-paced RENDERMODE_WHEN_DIRTY driven by [Choreographer] + thermal/battery FPS pacer.
 * Guards every GL call with active EGL context/surface checks and lifecycle pause/destroy teardown.
 */
class FloatingGl3dSurfaceView(
  context: Context,
  zOrderOnTopForOverlay: Boolean = true,
  private val onRenderError: (String) -> Unit = {},
) : GLSurfaceView(context) {

  private val renderer: Glb3dRenderer

  @Volatile private var isPausedState: Boolean = false
  @Volatile private var isSurfaceReady: Boolean = false
  @Volatile private var isReleasedState: Boolean = false

  init {
    setEGLContextClientVersion(3)
    setEGLConfigChooser(8, 8, 8, 8, 16, 0)
    holder.setFormat(PixelFormat.TRANSLUCENT)
    if (zOrderOnTopForOverlay) {
      setZOrderOnTop(true)
    } else {
      setZOrderMediaOverlay(true)
    }
    renderer = Glb3dRenderer(onRenderError = onRenderError)
    setRenderer(renderer)
    renderMode = RENDERMODE_WHEN_DIRTY
  }

  override fun onResume() {
    if (isReleasedState) return
    isPausedState = false
    super.onResume()
  }

  override fun onPause() {
    isPausedState = true
    super.onPause()
  }

  override fun surfaceCreated(holder: SurfaceHolder) {
    super.surfaceCreated(holder)
    if (!isReleasedState) {
      isSurfaceReady = true
    }
  }

  override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
    if (!isReleasedState && w > 0 && h > 0) {
      isSurfaceReady = true
    }
    super.surfaceChanged(holder, format, w, h)
  }

  override fun surfaceDestroyed(holder: SurfaceHolder) {
    isSurfaceReady = false
    isPausedState = true
    renderer.clearPendingMesh()
    super.surfaceDestroyed(holder)
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    if (!isReleasedState && holder.surface?.isValid == true) {
      isSurfaceReady = true
    }
  }

  override fun onDetachedFromWindow() {
    isSurfaceReady = false
    isPausedState = true
    renderer.clearPendingMesh()
    super.onDetachedFromWindow()
  }

  fun setMesh(mesh: GlbMeshData) {
    if (isReleasedState) return
    renderer.setMesh(mesh)
    requestRenderIfActive()
  }

  fun updateBlend(
    blend: EmotionBlendOutput,
    rotationAngleDeg: Float,
    dimAlpha: Float = 1f,
  ) {
    if (isReleasedState || isPausedState || blend.isPaused) return
    renderer.updateState(blend = blend, yawDeg = rotationAngleDeg, dimAlpha = dimAlpha)
    requestRenderIfActive()
  }

  @VisibleForTesting
  internal fun requestRenderIfActive(): Boolean {
    if (isReleasedState || isPausedState || !isSurfaceReady || renderer.hasFailed()) {
      return false
    }
    if (!isAttachedToWindow && width <= 0 && height <= 0) {
      return false
    }
    requestRender()
    return true
  }

  fun releaseResources() {
    if (isReleasedState) return
    isReleasedState = true
    isPausedState = true
    isSurfaceReady = false
    renderer.clearPendingMesh()
    runCatching {
      queueEvent {
        renderer.releaseGl()
      }
    }
    super.onPause()
  }

  @VisibleForTesting
  internal fun isLifecyclePausedForTest(): Boolean = isPausedState

  @VisibleForTesting
  internal fun isReleasedForTest(): Boolean = isReleasedState

  @VisibleForTesting
  internal fun releaseGlDirectlyForTest(): Boolean = renderer.releaseGl()

  private class Glb3dRenderer(
    private val onRenderError: (String) -> Unit,
  ) : Renderer {

    @Volatile private var pendingMesh: GlbMeshData? = null
    @Volatile private var activeBlend: EmotionBlendOutput = EmotionBlendOutput()
    @Volatile private var activeYawDeg: Float = 0f
    @Volatile private var activeDimAlpha: Float = 1f
    @Volatile private var glFailed: Boolean = false

    private var programId: Int = 0
    private var vaoId: Int = 0
    private var vboPosId: Int = 0
    private var vboNormId: Int = 0
    private var vboColId: Int = 0
    private var eboId: Int = 0
    private var indexCount: Int = 0
    private var meshGroundedMinY: Float = -0.8f
    private var meshReady: Boolean = false

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    fun setMesh(mesh: GlbMeshData) {
      pendingMesh = mesh
    }

    fun clearPendingMesh() {
      pendingMesh = null
    }

    fun hasFailed(): Boolean = glFailed

    fun updateState(blend: EmotionBlendOutput, yawDeg: Float, dimAlpha: Float) {
      activeBlend = blend
      activeYawDeg = yawDeg
      activeDimAlpha = dimAlpha.coerceIn(0.25f, 1f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
      if (!hasValidEglContext()) return
      runCatching {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        val vs = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER_ES300)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_ES300)
        programId = GLES30.glCreateProgram()
        if (programId == 0) {
          GLES30.glDeleteShader(vs)
          GLES30.glDeleteShader(fs)
          throw IllegalStateException("glCreateProgram returned 0")
        }
        GLES30.glAttachShader(programId, vs)
        GLES30.glAttachShader(programId, fs)
        GLES30.glLinkProgram(programId)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
          val log = GLES30.glGetProgramInfoLog(programId)
          GLES30.glDeleteProgram(programId)
          programId = 0
          GLES30.glDeleteShader(vs)
          GLES30.glDeleteShader(fs)
          throw IllegalStateException("GL program link failed: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        glFailed = false
      }.onFailure { err ->
        glFailed = true
        onRenderError(err.message ?: "OpenGL ES 3.0 init failed")
      }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
      if (width <= 0 || height <= 0 || !hasValidEglContext()) return
      GLES30.glViewport(0, 0, width, height)
      val aspect = width.toFloat() / height.toFloat()
      Matrix.perspectiveM(projMatrix, 0, 38f, aspect, 0.25f, 25f)
      Matrix.setLookAtM(
        viewMatrix,
        0,
        0f,
        0.22f,
        2.95f,
        0f,
        0f,
        0f,
        0f,
        1f,
        0f,
      )
      Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
      if (!hasValidEglContext()) return
      GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
      if (glFailed || programId == 0) return

      val nextMesh = pendingMesh
      if (nextMesh != null) {
        pendingMesh = null
        uploadMeshBuffers(nextMesh)
      }
      if (!meshReady || indexCount <= 0) return

      val blend = activeBlend
      val vis = blend.visual

      Matrix.setIdentityM(modelMatrix, 0)
      // Auto-grounded vertical offset + subtle emotion bounce
      val groundingShift = (-0.75f - meshGroundedMinY).coerceIn(-0.4f, 0.4f) * 0.25f
      Matrix.translateM(modelMatrix, 0, 0f, groundingShift + blend.bobOffsetY, 0f)
      Matrix.rotateM(modelMatrix, 0, activeYawDeg, 0f, 1f, 0f)
      Matrix.rotateM(modelMatrix, 0, vis.tiltDegrees, 0f, 0f, 1f)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

      GLES30.glUseProgram(programId)
      val uMvp = GLES30.glGetUniformLocation(programId, "uMvp")
      val uModel = GLES30.glGetUniformLocation(programId, "uModel")
      val uRimColor = GLES30.glGetUniformLocation(programId, "uRimColor")
      val uRimIntensity = GLES30.glGetUniformLocation(programId, "uRimIntensity")
      val uDimAlpha = GLES30.glGetUniformLocation(programId, "uDimAlpha")

      GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
      GLES30.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
      GLES30.glUniform3f(uRimColor, vis.rimR, vis.rimG, vis.rimB)
      GLES30.glUniform1f(uRimIntensity, vis.rimIntensity)
      GLES30.glUniform1f(uDimAlpha, activeDimAlpha)

      GLES30.glBindVertexArray(vaoId)
      GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
      GLES30.glBindVertexArray(0)
    }

    private fun uploadMeshBuffers(mesh: GlbMeshData) {
      if (!hasValidEglContext()) return
      runCatching {
        releaseMeshBuffers()

        val vaos = IntArray(1)
        val bufs = IntArray(4)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(4, bufs, 0)
        vaoId = vaos[0]
        vboPosId = bufs[0]
        vboNormId = bufs[1]
        vboColId = bufs[2]
        eboId = bufs[3]

        val posBuf = toDirectFloatBuffer(mesh.positions)
        val normBuf = toDirectFloatBuffer(mesh.normals)
        val colBuf = toDirectFloatBuffer(mesh.colors)
        val idxBuf = toDirectIntBuffer(mesh.indices)

        GLES30.glBindVertexArray(vaoId)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboPosId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.positions.size * 4, posBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboNormId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.normals.size * 4, normBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 0, 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboColId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.colors.size * 4, colBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, 0, 0)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, eboId)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.indices.size * 4, idxBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindVertexArray(0)

        indexCount = mesh.indices.size
        meshGroundedMinY = mesh.groundedMinY
        meshReady = true
      }.onFailure { err ->
        meshReady = false
        onRenderError(err.message ?: "3D buffer upload failed")
      }
    }

    /**
     * Releases tracked GL object IDs safely. Only issues `glDelete*` when an EGL context is
     * actually current on the calling thread; otherwise resets IDs without touching `GLES30`.
     * @return true if GL delete calls were executed under a valid EGL context.
     */
    fun releaseGl(): Boolean {
      val hadContext = hasValidEglContext()
      releaseMeshBuffers(canCallGl = hadContext)
      if (programId != 0) {
        if (hadContext) {
          runCatching { GLES30.glDeleteProgram(programId) }
        }
        programId = 0
      }
      return hadContext
    }

    private fun releaseMeshBuffers(canCallGl: Boolean = hasValidEglContext()) {
      meshReady = false
      indexCount = 0
      if (vaoId != 0) {
        if (canCallGl) {
          runCatching { GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0) }
        }
        vaoId = 0
      }
      val nonZero = intArrayOf(vboPosId, vboNormId, vboColId, eboId).filter { it != 0 }.toIntArray()
      if (nonZero.isNotEmpty() && canCallGl) {
        runCatching { GLES30.glDeleteBuffers(nonZero.size, nonZero, 0) }
      }
      vboPosId = 0
      vboNormId = 0
      vboColId = 0
      eboId = 0
    }

    private fun compileShader(type: Int, src: String): Int {
      val shader = GLES30.glCreateShader(type)
      if (shader == 0) {
        throw IllegalStateException("glCreateShader($type) returned 0")
      }
      GLES30.glShaderSource(shader, src)
      GLES30.glCompileShader(shader)
      val status = IntArray(1)
      GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
      if (status[0] == 0) {
        val log = GLES30.glGetShaderInfoLog(shader)
        GLES30.glDeleteShader(shader)
        throw IllegalStateException("Shader compile failed: $log")
      }
      return shader
    }

    private fun toDirectFloatBuffer(data: FloatArray): FloatBuffer {
      return ByteBuffer.allocateDirect(data.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
          put(data)
          position(0)
        }
    }

    private fun toDirectIntBuffer(data: IntArray): IntBuffer {
      return ByteBuffer.allocateDirect(data.size * 4)
        .order(ByteOrder.nativeOrder())
        .asIntBuffer()
        .apply {
          put(data)
          position(0)
        }
    }
  }

  companion object {
    internal fun hasValidEglContext(): Boolean {
      return runCatching {
        val ctx = EGL14.eglGetCurrentContext()
        val drawSurf = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW)
        ctx != null &&
          ctx != EGL14.EGL_NO_CONTEXT &&
          drawSurf != null &&
          drawSurf != EGL14.EGL_NO_SURFACE
      }.getOrDefault(false)
    }

    private const val VERTEX_SHADER_ES300 = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec4 aColor;

uniform mat4 uMvp;
uniform mat4 uModel;

out vec3 vNormalWorld;
out vec3 vPosWorld;
out vec4 vColor;

void main() {
  vec4 worldPos = uModel * vec4(aPos, 1.0);
  vPosWorld = worldPos.xyz;
  vNormalWorld = normalize(mat3(uModel) * aNormal);
  vColor = aColor;
  gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    private const val FRAGMENT_SHADER_ES300 = """#version 300 es
precision mediump float;

in vec3 vNormalWorld;
in vec3 vPosWorld;
in vec4 vColor;

uniform vec3 uRimColor;
uniform float uRimIntensity;
uniform float uDimAlpha;

out vec4 fragColor;

void main() {
  vec3 N = normalize(vNormalWorld);
  vec3 V = normalize(vec3(0.0, 0.22, 2.95) - vPosWorld);
  vec3 L1 = normalize(vec3(0.6, 0.85, 0.9));
  vec3 L2 = normalize(vec3(-0.7, -0.2, 0.6));

  float keyDiff = max(dot(N, L1), 0.0) * 0.78;
  float fillDiff = max(dot(N, L2), 0.0) * 0.30;
  float ambient = 0.26;
  float fresnel = pow(clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0), 2.3) * uRimIntensity;

  vec3 baseRgb = vColor.rgb * (ambient + keyDiff + fillDiff);
  vec3 rimRgb = uRimColor * fresnel;
  vec3 finalRgb = clamp(baseRgb + rimRgb, 0.0, 1.0) * uDimAlpha;
  float alpha = clamp(vColor.a * (0.94 + fresnel * 0.06) * uDimAlpha, 0.0, 1.0);
  fragColor = vec4(finalRgb, alpha);
}
"""
  }
}
