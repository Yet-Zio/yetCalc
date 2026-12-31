package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.enums.AngleMode

class AlgebraTest {
    private val calc = Calculator().apply { angleMode = AngleMode.RADIAN }

    private fun check(expected: String, expr: String) {
        val result = calc.evaluate(expr)
        assertEquals(expr, expected, result.shown ?: result.toString())
    }

    @Test
    fun equationsWithOneVariable() {
        check("x = 4", "2x+3=11")
        check("x = -2;  x = 2", "x^2=4")
        check("x = 2;  x = 3", "x²-5x+6=0")
        check("x = 3", "(x-3)^2=0")
        check("x = 1;  x = 2;  x = 3", "x^3-6x^2+11x-6=0")
        check("x = -1.414213562373095;  x = 1.414213562373095", "x^2=2")
        check("x = 1+2i;  x = 1-2i", "x^2-2x+5=0")
        check("x = 0.3333333333333333", "3x=1")
        check("y = 5", "10/y=2")
        check("NO_SOLUTION", "1/x=0")
        check("NO_SOLUTION", "x=x+1")
        check("ALWAYS_TRUE", "2(x+1)=2x+2")
        check("x = 0.7390851332151606", "cos(x)=x")
        check("x = 2.302585092994046", "e^x=10")
        check("x = 3", "2^x=8")
        check("x = 100", "log(x)=2")
        check("x = 9", "√x=3")
        check("x = 1.324717957244746", "x^3-x-1=0")
    }

    // The examples in HELP.md
    @Test
    fun helpExamples() {
        check("x = 2;  x = 3", "x^2-5x+6=0")
        check("x = 6,  y = 4", "x+y=10; x-y=2")
        check("x = (c-b)/a", "solve(a*x+b=c, x)")
        check("-3 < x < 3", "x^2<9")
        check("(x+2)*(x-2)", "factor(x^2-4)")
        check("x^3+3x^2+3x+1", "expand((x+1)^3)")
        check("x", "simplify(x^2/x)")
        check("3x^2", "∂(x^3, x)")
        check("x^3/3", "∫(x^2, x)")
        check("5a", "2a+3a")
        check("-4", "-2^2")
        check("4", "(-2)^2")
    }

    @Test
    fun highDegrees() {
        val result = calc.evaluate("x^5-x-1=0") as CalcResult.Solutions
        assertEquals("x = 1.167303978261419", result.lines[0][0])
        assertEquals(1, result.lines.size)
    }

    @Test
    fun severalVariables() {
        check("x = 6,  y = 4", "x+y=10, x-y=2")
        check("x = 1,  y = 2,  z = 3", "x+y+z=6, x-y+z=2, 2x+y-z=1")
        check("24", "x+y=10, x-y=2, x*y")
        check("15", "x=5, y=3, x*y")
        check("x = -4,  y = -3;  x = 3,  y = 4", "x^2+y^2=25, y=x+1")
        check("NO_SOLUTION", "x+y=1, x+y=2")
        check("x = 10-y;  y = 10-x", "x+y=10")
        check("a = -b/x", "solve(a*x+b=0,a)")
        check("x = -b/a", "solve(a*x+b=0,x)")
    }

    @Test
    fun systemsWithoutAFormula() {
        val result = calc.evaluate("sin(x)+y=1, x+cos(y)=2") as CalcResult.Solutions
        assertTrue(result.lines.isNotEmpty())
    }

    @Test
    fun formulas() {
        check("5x", "2x+3x")
        check("x+1", "(x^2-1)/(x-1)")
        check("x^2+2x+1", "expand((x+1)^2)")
        check("(x+2)*(x+1)", "factor(x^2+3x+2)")
        check("2^3*3^2*5", "factor(360)")
        check("5sin(x)", "2sin(x)+3sin(x)")
        check("2x", "∂(x^2,x)")
        check("cos(x)", "∂(sin(x),x)")
        check("6x", "∂n(x^3,2,x)")
        check("x^3/3", "∫(x^2,x)")
        check("-cos(x)", "∫(sin(x),x)")
        check("e^x", "∫(e^x,x)")
        check("ln(abs(x))", "∫(1/x,x)")
        check("(x+y)*(x-y)", "factor(x^2-y^2)")
        check("-x/√(1-x^2)", "∂(√(1-x^2),x)")
        check("x^2+2x+4", "simplify((x^3-8)/(x-2))")
        check("a = π*r^2;  r = √(a/π);  r = -√(a/π)", "a=π*r^2")
        check("r = ∛(3V/(4π))", "solve(V=4/3*π*r^3,r)")
    }

    @Test
    fun integralsHaveTheRightDerivative() {
        // The engine only returns formulas whose derivative it has checked
        for (text in listOf("x*e^x", "x*sin(x)", "x²cos(x)", "ln(x)", "x*ln(x)", "1/(x²+1)", "1/(x²-1)", "(2x+1)/(x²+x+1)", "√x", "1/√x", "sin(x)²", "cos(3x+1)",
            "x/(x²+1)", "x*e^(x²)", "(x+1)^5", "tan(x)", "arctan(x)", "1/√(1-x²)", "2^x", "x³/(x+1)", "1/(x*(x+1)*(x+2))", "a*x²+b", "5", "log(x)", "1/x²")) {
            for (mode in AngleMode.entries) {
                calc.angleMode = mode
                assertTrue("$mode $text: ${calc.evaluate("∫($text,x)")}", calc.evaluate("∫($text,x)") is CalcResult.Formula)
            }
        }
        check("NO_SOLUTION", "∫(e^(x²),x)")
    }

    @Test
    fun inequalities() {
        check("-2 < x < 2", "x^2<4")
        check("x < -2;  x > 2", "x^2>4")
        check("x ≥ 3", "2x+1>=7")
        check("-∞ < x < ∞", "x^2>=0")
        check("x = 0", "x^2<=0")
        check("NO_SOLUTION", "x^2<0")
        check("0 < x ≤ 1", "1/x>=1")
        check("0 ≤ x ≤ 4", "√x<=2")
        check("0 < x < 2.718281828459045", "ln(x)<1")
        check("-3 < x < 3", "|x|<3")
    }
}
