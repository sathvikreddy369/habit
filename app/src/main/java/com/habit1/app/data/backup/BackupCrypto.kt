package com.habit1.app.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedBackupEnvelopeDto(
    val formatVersion: Int = 1,
    val encrypted: Boolean = true,
    val algorithm: String = "AES-256-GCM",
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = 100_000,
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String
)

/**
 * Local AES-256-GCM encryption/decryption for password-protected backup files.
 */
object BackupCrypto {

    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val ITERATIONS = 100_000

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun isEncryptedBackup(rawJson: String): Boolean {
        return try {
            val trimmed = rawJson.trim()
            trimmed.contains("\"encrypted\"") && trimmed.contains("\"ciphertextBase64\"")
        } catch (_: Exception) {
            false
        }
    }

    fun encrypt(plainJson: String, passphrase: String): String {
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }

        val key = deriveKey(passphrase, salt, ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val encoder = Base64.getEncoder()
        val envelope = EncryptedBackupEnvelopeDto(
            saltBase64 = encoder.encodeToString(salt),
            ivBase64 = encoder.encodeToString(iv),
            ciphertextBase64 = encoder.encodeToString(ciphertext)
        )
        return json.encodeToString(envelope)
    }

    fun decrypt(encryptedJson: String, passphrase: String): Result<String> {
        return try {
            val envelope = json.decodeFromString<EncryptedBackupEnvelopeDto>(encryptedJson)
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(envelope.saltBase64)
            val iv = decoder.decode(envelope.ivBase64)
            val ciphertext = decoder.decode(envelope.ciphertextBase64)

            val key = deriveKey(passphrase, salt, envelope.iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            Result.success(String(plainBytes, Charsets.UTF_8))
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Incorrect passphrase or corrupted encrypted backup.", e))
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }
}
