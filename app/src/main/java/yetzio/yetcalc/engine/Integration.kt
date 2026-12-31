package yetzio.yetcalc.engine

import java.math.BigDecimal
import java.math.BigDecimal.ONE
import java.math.BigDecimal.ZERO
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.max

/**
 * Integrals with the tanh-sinh method, which is exact to many digits for smooth functions, also if they have no value at the
 * ends. Other functions are split into parts, and the result only has the digits that are certain.
 */
internal class Integration(private val evaluator: Evaluator) {
    private val digits = evaluator.digits + 2
    private val math = BigMath(digits + 8)
    private val mc = math.mc
    private val half = BigDecimal("0.5")

    private class Result(val value: BigDecimal, val error: Double)

    fun integrate(from: Bound, to: Bound, f: (BigDecimal) -> BigDecimal): Num {
        if (from.value != null && to.value != null) {
            val order = from.value.compareTo(to.value)
            if (order == 0) return Num.ZERO
            if (order > 0) return evaluator.negate(integrate(to, from, f))
        } else if (from.infinity > 0 || to.infinity < 0) {
            if (from.infinity == to.infinity) return Num.ZERO
            return evaluator.negate(integrate(to, from, f))
        }

        var result = quadrature(from, to, f)
        if (result.error > accuracy(result.value) && from.value != null && to.value != null) result = split(from.value, to.value, f, 0)
        if (result.error > max(abs(result.value.toDouble()), 1.0) * 1e-5) undefined()

        val scale = max(abs(result.value.toDouble()), 1e-300)
        val certain = if (result.error == 0.0) digits else (-kotlin.math.log10(result.error / scale)).toInt().coerceIn(5, digits)
        if (abs(result.value.toDouble()) < result.error * 10) return Num.ZERO
        return evaluator.approx(result.value.round(MathContext(certain)))
    }

    private fun accuracy(value: BigDecimal) = max(abs(value.toDouble()), 1e-20) * Math.pow(10.0, -digits.toDouble() + 1)

    private fun split(from: BigDecimal, to: BigDecimal, f: (BigDecimal) -> BigDecimal, depth: Int): Result {
        val whole = quadrature(Bound(from, 0), Bound(to, 0), f, if (depth == 0) 5 else 4)
        if (depth >= 28 || whole.error <= max(abs(whole.value.toDouble()), 1e-6) * 1e-14) return whole
        val middle = from.add(to).multiply(half, mc)
        val a = split(from, middle, f, depth + 1)
        val b = split(middle, to, f, depth + 1)
        return Result(a.value + b.value, a.error + b.error)
    }

    // Places and weights are the same for every integral with this many digits
    private class Node(val gap: BigDecimal, val weight: BigDecimal)

    private fun nodes(level: Int): List<Node> = synchronized(cache) {
        cache.getOrPut(Pair(digits, level)) {
            val h = ONE.divide(BigDecimal(1 shl level))
            val halfPi = math.pi.multiply(half, mc)
            val nodes = ArrayList<Node>()
            var k = if (level == 0) 0 else 1
            while (true) {
                val t = h * BigDecimal(k)
                val u = halfPi.multiply(math.sinh(t), mc)
                val cosh = math.cosh(u)
                // 1 - tanh(u) without losing digits
                val gap = ONE.divide(math.exp(u).multiply(cosh, mc), mc)
                val weight = halfPi.multiply(math.cosh(t), mc).divide(cosh.multiply(cosh, mc), mc)
                if (weight < ONE.movePointLeft(digits * 2)) break
                nodes += Node(gap, weight)
                k += if (level == 0) 1 else 2
            }
            nodes
        }
    }

    private fun quadrature(from: Bound, to: Bound, f: (BigDecimal) -> BigDecimal, maxLevel: Int = 8): Result {
        var failures = 0
        // The function on the range -1 to 1, where [gap] is the distance to the end on the side of [sign]
        val g: (Int, BigDecimal) -> BigDecimal = when {
            from.value != null && to.value != null -> {
                val halfWidth = to.value.subtract(from.value).multiply(half, mc);
                { sign, gap ->
                    val x = if (sign < 0) from.value.add(halfWidth.multiply(gap, mc)) else to.value.subtract(halfWidth.multiply(gap, mc))
                    f(x).multiply(halfWidth, mc)
                }
            }
            from.value == null && to.value == null -> { sign, gap ->
                // x = s / (1 - s^2)
                val s = (ONE - gap).multiply(BigDecimal(sign))
                val rest = gap.multiply(BigDecimal(2) - gap, mc)
                f(s.divide(rest, mc)).multiply(ONE + s * s).divide(rest.multiply(rest, mc), mc)
            }
            else -> { sign, gap ->
                // x = end + (1 + s) / (1 - s)
                val near = if (sign < 0) gap else BigDecimal(2) - gap
                val far = BigDecimal(2) - near
                val distance = near.divide(far, mc)
                val x = if (from.value != null) from.value + distance else to.value!! - distance
                f(x).multiply(BigDecimal(2)).divide(far.multiply(far, mc), mc)
            }
        }
        fun value(sign: Int, gap: BigDecimal): BigDecimal = try {
            g(sign, gap)
        } catch (e: MathError) {
            // The function may have no value at a few places, like at the ends
            if (e.reason == MathError.Reason.INVALID || e.reason == MathError.Reason.TOO_SLOW || ++failures > 6) throw e
            ZERO
        }

        var sum = ZERO
        var last: BigDecimal? = null
        var error = Double.MAX_VALUE
        for (level in 0..maxLevel) {
            for (node in nodes(level)) {
                BigMath.checkRunning()
                if (node.gap.compareTo(ONE) == 0) sum += value(1, node.gap).multiply(node.weight, mc)
                else sum = sum.add(value(1, node.gap).add(value(-1, node.gap)).multiply(node.weight, mc), mc)
            }
            val total = sum.divide(BigDecimal(1 shl level), mc)
            if (last != null) {
                error = total.subtract(last).abs().toDouble()
                if (level > 2 && error <= accuracy(total)) return Result(total, error)
            }
            last = total
        }
        return Result(last!!, error)
    }

    private companion object {
        val cache = HashMap<Pair<Int, Int>, List<Node>>()
    }
}
