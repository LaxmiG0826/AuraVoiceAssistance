package com.aura.assistant.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.aura.assistant.domain.model.ConversationMessage
import com.aura.assistant.domain.model.MessageSender

@Entity(tableName = "conversation_messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sender: String,
    val text: String,
    val timestampMillis: Long,
    val intentTag: String?
) {
    fun toDomain(): ConversationMessage = ConversationMessage(
        id = id,
        sender = runCatching { MessageSender.valueOf(sender) }.getOrDefault(MessageSender.ASSISTANT),
        text = text,
        timestampMillis = timestampMillis,
        intentTag = intentTag
    )

    companion object {
        fun fromDomain(message: ConversationMessage): MessageEntity = MessageEntity(
            id = message.id,
            sender = message.sender.name,
            text = message.text,
            timestampMillis = message.timestampMillis,
            intentTag = message.intentTag
        )
    }
}
