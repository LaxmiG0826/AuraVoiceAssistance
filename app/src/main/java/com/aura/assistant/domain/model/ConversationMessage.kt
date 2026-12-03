package com.aura.assistant.domain.model

enum class MessageSender {
    USER, ASSISTANT, SYSTEM
}

data class ConversationMessage(
    val id: Long = 0L,
    val sender: MessageSender,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val intentTag: String? = null,
    val isPartial: Boolean = false
)
