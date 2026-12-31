package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.component.KEY_MODES
import yetzio.yetcalc.component.argumentHint
import yetzio.yetcalc.component.continueResult

class TypedInputTest {
    @Test
    fun operatorsWorkOnTheWholeResult() {
        assertEquals("(-2)²", continueResult("-2", "²"))
        assertEquals("(-2)^", continueResult("-2", "^"))
        assertEquals("√(9)", continueResult("9", "√("))
        assertEquals("(x+1)*", continueResult("x+1", "*"))
        assertNull(continueResult("5x", "*"))
        assertNull(continueResult("2", "²"))
        assertNull(continueResult("-2", "+"))
        assertNull(continueResult("1.0E-7", "²"))
        assertNull(continueResult("9", "sin("))
    }

    @Test
    fun argumentsAreNamed() {
        fun current(text: String) = argumentHint(text, text.length)?.let { it.arguments[it.current] }
        assertEquals("f(x)", current("∫("))
        assertEquals("x", current("∫(x²,"))
        assertEquals("from", current("2+∫(sin(x),x,"))
        assertEquals("r", current("3nCr(5,"))
        assertEquals("n", current("∂n(x^3,"))
        assertEquals("…", current("mean(1,2,3,4,"))
        assertNull(current("∫(x²,x,0,1)"))
        assertNull(current("sin("))
        assertNull(current("5+3"))
    }

    // Each key types something the calculator knows
    @Test
    fun allKeysWork() {
        for (mode in KEY_MODES) for (key in mode.keys) {
            val input = key.input
            if (input.last() != '(') {
                val texts = listOf(input, "5$input", "5${input}2", "x=5${input}y=2")
                assertNotNull("${mode.name} ${key.label}", texts.map { Calculator().evaluate(it) }.firstOrNull { it != CalcResult.Error.INVALID })
            } else {
                val hint = argumentHint(input, input.length)
                val names = hint?.arguments ?: listOf("0.5")
                val texts = (1..names.size).map { count -> input + names.take(count).map { if (it in listOf("x", "i") && names[0] != it && hint?.function in
                    listOf("∫", "∂", "∂-", "∂+", "∂n", "∆", "∇", "solve", "lim")) "x" else if (it == "f(x)" || it == "f(x) = 0") "x-1" else "1" }.joinToString(",") + ")" } +
                    "${input}i,1,3,i)"
                assertNotNull("${mode.name} ${key.label} $texts", texts.map { Calculator().evaluate(it) }.firstOrNull { it != CalcResult.Error.INVALID })
            }
        }
    }
}
