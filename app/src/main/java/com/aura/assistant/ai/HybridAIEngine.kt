package com.aura.assistant.ai

import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.ConversationMessage
import com.aura.assistant.domain.model.IntentType
import com.aura.assistant.util.NetworkConnectivityObserver

/**
 * Low-latency hybrid orchestrator:
 * 1) Resolves active multi-turn slot-filling first.
 * 2) Runs deterministic OfflineNaturalLanguageEngine for instant device actions (even offline).
 * 3) Delegates open-ended Q&A, weather, translation, and complex phrasing to RemoteAIService when online.
 */
class HybridAIEngine(
    private val offlineEngine: OfflineNaturalLanguageEngine,
    private val remoteService: RemoteAIService,
    private val contextManager: ConversationContextManager,
    private val connectivityObserver: NetworkConnectivityObserver
) : AIService {

    private val offlineCapableIntents = setOf(
        IntentType.STOP,
        IntentType.CANCEL,
        IntentType.CALL_CONTACT,
        IntentType.SEND_SMS,
        IntentType.SEARCH_CONTACTS,
        IntentType.OPEN_APP,
        IntentType.SET_ALARM,
        IntentType.SET_TIMER,
        IntentType.CREATE_REMINDER,
        IntentType.CREATE_CALENDAR_EVENT,
        IntentType.OPEN_CAMERA,
        IntentType.MEDIA_CONTROL,
        IntentType.ADJUST_VOLUME,
        IntentType.OPEN_SETTINGS,
        IntentType.WEB_SEARCH,
        IntentType.CALCULATE,
        IntentType.GET_TIME,
        IntentType.GET_DATE,
        IntentType.NAVIGATE,
        IntentType.READ_NOTIFICATIONS,
        IntentType.SMART_HOME_CONTROL
    )

    override suspend fun processCommand(
        userText: String,
        history: List<ConversationMessage>
    ): AssistantIntent = analyzeIntent(userText, history)

    override suspend fun analyzeIntent(
        userText: String,
        history: List<ConversationMessage>
    ): AssistantIntent {
        // Step 1: Complete any in-progress clarification / slot-filling turn
        contextManager.resolvePendingSlot(userText)?.let { completedIntent ->
            return completedIntent
        }

        // Step 2: Fast local NLU for immediate device actions
        val localIntent = offlineEngine.parse(userText)
        if (localIntent.type in offlineCapableIntents) {
            return localIntent
        }

        // Step 3: Online AI for conversational Q&A, weather, translation, jokes, explanations
        if (!connectivityObserver.isOnline()) {
            return AssistantIntent(
                type = localIntent.type,
                rawText = userText,
                directReply = "You're currently offline, so the online AI service is unavailable. You can still set alarms or timers, open apps or camera, adjust volume, check the time, or do calculations."
            )
        }

        return remoteService.analyzeIntent(userText, history)
    }

    override suspend fun generateResponse(
        userText: String,
        history: List<ConversationMessage>
    ): String {
        return analyzeIntent(userText, history).directReply
            ?: "I'm not sure how to help with that yet."
    }

    override fun maintainConversationContext(
        history: List<ConversationMessage>,
        latestUserText: String,
        latestAssistantReply: String
    ) {
        contextManager.updateTopicFromTurn(latestUserText, latestAssistantReply)
    }
}
