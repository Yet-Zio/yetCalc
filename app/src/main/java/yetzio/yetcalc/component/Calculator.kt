package yetzio.yetcalc.component

import android.content.SharedPreferences
import org.mariuszgromada.math.mxparser.Expression
import org.mariuszgromada.math.mxparser.Function
import org.mariuszgromada.math.mxparser.mXparser
import yetzio.yetcalc.enums.AngleMode

class Calculator{
    var angleMode = AngleMode.DEGREE
    var almostInt = true
    var canonInt =  false
    var disableScientificNotation =  false
    var strictPercentages = false
    var precision = "Default precision"
    var displayDecimalPlaces = 6
    val m_history = History()
    private val exactCalculator = ExactCalculator()

    val ncr = Function("nCr(n, r) = nCk(n, r)")
    val npr = Function("nPr(n, r) = nPk(n, r)")

    fun evaluate(expr: String): CalcResult {
        val complete = addImplicitMultiplication(expr)
        val prepared = if(strictPercentages) complete else applyRelativePercentages(complete)
        return exactCalculator.evaluate(prepared)?.let { exactResult(it) } ?: approximateResult(prepared)
    }

    // null if the number is too big for the functions of mXparser
    private fun exactResult(value: Rational): CalcResult? {
        if(value.round(ROUNDED_DIGITS).toDouble().isInfinite()) return null

        val shown = toDisplayDecimal(value, disableScientificNotation)
        val displayValue = roundDecimal(shown, displayDecimalPlaces)
        val preciseText = formatDecimal(shown, disableScientificNotation)
        val text = formatDecimal(displayValue, disableScientificNotation)
        if(shown.precision() == ROUNDED_DIGITS && Rational.of(shown).let { it.num != value.num || it.den != value.den }){
            exactCalculator.remember(preciseText, value)
        }
        return CalcResult.Value(text, formatFraction(value))
    }

    private fun approximateResult(prepared: String): CalcResult {
        mXparser.setUlpRounding(false)

        when (precision) {
            "Default precision" -> mXparser.setDefaultEpsilon()
            "1e-60" -> mXparser.setEpsilon(1e-60)
            "1e-99" -> mXparser.setEpsilon(1e-99)
            "1e-323" -> mXparser.setEpsilon(1e-323)
        }

        if(almostInt)
            mXparser.setAlmostIntRounding(true)
        else
            mXparser.setAlmostIntRounding(false)

        if(canonInt)
            mXparser.setCanonicalRounding(true)
        else
            mXparser.setCanonicalRounding(false)

        if (angleMode == AngleMode.DEGREE) {
            mXparser.setDegreesMode()
        } else if (angleMode == AngleMode.RADIAN) {
            mXparser.setRadiansMode()
        }

        val grad = if (mXparser.checkIfDegreesMode())
            Function("grad(x) = x * (200/180)")
        else
            Function("grad(x) = x * (200/pi)")

        val e = Expression(prepared, grad, npr, ncr)
        val value = e.calculate()

        return when {
            value.isInfinite() -> CalcResult.Error.TOO_LARGE
            !value.isNaN() -> CalcResult.Value(formatResult(value, disableScientificNotation, displayDecimalPlaces))
            !e.checkSyntax() -> CalcResult.Error.INVALID
            dividesByZero(prepared) { Expression(it, grad, npr, ncr).calculate() } -> CalcResult.Error.DIVIDE_BY_ZERO
            else -> CalcResult.Error.UNDEFINED
        }
    }

    fun addToHistory(ex: String, res: String) {
        m_history.addToDb(ex, res)
    }
}

fun Calculator.loadSettings(preferences: SharedPreferences) {
    almostInt = preferences.getBoolean(SharedPrefs.ALMINTKEY, true)
    canonInt = preferences.getBoolean(SharedPrefs.CANINTKEY, false)
    disableScientificNotation = preferences.getBoolean(SharedPrefs.DISABLESCINOTATIONKEY, false)
    strictPercentages = preferences.getBoolean(SharedPrefs.STRICTPERCENTKEY, false)
    precision = preferences.getString(SharedPrefs.PRECKEY, null) ?: "Default precision"
    displayDecimalPlaces = preferences.getInt(SharedPrefs.DISPLAY_PRECISION_KEY, 6).coerceIn(3, 15)
}
