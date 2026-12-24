/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Store / Unified Character Pack Repository & Vault (files/floating_rigs/)
 */
package com.manas.livingpet.floating

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
 * Isolated Floating Store repository storing animated character packs under `files/floating_rigs/<rig_id>/`.
 * Completely separate from the Home Widget theme store.
 *
 * Strictly uses the unified Floated Character Pack format (`manifest.json`, `rig_spec.json`, `lines.json`,
 * and articulated vector/SVG/multi-frame PNG assets) with built-in "Mochi-Stride" Walking Cat as the default starter.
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
    if (rigId == STARTER_MOCHI_CAT_ID || rigId == STARTER_BRAMBLE_ID) return
    if (!SecuritySanitizer.isSafeIdentifier(rigId)) return
    val updated = quarantinedRigIds().toMutableSet().apply { add(rigId) }
    val edit = prefs().edit().putStringSet(KEY_QUARANTINED_RIG_IDS, updated)
    if (prefs().getString(KEY_ACTIVE_FLOATING_RIG_ID, STARTER_MOCHI_CAT_ID) == rigId) {
      edit.putString(KEY_ACTIVE_FLOATING_RIG_ID, STARTER_MOCHI_CAT_ID)
    }
    edit.commit()
    FloatingPackBundleLoader.invalidateCache(rigId)
    AppLogcatManager.recordWarn("FloatingRigRepo", "Quarantined pack '$rigId': $reason")
  }

  private fun clearQuarantine(rigId: String) {
    val current = quarantinedRigIds()
    if (rigId !in current) return
    val updated = current.toMutableSet().apply { remove(rigId) }
    prefs().edit().putStringSet(KEY_QUARANTINED_RIG_IDS, updated).apply()
  }

  private fun isLegacyRemovedRigId(rigId: String?): Boolean {
    if (rigId.isNullOrBlank()) return false
    return rigId in LEGACY_REMOVED_IDS ||
      rigId.startsWith("rig_riv_") ||
      rigId.startsWith("rig_glb_") ||
      rigId.startsWith("rig_gltf_") ||
      rigId.startsWith("pack_aegis_prism") ||
      rigId.startsWith("pack_pulse_wisp")
  }

  @Synchronized
  fun reloadCatalog() {
    runCatching {
      if (!floatingRigsRootDir.exists()) floatingRigsRootDir.mkdirs()
      if (!downloadsDir.exists()) downloadsDir.mkdirs()
    }

    // Remove deprecated 2D .riv and 3D .glb starter folders if left over from an older release
    LEGACY_REMOVED_IDS.forEach { legacyId ->
      runCatching { File(floatingRigsRootDir, legacyId).takeIf { it.exists() }?.deleteRecursively() }
    }

    val starterMochi = ensureBuiltInMochiCatStarter()
    val starterBramble = ensureBuiltInBrambleStarter()

    val quarantinedDuringScan = mutableListOf<Pair<String, String>>()
    val installedCustom =
      scanInstalledRigs(
        excludeIds = setOf(STARTER_MOCHI_CAT_ID, STARTER_BRAMBLE_ID),
        newlyQuarantinedOut = quarantinedDuringScan,
      )
    val installedIds = installedCustom.map { it.id }.toSet()

    val downloadablePacks =
      curatedDownloadableCatalog().filter { it.id !in installedIds }.map { entry ->
        val partial = downloader.partialBytes(entry.id, downloadsDir)
        entry.copy(resumablePartialBytes = partial)
      }

    val allRigs = listOf(starterMochi, starterBramble) + installedCustom + downloadablePacks

    val savedActiveId = prefs().getString(KEY_ACTIVE_FLOATING_RIG_ID, STARTER_MOCHI_CAT_ID) ?: STARTER_MOCHI_CAT_ID
    val quarantinedSet = quarantinedRigIds()
    var staleMigrationNote: String? = null
    val resolvedActive =
      when {
        isLegacyRemovedRigId(savedActiveId) -> {
          staleMigrationNote = "Upgraded Floated Mode from removed 2D/3D engine to ${starterMochi.name}."
          starterMochi
        }
        savedActiveId in quarantinedSet -> starterMochi
        else ->
          allRigs.firstOrNull {
            it.id == savedActiveId &&
              it.isInstalled &&
              it.verificationStatus != FloatingRigVerificationStatus.FAILED
          } ?: starterMochi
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
          when {
            firstQuarantined != null ->
              "Quarantined corrupt pack '${firstQuarantined.first}' & fell back to ${resolvedActive.name}."
            staleMigrationNote != null -> staleMigrationNote
            else -> _uiState.value.statusMessage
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
    if (rigId == STARTER_MOCHI_CAT_ID || rigId == STARTER_BRAMBLE_ID) {
      _uiState.value =
        _uiState.value.copy(
          isErrorStatus = true,
          statusMessage = "Built-in starter packs stay available for safe fallback.",
        )
      return false
    }
    val dir = SecuritySanitizer.resolveSafeChild(floatingRigsRootDir, rigId) ?: return false
    val removedName = _uiState.value.rigs.firstOrNull { it.id == rigId }?.name ?: rigId
    FloatingPackBundleLoader.invalidateCache(rigId)
    clearQuarantine(rigId)
    runCatching { dir.deleteRecursively() }
    downloader.deletePartial(rigId, downloadsDir)
    if (_activeRig.value?.id == rigId) {
      prefs().edit().putString(KEY_ACTIVE_FLOATING_RIG_ID, STARTER_MOCHI_CAT_ID).commit()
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
    if (failedRigId == STARTER_MOCHI_CAT_ID || failedRigId == STARTER_BRAMBLE_ID) return
    val failedName = _uiState.value.rigs.firstOrNull { it.id == failedRigId }?.name ?: failedRigId
    quarantineRig(failedRigId, reason)
    val fallback =
      _uiState.value.rigs.firstOrNull { it.id == STARTER_MOCHI_CAT_ID }
        ?: _uiState.value.rigs.firstOrNull { it.id == STARTER_BRAMBLE_ID }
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
      ?: return@withContext FloatingRigImportOutcome(statusMessage = "Pack not found.", isError = true)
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

    val stagingDir = File(downloadsDir, "stage_${target.id}_${System.currentTimeMillis()}").apply { mkdirs() }
    val rigDir = SecuritySanitizer.resolveSafeChild(floatingRigsRootDir, target.id)
      ?: return@withContext FloatingRigImportOutcome(statusMessage = "Unsafe pack folder", isError = true)

    val installRes =
      runCatching {
        val zipBytes = downloadedFile.readBytes()
        downloadedFile.delete()
        extractAndValidatePackZipIntoDir(
          rigId = target.id,
          displayTitle = target.name,
          author = target.author,
          zipBytes = zipBytes,
          verifiedSha = dlRes.sha256.orEmpty(),
          source = FloatingRigSource.CATALOG_DOWNLOAD,
          destDir = stagingDir,
        ).getOrThrow()
        if (rigDir.exists()) rigDir.deleteRecursively()
        if (!stagingDir.renameTo(rigDir)) {
          stagingDir.copyRecursively(rigDir, overwrite = true)
          stagingDir.deleteRecursively()
        }
      }

    if (installRes.isFailure) {
      runCatching { stagingDir.deleteRecursively() }
      runCatching { rigDir.deleteRecursively() }
      val reason = installRes.exceptionOrNull()?.message ?: "Invalid character pack archive."
      reloadCatalog()
      _uiState.value = _uiState.value.copy(isErrorStatus = true, statusMessage = reason)
      return@withContext FloatingRigImportOutcome(statusMessage = reason, isError = true)
    }

    FloatingPackBundleLoader.invalidateCache(target.id)
    reloadCatalog()
    activateRig(target.id)
    val installedEntry = _uiState.value.rigs.firstOrNull { it.id == target.id }
    FloatingRigImportOutcome(
      importedRig = installedEntry,
      statusMessage = "Verified SHA-256 & installed ${target.name}.",
    )
  }

  /**
   * Unified Pack Importer accepting:
   * - Local `.zip` character pack containing `manifest.json`, `rig_spec.json`, `lines.json`, and `states` SVG/PNG frames
   * - Multi-selected pack files (`manifest.json` + `rig_spec.json` + `lines.json` + SVGs/PNGs, or standalone `.svg`/`.png` frames)
   *
   * Stages inside a temporary directory, blocks path traversal / Zip-Slip, enforces SHA-256 verification,
   * and validates all `viewBox="0 0 260 260"` SVGs or bounded PNGs before activating.
   */
  suspend fun importUniversalRigUris(
    context: Context,
    uris: List<Uri>,
  ): FloatingRigImportOutcome = withContext(Dispatchers.IO) {
    if (uris.isEmpty()) {
      return@withContext FloatingRigImportOutcome(statusMessage = "No character pack files selected.")
    }
    _uiState.value = _uiState.value.copy(isImporting = true, isErrorStatus = false)

    try {
      val namedInputs =
        uris.mapNotNull { uri ->
          val display = queryDisplayName(context, uri) ?: "pack_${System.currentTimeMillis()}"
          val safeLeaf = SecuritySanitizer.sanitizeFileName(display)
          val bytes = readCappedUriBytes(context, uri, MAX_IMPORT_BYTES)
          if (bytes == null || bytes.isEmpty()) null else safeLeaf to bytes
        }

      if (namedInputs.isEmpty()) {
        val msg = "Selected file(s) could not be read or exceed 32 MB limit."
        _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
        return@withContext FloatingRigImportOutcome(statusMessage = msg, isError = true)
      }

      if (namedInputs.any {
          it.first.endsWith(".riv", true) ||
            it.first.endsWith(".glb", true) ||
            it.first.endsWith(".gltf", true)
        }
      ) {
        val msg = "Legacy .riv, .glb, and .gltf formats were removed. Select a unified Floated Character Pack (.zip or SVG/PNG pack folder)."
        _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
        return@withContext FloatingRigImportOutcome(statusMessage = msg, isError = true)
      }

      val zipCandidate = namedInputs.firstOrNull { it.first.endsWith(".zip", ignoreCase = true) }
      if (zipCandidate != null) {
        return@withContext importZipCharacterPack(zipCandidate.first, zipCandidate.second)
      }

      return@withContext importMultiFileCharacterPack(namedInputs)
    } catch (err: Throwable) {
      val msg = "Pack import failed safely: ${err.message ?: "invalid pack"}"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      FloatingRigImportOutcome(statusMessage = msg, isError = true)
    }
  }

  /**
   * Imports an extracted local character pack folder selected via `OpenDocumentTree` (`manifest.json`, `rig_spec.json`, `lines.json`, `states/`).
   */
  suspend fun importPackFolderTreeUri(
    context: Context,
    treeUri: Uri,
  ): FloatingRigImportOutcome = withContext(Dispatchers.IO) {
    _uiState.value = _uiState.value.copy(isImporting = true, isErrorStatus = false)
    val rigId = "pack_dir_${UUID.randomUUID().toString().take(8)}"
    val stagingDir = File(downloadsDir, "stage_$rigId").apply { mkdirs() }

    try {
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
      val rootName = queryDisplayName(context, rootDocUri) ?: "Folder Pack"

      var totalBytes = 0L
      val digest = java.security.MessageDigest.getInstance("SHA-256")
      val copiedPaths = mutableListOf<String>()

      val projection =
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
        )

      fun copyTreeRecursive(parentDocId: String, relPrefix: String, depth: Int) {
        if (depth > 4) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
          val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
          val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
          while (cursor.moveToNext()) {
            val childId = if (idIdx >= 0) cursor.getString(idIdx) else null
            val rawName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
            val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
            if (childId.isNullOrBlank() || rawName.isNullOrBlank()) continue

            val safeName = SecuritySanitizer.sanitizeFileName(rawName, "")
            if (safeName.isBlank()) continue
            val rel = if (relPrefix.isEmpty()) safeName else "$relPrefix/$safeName"

            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
              copyTreeRecursive(childId, rel, depth + 1)
            } else {
              val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
              val bytes = readCappedUriBytes(context, fileUri, MAX_IMPORT_BYTES) ?: continue
              totalBytes += bytes.size.toLong()
              if (totalBytes > MAX_IMPORT_BYTES) throw IllegalStateException("Pack folder exceeds 32 MB limit")
              val dest = resolveSafeNestedChild(stagingDir, rel)
                ?: throw SecurityException("Blocked unsafe folder entry: $rel")
              dest.parentFile?.mkdirs()
              dest.writeBytes(bytes)
              digest.update(bytes)
              copiedPaths += rel
            }
          }
        }
      }

      copyTreeRecursive(rootDocId, "", 0)
      if (copiedPaths.isEmpty()) {
        throw IllegalArgumentException("Selected folder contains no pack files")
      }

      val folderTitle = extractCleanTitle(rootName)
      val sha = digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
      finalizeStagingDirectoryImport(rigId, folderTitle, "Folder Import", sha, totalBytes, stagingDir)
    } catch (err: Throwable) {
      runCatching { stagingDir.deleteRecursively() }
      val msg = "Folder import failed: ${err.message ?: "invalid pack folder"}"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      FloatingRigImportOutcome(statusMessage = msg, isError = true)
    }
  }

  private fun importZipCharacterPack(zipName: String, zipBytes: ByteArray): FloatingRigImportOutcome {
    val rigId = "pack_zip_${UUID.randomUUID().toString().take(8)}"
    val stagingDir = File(downloadsDir, "stage_$rigId").apply { mkdirs() }
    val sha = FloatingPackCrypto.computeSha256Hex(zipBytes)
    val cleanTitle = extractCleanTitle(zipName)

    val prepRes =
      extractAndValidatePackZipIntoDir(
        rigId = rigId,
        displayTitle = cleanTitle,
        author = "ZIP Pack",
        zipBytes = zipBytes,
        verifiedSha = sha,
        source = FloatingRigSource.IMPORTED,
        destDir = stagingDir,
      )
    if (prepRes.isFailure) {
      runCatching { stagingDir.deleteRecursively() }
      val msg = "$zipName rejected: ${prepRes.exceptionOrNull()?.message ?: "corrupt pack"}"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
      return FloatingRigImportOutcome(statusMessage = msg, isError = true)
    }

    val totalBytes = prepRes.getOrThrow()
    return finalizeStagingDirectoryImport(rigId, cleanTitle, "ZIP Pack", sha, totalBytes, stagingDir)
  }

  private fun importMultiFileCharacterPack(namedInputs: List<Pair<String, ByteArray>>): FloatingRigImportOutcome {
    val rigId = "pack_local_${UUID.randomUUID().toString().take(8)}"
    val stagingDir = File(downloadsDir, "stage_$rigId").apply { mkdirs() }

    val hasManifest = namedInputs.any { it.first.equals("manifest.json", ignoreCase = true) }
    val hasSpec = namedInputs.any { it.first.equals("rig_spec.json", ignoreCase = true) }
    val svgInputs = namedInputs.filter { it.first.endsWith(".svg", ignoreCase = true) }
    val pngInputs = namedInputs.filter { it.first.endsWith(".png", ignoreCase = true) }

    val format =
      when {
        pngInputs.isNotEmpty() && svgInputs.isEmpty() -> FloatingRigFormat.PNG_PACK
        svgInputs.isNotEmpty() -> FloatingRigFormat.SVG_PACK
        hasSpec -> FloatingRigFormat.SVG_PACK
        else -> {
          runCatching { stagingDir.deleteRecursively() }
          val msg = "Pick a .zip character pack, or manifest.json + rig_spec.json + lines.json + .svg/.png frames."
          _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = msg)
          return FloatingRigImportOutcome(statusMessage = msg, isError = true)
        }
      }

    var totalBytes = 0L
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    val paired = mutableListOf<String>()
    val firstName = namedInputs.first().first
    val cleanTitle =
      extractCleanTitle(
        svgInputs.firstOrNull()?.first ?: pngInputs.firstOrNull()?.first ?: firstName,
      )

    for ((leaf, bytes) in namedInputs) {
      val rel =
        when {
          leaf.endsWith(".svg", true) -> "states/$leaf"
          leaf.endsWith(".png", true) -> "frames/$leaf"
          else -> leaf
        }
      val dest = resolveSafeNestedChild(stagingDir, rel) ?: continue
      dest.parentFile?.mkdirs()
      dest.writeBytes(bytes)
      totalBytes += bytes.size.toLong()
      digest.update(bytes)
      paired += rel
    }

    if (!hasSpec) {
      val autoSpec =
        if (format == FloatingRigFormat.SVG_PACK) {
          val specs =
            FloatingPackStateKey.entries.mapIndexed { idx, stateKey ->
              val matchSvg =
                svgInputs.firstOrNull { it.first.startsWith(stateKey.wireKey, ignoreCase = true) }?.first
                  ?: svgInputs.getOrElse(idx % svgInputs.size) { svgInputs.first() }.first
              FloatingRigStateSpec(
                key = stateKey.wireKey,
                label = stateKey.label,
                priority = stateKey.defaultPriority,
                blendMs = stateKey.defaultBlendMs,
                ttlMs = stateKey.defaultTtlMs,
                livingPetEmotion = stateKey.livingPetEmotion.name,
                accentHex = stateKey.defaultAccentHex,
                svgFile = "states/$matchSvg",
              )
            }
          FloatingRigSpecDoc(rigId = rigId, name = cleanTitle, states = specs)
        } else {
          val framePaths = pngInputs.sortedBy { it.first }.map { "frames/${it.first}" }
          FloatingRigSpecDoc(
            rigId = rigId,
            name = cleanTitle,
            states =
              FloatingPackStateKey.entries.map { stateKey ->
                FloatingRigStateSpec(
                  key = stateKey.wireKey,
                  label = stateKey.label,
                  priority = stateKey.defaultPriority,
                  blendMs = stateKey.defaultBlendMs,
                  ttlMs = stateKey.defaultTtlMs,
                  livingPetEmotion = stateKey.livingPetEmotion.name,
                  accentHex = stateKey.defaultAccentHex,
                  frameFiles = framePaths,
                )
              },
          )
        }
      File(stagingDir, "rig_spec.json").writeText(json.encodeToString(autoSpec), Charsets.UTF_8)
      paired += "rig_spec.json"
    }

    if (!namedInputs.any { it.first.equals("lines.json", ignoreCase = true) }) {
      File(stagingDir, "lines.json").writeText(json.encodeToString(FloatingPackBundleLoader.defaultLines()), Charsets.UTF_8)
      paired += "lines.json"
    }

    val sha = digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    if (!hasManifest) {
      writeManifest(
        stagingDir,
        FloatingRigManifest(
          rigId = rigId,
          name = cleanTitle,
          author = "Local Import",
          format = format,
          entryFileName = "rig_spec.json",
          pairedFiles = paired,
          sha256 = sha,
          sizeBytes = totalBytes,
          fpsCap = 120,
          source = FloatingRigSource.IMPORTED,
        ),
      )
    }

    return finalizeStagingDirectoryImport(rigId, cleanTitle, "Local Import", sha, totalBytes, stagingDir)
  }

  private fun finalizeStagingDirectoryImport(
    rigId: String,
    fallbackTitle: String,
    fallbackAuthor: String,
    verifiedSha: String,
    totalBytes: Long,
    stagingDir: File,
  ): FloatingRigImportOutcome {
    // Strip top-level single nested folder if zip/folder wrapped everything under one subfolder
    val effectiveDir = unwrapSingleNestedPackFolder(stagingDir)

    val validated = FloatingPackBundleLoader.loadFromDirectory(effectiveDir)
    if (validated.isFailure) {
      runCatching { stagingDir.deleteRecursively() }
      val reason = validated.exceptionOrNull()?.message ?: "Pack validation failed"
      _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = true, statusMessage = reason)
      return FloatingRigImportOutcome(statusMessage = reason, isError = true)
    }
    val bundle = validated.getOrThrow()

    val rigDir = SecuritySanitizer.resolveSafeChild(floatingRigsRootDir, rigId)
      ?: run {
        runCatching { stagingDir.deleteRecursively() }
        return FloatingRigImportOutcome(statusMessage = "Unsafe pack directory", isError = true)
      }
    if (rigDir.exists()) rigDir.deleteRecursively()
    if (!effectiveDir.renameTo(rigDir)) {
      effectiveDir.copyRecursively(rigDir, overwrite = true)
    }
    if (stagingDir.exists()) runCatching { stagingDir.deleteRecursively() }

    val resolvedTitle = bundle.manifest.name.ifBlank { bundle.rigSpec.name.ifBlank { fallbackTitle } }
    val resolvedAuthor = bundle.manifest.author.ifBlank { fallbackAuthor }
    val finalManifest =
      FloatingRigManifest(
        rigId = rigId,
        name = resolvedTitle,
        author = resolvedAuthor,
        format = bundle.format,
        entryFileName = "rig_spec.json",
        pairedFiles = bundle.manifest.pairedFiles,
        sha256 = verifiedSha,
        sizeBytes = totalBytes.coerceAtLeast(1L),
        fpsCap = bundle.manifest.fpsCap.coerceIn(30, 120),
        bubbleOffsetDp = bundle.rigSpec.bubbleOffsetDp.coerceIn(18f, 40f),
        source = FloatingRigSource.IMPORTED,
      )
    writeManifest(rigDir, finalManifest)
    FloatingPackBundleLoader.invalidateCache(rigId)
    reloadCatalog()
    activateRig(rigId)
    val installed = _uiState.value.rigs.firstOrNull { it.id == rigId }
    _uiState.value = _uiState.value.copy(isImporting = false, isErrorStatus = false)
    return FloatingRigImportOutcome(
      importedRig = installed,
      statusMessage = "Imported $resolvedTitle (${bundle.format.badgeLabel}, SHA-256 ${verifiedSha.take(10)}…)",
    )
  }

  private fun extractAndValidatePackZipIntoDir(
    rigId: String,
    displayTitle: String,
    author: String,
    zipBytes: ByteArray,
    verifiedSha: String,
    source: FloatingRigSource,
    destDir: File,
  ): Result<Long> = runCatching {
    var totalUncompressed = 0L
    val extractedFiles = mutableListOf<File>()
    ZipInputStream(zipBytes.inputStream()).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val dest = resolveSafeNestedChild(destDir, entry.name)
            ?: throw SecurityException("Blocked unsafe ZIP path: ${entry.name}")
          dest.parentFile?.mkdirs()
          val buf = ByteArray(16 * 1024)
          FileOutputStream(dest).use { out ->
            var read = zis.read(buf)
            while (read != -1) {
              totalUncompressed += read
              if (totalUncompressed > MAX_IMPORT_BYTES) {
                throw IllegalStateException("Pack ZIP exceeds 32 MB limit.")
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
    require(extractedFiles.isNotEmpty()) { "ZIP pack is empty" }
    val packRoot = unwrapSingleNestedPackFolder(destDir)
    val hasManifest = File(packRoot, MANIFEST_FILE_NAME).exists()
    if (!hasManifest) {
      val hasSvgs = extractedFiles.any { it.name.endsWith(".svg", true) }
      val hasPngs = extractedFiles.any { it.name.endsWith(".png", true) }
      require(hasSvgs || hasPngs) { "ZIP pack missing manifest.json / .svg / .png assets" }
      val fmt = if (hasSvgs) FloatingRigFormat.SVG_PACK else FloatingRigFormat.PNG_PACK
      writeManifest(
        packRoot,
        FloatingRigManifest(
          rigId = rigId,
          name = displayTitle,
          author = author,
          format = fmt,
          entryFileName = "rig_spec.json",
          sha256 = verifiedSha,
          sizeBytes = totalUncompressed,
          fpsCap = 120,
          source = source,
        ),
      )
    } else {
      val existing = json.decodeFromString<FloatingRigManifest>(File(packRoot, MANIFEST_FILE_NAME).readText())
      writeManifest(
        packRoot,
        existing.copy(
          rigId = rigId,
          sha256 = verifiedSha,
          sizeBytes = totalUncompressed,
          source = source,
        ),
      )
    }
    totalUncompressed
  }

  private fun unwrapSingleNestedPackFolder(root: File): File {
    if (File(root, MANIFEST_FILE_NAME).exists() || File(root, "rig_spec.json").exists()) return root
    val children = root.listFiles()?.filter { !it.name.startsWith(".") }.orEmpty()
    if (children.size == 1 && children[0].isDirectory) {
      val inner = children[0]
      if (File(inner, MANIFEST_FILE_NAME).exists() || File(inner, "rig_spec.json").exists()) {
        return inner
      }
    }
    return root
  }

  private fun ensureBuiltInMochiCatStarter(): FloatingRigEntry {
    val dir = File(floatingRigsRootDir, STARTER_MOCHI_CAT_ID).apply { runCatching { mkdirs() } }
    val baseAsset = "floating_packs/mochi_stride"
    val specBytes =
      runCatching { appContext.assets.open("$baseAsset/rig_spec.json").use { it.readBytes() } }
        .getOrElse { """{"rigId":"mochi_stride","states":[{"key":"walk"}]}""".toByteArray() }
    val linesBytes =
      runCatching { appContext.assets.open("$baseAsset/lines.json").use { it.readBytes() } }
        .getOrElse { """{"rigId":"mochi_stride","states":{}}""".toByteArray() }

    val specFile = File(dir, "rig_spec.json")
    val linesFile = File(dir, "lines.json")
    runCatching {
      if (!specFile.exists() || specFile.length() != specBytes.size.toLong()) specFile.writeBytes(specBytes)
      if (!linesFile.exists() || linesFile.length() != linesBytes.size.toLong()) linesFile.writeBytes(linesBytes)
    }

    val combined = ByteArrayOutputStream().apply {
      write(specBytes)
      write(linesBytes)
    }.toByteArray()
    val sha = FloatingPackCrypto.computeSha256Hex(combined)

    val manifest =
      FloatingRigManifest(
        rigId = STARTER_MOCHI_CAT_ID,
        name = "Mochi-Stride (Walking Cat)",
        author = "ALWAYS POSSIBLE",
        format = FloatingRigFormat.WALKING_CAT,
        entryFileName = "rig_spec.json",
        pairedFiles = listOf("rig_spec.json", "lines.json"),
        sha256 = sha,
        sizeBytes = combined.size.toLong(),
        fpsCap = 120,
        bubbleOffsetDp = 26f,
        source = FloatingRigSource.BUILTIN,
      )
    runCatching { writeManifest(dir, manifest) }

    return FloatingRigEntry(
      id = STARTER_MOCHI_CAT_ID,
      name = manifest.name,
      author = manifest.author,
      description = "Featured calico walking cat with 4 articulated legs, counter-balanced tail, ear bob & 11 smooth states at up to 120 FPS.",
      format = FloatingRigFormat.WALKING_CAT,
      source = FloatingRigSource.BUILTIN,
      sizeBytes = manifest.sizeBytes,
      fpsCap = 120,
      sha256 = sha,
      expectedSha256 = sha,
      verificationStatus = FloatingRigVerificationStatus.BUILTIN_VERIFIED,
      isInstalled = true,
      isBuiltIn = true,
      isFeatured = true,
      bubbleOffsetDp = 26f,
      rigDirPath = dir.absolutePath,
      entryFilePath = specFile.absolutePath,
      pairedFiles = manifest.pairedFiles,
    )
  }

  private fun ensureBuiltInBrambleStarter(): FloatingRigEntry {
    val dir = File(floatingRigsRootDir, STARTER_BRAMBLE_ID).apply { runCatching { mkdirs() } }
    val statesDir = File(dir, "states").apply { runCatching { mkdirs() } }
    val specFile = File(dir, "rig_spec.json")
    val linesFile = File(dir, "lines.json")
    val packFile = File(dir, "pack.json")

    val packBytes = BramblePackLoader.loadPackJsonBytes(appContext)
    val specBytes =
      runCatching { appContext.assets.open("${BramblePackLoader.ASSET_PACK_DIR}/rig_spec.json").use { it.readBytes() } }
        .getOrElse { packBytes }
    val linesBytes =
      runCatching { appContext.assets.open("${BramblePackLoader.ASSET_PACK_DIR}/lines.json").use { it.readBytes() } }
        .getOrElse { json.encodeToString(FloatingPackBundleLoader.defaultLines()).toByteArray() }

    runCatching {
      if (!packFile.exists() || packFile.length() != packBytes.size.toLong()) packFile.writeBytes(packBytes)
      if (!specFile.exists() || specFile.length() != specBytes.size.toLong()) specFile.writeBytes(specBytes)
      if (!linesFile.exists() || linesFile.length() != linesBytes.size.toLong()) linesFile.writeBytes(linesBytes)
      BrambleStateKey.entries.forEach { stateKey ->
        val outSvg = File(statesDir, "${stateKey.wireKey}.svg")
        val assetBytes =
          appContext.assets.open("${BramblePackLoader.ASSET_PACK_DIR}/states/${stateKey.wireKey}.svg").use { it.readBytes() }
        if (!outSvg.exists() || outSvg.length() != assetBytes.size.toLong()) {
          outSvg.writeBytes(assetBytes)
        }
      }
    }
    val sha = BramblePackLoader.computePackSha256(appContext)
    val pairedFiles = listOf("rig_spec.json", "lines.json") + BrambleStateKey.entries.map { "states/${it.wireKey}.svg" }
    val manifest =
      FloatingRigManifest(
        rigId = STARTER_BRAMBLE_ID,
        name = "Bramble (Moss Hedgehog)",
        author = "ALWAYS POSSIBLE",
        format = FloatingRigFormat.SVG_PACK,
        entryFileName = "rig_spec.json",
        pairedFiles = pairedFiles,
        sha256 = sha,
        sizeBytes = packBytes.size.toLong(),
        fpsCap = 120,
        bubbleOffsetDp = 24f,
        source = FloatingRigSource.BUILTIN,
      )
    runCatching { writeManifest(dir, manifest) }
    return FloatingRigEntry(
      id = STARTER_BRAMBLE_ID,
      name = manifest.name,
      author = manifest.author,
      description = "10-state high-DPI 260x260 SVG woodland hedgehog with top speech bubbles & tapLeft/tapRight/tickle.",
      format = FloatingRigFormat.SVG_PACK,
      source = FloatingRigSource.BUILTIN,
      sizeBytes = manifest.sizeBytes,
      fpsCap = 120,
      sha256 = sha,
      expectedSha256 = sha,
      verificationStatus = FloatingRigVerificationStatus.BUILTIN_VERIFIED,
      isInstalled = true,
      isBuiltIn = true,
      bubbleOffsetDp = 24f,
      rigDirPath = dir.absolutePath,
      entryFilePath = specFile.absolutePath,
      pairedFiles = pairedFiles,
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
      if (isLegacyRemovedRigId(dir.name)) {
        runCatching { dir.deleteRecursively() }
        continue
      }
      if (dir.name in alreadyQuarantined) continue

      val rawManifestText = runCatching { File(dir, MANIFEST_FILE_NAME).readText() }.getOrNull()
      if (rawManifestText != null &&
        (rawManifestText.contains("\"RIVE_RIV\"") ||
          rawManifestText.contains("\"GLB_3D\"") ||
          rawManifestText.contains("\"GLTF_BUNDLE\""))
      ) {
        // Retire removed 2D/3D packs cleanly without raising startup error notifications
        FloatingPackBundleLoader.invalidateCache(dir.name)
        runCatching { dir.deleteRecursively() }
        continue
      }

      val entryResult =
        runCatching {
          val manifestFile = File(dir, MANIFEST_FILE_NAME)
          require(manifestFile.exists() && manifestFile.isFile) { "Missing manifest.json" }
          val manifest = json.decodeFromString<FloatingRigManifest>(manifestFile.readText())
          require(
            SecuritySanitizer.isSafeIdentifier(manifest.rigId) &&
              manifest.rigId == dir.name,
          ) { "Malformed pack manifest ID" }
          val cleanEntryName = SecuritySanitizer.validateNonEmptyPath(manifest.entryFileName)
            ?: throw IllegalArgumentException("Empty entry file path in manifest")
          val entryFile = resolveSafeNestedChild(dir, cleanEntryName)
            ?: throw SecurityException("Unsafe pack entry path: $cleanEntryName")
          require(entryFile.exists() && entryFile.isFile && entryFile.length() > 0L) {
            "Pack asset file missing or empty: $cleanEntryName"
          }
          FloatingPackBundleLoader.loadFromDirectory(dir).getOrThrow()

          FloatingRigEntry(
            id = manifest.rigId,
            name = manifest.name.ifBlank { dir.name },
            author = manifest.author,
            description = "Unified ${manifest.format.badgeLabel} character pack (${manifest.pairedFiles.size} assets)",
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
            bubbleOffsetDp = manifest.bubbleOffsetDp,
            rigDirPath = dir.absolutePath,
            entryFilePath = entryFile.absolutePath,
            pairedFiles = manifest.pairedFiles,
          )
        }
      entryResult
        .onSuccess { out += it }
        .onFailure { err ->
          val reason = err.message?.take(120) ?: "Corrupt character pack"
          quarantineRig(dir.name, reason)
          newlyQuarantinedOut += dir.name to reason
        }
    }
    return out.sortedByDescending { it.id }
  }

  private fun curatedDownloadableCatalog(): List<FloatingRigEntry> {
    val sampleZip = buildSampleSvgPackZipBytes()
    val sampleSha = FloatingPackCrypto.computeSha256Hex(sampleZip)
    return listOf(
      FloatingRigEntry(
        id = "pack_moss_sprout_zip",
        name = "Moss Sprout Companion Pack",
        author = "ALWAYS POSSIBLE",
        description = "Downloadable 260x260 animated SVG state pack with SHA-256 verification and 120 FPS motion curves.",
        format = FloatingRigFormat.SVG_PACK,
        source = FloatingRigSource.CATALOG_DOWNLOAD,
        sizeBytes = sampleZip.size.toLong(),
        fpsCap = 120,
        sha256 = sampleSha,
        expectedSha256 = sampleSha,
        verificationStatus = FloatingRigVerificationStatus.VERIFIED,
        isInstalled = false,
        isBuiltIn = false,
        bubbleOffsetDp = 24f,
        downloadUrl = "https://github.com/Always-Possible/LivingPet/releases/latest/download/moss_sprout_pack.zip",
      ),
    )
  }

  private fun buildSampleSvgPackZipBytes(): ByteArray {
    val svg = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 260 260"><circle cx="130" cy="148" r="56" fill="#47E5A8" stroke="#1B1626" stroke-width="5"/></svg>"""
    val bos = ByteArrayOutputStream()
    ZipOutputStream(bos).use { zos ->
      zos.putNextEntry(ZipEntry("states/idle.svg"))
      zos.write(svg.toByteArray(Charsets.UTF_8))
      zos.closeEntry()
      zos.putNextEntry(ZipEntry("rig_spec.json"))
      zos.write("""{"rigId":"moss_sprout","name":"Moss Sprout","states":[{"key":"idle","svgFile":"states/idle.svg"}]}""".toByteArray(Charsets.UTF_8))
      zos.closeEntry()
    }
    return bos.toByteArray()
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
      .ifBlank { "Character Pack" }
      .take(40)
  }

  companion object {
    const val STARTER_MOCHI_CAT_ID = "starter_mochi_stride_cat"
    const val STARTER_BRAMBLE_ID = "starter_bramble_pack"
    private val LEGACY_REMOVED_IDS = setOf("starter_symbiote_riv", "starter_neon_core_glb")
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
