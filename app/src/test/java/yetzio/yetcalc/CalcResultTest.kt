package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.component.ProgrammerCalculator
import yetzio.yetcalc.component.startsNewCalculation
import yetzio.yetcalc.enums.NumberSystem

class CalcResultTest {
    private val calc = Calculator()
    private val pgCalc = ProgrammerCalculator()

    private fun value(text: String) = CalcResult.Value(text)

    @Test
    fun divisionByZeroIsReported() {
        for (expr in listOf("5/0", "5/0.0", "0/0", "5/(2-2)", "1+5/-0", "5/sin(0)", "7#0")) {
            assertEquals(expr, CalcResult.Error.DIVIDE_BY_ZERO, calc.evaluate(expr))
        }
    }

    @Test
    fun otherErrorsAreToldApart() {
        assertEquals(CalcResult.Error.INVALID, calc.evaluate("5+"))
        assertEquals(CalcResult.Error.INVALID, calc.evaluate("5/("))
        assertEquals(CalcResult.Error.UNDEFINED, calc.evaluate("ln(-1)"))
        assertEquals(CalcResult.Error.TOO_LARGE, calc.evaluate("9^999999999"))
    }

    @Test
    fun errorsDoNotAffectLaterCalculations() {
        calc.evaluate("5/0")
        assertEquals(CalcResult.Value("1.5", "3/2"), calc.evaluate("1.5"))
        assertEquals(value("15"), calc.evaluate("7+8"))
        assertEquals(value("2.951266543065275E94"), calc.evaluate("9^99"))
    }

    @Test
    fun programmerErrorsAreToldApart() {
        assertEquals(CalcResult.Error.DIVIDE_BY_ZERO, pgCalc.evaluate("5/0", NumberSystem.DEC))
        assertEquals(CalcResult.Error.INVALID, pgCalc.evaluate("5+", NumberSystem.DEC))
        assertEquals(value("1E"), pgCalc.evaluate("F+F", NumberSystem.HEX))
    }

    @Test
    fun onlyOperandsStartANewCalculation() {
        for (input in listOf("9", ".", "(", "pi", "sin(", "[phi]")) assertTrue(input, startsNewCalculation(input))
        for (input in listOf("+", "-", "*", "/", "^", "^(1/2)", "^2", "%", "!", "#", ",", ")", " ")) {
            assertFalse(input, startsNewCalculation(input))
        }
    }
}
