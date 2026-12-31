package yetzio.yetcalc.engine

import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.max

/** The value of a variable in a solution. */
sealed interface Answer {
    data class Value(val number: Num) : Answer
    data class Complex(val real: Num, val imaginary: Num) : Answer
    /** The equations do not say more, like x = 10 - y. */
    data class Formula(val node: Node) : Answer
}

/** Each line gives values to the variables. If [mayHaveMore] is true, there can be solutions that were not found. */
class Solution(val lines: List<Map<String, Answer>>, val mayHaveMore: Boolean = false, val alwaysTrue: Boolean = false)

/** Solves equations with one or more variables. */
class Solver(private val evaluator: Evaluator, private val library: Library) {
    private var mayHaveMore = false

    fun solve(equations: List<Node>, target: String? = null): Solution {
        val zeros = equations.map { Roots.asZero(it) }
        val names = order(zeros.flatMapTo(sortedSetOf()) { it.variables() })
        if (target != null && names.size > 1) {
            if (zeros.size != 1 || target !in names) throw MathError(MathError.Reason.NO_SOLUTION)
            val formulas = formulasFor(zeros[0], target).ifEmpty { throw MathError(MathError.Reason.NO_SOLUTION) }
            return Solution(formulas.map { mapOf(target to Answer.Formula(it)) })
        }
        if (names.isEmpty()) return Solution(emptyList(), alwaysTrue = zeros.all { evaluator.evaluate(it).isZero })

        if (zeros.size == 1 && names.size > 1) {
            // One equation with many letters is a formula, which can be written for each of them
            val formulas = names.take(6).flatMap { name -> formulasFor(zeros[0], name).map { mapOf(name to Answer.Formula(it) as Answer) } }
            if (formulas.isNotEmpty()) return Solution(formulas)
            throw MathError(MathError.Reason.NO_SOLUTION)
        }

        val lines = system(zeros) ?: return Solution(emptyList(), alwaysTrue = true)
        val checked = lines.filter { line -> line.values.any { it !is Answer.Value } || fits(zeros, line) }
        return Solution(checked.map { line -> names.filter { it in line }.associateWith(line::getValue) }, mayHaveMore)
    }

    // x, y and z are what people look for, other letters are often known
    private fun order(names: Set<String>) = names.sortedBy { name -> "xyz".indexOf(name).let { if (it < 0) 3 else it } }

    private fun fits(zeros: List<Node>, line: Map<String, Answer>): Boolean {
        val values = line.mapValues { (it.value as Answer.Value).number }
        return zeros.all { zero ->
            if (!values.keys.containsAll(zero.variables())) return@all true
            try {
                val result = evaluator.dec(evaluator.evaluate(zero, values)).abs().toDouble()
                val size = (zero as? Node.Binary)?.let { evaluator.dec(evaluator.evaluate(it.left, values)).abs().toDouble() } ?: 1.0
                result <= 1e-8 * max(1.0, size)
            } catch (e: MathError) {
                if (e.reason == MathError.Reason.TOO_SLOW) throw e
                false
            }
        }
    }

    /** Null if the equations are true for all numbers. */
    private fun system(all: List<Node>): List<Map<String, Answer>>? {
        val zeros = ArrayList<Node>()
        for (zero in all) {
            val constant = Polynomial.fraction(zero)?.first?.constantOrNull()
            when {
                constant?.isZero == true -> Unit
                constant != null -> return emptyList()
                zero.variables().isEmpty() -> if (!evaluator.evaluate(zero).isZero) return emptyList()
                else -> zeros += zero
            }
        }
        if (zeros.isEmpty()) return null
        val names = order(zeros.flatMapTo(sortedSetOf()) { it.variables() })
        if (zeros.size == 1 && names.size == 1) return single(zeros[0], names[0]).map { mapOf(names[0] to it) }

        // One variable at a time is replaced by what an equation says about it
        val choices = zeros.flatMap { zero -> names.mapNotNull { name -> isolate(zero, name)?.let { Triple(zero, name, it) } } }
        val choice = choices.minByOrNull { (_, _, node) -> node.size }
        if (choice != null) {
            val (used, name, value) = choice
            val rest = (zeros - used).map { it.replace(name, value) }
            val others = if (rest.isEmpty()) null else system(rest)
            if (others == null) return listOf(mapOf(name to answer(value, emptyMap())))
            return others.mapNotNull { line ->
                try {
                    line + (name to answer(value, line))
                } catch (e: MathError) {
                    if (e.reason == MathError.Reason.TOO_SLOW) throw e
                    null
                }
            }
        }
        if (zeros.size < names.size) {
            val name = names[0]
            val formulas = zeros.firstNotNullOfOrNull { zero -> formulasFor(zero, name).ifEmpty { null } } ?: throw MathError(MathError.Reason.NO_SOLUTION)
            return formulas.map { mapOf(name to Answer.Formula(it)) }
        }
        mayHaveMore = true
        return newton(zeros, names)
    }

