package com.aura.assistant.domain.model

enum class AssistantPhase(val label: String) {
    IDLE("Tap to speak"),
    LISTENING("Listening..."),
    THINKING("Thinking..."),
    SPEAKING("Speaking..."),
    AWAITING_CONFIRMATION("Confirm action"),
    ERROR("Something went wrong")
}

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class ResponseMode {
    VOICE_AND_TEXT,
    VOICE_ONLY
}
