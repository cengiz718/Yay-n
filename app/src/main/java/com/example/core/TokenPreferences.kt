package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gitVaultDataStore by preferencesDataStore(name = "gitvault_settings")

enum class AiProviderOption(
    val displayNameTr: String,
    val badgeTr: String,
    val requiresUserKey: Boolean
) {
    GEMINI_STUDIO("Google AI Studio (Gemini)", "Yerleşik • Ücretsiz", false),
    CHATGPT("OpenAI (ChatGPT)", "Kendi API Anahtarın", true),
    DEEPSEEK("DeepSeek Coder", "Kendi API Anahtarın", true),
    CLAUDE("Anthropic Claude", "Kendi API Anahtarın", true);

    companion object {
        fun fromRaw(raw: String?): AiProviderOption =
            entries.firstOrNull { it.name == raw } ?: GEMINI_STUDIO
    }
}

data class GitHubSettings(
    val username: String = DEFAULT_GITHUB_USERNAME,
    val personalAccessToken: String = "",
    val preferredAiProvider: AiProviderOption = AiProviderOption.GEMINI_STUDIO,
    val openAiApiKey: String = "",
    val deepSeekApiKey: String = "",
    val claudeApiKey: String = ""
) {
    val hasToken: Boolean get() = personalAccessToken.isNotBlank()

    fun keyForProvider(provider: AiProviderOption): String = when (provider) {
        AiProviderOption.GEMINI_STUDIO -> ""
        AiProviderOption.CHATGPT -> openAiApiKey
        AiProviderOption.DEEPSEEK -> deepSeekApiKey
        AiProviderOption.CLAUDE -> claudeApiKey
    }

    companion object {
        const val DEFAULT_GITHUB_USERNAME = "cengiz718"
    }
}

class TokenPreferences(private val context: Context) {
    private val keyUsername = stringPreferencesKey("github_username")
    private val keyToken = stringPreferencesKey("github_pat")
    private val keyProvider = stringPreferencesKey("preferred_ai_provider")
    private val keyOpenAi = stringPreferencesKey("openai_api_key")
    private val keyDeepSeek = stringPreferencesKey("deepseek_api_key")
    private val keyClaude = stringPreferencesKey("claude_api_key")

    val settingsFlow: Flow<GitHubSettings> = context.gitVaultDataStore.data.map { prefs ->
        GitHubSettings(
            username = prefs[keyUsername]?.takeIf { it.isNotBlank() }
                ?: GitHubSettings.DEFAULT_GITHUB_USERNAME,
            personalAccessToken = prefs[keyToken].orEmpty(),
            preferredAiProvider = AiProviderOption.fromRaw(prefs[keyProvider]),
            openAiApiKey = prefs[keyOpenAi].orEmpty(),
            deepSeekApiKey = prefs[keyDeepSeek].orEmpty(),
            claudeApiKey = prefs[keyClaude].orEmpty()
        )
    }

    suspend fun saveSettings(
        username: String,
        token: String,
        preferredAiProvider: AiProviderOption? = null,
        openAiApiKey: String? = null,
        deepSeekApiKey: String? = null,
        claudeApiKey: String? = null
    ) {
        val cleanUsername = username.trim().ifBlank { GitHubSettings.DEFAULT_GITHUB_USERNAME }
        context.gitVaultDataStore.edit { prefs ->
            prefs[keyUsername] = cleanUsername
            prefs[keyToken] = token.trim()
            if (preferredAiProvider != null) {
                prefs[keyProvider] = preferredAiProvider.name
            }
            if (openAiApiKey != null) {
                prefs[keyOpenAi] = openAiApiKey.trim()
            }
            if (deepSeekApiKey != null) {
                prefs[keyDeepSeek] = deepSeekApiKey.trim()
            }
            if (claudeApiKey != null) {
                prefs[keyClaude] = claudeApiKey.trim()
            }
        }
    }

    suspend fun setPreferredProvider(provider: AiProviderOption) {
        context.gitVaultDataStore.edit { prefs ->
            prefs[keyProvider] = provider.name
        }
    }
}
