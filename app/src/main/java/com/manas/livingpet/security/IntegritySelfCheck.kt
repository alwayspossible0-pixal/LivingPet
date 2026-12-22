/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Security & Runtime Integrity Self-Check
 */
package com.manas.livingpet.security

import android.content.Context
import java.io.File
import com.manas.livingpet.R
import com.manas.livingpet.brain.AiNeonPetGenerator
import com.manas.livingpet.brain.CactusModelManager
import com.manas.livingpet.core.WidgetFrameLimits
import com.manas.livingpet.update.UpdateManager
import com.manas.livingpet.widget.WidgetPetRenderer

data class IntegrityCheckItem(
  val id: String,
  val label: String,
  val passed: Boolean,
  val detail: String,
)

data class IntegrityReport(
  val passed: Boolean,
  val brandOwner: String = AlwaysPossibleIdentity.BRAND_OWNER,
  val poweredBy: String = AlwaysPossibleIdentity.POWERED_BY,
  val checks: List<IntegrityCheckItem> = emptyList(),
  val summary: String = "${AlwaysPossibleIdentity.POWERED_BY} · Integrity Pending",
  val checkedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Non-blocking internal integrity and security self-check for ALWAYS POSSIBLE.
 * Verifies brand attribution, path isolation, HTTPS/TLS transport rules, secret redaction,
 * and RemoteViews Binder budget invariants without disrupting normal app operation.
 */
object IntegritySelfCheck {

  fun run(context: Context): IntegrityReport {
    val checks = ArrayList<IntegrityCheckItem>(5)

    // 1. ALWAYS POSSIBLE brand & string resource consistency
    val brandCheck =
      runCatching {
        val strPowered = context.getString(R.string.powered_by_always_possible)
        val ok =
          AlwaysPossibleIdentity.BRAND_OWNER == "ALWAYS POSSIBLE" &&
            AlwaysPossibleIdentity.POWERED_BY == "Powered by ALWAYS POSSIBLE" &&
            strPowered == AlwaysPossibleIdentity.POWERED_BY
        IntegrityCheckItem(
          id = "brand_identity",
          label = "ALWAYS POSSIBLE Attribution",
          passed = ok,
          detail = if (ok) AlwaysPossibleIdentity.POWERED_BY else "Attribution mismatch",
        )
      }.getOrElse {
        IntegrityCheckItem("brand_identity", "ALWAYS POSSIBLE Attribution", false, "Resource read failed")
      }
    checks.add(brandCheck)

    // 2. Storage vault & path-traversal isolation
    val storageCheck =
      runCatching {
        val storeDir = File(context.noBackupFilesDir, "pet_store").apply { mkdirs() }
        val escaped = SecuritySanitizer.resolveSafeChild(storeDir, "../escape.riv")
        val valid = SecuritySanitizer.resolveSafeChild(storeDir, "sample_pet.riv")
        val ok =
          escaped == null &&
            valid != null &&
            SecuritySanitizer.isFileInsideDirectory(storeDir, valid) &&
            SecuritySanitizer.normalizeWebAssetPathPrefix("/stage") == "/stage/" &&
            SecuritySanitizer.normalizeDirectoryPathWithTrailingSlash(storeDir.canonicalPath)?.endsWith("/") == true
        IntegrityCheckItem(
          id = "path_isolation",
          label = "Vault Path Traversal Guard",
          passed = ok,
          detail = if (ok) "noBackupFilesDir canonical sandbox active" else "Path sandbox check failed",
        )
      }.getOrElse {
        IntegrityCheckItem("path_isolation", "Vault Path Traversal Guard", false, "Sandbox probe error")
      }
    checks.add(storageCheck)

    // 3. HTTPS-only external endpoints & local loopback isolation
    val transportCheck =
      runCatching {
        val httpsEndpointsOk =
          AiNeonPetGenerator.PUBLIC_ENDPOINTS.all { SecuritySanitizer.isSafeExternalHttpsUrl(it) } &&
            SecuritySanitizer.isSafeExternalHttpsUrl(CactusModelManager.DEFAULT_MODEL_URL) &&
            SecuritySanitizer.isSafeExternalHttpsUrl(CactusModelManager.DEFAULT_ENGINE_URL) &&
            SecuritySanitizer.isSafeExternalHttpsUrl(UpdateManager.GITHUB_RELEASES_API_URL)
        val blocksCleartext = !SecuritySanitizer.isSafeExternalHttpsUrl("http://example.com/model.cact")
        val modelMgr = CactusModelManager.getInstance(context)
        val livePort = modelMgr.activeDaemonPort
        val liveUrl = modelMgr.activeDaemonBaseUrl()
        val localDaemonScoped =
          livePort in com.manas.livingpet.brain.CactusDaemonManager.PORT_RANGE_START..com.manas.livingpet.brain.CactusDaemonManager.PORT_RANGE_END &&
            SecuritySanitizer.isValidLocalDaemonBaseUrl(liveUrl, livePort)
        val ok = httpsEndpointsOk && blocksCleartext && localDaemonScoped
        IntegrityCheckItem(
          id = "https_policy",
          label = "HTTPS/TLS Transport Policy",
          passed = ok,
          detail =
            if (ok) "Strict HTTPS external calls · :$livePort loopback-only"
            else "Transport policy invariant violated",
        )
      }.getOrElse {
        IntegrityCheckItem("https_policy", "HTTPS/TLS Transport Policy", false, "URL audit error")
      }
    checks.add(transportCheck)

    // 4. Secret redaction guard
    val redactionCheck =
      runCatching {
        val syntheticSecret = "gsk_" + "testTokenValue987654"
        val redacted = SecuritySanitizer.redactSecrets("Authorization: Bearer $syntheticSecret")
        val ok = !redacted.contains(syntheticSecret) && redacted.contains("[REDACTED")
        IntegrityCheckItem(
          id = "secret_redaction",
          label = "Secret & Token Redaction",
          passed = ok,
          detail = if (ok) "Logs & diagnostics strip bearer/API tokens" else "Redaction missed token",
        )
      }.getOrElse {
        IntegrityCheckItem("secret_redaction", "Secret & Token Redaction", false, "Redaction probe error")
      }
    checks.add(redactionCheck)

    // 5. Widget Binder & Frame Budget Invariant
    val binderCheck =
      runCatching {
        val ok =
          WidgetPetRenderer.FRAME_SIZE_PX == 144 &&
            WidgetFrameLimits.BUILT_IN_FRAME_COUNT == 6 &&
            WidgetFrameLimits.FLIP_INTERVAL_MS == 220L
        IntegrityCheckItem(
          id = "widget_budget",
          label = "Binder & Frame Invariants",
          passed = ok,
          detail = if (ok) "144px ARGB · 6F Neon & AI @ 220ms" else "Frame invariant mismatch",
        )
      }.getOrElse {
        IntegrityCheckItem("widget_budget", "Binder & Frame Invariants", false, "Invariant error")
      }
    checks.add(binderCheck)

    val passedCount = checks.count { it.passed }
    val allPassed = passedCount == checks.size
    return IntegrityReport(
      passed = allPassed,
      brandOwner = AlwaysPossibleIdentity.BRAND_OWNER,
      poweredBy = AlwaysPossibleIdentity.POWERED_BY,
      checks = checks,
      summary = "${AlwaysPossibleIdentity.POWERED_BY} · $passedCount/${checks.size} security invariants verified",
      checkedAtMs = System.currentTimeMillis(),
    )
  }
}
