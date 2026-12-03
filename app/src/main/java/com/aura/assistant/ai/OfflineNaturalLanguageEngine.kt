package com.aura.assistant.ai

import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.IntentType

/**
 * Fast, deterministic, zero-latency offline Natural Language Understanding engine.
 * Handles flexible natural phrasing for device actions, clock/alarms, math, navigation,
 * and basic offline queries without requiring internet connectivity.
 */
class OfflineNaturalLanguageEngine {

    fun parse(rawInput: String): AssistantIntent {
        val text = rawInput.trim()
        val lower = text.lowercase()

        // 1. Stop / Cancel
        if (lower in setOf("stop", "stop speaking", "shut up", "be quiet", "quiet")) {
            return AssistantIntent(IntentType.STOP, text, directReply = "Okay.")
        }
        if (lower in setOf("cancel", "never mind", "nevermind", "abort", "forget it")) {
            return AssistantIntent(IntentType.CANCEL, text, directReply = "Cancelled.")
        }

        // 2. Call contact ("Call Mom", "Please call Mom", "Can you make a call to Mom?", "I want to call Mom")
        val callPatterns = listOf(
            Regex("(?:please\s+)?(?:can you\s+|could you\s+|i want to\s+|i'd like to\s+)?(?:make a\s+|place a\s+)?(?:phone\s+)?call(?:\s+to)?\s+(.+)", RegexOption.IGNORE_CASE),
            Regex("(?:dial|ring)\s+(.+)", RegexOption.IGNORE_CASE)
        )
        for (pattern in callPatterns) {
            val match = pattern.find(text)
            if (match != null && !lower.startsWith("remind me")) {
                val contact = cleanEntity(match.groupValues[1])
                if (contact.isNotBlank()) {
                    return AssistantIntent(
                        type = IntentType.CALL_CONTACT,
                        rawText = text,
                        parameters = mapOf("contact" to contact),
                        requiresConfirmation = true
                    )
                }
            }
        }

        // 3. Send SMS ("Send a message to Ravi saying I'll reach in 10 minutes")
        val smsWithBody = Regex(
            "(?:send\s+(?:a\s+)?(?:message|sms|text)\s+to|text|message)\s+(.+?)\s+(?:saying|that|:)\s+(.+)",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (smsWithBody != null) {
            val contact = cleanEntity(smsWithBody.groupValues[1])
            val body = smsWithBody.groupValues[2].trim()
            return AssistantIntent(
                type = IntentType.SEND_SMS,
                rawText = text,
                parameters = mapOf("contact" to contact, "message" to body),
                requiresConfirmation = true
            )
        }
        val smsContactOnly = Regex(
            "(?:send\s+(?:a\s+)?(?:message|sms|text)\s+to)\s+(.+)",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (smsContactOnly != null) {
            val contact = cleanEntity(smsContactOnly.groupValues[1])
            return AssistantIntent(
                type = IntentType.SEND_SMS,
                rawText = text,
                parameters = mapOf("contact" to contact),
                requiresConfirmation = true,
                missingSlot = "message",
                clarificationPrompt = "What would you like the message to $contact to say?"
            )
        }

        // 4. Set Alarm ("Set an alarm for 6 AM tomorrow", "Wake me up at 7:30 AM")
        if (lower.contains("alarm") || lower.startsWith("wake me")) {
            val timeMatch = Regex("(\d{1,2})(?::(\d{2}))?\s*(a\.?m\.?|p\.?m\.?)?", RegexOption.IGNORE_CASE)
                .find(lower)
            val params = mutableMapOf<String, String>()
            if (timeMatch != null) {
                params["hour"] = timeMatch.groupValues[1]
                params["minute"] = timeMatch.groupValues[2].ifEmpty { "0" }
                params["meridiem"] = timeMatch.groupValues[3].replace(".", "").lowercase()
                if (lower.contains("tomorrow")) params["day"] = "tomorrow"
                return AssistantIntent(IntentType.SET_ALARM, text, parameters = params)
            }
            return AssistantIntent(
                type = IntentType.SET_ALARM,
                rawText = text,
                missingSlot = "time",
                clarificationPrompt = "What time should I set the alarm for?"
            )
        }

        // 5. Set Timer ("Set a timer for 10 minutes", "Timer 30 seconds")
        if (lower.contains("timer")) {
            val durMatch = Regex("(\d+)\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr)", RegexOption.IGNORE_CASE)
                .find(lower)
            if (durMatch != null) {
                val amount = durMatch.groupValues[1].toIntOrNull() ?: 0
                val unit = durMatch.groupValues[2].lowercase()
                val seconds = when {
                    unit.startsWith("hour") || unit.startsWith("hr") -> amount * 3600
                    unit.startsWith("min") -> amount * 60
                    else -> amount
                }
                return AssistantIntent(
                    type = IntentType.SET_TIMER,
                    rawText = text,
                    parameters = mapOf("seconds" to seconds.toString(), "label" to "$amount $unit")
                )
            }
            return AssistantIntent(
                type = IntentType.SET_TIMER,
                rawText = text,
                missingSlot = "duration",
                clarificationPrompt = "How long should I set the timer for?"
            )
        }

        // 6. Reminders ("Remind me to call Ravi at 5 PM" / "Remind me to call Ravi tomorrow")
        val reminderMatch = Regex(
            "(?:please\s+)?(?:remind me to|set a reminder to|create a reminder to|remember to)\s+(.+)",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (reminderMatch != null) {
            val body = reminderMatch.groupValues[1].trim()
            val timeRegex = Regex("\b(?:at\s+)?(\d{1,2}(?::\d{2})?\s*(?:a\.?m\.?|p\.?m\.?))", RegexOption.IGNORE_CASE)
            val timeMatch = timeRegex.find(body)
            val isTomorrow = body.lowercase().contains("tomorrow")
            val taskText = body
                .replace(timeRegex, "")
                .replace(Regex("\btomorrow\b", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\btoday\b", RegexOption.IGNORE_CASE), "")
                .trim()
                .trimEnd(',', '.', ' ')

            val params = mutableMapOf("task" to taskText.ifEmpty { body })
            if (isTomorrow) params["date"] = "tomorrow"
            if (timeMatch != null) {
                params["time"] = timeMatch.groupValues[1].trim()
                return AssistantIntent(IntentType.CREATE_REMINDER, text, parameters = params)
            }
            return AssistantIntent(
                type = IntentType.CREATE_REMINDER,
                rawText = text,
                parameters = params,
                missingSlot = "time",
                clarificationPrompt = "What time would you like me to remind you?"
            )
        }

        // 7. Create Calendar Event ("Create a calendar event tomorrow at 10 AM called Project Meeting")
        if (lower.contains("calendar event") || lower.contains("schedule a meeting") || lower.contains("add event")) {
            val titleMatch = Regex("(?:called|named|titled|for)\s+(.+)", RegexOption.IGNORE_CASE).find(text)
            val timeMatch = Regex("(\d{1,2}(?::\d{2})?\s*(?:a\.?m\.?|p\.?m\.?))", RegexOption.IGNORE_CASE).find(text)
            val params = mutableMapOf<String, String>()
            params["title"] = titleMatch?.groupValues?.get(1)?.trim()?.trimEnd('.') ?: "New Event"
            if (lower.contains("tomorrow")) params["date"] = "tomorrow"
            if (timeMatch != null) params["time"] = timeMatch.groupValues[1].trim()
            return AssistantIntent(IntentType.CREATE_CALENDAR_EVENT, text, parameters = params)
        }

        // 8. Open Camera
        if (lower.contains("open camera") || lower.contains("take a photo") || lower.contains("take a picture") || lower == "camera") {
            return AssistantIntent(IntentType.OPEN_CAMERA, text)
        }

        // 9. Open Settings (Wi-Fi, Bluetooth, Location, System)
        if (lower.contains("wi-fi") || lower.contains("wifi")) {
            return AssistantIntent(IntentType.OPEN_SETTINGS, text, mapOf("target" to "wifi"))
        }
        if (lower.contains("bluetooth")) {
            return AssistantIntent(IntentType.OPEN_SETTINGS, text, mapOf("target" to "bluetooth"))
        }
        if (lower.contains("location settings") || lower.contains("gps settings")) {
            return AssistantIntent(IntentType.OPEN_SETTINGS, text, mapOf("target" to "location"))
        }
        if (lower.contains("open settings") || lower.contains("system settings") || lower == "settings") {
            return AssistantIntent(IntentType.OPEN_SETTINGS, text, mapOf("target" to "system"))
        }

        // 10. Volume Control
        if (lower.contains("volume")) {
            val direction = when {
                lower.contains("up") || lower.contains("increase") || lower.contains("raise") || lower.contains("louder") -> "up"
                lower.contains("down") || lower.contains("decrease") || lower.contains("lower") || lower.contains("quieter") -> "down"
                lower.contains("mute") || lower.contains("silent") -> "mute"
                lower.contains("unmute") -> "unmute"
                else -> "up"
            }
            return AssistantIntent(IntentType.ADJUST_VOLUME, text, mapOf("direction" to direction))
        }

        // 11. Media Playback
        if (lower.contains("play music") || lower.contains("play relaxing music") || lower.startsWith("play ")) {
            val query = text.replace(Regex("^(?:please\s+)?play\s*", RegexOption.IGNORE_CASE), "").trim()
            return AssistantIntent(IntentType.MEDIA_CONTROL, text, mapOf("command" to "play", "query" to query))
        }
        if (lower in setOf("pause", "pause music", "pause media")) {
            return AssistantIntent(IntentType.MEDIA_CONTROL, text, mapOf("command" to "pause"))
        }
        if (lower.contains("next song") || lower.contains("next track") || lower == "skip") {
            return AssistantIntent(IntentType.MEDIA_CONTROL, text, mapOf("command" to "next"))
        }
        if (lower.contains("previous song") || lower.contains("previous track")) {
            return AssistantIntent(IntentType.MEDIA_CONTROL, text, mapOf("command" to "previous"))
        }

        // 12. Navigate ("Navigate to Visakhapatnam", "Directions to Hyderabad")
        val navMatch = Regex("(?:navigate to|directions to|take me to|route to|go to)\s+(.+)", RegexOption.IGNORE_CASE)
            .find(text)
        if (navMatch != null) {
            return AssistantIntent(
                type = IntentType.NAVIGATE,
                rawText = text,
                parameters = mapOf("destination" to cleanEntity(navMatch.groupValues[1]))
            )
        }

        // 13. Read Notifications
        if (lower.contains("read") && lower.contains("notification")) {
            return AssistantIntent(IntentType.READ_NOTIFICATIONS, text)
        }

        // 14. Search Contacts
        val contactSearchMatch = Regex("(?:search contacts? for|find contact|look up contact)\s+(.+)", RegexOption.IGNORE_CASE)
            .find(text)
        if (contactSearchMatch != null) {
            return AssistantIntent(
                IntentType.SEARCH_CONTACTS,
                text,
                mapOf("query" to cleanEntity(contactSearchMatch.groupValues[1]))
            )
        }

        // 15. Smart Home ("Turn on living room light", "Switch off bedroom fan")
        val smartHomeMatch = Regex(
            "(?:turn|switch)\s+(on|off)\s+(?:the\s+)?(.+)",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (smartHomeMatch != null) {
            val action = smartHomeMatch.groupValues[1].lowercase()
            val device = cleanEntity(smartHomeMatch.groupValues[2])
            return AssistantIntent(
                IntentType.SMART_HOME_CONTROL,
                text,
                mapOf("action" to action, "device" to device)
            )
        }

        // 16. Open Application ("Open YouTube", "Launch WhatsApp", "Start Spotify")
        val openAppMatch = Regex("(?:please\s+)?(?:open|launch|start)\s+(.+)", RegexOption.IGNORE_CASE)
            .find(text)
        if (openAppMatch != null) {
            val appName = cleanEntity(openAppMatch.groupValues[1])
            if (appName.isNotBlank()) {
                return AssistantIntent(IntentType.OPEN_APP, text, mapOf("appName" to appName))
            }
        }

        // 17. Web Search ("Search the internet for the latest ISRO news", "Google ...")
        val searchMatch = Regex(
            "(?:search(?:\s+the\s+(?:web|internet))?\s+for|google|look up)\s+(.+)",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (searchMatch != null) {
            return AssistantIntent(
                IntentType.WEB_SEARCH,
                text,
                mapOf("query" to cleanEntity(searchMatch.groupValues[1]))
            )
        }

        // 18. Time & Date
        if (lower.contains("what time is it") || lower.contains("current time") || lower == "time") {
            return AssistantIntent(IntentType.GET_TIME, text)
        }
        if (lower.contains("today's date") || lower.contains("what date") || lower.contains("what day is it") || lower == "date") {
            return AssistantIntent(IntentType.GET_DATE, text)
        }

        // 19. Calculations
        if (lower.startsWith("calculate") || lower.startsWith("compute") ||
            Regex("\d+\s*(?:\+|\-|\*|/|multiplied by|times|divided by|plus|minus|percent of)").containsMatchIn(lower)
        ) {
            val result = SafeMathEvaluator.evaluate(text)
            if (result != null) {
                return AssistantIntent(
                    IntentType.CALCULATE,
                    text,
                    mapOf("expression" to text, "result" to SafeMathEvaluator.formatNumber(result))
                )
            }
        }

        // 20. Online-first categories (Weather, Translation, General QA)
        if (lower.contains("weather") || lower.contains("temperature") || lower.contains("forecast")) {
            return AssistantIntent(IntentType.GET_WEATHER, text, confidence = 0.9f)
        }
        if (lower.contains("translate")) {
            return AssistantIntent(IntentType.TRANSLATE, text, confidence = 0.9f)
        }

        return AssistantIntent(IntentType.GENERAL_QA, text, confidence = 0.6f)
    }

    private fun cleanEntity(raw: String): String =
        raw.trim().trimEnd('.', '?', '!', ',').trim()
}
