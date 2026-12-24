/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Floating Pack Security / SHA-256 Digest Helpers
 */
package com.manas.livingpet.floating

import java.io.File
import java.security.MessageDigest
import java.util.Locale

object FloatingPackCrypto {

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
}
