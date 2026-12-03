package com.aura.assistant.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversation_messages ORDER BY timestampMillis ASC")
    fun observeAll(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM conversation_messages ORDER BY timestampMillis DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MessageEntity): Long

    @Query("DELETE FROM conversation_messages")
    suspend fun deleteAll()
}
