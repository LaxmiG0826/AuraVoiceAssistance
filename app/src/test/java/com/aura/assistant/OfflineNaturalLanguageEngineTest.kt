package com.aura.assistant

import com.aura.assistant.ai.OfflineNaturalLanguageEngine
import com.aura.assistant.domain.model.IntentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineNaturalLanguageEngineTest {

    private val engine = OfflineNaturalLanguageEngine()

    @Test
    fun parsesFlexibleCallPhrasingAsSameIntent() {
        val phrases = listOf(
            "Call Mom",
            "Please call Mom.",
            "Can you make a call to Mom?",
            "I want to call Mom"
        )
        for (phrase in phrases) {
            val intent = engine.parse(phrase)
            assertEquals("Failed for: $phrase", IntentType.CALL_CONTACT, intent.type)
            assertEquals("Mom", intent.parameters["contact"])
            assertTrue(intent.requiresConfirmation)
        }
    }

    @Test
    fun parsesSmsAlarmTimerAndReminder() {
        val sms = engine.parse("Send a message to Ravi saying I'll reach in 10 minutes")
        assertEquals(IntentType.SEND_SMS, sms.type)
        assertEquals("Ravi", sms.parameters["contact"])
        assertEquals("I'll reach in 10 minutes", sms.parameters["message"])

        val alarm = engine.parse("Set an alarm for 6 AM tomorrow")
        assertEquals(IntentType.SET_ALARM, alarm.type)
        assertEquals("6", alarm.parameters["hour"])
        assertEquals("am", alarm.parameters["meridiem"])

        val timer = engine.parse("Set a timer for 10 minutes")
        assertEquals(IntentType.SET_TIMER, timer.type)
        assertEquals("600", timer.parameters["seconds"])

        val reminderNoTime = engine.parse("Remind me to call Ravi tomorrow")
        assertEquals(IntentType.CREATE_REMINDER, reminderNoTime.type)
        assertEquals("time", reminderNoTime.missingSlot)
    }

    @Test
    fun parsesDeviceAndNavigationIntents() {
        assertEquals(IntentType.OPEN_APP, engine.parse("Open YouTube").type)
        assertEquals(IntentType.OPEN_APP, engine.parse("Open WhatsApp").type)
        assertEquals(IntentType.ADJUST_VOLUME, engine.parse("Turn the volume down").type)
        assertEquals(IntentType.GET_TIME, engine.parse("What time is it?").type)
        assertEquals(IntentType.GET_DATE, engine.parse("What is today's date?").type)
        assertEquals(IntentType.NAVIGATE, engine.parse("Navigate to Visakhapatnam").type)
        assertEquals(IntentType.WEB_SEARCH, engine.parse("Search the internet for the latest ISRO news").type)
        assertEquals(IntentType.CREATE_CALENDAR_EVENT, engine.parse("Create a calendar event tomorrow at 10 AM called Project Meeting").type)
        assertEquals(IntentType.STOP, engine.parse("Stop").type)
        assertEquals(IntentType.CANCEL, engine.parse("Cancel").type)
    }
}
