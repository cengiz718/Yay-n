package com.example

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.AiProviderOption
import com.example.core.TokenPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TokenPreferencesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun newStore(name: String): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { File(context.cacheDir, "$name.preferences_pb") }
        )

    @Test
    fun saveAndReadCredentialsEncrypted() = runBlocking {
        val store = newStore("token-save-test")
        val repository = TokenPreferences(context, store)
        repository.saveSettings(
            username = "developer",
            token = "ghp_test_token_not_real",
            preferredAiProvider = AiProviderOption.DEEPSEEK,
            openAiApiKey = "sk-test-openai-not-real",
            deepSeekApiKey = "sk-test-deepseek-not-real",
            claudeApiKey = "sk-test-claude-not-real"
        )

        val settings = repository.settingsFlow.first()
        assertEquals("developer", settings.username)
        assertEquals("ghp_test_token_not_real", settings.personalAccessToken)
        assertEquals("sk-test-openai-not-real", settings.openAiApiKey)
        assertEquals("sk-test-deepseek-not-real", settings.deepSeekApiKey)
        assertEquals("sk-test-claude-not-real", settings.claudeApiKey)
        assertEquals(AiProviderOption.DEEPSEEK, settings.preferredAiProvider)

        val stored = store.data.first()
        assertTrue(stored[stringPreferencesKey("github_pat")].orEmpty().startsWith("enc:v1:"))
        assertFalse(stored.toString().contains("ghp_test_token_not_real"))
    }

    @Test
    fun migrateLegacyPlaintextSecretsToEncryptedValues() = runBlocking {
        val store = newStore("token-migration-test")
        store.edit { prefs ->
            prefs[stringPreferencesKey("github_username")] = "legacy-user"
            prefs[stringPreferencesKey("github_pat")] = "legacy-test-pat"
            prefs[stringPreferencesKey("openai_api_key")] = "legacy-openai-key"
            prefs[stringPreferencesKey("deepseek_api_key")] = "legacy-deepseek-key"
            prefs[stringPreferencesKey("claude_api_key")] = "legacy-claude-key"
        }

        val repository = TokenPreferences(context, store)
        val migrated = repository.settingsFlow.first()
        assertEquals("legacy-test-pat", migrated.personalAccessToken)
        assertEquals("legacy-openai-key", migrated.openAiApiKey)
        assertEquals("legacy-deepseek-key", migrated.deepSeekApiKey)
        assertEquals("legacy-claude-key", migrated.claudeApiKey)

        val stored = store.data.first()
        listOf("github_pat", "openai_api_key", "deepseek_api_key", "claude_api_key").forEach { key ->
            assertTrue(stored[stringPreferencesKey(key)].orEmpty().startsWith("enc:v1:"))
        }
        assertFalse(stored.toString().contains("legacy-test-pat"))
    }
}
