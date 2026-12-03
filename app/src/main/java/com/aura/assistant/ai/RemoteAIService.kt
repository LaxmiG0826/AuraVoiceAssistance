package com.aura.assistant.ai

import com.aura.assistant.ai.api.AssistantBackendApi
import com.aura.assistant.ai.api.AssistantCommandRequest
import com.aura.assistant.ai.api.ChatTurnDto
import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.ConversationMessage
import com.aura.assistant.domain.model.IntentType
import com.aura.assistant.domain.model.MessageSender
import com.aura.assistant.domain.repository.SettingsRepository
import java.net.SocketTimeoutException

/**
 * Calls the user's secure backend proxy (never holds raw LLM API keys in the APK).
 */
class RemoteAIService(
    private val settingsRepository: SettingsRepository,
    private val contextManager: ConversationContextManager
) : AIService {

    private var cachedUrl: String = ""
    private var cachedApi: AssistantBackendApi? = null

    private fun getApi(baseUrl: String): AssistantBackendApi {
        if (cachedApi == null || cachedUrl != baseUrl) {
            cachedUrl = baseUrl
            cachedApi = AssistantBackendApi.create(baseUrl)
        }
        return cachedApi!!
    }

    override suspend fun processCommand(
        userText: String,
        history: List<ConversationMessage>
    ): AssistantIntent = analyzeIntent(userText, history)

    override suspend fun analyzeIntent(
        userText: String,
        history: List<ConversationMessage>
    ): AssistantIntent {
        val settings = settingsRepository.getCurrentSettings()
        val token = settingsRepository.getAuthToken()
        val authHeader = if (token.isNotBlank()) "Bearer $token" else null

        val enrichedQuery = if (settings.conversationMemoryEnabled) {
            contextManager.enrichPronounsIfNeeded(userText, history)
        } else {
            userText
        }

        val turns = if (settings.conversationMemoryEnabled) {
            history.takeLast(10).map { msg ->
                ChatTurnDto(
                    role = if (msg.sender == MessageSender.USER) "user" else "assistant",
                    content = msg.text
                )
            }
        } else {
            emptyList()
        }

        return try {
            val api = getApi(settings.backendBaseUrl)
            val response = api.processCommand(
                bearerToken = authHeader,
                request = AssistantCommandRequest(
                    query = enrichedQuery,
                    language = settings.languageTag,
                    history = turns
                )
            )
            val parsedType = runCatching {
                IntentType.valueOf(response.intent?.uppercase() ?: IntentType.GENERAL_QA.name)
            }.getOrDefault(IntentType.GENERAL_QA)

            AssistantIntent(
                type = parsedType,
                rawText = userText,
                parameters = response.parameters.orEmpty(),
                requiresConfirmation = response.requiresConfirmation ?: false,
                directReply = response.reply,
                missingSlot = response.missingSlot,
                clarificationPrompt = response.clarificationPrompt
            )
        } catch (e: SocketTimeoutException) {
            AssistantIntent(
                type = IntentType.GENERAL_QA,
                rawText = userText,
                directReply = "The AI service timed out. Please try again in a moment."
            )
        } catch (e: Exception) {
            AssistantIntent(
                type = IntentType.GENERAL_QA,
                rawText = userText,
                directReply = "I couldn't reach the AI backend right now. Offline commands like alarms, timers, calls, apps, volume, time, and math still work."
            )
        }
    }

    override suspend fun generateResponse(
        userText: String,
        history: List<ConversationMessage>
    ): String {
        return analyzeIntent(userText, history).directReply
            ?: "I'm sorry, I couldn't generate a response right now."
    }

    override fun maintainConversationContext(
        history: List<ConversationMessage>,
        latestUserText: String,
        latestAssistantReply: String
    ) {
        contextManager.updateTopicFromTurn(latestUserText, latestAssistantReply)
    }
}
