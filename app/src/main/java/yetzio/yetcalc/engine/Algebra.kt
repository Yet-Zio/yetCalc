package yetzio.yetcalc.engine

import java.math.BigInteger

/** What comes out of an input with variables. */
sealed interface Outcome {
    data class Number(val value: Num) : Outcome
    data class Formula(val node: Node) : Outcome
    data class Solutions(val solution: Solution) : Outcome
    /** Where an inequality is true, in order. */
    data class Ranges(val name: String, val ranges: List<Range>) : Outcome
}

/** The numbers between two ends, null means without an end. */
data class Range(val from: Num?, val withFrom: Boolean, val to: Num?, val withTo: Boolean)

/** Decides whether an input is calculated, solved or rewritten. */
class Algebra(private val evaluator: Evaluator, private val library: Library) {
    private val symbolic = Symbolic(evaluator.degrees)

    /** The parts are the equations and expressions between the commas on the outside. */
    fun work(input: List<Node>): Outcome {
        (input.singleOrNull() as? Node.Call)?.let { call ->
            if (call.function == "solve" && call.args.size == 2) {
                val name = (call.args[1] as? Node.Name)?.name ?: invalid()
                return solve(listOf(rewrite(call.args[0])), name)
            }
        }

        val parts = input.map(::rewrite)
        if (parts.size == 1) {
            val node = parts[0]
            if (node.variables().isEmpty()) return if (needsText(input[0], node)) Outcome.Formula(node) else Outcome.Number(evaluator.evaluate(node))
            if (node is Node.Binary && node.op == Op.EQUAL) return solve(parts, null)
            if (node is Node.Binary && node.op.isComparison && node.op != Op.NOT_EQUAL) return inequality(node)
            return Outcome.Formula(if (isAsked(input[0])) node else symbolic.simplify(node))
        }

        val (equations, others) = parts.partition { it is Node.Binary && it.op == Op.EQUAL }
        if (equations.isEmpty() || others.size > 1) invalid()
        if (others.isEmpty()) return solve(equations, null)

        // The last part is calculated with the solution of the equations
        val solution = Solver(evaluator, library).solve(equations)
        val line = solution.lines.firstOrNull() ?: throw MathError(MathError.Reason.NO_SOLUTION)
        var node = others[0]
        for ((name, answer) in line) node = when (answer) {
            is Answer.Value -> node.replace(name, answer.number.toNode())
            is Answer.Formula -> node.replace(name, answer.node)
            is Answer.Complex -> throw MathError(MathError.Reason.NO_SOLUTION)
        }
        return if (node.variables().isEmpty()) Outcome.Number(evaluator.evaluate(node)) else Outcome.Formula(symbolic.simplify(node))
    }

    private fun Num.toNode() = Node.Number(if (this is Num.Exact) value else Rational.of(evaluator.dec(this)))

    private fun solve(equations: List<Node>, name: String?): Outcome {
        val solution = Solver(evaluator, library).solve(equations, name)
        if (solution.lines.isEmpty() && !solution.alwaysTrue) throw MathError(MathError.Reason.NO_SOLUTION)
        return Outcome.Solutions(solution)
    }

    private fun isAsked(node: Node) = node is Node.Call && node.function in REWRITING
    // The factors of a number would only give the number again
    private fun needsText(input: Node, result: Node) = input is Node.Call && input.function == "factor" && result !is Node.Number

    /** Calculates everything that is about formulas and not about numbers. */
    fun rewrite(node: Node): Node = node.transform { part ->
        if (part !is Node.Call) return@transform part
        val variable = (part.args.getOrNull(BOUND_VARIABLE[part.function] ?: 0) as? Node.Name)?.name
        when {
            part.function == "der" && part.args.size == 2 -> differentiate(part, part.args[0], variable ?: invalid(), 1)
            part.function == "dern" && part.args.size == 3 -> {
                val order = (part.args[1] as? Node.Number)?.value?.toIntOrNull()?.takeIf { it in 0..20 } ?: invalid()
                differentiate(part, part.args[0], variable ?: invalid(), order)
            }
            part.function == "int" && part.args.size == 2 ->
                Antiderivative(evaluator.degrees, library).of(part.args[0], variable ?: invalid()) ?: throw MathError(MathError.Reason.NO_SOLUTION)
            part.function == "simplify" && part.args.size == 1 -> symbolic.simplify(part.args[0])
            part.function == "expand" && part.args.size == 1 -> symbolic.expand(part.args[0])
            part.function == "factor" && part.args.size == 1 -> factor(part.args[0])
            else -> part
        }
    }

