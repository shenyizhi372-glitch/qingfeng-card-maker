package io.github.shenyizhi372glitch.qingfengcard.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
private data class EncryptedKeyEntry(
    val ivBase64: String,
    val cipherBase64: String,
)

/**
 * Hardware-backed Android Keystore AES-256-GCM encryption for API keys.
 * Plaintext keys are never written to disk; deprecated `EncryptedSharedPreferences` is not used.
 */
class SecureKeyStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val storeFile: File
        get() = File(context.filesDir, "ai_keys.enc.json")

    fun saveApiKey(providerId: String, apiKey: String) {
        val trimmed = apiKey.trim()
        val entries = loadRawEntries().toMutableMap()
        if (trimmed.isEmpty()) {
            entries.remove(providerId)
        } else {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val encryptedBytes = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            entries[providerId] = EncryptedKeyEntry(
                ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
                cipherBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP),
            )
        }
        storeFile.writeText(json.encodeToString(entries), Charsets.UTF_8)
    }

    fun getApiKey(providerId: String): String? {
        val entry = loadRawEntries()[providerId] ?: return null
        return runCatching {
            val iv = Base64.decode(entry.ivBase64, Base64.NO_WRAP)
            val cipherBytes = Base64.decode(entry.cipherBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    fun hasKey(providerId: String): Boolean = !getApiKey(providerId).isNullOrBlank()

    fun hasAnyKey(providerIds: List<String>): Boolean = providerIds.any { hasKey(it) }

    private fun loadRawEntries(): Map<String, EncryptedKeyEntry> {
        if (!storeFile.isFile) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, EncryptedKeyEntry>>(storeFile.readText(Charsets.UTF_8))
        }.getOrElse { emptyMap() }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "qingfeng_api_key_master_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
