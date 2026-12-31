package yetzio.yetcalc.graph

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/** A curve through points: the [text] of a line and how well it fits, where 1 is perfect. */
class Fitted(val text: String, val quality: Double)

/** Finds the curves with the smallest squares. */
object Fit {
    fun polynomial(points: List<Pair<Double, Double>>, degree: Int): Fitted? {
        if (points.map { it.first }.distinct().size <= degree) return null
        // Numbers around 0 keep the equations solvable
        val middle = points.sumOf { it.first } / points.size
        val size = points.maxOf { abs(it.first - middle) }.takeIf { it > 0 } ?: 1.0
        val rows = Array(degree + 1) { i ->
            DoubleArray(degree + 2) { j ->
                points.sumOf { (x, y) -> ((x - middle) / size).pow(i) * (if (j <= degree) ((x - middle) / size).pow(j) else y) }
            }
        }
        val scaled = solve(rows) ?: return null
        // Back to powers of x
        val result = DoubleArray(degree + 1)
        for (k in 0..degree) {
            var binomial = 1.0
            for (j in 0..k) {
                result[k - j] += scaled[k] / size.pow(k) * binomial * (-middle).pow(j)
                binomial = binomial * (k - j) / (j + 1)
            }
        }
        // Parts that change nothing are rounding errors
        val far = points.maxOf { abs(it.first) }
        val largest = points.maxOf { abs(it.second) }
        val text = StringBuilder()
        for (power in degree downTo 0) {
            val number = result[power]
            if (abs(number) * far.pow(power) <= largest * 1e-9) continue
            val shown = write(abs(number))
            text.append(if (number < 0) "-" else if (text.isEmpty()) "" else "+")
            text.append(if (shown == "1" && power > 0) "" else shown)
            if (power > 0) text.append("x")
            if (power > 1) text.append("^").append(power)
        }
        return Fitted("y=" + text.ifEmpty { "0" }, quality(points) { x -> result.foldIndexed(0.0) { i, sum, c -> sum + c * x.pow(i) } })
    }

    /** a*b^x, only for points above the x axis. */
    fun exponential(points: List<Pair<Double, Double>>): Fitted? {
        if (points.any { it.second <= 0 }) return null
        val (a, b) = line(points.map { Pair(it.first, ln(it.second)) }) ?: return null
        return Fitted("y=${write(exp(a))}*${write(exp(b))}^x", quality(points) { exp(a + b * it) })
    }

    /** a*x^b, only for points right of the y axis and above the x axis. */
    fun power(points: List<Pair<Double, Double>>): Fitted? {
        if (points.any { it.first <= 0 || it.second <= 0 }) return null
        val (a, b) = line(points.map { Pair(ln(it.first), ln(it.second)) }) ?: return null
        return Fitted("y=${write(exp(a))}*x^${if (b < 0) "(${write(b)})" else write(b)}", quality(points) { exp(a) * it.pow(b) })
    }

    private fun line(points: List<Pair<Double, Double>>): Pair<Double, Double>? {
        val n = points.size
        val mx = points.sumOf { it.first } / n
        val my = points.sumOf { it.second } / n
        val square = points.sumOf { (it.first - mx).pow(2) }
        if (n < 2 || square == 0.0) return null
        val b = points.sumOf { (it.first - mx) * (it.second - my) } / square
        return Pair(my - b * mx, b)
    }

    private fun quality(points: List<Pair<Double, Double>>, f: (Double) -> Double): Double {
        val middle = points.sumOf { it.second } / points.size
        val all = points.sumOf { (it.second - middle).pow(2) }
        val rest = points.sumOf { (it.second - f(it.first)).pow(2) }
        return if (all == 0.0) (if (rest < 1e-18) 1.0 else 0.0) else 1 - rest / all
    }

    private fun solve(rows: Array<DoubleArray>): DoubleArray? {
        val n = rows.size
        for (i in 0 until n) {
            val best = (i until n).maxBy { abs(rows[it][i]) }
            if (abs(rows[best][i]) < 1e-12) return null
            rows[i] = rows[best].also { rows[best] = rows[i] }
            for (j in 0 until n) if (j != i) {
                val factor = rows[j][i] / rows[i][i]
                for (k in i..n) rows[j][k] -= factor * rows[i][k]
            }
        }
        return DoubleArray(n) { rows[it][n] / rows[it][it] }
    }

    // Scientific notation would be read as the constant e
    private fun write(value: Double) = BigDecimal(value).round(MathContext(6)).stripTrailingZeros().toPlainString()
}
