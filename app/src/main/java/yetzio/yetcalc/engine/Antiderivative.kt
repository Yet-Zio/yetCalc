package yetzio.yetcalc.engine

import kotlin.math.abs
import kotlin.math.max

/** Finds formulas for integrals without limits. */
internal class Antiderivative(private val degrees: Boolean, private val library: Library) {
    private val symbolic = Symbolic(degrees)

    private fun num(n: Long) = Node.number(n)
    private fun f(name: String, of: Node) = Node.Call(name, listOf(of))
    private operator fun Node.plus(o: Node) = Node.Binary(Op.ADD, this, o)
    private operator fun Node.minus(o: Node) = Node.Binary(Op.SUBTRACT, this, o)
    private operator fun Node.times(o: Node) = Node.Binary(Op.MULTIPLY, this, o)
    private operator fun Node.div(o: Node) = Node.Binary(Op.DIVIDE, this, o)
    private operator fun Node.unaryMinus() = Node.Negate(this)
    private infix fun Node.pow(n: Node) = Node.Binary(Op.POWER, this, n)

    /** A function whose derivative is [node], null if no rule fits. */
    fun of(node: Node, x: String): Node? {
        val simple = symbolic.simplify(node)
        val result = find(simple, x, 0) ?: find(symbolic.expand(simple), x, 0) ?: return null
        return symbolic.simplify(result).takeIf { fits(node, it, x) }
    }

    // The derivative of the result has to be the expression again
    private fun fits(node: Node, result: Node, x: String): Boolean {
        val names = (node.variables() + x).toList()
        val compiler = FastCompiler(names, degrees, library)
        return try {
            val expected = compiler.compile(node)
            val actual = compiler.compile(symbolic.derivative(result, x))
            val places = listOf(0.37, 1.13, 2.71, -0.62, 5.3).map { start -> DoubleArray(names.size) { start + it * 0.77 } }
            val pairs = places.map { Pair(expected.at(it), actual.at(it)) }.filter { it.first.isFinite() && it.second.isFinite() }
            pairs.isNotEmpty() && pairs.all { (a, b) -> abs(a - b) <= 1e-6 * max(1.0, abs(a)) }
        } catch (_: Symbolic.Unknown) {
            false
        }
    }

    private fun find(node: Node, x: String, depth: Int): Node? {
        if (depth > 12) return null
        val name = Node.Name(x)
        if (x !in node.variables()) return node * name

        polynomial(node, x)?.let { parts ->
            return parts.mapIndexed { i, a -> a.toNode() * (name pow num(i + 1L)) / num(i + 1L) }.reduce { a, b -> a + b }
        }
        return when (node) {
            is Node.Negate -> find(node.of, x, depth + 1)?.let { -it }
            is Node.Percent -> find(node.of, x, depth + 1)?.let { it / num(100) }
            is Node.Binary -> binary(node, x, depth)
            is Node.Call -> function(node, x, depth)
            else -> null
        }
    }

    private fun polynomial(node: Node, x: String) =
        Polynomial.fraction(node)?.let { (top, bottom) -> bottom.constantOrNull()?.let { top.times(Rational.ONE / it).coefficients(x) } }

    /** The factor a if [node] is a x + b. */
    private fun slope(node: Node, x: String): Node? = polynomial(node, x)?.takeIf { it.size == 2 }?.get(1)?.toNode()

    private fun binary(node: Node.Binary, x: String, depth: Int): Node? {
        val (a, b) = Pair(node.left, node.right)
        val constantA = x !in a.variables()
        val constantB = x !in b.variables()
        return when (node.op) {
            Op.ADD, Op.SUBTRACT -> {
                val left = find(a, x, depth + 1) ?: return null
                val right = find(b, x, depth + 1) ?: return null
                Node.Binary(node.op, left, right)
            }
            Op.MULTIPLY -> when {
                constantA -> find(b, x, depth + 1)?.let { a * it }
                constantB -> find(a, x, depth + 1)?.let { b * it }
                a is Node.Binary && a.op == Op.MULTIPLY && x !in a.left.variables() -> find(a.right * b, x, depth + 1)?.let { a.left * it }
                polynomial(a, x) != null -> byParts(a, b, x, depth)
                polynomial(b, x) != null -> byParts(b, a, x, depth)
                else -> null
            }
            Op.DIVIDE -> when {
                constantB -> find(a, x, depth + 1)?.let { it / b }
                constantA -> reciprocal(b, x)?.let { a * it } ?: split(a, b, x, depth)
                else -> logarithm(a, b, x) ?: power(b, x)?.let { (base, n) -> find(a * (base pow symbolic.simplify(-n)), x, depth + 1) }
                    ?: split(a, b, x, depth)
            }
            Op.POWER -> when {
                constantB -> powerOf(a, b, x)
                constantA -> slope(b, x)?.let { if (a == Node.Constant("e")) node / it else node / (it * f("ln", a)) }
                else -> null
            }
            else -> null
        }
    }

