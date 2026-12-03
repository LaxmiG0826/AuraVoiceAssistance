package com.aura.assistant.domain.model

data class PendingAction(
    val intent: AssistantIntent,
    val title: String,
    val summary: String,
    val confirmButtonLabel: String = "Confirm"
)
