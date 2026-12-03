package com.aura.assistant.actions

import com.aura.assistant.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

interface SmartHomeGateway {
    suspend fun sendCommand(device: String, action: String): Result<String>
}

class WebhookSmartHomeGateway(
    private val settingsRepository: SettingsRepository
) : SmartHomeGateway {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    override suspend fun sendCommand(device: String, action: String): Result<String> =
        withContext(Dispatchers.IO) {
            val url = settingsRepository.getCurrentSettings().smartHomeWebhookUrl.trim()
            if (url.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Smart-home webhook URL is not configured in Settings.")
                )
            }
            runCatching {
                val payload = JSONObject().apply {
                    put("device", device)
                    put("action", action)
                }.toString()
                val request = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Smart-home hub returned HTTP ${resp.code}")
                    }
                    "Turned $action $device."
                }
            }
        }
}
