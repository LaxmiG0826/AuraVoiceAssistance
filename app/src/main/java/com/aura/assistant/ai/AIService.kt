package com.aura.assistant.ai

import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.ConversationMessage

/**
 * Modular AI backend contract. Swap between Local/Offline NLU, OpenAI, Gemini,
 * Anthropic, or a self-hosted LLM proxy without touching UI or Action layers.
 */
interface AIService {
    suspend fun processCommand(
        userText: String,
        history: List<ConversationMessage>
    ): AssistantIntent

    suspend fun analyzeIntent(
        userText: String,
        history: List<ConversationMessage>
    ): AssistantIntent

    suspend fun generateResponse(
        userText: String,
        history: List<ConversationMessage>
    ): String

    fun maintainConversationContext(
        history: List<ConversationMessage>,
        latestUserText: String,
        latestAssistantReply: String
    )
}