    private fun differentiate(part: Node, node: Node, name: String, order: Int): Node = try {
        var result = node
        repeat(order) { result = symbolic.simplify(symbolic.derivative(result, name)) }
        result
    } catch (_: Symbolic.Unknown) {
        part
    }

    private fun factor(node: Node): Node {
        fun power(base: Node, n: Int): Node = if (n == 1) base else Node.Binary(Op.POWER, base, Node.number(n.toLong()))
        fun product(parts: List<Node>) = parts.reduceOrNull { a, b -> Node.Binary(Op.MULTIPLY, a, b) } ?: Node.ONE

        if (node.variables().isEmpty()) {
            val whole = evaluator.whole(evaluator.evaluate(node))
            if (whole.bitLength() < 2) return Node.Number(Rational.of(whole, BigInteger.ONE))
            val parts = Library.factorize(whole.abs()).map { (prime, n) -> power(Node.Number(Rational.of(prime, BigInteger.ONE)), n) }
            return product(parts).let { if (whole.signum() < 0) Node.Negate(it) else it }
        }

        val (top, bottom) = Polynomial.fraction(node) ?: return symbolic.simplify(node)
        if (bottom.constantOrNull() == null) return Node.Binary(Op.DIVIDE, factor(top.toNode()), factor(bottom.toNode()))
        val whole = top.times(Rational.ONE / bottom.constantOrNull()!!)

        // The letters and the number that are in all terms
        val names = whole.variables.associateWith { name -> whole.terms.keys.minOf { it[name] ?: 0 } }.filterValues { it > 0 }
        val rests = whole.divideBy(names)
        val x = rests.variables.singleOrNull()
        val parts = names.map { (name, n) -> power(Node.Name(name), n) }.toMutableList()
        var scale = rests.content()
        var rest = rests.times(Rational.ONE / scale)

        if (x != null) {
            var c = rest.numbers(x)!!
            for (root in Roots(evaluator, library).polynomial(c)) {
                val at = (root.real as? Num.Exact)?.value?.takeIf { root.imaginary.isZero } ?: continue
                val line = listOf(Rational.of(-at.num, BigInteger.ONE), Rational.of(at.den, BigInteger.ONE))
                var n = 0
                while (c.size > 1 && Univariate.valueAt(c, at).isZero) { c = Univariate.divide(c, line).first; n++ }
                if (n > 0) parts += power(Polynomial.of(x, line).toNode(), n)
            }
            rest = Polynomial.of(x, c)
        } else rest.variables.firstOrNull { rest.degree(it) == 2 }?.let { name ->
            // x^2-y^2 has solutions for x that are polynomials
            val (c, b, a) = rest.coefficients(name)
            val top = a.constantOrNull()
            val root = (b * b - (a * c).times(Rational.of(4))).rootOrNull()
            if (top != null && root != null) {
                val lines = listOf(root, -root).map { side -> Polynomial.of(name) + (b + side).times(Rational.ONE / (top * Rational.of(2))) }
                val scales = lines.map { it.content() }
                scale *= top * scales[0] * scales[1]
                val (first, second) = lines.zip(scales) { line, size -> line.times(Rational.ONE / size) }
                if (first == second) parts += power(first.toNode(), 2) else { parts += first.toNode(); parts += second.toNode() }
                rest = Polynomial.ONE
            }
        }
        rest.constantOrNull()?.let { scale *= it } ?: run { parts += rest.toNode() }
        if (scale.isOne && parts.isNotEmpty()) return product(parts)
        if ((-scale).isOne && parts.isNotEmpty()) return Node.Negate(product(parts))
        return product(listOf<Node>(Node.Number(scale)) + parts)
    }

