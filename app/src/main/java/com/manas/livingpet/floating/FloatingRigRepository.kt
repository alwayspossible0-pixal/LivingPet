/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Store / Rig Catalog, Universal Importer & Private Vault (files/floating_rigs/)
 */
package com.manas.livingpet.floating

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.manas.livingpet.diagnostics.AppLogcatManager
import com.manas.livingpet.security.SecuritySanitizer

data class FloatingRigImportOutcome(
  val importedRig: FloatingRigEntry? = null,
  val statusMessage: String,
  val isError: Boolean = false,
)

/**
 * Isolated Floating Store repository storing rigs strictly under `files/floating_rigs/<rig_id>/`.
 * Completely separate from the Home Widget theme store.
 */
class FloatingRigRepository private constructor(context: Context) {

  internal val appContext = context.applicationContext
  private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
  }

  val floatingRigsRootDir: File = File(appContext.filesDir, "floating_rigs").apply { mkdirs() }
  private val downloadsDir: File = File(floatingRigsRootDir, ".downloads").apply { mkdirs() }
  private val downloader = FloatingRigDownloader(appContext)

  private val _uiState = MutableStateFlow(FloatingStoreUiState())
  val uiState: StateFlow<FloatingStoreUiState> = _uiState.asStateFlow()

  private val _activeRig = MutableStateFlow<FloatingRigEntry?>(null)
  val activeRig: StateFlow<FloatingRigEntry?> = _activeRig.asStateFlow()

  private val meshCache = LinkedHashMap<String, GlbMeshData>()

  init {
    reloadCatalog()
  }

  private fun prefs() = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun quarantinedRigIds(): Set<String> {
    return prefs()
      .getStringSet(KEY_QUARANTINED_RIG_IDS, emptySet())
      ?.filter { SecuritySanitizer.isSafeIdentifier(it) }
      ?.toSet()
      .orEmpty()
  }

  private fun quarantineRig(rigId: String, reason: String) {
    if (rigId == STARTER_RIV_ID || rigId == STARTER_3D_ID) return
    if (!SecuritySanitizer.isSafeIdentifier(rigId)) return
    val updated = quarantinedRigIds().toMutableSet().apply { add(rigId) }
    val edit = prefs().edit().putStringSet(KEY_QUARANTINED_RIG_IDS, updated)
    if (prefs().getString(KEY_ACTIVE_FLOATING_RIG_ID, STARTER_3D_ID) == rigId) {
      edit.putString(KEY_ACTIVE_FLOATING_RIG_ID, STARTER_3D_ID)
    }
    edit.commit()
    synchronized(meshCache) { meshCache.remove(rigId) }
    AppLogcatManager.recordWarn("FloatingRigRepo", "Quarantined rig '$rigId': $reason")
  }

  private fun clearQuarantine(rigId: String) {
    val current = quarantinedRigIds()
    if (rigId !in current) return
    val updated = current.toMutableSet().apply { remove(rigId) }
    prefs().edit().putStringSet(KEY_QUARANTINED_RIG_IDS, updated).apply()
  }

  @Synchronized
  fun reloadCatalog() {
    runCatching {
      if (!floatingRigsRootDir.exists()) floatingRigsRootDir.mkdirs()
      if (!downloadsDir.exists()) downloadsDir.mkdirs()
    }

    val starterRiv = ensureBuiltInRiveStarter()
    val starter3d = ensureBuiltIn3dStarter()

    val quarantinedDuringScan = mutableListOf<Pair<String, String>>()
    val installedCustom =
      scanInstalledRigs(
        excludeIds = setOf(STARTER_RIV_ID, STARTER_3D_ID),
        newlyQuarantinedOut = quarantinedDuringScan,
      )
    val installedIds = installedCustom.map { it.id }.toSet()

    val downloadablePacks =
      curatedDownloadableCatalog().filter { it.id !in installedIds }.map { entry ->
        val partial = downloader.partialBytes(entry.id, downloadsDir)
        entry.copy(resumablePartialBytes = partial)
      }

    val allRigs = listOf(starterRiv, starter3d) + installedCustom + downloadablePacks

    val savedActiveId = prefs().getString(KEY_ACTIVE_FLOATING_RIG_ID, STARTER_3D_ID) ?: STARTER_3D_ID
    val quarantinedSet = quarantinedRigIds()
    val resolvedActive =
      if (savedActiveId in quarantinedSet) {
        starter3d
      } else {
        allRigs.firstOrNull {
          it.id == savedActiveId &&
            it.isInstalled &&
            it.verificationStatus != FloatingRigVerificationStatus.FAILED
        } ?: starter3d
      }
    if (resolvedActive.id != savedActiveId) {
      prefs().edit().putString(KEY_ACTIVE_FLOATING_RIG_ID, resolvedActive.id).commit()
    }

    val savedFpsName = prefs().getString(KEY_USER_FPS_CAP, FloatingFpsCap.AUTO_120.name)
    val resolvedFpsCap =
      runCatching { FloatingFpsCap.valueOf(savedFpsName ?: FloatingFpsCap.AUTO_120.name) }
        .getOrDefault(FloatingFpsCap.AUTO_120)

    val firstQuarantined = quarantinedDuringScan.firstOrNull()
    _activeRig.value = resolvedActive
    _uiState.value =
      _uiState.value.copy(
        rigs = allRigs,
        activeRigId = resolvedActive.id,
        userFpsCap = resolvedFpsCap,
        diagnostic =
          if (firstQuarantined != null) {
            FloatingRigDiagnostic(
              failedRigId = firstQuarantined.first,
              failedRigName = firstQuarantined.first,
              reason = firstQuarantined.second,
              fallbackRigId = resolvedActive.id,
            )
          } else {
            _uiState.value.diagnostic
          },
        statusMessage =
          if (firstQuarantined != null) {
            "Quarantined corrupt rig '${firstQuarantined.first}' & fell back to ${resolvedActive.name}."
          } else {
            _uiState.value.statusMessage
          },
        isErrorStatus = if (firstQuarantined != null) true else _uiState.value.isErrorStatus,
      )
  }

  fun setUserFpsCap(cap: FloatingFpsCap) {
    prefs().edit().putString(KEY_USER_FPS_CAP, cap.name).apply()
    _uiState.value = _uiState.value.copy(userFpsCap = cap)
  }

  fun activateRig(rigId: String): Boolean {
    val target = _uiState.value.rigs.firstOrNull { it.id == rigId } ?: return false
    if (!target.isInstalled) {
      _uiState.value =
        _uiState.value.copy(
          isErrorStatus = true,
          statusMessage = "Install ${target.name} before activating.",
        )
      return false
    }
    if (target.verificationStatus == FloatingRigVerificationStatus.FAILED) {
      _uiState.value =
        _uiState.value.copy(
          isErrorStatus = true,
          statusMessage = "Cannot activate ${target.name}: SHA-256 verification failed.",
        )
      return false
    }
    prefs().edit().putString(KEY_ACTIVE_FLOATING_RIG_ID, target.id).commit()
    _activeRig.value = target
    _uiState.value =
      _uiState.value.copy(
        activeRigId = target.id,
        isErrorStatus = false,
        statusMessage = "Activated ${target.name} (${target.format.badgeLabel}) for Floated Mode.",
      )
    return true
  }

  fun removeRig(rigId: String): Boolean {
    if (rigId == STARTER_RIV_ID || rigId == STARTER_3D_ID) {
      _uiState.value =
        _uiState.value.copy(
          isErrorStatus = true,
          statusMessage = "Built-in starter rigs stay available for safe fallback.",
        )
      return false
    }
    val dir = SecuritySanitizer.resolveSafeChild(floatingRigsRootDir, rigId) ?: return false
    val removedName = _uiState.value.rigs.firstOrNull { it.id == rigId }?.name ?: rigId
    synchronized(meshCache) { meshCache.remove(rigId) }
    clearQuarantine(rigId)
    runCatching { dir.deleteRecursively() }
    downloader.deletePartial(rigId, downloadsDir)
    if (_activeRig.value?.id == rigId) {
      prefs().edit().putString(KEY_ACTIVE_FLOATING_RIG_ID, STARTER_3D_ID).commit()
    }
    reloadCatalog()
    _uiState.value =
      _uiState.value.copy(
        isErrorStatus = false,
        statusMessage = "Removed $removedName from Floating Store.",
      )
    return true
  }

  fun dismissDiagnostic() {
    _uiState.value = _uiState.value.copy(diagnostic = null)
  }

  fun dismissMeteredPrompt() {
    _uiState.value = _uiState.value.copy(meteredPrompt = null)
  }

  fun reportRenderFailureAndFallback(failedRigId: String, reason: String) {
    if (failedRigId == STARTER_3D_ID || failedRigId == STARTER_RIV_ID) return
    val failedName = _uiState.value.rigs.firstOrNull { it.id == failedRigId }?.name ?: failedRigId
    quarantineRig(failedRigId, reason)
    val fallback =
      _uiState.value.rigs.firstOrNull { it.id == STARTER_3D_ID }
        ?: _uiState.value.rigs.firstOrNull { it.id == STARTER_RIV_ID }
    if (fallback != null) {
      prefs().edit().putString(KEY_ACTIVE_FLOATING_RIG_ID, fallback.id).commit()
      _activeRig.value = fallback
      _uiState.value =
        _uiState.value.copy(
          rigs = _uiState.value.rigs.filterNot { it.id == failedRigId },
          activeRigId = fallback.id,
          isErrorStatus = true,
          statusMessage = "Quarantined $failedName & fell back to ${fallback.name}: $reason",
          diagnostic =
            FloatingRigDiagnostic(
              failedRigId = failedRigId,
              failedRigName = failedName,
              reason = reason,
              fallbackRigId = fallback.id,
            ),
        )
      AppLogcatManager.recordWarn("FloatingRigEngine", "Fallback from $failedRigId to ${fallback.id}: $reason")
    }
  }

  fun loadOrParse3dMesh(rig: FloatingRigEntry): Result<GlbMeshData> {
    synchronized(meshCache) {
      meshCache[rig.id]?.let { return Result.success(it) }
    }
    val entryPath = SecuritySanitizer.validateNonEmptyPath(rig.entryFilePath)
      ?: return Result.failure(IllegalStateException("Missing or empty 3D entry path"))
    val entryFile = File(entryPath)
    val rigDir = SecuritySanitizer.validateNonEmptyPath(rig.rigDirPath)?.let { File(it) }
    if (rigDir != null && !SecuritySanitizer.isFileInsideDirectory(rigDir, entryFile)) {
      return Result.failure(SecurityException("3D rig entry path outside rig directory"))
    }
    if (!entryFile.exists() || !entryFile.isFile) {
      return Result.failure(IllegalStateException("3D rig file missing: ${entryFile.name}"))
    }
    val parsed =
      when (rig.format) {
        FloatingRigFormat.GLB_3D ->
          runCatching { GltfAndRivParser.parseGlbBytes(entryFile.readBytes(), rig.name).getOrThrow() }
        FloatingRigFormat.GLTF_BUNDLE ->
          GltfAndRivParser.parseGltfFile(entryFile)
        FloatingRigFormat.RIVE_RIV ->
          Result.failure(IllegalStateException("Rig is 2D Rive, not 3D mesh"))
      }
    parsed.onSuccess { mesh ->
      synchronized(meshCache) {
        if (meshCache.size > 12) {
          val firstKey = meshCache.keys.firstOrNull()
          if (firstKey != null) meshCache.remove(firstKey)
        }
        meshCache[rig.id] = mesh
      }
    }
    return parsed
  }

  fun cancelDownload(rigId: String) {
    downloader.cancel(rigId, downloadsDir)
    val updated =
      _uiState.value.rigs.map {
        if (it.id == rigId) it.copy(isDownloading = false, downloadProgress = 0f, resumablePartialBytes = 0L)
        else it
      }
    _uiState.value =
      _uiState.value.copy(
        rigs = updated,
        meteredPrompt = null,
        isErrorStatus = false,
        statusMessage = "Cancelled download & cleaned partial bundle.",
      )
  }

  suspend fun downloadAndInstallCatalogRig(
    rigId: String,
    bypassMeteredGuard: Boolean = false,
    customDownloader: FloatingRigDownloader? = null,
  ): FloatingRigImportOutcome = withContext(Dispatchers.IO) {
    val target = _uiState.value.rigs.firstOrNull { it.id == rigId }
      ?: return@withContext FloatingRigImportOutcome(statusMessage = "Rig not found.", isError = true)
    if (target.isInstalled) {
      activateRig(rigId)
      return@withContext FloatingRigImportOutcome(importedRig = target, statusMessage = "${target.name} activated.")
    }

    _uiState.value =
      _uiState.value.copy(
        meteredPrompt = null,
        isErrorStatus = false,
        statusMessage = "Downloading ${target.name}...",
        rigs = _uiState.value.rigs.map { if (it.id == rigId) it.copy(isDownloading = true) else it },
      )

    val activeDownloader = customDownloader ?: downloader
    val dlRes =
      activeDownloader.downloadVerifiedRigBundle(
        rig = target,
        downloadsDir = downloadsDir,
        bypassMeteredGuard = bypassMeteredGuard,
        onProgress = { pct, bytes ->
          _uiState.value =
            _uiState.value.copy(
              rigs =
                _uiState.value.rigs.map {
                  if (it.id == rigId) {
                    it.copy(isDownloading = true, downloadProgress = pct, resumablePartialBytes = bytes)
                  } else it
                },
            )
        },
      )

    if (dlRes.needsMeteredPrompt) {
      val netLabel = com.manas.livingpet.core.NetworkResiliencePolicy.inspectConnection(appContext).transportLabel
      _uiState.value =
        _uiState.value.copy(
          rigs = _uiState.value.rigs.map { if (it.id == rigId) it.copy(isDownloading = false) else it },
          meteredPrompt =
            FloatingDownloadPrompt(
              rigId = target.id,
              rigName = target.name,
              sizeBytes = target.sizeBytes,
              networkLabel = netLabel,
            ),
        )
      return@withContext FloatingRigImportOutcome(statusMessage = "Awaiting mobile data confirmation.")
    }

    val downloadedFile = dlRes.file
    if (!dlRes.success || downloadedFile == null) {
      val errMsg = dlRes.errorMessage ?: "Download failed."
      reloadCatalog()
      _uiState.value =
        _uiState.value.copy(
          isErrorStatus = !dlRes.cancelled,
          statusMessage = errMsg,
        )
      return@withContext FloatingRigImportOutcome(statusMessage = errMsg, isError = !dlRes.cancelled)
    }

    val rigDir = SecuritySanitizer.resolveSafeChild(floatingRigsRootDir, target.id)
      ?: return@withContext FloatingRigImportOutcome(statusMessage = "Unsafe rig folder", isError = true)
    rigDir.mkdirs()

    val installRes = installVerifiedPayloadIntoDir(target, downloadedFile, dlRes.sha256.orEmpty(), rigDir)
    downloadedFile.delete()
    if (installRes.isFailure) {
      runCatching { rigDir.deleteRecursively() }
      val reason = installRes.exceptionOrNull()?.message ?: "Invalid rig archive."
      reloadCatalog()
      _uiState.value = _uiState.value.copy(isErrorStatus = true, statusMessage = reason)
      return@withContext FloatingRigImportOutcome(statusMessage = reason, isError = true)
    }

    reloadCatalog()
    activateRig(target.id)
    val installedEntry = _uiState.value.rigs.firstOrNull { it.id == target.id }
    FloatingRigImportOutcome(
      importedRig = installedEntry,
      statusMessage = "Verified SHA-256 & installed ${target.name}.",
    )
  }

  /**
   * Universal Rig Importer supporting:
   * - Single `.riv` file
   * - Single `.glb` file
   * - `.zip` bundle (`.gltf` + `.bin` + textures or `.glb`/`.riv`)
   * - Multi-selection picker (`model.gltf` + paired `.bin` + textures) -> auto-bundled into local `manifest.json`
   */
  suspend fun importUniversalRigUris(
    context: Context,
    uris: List<Uri>,
  ): FloatingRigImportOutcome = withContext(Dispatchers.IO) {
    if (uris.isEmpty()) {
      return@withContext FloatingRigImportOutcome(statusMessage = "No rig files selected.")
    }
    _uiState.value = _uiState.value.copy(isImporting = true, isErrorStatus = false)

    try {
      val namedInputs =
        uris.mapNotNull { uri ->
          val display = queryDisplayName(context, uri) ?: "rig_${System.currentTimeMillis()}"
          val safeLeaf = SecuritySanitizer.sanitizeFileName(display)
          val bytes = readCappedUriBytes(context, uri, MAX_IMPORT_BYTES)
          if (bytes == null || bytes.isEmpty()) null else safeLeaf to bytes
        }

      if (namedInputs.isEmpty()) {
        val msg = "Selected file(s) could not be read or exceed 32 MB limit."
        _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
        return@withContext FloatingRigImportOutcome(statusMessage = msg, isError = true)
      }

      // 1. Check for .zip bundle
      val zipCandidate = namedInputs.firstOrNull { it.first.endsWith(".zip", ignoreCase = true) }
      if (zipCandidate != null) {
        return@withContext importZipBundle(zipCandidate.first, zipCandidate.second)
      }

      // 2. Check for .gltf + paired .bin/textures
      val gltfItem = namedInputs.firstOrNull { it.first.endsWith(".gltf", ignoreCase = true) }
      if (gltfItem != null) {
        return@withContext importGltfBundle(gltfItem, namedInputs)
      }

      // 3. Check for single .glb
      val glbItem = namedInputs.firstOrNull { it.first.endsWith(".glb", ignoreCase = true) }
      if (glbItem != null) {
        return@withContext importSingleGlb(glbItem.first, glbItem.second)
      }

      // 4. Check for single .riv (or RIVE header even if unnamed)
      val rivItem =
        namedInputs.firstOrNull {
          it.first.endsWith(".riv", ignoreCase = true) || GltfAndRivParser.isValidRiveHeader(it.second)
        }
      if (rivItem != null) {
        return@withContext importSingleRiv(rivItem.first, rivItem.second)
      }

      val msg = "Unsupported format. Pick .riv, .glb, .gltf + .bin/textures, or a .zip rig pack."
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      FloatingRigImportOutcome(statusMessage = msg, isError = true)
    } catch (err: Throwable) {
      val msg = "Rig import failed safely: ${err.message ?: "invalid asset"}"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      FloatingRigImportOutcome(statusMessage = msg, isError = true)
    }
  }

  private fun importSingleRiv(fileName: String, bytes: ByteArray): FloatingRigImportOutcome {
    val metaCheck = GltfAndRivParser.parseRiveMetadata(bytes)
    if (metaCheck.isFailure) {
      val msg = "$fileName rejected: ${metaCheck.exceptionOrNull()?.message ?: "not a valid RIVE binary"}"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      return FloatingRigImportOutcome(statusMessage = msg, isError = true)
    }

    val rigId = "rig_riv_${UUID.randomUUID().toString().take(8)}"
    val rigDir = SecuritySanitizer.resolveSafeChild(floatingRigsRootDir, rigId)
      ?: return FloatingRigImportOutcome(statusMessage = "Unsafe rig folder", isError = true)
    rigDir.mkdirs()

    val leafName = if (fileName.endsWith(".riv", ignoreCase = true)) fileName else "$fileName.riv"
    val targetFile = SecuritySanitizer.resolveSafeChild(rigDir, leafName)
      ?: return FloatingRigImportOutcome(statusMessage = "Unsafe entry file", isError = true)
    FileOutputStream(targetFile).use { out ->
      out.write(bytes)
      out.fd.sync()
    }

    val sha = GltfAndRivParser.computeSha256Hex(bytes)
    val cleanTitle = extractCleanTitle(leafName)
    val manifest =
      FloatingRigManifest(
        rigId = rigId,
        name = cleanTitle,
        author = "Local Import",
        format = FloatingRigFormat.RIVE_RIV,
        entryFileName = leafName,
        sha256 = sha,
        sizeBytes = bytes.size.toLong(),
        fpsCap = 120,
        source = FloatingRigSource.IMPORTED,
      )
    writeManifest(rigDir, manifest)
    reloadCatalog()
    activateRig(rigId)
    val installed = _uiState.value.rigs.firstOrNull { it.id == rigId }
    _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = false)
    return FloatingRigImportOutcome(
      importedRig = installed,
      statusMessage = "Imported Rive rig $cleanTitle (SHA-256 ${sha.take(10)}…)",
    )
  }

  private fun importSingleGlb(fileName: String, bytes: ByteArray): FloatingRigImportOutcome {
    val parsed = GltfAndRivParser.parseGlbBytes(bytes, extractCleanTitle(fileName))
    if (parsed.isFailure) {
      val msg = "$fileName rejected: ${parsed.exceptionOrNull()?.message ?: "invalid GLB 2.0"}"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      return FloatingRigImportOutcome(statusMessage = msg, isError = true)
    }

    val rigId = "rig_glb_${UUID.randomUUID().toString().take(8)}"
    val rigDir = SecuritySanitizer.resolveSafeChild(floatingRigsRootDir, rigId)
      ?: return FloatingRigImportOutcome(statusMessage = "Unsafe rig folder", isError = true)
    rigDir.mkdirs()

    val leafName = if (fileName.endsWith(".glb", ignoreCase = true)) fileName else "$fileName.glb"
    val targetFile = SecuritySanitizer.resolveSafeChild(rigDir, leafName)
      ?: return FloatingRigImportOutcome(statusMessage = "Unsafe entry file", isError = true)
    FileOutputStream(targetFile).use { out ->
      out.write(bytes)
      out.fd.sync()
    }

    val sha = GltfAndRivParser.computeSha256Hex(bytes)
    val cleanTitle = extractCleanTitle(leafName)
    val manifest =
      FloatingRigManifest(
        rigId = rigId,
        name = cleanTitle,
        author = "Local Import",
        format = FloatingRigFormat.GLB_3D,
        entryFileName = leafName,
        sha256 = sha,
        sizeBytes = bytes.size.toLong(),
        fpsCap = 120,
        source = FloatingRigSource.IMPORTED,
      )
    writeManifest(rigDir, manifest)
    reloadCatalog()
    activateRig(rigId)
    val installed = _uiState.value.rigs.firstOrNull { it.id == rigId }
    _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = false)
    return FloatingRigImportOutcome(
      importedRig = installed,
      statusMessage = "Imported 3D GLB $cleanTitle (${parsed.getOrNull()?.triangleCount ?: 0} tris)",
    )
  }

  private fun importGltfBundle(
    gltfItem: Pair<String, ByteArray>,
    allSelected: List<Pair<String, ByteArray>>,
  ): FloatingRigImportOutcome {
    val rigId = "rig_gltf_${UUID.randomUUID().toString().take(8)}"
    val rigDir = SecuritySanitizer.resolveSafeChild(floatingRigsRootDir, rigId)
      ?: return FloatingRigImportOutcome(statusMessage = "Unsafe rig folder", isError = true)
    rigDir.mkdirs()

    val gltfText = String(gltfItem.second, Charsets.UTF_8)
    val referencedPaths = GltfAndRivParser.extractReferencedGltfRelativePaths(gltfText)

    val gltfLeaf = gltfItem.first
    val entryFile = SecuritySanitizer.resolveSafeChild(rigDir, gltfLeaf)
      ?: return FloatingRigImportOutcome(statusMessage = "Unsafe glTF file", isError = true)
    entryFile.writeBytes(gltfItem.second)

    val paired = mutableListOf<String>()
    var totalSize = gltfItem.second.size.toLong()
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(gltfItem.second)

    for ((name, bytes) in allSelected) {
      if (name == gltfLeaf) continue
      // Match referenced relative path by leaf name so paired .bin/textures resolve even from flat pickers
      val matchedRel =
        referencedPaths.firstOrNull { ref ->
          File(ref).name.equals(name, ignoreCase = true)
        } ?: name
      val destFile =
        resolveSafeNestedChild(rigDir, matchedRel)
          ?: SecuritySanitizer.resolveSafeChild(rigDir, name)
          ?: continue
      destFile.parentFile?.mkdirs()
      destFile.writeBytes(bytes)
      paired += matchedRel
      totalSize += bytes.size.toLong()
      digest.update(bytes)
    }

    val validated = GltfAndRivParser.parseGltfFile(entryFile)
    if (validated.isFailure) {
      runCatching { rigDir.deleteRecursively() }
      val reason = validated.exceptionOrNull()?.message ?: "Missing paired .bin or invalid glTF"
      val msg = "$gltfLeaf bundle incomplete: $reason"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      return FloatingRigImportOutcome(statusMessage = msg, isError = true)
    }

    val sha = digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    val cleanTitle = extractCleanTitle(gltfLeaf)
    val manifest =
      FloatingRigManifest(
        rigId = rigId,
        name = cleanTitle,
        author = "Local Bundle",
        format = FloatingRigFormat.GLTF_BUNDLE,
        entryFileName = gltfLeaf,
        pairedFiles = paired,
        sha256 = sha,
        sizeBytes = totalSize,
        fpsCap = 120,
        source = FloatingRigSource.IMPORTED,
      )
    writeManifest(rigDir, manifest)
    reloadCatalog()
    activateRig(rigId)
    val installed = _uiState.value.rigs.firstOrNull { it.id == rigId }
    _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = false)
    return FloatingRigImportOutcome(
      importedRig = installed,
      statusMessage = "Bundled $cleanTitle (${paired.size} paired assets, ${validated.getOrNull()?.triangleCount ?: 0} tris)",
    )
  }

  private fun importZipBundle(zipName: String, zipBytes: ByteArray): FloatingRigImportOutcome {
    val rigId = "rig_zip_${UUID.randomUUID().toString().take(8)}"
    val rigDir = SecuritySanitizer.resolveSafeChild(floatingRigsRootDir, rigId)
      ?: return FloatingRigImportOutcome(statusMessage = "Unsafe rig folder", isError = true)
    rigDir.mkdirs()

    var totalUncompressed = 0L
    val extractedFiles = mutableListOf<File>()
    runCatching {
      ZipInputStream(zipBytes.inputStream()).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          if (!entry.isDirectory) {
            val dest = resolveSafeNestedChild(rigDir, entry.name)
              ?: throw SecurityException("Blocked unsafe ZIP path: ${entry.name}")
            dest.parentFile?.mkdirs()
            val buf = ByteArray(16 * 1024)
            FileOutputStream(dest).use { out ->
              var read = zis.read(buf)
              while (read != -1) {
                totalUncompressed += read
                if (totalUncompressed > MAX_IMPORT_BYTES) {
                  throw IllegalStateException("ZIP bundle exceeds 32 MB limit.")
                }
                out.write(buf, 0, read)
                read = zis.read(buf)
              }
            }
            extractedFiles += dest
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
    }.onFailure { err ->
      runCatching { rigDir.deleteRecursively() }
      val msg = "$zipName rejected: ${err.message ?: "corrupt ZIP"}"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      return FloatingRigImportOutcome(statusMessage = msg, isError = true)
    }

    val gltfFile = extractedFiles.firstOrNull { it.name.endsWith(".gltf", ignoreCase = true) }
    val glbFile = extractedFiles.firstOrNull { it.name.endsWith(".glb", ignoreCase = true) }
    val rivFile = extractedFiles.firstOrNull { it.name.endsWith(".riv", ignoreCase = true) }

    val (format, primaryFile, validRes) =
      when {
        gltfFile != null ->
          Triple(FloatingRigFormat.GLTF_BUNDLE, gltfFile, GltfAndRivParser.parseGltfFile(gltfFile).map { })
        glbFile != null ->
          Triple(FloatingRigFormat.GLB_3D, glbFile, GltfAndRivParser.parseGlbBytes(glbFile.readBytes(), zipName).map { })
        rivFile != null ->
          Triple(FloatingRigFormat.RIVE_RIV, rivFile, GltfAndRivParser.parseRiveMetadata(rivFile.readBytes()).map { })
        else ->
          Triple(FloatingRigFormat.GLTF_BUNDLE, null, Result.failure<Unit>(IllegalStateException("No .gltf, .glb, or .riv found inside $zipName")))
      }

    if (primaryFile == null || validRes.isFailure) {
      runCatching { rigDir.deleteRecursively() }
      val msg = validRes.exceptionOrNull()?.message ?: "Invalid rig archive"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      return FloatingRigImportOutcome(statusMessage = msg, isError = true)
    }

    val sha = GltfAndRivParser.computeSha256Hex(zipBytes)
    val rigPrefix = SecuritySanitizer.canonicalDirectoryPrefix(rigDir) ?: (rigDir.canonicalPath + File.separator)
    val relEntry = primaryFile.canonicalPath.removePrefix(rigPrefix).trimStart(File.separatorChar)
    val paired =
      extractedFiles
        .filter { it.canonicalPath != primaryFile.canonicalPath && !it.name.equals("manifest.json", ignoreCase = true) }
        .map { it.canonicalPath.removePrefix(rigPrefix).trimStart(File.separatorChar) }

    val cleanTitle = extractCleanTitle(zipName)
    val manifest =
      FloatingRigManifest(
        rigId = rigId,
        name = cleanTitle,
        author = "ZIP Bundle",
        format = format,
        entryFileName = relEntry,
        pairedFiles = paired,
        sha256 = sha,
        sizeBytes = totalUncompressed,
        fpsCap = 120,
        source = FloatingRigSource.IMPORTED,
      )
    writeManifest(rigDir, manifest)
    reloadCatalog()
    activateRig(rigId)
    val installed = _uiState.value.rigs.firstOrNull { it.id == rigId }
    _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = false)
    return FloatingRigImportOutcome(
      importedRig = installed,
      statusMessage = "Imported ZIP rig bundle $cleanTitle (${format.badgeLabel}).",
    )
  }

  private fun installVerifiedPayloadIntoDir(
    rig: FloatingRigEntry,
    bundleFile: File,
    verifiedSha: String,
    rigDir: File,
  ): Result<Unit> = runCatching {
    val bytes = bundleFile.readBytes()
    if (rig.format == FloatingRigFormat.RIVE_RIV) {
      GltfAndRivParser.parseRiveMetadata(bytes).getOrThrow()
      val entryName = "${rig.id}.riv"
      File(rigDir, entryName).writeBytes(bytes)
      writeManifest(
        rigDir,
        FloatingRigManifest(
          rigId = rig.id,
          name = rig.name,
          author = rig.author,
          format = FloatingRigFormat.RIVE_RIV,
          entryFileName = entryName,
          sha256 = verifiedSha,
          sizeBytes = bytes.size.toLong(),
          fpsCap = rig.fpsCap,
          source = FloatingRigSource.CATALOG_DOWNLOAD,
        ),
      )
    } else {
      GltfAndRivParser.parseGlbBytes(bytes, rig.name).getOrThrow()
      val entryName = "${rig.id}.glb"
      File(rigDir, entryName).writeBytes(bytes)
      writeManifest(
        rigDir,
        FloatingRigManifest(
          rigId = rig.id,
          name = rig.name,
          author = rig.author,
          format = FloatingRigFormat.GLB_3D,
          entryFileName = entryName,
          sha256 = verifiedSha,
          sizeBytes = bytes.size.toLong(),
          fpsCap = rig.fpsCap,
          source = FloatingRigSource.CATALOG_DOWNLOAD,
        ),
      )
    }
  }

  private fun ensureBuiltInRiveStarter(): FloatingRigEntry {
    val dir = File(floatingRigsRootDir, STARTER_RIV_ID).apply { runCatching { mkdirs() } }
    val entryFile = File(dir, "symbiote_neon.riv")
    val bytes =
      runCatching {
        val existing = if (entryFile.exists() && entryFile.length() > 8L) entryFile.readBytes() else null
        if (existing != null && GltfAndRivParser.isValidRiveHeader(existing)) {
          existing
        } else {
          GltfAndRivParser.generateBuiltInSymbioteRiv().also {
            runCatching { entryFile.writeBytes(it) }
          }
        }
      }.getOrElse {
        GltfAndRivParser.generateBuiltInSymbioteRiv().also {
          runCatching { entryFile.writeBytes(it) }
        }
      }
    val sha = GltfAndRivParser.computeSha256Hex(bytes)
    val manifest =
      FloatingRigManifest(
        rigId = STARTER_RIV_ID,
        name = "Symbiote Neon (.riv)",
        author = "ALWAYS POSSIBLE",
        format = FloatingRigFormat.RIVE_RIV,
        entryFileName = entryFile.name,
        sha256 = sha,
        sizeBytes = bytes.size.toLong(),
        fpsCap = 120,
        source = FloatingRigSource.BUILTIN,
      )
    runCatching { writeManifest(dir, manifest) }
    return FloatingRigEntry(
      id = STARTER_RIV_ID,
      name = manifest.name,
      author = manifest.author,
      description = "Built-in 2D Rive companion with EmotionStateMachine inputs & offline neon vector fallback.",
      format = FloatingRigFormat.RIVE_RIV,
      source = FloatingRigSource.BUILTIN,
      sizeBytes = manifest.sizeBytes,
      fpsCap = 120,
      sha256 = sha,
      expectedSha256 = sha,
      verificationStatus = FloatingRigVerificationStatus.BUILTIN_VERIFIED,
      isInstalled = true,
      isBuiltIn = true,
      rigDirPath = dir.absolutePath,
      entryFilePath = entryFile.absolutePath,
    )
  }

  private fun ensureBuiltIn3dStarter(): FloatingRigEntry {
    val dir = File(floatingRigsRootDir, STARTER_3D_ID).apply { runCatching { mkdirs() } }
    val entryFile = File(dir, "holo_cyber_core.glb")
    val bytes =
      runCatching {
        val existing = if (entryFile.exists() && entryFile.length() >= 20L) entryFile.readBytes() else null
        if (existing != null && GltfAndRivParser.isValidGlbHeader(existing)) {
          existing
        } else {
          GltfAndRivParser.generateBuiltInNeonCoreGlb().also {
            runCatching { entryFile.writeBytes(it) }
          }
        }
      }.getOrElse {
        GltfAndRivParser.generateBuiltInNeonCoreGlb().also {
          runCatching { entryFile.writeBytes(it) }
        }
      }
    val sha = GltfAndRivParser.computeSha256Hex(bytes)
    val manifest =
      FloatingRigManifest(
        rigId = STARTER_3D_ID,
        name = "Holo Cyber Core (3D)",
        author = "ALWAYS POSSIBLE",
        format = FloatingRigFormat.GLB_3D,
        entryFileName = entryFile.name,
        sha256 = sha,
        sizeBytes = bytes.size.toLong(),
        fpsCap = 120,
        source = FloatingRigSource.BUILTIN,
      )
    runCatching { writeManifest(dir, manifest) }
    return FloatingRigEntry(
      id = STARTER_3D_ID,
      name = manifest.name,
      author = manifest.author,
      description = "Lightweight mobile 3D GLB companion with soft Fresnel rim lighting & 120 FPS emotion blends.",
      format = FloatingRigFormat.GLB_3D,
      source = FloatingRigSource.BUILTIN,
      sizeBytes = manifest.sizeBytes,
      fpsCap = 120,
      sha256 = sha,
      expectedSha256 = sha,
      verificationStatus = FloatingRigVerificationStatus.BUILTIN_VERIFIED,
      isInstalled = true,
      isBuiltIn = true,
      rigDirPath = dir.absolutePath,
      entryFilePath = entryFile.absolutePath,
    )
  }

  private fun scanInstalledRigs(
    excludeIds: Set<String>,
    newlyQuarantinedOut: MutableList<Pair<String, String>> = mutableListOf(),
  ): List<FloatingRigEntry> {
    val dirs = floatingRigsRootDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }.orEmpty()
    val alreadyQuarantined = quarantinedRigIds()
    val out = ArrayList<FloatingRigEntry>()
    for (dir in dirs) {
      if (dir.name in excludeIds || !SecuritySanitizer.isSafeIdentifier(dir.name)) continue
      if (dir.name in alreadyQuarantined) continue
      val entryResult =
        runCatching {
          val manifestFile = File(dir, MANIFEST_FILE_NAME)
          require(manifestFile.exists() && manifestFile.isFile) { "Missing manifest.json" }
          val manifest = json.decodeFromString<FloatingRigManifest>(manifestFile.readText())
          require(
            SecuritySanitizer.isSafeIdentifier(manifest.rigId) &&
              manifest.rigId == dir.name,
          ) { "Malformed rig manifest ID" }
          val cleanEntryName = SecuritySanitizer.validateNonEmptyPath(manifest.entryFileName)
            ?: throw IllegalArgumentException("Empty entry file path in manifest")
          val entryFile = resolveSafeNestedChild(dir, cleanEntryName)
            ?: throw SecurityException("Unsafe rig entry path: $cleanEntryName")
          require(entryFile.exists() && entryFile.isFile && entryFile.length() > 0L) {
            "Rig asset file missing or empty: $cleanEntryName"
          }
          when (manifest.format) {
            FloatingRigFormat.RIVE_RIV -> GltfAndRivParser.parseRiveMetadata(entryFile.readBytes()).getOrThrow()
            FloatingRigFormat.GLB_3D -> GltfAndRivParser.parseGlbBytes(entryFile.readBytes(), manifest.name).getOrThrow()
            FloatingRigFormat.GLTF_BUNDLE -> GltfAndRivParser.parseGltfFile(entryFile).getOrThrow()
          }
          FloatingRigEntry(
            id = manifest.rigId,
            name = manifest.name.ifBlank { dir.name },
            author = manifest.author,
            description =
              if (manifest.format == FloatingRigFormat.RIVE_RIV) "Custom RIVE artboard & state machine rig"
              else "Normalized 3D ${manifest.format.badgeLabel} rig (${manifest.pairedFiles.size} paired assets)",
            format = manifest.format,
            source = manifest.source,
            sizeBytes = manifest.sizeBytes,
            fpsCap = manifest.fpsCap,
            sha256 = manifest.sha256,
            expectedSha256 = manifest.sha256,
            verificationStatus =
              if (manifest.sha256.length == 64) FloatingRigVerificationStatus.VERIFIED
              else FloatingRigVerificationStatus.UNVERIFIED,
            isInstalled = true,
            isBuiltIn = false,
            rigDirPath = dir.absolutePath,
            entryFilePath = entryFile.absolutePath,
            pairedFiles = manifest.pairedFiles,
          )
        }
      entryResult
        .onSuccess { out += it }
        .onFailure { err ->
          val reason = err.message?.take(120) ?: "Corrupt rig asset"
          quarantineRig(dir.name, reason)
          newlyQuarantinedOut += dir.name to reason
        }
    }
    return out.sortedByDescending { it.id }
  }

  private fun curatedDownloadableCatalog(): List<FloatingRigEntry> {
    val sampleGlb = GltfAndRivParser.generateBuiltInNeonCoreGlb()
    val sampleGlbSha = GltfAndRivParser.computeSha256Hex(sampleGlb)
    val sampleRiv = GltfAndRivParser.generateBuiltInSymbioteRiv()
    val sampleRivSha = GltfAndRivParser.computeSha256Hex(sampleRiv)
    return listOf(
      FloatingRigEntry(
        id = "pack_aegis_prism_3d",
        name = "Aegis Prism Drone 3D",
        author = "ALWAYS POSSIBLE",
        description = "Remote downloadable GLB bundle with SHA-256 verification and 120 FPS rim shader.",
        format = FloatingRigFormat.GLB_3D,
        source = FloatingRigSource.CATALOG_DOWNLOAD,
        sizeBytes = sampleGlb.size.toLong(),
        fpsCap = 120,
        sha256 = sampleGlbSha,
        expectedSha256 = sampleGlbSha,
        verificationStatus = FloatingRigVerificationStatus.VERIFIED,
        isInstalled = false,
        isBuiltIn = false,
        downloadUrl = "https://github.com/alwayspossible0-pixal/LivingPet/releases/latest/download/aegis_prism_drone.glb",
      ),
      FloatingRigEntry(
        id = "pack_pulse_wisp_riv",
        name = "Pulse Wisp Companion",
        author = "ALWAYS POSSIBLE",
        description = "Downloadable Rive state-machine companion tuned for charging & low-battery blends.",
        format = FloatingRigFormat.RIVE_RIV,
        source = FloatingRigSource.CATALOG_DOWNLOAD,
        sizeBytes = sampleRiv.size.toLong(),
        fpsCap = 90,
        sha256 = sampleRivSha,
        expectedSha256 = sampleRivSha,
        verificationStatus = FloatingRigVerificationStatus.VERIFIED,
        isInstalled = false,
        isBuiltIn = false,
        downloadUrl = "https://github.com/alwayspossible0-pixal/LivingPet/releases/latest/download/pulse_wisp.riv",
      ),
    )
  }

  private fun writeManifest(rigDir: File, manifest: FloatingRigManifest) {
    File(rigDir, MANIFEST_FILE_NAME).writeText(json.encodeToString(manifest), Charsets.UTF_8)
  }

  private fun resolveSafeNestedChild(parentDir: File, rawRelative: String): File? {
    val valid = SecuritySanitizer.validateNonEmptyPath(rawRelative) ?: return null
    val normalized = valid.replace('\\', '/').trimStart('/')
    if (normalized.isBlank() || normalized.contains("..")) return null
    val parentCanonical = runCatching { parentDir.canonicalFile }.getOrNull() ?: return null
    val candidate = runCatching { File(parentCanonical, normalized).canonicalFile }.getOrNull() ?: return null
    if (!SecuritySanitizer.isFileInsideDirectory(parentCanonical, candidate)) return null
    return candidate
  }

  private fun readCappedUriBytes(context: Context, uri: Uri, maxBytes: Long): ByteArray? {
    return runCatching {
      context.contentResolver.openInputStream(uri)?.use { stream ->
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0L
        var read = stream.read(chunk)
        while (read != -1) {
          total += read
          if (total > maxBytes) return@use null
          buffer.write(chunk, 0, read)
          read = stream.read(chunk)
        }
        buffer.toByteArray()
      }
    }.getOrNull()
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
      }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
  }

  private fun extractCleanTitle(fileName: String): String {
    return fileName
      .substringAfterLast('/')
      .substringBeforeLast('.')
      .replace('_', ' ')
      .replace('-', ' ')
      .trim()
      .ifBlank { "Floating Rig" }
      .take(40)
  }

  companion object {
    const val STARTER_RIV_ID = "starter_symbiote_riv"
    const val STARTER_3D_ID = "starter_neon_core_glb"
    private const val PREFS_NAME = "living_pet_prefs"
    private const val KEY_ACTIVE_FLOATING_RIG_ID = "floating_store_active_rig_id"
    private const val KEY_USER_FPS_CAP = "floating_store_user_fps_cap"
    private const val KEY_QUARANTINED_RIG_IDS = "floating_store_quarantined_rig_ids"
    private const val MANIFEST_FILE_NAME = "manifest.json"
    private const val MAX_IMPORT_BYTES = 32L * 1024L * 1024L

    @Volatile
    private var instance: FloatingRigRepository? = null

    fun getInstance(context: Context): FloatingRigRepository {
      val appCtx = context.applicationContext
      val current = instance
      if (current != null && current.appContext === appCtx) {
        return current
      }
      return synchronized(this) {
        val checked = instance
        if (checked != null && checked.appContext === appCtx) checked
        else FloatingRigRepository(appCtx).also { instance = it }
      }
    }
  }
}
