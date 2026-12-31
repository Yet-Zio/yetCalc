package yetzio.yetcalc.graph

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** The visible part of the plane. */
data class Viewport(val left: Double, val right: Double, val bottom: Double, val top: Double) {
    val width get() = right - left
    val height get() = top - bottom

    fun widened(part: Double) = Viewport(left - width * part, right + width * part, bottom - height * part, top + height * part)

    companion object {
        /** The width and height that can still be drawn without rounding errors. */
        const val MIN_SIZE = 1e-10
        const val MAX_SIZE = 1e12
    }
}

/** A connected line as x, y, x, y, ... */
typealias Line = DoubleArray

/** Turns plots into lines. The [columns] and [rows] are how many places fit on the screen. */
class Sampler(private val view: Viewport, private val columns: Int, private val rows: Int, private val degrees: Boolean, private val isCancelled: () -> Boolean = { false }) {
    private val pixelX = view.width / columns
    private val pixelY = view.height / rows

    fun lines(plot: Plot): List<Line> = when (plot) {
        is Plot.OfX -> ofX(plot.f)
        is Plot.OfY -> Sampler(Viewport(view.bottom, view.top, view.left, view.right), rows, columns, degrees, isCancelled).ofX(plot.f)
            .map { line -> DoubleArray(line.size) { line[it xor 1] } }
        is Plot.Polar -> {
            val turn = if (degrees) 360.0 else 2 * Math.PI
            // Enough turns for roses and spirals
            curve(0.0, turn * 12, 12 * 720) { angle ->
                val radians = if (degrees) Math.toRadians(angle) else angle
                val r = plot.f(angle)
                Pair(r * cos(radians), r * sin(radians))
            }
        }
        is Plot.Parametric -> {
            val end = if (degrees) 360.0 else 2 * Math.PI
            curve(-end, end * 2, 6000) { t -> Pair(plot.x(t), plot.y(t)) }
        }
        is Plot.Implicit -> contour(plot.f)
        is Plot.Region -> contour(plot.f)
        is Plot.Points, is Plot.Value -> emptyList()
    }

    private class Builder {
        val lines = ArrayList<Line>()
        private var points = DoubleArray(256)
        private var size = 0

        fun add(x: Double, y: Double) {
            if (size + 2 > points.size) points = points.copyOf(points.size * 2)
            points[size++] = x
            points[size++] = y
        }

        fun end() {
            if (size >= 4) lines += points.copyOf(size)
            size = 0
        }
    }

    private fun ofX(f: (Double) -> Double): List<Line> {
        val out = Builder()
        val limit = view.height * 50
        val middle = (view.top + view.bottom) / 2
        fun shown(y: Double) = (y - middle).coerceIn(-limit, limit) + middle

        var x0 = view.left
        var y0 = f(x0)
        if (y0.isFinite()) out.add(x0, shown(y0))
        for (i in 1..columns) {
            if (i % 64 == 0 && isCancelled()) return emptyList()
            val x1 = view.left + pixelX * i
            val y1 = f(x1)
            when {
                y0.isFinite() && y1.isFinite() -> between(f, x0, y0, x1, y1, 0, out, ::shown)
                // The curve starts or ends somewhere in between
                y0.isFinite() -> { edge(f, x0, x1)?.let { (x, y) -> out.add(x, shown(y)) }; out.end() }
                y1.isFinite() -> { out.end(); edge(f, x1, x0)?.let { (x, y) -> out.add(x, shown(y)) }; out.add(x1, shown(y1)) }
            }
            x0 = x1
            y0 = y1
        }
        out.end()
        return out.lines
    }

    private fun edge(f: (Double) -> Double, good: Double, bad: Double): Pair<Double, Double>? {
        var a = good
        var b = bad
        repeat(24) { val m = (a + b) / 2; if (f(m).isFinite()) a = m else b = m }
        return f(a).takeIf { it.isFinite() }?.let { Pair(a, it) }
    }

    private fun between(f: (Double) -> Double, x0: Double, y0: Double, x1: Double, y1: Double, depth: Int, out: Builder, shown: (Double) -> Double) {
        val m = (x0 + x1) / 2
        val y = f(m)
        val isOutside = min(y0, y1) > view.top + view.height && y > view.top || max(y0, y1) < view.bottom - view.height && y < view.bottom
        if (depth == 0 && abs(y1 - y0) < pixelY * 4 && y.isFinite() && abs(y - (y0 + y1) / 2) < pixelY / 2 || isOutside) {
            out.add(x1, shown(y1))
            return
        }
        if (depth < 7) {
            if (y.isFinite()) {
                if (depth > 0 && abs(y1 - y0) < pixelY * 2 && abs(y - (y0 + y1) / 2) < pixelY / 2) { out.add(x1, shown(y1)); return }
                between(f, x0, y0, m, y, depth + 1, out, shown)
                between(f, m, y, x1, y1, depth + 1, out, shown)
            } else {
                out.end()
                out.add(x1, shown(y1))
            }
            return
        }
        // After many halvings, a large step can only be a jump
        if (abs(y1 - y0) > view.height * 0.02 && !isSteep(f, x0, y0, x1, y1)) {
            // Lines that go up or down without an end are drawn to the border
            if (abs(y0 - y1) > view.height) {
                if (y0 > view.top || y0 < view.bottom) out.add(x0, if (y0 > view.top) shown(view.top + view.height) else shown(view.bottom - view.height))
                out.end()
                if (y1 > view.top || y1 < view.bottom) out.add(x1, if (y1 > view.top) shown(view.top + view.height) else shown(view.bottom - view.height))
            } else out.end()
        }
        out.add(x1, shown(y1))
    }