    private fun inequality(node: Node.Binary): Outcome {
        val name = node.variables().singleOrNull() ?: throw MathError(MathError.Reason.NO_SOLUTION)
        val zero = Node.Binary(Op.SUBTRACT, node.left, node.right)
        val roots = Roots(evaluator, library)
        fun places(p: Polynomial) = roots.polynomial(p.numbers(name)!!).filter { it.imaginary.isZero }.map { it.real }
        val fraction = Polynomial.fraction(zero)
        val gaps = if (fraction != null) places(fraction.second) else gaps(node, name)
        val zeros = if (fraction != null) places(fraction.first) else Solver(evaluator, library).values(zero, name)
        val ends = (zeros + gaps).sortedWith { a, b -> evaluator.compare(a, b) }.fold(emptyList<Num>()) { all, end ->
            if (all.isNotEmpty() && evaluator.compare(all.last(), end) == 0) all else all + end
        }
        fun isTrue(x: Num) = try {
            !evaluator.evaluate(node, mapOf(name to x)).isZero
        } catch (e: MathError) {
            if (e.reason == MathError.Reason.TOO_SLOW) throw e
            false
        }
        val withEnds = node.op == Op.AT_MOST || node.op == Op.AT_LEAST
        fun belongs(end: Num) = withEnds && (isTrue(end) || zeros.any { it == end } && gaps.none { evaluator.compare(it, end) == 0 })

        val ranges = ArrayList<Range>()
        for (i in 0..ends.size) {
            val from = ends.getOrNull(i - 1)
            val to = ends.getOrNull(i)
            val middle = when {
                from == null && to == null -> Num.ZERO
                from == null -> evaluator.subtract(to!!, Num.ONE)
                to == null -> evaluator.add(from, Num.ONE)
                else -> evaluator.divide(evaluator.add(from, to), Num.of(2))
            }
            val last = ranges.lastOrNull()
            if (isTrue(middle)) {
                val range = Range(from, from != null && belongs(from), to, to != null && belongs(to))
                // x² >= 0 has an end in the middle that is no end
                if (last != null && last.to == from && last.withTo && range.withFrom) ranges[ranges.size - 1] = Range(last.from, last.withFrom, to, range.withTo)
                else ranges += range
            } else if (to != null && belongs(to)) {
                val after = ends.getOrNull(i + 1)?.let { evaluator.divide(evaluator.add(to, it), Num.of(2)) } ?: evaluator.add(to, Num.ONE)
                if (!isTrue(after)) ranges += Range(to, true, to, true)
            }
        }
        if (ranges.isEmpty()) throw MathError(MathError.Reason.NO_SOLUTION)
        return Outcome.Ranges(name, ranges)
    }

    /** Places where the inequality changes although both sides are not the same there, like at the start of a logarithm. */
    private fun gaps(node: Node, name: String): List<Num> {
        val fast = FastCompiler(listOf(name), evaluator.degrees, library)
        val zero = (node as Node.Binary).let { fast.compile(Node.Binary(Op.SUBTRACT, it.left, it.right)) }
        fun kind(x: Double) = zero.at(doubleArrayOf(x)).let { if (it.isNaN()) 0 else if (it < 0) -1 else 1 }
        val found = ArrayList<Num>()
        for (i in -2000 until 2000) {
            var a = i / 20.0
            var b = (i + 1) / 20.0
            val start = kind(a)
            if (start == kind(b)) continue
            repeat(60) { val m = (a + b) / 2; if (kind(m) == start) a = m else b = m }
            val isJump = kind(a) == 0 || kind(b) == 0 || kotlin.math.abs(zero.at(doubleArrayOf(b)) - zero.at(doubleArrayOf(a))) > 1e-3
            if (isJump) found += evaluator.round(evaluator.approx(java.math.BigDecimal(b)), 10)
        }
        return found
    }

    companion object {
        private val REWRITING = setOf("factor", "expand", "simplify")

        /** True if the expression needs more than its value. */
        fun isNeeded(parts: List<Node>): Boolean {
            if (parts.size > 1 || parts[0].variables().isNotEmpty()) return true
            var found = false
            parts[0].forEach { if (it is Node.Call && (it.function in REWRITING || it.function == "solve" && it.args.size == 2)) found = true }
            return found
        }
    }
}
