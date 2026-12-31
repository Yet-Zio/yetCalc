package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.engine.Evaluator
import yetzio.yetcalc.engine.FastCompiler
import yetzio.yetcalc.engine.Library
import yetzio.yetcalc.engine.MathError
import yetzio.yetcalc.engine.Num
import yetzio.yetcalc.engine.Parser
import yetzio.yetcalc.enums.AngleMode
import java.math.BigDecimal
import kotlin.math.abs

class EngineTest {
    private val calc = Calculator()
    private val library = Library()

    private fun result(expr: String) = calc.evaluate(expr) as? CalcResult.Value ?: throw AssertionError("$expr: ${calc.evaluate(expr)}")
    private fun check(expected: String, expr: String) = assertEquals(expr, expected, result(expr).text)
    private fun near(expected: Double, expr: String, error: Double = 1e-13) {
        val value = result(expr).text.toDouble()
        assertTrue("$expr: $value", abs(value - expected) <= error * maxOf(1.0, abs(expected)))
    }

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
        check("17.43", "7--10.43")
        check("-2", "1+6/-(2)")
        check("1", "5-2^2")
        check("2", "sqrt(2)^2")
        check("1", "sin(20)^2+cos(20)^2")
        check("0", "sqrt(8)-2sqrt(2)")
        check("5", "log2(32)")
    }

    @Test
    fun largeNumbers() {
        check("10000000", "10000000")
        check("999999999999999", "1000000000000000-1")
        check("1.0E20", "10^20")
        check("18446744073709551616", "2^64")
        check("1.5511210043330985984E25", "25!")
        check("-1.0E20", "-(10^20)")
        check("2.824229407960348E456573", "100000!")
        calc.disableScientificNotation = true
        check("1267650600228229401496703205376", "2^100")
        check("0.0000001", "1/10000000")
        check("1.0E5000", "10^5000")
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
    fun operatorsHaveTheUsualOrder() {
        check("-4", "-2^2")
        check("4", "(-2)^2")
        check("512", "2^3^2")
        check("64", "2^3!")
        check("9", "6/2(3)")
        check("65536", "2^^4")
        check("1", "7#2")
        check("-2", "(-8)^(1/3)")
        check("4", "(-8)^(2/3)")
        check("1", "3>2 & 2≥2")
        check("1", "1|0")
        check("7", "|-3|+|4|")
        check("12", "3|-4|")
    }

    @Test
    fun symbolsAreUnderstood() {
        check("3", "√(9)")
        check("3", "√9")
        check("2", "∛(8)")
        check("2", "∜16")
        check("25", "5²")
        check("55", "∑(i,1,10,i)")
        check("120", "∏(i,1,5,i)")
        check("9", "∫(x²,x,0,3)")
        check("6", "∂(x²,x,3)")
        check("6", "∂-(x²,x,3)")
        check("6", "∂+(x²,x,3)")
        check("20", "∂n(x^5,2,x,1)")
        check("24", "Γ(5)")
        check("-0.5772156649015329", "ψ(1)")
        check("6.283185307179586", "2π")
        check("3", "6÷2×1")
        check("1.618033988749895", "φ")
    }

    @Test
    fun knownValues() {
        calc.angleMode = AngleMode.RADIAN
        near(0.8414709848078965, "sin(1)")
        near(1.7724538509055159, "Gamma(0.5)")
        near(3.323350970447843, "2.5!")
        near(0.8427007929497149, "erf(1)")
        near(0.4769362762044699, "erfInv(0.5)")
        near(0.5671432904097838, "LambW0(1)")
        near(1.8951178163559368, "Ei(1)")
        near(1.6449340668482264, "zeta(2)")
        near(0.7390851332151607, "solve(cos(x)-x,x,0,1)")
        near(1.7724538509055159, "int(e^(-x^2),x,-∞,∞)")
        near(2.0, "int(sin(x),x,0,pi)")
        near(1.0, "lim(sin(x)/x,x,0)")
        near(2.718281828459045, "lim((1+1/x)^x,x,∞)", 1e-9)
        near(1.6449340668482264, "sum(i,1,1000000,1/i^2)", 1e-5)
        near(0.9750021048517795, "cNor(1.96)")
        near(0.3141592653589793e-2, "pi/1000")
        near(0.6931471805599453, "der(2^x,x,0)")
    }

    @Test
    fun statistics() {
        check("5.5", "mean(1,10)")
        check("3", "med(5,1,3)")
        check("1", "var(1,2,3)")
        check("120", "nPr(5,5)")
        check("10", "nCr(5,2)")
        check("12", "gcd(24,36)")
        check("72", "lcm(24,36)")
        check("1", "isprime(1000000007)")
        check("0.25", "binompdf(1,2,0.5)-0.25")
    }

    @Test
    fun morePrecision() {
        calc.digits = 60
        check("3.14159265358979323846264338327950288419716939937510582097494", "pi")
        check("1.41421356237309504880168872420969807856967187537694807317668", "√2")
        check("0.841470984807896506652502321630298999622563060798371065672752", "sin(1)".also { calc.angleMode = AngleMode.RADIAN })
        check("0.577215664901532860606512090082402431042159335939923598805767", "γ")
        check("1.77245385090551602729816748334114518279754945612238712821381", "Γ(1/2)")
        check("0.842700792949714869341220635082609259296066997966302908459938", "erf(1)")
        calc.digits = 10
        check("0.3333333333", "1/3")
    }

    @Test
    fun wrongInputIsReported() {
        for (expr in listOf("", "5+", "5.", "()", "5)", "5 5", "2,3", "sin()", "sin(1,2)", "int(x,x,1)", "[abc]", "(".repeat(5000), "1..2", "*3")) {
            assertEquals(expr.take(20), CalcResult.Error.INVALID, calc.evaluate(expr))
        }
        assertEquals(CalcResult.Error.TOO_LARGE, calc.evaluate("9^9^9^9"))
        assertEquals(CalcResult.Error.TOO_LARGE, calc.evaluate("1E9999999999"))
        assertEquals(CalcResult.Error.UNDEFINED, calc.evaluate("tan(90)"))
        assertEquals(CalcResult.Error.UNDEFINED, calc.evaluate("ln(0)"))
        assertEquals(CalcResult.Error.UNDEFINED, calc.evaluate("(-1)^0.5"))
        assertEquals(CalcResult.Error.NO_SOLUTION, calc.evaluate("solve(x^2+1,x,0,5)"))
    }

    @Test
    fun allFunctionsWork() {
        // Every function takes some number of ordinary arguments without crashing
        for (name in Library.functionNames) for (count in 0..5) for (value in listOf("0.5", "2", "-3")) {
            val expr = "$name(${List(count) { value }.joinToString(",")})"
            calc.evaluate(expr)
        }
        for (name in Library.constantNames - "inf") check(result(name).text, name)
    }

    @Test
    fun graphsUseTheSameValues() {
        val functions = listOf("x^2-3x+1", "sin(x)", "2^x", "x^(1/3)", "x^(2/3)", "ln(x)", "|x|", "tan(x)", "e^(-x^2)", "1/x", "arctan(x)", "√x", "x#3",
            "floor(x)", "if(x>0,x,-x)", "Γ(x)", "∂(x^3,x)", "∫(t^2,t,0,x)", "∑(i,1,5,x^i)", "sinc(x)", "log(2,x)", "x%", "min(x,1)", "arccot(x)", "round(x)", "root(3,x)", "x!", "(20x)!")
        for (degrees in listOf(true, false)) for (text in functions) {
            val node = Parser(text, library).parse()
            val fast = FastCompiler(listOf("x"), degrees, library).compile(node)
            for (x in listOf(-2.75, -1.0, 0.4, 1.0, 3.3)) {
                val exact = try {
                    val evaluator = Evaluator(16, degrees, library)
                    evaluator.dec(evaluator.evaluate(node, mapOf("x" to Num.Approx(BigDecimal(x))))).toDouble()
                } catch (_: MathError) {
                    Double.NaN
                }
                val value = fast.at(doubleArrayOf(x))
                if (exact.isNaN()) assertTrue("$text $x: $value", !value.isFinite() || abs(value) > 1e10)
                else assertEquals("$text $x", exact, value, 1e-7 * maxOf(1.0, abs(exact)))
            }
        }
    }
}
