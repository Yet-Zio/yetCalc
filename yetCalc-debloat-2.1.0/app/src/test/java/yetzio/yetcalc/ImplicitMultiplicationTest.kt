package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.component.addImplicitMultiplication

class ImplicitMultiplicationTest {
    private val calc = Calculator()

    private fun check(expected: String, expr: String) =
        assertEquals(expr, expected, (calc.evaluate(expr) as? CalcResult.Value)?.text)

    @Test
    fun missingSignsAreAdded() {
        check("20", "4(5)")
        check("6", "(2)(3)")
        check("6", "(2)3")
        check("9", "6/2(3)")
        check("32", "2^3(4)")
        check("1", "2sin(30)")
        check("100", "50%(200)")
        check("12", "3!(2)")
        check("1", "int(2x, x, 0, 1)")
        check("200000000000000000000", "1.0E20(2)".also { calc.disableScientificNotation = true })
        assertEquals("2*pi*(3)", addImplicitMultiplication("2pi(3)"))
        assertEquals("2*[phi]*e", addImplicitMultiplication("2[phi]e"))
    }

    @Test
    fun otherInputIsUnchanged() {
        for (expr in listOf("", "2+3", "log10(100)", "2E5", "2.0E-7", "Stirl1(4,2)", "sum(i,1,10,i)", "10%5", "5!3", "2 3",
            "1_2", "sin(30)+cos(60)", "5-(3)", "-(2)", "x(2)", "2^(1/2)", "nCr(5,2)", "[phi]+1", "7#2", "5 + (3)")) {
            assertEquals(expr, addImplicitMultiplication(expr))
        }
    }
}
