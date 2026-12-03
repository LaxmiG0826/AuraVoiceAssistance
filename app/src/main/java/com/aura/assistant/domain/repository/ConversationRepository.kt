package com.aura.assistant.domain.repository

import com.aura.assistant.domain.model.ConversationMessage
import kotlinx.coroutines.flow.Flow

interface ConversationRepository {
    fun observeMessages(): Flow<List<ConversationMessage>>
    suspend fun getRecentMessages(limit: Int): List<ConversationMessage>
    suspend fun addMessage(message: ConversationMessage): Long
    suspend fun clearAll()
}
