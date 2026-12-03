package com.aura.assistant.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.aura.assistant.BuildConfig
import com.aura.assistant.domain.model.AssistantSettings
import com.aura.assistant.domain.model.ResponseMode
import com.aura.assistant.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.auraDataStore by preferencesDataStore(name = "aura_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_PHRASE = stringPreferencesKey("wake_word_phrase")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val TTS_VOICE_NAME = stringPreferencesKey("tts_voice_name")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val RESPONSE_MODE = stringPreferencesKey("response_mode")
        val AI_PROVIDER_NAME = stringPreferencesKey("ai_provider_name")
        val BACKEND_BASE_URL = stringPreferencesKey("backend_base_url")
        val SMART_HOME_WEBHOOK_URL = stringPreferencesKey("smart_home_webhook_url")
        val CONVERSATION_MEMORY = booleanPreferencesKey("conversation_memory")
        val CONFIRM_SENSITIVE = booleanPreferencesKey("confirm_sensitive")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    private val securePrefs by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "aura_secure_credentials",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            context.getSharedPreferences("aura_fallback_credentials", Context.MODE_PRIVATE)
        }
    }

    val settingsFlow: Flow<AssistantSettings> = context.auraDataStore.data.map { prefs ->
        AssistantSettings(
            assistantName = prefs[Keys.ASSISTANT_NAME] ?: "Aura",
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            wakeWordPhrase = prefs[Keys.WAKE_WORD_PHRASE] ?: "Hey Assistant",
            languageTag = prefs[Keys.LANGUAGE_TAG] ?: "en-IN",
            ttsVoiceName = prefs[Keys.TTS_VOICE_NAME] ?: "",
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            responseMode = runCatching {
                ResponseMode.valueOf(prefs[Keys.RESPONSE_MODE] ?: ResponseMode.VOICE_AND_TEXT.name)
            }.getOrDefault(ResponseMode.VOICE_AND_TEXT),
            aiProviderName = prefs[Keys.AI_PROVIDER_NAME] ?: "Custom Backend Proxy",
            backendBaseUrl = prefs[Keys.BACKEND_BASE_URL] ?: BuildConfig.DEFAULT_BACKEND_URL,
            smartHomeWebhookUrl = prefs[Keys.SMART_HOME_WEBHOOK_URL] ?: "",
            conversationMemoryEnabled = prefs[Keys.CONVERSATION_MEMORY] ?: true,
            confirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE] ?: true,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM)
        )
    }

    suspend fun getCurrent(): AssistantSettings = settingsFlow.first()

    suspend fun update(transform: (AssistantSettings) -> AssistantSettings) {
        val updated = transform(getCurrent())
        context.auraDataStore.edit { prefs ->
            prefs[Keys.ASSISTANT_NAME] = updated.assistantName
            prefs[Keys.WAKE_WORD_ENABLED] = updated.wakeWordEnabled
            prefs[Keys.WAKE_WORD_PHRASE] = updated.wakeWordPhrase
            prefs[Keys.LANGUAGE_TAG] = updated.languageTag
            prefs[Keys.TTS_VOICE_NAME] = updated.ttsVoiceName
            prefs[Keys.SPEECH_RATE] = updated.speechRate
            prefs[Keys.RESPONSE_MODE] = updated.responseMode.name
            prefs[Keys.AI_PROVIDER_NAME] = updated.aiProviderName
            prefs[Keys.BACKEND_BASE_URL] = updated.backendBaseUrl
            prefs[Keys.SMART_HOME_WEBHOOK_URL] = updated.smartHomeWebhookUrl
            prefs[Keys.CONVERSATION_MEMORY] = updated.conversationMemoryEnabled
            prefs[Keys.CONFIRM_SENSITIVE] = updated.confirmSensitiveActions
            prefs[Keys.THEME_MODE] = updated.themeMode.name
        }
    }

    fun getAuthToken(): String = securePrefs.getString("backend_auth_token", "") ?: ""

    fun saveAuthToken(token: String) {
        securePrefs.edit().putString("backend_auth_token", token.trim()).apply()
    }
}