    private fun power(node: Node, x: String): Pair<Node, Node>? =
        if (node is Node.Binary && node.op == Op.POWER && x !in node.right.variables()) Pair(node.left, node.right) else null

    private fun powerOf(base: Node, n: Node, x: String): Node? {
        if (base is Node.Call && n == num(2)) {
            val u = base.args.singleOrNull() ?: return null
            val a = slope(u, x) ?: return null
            val angle = if (degrees) a * Node.Constant("pi") / num(180) else a
            return when (base.function) {
                "sin" -> Node.Name(x) / num(2) - f("sin", num(2) * u) / (num(4) * angle)
                "cos" -> Node.Name(x) / num(2) + f("sin", num(2) * u) / (num(4) * angle)
                "tan" -> f("tan", u) / angle - Node.Name(x)
                else -> null
            }
        }
        if (n == num(-1)) return reciprocal(base, x)
        val a = slope(base, x) ?: return null
        val next = symbolic.simplify(n + Node.ONE)
        return (base pow next) / (next * a)
    }

    // 1/u for a straight line or a parabola
    private fun reciprocal(u: Node, x: String): Node? {
        slope(u, x)?.let { return f("ln", f("abs", u)) / it }
        power(u, x)?.let { (base, n) -> powerOf(base, symbolic.simplify(-n), x)?.let { return it } }
        if (u is Node.Call) {
            val inner = u.args.singleOrNull() ?: return null
            val a = slope(inner, x)
            if (u.function == "sqrt" && a != null) return num(2) * u / a
            if (u.function == "sqrt") return root(inner, x)
            return null
        }

        val parts = polynomial(u, x)?.takeIf { it.size == 3 } ?: return null
        val (c, b, a) = parts
        val inside = (b * b - (a * c).times(Rational.of(4)))
        val sign = inside.constantOrNull()?.sign ?: return null
        val line = num(2) * a.toNode() * Node.Name(x) + b.toNode()
        return when {
            sign == 0 -> -(num(2) / line)
            sign < 0 -> f("sqrt", (-inside).toNode()).let { root -> num(2) * radians(f("arctan", line / root)) / root }
            else -> f("sqrt", inside.toNode()).let { root -> f("ln", f("abs", (line - root) / (line + root))) / root }
        }
    }

    private fun radians(angle: Node) = if (degrees) f("rad", angle) else angle

    // 1/√(c+ax²)
    private fun root(inner: Node, x: String): Node? {
        val parts = polynomial(inner, x)?.takeIf { it.size == 3 && it[1].isZero } ?: return null
        val c = parts[0].constantOrNull() ?: return null
        val a = parts[2].constantOrNull() ?: return null
        val name = Node.Name(x)
        val width = f("sqrt", Node.Number(a.abs()))
        return when {
            c.sign > 0 && a.sign < 0 -> radians(f("arcsin", name * f("sqrt", Node.Number(-a / c)))) / width
            else -> f("ln", f("abs", width * name + f("sqrt", inner))) / width
        }.takeIf { a.sign > 0 || c.sign > 0 }
    }

    // u'/u
    private fun logarithm(top: Node, bottom: Node, x: String): Node? = try {
        val ratio = symbolic.simplify(top / symbolic.derivative(bottom, x))
        if (x in ratio.variables()) null else ratio * f("ln", f("abs", bottom))
    } catch (_: Symbolic.Unknown) {
        null
    } catch (_: MathError) {
        null
    }

