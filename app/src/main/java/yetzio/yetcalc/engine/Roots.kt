package yetzio.yetcalc.engine

import java.math.BigDecimal
import java.math.BigDecimal.ZERO
import java.math.BigInteger
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** A solution of a polynomial, with an imaginary part if it is not a real number. */
class Root(val real: Num, val imaginary: Num = Num.ZERO)

/** Finds the places where an expression is zero. */
internal class Roots(private val evaluator: Evaluator, private val library: Library) {
    /** The first solution between two numbers, null if there is none. The expression can also be an equation. */
    fun inRange(node: Node, name: String, from: Num, to: Num, variables: Map<String, Num>): Num? {
        val zero = asZero(node)
        val (low, high) = if (evaluator.compare(from, to) <= 0) Pair(from, to) else Pair(to, from)
        for (end in listOf(low, high)) {
            val value = try { evaluator.evaluate(zero, variables + (name to end)) } catch (e: MathError) {
                if (e.reason == MathError.Reason.INVALID) throw e else null
            }
            if (value?.isZero == true) return end
        }
        val a = evaluator.dec(low).toDouble()
        val b = evaluator.dec(high).toDouble()
        val steps = 1000
        return search(zero, name, DoubleArray(steps + 1) { a + (b - a) * it / steps }, variables, 1).firstOrNull()
    }

    /** All solutions at or between the [places], which are in order. */
    fun search(zero: Node, name: String, places: DoubleArray, variables: Map<String, Num> = emptyMap(), limit: Int = 200): List<Num> {
        val names = listOf(name) + variables.keys
        val fast = FastCompiler(names, evaluator.degrees, library).compile(zero)
        val point = DoubleArray(names.size) { if (it == 0) 0.0 else evaluator.dec(variables.getValue(names[it])).toDouble() }
        fun f(x: Double): Double { point[0] = x; return fast.at(point) }

        val found = ArrayList<Num>()
        fun add(x: Double) {
            val root = refine(zero, name, x, variables) ?: return
            if (found.none { evaluator.subtract(it, root).let(evaluator::dec).abs().toDouble() < 1e-9 * max(1.0, abs(x)) }) found += root
        }

        val values = DoubleArray(places.size) { f(places[it]) }
        for (i in places.indices) {
            BigMath.checkRunning()
            if (found.size >= limit) break
            val v = values[i]
            if (v == 0.0) { add(places[i]); continue }
            if (i == 0) continue
            val before = values[i - 1]
            if (before != 0.0 && (before < 0) != (v < 0) && before.isFinite() && v.isFinite()) {
                bisect(places[i - 1], places[i], ::f)?.let(::add)
            } else if (i + 1 < places.size) {
                // A graph that only touches the axis has no change of sign
                val after = values[i + 1]
                if (before.isFinite() && after.isFinite() && abs(v) <= abs(before) && abs(v) <= abs(after) && (after < 0) == (v < 0)) touch(places[i - 1], places[i + 1], ::f)?.let(::add)
            }
        }
        return found
    }

    private fun bisect(from: Double, to: Double, f: (Double) -> Double): Double? {
        var a = from
        var b = to
        val start = max(abs(f(a)), abs(f(b)))
        val negative = f(a) < 0
        repeat(200) {
            val m = (a + b) / 2
            if (m == a || m == b) return@repeat
            val v = f(m)
            if (v == 0.0) return m
            if (v.isNaN()) return null
            if ((v < 0) == negative) a = m else b = m
        }
        // At a jump, like in 1/x, the values get larger instead of smaller
        return if (minOf(abs(f(a)), abs(f(b))) <= start * 1e-3 + 1e-9) a else null
    }

    private fun touch(from: Double, to: Double, f: (Double) -> Double): Double? {
        var a = from
        var b = to
        repeat(120) {
            val c = a + (b - a) * 0.382
            val d = a + (b - a) * 0.618
            if (abs(f(c)) < abs(f(d))) b = d else a = c
        }
        val x = (a + b) / 2
        return x.takeIf { abs(f(x)) <= 1e-9 * max(1.0, minOf(abs(f(from)), abs(f(to)))) }
    }

