package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mariuszgromada.math.mxparser.Expression
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.component.ExactCalculator
import kotlin.math.abs
import kotlin.random.Random

class ExactCalculatorTest {
    private val calc = Calculator()
    private val exact = ExactCalculator()

    private fun result(expr: String) = calc.evaluate(expr) as CalcResult.Value
    private fun check(expected: String, expr: String) = assertEquals(expr, expected, result(expr).text)

    @Test
    fun noRoundingErrors() {
        check("0.7", "70%")
        check("1.4", "140%")
        check("0.3", "0.1+0.2")
        check("0.3", "0.1+0.1+0.1")
        check("1.2E-21", "0.00000000003*0.00000000004")
        check("1", "100000000000000000000+1-100000000000000000000")
        check("0.3333333333333333", "1/3")
        check("0.5", "sin(30)")
        check("-720", "-6!")
        check("17.43", "7--10.43")
        check("4", "-2^2")
        check("-2", "1+6/-(2)")
        check("1", "5-2^2")
    }

    @Test
    fun largeNumbers() {
        check("10000000", "10000000")
        check("999999999999999", "1000000000000000-1")
        check("1.0E20", "10^20")
        check("18446744073709551616", "2^64")
        check("1.5511210043330985984E25", "25!")
        check("-1.0E20", "-(10^20)")
        calc.disableScientificNotation = true
        check("1267650600228229401496703205376", "2^100")
        check("0.0000001", "1/10000000")
    }

    @Test
    fun roundedResultsStayExact() {
        check("1", result("1/3").text + "*3")
        check("-2", result("-2/3").text + "*3")
        check("9", result("9^99").text + "/9^98")
        check("3", result("sqrt(3)").text + "^2")
        check("10", result("sqrt(10)").text + "^2")
    }

    @Test
    fun fractions() {
        assertEquals("3/4", result("0.75").fraction)
        assertEquals("-7/3", result("-7/3").fraction)
        assertNull(result("4/2").fraction)
        assertNull(result("sqrt(2)").fraction)
        assertNull(result("1.23456789").fraction)
    }

    @Test
    fun otherInputIsLeftToMXparser() {
        for (expr in listOf("", "5+", "5.", "()", "(5", "5)", "2(3)", "5/0", "0^0", "4^0.5", "sin(1)", "pi", "5 5", "7#2",
            "9^9999", "2^2^3", "(".repeat(5000), "1E99999")) {
            assertNull(expr, exact.evaluate(expr))
        }
    }

    // Operators have to mean the same in both calculators
    @Test
    fun agreesWithMXparser() {
        val random = Random(42)
        fun number() = when (random.nextInt(4)) {
            0 -> "${random.nextInt(1, 30)}.${random.nextInt(1, 100)}"
            1 -> "${random.nextInt(1, 10)}E${random.nextInt(-3, 4)}"
            else -> "${random.nextInt(0, 20)}"
        }
        fun expr(depth: Int): String = when (if (depth == 0) 0 else random.nextInt(9)) {
            0 -> number()
            1 -> "(${expr(depth - 1)})"
            2 -> "-${expr(depth - 1)}"
            3 -> "${number()}%"
            4 -> "${expr(depth - 1)}^${random.nextInt(-2, 4)}"
            5 -> "(${random.nextInt(0, 7)}!)" // mXparser reads -6! as (-6)!
            else -> expr(depth - 1) + "+-*/".random(random) + expr(depth - 1)
        }

        var compared = 0
        repeat(5000) {
            val text = expr(4)
            val value = exact.evaluate(text)?.round(17)?.toDouble() ?: return@repeat
            val expected = Expression(text).calculate()
            // mXparser rejects -- and +- and calculates 1+6/-(2) wrong
            if ("--" in text || "+-" in text || "/-(" in text || "*-(" in text) return@repeat
            compared++
            assertEquals(text, expected, value, 1e-6 * maxOf(1.0, abs(expected)))
        }
        assert(compared > 1000) { compared }
    }
}
