package com.exear11code.keyboard

import com.exear11code.keyboard.tools.MiniCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MiniCalculatorTest {

    @Test
    fun evaluatesBasicOperationsAndPrecedence() {
        assertEquals("14", MiniCalculator.evaluate("2+3*4"))
        assertEquals("20", MiniCalculator.evaluate("(2+3)*4"))
        assertEquals("2.5", MiniCalculator.evaluate("5/2"))
    }

    @Test
    fun handlesDivisionByZeroAndInvalidInputSafely() {
        assertNull(MiniCalculator.evaluate("10/0"))
        assertNull(MiniCalculator.evaluate(""))
        assertNull(MiniCalculator.evaluate("abc"))
    }
}
