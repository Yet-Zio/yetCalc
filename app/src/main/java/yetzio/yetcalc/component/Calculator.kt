package yetzio.yetcalc.component

import android.content.SharedPreferences
import yetzio.yetcalc.engine.Algebra
import yetzio.yetcalc.engine.Answer
import yetzio.yetcalc.engine.Evaluator
import yetzio.yetcalc.engine.Library
import yetzio.yetcalc.engine.MathError
import yetzio.yetcalc.engine.Num
import yetzio.yetcalc.engine.Outcome
import yetzio.yetcalc.engine.Parser
import yetzio.yetcalc.engine.Range
import yetzio.yetcalc.engine.Rational
import yetzio.yetcalc.engine.Solution
import yetzio.yetcalc.engine.Symbolic
import yetzio.yetcalc.enums.AngleMode
import java.math.BigDecimal
import java.math.MathContext

class Calculator{
    var angleMode = AngleMode.DEGREE
    var disableScientificNotation =  false
    var strictPercentages = false
    /** How many digits a result has that has to be rounded. */
    var digits = DEFAULT_DIGITS
    var library = Library()
    val m_history = History()

    fun evaluate(expr: String): CalcResult = try {
        val parts = Parser(expr, library, relativePercent = !strictPercentages).parseList()
        val evaluator = Evaluator(digits, angleMode == AngleMode.DEGREE, library)

        if(!Algebra.isNeeded(parts)) value(evaluator.evaluate(parts[0]))
        else when(val outcome = Algebra(evaluator, library).work(parts)) {
            is Outcome.Number -> value(outcome.value)
            is Outcome.Formula -> CalcResult.Formula(Symbolic.format(outcome.node))
            is Outcome.Solutions -> solutions(outcome.solution)
            is Outcome.Ranges -> CalcResult.Solutions(outcome.ranges.map { listOf(rangeText(outcome.name, it)) })
        }
    } catch(e: MathError) {
        when(e.reason) {
            MathError.Reason.INVALID -> CalcResult.Error.INVALID
            MathError.Reason.UNDEFINED -> CalcResult.Error.UNDEFINED
            MathError.Reason.DIVIDE_BY_ZERO -> CalcResult.Error.DIVIDE_BY_ZERO
            MathError.Reason.TOO_LARGE -> CalcResult.Error.TOO_LARGE
            MathError.Reason.TOO_SLOW -> CalcResult.Error.TOO_SLOW
            MathError.Reason.NO_SOLUTION -> CalcResult.Error.NO_SOLUTION
        }
    }

    private fun value(number: Num): CalcResult.Value {
        val shown = shorten(number)
        val text = formatDecimal(shown, disableScientificNotation)
        if(number !is Num.Exact || Rational.of(shown) != number.value) library.remember(text, number)
        return CalcResult.Value(text, (number as? Num.Exact)?.let { formatFraction(it.value) })
    }

    private fun shorten(number: Num): BigDecimal = when(number) {
        is Num.Exact -> toDisplayDecimal(number.value, disableScientificNotation, digits)
        is Num.Approx -> number.value.round(MathContext(digits))
    }

    private fun solutions(solution: Solution): CalcResult {
        if(solution.alwaysTrue) return CalcResult.Error.ALWAYS_TRUE
        return CalcResult.Solutions(solution.lines.map { line ->
            line.map { (name, answer) -> "$name = ${answerText(answer)}" }
        }, solution.mayHaveMore)
    }

    private fun answerText(answer: Answer): String = when(answer) {
        is Answer.Value -> value(answer.number).text
        is Answer.Formula -> Symbolic.format(answer.node)
        is Answer.Complex -> {
            val real = if(answer.real.isZero) "" else value(answer.real).text
            val imaginary = value(answer.imaginary).text.let { if(it == "1") "" else if(it == "-1") "-" else it }
            real + (if(real.isNotEmpty() && !imaginary.startsWith("-")) "+" else "") + imaginary + "i"
        }
    }

    // -2 < x ≤ 5
    private fun rangeText(name: String, range: Range): String {
        val from = range.from?.let { value(it).text }
        val to = range.to?.let { value(it).text }
        val upTo = if(range.withTo) "≤" else "<"
        return when {
            from == null && to == null -> "-∞ < $name < ∞"
            from == null -> "$name $upTo $to"
            to == null -> "$name ${if(range.withFrom) "≥" else ">"} $from"
            from == to -> "$name = $from"
            else -> "$from ${if(range.withFrom) "≤" else "<"} $name $upTo $to"
        }
    }

    fun addToHistory(ex: String, res: String) {
        m_history.addToDb(ex, res)
    }
}

const val DEFAULT_DIGITS = 16

/** The choices for the precision setting. */
val DIGIT_CHOICES = listOf(10, DEFAULT_DIGITS, 30, 60, 100, 300)

/** Reads the precision setting, also from versions that had other values. */
fun readDigits(text: String?): Int = when(text) {
    "1e-60" -> 60
    "1e-99" -> 100
    "1e-323" -> 300
    else -> text?.toIntOrNull()?.takeIf { it in DIGIT_CHOICES } ?: DEFAULT_DIGITS
}

fun Calculator.loadSettings(preferences: SharedPreferences) {
    disableScientificNotation = preferences.getBoolean(SharedPrefs.DISABLESCINOTATIONKEY, false)
    strictPercentages = preferences.getBoolean(SharedPrefs.STRICTPERCENTKEY, false)
    digits = readDigits(preferences.getString(SharedPrefs.PRECKEY, null))
}
