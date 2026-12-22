/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Security & Input/Network/Path Hardening
 */
package com.manas.livingpet.security

import android.content.Context
import android.content.Intent
import java.io.File
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/**
 * Centralized input, URL, path, intent, and secret-redaction sanitizer.
 * Enforces HTTPS-only external transport, path-traversal protection, header-injection prevention,
 * and zero secret logging across Living Pet for ALWAYS POSSIBLE.
 */
object SecuritySanitizer {

  private const val MAX_PNG_DATA_URL_CHARS = 350_000
  private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9._-]{1,96}$")
  private val CONTROL_CHAR_REGEX = Regex("[\\u0000-\\u001F\\u007F]")
  private val API_KEY_PATTERN = Regex("(AIza[0-9A-Za-z_-]{10,}|gsk_[0-9A-Za-z_-]{10,})")
  private val BEARER_PATTERN = Regex("(?i)(Bearer\\s+)[^\\s\"']+")
  private val GOOGLE_HEADER_KEY_PATTERN = Regex("(?i)(x-goog-api-key\\s*[:=]\\s*)[^\\s\"']+")
  private val QUERY_KEY_PATTERN = Regex("(?i)([?&](?:key|api_key|token)=)[^&\\s\"']+")

  fun isSafeExternalHttpsUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty() || trimmed.length > 2048) return false
    if (CONTROL_CHAR_REGEX.containsMatchIn(trimmed)) return false
    if (trimmed.any { it.isWhitespace() }) return false

    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
    if (scheme != "https") return false
    if (!uri.userInfo.isNullOrEmpty()) return false

    val host = uri.host?.trim()?.lowercase(Locale.US) ?: return false
    if (host.isEmpty()) return false
    if (isLoopbackOrPrivateHostLiteral(host)) return false

    return true
  }

  fun isValidLocalDaemonBaseUrl(rawUrl: String, expectedPort: Int): Boolean {
    val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
    return uri.scheme?.equals("http", ignoreCase = true) == true &&
      uri.host == "127.0.0.1" &&
      uri.port == expectedPort
  }

  fun openVerifiedHttpsConnection(
    rawUrl: String,
    method: String = "GET",
    connectTimeoutMs: Int = 8_000,
    readTimeoutMs: Int = 15_000,
  ): HttpsURLConnection? {
    if (!isSafeExternalHttpsUrl(rawUrl)) return null
    val url = runCatching { URL(rawUrl.trim()) }.getOrNull() ?: return null
    val conn = runCatching { url.openConnection() as? HttpsURLConnection }.getOrNull() ?: return null
    conn.instanceFollowRedirects = false
    conn.useCaches = false
    conn.requestMethod = method
    conn.connectTimeout = connectTimeoutMs.coerceIn(1_000, 30_000)
    conn.readTimeout = readTimeoutMs.coerceIn(1_000, 45_000)
    return conn
  }

  fun sanitizePromptInput(raw: String, maxLen: Int = 120): String {
    return raw
      .replace(CONTROL_CHAR_REGEX, " ")
      .replace(Regex("\\s+"), " ")
      .trim()
      .take(maxLen)
  }

  fun sanitizeSingleLineHeaderValue(raw: String, maxLen: Int = 256): String {
    return raw
      .replace("\r", "")
      .replace("\n", "")
      .replace(CONTROL_CHAR_REGEX, "")
      .trim()
      .take(maxLen)
  }

  fun sanitizeFileName(raw: String, fallback: String = "pet.riv"): String {
    val leaf = raw.substringAfterLast('/').substringAfterLast('\\')
    val cleaned =
      leaf
        .replace(CONTROL_CHAR_REGEX, "")
        .replace("..", "")
        .replace(Regex("[^A-Za-z0-9._\\- ]"), "_")
        .trim()
        .take(96)
    return cleaned.ifBlank { fallback }
  }

  fun isSafeIdentifier(id: String): Boolean {
    return SAFE_ID_REGEX.matches(id) && !id.contains("..")
  }

  fun validateNonEmptyPath(rawPath: String?): String? {
    val trimmed = rawPath?.trim() ?: return null
    if (trimmed.isEmpty() || CONTROL_CHAR_REGEX.containsMatchIn(trimmed)) return null
    return trimmed
  }

  fun normalizeDirectoryPathWithTrailingSlash(rawPath: String?): String? {
    val clean = validateNonEmptyPath(rawPath)?.replace('\\', '/') ?: return null
    val trimmedRight = clean.trimEnd('/')
    return if (trimmedRight.isEmpty()) "/" else "$trimmedRight/"
  }

  fun normalizeWebAssetPathPrefix(rawPrefix: String?): String? {
    val clean = validateNonEmptyPath(rawPrefix)?.replace('\\', '/') ?: return null
    if (clean.contains("..")) return null
    val inner = clean.trim('/')
    return if (inner.isEmpty()) "/" else "/$inner/"
  }

  fun canonicalDirectoryPrefix(dir: File?): String? {
    if (dir == null) return null
    return runCatching {
      val canonical = dir.canonicalFile.path
      if (canonical.isBlank()) null
      else if (canonical.endsWith(File.separator)) canonical
      else canonical + File.separator
    }.getOrNull()
  }

  fun isFileInsideDirectory(parentDir: File?, targetFile: File?): Boolean {
    if (parentDir == null || targetFile == null) return false
    val parentPrefix = canonicalDirectoryPrefix(parentDir) ?: return false
    return runCatching {
      val targetPath = targetFile.canonicalFile.path
      targetPath.isNotBlank() && targetPath.startsWith(parentPrefix)
    }.getOrDefault(false)
  }

  fun resolveSafeChild(parentDir: File, relativeName: String): File? {
    val cleanName = relativeName.trim()
    if (cleanName.isEmpty() ||
      cleanName.contains('/') ||
      cleanName.contains('\\') ||
      cleanName.contains("..") ||
      CONTROL_CHAR_REGEX.containsMatchIn(cleanName)
    ) {
      return null
    }
    return runCatching {
      val candidate = File(parentDir.canonicalFile, cleanName).canonicalFile
      if (isFileInsideDirectory(parentDir, candidate)) candidate else null
    }.getOrNull()
  }

  fun isTrustedBroadcastAction(intent: Intent?, allowedActions: Set<String>): Boolean {
    val action = intent?.action ?: return false
    return action in allowedActions
  }

  fun isSelfPackageContext(context: Context, intent: Intent?): Boolean {
    val pkg = intent?.`package`
    return pkg == null || pkg == context.packageName
  }

  fun isValidPngDataUrl(dataUrl: String): Boolean {
    if (dataUrl.isBlank() || dataUrl.length > MAX_PNG_DATA_URL_CHARS) return false
    if (!dataUrl.startsWith("data:image/png;base64,", ignoreCase = true)) return false
    val payload = dataUrl.substringAfter("base64,", "")
    return payload.isNotEmpty()
  }

  fun redactSecrets(rawText: String?): String {
    if (rawText.isNullOrEmpty()) return ""
    var out = API_KEY_PATTERN.replace(rawText, "[REDACTED_KEY]")
    out = BEARER_PATTERN.replace(out, "$1[REDACTED]")
    out = GOOGLE_HEADER_KEY_PATTERN.replace(out, "$1[REDACTED]")
    out = QUERY_KEY_PATTERN.replace(out, "$1[REDACTED]")
    return out
  }

  private fun isLoopbackOrPrivateHostLiteral(host: String): Boolean {
    val normalized = host.removePrefix("[").removeSuffix("]")
    if (normalized == "localhost" || normalized == "::1" || normalized == "0.0.0.0") {
      return true
    }
    val ipv4Match = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(normalized)
    if (ipv4Match != null) {
      val octets = ipv4Match.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
      if (octets.size == 4 && octets.all { it in 0..255 }) {
        val a = octets[0]
        val b = octets[1]
        if (a == 10 || a == 127 || a == 0) return true
        if (a == 169 && b == 254) return true
        if (a == 192 && b == 168) return true
        if (a == 172 && b in 16..31) return true
      }
      return false
    }
    // Check InetAddress literal only (does not block DNS, avoids network I/O on validation)
    if (normalized.contains(':')) {
      return runCatching {
        val addr = InetAddress.getByName(normalized)
        addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress || addr.isAnyLocalAddress
      }.getOrDefault(true)
    }
    return false
  }
}
