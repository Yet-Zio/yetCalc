package yetzio.yetcalc.engine

/** Derivatives and simpler forms of expressions. */
class Symbolic(private val degrees: Boolean) {
    /** There is no rule for a part of the expression. */
    class Unknown : Exception(null, null, false, false)

    private fun num(n: Long) = Node.number(n)
    private fun fraction(a: Long, b: Long) = Node.Number(Rational.of(a, b))
    private operator fun Node.plus(o: Node) = tidy(Node.Binary(Op.ADD, this, o))
    private operator fun Node.minus(o: Node) = tidy(Node.Binary(Op.SUBTRACT, this, o))
    private operator fun Node.times(o: Node) = tidy(Node.Binary(Op.MULTIPLY, this, o))
    private operator fun Node.div(o: Node) = tidy(Node.Binary(Op.DIVIDE, this, o))
    private operator fun Node.unaryMinus() = tidy(Node.Negate(this))
    private infix fun Node.pow(o: Node) = tidy(Node.Binary(Op.POWER, this, o))
    private fun f(name: String, vararg args: Node) = Node.Call(name, args.toList())

    /** The derivative by the variable [x]. */
    fun derivative(node: Node, x: String): Node {
        if (x !in node.variables()) return Node.ZERO
        return when (node) {
            is Node.Name -> Node.ONE
            is Node.Number, is Node.Constant -> Node.ZERO
            is Node.Negate -> -derivative(node.of, x)
            is Node.Percent -> derivative(node.of, x) / num(100)
            is Node.Binary -> binary(node, x)
            is Node.Call -> function(node, x)
            is Node.Factorial, is Node.Not -> throw Unknown()
        }
    }

    private fun binary(node: Node.Binary, x: String): Node {
        val (a, b) = Pair(node.left, node.right)
        return when (node.op) {
            Op.ADD -> derivative(a, x) + derivative(b, x)
            Op.SUBTRACT -> derivative(a, x) - derivative(b, x)
            Op.MULTIPLY -> derivative(a, x) * b + a * derivative(b, x)
            Op.DIVIDE -> if (x !in b.variables()) derivative(a, x) / b else (derivative(a, x) * b - a * derivative(b, x)) / (b pow num(2))
            Op.POWER -> when {
                x !in b.variables() -> b * (a pow (b - Node.ONE)) * derivative(a, x)
                x !in a.variables() -> node * (if (a == Node.Constant("e")) Node.ONE else f("ln", a)) * derivative(b, x)
                else -> node * (derivative(b, x) * f("ln", a) + b * derivative(a, x) / a)
            }
            else -> throw Unknown()
        }
    }

    private fun function(node: Node.Call, x: String): Node {
        val u = node.args.lastOrNull() ?: throw Unknown()
        // In degrees, one step of x is only pi/180 of an angle
        fun angle(d: Node) = if (degrees) d * Node.Constant("pi") / num(180) else d
        fun fromAngle(d: Node) = if (degrees) d * num(180) / Node.Constant("pi") else d
        val one = Node.ONE
        val two = num(2)

        if (node.args.size == 2 && node.args[0].variables().isEmpty()) {
            val n = node.args[0]
            return derivative(u, x) * when (node.function) {
                "root" -> node / (n * u)
                "log" -> one / (u * f("ln", n))
                else -> throw Unknown()
            }
        }
        if (node.args.size != 1) throw Unknown()

        val outer = when (node.function) {
            "sin" -> angle(f("cos", u))
            "cos" -> angle(-f("sin", u))
            "tan" -> angle(one / (f("cos", u) pow two))
            "cot" -> angle(-(one / (f("sin", u) pow two)))
            "sec" -> angle(f("sec", u) * f("tan", u))
            "csc" -> angle(-(f("csc", u) * f("cot", u)))
            "arcsin", "asin" -> fromAngle(one / f("sqrt", one - (u pow two)))
            "arccos", "acos" -> fromAngle(-(one / f("sqrt", one - (u pow two))))
            "arctan", "atan" -> fromAngle(one / (one + (u pow two)))
            "arccot", "acot" -> fromAngle(-(one / (one + (u pow two))))
            "sinh" -> f("cosh", u)
            "cosh" -> f("sinh", u)
            "tanh" -> one / (f("cosh", u) pow two)
            "coth" -> -(one / (f("sinh", u) pow two))
            "sech" -> -(f("sech", u) * f("tanh", u))
            "csch" -> -(f("csch", u) * f("coth", u))
            "arcsinh", "asinh" -> one / f("sqrt", (u pow two) + one)
            "arccosh", "acosh" -> one / f("sqrt", (u pow two) - one)
            "arctanh", "atanh", "arccoth", "acoth" -> one / (one - (u pow two))
            "exp" -> node
            "ln" -> one / u
            "log2" -> one / (u * f("ln", two))
            "log10", "lg", "log" -> one / (u * f("ln", num(10)))
            "sqrt" -> one / (two * node)
            "abs" -> u / f("abs", u)
            "erf" -> two * (Node.Constant("e") pow -(u pow two)) / f("sqrt", Node.Constant("pi"))
            "erfc" -> num(-2) * (Node.Constant("e") pow -(u pow two)) / f("sqrt", Node.Constant("pi"))
            "Gamma" -> node * f("diGamma", u)
            "logGamma" -> f("diGamma", u)
            "Ei" -> (Node.Constant("e") pow u) / u
            "li" -> one / f("ln", u)
            "LambW0", "LambW1" -> node / (u * (one + node))
            "rad" -> Node.Constant("pi") / num(180)
            else -> throw Unknown()
        }
        return outer * derivative(u, x)
    }

