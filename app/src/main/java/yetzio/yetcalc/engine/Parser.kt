package yetzio.yetcalc.engine

import java.math.BigDecimal
import java.math.BigInteger

/** The names an expression can use besides the variables, all other letters are variables. */
interface Names {
    fun isFunction(name: String): Boolean
    fun isConstant(name: String): Boolean
}

private const val MAX_DEPTH = 150

/** Other ways to write an operator. */
private val OPERATOR_SIGNS = mapOf('×' to '*', '·' to '*', '⋅' to '*', '÷' to '/', '∕' to '/', '−' to '-', '–' to '-', '¬' to '~', '∧' to '&')

/** Functions that can be written as a symbol. */
internal val FUNCTION_SYMBOLS = mapOf(
    '∫' to "int", '∂' to "der", 'Σ' to "sum", '∑' to "sum", 'Π' to "prod", '∏' to "prod", '√' to "sqrt", '∛' to "cbrt", '∜' to "root4",
    'Γ' to "Gamma", 'ψ' to "diGamma", '∆' to "diff", 'Δ' to "diff", '∇' to "difb"
)

private val CONSTANT_SYMBOLS = mapOf('π' to "pi", 'φ' to "[phi]", 'ϕ' to "[phi]", 'γ' to "[gam]", 'ρ' to "[PN]", '∞' to "inf", 'ħ' to "[h-]")

private const val SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹"

/**
 * Reads an expression. Multiplication signs can be left out, as in 2pi, xy or 4(5), and brackets at the end can stay open.
 *
 * With [relativePercent], 200-10% is 180. The order is: brackets, ! and %, powers from right to left, signs, * and /, + and -,
 * comparisons, and at last & and |.
 */
class Parser(text: String, private val names: Names, private val relativePercent: Boolean = true) {
    private val s = text
    private var i = 0
    private var depth = 0
    private var bars = 0

    /** Everything between the commas on the outside, for equations like x+y=3, x-y=1. */
    fun parseList(): List<Node> {
        val parts = arrayListOf(logic())
        while (accept(',') || accept(';')) parts += logic()
        if (peek() != null) invalid()
        return parts
    }

    fun parse(): Node = parseList().singleOrNull() ?: invalid()

    private fun peek(): Char? {
        while (i < s.length && (s[i] == ' ' || s[i] == '\u00A0' || s[i] == '\n')) i++
        val c = s.getOrNull(i) ?: return null
        return OPERATOR_SIGNS[c] ?: c
    }

    private fun accept(c: Char): Boolean {
        if (peek() != c) return false
        i++
        return true
    }

    private fun next(offset: Int = 1): Char? = s.getOrNull(i + offset)?.let { OPERATOR_SIGNS[it] ?: it }

    private fun logic(): Node {
        var node = comparison()
        while (true) {
            val op = when (peek()) {
                '&' -> Op.AND
                '∨' -> Op.OR
                '|' -> if (bars == 0) Op.OR else break
                else -> break
            }
            i++
            if (peek() == op.symbol[0]) i++
            node = Node.Binary(op, node, comparison())
        }
        return node
    }

    private fun comparison(): Node {
        var node = sum()
        while (true) {
            val c = peek()
            val op = when {
                c == '=' -> { if (next() == '=') i++; Op.EQUAL }
                c == '≠' -> Op.NOT_EQUAL
                c == '≤' -> Op.AT_MOST
                c == '≥' -> Op.AT_LEAST
                c == '<' && next() == '>' -> { i++; Op.NOT_EQUAL }
                c == '<' && next() == '=' -> { i++; Op.AT_MOST }
                c == '>' && next() == '=' -> { i++; Op.AT_LEAST }
                c == '<' -> Op.LESS
                c == '>' -> Op.GREATER
                else -> return node
            }
            i++
            node = Node.Binary(op, node, sum())
        }
    }

    private fun sum(): Node {
        var node = product()
        while (true) {
            val op = when (peek()) {
                '+' -> Op.ADD
                '-' -> Op.SUBTRACT
                else -> return node
            }
            i++
            val right = product()
            val percent = if (relativePercent && s[i - 1] == '%') right as? Node.Percent else null
            node = if (percent == null) Node.Binary(op, node, right) else {
                val hundred = Node.number(100)
                Node.Binary(Op.DIVIDE, Node.Binary(Op.MULTIPLY, node, Node.Binary(op, hundred, percent.of)), hundred)
            }
        }
    }

    private fun product(): Node {
        var node = signed()
        while (true) {
            val op = when (val c = peek()) {
                '*' -> Op.MULTIPLY
                '/' -> Op.DIVIDE
                '#' -> Op.MODULO
                else -> {
                    if (c == null || !startsFactor(c)) return node
                    // Two numbers next to each other are a typing mistake
                    if ((c.isDigit() || c == '.') && s[i - 1] !in ")]|") invalid()
                    node = Node.Binary(Op.MULTIPLY, node, power())
                    continue
                }
            }
            i++
            node = Node.Binary(op, node, signed())
        }
    }

    private fun startsFactor(c: Char) =
        c.isLetterOrDigit() || c in ".([" || c in FUNCTION_SYMBOLS || c in CONSTANT_SYMBOLS || c.isHighSurrogate() || (c == '|' && opensBars())

    // 2|x| is a product, 1|0 means or
    private fun opensBars() = bars == 0 && next() != '|' && s.indexOf('|', i + 1) > 0