    private fun answer(value: Node, line: Map<String, Answer>): Answer {
        if (value.variables().all { line[it] is Answer.Value }) {
            return Answer.Value(evaluator.evaluate(value, line.mapNotNull { (k, v) -> (v as? Answer.Value)?.let { k to it.number } }.toMap()))
        }
        var node = value
        for ((name, known) in line) node = when (known) {
            is Answer.Formula -> node.replace(name, known.node)
            is Answer.Value -> node.replace(name, toNode(known.number))
            is Answer.Complex -> throw MathError(MathError.Reason.NO_SOLUTION)
        }
        return Answer.Formula(Symbolic(evaluator.degrees).simplify(node))
    }

    private fun toNode(number: Num) = Node.Number(if (number is Num.Exact) number.value else Rational.of(evaluator.dec(number)))

    /** What [zero] says about [name], if that is only one value. */
    private fun isolate(zero: Node, name: String): Node? {
        if (name !in zero.variables()) return null
        Polynomial.fraction(zero)?.let { (top, _) ->
            if (top.degree(name) != 1) return null
            val (rest, factor) = top.coefficients(name)
            // A factor with variables could be zero
            val number = factor.constantOrNull() ?: return null
            return (-rest).times(Rational.ONE / number).toNode()
        }
        if (zero !is Node.Binary || zero.op != Op.SUBTRACT) return null
        if (zero.left == Node.Name(name) && name !in zero.right.variables()) return zero.right
        if (zero.right == Node.Name(name) && name !in zero.left.variables()) return zero.left
        return null
    }

    private fun formulasFor(zero: Node, name: String): List<Node> {
        val symbolic = Symbolic(evaluator.degrees)
        // Other parts, like π, count as variables, as long as the wanted one is not in them
        val others = LinkedHashMap<Node, String>()
        val top = Polynomial.fraction(zero) { part -> others.getOrPut(part) { "\uE000${others.size}" } }!!.first
        if (others.keys.any { name in it.variables() }) return listOfNotNull(isolate(zero, name)?.let(symbolic::simplify))
        isolate(zero, name)?.let { return listOf(symbolic.simplify(it)) }
        return formulas(top, name, symbolic).map { formula ->
            symbolic.simplify(others.entries.fold(formula) { all, (part, letter) -> all.replace(letter, part) })
        }
    }

    private fun formulas(equation: Polynomial, name: String, symbolic: Symbolic): List<Node> {
        // Fewer minus signs are easier to read
        val top = if (equation.coefficients(name).last().terms.values.all { it.sign < 0 }) -equation else equation
        fun make(op: Op, a: Node, b: Node) = Node.Binary(op, a, b)

        val parts = top.coefficients(name)
        return when {
            parts.size == 2 -> {
                val factor = parts[1].constantOrNull()
                if (factor != null) listOf((-parts[0]).times(Rational.ONE / factor).toNode())
                else {
                    // Fewer minus signs are easier to read
                    val minus = parts[1].terms.values.all { it.sign < 0 }
                    listOf(symbolic.simplify(if (minus) make(Op.DIVIDE, parts[0].toNode(), (-parts[1]).toNode())
                        else make(Op.DIVIDE, (-parts[0]).toNode(), parts[1].toNode())))
                }
            }
            parts.size > 3 && parts.subList(1, parts.size - 1).all { it.isZero } -> {
                val n = parts.size - 1
                val inside = make(Op.DIVIDE, (-parts[0]).toNode(), parts[n].toNode())
                val root = Node.Call("root", listOf(Node.number(n.toLong()), inside))
                if (n % 2 == 0) listOf(root, Node.Negate(root)) else listOf(root)
            }
            parts.size == 3 && parts[1].isZero -> {
                val inside = parts[2].constantOrNull()?.let { (-parts[0]).times(Rational.ONE / it).toNode() }
                    ?: make(Op.DIVIDE, (-parts[0]).toNode(), parts[2].toNode())
                val root = Node.Call("sqrt", listOf(inside))
                listOf(root, Node.Negate(root))
            }
            parts.size == 3 -> {
                val (c, b, a) = parts
                val inside = b * b - (a * c).times(Rational.of(4))
                val root = Node.Call("sqrt", listOf(inside.toNode()))
                val bottom = a.times(Rational.of(2)).toNode()
                listOf(Op.ADD, Op.SUBTRACT).map { make(Op.DIVIDE, make(it, (-b).toNode(), root), bottom) }
            }
            else -> emptyList()
        }
    }

    /** The real solutions for one variable. */
    internal fun values(zero: Node, name: String): List<Num> = single(zero, name).mapNotNull { (it as? Answer.Value)?.number }