    // A polynomial over another one: whole part, then one part for each solution of the bottom
    private fun split(top: Node, bottom: Node, x: String, depth: Int): Node? {
        val a = polynomial(top, x)?.map { it.constantOrNull() ?: return null } ?: return null
        val b = polynomial(bottom, x)?.map { it.constantOrNull() ?: return null } ?: return null
        val (whole, rest) = Univariate.divide(a, b)
        if (a.size >= b.size) {
            val first = find(Polynomial.of(x, whole).toNode(), x, depth + 1) ?: return null
            if (rest.isEmpty()) return first
            return find(Polynomial.of(x, rest).toNode() / bottom, x, depth + 1)?.let { first + it }
        }
        if (b.size == 3) {
            // (p x + q)/u is a part of u'/u and a number over u
            val p = a.getOrElse(1) { Rational.ZERO } / (b[2] * Rational.of(2))
            val q = a[0] - p * b[1]
            val second = reciprocal(bottom, x) ?: return null
            return Node.Number(p) * f("ln", f("abs", bottom)) + Node.Number(q) * second
        }
        val roots = Roots(Evaluator(16, degrees, library), library).polynomial(b)
        if (roots.size != b.size - 1) return null
        val slope = Univariate.derivative(b)
        return roots.map { root ->
            val at = (root.real as? Num.Exact)?.value ?: return null
            Node.Number(Univariate.valueAt(a, at) / Univariate.valueAt(slope, at)) * f("ln", f("abs", Node.Name(x) - Node.Number(at)))
        }.reduce<Node, Node> { m, n -> m + n }
    }

    private fun byParts(polynomial: Node, other: Node, x: String, depth: Int): Node? = try {
        if (other is Node.Call && other.function in setOf("ln", "arctan", "log10", "log2")) {
            // Here the other part gets simpler
            find(polynomial, x, depth + 1)?.let { whole ->
                val rest = symbolic.simplify(symbolic.expand(whole * symbolic.derivative(other, x)))
                find(rest, x, depth + 1)?.let { whole * other - it }
            }
        } else substitution(polynomial, other, x) ?: find(other, x, depth + 1)?.let { inner ->
            val slope = symbolic.simplify(symbolic.derivative(polynomial, x))
            val rest = symbolic.simplify(slope * inner)
            if (rest == Node.ZERO) polynomial * inner else find(rest, x, depth + 1)?.let { polynomial * inner - it }
        }
    } catch (_: Symbolic.Unknown) {
        null
    }

    // x e^(x²) and x (x²+1)^5: one part is the derivative of the inner function of the other
    private fun substitution(factor: Node, other: Node, x: String): Node? {
        val inner = when {
            other is Node.Call -> other.args.singleOrNull()
            other is Node.Binary && other.op == Op.POWER -> if (x in other.right.variables()) other.right else other.left
            else -> null
        } ?: return null
        if ((polynomial(inner, x)?.size ?: return null) < 3) return null
        val ratio = symbolic.simplify(factor / symbolic.derivative(inner, x))
        if (x in ratio.variables()) return null
        val whole = find(other.transform { if (it == inner) Node.Name(x) else it }, x, 5) ?: return null
        return ratio * whole.replace(x, inner)
    }

    private fun function(node: Node.Call, x: String, depth: Int): Node? {
        val u = node.args.singleOrNull() ?: return null
        val a = slope(u, x) ?: return null
        val angle = if (degrees) a * Node.Constant("pi") / num(180) else a
        return when (node.function) {
            "sin" -> -(f("cos", u) / angle)
            "cos" -> f("sin", u) / angle
            "tan" -> -(f("ln", f("abs", f("cos", u))) / angle)
            "cot" -> f("ln", f("abs", f("sin", u))) / angle
            "sec" -> f("ln", f("abs", f("sec", u) + f("tan", u))) / angle
            "csc" -> -(f("ln", f("abs", f("csc", u) + f("cot", u))) / angle)
            "sinh" -> f("cosh", u) / a
            "cosh" -> f("sinh", u) / a
            "tanh" -> f("ln", f("cosh", u)) / a
            "exp" -> node / a
            "ln" -> (u * node - u) / a
            "log10", "log" -> (u * f("ln", u) - u) / (a * f("ln", num(10)))
            "log2" -> (u * f("ln", u) - u) / (a * f("ln", num(2)))
            "sqrt" -> num(2) * u * node / (num(3) * a)
            "abs" -> u * node / (num(2) * a)
            "arctan", "atan" -> (u * radians(node) - f("ln", Node.ONE + (u pow num(2))) / num(2)) / angle
            "arcsin", "asin" -> (u * radians(node) + f("sqrt", Node.ONE - (u pow num(2)))) / angle
            "arccos", "acos" -> (u * radians(node) - f("sqrt", Node.ONE - (u pow num(2)))) / angle
            else -> null
        }
    }
}
