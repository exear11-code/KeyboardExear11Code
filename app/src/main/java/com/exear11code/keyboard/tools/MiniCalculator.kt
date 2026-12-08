package com.exear11code.keyboard.tools

import java.math.BigDecimal
import java.math.RoundingMode

object MiniCalculator {

    fun evaluate(expression: String): String? {
        val clean = expression.replace("×", "*").replace("÷", "/").replace(" ", "")
        if (clean.isEmpty()) return null
        return try {
            val parser = Parser(clean)
            val result = parser.parseExpression()
            if (parser.pos != clean.length) return null
            val bd = BigDecimal.valueOf(result).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
            bd.toPlainString()
        } catch (_: Exception) {
            null
        }
    }

    private class Parser(private val s: String) {
        var pos = 0

        fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; x *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("División por cero")
                        x /= d
                    }
                    else -> return x
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos < s.length && s[pos] == '+') { pos++; return parseFactor() }
            if (pos < s.length && s[pos] == '-') { pos++; return -parseFactor() }
            val start = pos
            if (pos < s.length && s[pos] == '(') {
                pos++
                val x = parseExpression()
                if (pos < s.length && s[pos] == ')') pos++
                return x
            }
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("Token inválido")
            return s.substring(start, pos).toDouble()
        }
    }
}
