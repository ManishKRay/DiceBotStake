package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the user's login API token encrypted at rest using Android Keystore (AES-256-GCM)
 * in a dedicated preferences file excluded from cloud backups and device transfers.
 */
internal class SecureTokenStore(context: Context) {

    private val authPrefs: SharedPreferences =
        context.getSharedPreferences(AUTH_PREFS_NAME, Context.MODE_PRIVATE)

    private val keyStoreAvailable: Boolean by lazy {
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE)
            ks.load(null)
            true
        }.getOrDefault(false)
    }

    fun saveToken(token: String) {
        if (token.isEmpty()) {
            clearToken()
            return
        }
        if (!keyStoreAvailable) {
            // Non-Android JVM test environments (e.g., Robolectric) lack AndroidKeyStore.
            // Keep token in memory only so plaintext is never written to SharedPreferences.
            inMemoryFallbackToken = token
            authPrefs.edit().remove(KEY_ENCRYPTED_TOKEN).apply()
            return
        }
        runCatching {
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherText.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherText, 0, combined, 1 + iv.size, cipherText.size)
            val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
            authPrefs.edit().putString(KEY_ENCRYPTED_TOKEN, encoded).apply()
            inMemoryFallbackToken = ""
        }.onFailure {
            // If Keystore was invalidated, rotate the key and retry once without falling back to plaintext.
            runCatching {
                deleteKey()
                val secretKey = getOrCreateKey()
                val iv = ByteArray(GCM_IV_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
                val cipherText = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
                val combined = ByteArray(1 + iv.size + cipherText.size)
                combined[0] = iv.size.toByte()
                System.arraycopy(iv, 0, combined, 1, iv.size)
                System.arraycopy(cipherText, 0, combined, 1 + iv.size, cipherText.size)
                val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
                authPrefs.edit().putString(KEY_ENCRYPTED_TOKEN, encoded).apply()
            }
        }
    }

    fun loadToken(): String {
        if (!keyStoreAvailable) {
            return inMemoryFallbackToken
        }
        val encoded = authPrefs.getString(KEY_ENCRYPTED_TOKEN, null) ?: return ""
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= 1 + GCM_IV_LENGTH_BYTES) return ""
            val ivLen = combined[0].toInt() and 0xFF
            if (ivLen != GCM_IV_LENGTH_BYTES || combined.size <= 1 + ivLen) return ""
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherText = combined.copyOfRange(1 + ivLen, combined.size)
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherText), StandardCharsets.UTF_8)
        }.getOrElse {
            clearToken()
            ""
        }
    }

    fun clearToken() {
        inMemoryFallbackToken = ""
        authPrefs.edit().remove(KEY_ENCRYPTED_TOKEN).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun deleteKey() {
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) {
                ks.deleteEntry(KEY_ALIAS)
            }
        }
    }

    companion object {
        const val AUTH_PREFS_NAME = "stake_secure_auth_prefs"
        private const val KEY_ENCRYPTED_TOKEN = "encrypted_api_token"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "stake_api_token_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128

        @Volatile
        private var inMemoryFallbackToken: String = ""

        internal fun resetTestFallback() {
            inMemoryFallbackToken = ""
        }
    }
}
