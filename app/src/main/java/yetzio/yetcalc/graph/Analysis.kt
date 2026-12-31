package yetzio.yetcalc.graph

import kotlin.math.abs
import kotlin.math.max

enum class PointKind { ZERO, Y_INTERCEPT, MINIMUM, MAXIMUM, INFLECTION, INTERSECTION }

data class SpecialPoint(val kind: PointKind, val x: Double, val y: Double)

enum class Symmetry { EVEN, ODD }

/** What can be said about a function between two places. */
class Analysis(
    val points: List<SpecialPoint>,
    val verticalAsymptotes: List<Double>,
    val horizontalAsymptotes: List<Double>,
    val symmetry: Symmetry?,
    val period: Double?,
    /** The lowest and highest value in the part that was looked at, null if there is no end. */
    val lowest: Double?,
    val highest: Double?
)

/** Looks at functions with numbers only, so it works for everything that can be drawn. */
class Analyzer(private val from: Double, private val to: Double, private val degrees: Boolean) {
    private val steps = 2000
    private val width = (to - from) / steps
    private fun x(i: Int) = from + width * i

    fun zeros(f: (Double) -> Double): List<Double> {
        val found = ArrayList<Double>()
        fun add(x: Double) { val c = clean(x, f); if (found.none { abs(it - c) < width / 100 }) found += c }
        val values = DoubleArray(steps + 1) { f(x(it)) }
        for (i in 0..steps) {
            val v = values[i]
            if (v == 0.0) {
                // A line that lies on the axis is not a point
                val isLine = values.getOrNull(i - 1) == 0.0 || values.getOrNull(i + 1) == 0.0
                if (!isLine) add(x(i))
                continue
            }
            if (i == 0) continue
            val before = values[i - 1]
            if (before.isFinite() && v.isFinite() && before != 0.0 && before < 0 != v < 0) bisect(f, x(i - 1), x(i))?.let(::add)
            else if (i < steps && abs(v) <= abs(before) && abs(v) <= abs(values[i + 1]) && values[i + 1].isFinite()) {
                val x = extremum({ abs(f(it)) }, x(i - 1), x(i + 1), 1)
                if (abs(f(x)) < 1e-9 * max(1.0, abs(before))) add(x)
            }
            if (found.size >= MAX_POINTS) break
        }
        return found
    }

    private fun bisect(f: (Double) -> Double, a0: Double, b0: Double): Double? {
        var a = a0
        var b = b0
        val start = max(abs(f(a)), abs(f(b)))
        val negative = f(a) < 0
        repeat(80) {
            val m = (a + b) / 2
            val v = f(m)
            if (v == 0.0) return m
            if (v.isNaN()) return null
            if (v < 0 == negative) a = m else b = m
        }
        return a.takeIf { minOf(abs(f(a)), abs(f(b))) <= start * 1e-3 + 1e-9 }
    }

    // The sign is 1 for a minimum and -1 for a maximum
    private fun extremum(f: (Double) -> Double, a0: Double, b0: Double, sign: Int): Double {
        var a = a0
        var b = b0
        repeat(80) {
            val c = a + (b - a) * 0.382
            val d = a + (b - a) * 0.618
            if (sign * f(c) < sign * f(d)) b = d else a = c
        }
        return (a + b) / 2
    }

    // Searching finds 1.0000000001 where 1 is meant
    private fun clean(x: Double, f: ((Double) -> Double)? = null): Double {
        val digits = 1e6
        val rounded = Math.rint(x * digits) / digits
        if (abs(rounded - x) > 1e-7 * max(1.0, abs(x))) return x
        return if (f == null || !f(rounded).isNaN()) rounded + 0.0 else x
    }

