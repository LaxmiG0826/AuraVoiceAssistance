package com.aura.assistant.domain.model

data class AssistantSettings(
    val assistantName: String = "Aura",
    val wakeWordEnabled: Boolean = false,
    val wakeWordPhrase: String = "Hey Assistant",
    val languageTag: String = "en-IN",
    val ttsVoiceName: String = "",
    val speechRate: Float = 1.0f,
    val responseMode: ResponseMode = ResponseMode.VOICE_AND_TEXT,
    val aiProviderName: String = "Custom Backend Proxy",
    val backendBaseUrl: String = "http://10.0.2.2:8080/",
    val smartHomeWebhookUrl: String = "",
    val conversationMemoryEnabled: Boolean = true,
    val confirmSensitiveActions: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM
)