    private fun signed(): Node = when {
        accept('-') -> nested { Node.Negate(signed()) }
        accept('+') -> nested { signed() }
        accept('~') -> nested { Node.Not(signed()) }
        else -> power()
    }

    private inline fun nested(read: () -> Node): Node {
        if (++depth > MAX_DEPTH) invalid()
        return read().also { depth-- }
    }

    private fun power(): Node {
        val base = postfix()
        if (peek() != '^') return base
        i++
        return Node.Binary(Op.POWER, base, nested { signed() })
    }

    private fun postfix(): Node {
        var node = atom()
        while (true) {
            val c = peek() ?: return node
            node = when {
                c == '!' -> { i++; Node.Factorial(node) }
                c == '%' -> { i++; Node.Percent(node) }
                c == '^' && next() == '^' -> { i += 2; Node.Binary(Op.TOWER, node, nested { if (accept('-')) Node.Negate(atom()) else atom() }) }
                c in SUPERSCRIPTS -> {
                    var n = 0L
                    while (i < s.length && s[i] in SUPERSCRIPTS && n < 100000) n = n * 10 + SUPERSCRIPTS.indexOf(s[i++])
                    Node.Binary(Op.POWER, node, Node.number(n))
                }
                else -> return node
            }
        }
    }

    private fun atom(): Node {
        val c = peek() ?: invalid()
        return when {
            c == '(' -> { i++; nested { logic() }.also { closeBracket(')') } }
            c == '|' -> {
                i++
                bars++
                val inner = nested { logic() }
                bars--
                closeBracket('|')
                Node.Call("abs", listOf(inner))
            }
            c == '[' -> bracketConstant()
            c.isDigit() || c == '.' -> number()
            s.startsWith("𝝿", i) -> { i += 2; Node.Constant("pi") }
            c in CONSTANT_SYMBOLS -> { i++; Node.Constant(CONSTANT_SYMBOLS.getValue(c)) }
            c in FUNCTION_SYMBOLS -> symbolFunction(FUNCTION_SYMBOLS.getValue(c))
            c.isLetter() -> word()
            else -> invalid()
        }
    }

    private fun closeBracket(bracket: Char) {
        if (!accept(bracket) && peek() != null) invalid()
    }

    private fun number(): Node {
        val match = NUMBER.matchAt(s, i) ?: invalid()
        val text = match.value
        i = match.range.last + 1
        val exponent = match.groupValues[1]
        if (exponent.isNotEmpty() && Math.abs(exponent.toIntOrNull() ?: tooLarge()) > MAX_EXPONENT) tooLarge()
        return Node.Number(Rational.of(BigDecimal(text)), text)
    }

    private fun bracketConstant(): Node {
        val end = s.indexOf(']', i)
        if (end < 0) invalid()
        val name = s.substring(i, end + 1)
        if (!names.isConstant(name)) invalid()
        i = end + 1
        return Node.Constant(name)
    }

    // √9 and √(9), or ∂+(...) with a direction
    private fun symbolFunction(name: String): Node {
        i++
        if (name == "der") when (val kind = next(0)) {
            '+', '-', 'n' -> return call(name + kind, 1)
            else -> Unit
        }
        if (peek() == '(') return call(name, 0)
        if (name !in listOf("sqrt", "cbrt", "root4")) invalid()
        return finish(name, listOf(nested { atom() }))
    }

    private fun word(): Node {
        // Numbers in other systems, like h.FF
        BASED.matchAt(s, i)?.let { match ->
            val radix = mapOf('b' to 2, 'o' to 8, 'h' to 16).getValue(s[i])
            val value = match.groupValues[1].toBigIntegerOrNull(radix)
            if (value != null) {
                i = match.range.last + 1
                return Node.Number(Rational.of(value, BigInteger.ONE))
            }
        }

        val word = WORD.matchAt(s, i)!!.value
        // The longest name wins, so asin(x) is not a * sin(x)
        for (length in word.length downTo 1) {
            val name = word.substring(0, length)
            val after = s.getOrNull(i + length)
            if (after == '(' && names.isFunction(name)) return call(name)
            if ((after == '-' || after == '+') && name == "der" && s.getOrNull(i + length + 1) == '(') return call(name + after)
            if (names.isConstant(name) && (length > 1 || !word.getOrElse(length) { ' ' }.isDigit())) {
                i += length
                return Node.Constant(name)
            }
        }
        val variable = VARIABLE.matchAt(s, i)!!.value
        i += variable.length
        return Node.Name(variable)
    }

    private fun call(name: String, skip: Int = name.length): Node {
        i += skip
        if (!accept('(')) invalid()
        val args = arrayListOf<Node>()
        val outerBars = bars
        bars = 0
        if (peek() != ')') {
            do args += nested { logic() } while (accept(',') || accept(';'))
        }
        bars = outerBars
        closeBracket(')')
        return finish(name, args)
    }

    private fun finish(name: String, args: List<Node>) = when (name) {
        "cbrt" -> Node.Call("root", listOf(Node.number(3)) + args)
        "root4" -> Node.Call("root", listOf(Node.number(4)) + args)
        else -> Node.Call(name, args)
    }

    private companion object {
        const val MAX_EXPONENT = 1_000_000
        val NUMBER = Regex("(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(?:[eE]([+-]?[0-9]+))?")
        val BASED = Regex("[boh]\\.([0-9A-Fa-f]+)")
        val WORD = Regex("\\p{L}[\\p{L}0-9_]*")
        val VARIABLE = Regex("\\p{L}(?:_[A-Za-z0-9]+|[0-9]+)?")
    }
}
