package com.aura.assistant.actions.handlers

import com.aura.assistant.actions.ActionHandler
import com.aura.assistant.actions.SmartHomeGateway
import com.aura.assistant.domain.model.ActionResult
import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.IntentType

class SmartHomeActionHandler(
    private val smartHomeGateway: SmartHomeGateway
) : ActionHandler {

    override val supportedIntents = setOf(IntentType.SMART_HOME_CONTROL)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val device = intent.parameters["device"].orEmpty()
        val action = intent.parameters["action"].orEmpty()
        if (device.isBlank() || action.isBlank()) {
            return ActionResult.Failure("Please specify which smart-home device you'd like to control.")
        }
        return smartHomeGateway.sendCommand(device, action).fold(
            onSuccess = { ActionResult.Success(it) },
            onFailure = {
                ActionResult.Failure(
                    it.message ?: "Smart-home control failed. Check your webhook URL in Settings."
                )
            }
        )
    }
}
