package com.example.finora.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Local security manager backed by Android Keystore (AES-256-GCM) and salted PBKDF2 PIN hashing.
 * Plaintext PINs or backup passwords are NEVER stored.
 */
class SecurityManager {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "finora_master_key_v1"
        private const val PBKDF2_ITERATIONS = 120_000
        private const val HASH_KEY_BITS = 256
        private const val SALT_BYTES = 16
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    /**
     * Generates a random salt and PBKDF2WithHmacSHA256 hash for a PIN.
     * Returns Pair(hashBase64, saltBase64).
     */
    fun hashPin(pin: String): Pair<String, String> {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = pbkdf2(pin.toCharArray(), salt)
        return Base64.encodeToString(hash, Base64.NO_WRAP) to Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    /**
     * Verifies a PIN using constant-time comparison against stored PBKDF2 hash & salt.
     */
    fun verifyPin(pin: String, storedHashBase64: String?, storedSaltBase64: String?): Boolean {
        if (storedHashBase64.isNullOrBlank() || storedSaltBase64.isNullOrBlank()) return false
        return runCatching {
            val expectedHash = Base64.decode(storedHashBase64, Base64.NO_WRAP)
            val salt = Base64.decode(storedSaltBase64, Base64.NO_WRAP)
            val computed = pbkdf2(pin.toCharArray(), salt)
            MessageDigest.isEqual(expectedHash, computed)
        }.getOrDefault(false)
    }

    /**
     * Encrypts sensitive local text using the Android Keystore AES-GCM key.
     */
    fun encryptSensitive(plaintext: String): String {
        val key = getOrCreateMasterKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptSensitive(encoded: String): String? {
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_BYTES) return null
            val iv = combined.copyOfRange(0, GCM_IV_BYTES)
            val ciphertext = combined.copyOfRange(GCM_IV_BYTES, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }

    fun shouldAutoLock(
        pinConfigured: Boolean,
        autoLockSeconds: Int,
        lastBackgroundAt: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!pinConfigured) return false
        if (lastBackgroundAt <= 0L) return true
        if (autoLockSeconds <= 0) return true
        return (nowMillis - lastBackgroundAt) >= (autoLockSeconds * 1000L)
    }

    private fun pbkdf2(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, HASH_KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }
}
