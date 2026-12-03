package com.aura.assistant.domain.model

enum class IntentType {
    CALL_CONTACT,
    SEND_SMS,
    SEARCH_CONTACTS,
    OPEN_APP,
    SET_ALARM,
    SET_TIMER,
    CREATE_REMINDER,
    CREATE_CALENDAR_EVENT,
    OPEN_CAMERA,
    MEDIA_CONTROL,
    ADJUST_VOLUME,
    OPEN_SETTINGS,
    WEB_SEARCH,
    CALCULATE,
    GET_TIME,
    GET_DATE,
    NAVIGATE,
    READ_NOTIFICATIONS,
    SMART_HOME_CONTROL,
    GET_WEATHER,
    TRANSLATE,
    GENERAL_QA,
    STOP,
    CANCEL,
    UNKNOWN
}

data class AssistantIntent(
    val type: IntentType,
    val rawText: String,
    val parameters: Map<String, String> = emptyMap(),
    val confidence: Float = 1.0f,
    val requiresConfirmation: Boolean = false,
    val directReply: String? = null,
    val missingSlot: String? = null,
    val clarificationPrompt: String? = null
)
