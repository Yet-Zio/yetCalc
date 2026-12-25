package yetzio.yetcalc.component

/**
 * Rewrites percentages that follow + or - to be relative to everything before them, like
 * most calculators do: 200-10% becomes (200)*(100-(10))/100. All other percentages keep their
 * plain meaning, so 200*10% and 200-10%*5 are not changed.
 */
internal fun applyRelativePercentages(expr: String): String {
    if ('%' !in expr) return expr

    val terms = mutableListOf<Pair<Char?, String>>() // operator in front of a term, and the term
    val out = StringBuilder()
    val term = StringBuilder()
    var operator: Char? = null
    var i = 0

    fun endTerm() {
        terms.add(Pair(operator, term.toString()))
        term.clear()
    }

    while (i < expr.length) {
        val c = expr[i]
        when {
            c == '(' || c == '[' -> {
                val end = closingBracket(expr, i)
                val inner = expr.substring(i + 1, end)
                term.append(c).append(if (c == '(') applyRelativePercentages(inner) else inner)
                if (end < expr.length) term.append(expr[end])
                i = end
            }
            c == ',' -> {
                endTerm()
                out.append(joinTerms(terms)).append(c)
                terms.clear()
                operator = null
            }
            (c == '+' || c == '-') && isBinary(term) -> {
                endTerm()
                operator = c
            }
            else -> term.append(c)
        }
        i++
    }
    endTerm()
    return out.append(joinTerms(terms)).toString()
}

private fun joinTerms(terms: List<Pair<Char?, String>>): String {
    var result = ""
    for ((operator, term) in terms) {
        val percent = if (operator == null) null else singlePercentage(term)
        result = when {
            operator == null -> term
            percent != null -> "($result)*(100$operator($percent))/100"
            else -> "$result$operator$term"
        }
    }
    return result
}

// "10" for "10%", null if the term is anything more than one value with a percent sign
private fun singlePercentage(term: String): String? {
    val value = term.trim()
    if (!value.endsWith('%')) return null

    val operand = value.dropLast(1)
    var depth = 0
    for (c in operand) {
        when (c) {
            '(', '[' -> depth++
            ')', ']' -> depth--
            '*', '/', '#', '%' -> if (depth == 0) return null
        }
    }
    return operand.ifBlank { null }
}

// A sign belongs to the number after it at the start, after another operator and in 1.5E-7
private fun isBinary(before: CharSequence): Boolean {
    val text = before.trimEnd()
    if (text.isEmpty() || text.last() in "+-*/^#") return false
    return !SCIENTIFIC_START.containsMatchIn(before)
}

private val SCIENTIFIC_START = Regex("(^|[^A-Za-z0-9_.])[0-9.]+[eE]$")

private fun closingBracket(expr: String, open: Int): Int {
    var depth = 0
    for (i in open until expr.length) {
        if (expr[i] in "([") depth++
        if (expr[i] in ")]" && --depth == 0) return i
    }
    return expr.length
}
