package com.example.finora.data.backup

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Provides AES-256-GCM encryption for FINORA backup ZIP archives.
 * Passwords are NEVER stored in plaintext or persisted anywhere.
 */
object BackupCrypto {
    private val MAGIC_HEADER = "FINORA_ENC_V1\n".toByteArray(Charsets.UTF_8)
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val ITERATIONS = 120_000

    fun isEncrypted(data: ByteArray): Boolean {
        if (data.size < MAGIC_HEADER.size + SALT_BYTES + IV_BYTES) return false
        return MAGIC_HEADER.indices.all { data[it] == MAGIC_HEADER[it] }
    }

    fun encrypt(plainZipBytes: ByteArray, password: String): ByteArray {
        require(password.length >= 6) { "Password backup minimal 6 karakter" }
        val salt = ByteArray(SALT_BYTES)
        val iv = ByteArray(IV_BYTES)
        SecureRandom().nextBytes(salt)
        SecureRandom().nextBytes(iv)

        val secretKey = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainZipBytes)

        val out = ByteArray(MAGIC_HEADER.size + salt.size + iv.size + cipherBytes.size)
        var pos = 0
        System.arraycopy(MAGIC_HEADER, 0, out, pos, MAGIC_HEADER.size); pos += MAGIC_HEADER.size
        System.arraycopy(salt, 0, out, pos, salt.size); pos += salt.size
        System.arraycopy(iv, 0, out, pos, iv.size); pos += iv.size
        System.arraycopy(cipherBytes, 0, out, pos, cipherBytes.size)
        return out
    }

    fun decrypt(encryptedBytes: ByteArray, password: String): ByteArray {
        require(isEncrypted(encryptedBytes)) { "Format file terenkripsi tidak dikenali" }
        require(password.isNotEmpty()) { "Password backup diperlukan untuk membuka file ini" }

        var pos = MAGIC_HEADER.size
        val salt = encryptedBytes.copyOfRange(pos, pos + SALT_BYTES); pos += SALT_BYTES
        val iv = encryptedBytes.copyOfRange(pos, pos + IV_BYTES); pos += IV_BYTES
        val cipherBytes = encryptedBytes.copyOfRange(pos, encryptedBytes.size)

        val secretKey = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_BITS, iv))
        return try {
            cipher.doFinal(cipherBytes)
        } catch (e: AEADBadTagException) {
            throw IllegalArgumentException("Password backup salah atau file telah rusak.")
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }
}
