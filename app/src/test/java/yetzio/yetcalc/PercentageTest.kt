package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator

class PercentageTest {
    private val calc = Calculator()

    private fun check(expected: String, expr: String) {
        assertEquals(expr, expected, (calc.evaluate(expr) as CalcResult.Value).text)
    }

    @Test
    fun percentagesAreRelativeAfterPlusAndMinus() {
        check("180", "200-10%")
        check("110", "100+10%")
        check("162", "200-10%-10%")
        check("110", "(50+50)+10%")
        check("115", "50+50+10%+5")
        check("99", "100-(10%*10)")
        check("180", "200 - 10%")
        check("90", "100-(5+5)%")
        check("20", "2*(20-50%)")
    }

    @Test
    fun otherPercentagesStayPlain() {
        check("20", "200*10%")
        check("2000", "200/10%")
        check("199.5", "200-10%*5")
        check("0.1", "10%")
        check("-0.1", "-10%")
        check("-20", "200*-10%")
    }

    @Test
    fun functionsAndScientificNumbersAreUnderstood() {
        check("90", "max(50,100-10%)")
        check("9", "sqrt(100)-10%")
        check("1.8E-7", "2.0E-7-10%")
        check("18000000000", "2.0E10-10%")
    }

    @Test
    fun strictModeKeepsTheOldMeaning() {
        calc.strictPercentages = true
        check("199.9", "200-10%")
    }
}
