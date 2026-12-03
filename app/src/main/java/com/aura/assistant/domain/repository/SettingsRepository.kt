package com.aura.assistant.domain.repository

import com.aura.assistant.domain.model.AssistantSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settingsFlow: Flow<AssistantSettings>
    suspend fun getCurrentSettings(): AssistantSettings
    suspend fun updateSettings(transform: (AssistantSettings) -> AssistantSettings)
    fun getAuthToken(): String
    fun saveAuthToken(token: String)
}
