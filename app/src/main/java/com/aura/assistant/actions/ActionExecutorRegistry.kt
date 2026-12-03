package com.aura.assistant.actions

import com.aura.assistant.domain.model.ActionResult
import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.IntentType

class ActionExecutorRegistry(handlers: List<ActionHandler>) {

    private val handlerMap: Map<IntentType, ActionHandler> = buildMap {
        for (handler in handlers) {
            for (type in handler.supportedIntents) {
                put(type, handler)
            }
        }
    }

    suspend fun dispatch(intent: AssistantIntent, confirmed: Boolean = false): ActionResult {
        if (intent.missingSlot != null && !intent.clarificationPrompt.isNullOrBlank()) {
            return ActionResult.NeedsClarification(
                promptMessage = intent.clarificationPrompt,
                partialIntent = intent,
                missingSlot = intent.missingSlot
            )
        }

        val handler = handlerMap[intent.type]
        if (handler != null) {
            return handler.execute(intent, confirmed)
        }

        val reply = intent.directReply
        return if (!reply.isNullOrBlank()) {
            ActionResult.Success(reply)
        } else {
            ActionResult.Failure("I didn't recognize that command. Could you phrase it another way?")
        }
    }
}
