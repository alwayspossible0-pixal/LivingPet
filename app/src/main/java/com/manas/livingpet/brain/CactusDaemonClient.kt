/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Brain / Single-Flight Raw Socket HTTP/1.1 Daemon Client & Self-Heal Watchdog
 */
package com.manas.livingpet.brain

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.manas.livingpet.security.SecuritySanitizer

/**
 * Hardened single-flight raw HTTP/1.1 `Socket` client for `livingpet_cactus` (`127.0.0.1:<activePort>`).
 * - Replaces keep-alive OkHttp pooling with raw `java.net.Socket` requests using explicit
 *   `Connection: close`, `Accept-Encoding: identity`, `Content-Type: application/json`, and
 *   explicit `Content-Length`, plus `5_000ms` connect and `30_000ms` read (`soTimeout`) timeouts.
 * - Reads response bytes until EOF and extracts balanced JSON `{...}` cleanly even when the C++
 *   daemon closes the socket immediately after flushing without a `Content-Length` header.
 * - Guards `/reset` + `/complete` (plus optional watchdog respawn + single retry) inside [inferenceMutex].
 * - Treats `/reset` errors other than TCP `ConnectException` as non-fatal so `/complete` still runs.
 * - Triggers cooldown-gated auto-respawn (`15s`) ONLY when TCP connect fails or `/complete` returns
 *   zero valid JSON bytes.
 */