    fun extrema(f: (Double) -> Double): List<SpecialPoint> {
        val values = DoubleArray(steps + 1) { f(x(it)) }
        val found = ArrayList<SpecialPoint>()
        for (i in 1 until steps) {
            val (a, b, c) = Triple(values[i - 1], values[i], values[i + 1])
            if (!a.isFinite() || !b.isFinite() || !c.isFinite() || found.size >= MAX_POINTS) continue
            // Differences that are only rounding errors
            val noise = 1e-13 * max(1.0, abs(b))
            val sign = if (b <= a && b <= c && a - b + c - b > noise) 1 else if (b >= a && b >= c && b - a + b - c > noise) -1 else continue
            val x = extremum(f, x(i - 1), x(i + 1), sign)
            val y = f(x)
            // Next to a pole the value has no end
            if (!y.isFinite() || abs(y - b) > 10 * (abs(a - b) + abs(c - b)) + noise) continue
            // The search is only exact to half of the digits
            val cleanX = clean(x).let { if (abs(f(it) - y) <= 1e-9 * max(1.0, abs(y))) it else x }
            if (found.lastOrNull()?.let { abs(it.x - cleanX) < width * 1.5 } != true) {
                found += SpecialPoint(if (sign > 0) PointKind.MINIMUM else PointKind.MAXIMUM, cleanX, clean(f(cleanX)))
            }
        }
        return found
    }

    private fun inflections(f: (Double) -> Double): List<SpecialPoint> {
        val h = width * 2
        fun second(x: Double) = (f(x - h) - 2 * f(x) + f(x + h)) / (h * h)
        val typical = (0..200).map { abs(second(from + (to - from) * it / 200)) }.filter { it.isFinite() }.sorted().let { if (it.isEmpty()) return emptyList() else it[it.size / 2] }
        val found = ArrayList<SpecialPoint>()
        for (i in 2 until steps - 2) {
            val a = second(x(i))
            val b = second(x(i + 1))
            if (!a.isFinite() || !b.isFinite() || a < 0 == b < 0 || a == 0.0 && b == 0.0) continue
            // Only a real change of direction counts, not rounding errors or a corner
            if (max(abs(second(x(i) - 20 * width)), abs(second(x(i) + 20 * width))) < typical * 1e-4 || max(abs(a), abs(b)) > typical * 20) continue
            val x = clean(bisect(::second, x(i), x(i + 1)) ?: continue).let { if (abs(it - Math.rint(it)) < 1e-4) Math.rint(it) + 0.0 else it }
            if (f(x).isFinite() && found.none { abs(it.x - x) < width * 4 }) found += SpecialPoint(PointKind.INFLECTION, x, clean(f(x)))
            if (found.size >= MAX_POINTS) break
        }
        return found
    }

    /** The points that are marked on the graph. */
    fun points(f: (Double) -> Double): List<SpecialPoint> {
        val zeros = zeros(f).map { SpecialPoint(PointKind.ZERO, it, 0.0) }
        val start = if (0.0 in from..to) f(0.0).takeIf { it.isFinite() }?.let { SpecialPoint(PointKind.Y_INTERCEPT, 0.0, clean(it)) } else null
        return zeros + listOfNotNull(start.takeIf { p -> p != null && zeros.none { it.x == 0.0 } }) + extrema(f)
    }

    fun intersections(f: (Double) -> Double, g: (Double) -> Double) =
        zeros { f(it) - g(it) }.map { SpecialPoint(PointKind.INTERSECTION, it, clean(f(it))) }

    fun analyze(f: (Double) -> Double): Analysis {
        val points = points(f) + inflections(f)
        val values = (0..steps).map { f(x(it)) }.filter { it.isFinite() }
        val poles = poles(f)
        val extremes = points.filter { it.kind == PointKind.MINIMUM || it.kind == PointKind.MAXIMUM }.map { it.y }
        val far = listOf(-1.0, 1.0).mapNotNull { sign -> limit(f, sign) }.distinct()
        val end = if (degrees) 1e4 else 1e3
        val outside = listOf(f(-end), f(end), f(-10 * end), f(10 * end)).filter { it.isFinite() }
        val all = values + extremes + outside
        val isOpen = poles.isNotEmpty()
        // Without an end, the values far outside are much further away than everything in view
        val low = all.minOrNull()
        val high = all.maxOrNull()
        val inner = extremes + far
        return Analysis(
            points, poles, far, symmetry(f), period(f),
            low?.takeIf { !isOpen && inner.any { e -> abs(e - it) <= 1e-6 * max(1.0, abs(it)) } }?.let(::clean),
            high?.takeIf { !isOpen && inner.any { e -> abs(e - it) <= 1e-6 * max(1.0, abs(it)) } }?.let(::clean)
        )
    }

