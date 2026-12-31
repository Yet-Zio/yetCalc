package yetzio.yetcalc.component

private val PLAIN_NUMBER = Regex("-?[0-9.]+([eE]-?[0-9]+)?")
private val ROOT_KEYS = listOf("√(", "∛(", "∜(")

/** What to replace a [result] with, if [input] is typed right after it and works on all of it. Null if it is only added at the end. */
internal fun continueResult(result: String, input: String): String? {
    if (input in ROOT_KEYS) return "$input$result)"

    val first = input.firstOrNull() ?: return null
    val needsBrackets = when {
        PLAIN_NUMBER.matches(result) -> result.startsWith("-") && first in "^²!"
        // 2 times x+1 is not 2x+1
        else -> first in "^²!%*/#" && result.any { !it.isLetterOrDigit() }
    }
    return if (needsBrackets) "($result)$input" else null
}

/** The names of the arguments of a function that is not finished yet, and the one at the cursor. */
data class ArgumentHint(val function: String, val arguments: List<String>, val current: Int)

private val SERIES = listOf("i", "from", "to", "f(i)", "step")

private val ARGUMENTS = mapOf(
    "int" to listOf("f(x)", "x", "from", "to"),
    "der" to listOf("f(x)", "x", "at"),
    "der-" to listOf("f(x)", "x", "at"),
    "der+" to listOf("f(x)", "x", "at"),
    "dern" to listOf("f(x)", "n", "x", "at"),
    "diff" to listOf("f(x)", "x", "at", "step"),
    "difb" to listOf("f(x)", "x", "at", "step"),
    "solve" to listOf("f(x) = 0", "x", "from", "to"),
    "lim" to listOf("f(x)", "x", "at"),
    "sum" to SERIES, "prod" to SERIES, "avg" to SERIES, "vari" to SERIES, "stdi" to SERIES,
    "nPr" to listOf("n", "r"), "nCr" to listOf("n", "r"),
    "Stirl1" to listOf("n", "k"), "Stirl2" to listOf("n", "k"), "Worp" to listOf("n", "k"), "Bern" to listOf("m", "n"),
    "KDelta" to listOf("i", "j"),
    "Beta" to listOf("a", "b"), "GammaP" to listOf("a", "x"), "GammaQ" to listOf("a", "x"),
    "mod" to listOf("a", "b"), "gcd" to listOf("a", "b", "…"), "lcm" to listOf("a", "b", "…"),
    "mean" to listOf("a", "b", "…"), "med" to listOf("a", "b", "…"), "mode" to listOf("a", "b", "…"),
    "min" to listOf("a", "b", "…"), "max" to listOf("a", "b", "…"),
    "var" to listOf("a", "b", "…"), "std" to listOf("a", "b", "…"), "varp" to listOf("a", "b", "…"), "stdp" to listOf("a", "b", "…"),
    "quant" to listOf("part", "a", "b", "…"),
    "round" to listOf("x", "places"), "if" to listOf("condition", "then", "else"),
    "root" to listOf("n", "x"), "log" to listOf("base", "x"), "hypot" to listOf("a", "b"),
    "pNor" to listOf("x", "mean", "deviation"), "cNor" to listOf("x", "mean", "deviation"), "qNor" to listOf("p", "mean", "deviation"),
    "binompdf" to listOf("k", "n", "p"), "binomcdf" to listOf("k", "n", "p"),
    "poissonpdf" to listOf("k", "mean"), "tcdf" to listOf("t", "n"), "chi2cdf" to listOf("x", "n"),
    "pmt" to listOf("rate", "periods", "loan"), "fv" to listOf("rate", "periods", "value"), "pv" to listOf("rate", "periods", "value")
)

private val SYMBOLS = mapOf("∫" to "int", "∂" to "der", "∂-" to "der-", "∂+" to "der+", "∂n" to "dern", "∑" to "sum", "∏" to "prod", "∆" to "diff", "∇" to "difb")
private val FUNCTION_NAME = Regex("([∫∑∏∆∇]|∂[-+n]?|der[-+]|\\p{L}[\\p{L}0-9]*)$")

/** The [more] arguments are for functions that extensions add. */
internal fun argumentHint(expression: String, cursor: Int, more: Map<String, List<String>> = emptyMap()): ArgumentHint? {
    var depth = 0
    var current = 0
    for (i in cursor.coerceIn(0, expression.length) - 1 downTo 0) when (expression[i]) {
        ')' -> depth++
        ',', ';' -> if (depth == 0) current++
        '(' -> if (depth > 0) depth-- else {
            val name = FUNCTION_NAME.find(expression.substring(0, i))?.value ?: return null
            val function = SYMBOLS[name] ?: name
            // A letter in front of the name is a factor
            val arguments = (more + ARGUMENTS).let { all -> function.indices.firstNotNullOfOrNull { all[function.substring(it)] } } ?: return null
            // Closed again further on
            if (current >= arguments.size && arguments.last() != "…") return null
            return ArgumentHint(name, arguments, current.coerceAtMost(arguments.size - 1))
        }
    }
    return null
}
