package com.aura.assistant

import com.aura.assistant.ai.ConversationContextManager
import com.aura.assistant.ai.OfflineNaturalLanguageEngine
import com.aura.assistant.domain.model.ConversationMessage
import com.aura.assistant.domain.model.IntentType
import com.aura.assistant.domain.model.MessageSender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationContextManagerTest {

    @Test
    fun resolvesMultiTurnReminderSlotFilling() {
        val nlu = OfflineNaturalLanguageEngine()
        val ctx = ConversationContextManager()

        val firstTurn = nlu.parse("Remind me to call Ravi tomorrow")
        assertEquals(IntentType.CREATE_REMINDER, firstTurn.type)
        assertEquals("time", firstTurn.missingSlot)

        ctx.setPendingSlot(firstTurn, "time")
        val completed = ctx.resolvePendingSlot("At 10 AM")
        assertNotNull(completed)
        assertEquals(IntentType.CREATE_REMINDER, completed!!.type)
        assertEquals("At 10 AM", completed.parameters["time"])
        assertEquals("tomorrow", completed.parameters["date"])
    }

    @Test
    fun enrichesFollowUpPronounsFromTopic() {
        val ctx = ConversationContextManager()
        ctx.updateTopicFromTurn("Find information about ISRO", "ISRO is India's space agency.")
        val history = listOf(ConversationMessage(sender = MessageSender.USER, text = "Find information about ISRO"))
        val enriched = ctx.enrichPronounsIfNeeded("When was it established?", history)
        assertTrue(enriched.contains("ISRO"))
    }
}