    // A steep curve has its middle value close to the middle, a jump has it at one of the ends
    private fun isSteep(f: (Double) -> Double, x0: Double, y0: Double, x1: Double, y1: Double): Boolean {
        var a = x0
        var b = x1
        var ya = y0
        var yb = y1
        repeat(12) {
            val m = (a + b) / 2
            val y = f(m)
            if (!y.isFinite() || y < min(ya, yb) || y > max(ya, yb)) return false
            if (abs(y - ya) > abs(y - yb)) { b = m; yb = y } else { a = m; ya = y }
        }
        return abs(yb - ya) < abs(y1 - y0) / 4
    }

    private fun curve(from: Double, to: Double, steps: Int, at: (Double) -> Pair<Double, Double>): List<Line> {
        val out = Builder()
        var before: Pair<Double, Double>? = null
        for (i in 0..steps) {
            if (i % 256 == 0 && isCancelled()) return emptyList()
            val (x, y) = at(from + (to - from) * i / steps)
            if (!x.isFinite() || !y.isFinite()) {
                out.end()
                before = null
                continue
            }
            val last = before
            if (last != null && (abs(x - last.first) > view.width * 2 || abs(y - last.second) > view.height * 2)) out.end()
            out.add(x, y)
            before = Pair(x, y)
        }
        out.end()
        return out.lines
    }

    // Follows the places where the sign changes, in small squares
    private fun contour(f: (Double, Double) -> Double): List<Line> {
        val cell = 3
        val nx = max(columns / cell, 8)
        val ny = max(rows / cell, 8)
        val dx = view.width / nx
        val dy = view.height / ny
        val lines = ArrayList<Line>()
        // Curves that lie on whole numbers would be missed or doubled without a small shift
        val left = view.left - dx * 0.137
        val bottom = view.bottom - dy * 0.173

        var below = DoubleArray(nx + 2) { f(left + it * dx, bottom) }
        for (j in 0..ny) {
            if (isCancelled()) return emptyList()
            val y0 = bottom + j * dy
            val y1 = y0 + dy
            val above = DoubleArray(nx + 2) { f(left + it * dx, y1) }
            for (i in 0..nx) {
                val x0 = left + i * dx
                val x1 = x0 + dx
                val a = below[i]
                val b = below[i + 1]
                val c = above[i + 1]
                val d = above[i]
                if (!(a.isFinite() && b.isFinite() && c.isFinite() && d.isFinite())) continue
                if (a < 0 == b < 0 && b < 0 == c < 0 && c < 0 == d < 0) continue

                val points = ArrayList<Double>(8)
                fun cross(xa: Double, ya: Double, va: Double, xb: Double, yb: Double, vb: Double) {
                    if (va < 0 == vb < 0) return
                    var p = 0.0
                    var q = 1.0
                    var vp = va
                    repeat(5) {
                        val m = (p + q) / 2
                        val v = f(xa + (xb - xa) * m, ya + (yb - ya) * m)
                        if (v < 0 == vp < 0) { p = m; vp = v } else q = m
                    }
                    // Next to a pole, the values get larger instead of smaller
                    if (abs(vp) > max(abs(va), abs(vb)) * 1.01) return
                    val m = (p + q) / 2
                    points += xa + (xb - xa) * m
                    points += ya + (yb - ya) * m
                }
                cross(x0, y0, a, x1, y0, b)
                cross(x1, y0, b, x1, y1, c)
                cross(x1, y1, c, x0, y1, d)
                cross(x0, y1, d, x0, y0, a)
                for (k in 0 until points.size / 4) lines += doubleArrayOf(points[k * 4], points[k * 4 + 1], points[k * 4 + 2], points[k * 4 + 3])
            }
            below = above
        }
        return lines
    }

    companion object {
        /** The distance between the lines of the grid, so that about [count] fit in [size]. 1, 2 or 5 times a power of ten. */
        fun gridStep(size: Double, count: Int): Double {
            val rough = size / max(count, 1)
            val power = 10.0.pow(floor(log10(rough)))
            return power * when {
                rough / power < 1.5 -> 1.0
                rough / power < 3.5 -> 2.0
                rough / power < 7.5 -> 5.0
                else -> 10.0
            }
        }

        fun ticks(from: Double, to: Double, step: Double): List<Double> {
            val first = ceil(from / step)
            val count = (floor(to / step) - first).toInt()
            return if (count > 1000) emptyList() else (0..count).map { (first + it) * step }
        }
    }
}
