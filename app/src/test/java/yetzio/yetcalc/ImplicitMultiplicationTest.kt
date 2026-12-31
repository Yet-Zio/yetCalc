package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator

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
        check((calc.evaluate("2*pi*3") as CalcResult.Value).text, "2pi(3)")
        check((calc.evaluate("2*[phi]*e") as CalcResult.Value).text, "2[phi]e")
    }

    @Test
    fun namesAreNotSplit() {
        check("2", "log10(100)")
        check("6", "Stirl1(4,3)")
        check("55", "sum(i,1,10,i)")
        check("200000", "2E5")
        for (expr in listOf("10%5", "5!3", "2 3", "1_2")) assertEquals(expr, CalcResult.Error.INVALID, calc.evaluate(expr))
    }
}
