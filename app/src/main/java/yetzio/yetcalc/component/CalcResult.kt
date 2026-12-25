package yetzio.yetcalc.component

import androidx.annotation.StringRes
import yetzio.yetcalc.R

sealed interface CalcResult {
    data class Value(val text: String, val fraction: String? = null) : CalcResult

    enum class Error(@StringRes val message: Int) : CalcResult {
        DIVIDE_BY_ZERO(R.string.error_divide_by_zero),
        TOO_LARGE(R.string.error_too_large),
        UNDEFINED(R.string.error_undefined),
        INVALID(R.string.error_invalid_expression)
    }
}

/**
 * True if typing [input] right after a result should start a new calculation. Numbers, constants,
 * functions and opening brackets do, operators continue from the result.
 */
internal fun startsNewCalculation(input: String): Boolean {
    val first = input.trimStart().firstOrNull() ?: return false
    return first.isLetterOrDigit() || first in ".(["
}

/** True if a division or modulo in [expr] has a divisor that [evaluate] finds to be zero. */
internal fun dividesByZero(expr: String, evaluate: (String) -> Double): Boolean {
    return expr.indices.any { i ->
        expr[i] in "/#" && divisorAt(expr, i + 1)?.let { evaluate(it) == 0.0 } == true
    }
}

// The number, constant, function call or bracket group that starts at [from]
private fun divisorAt(expr: String, from: Int): String? {
    var start = from
    while (start < expr.length && expr[start] in " +-") start++

    var end = start
    while (end < expr.length && (expr[end].isLetterOrDigit() || expr[end] in "._")) end++

    if (end < expr.length && expr[end] == '(') {
        var depth = 0
        while (end < expr.length) {
            if (expr[end] == '(') depth++
            if (expr[end] == ')') depth--
            end++
            if (depth == 0) break
        }
        if (depth != 0) return null
    }
    return expr.substring(start, end).ifEmpty { null }
}
