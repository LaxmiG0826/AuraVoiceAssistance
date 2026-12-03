package com.aura.assistant.data.repository

import com.aura.assistant.data.preferences.SettingsDataStore
import com.aura.assistant.domain.model.AssistantSettings
import com.aura.assistant.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow

class SettingsRepositoryImpl(
    private val dataStore: SettingsDataStore
) : SettingsRepository {

    override val settingsFlow: Flow<AssistantSettings> = dataStore.settingsFlow

    override suspend fun getCurrentSettings(): AssistantSettings = dataStore.getCurrent()

    override suspend fun updateSettings(transform: (AssistantSettings) -> AssistantSettings) {
        dataStore.update(transform)
    }

    override fun getAuthToken(): String = dataStore.getAuthToken()

    override fun saveAuthToken(token: String) = dataStore.saveAuthToken(token)
}