    /** All digits of the solution close to [start], null if there is none. */
    private fun refine(zero: Node, name: String, start: Double, variables: Map<String, Num>): Num? {
        fun f(x: BigDecimal) = evaluator.dec(evaluator.evaluate(zero, variables + (name to evaluator.approx(x))))
        fun isRoot(x: Num) = try { evaluator.evaluate(zero, variables + (name to x)).isZero } catch (_: MathError) { false }

        // Simple numbers are tried first, so that they are exact
        for (den in listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 12L, 100L, 1000L)) {
            val top = Math.rint(start * den)
            if (abs(top) < 1e15 && abs(top / den - start) < 1e-7 * max(1.0, abs(start))) {
                val simple = Num.Exact(Rational.of(top.toLong(), den))
                if (isRoot(simple)) return simple
            }
        }

        val mc = evaluator.math.mc
        try {
            var x0 = BigDecimal(start)
            var x1 = x0 + BigDecimal(max(abs(start), 1e-3) * 1e-8)
            var y0 = f(x0)
            var y1 = f(x1)
            repeat(80) {
                BigMath.checkRunning()
                if (y1.signum() == 0) return evaluator.approx(x1)
                if (y0.compareTo(y1) == 0) return@repeat
                val step = y1.multiply(x1 - x0, mc).divide(y1 - y0, mc)
                x0 = x1
                y0 = y1
                x1 = x1.subtract(step, mc)
                if (abs(x1.toDouble() - start) > 1e-3 * max(1.0, abs(start))) return null
                y1 = f(x1)
                if (step.abs() <= x1.abs().movePointLeft(evaluator.digits + 4)) return evaluator.approx(x1)
            }
            // Places where the graph only touches the axis converge slowly
            return if (abs(y1.toDouble()) < 1e-12) evaluator.approx(x1.round(MathContext(8))) else null
        } catch (e: MathError) {
            if (e.reason == MathError.Reason.TOO_SLOW) throw e
            return null
        }
    }

    // ---- Polynomials

    /** All solutions of the polynomial with these factors of 1, x, x^2, ... The real ones come first, in order. */
    fun polynomial(coefficients: List<Rational>): List<Root> {
        var rest = coefficients.dropLastWhile { it.isZero }
        if (rest.size < 2) return emptyList()
        rest = squareFree(rest)

        val real = ArrayList<Num>()
        val complex = ArrayList<Root>()
        if (rest[0].isZero) { real += Num.ZERO; rest = rest.drop(1) }

        // Whole factors, then every fraction that is a solution has a bottom that divides the last one
        val common = rest.fold(BigInteger.ONE) { all, c -> all * c.den / all.gcd(c.den) }
        val last = rest.last().num * common / rest.last().den
        for (z in if (rest.size > 3) numericRoots(rest) else emptyList()) {
            if (rest.size < 4) break
            if (abs(z.second) > 1e-6 * max(1.0, abs(z.first)) || abs(z.first) > 1e12) continue
            val top = (BigDecimal(z.first) * BigDecimal(last)).setScale(0, java.math.RoundingMode.HALF_EVEN).toBigInteger()
            val candidate = Rational.of(top, last)
            if (Univariate.valueAt(rest, candidate).isZero) {
                real += Num.Exact(candidate)
                rest = Univariate.divide(rest, listOf(-candidate, Rational.ONE)).first
            }
        }

        when (rest.size) {
            1 -> Unit
            2 -> real += Num.Exact(-rest[0] / rest[1])
            3 -> quadratic(rest, real, complex)
            else -> for ((re, im) in numericRoots(rest)) {
                if (abs(im) <= 1e-9 * max(1.0, abs(re))) real += newton(rest, re)
                else complex += Root(evaluator.approx(BigDecimal(re).round(MathContext(13))), evaluator.approx(BigDecimal(im).round(MathContext(13))))
            }
        }
        return real.sortedWith { a, b -> evaluator.compare(a, b) }.map { Root(it) } + complex
    }

    private fun quadratic(c: List<Rational>, real: MutableList<Num>, complex: MutableList<Root>) {
        val two = Rational.of(2)
        val middle = Num.Exact(-c[1] / (c[2] * two))
        val inside = c[1] * c[1] - Rational.of(4) * c[2] * c[0]
        val width = evaluator.divide(evaluator.sqrt(Num.Exact(inside.abs())), Num.Exact((c[2] * two).abs()))
        when {
            inside.isZero -> real += middle
            inside.sign > 0 -> { real += evaluator.subtract(middle, width); real += evaluator.add(middle, width) }
            else -> { complex += Root(middle, width); complex += Root(middle, evaluator.negate(width)) }
        }
    }

    // Every solution only once
    private fun squareFree(c: List<Rational>): List<Rational> {
        val common = Univariate.gcd(c, Univariate.derivative(c))
        return if (common.size < 2) c else Univariate.divide(c, common).first
    }

    // The method of Durand and Kerner for all solutions at once
    private fun numericRoots(c: List<Rational>): List<Pair<Double, Double>> {
        val n = c.size - 1
        val top = c.last()
        val a = c.map { (it / top).toDouble() }
        // x = r t brings the solutions close to 1
        val r = (0 until n).maxOf { i -> Math.pow(abs(a[i]), 1.0 / (n - i)) }.let { if (it == 0.0 || !it.isFinite()) 1.0 else it }
        val s = DoubleArray(n + 1) { a[it] * Math.pow(r, (it - n).toDouble()) }
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        for (i in 0 until n) { val angle = 2 * Math.PI * i / n + 0.4; re[i] = 0.9 * Math.cos(angle); im[i] = 0.9 * Math.sin(angle) }
        repeat(2000) {
            var moved = 0.0
            for (i in 0 until n) {
                var pr = 1.0
                var pi = 0.0
                for (k in n - 1 downTo 0) { val t = pr * re[i] - pi * im[i] + s[k]; pi = pr * im[i] + pi * re[i]; pr = t }
                var qr = 1.0
                var qi = 0.0
                for (k in 0 until n) if (k != i) {
                    val dr = re[i] - re[k]
                    val di = im[i] - im[k]
                    val t = qr * dr - qi * di
                    qi = qr * di + qi * dr
                    qr = t
                }
                val size = qr * qr + qi * qi
                if (size == 0.0) { re[i] += 1e-6; continue }
                val dr = (pr * qr + pi * qi) / size
                val di = (pi * qr - pr * qi) / size
                re[i] -= dr
                im[i] -= di
                moved = max(moved, sqrt(dr * dr + di * di))
            }
            if (moved < 1e-15) return List(n) { Pair(re[it] * r, im[it] * r) }
        }
        return List(n) { Pair(re[it] * r, im[it] * r) }
    }

    private fun newton(c: List<Rational>, start: Double): Num {
        val mc = evaluator.math.mc
        val a = c.map { it.round(mc) }
        val b = Univariate.derivative(c).map { it.round(mc) }
        fun value(p: List<BigDecimal>, x: BigDecimal) = p.foldRight(ZERO) { k, sum -> sum.multiply(x, mc).add(k, mc) }
        var x = BigDecimal(start)
        repeat(60) {
            val slope = value(b, x)
            if (slope.signum() == 0) return evaluator.approx(x)
            val step = value(a, x).divide(slope, mc)
            x = x.subtract(step, mc)
            if (step.abs() <= x.abs().movePointLeft(evaluator.digits + 4)) return evaluator.approx(x)
        }
        return evaluator.approx(x)
    }

    companion object {
        /** An equation as an expression that is zero when it is true. */
        fun asZero(node: Node): Node = if (node is Node.Binary && node.op == Op.EQUAL) Node.Binary(Op.SUBTRACT, node.left, node.right) else node
    }
}
