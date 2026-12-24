/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Rig Domain Models & Telemetry Contracts
 */
package com.manas.livingpet.floating

import kotlinx.serialization.Serializable

@Serializable
enum class FloatingRigFormat(val badgeLabel: String) {
  WALKING_CAT("Articulated Pack"),
  SVG_PACK("Vector SVG Pack"),
  PNG_PACK("Multi-Frame PNG"),
}

@Serializable
enum class FloatingRigSource(val label: String) {
  BUILTIN("Built-in Starter"),
  IMPORTED("Local Import"),
  CATALOG_DOWNLOAD("Floating Store"),
}

@Serializable
enum class FloatingRigVerificationStatus(val badgeLabel: String) {
  VERIFIED("SHA-256 Verified"),
  BUILTIN_VERIFIED("Built-in Verified"),
  UNVERIFIED("Unverified"),
  FAILED("SHA-256 Mismatch"),
}

@Serializable
enum class FloatingEmotionType(val label: String, val accentHex: String) {
  IDLE("Idle", "#00F0FF"),
  PAT("Pat", "#FF5CA8"),
  CHARGING("Charging", "#47E5A8"),
  LOW_BATTERY("Low-Bat", "#FFAA2B"),
  ALERT("Alert", "#FF476F"),
  SLEEP("Sleep", "#5B8CFF"),
  PAUSED("Paused", "#8D96A8"),
}

@Serializable
enum class FloatingFpsCap(val targetHz: Int, val label: String) {
  AUTO_120(120, "Auto (120 FPS)"),
  FPS_120(120, "120 FPS"),
  FPS_90(90, "90 FPS"),
  FPS_60(60, "60 FPS"),
  FPS_30(30, "30 FPS"),
}

@Serializable
data class FloatingRigManifest(
  val schemaVersion: Int = 1,
  val rigId: String,
  val name: String,
  val author: String = "ALWAYS POSSIBLE",
  val format: FloatingRigFormat,
  val entryFileName: String,
  val pairedFiles: List<String> = emptyList(),
  val sha256: String,
  val sizeBytes: Long,
  val fpsCap: Int = 120,
  val bubbleOffsetDp: Float = 24f,
  val supportedEmotions: List<FloatingEmotionType> =
    listOf(
      FloatingEmotionType.IDLE,
      FloatingEmotionType.PAT,
      FloatingEmotionType.CHARGING,
      FloatingEmotionType.LOW_BATTERY,
      FloatingEmotionType.ALERT,
      FloatingEmotionType.SLEEP,
    ),
  val source: FloatingRigSource = FloatingRigSource.IMPORTED,
  val createdAtMs: Long = System.currentTimeMillis(),
)

data class FloatingRigEntry(
  val id: String,
  val name: String,
  val author: String,
  val description: String,
  val format: FloatingRigFormat,
  val source: FloatingRigSource,
  val sizeBytes: Long,
  val fpsCap: Int,
  val sha256: String,
  val expectedSha256: String? = null,
  val verificationStatus: FloatingRigVerificationStatus,
  val isInstalled: Boolean,
  val isBuiltIn: Boolean,
  val isFeatured: Boolean = false,
  val bubbleOffsetDp: Float = 24f,
  val rigDirPath: String? = null,
  val entryFilePath: String? = null,
  val pairedFiles: List<String> = emptyList(),
  val downloadUrl: String? = null,
  val isDownloading: Boolean = false,
  val downloadProgress: Float = 0f,
  val resumablePartialBytes: Long = 0L,
  val supportedEmotions: List<FloatingEmotionType> =
    listOf(
      FloatingEmotionType.IDLE,
      FloatingEmotionType.PAT,
      FloatingEmotionType.CHARGING,
      FloatingEmotionType.LOW_BATTERY,
      FloatingEmotionType.ALERT,
      FloatingEmotionType.SLEEP,
    ),
)

data class FloatingRigDiagnostic(
  val failedRigId: String,
  val failedRigName: String,
  val reason: String,
  val fallbackRigId: String,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class FloatingDownloadPrompt(
  val rigId: String,
  val rigName: String,
  val sizeBytes: Long,
  val networkLabel: String,
)

data class FloatingStoreUiState(
  val rigs: List<FloatingRigEntry> = emptyList(),
  val activeRigId: String = "starter_mochi_stride_cat",
  val userFpsCap: FloatingFpsCap = FloatingFpsCap.AUTO_120,
  val statusMessage: String? = null,
  val isErrorStatus: Boolean = false,
  val isImporting: Boolean = false,
  val diagnostic: FloatingRigDiagnostic? = null,
  val meteredPrompt: FloatingDownloadPrompt? = null,
)
