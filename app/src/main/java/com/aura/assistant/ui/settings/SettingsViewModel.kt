package com.aura.assistant.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aura.assistant.AuraApplication
import com.aura.assistant.domain.model.AssistantSettings
import com.aura.assistant.domain.model.ResponseMode
import com.aura.assistant.domain.model.ThemeMode
import com.aura.assistant.voice.WakeWordForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as AuraApplication).container
    private val settingsRepo = container.settingsRepository
    private val conversationRepo = container.conversationRepository

    val settings: StateFlow<AssistantSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantSettings())

    val availableVoices: StateFlow<List<String>> = container.textToSpeechManager.availableVoices

    private val _authToken = MutableStateFlow(settingsRepo.getAuthToken())
    val authToken: StateFlow<String> = _authToken.asStateFlow()

    fun updateAssistantName(name: String) = update { it.copy(assistantName = name.ifBlank { "Aura" }) }
    fun updateWakeWordPhrase(phrase: String) = update { it.copy(wakeWordPhrase = phrase.ifBlank { "Hey Assistant" }) }
    fun updateLanguage(tag: String) = update { it.copy(languageTag = tag) }
    fun updateVoice(voiceName: String) = update { it.copy(ttsVoiceName = voiceName) }
    fun updateSpeechRate(rate: Float) = update { it.copy(speechRate = rate.coerceIn(0.5f, 2.0f)) }
    fun updateResponseMode(mode: ResponseMode) = update { it.copy(responseMode = mode) }
    fun updateBackendUrl(url: String) = update { it.copy(backendBaseUrl = url.trim()) }
    fun updateSmartHomeUrl(url: String) = update { it.copy(smartHomeWebhookUrl = url.trim()) }
    fun updateConversationMemory(enabled: Boolean) = update { it.copy(conversationMemoryEnabled = enabled) }
    fun updateConfirmSensitive(enabled: Boolean) = update { it.copy(confirmSensitiveActions = enabled) }
    fun updateThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    fun updateAuthToken(token: String) {
        _authToken.value = token
        settingsRepo.saveAuthToken(token)
    }

    fun toggleWakeWord(enabled: Boolean) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(wakeWordEnabled = enabled) }
            val current = settingsRepo.getCurrentSettings()
            if (enabled) {
                WakeWordForegroundService.start(app, current.wakeWordPhrase, current.languageTag)
            } else {
                WakeWordForegroundService.stop(app)
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            conversationRepo.clearAll()
            container.contextManager.clearAll()
        }
    }

    private fun update(transform: (AssistantSettings) -> AssistantSettings) {
        viewModelScope.launch {
            settingsRepo.updateSettings(transform)
        }
    }
}
