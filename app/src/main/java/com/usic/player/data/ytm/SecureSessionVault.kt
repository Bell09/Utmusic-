package com.usic.player.data.ytm

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts YouTube Music session credentials at rest using an Android Keystore
 * AES-256-GCM key. Never stores cookies or session tokens in plaintext.
 */
class SecureSessionVault(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Volatile
    private var memoryOnlyFallback: YtmSessionCredentials? = null

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun save(credentials: YtmSessionCredentials): Boolean {
        return try {
            val plaintext = json.encodeToString(credentials).toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext)
            prefs.edit()
                .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .putString(KEY_PAYLOAD, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .apply()
            memoryOnlyFallback = null
            true
        } catch (_: Exception) {
            // Do not fall back to plaintext persistence; keep in volatile memory only.
            memoryOnlyFallback = credentials
            false
        }
    }

    fun load(): YtmSessionCredentials? {
        memoryOnlyFallback?.let { return it }
        val ivB64 = prefs.getString(KEY_IV, null) ?: return null
        val payloadB64 = prefs.getString(KEY_PAYLOAD, null) ?: return null
        return try {
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(payloadB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val plaintext = cipher.doFinal(ciphertext)
            json.decodeFromString<YtmSessionCredentials>(String(plaintext, Charsets.UTF_8))
        } catch (_: Exception) {
            // Corrupted or invalidated keystore entry -> wipe cleanly.
            clear()
            null
        }
    }

    fun clear() {
        memoryOnlyFallback = null
        prefs.edit().remove(KEY_IV).remove(KEY_PAYLOAD).apply()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "utmusic_ytm_session_aes256"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFS_NAME = "utmusic_ytm_secure_vault"
        const val KEY_IV = "session_iv_v1"
        const val KEY_PAYLOAD = "session_payload_v1"
    }
}
