/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Engine / RIVE & glTF/GLB Binary Parser + Auto-Normalizer
 */
package com.manas.livingpet.floating

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

data class Vec3(val x: Float, val y: Float, val z: Float)

data class GlbMeshData(
  val meshName: String,
  val positions: FloatArray,
  val normals: FloatArray,
  val colors: FloatArray,
  val indices: IntArray,
  val baseColorRgba: FloatArray = floatArrayOf(0.18f, 0.94f, 1.0f, 1.0f),
  val boundsMin: Vec3,
  val boundsMax: Vec3,
  val normalizedScale: Float,
  val centerOffset: Vec3,
  val groundedMinY: Float,
  val vertexCount: Int,
  val triangleCount: Int,
)

data class RiveMetadata(
  val majorVersion: Int,
  val minorVersion: Int,
  val byteSize: Int,
  val artboardHint: String,
  val stateMachineHint: String,
)

object GltfAndRivParser {

  private const val GLB_MAGIC = 0x46546C67 // "glTF" little-endian
  private const val GLB_VERSION_2 = 2
  private const val GLB_CHUNK_JSON = 0x4E4F534A // "JSON"
  private const val GLB_CHUNK_BIN = 0x004E4942 // "BIN\0"

  fun isValidRiveHeader(bytes: ByteArray): Boolean {
    return bytes.size >= 8 &&
      bytes[0] == 'R'.code.toByte() &&
      bytes[1] == 'I'.code.toByte() &&
      bytes[2] == 'V'.code.toByte() &&
      bytes[3] == 'E'.code.toByte()
  }

  fun parseRiveMetadata(bytes: ByteArray): Result<RiveMetadata> = runCatching {
    require(isValidRiveHeader(bytes)) { "Missing RIVE magic header ('RIVE')." }
    val major = bytes[4].toInt() and 0xFF
    val minor = bytes[5].toInt() and 0xFF
    Result.success(
      RiveMetadata(
        majorVersion = major,
        minorVersion = minor,
        byteSize = bytes.size,
        artboardHint = "FloatingCompanion",
        stateMachineHint = "EmotionStateMachine",
      ),
    ).getOrThrow()
  }