    /** The same expression in a shorter form, if there is one. */
    fun simplify(node: Node): Node {
        val short = shorten(node)
        val expanded = try { expand(short) } catch (_: MathError) { short }
        fun divides(part: Node): Boolean { var found = false; part.forEach { if (it is Node.Binary && it.op == Op.DIVIDE) found = true }; return found }
        return if (expanded.size < short.size || divides(short) && !divides(expanded)) expanded else short
    }

    private fun shorten(node: Node): Node = node.transform { if (it is Node.Call && it.function in BOUND_VARIABLE) it else tidy(it) }

    /** Multiplies all brackets and collects the same terms. Everything that is not a polynomial counts as a variable of its own. */
    fun expand(node: Node): Node {
        val parts = LinkedHashMap<Node, String>()
        val (top, bottom) = Polynomial.fraction(node) { part ->
            val inner = if (part is Node.Call && part.function !in BOUND_VARIABLE) Node.Call(part.function, part.args.map(::simplify))
            else if (part is Node.Binary) Node.Binary(part.op, simplify(part.left), simplify(part.right)) else part
            // Private characters come after all letters
            parts.getOrPut(inner) { "\uE000${('a' + parts.size % 26)}${parts.size}" }
        } ?: return node
        var result = reduced(top, bottom)
        for ((part, name) in parts) result = result.replace(name, part)
        return result
    }

    // x^2-1 over x-1 is x+1
    private fun reduced(top: Polynomial, bottom: Polynomial): Node {
        bottom.constantOrNull()?.let { return top.times(Rational.ONE / it).toNode() }
        val name = (top.variables + bottom.variables).singleOrNull()
        val a = name?.let { top.numbers(it) }
        val b = name?.let { bottom.numbers(it) }
        if (a == null || b == null) return tidy(Node.Binary(Op.DIVIDE, top.toNode(), bottom.toNode()))

        val common = Univariate.gcd(a, b)
        val scale = Univariate.divide(b, common).first.let { it.last() }
        val over = Polynomial.of(name, Univariate.divide(a, common).first).times(Rational.ONE / scale)
        val under = Polynomial.of(name, Univariate.divide(b, common).first).times(Rational.ONE / scale)
        return under.constantOrNull()?.let { over.times(Rational.ONE / it).toNode() } ?: tidy(Node.Binary(Op.DIVIDE, over.toNode(), under.toNode()))
    }

    private fun tidy(node: Node): Node = when (node) {
        is Node.Negate -> when (val a = node.of) {
            is Node.Number -> Node.Number(-a.value)
            is Node.Negate -> a.of
            else -> node
        }
        is Node.Binary -> tidyBinary(node)
        is Node.Call -> (node.args.singleOrNull() as? Node.Number)?.let { number ->
            when (node.function) {
                "sqrt" -> number.value.takeIf { it.sign >= 0 }?.rootOrNull()?.let { Node.Number(it) }
                "abs" -> Node.Number(number.value.abs())
                "ln" -> if (number.value.isOne) Node.ZERO else null
                else -> null
            }
        } ?: node
        else -> node
    }

