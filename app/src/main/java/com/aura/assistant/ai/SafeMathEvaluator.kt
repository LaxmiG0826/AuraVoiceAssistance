package com.aura.assistant.ai

import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Recursive-descent arithmetic expression evaluator supporting natural spoken math.
 */
object SafeMathEvaluator {

    fun normalizeSpokenMath(input: String): String {
        var s = input.lowercase().trim()
        s = s.replace(Regex("^(calculate|compute|what is|what's|solve|evaluate)\s+"), "")
        s = s.replace("multiplied by", "*")
        s = s.replace("times", "*")
        s = s.replace("into", "*")
        s = s.replace("x", "*")
        s = s.replace("divided by", "/")
        s = s.replace("over", "/")
        s = s.replace("plus", "+")
        s = s.replace("minus", "-")
        s = s.replace("to the power of", "^")
        s = s.replace("power", "^")
        // Handle "X percent of Y" -> (X / 100) * Y
        val pctRegex = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:percent|%)\\s*of\\s*(\\d+(?:\\.\\d+)?)")
        s = pctRegex.replace(s) { m ->
            "(${m.groupValues[1]}/100)*${m.groupValues[2]}"
        }
        // Handle "square root of X"
        val sqrtRegex = Regex("square root of\\s*(\\d+(?:\\.\\d+)?)")
        s = sqrtRegex.replace(s) { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: 0.0
            sqrt(v).toString()
        }
        return s.replace(Regex("[^0-9.+\-*/^()%]"), "")
    }

    fun evaluate(expression: String): Double? {
        val cleaned = normalizeSpokenMath(expression)
        if (cleaned.isBlank()) return null
        return runCatching {
            val parser = Parser(cleaned)
            val value = parser.parseExpression()
            if (parser.pos < cleaned.length || value.isNaN() || value.isInfinite()) null else value
        }.getOrNull()
    }

    fun formatNumber(value: Double): String {
        return if (value % 1.0 == 0.0 && value in -1e12..1e12) {
            value.toLong().toString()
        } else {
            String.format("%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    private class Parser(private val str: String) {
        var pos = 0

        fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < str.length) {
                when (str[pos]) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < str.length) {
                when (str[pos]) {
                    '*' -> { pos++; x *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Division by zero")
                        x /= d
                    }
                    '%' -> { pos++; x %= parseFactor() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos < str.length && str[pos] == '+') { pos++; return parseFactor() }
            if (pos < str.length && str[pos] == '-') { pos++; return -parseFactor() }

            var x: Double
            val startPos = pos
            if (pos < str.length && str[pos] == '(') {
                pos++
                x = parseExpression()
                if (pos < str.length && str[pos] == ')') pos++
            } else {
                while (pos < str.length && (str[pos].isDigit() || str[pos] == '.')) pos++
                if (startPos == pos) throw IllegalArgumentException("Unexpected char")
                x = str.substring(startPos, pos).toDouble()
            }

            if (pos < str.length && str[pos] == '^') {
                pos++
                x = x.pow(parseFactor())
            }
            return x
        }
    }
}