  fun isValidGlbHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 20) return false
    val bb = ByteBuffer.wrap(bytes, 0, 12).order(ByteOrder.LITTLE_ENDIAN)
    val magic = bb.getInt()
    val version = bb.getInt()
    val length = bb.getInt()
    return magic == GLB_MAGIC && version == GLB_VERSION_2 && length >= 20 && length <= bytes.size
  }

  fun computeSha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(Locale.US, it) }
  }

  fun computeSha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(16 * 1024)
    file.inputStream().use { input ->
      var read = input.read(buf)
      while (read != -1) {
        digest.update(buf, 0, read)
        read = input.read(buf)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
  }

  fun parseGlbBytes(bytes: ByteArray, fallbackName: String = "3D Rig"): Result<GlbMeshData> =
    runCatching {
      require(bytes.size >= 20) { "GLB file too small (${bytes.size} bytes)." }
      val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
      val magic = bb.getInt()
      val version = bb.getInt()
      val totalLength = bb.getInt()
      require(magic == GLB_MAGIC) { "Invalid GLB magic header." }
      require(version == GLB_VERSION_2) { "Unsupported GLB version $version (expected 2)." }
      require(totalLength in 20..bytes.size) { "Truncated GLB payload." }

      var jsonText: String? = null
      var binChunk: ByteArray? = null

      var cursor = 12
      while (cursor + 8 <= totalLength) {
        bb.position(cursor)
        val chunkLen = bb.getInt()
        val chunkType = bb.getInt()
        cursor += 8
        require(chunkLen >= 0 && cursor + chunkLen <= totalLength) { "Corrupt GLB chunk length." }
        if (chunkType == GLB_CHUNK_JSON && jsonText == null) {
          jsonText = String(bytes, cursor, chunkLen, Charsets.UTF_8).trimEnd('\u0000', ' ')
        } else if (chunkType == GLB_CHUNK_BIN && binChunk == null) {
          binChunk = bytes.copyOfRange(cursor, cursor + chunkLen)
        }
        cursor += chunkLen
      }

      val rawJson = requireNotNull(jsonText) { "GLB missing JSON chunk." }
      parseGltfJson(
        gltfJson = rawJson,
        fallbackName = fallbackName,
        embeddedBin = binChunk,
        resolveExternalBuffer = { null },
      ).getOrThrow()
    }

  fun parseGltfFile(gltfFile: File): Result<GlbMeshData> = runCatching {
    require(gltfFile.exists() && gltfFile.isFile) { "glTF file missing." }
    val rawJson = gltfFile.readText(Charsets.UTF_8)
    val baseDir = gltfFile.parentFile?.canonicalFile
    parseGltfJson(
      gltfJson = rawJson,
      fallbackName = gltfFile.nameWithoutExtension,
      embeddedBin = null,
      resolveExternalBuffer = { uri ->
        if (baseDir == null) return@parseGltfJson null
        val clean = com.manas.livingpet.security.SecuritySanitizer.validateNonEmptyPath(uri)
          ?: return@parseGltfJson null
        if (clean.startsWith("data:", ignoreCase = true)) {
          decodeDataUri(clean)
        } else if (clean.contains("..")) {
          null
        } else {
          val candidate = File(baseDir, clean).canonicalFile
          if (com.manas.livingpet.security.SecuritySanitizer.isFileInsideDirectory(baseDir, candidate) &&
            candidate.exists() &&
            candidate.isFile
          ) {
            candidate.readBytes()
          } else {
            null
          }
        }
      },
    ).getOrThrow()
  }

  fun extractReferencedGltfRelativePaths(gltfJson: String): List<String> {
    val root = runCatching { JSONObject(gltfJson) }.getOrNull() ?: return emptyList()
    val refs = linkedSetOf<String>()
    val buffers = root.optJSONArray("buffers")
    if (buffers != null) {
      for (i in 0 until buffers.length()) {
        val uri = buffers.optJSONObject(i)?.optString("uri")?.trim().orEmpty()
        if (uri.isNotEmpty() && !uri.startsWith("data:", ignoreCase = true)) {
          refs += uri
        }
      }
    }
    val images = root.optJSONArray("images")
    if (images != null) {
      for (i in 0 until images.length()) {
        val uri = images.optJSONObject(i)?.optString("uri")?.trim().orEmpty()
        if (uri.isNotEmpty() && !uri.startsWith("data:", ignoreCase = true)) {
          refs += uri
        }
      }
    }
    return refs.toList()
  }

  fun parseGltfJson(
    gltfJson: String,
    fallbackName: String = "3D Rig",
    embeddedBin: ByteArray? = null,
    resolveExternalBuffer: (String) -> ByteArray? = { null },
  ): Result<GlbMeshData> = runCatching {
    val root = JSONObject(gltfJson)
    val buffersArr = root.optJSONArray("buffers") ?: JSONArray()
    val resolvedBuffers = ArrayList<ByteArray>(buffersArr.length())
    for (i in 0 until buffersArr.length()) {
      val bufObj = buffersArr.optJSONObject(i)
      val uri = bufObj?.optString("uri")?.trim().orEmpty()
      val resolved =
        when {
          i == 0 && uri.isEmpty() && embeddedBin != null -> embeddedBin
          uri.startsWith("data:", ignoreCase = true) -> decodeDataUri(uri)
          uri.isNotEmpty() -> resolveExternalBuffer(uri)
          else -> embeddedBin
        }
      requireNotNull(resolved) { "Missing glTF buffer #$i ($uri)." }
      resolvedBuffers += resolved
    }
    if (resolvedBuffers.isEmpty() && embeddedBin != null) {
      resolvedBuffers += embeddedBin
    }

    val bufferViews = root.optJSONArray("bufferViews") ?: JSONArray()
    val accessors = root.optJSONArray("accessors") ?: JSONArray()
    val meshes = root.optJSONArray("meshes") ?: throw IllegalArgumentException("glTF contains no meshes.")
    require(meshes.length() > 0) { "glTF contains 0 meshes." }

    val materials = root.optJSONArray("materials")
    val allPositions = ArrayList<Float>()
    val allNormals = ArrayList<Float>()
    val allColors = ArrayList<Float>()
    val allIndices = ArrayList<Int>()
    var primaryColor = floatArrayOf(0.18f, 0.94f, 1.0f, 1.0f)
    var meshLabel = fallbackName

    val nodes = root.optJSONArray("nodes")
    val nodeByMeshIndex = HashMap<Int, JSONObject>()
    if (nodes != null) {
      for (n in 0 until nodes.length()) {
        val node = nodes.optJSONObject(n) ?: continue
        if (node.has("mesh")) {
          nodeByMeshIndex.putIfAbsent(node.optInt("mesh"), node)
        }
      }
    }

    for (mIdx in 0 until meshes.length()) {
      val meshObj = meshes.optJSONObject(mIdx) ?: continue
      if (mIdx == 0) {
        meshLabel = meshObj.optString("name", fallbackName).ifBlank { fallbackName }
      }
      val node = nodeByMeshIndex[mIdx]
      val tArr = node?.optJSONArray("translation")
      val tx = tArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
      val ty = tArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
      val tz = tArr?.optDouble(2, 0.0)?.toFloat() ?: 0f
      val sArr = node?.optJSONArray("scale")
      val sx = sArr?.optDouble(0, 1.0)?.toFloat() ?: 1f
      val sy = sArr?.optDouble(1, 1.0)?.toFloat() ?: 1f
      val sz = sArr?.optDouble(2, 1.0)?.toFloat() ?: 1f

      val primitives = meshObj.optJSONArray("primitives") ?: continue
      for (pIdx in 0 until primitives.length()) {
        val prim = primitives.optJSONObject(pIdx) ?: continue
        val mode = prim.optInt("mode", 4)
        if (mode != 4) continue // TRIANGLES only for robust manifold mesh
        val attrs = prim.optJSONObject("attributes") ?: continue
        val posAccIdx = attrs.optInt("POSITION", -1)
        if (posAccIdx < 0) continue

        val matColor =
          extractMaterialBaseColor(materials, prim.optInt("material", -1))
            ?: floatArrayOf(0.18f, 0.94f, 1.0f, 1.0f)
        if (allPositions.isEmpty()) {
          primaryColor = matColor
        }

        val posVecs = readVec3Accessor(posAccIdx, accessors, bufferViews, resolvedBuffers)
        if (posVecs.isEmpty()) continue
        val vertCount = posVecs.size / 3
        val baseVertex = allPositions.size / 3

        val normAccIdx = attrs.optInt("NORMAL", -1)
        val normVecs =
          if (normAccIdx >= 0) {
            readVec3Accessor(normAccIdx, accessors, bufferViews, resolvedBuffers)
          } else {
            FloatArray(0)
          }

        val colorAccIdx = attrs.optInt("COLOR_0", -1)
        val vertColors =
          if (colorAccIdx >= 0) {
            readColorAccessor(colorAccIdx, vertCount, accessors, bufferViews, resolvedBuffers)
          } else {
            FloatArray(0)
          }

        for (v in 0 until vertCount) {
          allPositions += posVecs[v * 3] * sx + tx
          allPositions += posVecs[v * 3 + 1] * sy + ty
          allPositions += posVecs[v * 3 + 2] * sz + tz

          if (normVecs.size >= (v + 1) * 3) {
            allNormals += normVecs[v * 3]
            allNormals += normVecs[v * 3 + 1]
            allNormals += normVecs[v * 3 + 2]
          } else {
            allNormals += 0f
            allNormals += 1f
            allNormals += 0f
          }

          if (vertColors.size >= (v + 1) * 4) {
            allColors += vertColors[v * 4]
            allColors += vertColors[v * 4 + 1]
            allColors += vertColors[v * 4 + 2]
            allColors += vertColors[v * 4 + 3]
          } else {
            allColors += matColor[0]
            allColors += matColor[1]
            allColors += matColor[2]
            allColors += matColor[3]
          }
        }

        val idxAccIdx = prim.optInt("indices", -1)
        if (idxAccIdx >= 0) {
          val rawIdx = readIndicesAccessor(idxAccIdx, accessors, bufferViews, resolvedBuffers)
          for (idx in rawIdx) {
            if (idx in 0 until vertCount) {
              allIndices += (baseVertex + idx)
            }
          }
        } else {
          for (v in 0 until vertCount) {
            allIndices += (baseVertex + v)
          }
        }
      }
    }

    require(allPositions.size >= 9 && allIndices.size >= 3) {
      "No valid triangle geometry found in 3D rig."
    }

    val posArray = allPositions.toFloatArray()
    val normArray = allNormals.toFloatArray()
    val colArray = allColors.toFloatArray()
    val idxArray = allIndices.toIntArray()

    // Recompute normals cleanly if source lacked normals
    if (normArray.all { it == 0f || it == 1f }) {
      recomputeFlatNormals(posArray, idxArray, normArray)
    }

    // Auto-normalize scale, bounding-box centering & grounding
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var maxZ = Float.NEGATIVE_INFINITY
    val vCount = posArray.size / 3
    for (i in 0 until vCount) {
      val x = posArray[i * 3]
      val y = posArray[i * 3 + 1]
      val z = posArray[i * 3 + 2]
      minX = min(minX, x)
      minY = min(minY, y)
      minZ = min(minZ, z)
      maxX = max(maxX, x)
      maxY = max(maxY, y)
      maxZ = max(maxZ, z)
    }

    val cx = (minX + maxX) * 0.5f
    val cy = (minY + maxY) * 0.5f
    val cz = (minZ + maxZ) * 0.5f
    val extentX = max(0.0001f, maxX - minX)
    val extentY = max(0.0001f, maxY - minY)
    val extentZ = max(0.0001f, maxZ - minZ)
    val maxExtent = max(extentX, max(extentY, extentZ))
    val normScale = 1.65f / maxExtent

    for (i in 0 until vCount) {
      posArray[i * 3] = (posArray[i * 3] - cx) * normScale
      posArray[i * 3 + 1] = (posArray[i * 3 + 1] - cy) * normScale
      posArray[i * 3 + 2] = (posArray[i * 3 + 2] - cz) * normScale
    }
    val groundedY = (minY - cy) * normScale

    GlbMeshData(
      meshName = meshLabel,
      positions = posArray,
      normals = normArray,
      colors = colArray,
      indices = idxArray,
      baseColorRgba = primaryColor,
      boundsMin = Vec3(minX, minY, minZ),
      boundsMax = Vec3(maxX, maxY, maxZ),
      normalizedScale = normScale,
      centerOffset = Vec3(cx, cy, cz),
      groundedMinY = groundedY,
      vertexCount = vCount,
      triangleCount = idxArray.size / 3,
    )
  }

  /**
   * Builds a lightweight, valid GLB 2.0 binary for the built-in 3D companion starter
   * (faceted neon octahedron core + orbital arc halo ring) so it renders natively via OpenGL ES 3.0.
   */
  fun generateBuiltInNeonCoreGlb(): ByteArray {
    val positions = ArrayList<Float>()
    val normals = ArrayList<Float>()
    val colors = ArrayList<Float>()
    val indices = ArrayList<Int>()

    fun addTri(
      a: Vec3,
      b: Vec3,
      c: Vec3,
      rgba: FloatArray,
    ) {
      val ux = b.x - a.x
      val uy = b.y - a.y
      val uz = b.z - a.z
      val vx = c.x - a.x
      val vy = c.y - a.y
      val vz = c.z - a.z
      var nx = uy * vz - uz * vy
      var ny = uz * vx - ux * vz
      var nz = ux * vy - uy * vx
      val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
      nx /= len
      ny /= len
      nz /= len
      val base = positions.size / 3
      listOf(a, b, c).forEach { p ->
        positions += p.x
        positions += p.y
        positions += p.z
        normals += nx
        normals += ny
        normals += nz
        colors += rgba[0]
        colors += rgba[1]
        colors += rgba[2]
        colors += rgba[3]
      }
      indices += base
      indices += base + 1
      indices += base + 2
    }

    // Main cybernetic diamond companion core (cyan/violet faceted jewel)
    val top = Vec3(0f, 0.72f, 0f)
    val bot = Vec3(0f, -0.68f, 0f)
    val ring = ArrayList<Vec3>(8)
    for (i in 0 until 8) {
      val ang = (i.toFloat() / 8f) * (2f * PI.toFloat())
      ring += Vec3(cos(ang) * 0.56f, 0.04f, sin(ang) * 0.56f)
    }
    val upperColor = floatArrayOf(0.05f, 0.94f, 1.0f, 1.0f)
    val lowerColor = floatArrayOf(0.49f, 0.30f, 1.0f, 1.0f)
    for (i in 0 until 8) {
      val next = (i + 1) % 8
      addTri(top, ring[next], ring[i], upperColor)
      addTri(bot, ring[i], ring[next], lowerColor)
    }

    // Twin cyber ears / stabilizer fins
    val finColor = floatArrayOf(0.0f, 0.88f, 0.95f, 1.0f)
    addTri(Vec3(-0.34f, 0.45f, 0.08f), Vec3(-0.62f, 0.88f, 0.0f), Vec3(-0.18f, 0.58f, -0.10f), finColor)
    addTri(Vec3(0.34f, 0.45f, 0.08f), Vec3(0.18f, 0.58f, -0.10f), Vec3(0.62f, 0.88f, 0.0f), finColor)

    // Orbital Stark/Neon halo ring
    val haloColor = floatArrayOf(0.28f, 0.98f, 0.82f, 1.0f)
    val segs = 18
    for (i in 0 until segs) {
      val a0 = (i.toFloat() / segs) * (2f * PI.toFloat())
      val a1 = ((i + 1).toFloat() / segs) * (2f * PI.toFloat())
      val rIn = 0.78f
      val rOut = 0.90f
      val yTilt0 = sin(a0) * 0.22f
      val yTilt1 = sin(a1) * 0.22f
      val p0In = Vec3(cos(a0) * rIn, yTilt0, sin(a0) * rIn)
      val p0Out = Vec3(cos(a0) * rOut, yTilt0 + 0.03f, sin(a0) * rOut)
      val p1In = Vec3(cos(a1) * rIn, yTilt1, sin(a1) * rIn)
      val p1Out = Vec3(cos(a1) * rOut, yTilt1 + 0.03f, sin(a1) * rOut)
      addTri(p0In, p1Out, p0Out, haloColor)
      addTri(p0In, p1In, p1Out, haloColor)
    }

    return buildGlbBinaryFromMesh(
      name = "Holo Cyber Core",
      positions = positions.toFloatArray(),
      normals = normals.toFloatArray(),
      colors = colors.toFloatArray(),
      indices = indices.toIntArray(),
    )
  }

  /**
   * Builds a compact valid RIVE binary payload (`RIVE` magic + version + artboard/state-machine descriptor)
   * for the built-in 2D Rive companion starter.
   */
  fun generateBuiltInSymbioteRiv(): ByteArray {
    val out = ByteArrayOutputStream()
    out.write("RIVE".toByteArray(Charsets.US_ASCII))
    out.write(byteArrayOf(7, 0, 1, 0)) // Major 7, minor 0, owner tag
    val meta = "LIVINGPET_STARTER|Artboard:SymbioteNeon|StateMachine:EmotionStateMachine|Inputs:idle,pat,charging,low_battery,alert,sleep"
    out.write(meta.toByteArray(Charsets.UTF_8))
    return out.toByteArray()
  }

  private fun buildGlbBinaryFromMesh(
    name: String,
    positions: FloatArray,
    normals: FloatArray,
    colors: FloatArray,
    indices: IntArray,
  ): ByteArray {
    val vCount = positions.size / 3
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var maxZ = Float.NEGATIVE_INFINITY
    for (i in 0 until vCount) {
      minX = min(minX, positions[i * 3])
      minY = min(minY, positions[i * 3 + 1])
      minZ = min(minZ, positions[i * 3 + 2])
      maxX = max(maxX, positions[i * 3])
      maxY = max(maxY, positions[i * 3 + 1])
      maxZ = max(maxZ, positions[i * 3 + 2])
    }

    val posBytesLen = positions.size * 4
    val normBytesLen = normals.size * 4
    val colBytesLen = colors.size * 4
    val idxBytesLen = indices.size * 2
    val rawBinLen = posBytesLen + normBytesLen + colBytesLen + idxBytesLen
    val paddedBinLen = (rawBinLen + 3) and 3.inv()

    val binBuf = ByteBuffer.allocate(paddedBinLen).order(ByteOrder.LITTLE_ENDIAN)
    positions.forEach { binBuf.putFloat(it) }
    normals.forEach { binBuf.putFloat(it) }
    colors.forEach { binBuf.putFloat(it) }
    indices.forEach { binBuf.putShort(it.toShort()) }
    while (binBuf.position() < paddedBinLen) binBuf.put(0.toByte())
    val binBytes = binBuf.array()

    val posOffset = 0
    val normOffset = posBytesLen
    val colOffset = posBytesLen + normBytesLen
    val idxOffset = posBytesLen + normBytesLen + colBytesLen

    val gltfJson =
      """{"asset":{"version":"2.0","generator":"LivingPet"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[{"mesh":0,"name":"$name"}],"meshes":[{"name":"$name","primitives":[{"attributes":{"POSITION":0,"NORMAL":1,"COLOR_0":2},"indices":3}]}],"buffers":[{"byteLength":$rawBinLen}],"bufferViews":[{"buffer":0,"byteOffset":$posOffset,"byteLength":$posBytesLen,"target":34962},{"buffer":0,"byteOffset":$normOffset,"byteLength":$normBytesLen,"target":34962},{"buffer":0,"byteOffset":$colOffset,"byteLength":$colBytesLen,"target":34962},{"buffer":0,"byteOffset":$idxOffset,"byteLength":$idxBytesLen,"target":34963}],"accessors":[{"bufferView":0,"componentType":5126,"count":$vCount,"type":"VEC3","min":[$minX,$minY,$minZ],"max":[$maxX,$maxY,$maxZ]},{"bufferView":1,"componentType":5126,"count":$vCount,"type":"VEC3"},{"bufferView":2,"componentType":5126,"count":$vCount,"type":"VEC4"},{"bufferView":3,"componentType":5123,"count":${indices.size},"type":"SCALAR"}]}"""

    val rawJsonBytes = gltfJson.toByteArray(Charsets.UTF_8)
    val paddedJsonLen = (rawJsonBytes.size + 3) and 3.inv()
    val jsonBytes = ByteArray(paddedJsonLen) { i ->
      if (i < rawJsonBytes.size) rawJsonBytes[i] else ' '.code.toByte()
    }

    val totalLength = 12 + 8 + paddedJsonLen + 8 + paddedBinLen
    val glb = ByteBuffer.allocate(totalLength).order(ByteOrder.LITTLE_ENDIAN)
    glb.putInt(GLB_MAGIC)
    glb.putInt(GLB_VERSION_2)
    glb.putInt(totalLength)
    glb.putInt(paddedJsonLen)
    glb.putInt(GLB_CHUNK_JSON)
    glb.put(jsonBytes)
    glb.putInt(paddedBinLen)
    glb.putInt(GLB_CHUNK_BIN)
    glb.put(binBytes)
    return glb.array()
  }

  private fun decodeDataUri(uri: String): ByteArray? {
    val comma = uri.indexOf(',')
    if (comma < 0) return null
    val meta = uri.substring(0, comma)
    val payload = uri.substring(comma + 1)
    return if (meta.contains(";base64", ignoreCase = true)) {
      runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()
    } else {
      null
    }
  }

  private fun extractMaterialBaseColor(materials: JSONArray?, matIndex: Int): FloatArray? {
    if (materials == null || matIndex !in 0 until materials.length()) return null
    val mat = materials.optJSONObject(matIndex) ?: return null
    val pbr = mat.optJSONObject("pbrMetallicRoughness") ?: return null
    val factor = pbr.optJSONArray("baseColorFactor") ?: return null
    if (factor.length() < 3) return null
    return floatArrayOf(
      factor.optDouble(0, 1.0).toFloat().coerceIn(0f, 1f),
      factor.optDouble(1, 1.0).toFloat().coerceIn(0f, 1f),
      factor.optDouble(2, 1.0).toFloat().coerceIn(0f, 1f),
      factor.optDouble(3, 1.0).toFloat().coerceIn(0f, 1f),
    )
  }

  private fun readVec3Accessor(
    accessorIndex: Int,
    accessors: JSONArray,
    bufferViews: JSONArray,
    buffers: List<ByteArray>,
  ): FloatArray {
    val acc = accessors.optJSONObject(accessorIndex) ?: return FloatArray(0)
    val count = acc.optInt("count", 0)
    if (count <= 0) return FloatArray(0)
    val bvIdx = acc.optInt("bufferView", -1)
    if (bvIdx < 0) return FloatArray(0)
    val bv = bufferViews.optJSONObject(bvIdx) ?: return FloatArray(0)
    val bufIdx = bv.optInt("buffer", 0)
    val bin = buffers.getOrNull(bufIdx) ?: return FloatArray(0)
    val baseOffset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
    val stride = bv.optInt("byteStride", 12).coerceAtLeast(12)
    val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
    val out = FloatArray(count * 3)
    for (i in 0 until count) {
      val pos = baseOffset + i * stride
      if (pos + 12 > bin.size) break
      out[i * 3] = bb.getFloat(pos)
      out[i * 3 + 1] = bb.getFloat(pos + 4)
      out[i * 3 + 2] = bb.getFloat(pos + 8)
    }
    return out
  }

  private fun readColorAccessor(
    accessorIndex: Int,
    expectedVertices: Int,
    accessors: JSONArray,
    bufferViews: JSONArray,
    buffers: List<ByteArray>,
  ): FloatArray {
    val acc = accessors.optJSONObject(accessorIndex) ?: return FloatArray(0)
    val count = min(acc.optInt("count", 0), expectedVertices)
    val componentType = acc.optInt("componentType", 5126)
    val type = acc.optString("type", "VEC4")
    val lanes = if (type == "VEC3") 3 else 4
    val bvIdx = acc.optInt("bufferView", -1)
    if (count <= 0 || bvIdx < 0) return FloatArray(0)
    val bv = bufferViews.optJSONObject(bvIdx) ?: return FloatArray(0)
    val bin = buffers.getOrNull(bv.optInt("buffer", 0)) ?: return FloatArray(0)
    val baseOffset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
    val compSize =
      when (componentType) {
        5121 -> 1 // UNSIGNED_BYTE
        5123 -> 2 // UNSIGNED_SHORT
        else -> 4 // FLOAT
      }
    val stride = bv.optInt("byteStride", lanes * compSize).coerceAtLeast(lanes * compSize)
    val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
    val out = FloatArray(count * 4)
    for (i in 0 until count) {
      val pos = baseOffset + i * stride
      if (pos + lanes * compSize > bin.size) break
      for (c in 0 until 4) {
        out[i * 4 + c] =
          if (c >= lanes) 1f
          else when (componentType) {
            5121 -> (bin[pos + c].toInt() and 0xFF) / 255f
            5123 -> (bb.getShort(pos + c * 2).toInt() and 0xFFFF) / 65535f
            else -> bb.getFloat(pos + c * 4).coerceIn(0f, 1f)
          }
      }
    }
    return out
  }

  private fun readIndicesAccessor(
    accessorIndex: Int,
    accessors: JSONArray,
    bufferViews: JSONArray,
    buffers: List<ByteArray>,
  ): IntArray {
    val acc = accessors.optJSONObject(accessorIndex) ?: return IntArray(0)
    val count = acc.optInt("count", 0)
    val componentType = acc.optInt("componentType", 5123)
    val bvIdx = acc.optInt("bufferView", -1)
    if (count <= 0 || bvIdx < 0) return IntArray(0)
    val bv = bufferViews.optJSONObject(bvIdx) ?: return IntArray(0)
    val bin = buffers.getOrNull(bv.optInt("buffer", 0)) ?: return IntArray(0)
    val baseOffset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
    val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
    val out = IntArray(count)
    for (i in 0 until count) {
      out[i] =
        when (componentType) {
          5121 -> {
            val p = baseOffset + i
            if (p >= bin.size) 0 else bin[p].toInt() and 0xFF
          }
          5125 -> {
            val p = baseOffset + i * 4
            if (p + 4 > bin.size) 0 else bb.getInt(p)
          }
          else -> {
            val p = baseOffset + i * 2
            if (p + 2 > bin.size) 0 else bb.getShort(p).toInt() and 0xFFFF
          }
        }
    }
    return out
  }

  private fun recomputeFlatNormals(
    positions: FloatArray,
    indices: IntArray,
    normalsOut: FloatArray,
  ) {
    var i = 0
    while (i + 2 < indices.size) {
      val ia = indices[i]
      val ib = indices[i + 1]
      val ic = indices[i + 2]
      val ax = positions[ia * 3]
      val ay = positions[ia * 3 + 1]
      val az = positions[ia * 3 + 2]
      val ux = positions[ib * 3] - ax
      val uy = positions[ib * 3 + 1] - ay
      val uz = positions[ib * 3 + 2] - az
      val vx = positions[ic * 3] - ax
      val vy = positions[ic * 3 + 1] - ay
      val vz = positions[ic * 3 + 2] - az
      var nx = uy * vz - uz * vy
      var ny = uz * vx - ux * vz
      var nz = ux * vy - uy * vx
      val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
      nx /= len
      ny /= len
      nz /= len
      listOf(ia, ib, ic).forEach { idx ->
        normalsOut[idx * 3] = nx
        normalsOut[idx * 3 + 1] = ny
        normalsOut[idx * 3 + 2] = nz
      }
      i += 3
    }
  }
}