class CactusDaemonClient(
  private val daemonManager: CactusDaemonManager,
  private val baseUrl: String? = null,
  private val portProbe: (Int) -> Boolean = { timeoutMs -> daemonManager.isDaemonReachable(timeoutMs) },
  private val ensureRunningFn: suspend () -> Boolean = { daemonManager.ensureRunning() },
  private val respawnWithCooldownFn: suspend (Long) -> Boolean = { nowMs ->
    daemonManager.respawnAfterCrashWithCooldown(nowMs = nowMs, reachabilityProbe = portProbe)
  },
  private val clockMs: () -> Long = { System.currentTimeMillis() },
) {

  data class HttpCallResult(
    val rawBody: String?,
    val error: String?,
    val isStreamFailure: Boolean = false,
    val isCoalescedBusy: Boolean = false,
    val didAutoRespawn: Boolean = false,
    val recoveredAfterRespawn: Boolean = false,
    val daemonAlive: Boolean = false,
  )

  data class SocketClientConfig(
    val connectTimeoutMs: Int,
    val readTimeoutMs: Int,
    val connectionHeader: String,
    val acceptEncodingHeader: String,
    val defaultMaxTokens: Int,
  )

  private val inferenceMutex = Mutex()

  internal fun socketConfigForVerification(): SocketClientConfig =
    SocketClientConfig(
      connectTimeoutMs = CONNECT_TIMEOUT_MS,
      readTimeoutMs = READ_TIMEOUT_MS,
      connectionHeader = "close",
      acceptEncodingHeader = "identity",
      defaultMaxTokens = DEFAULT_MAX_TOKENS,
    )

  internal fun resolveBaseUrl(): String = baseUrl ?: daemonManager.baseUrl()

  internal fun isMutexLocked(): Boolean = inferenceMutex.isLocked

  internal fun buildCompleteRequestBody(
    promptText: String,
    maxTokensOverride: Int? = DEFAULT_MAX_TOKENS,
  ): String {
    val fields = linkedMapOf<String, JsonPrimitive>("input" to JsonPrimitive(promptText))
    if (maxTokensOverride != null && maxTokensOverride > 0) {
      fields["max_tokens"] = JsonPrimitive(maxTokensOverride)
    }
    return JsonObject(fields).toString()
  }

  internal fun isStreamOrConnectionFailure(error: String?, isStreamFlag: Boolean): Boolean {
    if (isStreamFlag) return true
    val msg = error?.lowercase(Locale.US) ?: return false
    return msg.contains("unexpected end of stream") ||
      msg.contains("unexpected end") ||
      msg.contains("eof") ||
      msg.contains("broken pipe") ||
      msg.contains("connection reset") ||
      msg.contains("stream was reset") ||
      msg.contains("socket closed") ||
      msg.contains("connectexception") ||
      msg.contains("failed to connect") ||
      msg.contains("connection refused") ||
      msg.contains("timeout") ||
      msg.contains("timed out") ||
      msg.contains("sockettimeoutexception") ||
      msg.contains("no valid json") ||
      msg.contains("empty response")
  }

  /**
   * Executes a single-flight `POST /reset` + `POST /complete` request with optional background tick
   * coalescing and automatic dead-daemon watchdog respawn + single retry.
   */
  suspend fun executeResetAndComplete(
    compactPromptJson: String,
    maxTokensOverride: Int? = DEFAULT_MAX_TOKENS,
    coalesceIfBusy: Boolean = false,
    directRequester: (suspend (String, Int?) -> HttpCallResult)? = null,
  ): HttpCallResult {
    if (coalesceIfBusy) {
      if (!inferenceMutex.tryLock()) {
        return HttpCallResult(
          rawBody = null,
          error = "Background tick coalesced (inference in flight)",
          isCoalescedBusy = true,
          daemonAlive = portProbe(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS),
        )
      }
    } else {
      inferenceMutex.lock()
    }

    try {
      val runOnce: suspend () -> HttpCallResult = {
        directRequester?.invoke(compactPromptJson, maxTokensOverride)
          ?: performRawResetAndComplete(compactPromptJson, maxTokensOverride)
      }

      if (directRequester == null && !portProbe(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)) {
        val up = ensureRunningFn()
        if (!up && !portProbe(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)) {
          return HttpCallResult(
            rawBody = null,
            error = "Daemon unreachable on 127.0.0.1:${daemonManager.activePort}",
            isStreamFailure = true,
            daemonAlive = false,
          )
        }
      }

      val first = runOnce()
      val hasValidJson = extractBalancedJsonObject(first.rawBody) != null
      val shouldRespawnWatchdog =
        !hasValidJson && isStreamOrConnectionFailure(first.error, first.isStreamFailure)
      if (!shouldRespawnWatchdog) {
        return first.copy(daemonAlive = first.error == null || portProbe(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS))
      }

      // Watchdog path on TCP ConnectException or zero valid JSON bytes from /complete
      val aliveImmediately = portProbe(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)
      val respawned = respawnWithCooldownFn(clockMs())
      val aliveAfterRespawn =
        if (respawned) true
        else portProbe(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)

      if (!aliveAfterRespawn) {
        return first.copy(
          didAutoRespawn = false,
          recoveredAfterRespawn = false,
          daemonAlive = aliveImmediately,
        )
      }

      if (RETRY_SETTLE_DELAY_MS > 0L) {
        delay(RETRY_SETTLE_DELAY_MS)
      }

      // Execute ONE clean /reset + /complete retry once daemon port is ONLINE
      val retry = runOnce()
      val recovered = retry.error == null && extractBalancedJsonObject(retry.rawBody) != null
      val alivePostRetry = recovered || portProbe(CactusDaemonManager.TCP_PROBE_TIMEOUT_MS)
      return retry.copy(
        didAutoRespawn = !aliveImmediately || respawned,
        recoveredAfterRespawn = recovered,
        daemonAlive = alivePostRetry,
      )
    } finally {
      inferenceMutex.unlock()
    }
  }

  private fun performRawResetAndComplete(
    compactPromptJson: String,
    maxTokensOverride: Int?,
  ): HttpCallResult {
    val activeBaseUrl = resolveBaseUrl()
    val uri = runCatching { URI(activeBaseUrl.trim()) }.getOrNull()
    val host = uri?.host
    val port = uri?.port ?: -1
    val validLoopback =
      (host == "127.0.0.1" || host == "localhost") &&
        port in 1..65535 &&
        (host != "127.0.0.1" ||
          SecuritySanitizer.isValidLocalDaemonBaseUrl(activeBaseUrl, port))
    if (!validLoopback || host == null) {
      return HttpCallResult(null, "Daemon base URL failed loopback policy check")
    }

    // Step A: Best-effort POST /reset (only TCP connect failures abort early)
    val resetOutcome = executeRawSocketPost(host = host, port = port, path = "/reset", body = "")
    if (resetOutcome.isTcpConnectFailure) {
      return HttpCallResult(
        rawBody = null,
        error = "POST /reset TCP connect failed (${resetOutcome.error ?: "unreachable"})",
        isStreamFailure = true,
        daemonAlive = false,
      )
    }

    // Step B: POST /complete with max_tokens = 384 (plus 4xx compatibility fallback)
    val payload = buildCompleteRequestBody(compactPromptJson, maxTokensOverride)
    val completeOutcome = executeRawSocketPost(host = host, port = port, path = "/complete", body = payload)
    if (maxTokensOverride != null &&
      completeOutcome.httpCode != null &&
      completeOutcome.httpCode in 400..499 &&
      !completeOutcome.isTcpConnectFailure
    ) {
      executeRawSocketPost(host = host, port = port, path = "/reset", body = "")
      val retryOutcome =
        executeRawSocketPost(
          host = host,
          port = port,
          path = "/complete",
          body = buildCompleteRequestBody(compactPromptJson, null),
        )
      return mapCompleteOutcome(retryOutcome)
    }
    return mapCompleteOutcome(completeOutcome)
  }

  private fun mapCompleteOutcome(raw: RawHttpOutcome): HttpCallResult {
    if (raw.isTcpConnectFailure) {
      return HttpCallResult(
        rawBody = null,
        error = raw.error ?: "ConnectException: daemon unreachable",
        isStreamFailure = true,
        daemonAlive = false,
      )
    }
    val validJson = extractBalancedJsonObject(raw.body)
    if (validJson != null && (raw.httpCode == null || raw.httpCode in 200..299)) {
      return HttpCallResult(
        rawBody = raw.body,
        error = null,
        isStreamFailure = false,
        daemonAlive = true,
      )
    }
    if (raw.httpCode != null && raw.httpCode !in 200..299) {
      return HttpCallResult(
        rawBody = raw.body,
        error = "HTTP ${raw.httpCode}",
        isStreamFailure = false,
        daemonAlive = true,
      )
    }
    return HttpCallResult(
      rawBody = null,
      error = raw.error ?: "EOF / zero valid JSON bytes returned from /complete",
      isStreamFailure = true,
      daemonAlive = false,
    )
  }

  internal data class RawHttpOutcome(
    val httpCode: Int? = null,
    val body: String? = null,
    val error: String? = null,
    val isTcpConnectFailure: Boolean = false,
  )

  internal fun executeRawSocketPost(
    host: String,
    port: Int,
    path: String,
    body: String,
    connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    readTimeoutMs: Int = READ_TIMEOUT_MS,
  ): RawHttpOutcome {
    val bodyBytes = body.toByteArray(Charsets.UTF_8)
    val socket = Socket()
    return try {
      socket.tcpNoDelay = true
      socket.soTimeout = readTimeoutMs
      socket.connect(InetSocketAddress(host, port), connectTimeoutMs)

      val requestHeaders =
        buildString {
          append("POST ").append(path).append(" HTTP/1.1\r\n")
          append("Host: ").append(host).append(':').append(port).append("\r\n")
          append("Connection: close\r\n")
          append("Accept-Encoding: identity\r\n")
          append("Content-Type: application/json\r\n")
          append("Content-Length: ").append(bodyBytes.size).append("\r\n")
          append("\r\n")
        }.toByteArray(Charsets.US_ASCII)

      val out = socket.getOutputStream()
      out.write(requestHeaders)
      if (bodyBytes.isNotEmpty()) {
        out.write(bodyBytes)
      }
      out.flush()

      val received = ByteArrayOutputStream()
      val buf = ByteArray(4096)
      var streamError: String? = null
      val input = socket.getInputStream()
      try {
        while (true) {
          val n = input.read(buf)
          if (n == -1) break
          if (n > 0) {
            received.write(buf, 0, n)
          }
        }
      } catch (e: EOFException) {
        streamError = "EOFException: ${e.message ?: "unexpected end of stream"}"
      } catch (e: SocketTimeoutException) {
        if (received.size() == 0) {
          return RawHttpOutcome(error = "SocketTimeoutException: ${e.message ?: "timed out"}")
        }
        streamError = "SocketTimeoutException: ${e.message ?: "timed out"}"
      } catch (e: IOException) {
        if (received.size() == 0) {
          return RawHttpOutcome(error = "${e.javaClass.simpleName}: ${e.message ?: "stream reset"}")
        }
        streamError = "${e.javaClass.simpleName}: ${e.message ?: "stream closed"}"
      }

      parseRawHttpResponse(received.toByteArray(), streamError)
    } catch (e: ConnectException) {
      RawHttpOutcome(
        error = "ConnectException: ${e.message ?: "connection refused"}",
        isTcpConnectFailure = true,
      )
    } catch (e: NoRouteToHostException) {
      RawHttpOutcome(
        error = "NoRouteToHostException: ${e.message ?: "no route"}",
        isTcpConnectFailure = true,
      )
    } catch (e: UnknownHostException) {
      RawHttpOutcome(
        error = "UnknownHostException: ${e.message ?: "unknown host"}",
        isTcpConnectFailure = true,
      )
    } catch (e: SocketTimeoutException) {
      RawHttpOutcome(
        error = "SocketTimeoutException: ${e.message ?: "timed out"}",
      )
    } catch (e: IOException) {
      RawHttpOutcome(
        error = "${e.javaClass.simpleName}: ${e.message ?: "socket error"}",
      )
    } catch (t: Throwable) {
      RawHttpOutcome(
        error = "${t.javaClass.simpleName}: ${t.message ?: "request failed"}",
      )
    } finally {
      runCatching { socket.close() }
    }
  }

  internal fun parseRawHttpResponse(
    rawBytes: ByteArray,
    trailingStreamError: String? = null,
  ): RawHttpOutcome {
    if (rawBytes.isEmpty()) {
      return RawHttpOutcome(
        body = null,
        error = trailingStreamError ?: "EOF: empty response",
      )
    }

    val fullText = String(rawBytes, Charsets.UTF_8)
    val crlfSep = fullText.indexOf("\r\n\r\n")
    val lfSep = if (crlfSep < 0) fullText.indexOf("\n\n") else -1
    val sepIdx: Int
    val sepLen: Int
    if (crlfSep >= 0) {
      sepIdx = crlfSep
      sepLen = 4
    } else if (lfSep >= 0) {
      sepIdx = lfSep
      sepLen = 2
    } else {
      val bareJson = extractBalancedJsonObject(fullText)
      return if (bareJson != null) {
        RawHttpOutcome(httpCode = 200, body = bareJson, error = null)
      } else {
        RawHttpOutcome(body = null, error = trailingStreamError ?: "Incomplete HTTP headers / no valid JSON")
      }
    }

    val headerBlock = fullText.substring(0, sepIdx)
    val headerLines = headerBlock.lines()
    val statusLine = headerLines.firstOrNull().orEmpty()
    val statusCode =
      Regex("""HTTP/\d+(?:\.\d+)?\s+(\d{3})""")
        .find(statusLine)
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
    val isChunked =
      headerLines.any {
        it.startsWith("Transfer-Encoding:", ignoreCase = true) &&
          it.contains("chunked", ignoreCase = true)
      }

    val rawBodySlice = fullText.substring(sepIdx + sepLen)
    val bodyText =
      if (isChunked) decodeChunkedBodyGracefully(rawBodySlice)
      else rawBodySlice

    val balancedJson = extractBalancedJsonObject(bodyText)
    if (balancedJson != null && (statusCode == null || statusCode in 200..299)) {
      return RawHttpOutcome(
        httpCode = statusCode ?: 200,
        body = bodyText.trim(),
        error = null,
      )
    }

    if (statusCode != null && statusCode in 200..299 && bodyText.isBlank()) {
      return RawHttpOutcome(
        httpCode = statusCode,
        body = "",
        error = trailingStreamError,
      )
    }

    if (statusCode != null && statusCode !in 200..299) {
      return RawHttpOutcome(
        httpCode = statusCode,
        body = bodyText,
        error = "HTTP $statusCode",
      )
    }

    return RawHttpOutcome(
      httpCode = statusCode,
      body = bodyText,
      error = trailingStreamError ?: "No valid JSON object in daemon response",
    )
  }

  private fun decodeChunkedBodyGracefully(chunkedText: String): String {
    val decoded = StringBuilder()
    var cursor = 0
    val len = chunkedText.length
    var parsedAnyChunk = false
    while (cursor < len) {
      val lineEnd = chunkedText.indexOf('\n', cursor)
      if (lineEnd < 0) break
      val sizeLine = chunkedText.substring(cursor, lineEnd).trim().substringBefore(';').trim()
      val chunkSize = sizeLine.toIntOrNull(16) ?: break
      parsedAnyChunk = true
      cursor = lineEnd + 1
      if (chunkSize == 0) break
      val end = (cursor + chunkSize).coerceAtMost(len)
      decoded.append(chunkedText, cursor, end)
      cursor = end
      if (cursor < len && chunkedText[cursor] == '\r') cursor++
      if (cursor < len && chunkedText[cursor] == '\n') cursor++
    }
    return if (parsedAnyChunk && decoded.isNotEmpty()) decoded.toString() else chunkedText
  }

  internal fun extractBalancedJsonObject(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val start = raw.indexOf('{')
    if (start < 0) return null
    var depth = 0
    var inString = false
    var escaped = false
    for (i in start until raw.length) {
      val ch = raw[i]
      if (inString) {
        if (escaped) {
          escaped = false
        } else if (ch == '\\') {
          escaped = true
        } else if (ch == '"') {
          inString = false
        }
      } else {
        when (ch) {
          '"' -> inString = true
          '{' -> depth++
          '}' -> {
            depth--
            if (depth == 0) {
              return raw.substring(start, i + 1)
            }
          }
        }
      }
    }
    return null
  }

  companion object {
    const val CONNECT_TIMEOUT_SECONDS = 5L
    const val WRITE_TIMEOUT_SECONDS = 10L
    const val READ_TIMEOUT_SECONDS = 30L
    const val CONNECT_TIMEOUT_MS = 5_000
    const val READ_TIMEOUT_MS = 30_000
    const val DEFAULT_MAX_TOKENS = CactusDaemonManager.DEFAULT_MAX_TOKENS
    const val RETRY_SETTLE_DELAY_MS = 80L
  }
}
