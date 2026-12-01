package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.core.constants.AppConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface CryptoEngine {
    fun encrypt(plainText: String): String
    fun decrypt(cipherPayload: String): String?
}

/**
 * Hardware/AndroidKeyStore-backed AES-256-GCM encryption engine.
 * Each encryption call generates a fresh 12-byte GCM IV stored alongside the ciphertext.
 */
class AndroidKeystoreCryptoEngine(
    private val keyAlias: String = AppConstants.KEYSTORE_KEY_ALIAS
) : CryptoEngine {

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(AppConstants.KEYSTORE_PROVIDER).apply { load(null) }
        val existingKey = (keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            AppConstants.KEYSTORE_PROVIDER
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))

        val combined = ByteBuffer.allocate(4 + iv.size + cipherBytes.size)
            .putInt(iv.size)
            .put(iv)
            .put(cipherBytes)
            .array()
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(cipherPayload: String): String? {
        return try {
            val combined = Base64.decode(cipherPayload, Base64.NO_WRAP)
            val buffer = ByteBuffer.wrap(combined)
            val ivLength = buffer.int
            if (ivLength !in 12..16 || ivLength > buffer.remaining()) return null
            val iv = ByteArray(ivLength)
            buffer.get(iv)
            val cipherBytes = ByteArray(buffer.remaining())
            buffer.get(cipherBytes)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(cipherBytes)
            String(plainBytes, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

/**
 * Isolated encrypted storage exclusively for API credentials.
 * Kept strictly separate from chat messages and DataStore UI preferences.
 */
class SecureApiKeyStorage(
    context: Context,
    private val cryptoEngine: CryptoEngine = AndroidKeystoreCryptoEngine()
) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        AppConstants.SECURE_PREFS_NAME,
        Context.MODE_PRIVATE
    )

    suspend fun saveKey(rawApiKey: String) = withContext(Dispatchers.IO) {
        val trimmed = rawApiKey.trim()
        val encrypted = cryptoEngine.encrypt(trimmed)
        prefs.edit().putString(AppConstants.SECURE_API_KEY_PREF, encrypted).commit()
    }

    suspend fun readKey(): String? = withContext(Dispatchers.IO) {
        val encrypted = prefs.getString(AppConstants.SECURE_API_KEY_PREF, null) ?: return@withContext null
        cryptoEngine.decrypt(encrypted)?.takeIf { it.isNotBlank() }
    }

    fun hasKeySync(): Boolean {
        return !prefs.getString(AppConstants.SECURE_API_KEY_PREF, null).isNullOrBlank()
    }

    suspend fun clearKey() = withContext(Dispatchers.IO) {
        prefs.edit().remove(AppConstants.SECURE_API_KEY_PREF).commit()
    }

    companion object {
        fun maskKey(rawKey: String): String {
            val trimmed = rawKey.trim()
            if (trimmed.length <= 10) return "••••••••"
            val prefix = trimmed.take(6)
            val suffix = trimmed.takeLast(4)
            return "$prefix••••••••$suffix"
        }
    }
}
