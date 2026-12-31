package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.component.SignChange
import yetzio.yetcalc.component.changeSign

class SignChangeTest {
    private fun change(expr: String) = changeSign(expr, expr.length).text

    /** Both directions, with the cursor at the end. */
    private fun assertSwaps(first: String, second: String) {
        assertEquals(SignChange(second, second.length), changeSign(first, first.length))
        assertEquals(SignChange(first, first.length), changeSign(second, second.length))
    }

    @Test
    fun changesNumbersAndResults() {
        assertSwaps("5", "-5")
        assertSwaps("0.75", "-0.75")
        assertSwaps("1.0E20", "-1.0E20")
        assertSwaps("1.0E-7", "-1.0E-7")
        assertSwaps("", "-")
    }

    @Test
    fun swapsPlusAndMinus() {
        assertSwaps("3+5", "3-5")
        assertSwaps("3+", "3-")
        assertSwaps("3 + 5", "3 - 5")
        assertSwaps("200+10%", "200-10%")
        assertSwaps("1.0E-7+5", "1.0E-7-5")
    }

    @Test
    fun addsASignAfterOtherOperators() {
        assertSwaps("3*5", "3*-5")
        assertSwaps("3*", "3*-")
        assertSwaps("2^3", "2^-3")
        assertSwaps("(5", "(-5")
        assertSwaps("max(1,5", "max(1,-5")
        assertEquals("3-5", change("3--5"))
    }

    @Test
    fun changesWholeValues() {
        assertSwaps("(1+2)", "-(1+2)")
        assertSwaps("4*sin(30)", "4*-sin(30)")
        assertSwaps("1+2pi", "1-2pi")
        assertSwaps("[phi]", "-[phi]")
        assertSwaps("9^(1/2)", "-9^(1/2)")
        assertSwaps("3*√(9)", "3*-√(9)")
        assertSwaps("1+|5|", "1-|5|")
        assertSwaps("5²", "-5²")
        assertEquals("1-9^(1/2)", change("1+9^(1/2)"))
    }

    @Test
    fun usesTheValueBeforeTheCursor() {
        assertEquals(SignChange("-12+3", 3), changeSign("12+3", 2))
        assertEquals(SignChange("12+3", 1), changeSign("-12+3", 2))
        assertEquals(SignChange("-12+3", 1), changeSign("12+3", 0))
        assertEquals(SignChange("12-3", 3), changeSign("12+3", 3))
        // Brackets that do not match
        assertEquals("-5)", change("5)"))
    }

    @Test
    fun resultsAreRight() {
        val calculator = Calculator()
        fun result(expr: String) = (calculator.evaluate(expr) as CalcResult.Value).text

        assertEquals("-15", result(change("3*5")))
        assertEquals("0.125", result(change("2^3")))
        assertEquals("-3", result(change("9^(1/2)")))
        assertEquals("-2", result(change("4*sin(30)")))
        assertEquals("-2", result(change("4*sin(30)")))
        assertEquals("180", result(change("200+10%")))
        assertEquals("-120", result(change("5!")))
        assertEquals("-0.5", result(change("sin(30)")))
        assertEquals(result("0-3*pi"), result(change("3*pi")))
        assertEquals(result("0-2*pi"), result(change("2pi")))
    }
}
