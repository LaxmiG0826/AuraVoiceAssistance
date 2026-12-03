package com.aura.assistant.ai

import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.ConversationMessage

data class SlotFillingState(
    val partialIntent: AssistantIntent,
    val missingSlot: String
)

/**
 * Maintains short-term conversational memory:
 * 1) Active slot-filling state (e.g., "Remind me to call Ravi tomorrow" -> waiting for "time")
 * 2) Last mentioned topic/entity for pronoun resolution ("When was it established?")
 */
class ConversationContextManager {

    private var activeSlotFilling: SlotFillingState? = null
    private var lastEntityTopic: String? = null

    fun setPendingSlot(intent: AssistantIntent, missingSlot: String) {
        activeSlotFilling = SlotFillingState(intent, missingSlot)
    }

    fun getPendingSlot(): SlotFillingState? = activeSlotFilling

    fun clearPendingSlot() {
        activeSlotFilling = null
    }

    fun resolvePendingSlot(userReply: String): AssistantIntent? {
        val pending = activeSlotFilling ?: return null
        val cleaned = userReply.trim()
        if (cleaned.lowercase() in setOf("cancel", "never mind", "stop", "forget it")) {
            clearPendingSlot()
            return null
        }
        val mergedParams = pending.partialIntent.parameters.toMutableMap()
        mergedParams[pending.missingSlot] = cleaned
        clearPendingSlot()
        return pending.partialIntent.copy(
            parameters = mergedParams,
            missingSlot = null,
            clarificationPrompt = null
        )
    }

    fun updateTopicFromTurn(userText: String, assistantReply: String) {
        val aboutMatch = Regex("(?:about|who is|what is|capital of|tell me about)\s+([A-Za-z0-9\s]{2,40})", RegexOption.IGNORE_CASE)
            .find(userText)
        if (aboutMatch != null) {
            lastEntityTopic = aboutMatch.groupValues[1].trim().trimEnd('?', '.', '!')
            return
        }
        if (assistantReply.length in 2..40 && !assistantReply.contains(" ")) {
            lastEntityTopic = assistantReply.trimEnd('.', '!')
        }
    }

    fun enrichPronounsIfNeeded(userText: String, history: List<ConversationMessage>): String {
        val hasPronoun = Regex("\b(it|its|they|them|he|she|that|there)\b", RegexOption.IGNORE_CASE)
            .containsMatchIn(userText)
        val topic = lastEntityTopic ?: return userText
        return if (hasPronoun && history.isNotEmpty()) {
            "$userText (referring to: $topic)"
        } else {
            userText
        }
    }

    fun clearAll() {
        activeSlotFilling = null
        lastEntityTopic = null
    }
}
