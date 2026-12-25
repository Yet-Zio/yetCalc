package yetzio.yetcalc.component

private val TOKEN = Regex(
    "[0-9]+(?:\\.[0-9]*)?(?:[eE][+-]?[0-9]+)?|\\.[0-9]+(?:[eE][+-]?[0-9]+)?" + // number
        "|[A-Za-z][A-Za-z0-9_]*" + // function, constant or variable
        "|\\[[^\\[\\]]*]" + // constant like [phi]
        "|\\s+|."
)
private val CONSTANTS = setOf("pi", "e")

/**
 * Adds the * that mXparser 4 needs in 4(5), (2)(3), 2pi and 2sin(30). It ranks like any other *,
 * so 6/2(3) is 9.
 */
internal fun addImplicitMultiplication(expr: String): String {
    val out = StringBuilder()
    var previous = ""

    for (token in TOKEN.findAll(expr).map { it.value }) {
        if (token.isNotBlank()) {
            if (needsMultiplication(previous, token)) out.append('*')
            previous = token
        }
        out.append(token)
    }
    return out.toString()
}

private fun needsMultiplication(left: String, right: String): Boolean {
    val startsValue = right == "(" || right.startsWith("[") || right[0] in 'a'..'z' || right[0] in 'A'..'Z'

    return when {
        left.isEmpty() -> false
        left == ")" || left.startsWith("[") -> startsValue || right[0].isDigit() || (right.length > 1 && right[0] == '.')
        // 10%5 stays invalid, it could also be meant as a modulo
        left[0].isDigit() || left == "%" || left == "!" || left in CONSTANTS || (left.length > 1 && left[0] == '.') -> startsValue
        else -> false
    }
}
