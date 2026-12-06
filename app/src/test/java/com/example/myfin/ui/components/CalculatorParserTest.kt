package com.example.myfin.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorParserTest {

    @Test
    fun `basic arithmetic and operator precedence evaluate accurately`() {
        assertEquals(14.0, evaluateMathExpression("2 + 3 * 4")!!, 0.0001)
        assertEquals(20.0, evaluateMathExpression("(2 + 3) * 4")!!, 0.0001)
        assertEquals(1250.5, evaluateMathExpression("2,501 ÷ 2")!!, 0.0001)
        assertEquals(-15.0, evaluateMathExpression("-5 × 3")!!, 0.0001)
    }

    @Test
    fun `percentage semantics handle additive markup discount and bare ratios`() {
        assertEquals(110.0, evaluateMathExpression("100 + 10%")!!, 0.0001)
        assertEquals(85.0, evaluateMathExpression("100 - 15%")!!, 0.0001)
        assertEquals(100.0, evaluateMathExpression("200 * 50%")!!, 0.0001)
        assertEquals(400.0, evaluateMathExpression("100 / 25%")!!, 0.0001)
        assertEquals(0.20, evaluateMathExpression("(10 + 10)%")!!, 0.0001)
        assertEquals(11.0, evaluateMathExpression("(10 + 10%)")!!, 0.0001)
    }

    @Test
    fun `invalid inputs and division by zero fail safely without exceptions`() {
        assertNull(evaluateMathExpression(""))
        assertNull(evaluateMathExpression("   "))
        assertTrue(evaluateMathExpression("10 / 0")!!.isNaN())
        assertTrue(evaluateMathExpression("(5 + 2")!!.isNaN())
        assertTrue(evaluateMathExpression("12 + abc")!!.isNaN())
    }
}
