package com.aura.assistant.domain.model

sealed class ActionResult {
    data class Success(
        val spokenMessage: String,
        val displayMessage: String = spokenMessage
    ) : ActionResult()

    data class NeedsConfirmation(
        val pendingAction: PendingAction,
        val promptMessage: String
    ) : ActionResult()

    data class NeedsDisambiguation(
        val promptMessage: String,
        val options: List<DisambiguationOption>,
        val originalIntent: AssistantIntent,
        val parameterKey: String
    ) : ActionResult()

    data class NeedsPermission(
        val permission: String,
        val rationale: String,
        val retryIntent: AssistantIntent
    ) : ActionResult()

    data class NeedsClarification(
        val promptMessage: String,
        val partialIntent: AssistantIntent,
        val missingSlot: String
    ) : ActionResult()

    data class Failure(
        val spokenMessage: String,
        val displayMessage: String = spokenMessage
    ) : ActionResult()
}

data class DisambiguationOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val value: String
)
