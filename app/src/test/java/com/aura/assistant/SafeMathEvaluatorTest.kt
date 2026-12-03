package com.aura.assistant

import com.aura.assistant.ai.SafeMathEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SafeMathEvaluatorTest {

    @Test
    fun evaluatesNaturalLanguageMultiplication() {
        val result = SafeMathEvaluator.evaluate("Calculate 25 multiplied by 48")
        assertNotNull(result)
        assertEquals("1200", SafeMathEvaluator.formatNumber(result!!))
    }

    @Test
    fun evaluatesPercentagesAndPrecedence() {
        val pct = SafeMathEvaluator.evaluate("15 percent of 200")
        assertEquals("30", SafeMathEvaluator.formatNumber(pct!!))

        val order = SafeMathEvaluator.evaluate("2 + 3 * 4")
        assertEquals("14", SafeMathEvaluator.formatNumber(order!!))
    }

    @Test
    fun returnsNullOnDivisionByZero() {
        assertNull(SafeMathEvaluator.evaluate("10 divided by 0"))
    }
}
