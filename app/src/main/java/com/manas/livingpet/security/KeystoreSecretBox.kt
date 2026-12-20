/*
 * Powered by ALWAYS POSSIBLE
 * Owner: ALWAYS POSSIBLE
 * Layer: Security / Android Keystore AES-256-GCM Secret Storage
 */
package com.manas.livingpet.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Powered by ALWAYS POSSIBLE — Encrypts sensitive API credentials using Android Keystore
 * AES-256-GCM (`KeyProperties.KEY_ALGORITHM_AES`) with authenticated encryption, falling back
 * to a process-scoped app-bound AES-256-GCM key only under non-Android JVM unit-test runtimes
 * where `AndroidKeyStore` is absent.
 */
object KeystoreSecretBox {

  private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
  private const val KEY_ALIAS = "living_pet_always_possible_aes256_v1"
  private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
  private const val GCM_TAG_BITS = 128
  private const val GCM_IV_BYTES = 12
  private const val ENC_PREFIX = "v1:"
  private const val TEST_FALLBACK_PREFIX = "v1t:"

  fun encrypt(context: Context, plaintext: String): String {
    val clean = SecuritySanitizer.sanitizeSingleLineHeaderValue(plaintext, 512)
    if (clean.isEmpty()) return ""

    return runCatching {
      val key = getOrCreateKeystoreSecretKey()
      val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, key)
      val iv = cipher.iv
      val ciphertext = cipher.doFinal(clean.toByteArray(StandardCharsets.UTF_8))
      val combined = ByteArray(iv.size + ciphertext.size)
      System.arraycopy(iv, 0, combined, 0, iv.size)
      System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
      ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrElse {
      if (isRobolectricRuntime()) {
        encryptWithTestKey(context, clean)
      } else {
        ""
      }
    }
  }

  fun decrypt(context: Context, encoded: String?): String {
    if (encoded.isNullOrBlank()) return ""
    if (encoded.startsWith(ENC_PREFIX)) {
      return runCatching {
        val raw = Base64.decode(encoded.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
        if (raw.size <= GCM_IV_BYTES) return ""
        val iv = raw.copyOfRange(0, GCM_IV_BYTES)
        val ciphertext = raw.copyOfRange(GCM_IV_BYTES, raw.size)
        val key = getOrCreateKeystoreSecretKey()
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(ciphertext)
        SecuritySanitizer.sanitizeSingleLineHeaderValue(
          String(plainBytes, StandardCharsets.UTF_8),
          512,
        )
      }.getOrDefault("")
    }
    if (encoded.startsWith(TEST_FALLBACK_PREFIX) && isRobolectricRuntime()) {
      return decryptWithTestKey(context, encoded)
    }
    // Legacy plaintext fallback for seamless first-launch migration
    return SecuritySanitizer.sanitizeSingleLineHeaderValue(encoded, 512)
  }

  private fun getOrCreateKeystoreSecretKey(): SecretKey {
    val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
    val spec =
      KeyGenParameterSpec.Builder(
        KEY_ALIAS,
        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
      )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .setRandomizedEncryptionRequired(true)
        .build()
    generator.init(spec)
    return generator.generateKey()
  }

  private fun deriveTestAesKey(context: Context): SecretKeySpec {
    val digest =
      MessageDigest.getInstance("SHA-256")
        .digest("${context.packageName}:$KEY_ALIAS".toByteArray(StandardCharsets.UTF_8))
    return SecretKeySpec(digest, "AES")
  }

  private fun encryptWithTestKey(context: Context, plaintext: String): String {
    return runCatching {
      val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
      val iv = ByteArray(GCM_IV_BYTES) { idx -> ((idx * 17 + 5) and 0xFF).toByte() }
      cipher.init(Cipher.ENCRYPT_MODE, deriveTestAesKey(context), GCMParameterSpec(GCM_TAG_BITS, iv))
      val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
      val combined = ByteArray(iv.size + ciphertext.size)
      System.arraycopy(iv, 0, combined, 0, iv.size)
      System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
      TEST_FALLBACK_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrDefault("")
  }

  private fun decryptWithTestKey(context: Context, encoded: String): String {
    return runCatching {
      val raw = Base64.decode(encoded.removePrefix(TEST_FALLBACK_PREFIX), Base64.NO_WRAP)
      if (raw.size <= GCM_IV_BYTES) return ""
      val iv = raw.copyOfRange(0, GCM_IV_BYTES)
      val ciphertext = raw.copyOfRange(GCM_IV_BYTES, raw.size)
      val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, deriveTestAesKey(context), GCMParameterSpec(GCM_TAG_BITS, iv))
      val plainBytes = cipher.doFinal(ciphertext)
      SecuritySanitizer.sanitizeSingleLineHeaderValue(
        String(plainBytes, StandardCharsets.UTF_8),
        512,
      )
    }.getOrDefault("")
  }

  private fun isRobolectricRuntime(): Boolean {
    return Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
      System.getProperty("java.vm.name")?.contains("Dalvik", ignoreCase = true) == false
  }
}
