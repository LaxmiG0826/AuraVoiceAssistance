package com.aura.assistant.ai.api

import com.google.gson.annotations.SerializedName

data class ChatTurnDto(
    @SerializedName("role") val role: String,
    @SerializedName("content") val content: String
)

data class AssistantCommandRequest(
    @SerializedName("query") val query: String,
    @SerializedName("language") val language: String,
    @SerializedName("history") val history: List<ChatTurnDto>
)

data class AssistantCommandResponse(
    @SerializedName("intent") val intent: String?,
    @SerializedName("parameters") val parameters: Map<String, String>?,
    @SerializedName("reply") val reply: String?,
    @SerializedName("missing_slot") val missingSlot: String?,
    @SerializedName("clarification_prompt") val clarificationPrompt: String?,
    @SerializedName("requires_confirmation") val requiresConfirmation: Boolean?
)
