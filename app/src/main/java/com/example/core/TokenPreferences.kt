package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.gitVaultDataStore by preferencesDataStore(name = "gitvault_settings")

enum class AiProviderOption(
    val displayNameTr: String,
    val badgeTr: String,
    val requiresUserKey: Boolean
) {
    CHATGPT("OpenAI (ChatGPT)", "Kendi API Anahtarın", true),
    DEEPSEEK("DeepSeek Coder", "Kendi API Anahtarın", true),
    CLAUDE("Anthropic Claude", "Kendi API Anahtarın", true),
    GEMINI("Google Gemini", "Google AI Studio ücretsiz kota", true);

    companion object {
        fun fromRaw(raw: String?): AiProviderOption =
            entries.firstOrNull { it.name == raw } ?: CHATGPT
    }
}

data class GitHubSettings(
    val username: String = "",
    val personalAccessToken: String = "",
    val preferredAiProvider: AiProviderOption = AiProviderOption.CHATGPT,
    val openAiApiKey: String = "",
    val deepSeekApiKey: String = "",
    val claudeApiKey: String = "",
    val geminiApiKey: String = ""
) {
    val hasToken: Boolean get() = personalAccessToken.isNotBlank()

    fun keyForProvider(provider: AiProviderOption): String = when (provider) {
        AiProviderOption.CHATGPT -> openAiApiKey
        AiProviderOption.DEEPSEEK -> deepSeekApiKey
        AiProviderOption.CLAUDE -> claudeApiKey
        AiProviderOption.GEMINI -> geminiApiKey
    }
}

/**
 * Secrets are encrypted with AES-256-GCM. The AES key is non-exportable and
 * generated in Android Keystore. The first settings read migrates legacy
 * plaintext DataStore values in-place, then removes plaintext values atomically.
 */
class TokenPreferences(
    private val context: Context,
    private val dataStore: DataStore<Preferences> = context.gitVaultDataStore
) {
    private val keyUsername = stringPreferencesKey("github_username")
    private val keyToken = stringPreferencesKey("github_pat")
    private val keyProvider = stringPreferencesKey("preferred_ai_provider")
    private val keyOpenAi = stringPreferencesKey("openai_api_key")
    private val keyDeepSeek = stringPreferencesKey("deepseek_api_key")
    private val keyClaude = stringPreferencesKey("claude_api_key")
    private val keyGemini = stringPreferencesKey("gemini_api_key")
    private val migrationKey = stringPreferencesKey("secrets_encryption_migration_v1")
    private val secretKeys = listOf(keyToken, keyOpenAi, keyDeepSeek, keyClaude, keyGemini)

    val settingsFlow: Flow<GitHubSettings> = dataStore.data
        .onStart { migrateLegacySecrets() }
        .map { prefs ->
            GitHubSettings(
                username = prefs[keyUsername].orEmpty(),
                personalAccessToken = decryptIfNeeded(prefs[keyToken]),
                preferredAiProvider = AiProviderOption.fromRaw(prefs[keyProvider]),
                openAiApiKey = decryptIfNeeded(prefs[keyOpenAi]),
                deepSeekApiKey = decryptIfNeeded(prefs[keyDeepSeek]),
                claudeApiKey = decryptIfNeeded(prefs[keyClaude]),
                geminiApiKey = decryptIfNeeded(prefs[keyGemini])
            )
        }

    suspend fun saveSettings(
        username: String,
        token: String,
        preferredAiProvider: AiProviderOption? = null,
        openAiApiKey: String? = null,
        deepSeekApiKey: String? = null,
        claudeApiKey: String? = null,
        geminiApiKey: String? = null
    ) {
        dataStore.edit { prefs ->
            prefs[keyUsername] = username.trim()
            prefs[keyToken] = encrypt(token.trim())
            if (preferredAiProvider != null) prefs[keyProvider] = preferredAiProvider.name
            if (openAiApiKey != null) prefs[keyOpenAi] = encrypt(openAiApiKey.trim())
            if (deepSeekApiKey != null) prefs[keyDeepSeek] = encrypt(deepSeekApiKey.trim())
            if (claudeApiKey != null) prefs[keyClaude] = encrypt(claudeApiKey.trim())
            if (geminiApiKey != null) prefs[keyGemini] = encrypt(geminiApiKey.trim())
            prefs[migrationKey] = MIGRATION_VERSION
        }
    }

    suspend fun setPreferredProvider(provider: AiProviderOption) {
        context.gitVaultDataStore.edit { prefs ->
            prefs[keyProvider] = provider.name
        }
    }

    private suspend fun migrateLegacySecrets() {
        context.gitVaultDataStore.edit { prefs ->
            if (prefs[migrationKey] == MIGRATION_VERSION) return@edit
            secretKeys.forEach { key ->
                val current = prefs[key].orEmpty()
                if (current.isNotBlank() && !current.startsWith(ENCRYPTED_PREFIX)) {
                    prefs[key] = encrypt(current)
                }
            }
            prefs[migrationKey] = MIGRATION_VERSION
        }
    }

    private fun decryptIfNeeded(value: String?): String {
        if (value.isNullOrBlank()) return ""
        if (!value.startsWith(ENCRYPTED_PREFIX)) return value
        return runCatching {
            val decoded = Base64.decode(value.removePrefix(ENCRYPTED_PREFIX), Base64.NO_WRAP)
            val ivSize = decoded.first().toInt() and 0xff
            require(ivSize in 12..16 && decoded.size > ivSize)
            val iv = decoded.copyOfRange(1, 1 + ivSize)
            val ciphertext = decoded.copyOfRange(1 + ivSize, decoded.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrElse { "" }
    }

    private fun encrypt(value: String): String {
        if (value.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return ENCRYPTED_PREFIX + Base64.encodeToString(
            byteArrayOf(iv.size.toByte()) + iv + ciphertext,
            Base64.NO_WRAP
        )
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "gitvault.secret.storage.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val ENCRYPTED_PREFIX = "enc:v1:"
        const val MIGRATION_VERSION = "complete"
    }
}
