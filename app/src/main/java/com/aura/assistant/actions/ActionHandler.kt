package com.aura.assistant.actions

import com.aura.assistant.domain.model.ActionResult
import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.IntentType

interface ActionHandler {
    val supportedIntents: Set<IntentType>
    suspend fun execute(intent: AssistantIntent, confirmed: Boolean = false): ActionResult
}