    private fun single(zero: Node, name: String): List<Answer> {
        val roots = Roots(evaluator, library)
        Polynomial.fraction(zero)?.let { (top, _) ->
            val coefficients = top.numbers(name)!!
            if (coefficients.size > 60) tooLarge()
            val all = roots.polynomial(coefficients)
            val real = all.filter { it.imaginary.isZero }
            if (real.isNotEmpty()) return real.map { Answer.Value(it.real) }
            return all.map { Answer.Complex(it.real, it.imaginary) }
        }

        // Close to zero the steps are small, further away they get larger
        val linear = if (evaluator.degrees) 0.5 else 0.02
        val steps = 1000
        val near = DoubleArray(2 * steps + 1) { (it - steps) * linear }
        val far = generateSequence(steps * linear * 1.02) { it * 1.02 }.takeWhile { it < 1e7 }.toList()
        val tiny = generateSequence(1e-6) { it * 1.5 }.takeWhile { it < linear }.toList()
        val found = ArrayList(roots.search(zero, name, (near.toList() + tiny + tiny.map { -it }).sorted().toDoubleArray()))
        if (found.size < MAX_SHOWN) {
            val end = steps * linear
            found += roots.search(zero, name, (far + end).sorted().toDoubleArray(), limit = MAX_SHOWN)
            found += roots.search(zero, name, (far + end).map { -it }.sortedDescending().toDoubleArray(), limit = MAX_SHOWN)
        }
        mayHaveMore = true
        return found.distinctBy { evaluator.dec(it).round(java.math.MathContext(10)).stripTrailingZeros() }.sortedBy { abs(evaluator.dec(it).toDouble()) }.take(MAX_SHOWN).sortedWith { a, b -> evaluator.compare(a, b) }.map { Answer.Value(it) }
    }

    // Newton's method from many places
    private fun newton(zeros: List<Node>, names: List<String>): List<Map<String, Answer>> {
        val n = names.size
        if (zeros.size < n) throw MathError(MathError.Reason.NO_SOLUTION)
        val compiler = FastCompiler(names, evaluator.degrees, library)
        val f = zeros.take(n).map(compiler::compile)
        val random = java.util.Random(7)
        val found = ArrayList<DoubleArray>()

        repeat(300) { attempt ->
            BigMath.checkRunning()
            if (found.size >= MAX_SHOWN) return@repeat
            val spread = if (attempt % 3 == 0) 2.0 else if (attempt % 3 == 1) 10.0 else 60.0
            val x = DoubleArray(n) { (random.nextDouble() - 0.5) * 2 * spread }
            for (step in 0 until 60) {
                val y = DoubleArray(n) { f[it].at(x) }
                val slope = Array(n) { row ->
                    DoubleArray(n) { column ->
                        val h = 1e-7 * max(1.0, abs(x[column]))
                        val old = x[column]
                        x[column] = old + h
                        val moved = f[row].at(x)
                        x[column] = old
                        (moved - y[row]) / h
                    }
                }
                val change = linear(slope, y) ?: break
                var size = 0.0
                for (i in 0 until n) { x[i] -= change[i]; size = max(size, abs(change[i]) / max(1.0, abs(x[i]))) }
                if (x.any { !it.isFinite() }) break
                if (size < 1e-13) {
                    if (f.all { abs(it.at(x)) < 1e-9 * max(1.0, x.maxOf(::abs)) } &&
                        found.none { other -> other.indices.all { abs(other[it] - x[it]) < 1e-6 * max(1.0, abs(x[it])) } }) found += x.copyOf()
                    break
                }
            }
        }
        return found.sortedWith(compareBy({ it[0] }, { it.getOrElse(1) { 0.0 } })).map { x ->
            names.indices.associate { names[it] to Answer.Value(clean(x[it])) }
        }
    }

    // These solutions have about 13 digits, and most are simple numbers
    private fun clean(x: Double): Num {
        val rounded = BigDecimal(x).setScale(9, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros()
        if (abs(rounded.toDouble() - x) < 1e-11 * max(1.0, abs(x))) return Num.Exact(Rational.of(rounded))
        return evaluator.approx(BigDecimal(x).round(java.math.MathContext(12)))
    }

    private fun linear(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        for (i in 0 until n) {
            val pivot = (i until n).maxByOrNull { abs(a[it][i]) }!!
            if (!(abs(a[pivot][i]) > 1e-14)) return null
            a[i] = a[pivot].also { a[pivot] = a[i] }
            b[i] = b[pivot].also { b[pivot] = b[i] }
            for (k in i + 1 until n) {
                val factor = a[k][i] / a[i][i]
                for (j in i until n) a[k][j] -= factor * a[i][j]
                b[k] -= factor * b[i]
            }
        }
        for (i in n - 1 downTo 0) {
            for (j in i + 1 until n) b[i] -= a[i][j] * b[j]
            b[i] /= a[i][i]
        }
        return b
    }

    private companion object {
        const val MAX_SHOWN = 12
    }
}
