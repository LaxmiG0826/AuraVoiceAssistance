package com.aura.assistant.data.repository

import com.aura.assistant.data.local.ConversationDao
import com.aura.assistant.data.local.MessageEntity
import com.aura.assistant.domain.model.ConversationMessage
import com.aura.assistant.domain.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ConversationRepositoryImpl(
    private val dao: ConversationDao
) : ConversationRepository {

    override fun observeMessages(): Flow<List<ConversationMessage>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getRecentMessages(limit: Int): List<ConversationMessage> =
        dao.getRecent(limit).reversed().map { it.toDomain() }

    override suspend fun addMessage(message: ConversationMessage): Long =
        dao.insert(MessageEntity.fromDomain(message))

    override suspend fun clearAll() {
        dao.deleteAll()
    }
}
