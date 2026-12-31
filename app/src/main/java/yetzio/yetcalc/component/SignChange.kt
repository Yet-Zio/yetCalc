package yetzio.yetcalc.component

/** The [text] after a sign change and the place of the [cursor] in it. */
data class SignChange(val text: String, val cursor: Int)

// What the root keys add
private val ROOTS = listOf("^(1/2)", "^(1/3)")

/**
 * Changes the sign of the value before the [cursor]: 5 becomes -5, 3+5 becomes 3-5 and 3*5 becomes 3*-5.
 * Doing it again brings the old sign back.
 */
internal fun changeSign(expr: String, cursor: Int): SignChange {
    val end = cursor.coerceIn(0, expr.length)
    var hasRoot = false
    var start = end

    while (start > 0) {
        val c = expr[start - 1]
        start = when {
            c == ')' || c == ']' -> openingBracket(expr, start - 1)
            c.isLetterOrDigit() || c in " ._!%" -> start - 1
            // The sign in 1.5E-7 is a part of the number
            c in "+-" && isExponentSign(expr, start - 1) -> start - 1
            // The sign belongs in front of the whole root
            c == '^' && ROOTS.any { expr.startsWith(it, start - 1) && end >= start - 1 + it.length } -> {
                hasRoot = true
                start - 1
            }
            else -> break
        }
    }

    val sign = expr.getOrNull(start - 1)
    while (start < end && expr[start] == ' ') start++
    val signAt = expr.lastIndexOf(sign ?: ' ', start - 1)

    return when {
        sign != '+' && sign != '-' -> {
            // -9^(1/2) would be the root of -9
            if (hasRoot) SignChange("${expr.substring(0, start)}-(${expr.substring(start, end)})${expr.substring(end)}", end + 3)
            else SignChange(expr.replaceRange(start, start, "-"), end + 1)
        }
        sign == '-' && !isOperator(expr, signAt) -> SignChange(expr.removeRange(signAt, signAt + 1), end - 1)
        else -> SignChange(expr.replaceRange(signAt, signAt + 1, if (sign == '+') "-" else "+"), end)
    }
}

// False for a sign that has nothing in front of it, like in -5 and 3*-5
private fun isOperator(expr: String, index: Int): Boolean {
    val last = expr.substring(0, index).trimEnd().lastOrNull() ?: return false
    return last !in "+-*/^#(,["
}

private fun isExponentSign(expr: String, index: Int) = EXPONENT_START.containsMatchIn(expr.substring(0, index))

private fun openingBracket(expr: String, close: Int): Int {
    var depth = 0
    for (i in close downTo 0) {
        if (expr[i] in ")]") depth++
        if (expr[i] in "([" && --depth == 0) return i
    }
    return 0
}

private val EXPONENT_START = Regex("(^|[^A-Za-z0-9_.])[0-9.]+[eE]$")