    private fun tidyBinary(node: Node.Binary): Node {
        val a = node.left
        val b = node.right
        val x = (a as? Node.Number)?.value
        val y = (b as? Node.Number)?.value

        if (x != null && y != null) when (node.op) {
            Op.ADD -> return Node.Number(x + y)
            Op.SUBTRACT -> return Node.Number(x - y)
            Op.MULTIPLY -> return Node.Number(x * y)
            Op.DIVIDE -> if (!y.isZero) return Node.Number(x / y)
            Op.POWER -> y.toIntOrNull()?.takeIf { Math.abs(it) < 100 && !(x.isZero && it <= 0) }?.let { return Node.Number(x.pow(it)) }
            else -> Unit
        }
        return when (node.op) {
            Op.ADD -> when {
                x?.isZero == true -> b
                y?.isZero == true -> a
                b is Node.Negate -> a - b.of
                y != null && y.sign < 0 -> Node.Binary(Op.SUBTRACT, a, Node.Number(-y))
                a == b -> num(2) * a
                else -> node
            }
            Op.SUBTRACT -> when {
                x?.isZero == true -> -b
                y?.isZero == true -> a
                b is Node.Negate -> a + b.of
                a == b -> Node.ZERO
                else -> node
            }
            Op.MULTIPLY -> when {
                x?.isZero == true || y?.isZero == true -> Node.ZERO
                x?.isOne == true -> b
                y?.isOne == true -> a
                x == Rational.of(-1) -> -b
                y == Rational.of(-1) -> -a
                x != null && x.sign < 0 -> -(Node.Number(-x) * b)
                a is Node.Negate -> -(a.of * b)
                b is Node.Negate -> -(a * b.of)
                a is Node.Binary && a.op == Op.DIVIDE -> (a.left * b) / a.right
                b is Node.Binary && b.op == Op.DIVIDE -> (a * b.left) / b.right
                y != null -> b * a
                x != null && b is Node.Binary && b.op == Op.MULTIPLY && b.left is Node.Number -> Node.Number(x * b.left.value) * b.right
                x == null && b is Node.Binary && b.op == Op.MULTIPLY && b.left is Node.Number -> b.left * (a * b.right)
                x == null && a == b -> a pow num(2)
                else -> node
            }
            Op.DIVIDE -> when {
                x?.isZero == true && y?.isZero != true -> Node.ZERO
                y?.isOne == true -> a
                a == b -> Node.ONE
                a is Node.Negate -> -(a.of / b)
                a is Node.Binary && a.op == Op.DIVIDE -> a.left / (a.right * b)
                b is Node.Binary && b.op == Op.MULTIPLY && b.left is Node.Number && !b.left.value.isZero -> {
                    // 2x over 2y is x over y
                    val factor = (a as? Node.Binary)?.takeIf { it.op == Op.MULTIPLY }?.left as? Node.Number ?: a as? Node.Number
                    val ratio = factor?.let { it.value / b.left.value }
                    if (ratio == null || ratio.den == b.left.value.den * b.left.value.num) node else {
                        val top = Node.Number(Rational.of(ratio.num, java.math.BigInteger.ONE))
                        top * (if (a is Node.Number) Node.ONE else (a as Node.Binary).right) / (Node.Number(Rational.of(ratio.den, java.math.BigInteger.ONE)) * b.right)
                    }
                }
                a is Node.Binary && a.op == Op.MULTIPLY && a.left is Node.Number && y != null && !y.isZero -> Node.Number(a.left.value / y) * a.right
                else -> node
            }
            Op.POWER -> when {
                y?.isZero == true -> Node.ONE
                y?.isOne == true -> a
                x?.isOne == true -> Node.ONE
                else -> node
            }
            else -> node
        }
    }

    companion object {
        private val SHORT_NAMES = mapOf("sqrt" to "√", "int" to "∫", "der" to "∂", "sum" to "Σ", "prod" to "Π", "diGamma" to "ψ", "Gamma" to "Γ")

        /** Writes an expression so that it can be read again by [Parser]. */
        fun format(node: Node): String = write(node, 0)

        // The brackets depend on how strong the operator around this part is
        private fun write(node: Node, outer: Int): String {
            fun brackets(strength: Int, text: String) = if (strength < outer) "($text)" else text
            return when (node) {
                is Node.Number -> {
                    val value = node.value
                    val text = if (value.isWhole) value.num.toString() else value.toDecimalOrNull()?.takeIf { it.scale() <= 4 }?.toPlainString() ?: "$value"
                    if (value.sign < 0 && outer > 1 || '/' in text && outer > 2) "($text)" else text
                }
                is Node.Name -> node.name
                is Node.Constant -> when (node.name) { "pi" -> "π"; "inf" -> "∞"; else -> node.name }
                is Node.Negate -> brackets(2, "-" + write(node.of, 3))
                is Node.Percent -> write(node.of, 6) + "%"
                is Node.Factorial -> write(node.of, 6) + "!"
                is Node.Not -> "~" + write(node.of, 4)
                is Node.Call -> {
                    val degree = if (node.function == "root") (node.args[0] as? Node.Number)?.value?.toIntOrNull() else null
                    if (degree == 3 || degree == 4) (if (degree == 3) "∛(" else "∜(") + write(node.args[1], 0) + ")"
                    else (SHORT_NAMES[node.function] ?: node.function) + node.args.joinToString(", ", "(", ")") { write(it, 0) }
                }
                is Node.Binary -> when (node.op) {
                    // c-b is easier to read than -b+c
                    Op.ADD -> if (node.left is Node.Negate && node.right !is Node.Negate) write(Node.Binary(Op.SUBTRACT, node.right, node.left.of), outer)
                        else brackets(1, write(node.left, 1) + "+" + write(node.right, 1))
                    Op.SUBTRACT -> brackets(1, write(node.left, 1) + "-" + write(node.right, 2))
                    Op.MULTIPLY -> {
                        val left = write(node.left, 3)
                        val right = write(node.right, 3)
                        val short = node.left is Node.Number && '/' !in left && !right[0].isDigit()
                        brackets(3, if (short) left + right else "$left*$right")
                    }
                    Op.DIVIDE, Op.MODULO -> brackets(3, write(node.left, 3) + node.op.symbol + write(node.right, 4))
                    Op.POWER, Op.TOWER -> brackets(5, write(node.left, 6) + node.op.symbol + write(node.right, 6))
                    else -> brackets(0, write(node.left, 1) + node.op.symbol + write(node.right, 1)).let { if (outer > 0) "($it)" else it }
                }
            }
        }
    }
}