    private fun poles(f: (Double) -> Double): List<Double> {
        val found = ArrayList<Double>()
        for (i in 0 until steps) {
            val a = f(x(i))
            val b = f(x(i + 1))
            // The larger end is followed as long as it gets larger
            var p = x(i)
            var q = x(i + 1)
            val start = max(abs(a), abs(b)).takeIf { it.isFinite() } ?: if (a.isFinite()) abs(a) else if (b.isFinite()) abs(b) else continue
            if (a.isFinite() && b.isFinite() && a < 0 == b < 0 && start < 50 * (abs(f(x(i - 1))).takeIf { it.isFinite() } ?: 0.0) + 1) {
                val next = f(x(i + 2))
                val before = f(x(i - 1))
                if (next.isFinite() && before.isFinite() && abs(b) <= abs(next) + abs(before)) continue
            }
            repeat(60) {
                val m = (p + q) / 2
                val left = abs(f((p + m) / 2)).let { if (it.isNaN()) 0.0 else it }
                val right = abs(f((m + q) / 2)).let { if (it.isNaN()) 0.0 else it }
                if (left > right) q = m else p = m
            }
            val top = max(abs(f(p)).let { if (it.isNaN()) 0.0 else it }, abs(f(q)).let { if (it.isNaN()) 0.0 else it })
            if (top > 1e6 * max(1.0, start) || top > 20 && top > start * 3 && isLogarithmic(f, p)) {
                val x = clean((p + q) / 2)
                if (found.none { abs(it - x) < width }) found += x
            }
            if (found.size >= MAX_POINTS) break
        }
        return found
    }

    // ln(x) reaches infinity very slowly
    private fun isLogarithmic(f: (Double) -> Double, x: Double): Boolean {
        fun near(d: Double) = listOf(f(x - d), f(x + d)).filter { it.isFinite() }.maxOfOrNull { abs(it) } ?: 0.0
        val a = near(width * 1e-3)
        val b = near(width * 1e-6)
        val c = near(width * 1e-9)
        return b - a > 1 && c - b > (b - a) * 0.8
    }

    private fun limit(f: (Double) -> Double, sign: Double): Double? {
        val values = listOf(1e5, 1e6, 1e7, 1.7e7).map { f(sign * it) }
        if (values.any { !it.isFinite() }) return null
        val last = values.last()
        val isSame = abs(values[1] - last) < 1e-3 * max(1.0, abs(last)) && abs(values[2] - last) <= max(abs(values[1] - last), 1e-9)
        // A constant function is no asymptote of itself
        if (!isSame || (0..20).all { f(from + (to - from) * it / 20) == last }) return null
        val rounded = Math.rint(last * 1e4) / 1e4
        return if (abs(rounded - last) < 2e-5) rounded + 0.0 else last
    }

    private fun symmetry(f: (Double) -> Double): Symmetry? {
        val places = (1..40).map { it * max(abs(from), abs(to)) / 41 }
        val pairs = places.map { Pair(f(it), f(-it)) }
        val good = pairs.filter { it.first.isFinite() && it.second.isFinite() }
        if (good.size < 5 || pairs.any { it.first.isFinite() != it.second.isFinite() }) return null
        fun same(a: Double, b: Double) = abs(a - b) <= 1e-9 * max(1.0, abs(a))
        if (good.all { abs(it.first) < 1e-12 && abs(it.second) < 1e-12 }) return null
        return when {
            good.all { same(it.first, it.second) } -> Symmetry.EVEN
            good.all { same(it.first, -it.second) } -> Symmetry.ODD
            else -> null
        }
    }

    private fun period(f: (Double) -> Double): Double? {
        val turn = if (degrees) 360.0 else 2 * Math.PI
        val places = (0..30).map { from + (to - from) * it / 31.3 }.filter { f(it).isFinite() }
        if (places.size < 10 || places.all { abs(f(it) - f(places[0])) < 1e-9 }) return null
        fun fits(p: Double) = places.all { x -> f(x + p).let { it.isFinite() && abs(it - f(x)) <= 1e-7 * max(1.0, abs(it)) } }
        // The shortest one is found first
        val turns = (12 downTo 1).map { turn / it } + (3..24 step 1).map { turn * it / 2 }
        val whole = (12 downTo 1).map { 1.0 / it } + (2..12).map { it.toDouble() }
        return (turns + whole).filter { it > 0 }.sorted().firstOrNull(::fits)
    }

    private companion object {
        const val MAX_POINTS = 60
    }
}
