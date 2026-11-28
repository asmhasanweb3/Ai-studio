package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and stores third-party provider API keys strictly on-device using
 * Android Keystore AES-256-GCM keys and private SharedPreferences.
 * API keys are never transmitted to Firestore or logged.
 */
class CustomApiKeyVault(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun saveKey(providerId: String, apiKey: String) {
        val cleanId = providerId.trim()
        val cleanKey = apiKey.trim()
        require(cleanId.isNotBlank()) { "Provider ID must not be blank" }
        if (cleanKey.isBlank()) {
            deleteKey(cleanId)
            return
        }
        val secretKey = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(cleanKey.toByteArray(StandardCharsets.UTF_8))
        val encoded = Base64.encodeToString(iv, Base64.NO_WRAP) +
            ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        prefs.edit().putString(keyPrefix(cleanId), encoded).apply()
    }

    @Synchronized
    fun getKey(providerId: String): String? {
        val cleanId = providerId.trim()
        if (cleanId.isBlank()) return null
        val stored = prefs.getString(keyPrefix(cleanId), null) ?: return null
        val parts = stored.split(":", limit = 2)
        if (parts.size != 2) return null
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val secretKey = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            String(plainBytes, StandardCharsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun hasKey(providerId: String): Boolean {
        val cleanId = providerId.trim()
        if (cleanId.isBlank()) return false
        return !prefs.getString(keyPrefix(cleanId), null).isNullOrBlank()
    }

    @Synchronized
    fun deleteKey(providerId: String) {
        val cleanId = providerId.trim()
        if (cleanId.isBlank()) return
        prefs.edit().remove(keyPrefix(cleanId)).apply()
    }

    @Synchronized
    fun configuredProviderIds(): Set<String> {
        return prefs.all.keys
            .asSequence()
            .filter { it.startsWith(KEY_PREFIX) }
            .map { it.removePrefix(KEY_PREFIX) }
            .filter { it.isNotBlank() }
            .toSet()
    }

    private fun keyPrefix(providerId: String): String = "$KEY_PREFIX$providerId"

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "ai_studio_custom_api_key_master_v1"
        const val PREFS_NAME = "custom_provider_key_vault"
        const val KEY_PREFIX = "provider_key_"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_LENGTH_BITS = 128
    }
}
