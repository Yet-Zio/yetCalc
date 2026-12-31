package yetzio.yetcalc.component

import androidx.annotation.StringRes
import yetzio.yetcalc.R

sealed interface CalcResult {
    /** What the display shows, null for an error. */
    val shown: String? get() = null

    data class Value(val text: String, val fraction: String? = null) : CalcResult {
        override val shown get() = text
    }

    /** An expression with variables that was simplified, or a derivative or integral. */
    data class Formula(val text: String) : CalcResult {
        override val shown get() = text
    }

    /** Every line is one solution, with the value of each variable. If [mayHaveMore] is true, not all may have been found. */
    data class Solutions(val lines: List<List<String>>, val mayHaveMore: Boolean = false) : CalcResult {
        override val shown get() = lines.joinToString(";  ") { it.joinToString(",  ") }
    }

    enum class Error(@StringRes val message: Int) : CalcResult {
        DIVIDE_BY_ZERO(R.string.error_divide_by_zero),
        TOO_LARGE(R.string.error_too_large),
        UNDEFINED(R.string.error_undefined),
        INVALID(R.string.error_invalid_expression),
        TOO_SLOW(R.string.error_too_slow),
        NO_SOLUTION(R.string.error_no_solution),
        ALWAYS_TRUE(R.string.error_always_true)
    }
}

/**
 * True if typing [input] right after a result should start a new calculation. Numbers, constants,
 * functions and opening brackets do, operators continue from the result.
 */
internal fun startsNewCalculation(input: String): Boolean {
    val first = input.trimStart().firstOrNull() ?: return false
    return first.isLetterOrDigit() || first in ".([√∛∜∫∂∑∏∆∇∞|"
}
