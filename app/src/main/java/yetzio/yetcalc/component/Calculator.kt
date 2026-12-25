package yetzio.yetcalc.component

import org.mariuszgromada.math.mxparser.Expression
import org.mariuszgromada.math.mxparser.Function
import org.mariuszgromada.math.mxparser.mXparser
import yetzio.yetcalc.enums.AngleMode

private const val MAXREP = 9999999
// Math.round clamps to the Long range, so smaller values must not be rounded
private const val MIN_LONG_SAFE = -9.0e18

internal fun formatResult(value: Double, disableScientificNotation: Boolean): String {
    return if(value.isNaN() || value.isInfinite()){
        // invalid expression or result too big, cannot be converted into BigDecimal
        value.toString()
    }
    else if(value <= MAXREP && value > MIN_LONG_SAFE && value % 1.0 == 0.0){
        Math.round(value).toString()
    }
    else if(disableScientificNotation){
        value.toBigDecimal().stripTrailingZeros().toPlainString()
    }
    else{
        value.toString()
    }
}

class Calculator{
    var angleMode = AngleMode.DEGREE
    var almostInt = true
    var canonInt =  false
    var disableScientificNotation =  false
    var strictPercentages = false
    var precision = "Default precision"
    val m_history = History()

    val ncr = Function("nCr(n, r) = nCk(n, r)")
    val npr = Function("nPr(n, r) = nPk(n, r)")

    fun evaluate(expr: String): CalcResult {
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

        val prepared = if(strictPercentages) expr else applyRelativePercentages(expr)
        val e = Expression(prepared, grad, npr, ncr)
        val value = e.calculate()

        return when {
            value.isInfinite() -> CalcResult.Error.TOO_LARGE
            !value.isNaN() -> CalcResult.Value(formatResult(value, disableScientificNotation))
            !e.checkSyntax() -> CalcResult.Error.INVALID
            dividesByZero(prepared) { Expression(it, grad, npr, ncr).calculate() } -> CalcResult.Error.DIVIDE_BY_ZERO
            else -> CalcResult.Error.UNDEFINED
        }
    }

    fun addToHistory(ex: String, res: String) {
        m_history.addToDb(ex, res)
    }
}