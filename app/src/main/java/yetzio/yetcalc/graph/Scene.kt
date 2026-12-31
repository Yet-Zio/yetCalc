package yetzio.yetcalc.graph

import yetzio.yetcalc.engine.Library
import yetzio.yetcalc.engine.MathError
import kotlin.math.abs
import kotlin.math.max

/** What has to be drawn. The size is in dp. */
class SceneRequest(val graph: Graph, val width: Int, val height: Int, val selected: Int?)

/** The places of a [Plot.Region] in rows of [columns] squares, from the top left. */
class Mask(val columns: Int, val rows: Int, val inside: BooleanArray)

class Curve(val line: GraphLine, val plot: Plot, val parts: List<Line>, val mask: Mask?)

/** The finished drawing of a [view], which is larger than the screen so that it can be moved. */
class Scene(val view: Viewport, val results: Map<Int, PlotResult>, val curves: List<Curve>, val selected: Int?, val points: List<SpecialPoint>)

/** Prepares drawings away from the main thread. Everything that did not change is used again. */
class SceneMaker(@Volatile var library: Library = Library()) {
    private var lastTexts: List<Any>? = null
    private var lastResults: List<PlotResult> = emptyList()
    private var lastView: List<Any>? = null
    private var lastCurves: Map<PlotResult, Curve> = emptyMap()

    fun make(request: SceneRequest, isCancelled: () -> Boolean): Scene? {
        val graph = request.graph
        val options = graph.options
        val texts = listOf(graph.lines.map { it.text }, graph.sliders.mapValues { it.value.value }, options.degrees, library)
        if (texts != lastTexts) {
            val filled = graph.lines.filter { it.text.isNotBlank() }
            val read = PlotReader(options.degrees, library).read(filled.map { it.text }, graph.sliders.mapValues { it.value.value }).iterator()
            lastResults = graph.lines.map { if (it.text.isBlank()) PlotResult(null) else read.next() }
            lastTexts = texts
        }
        if (isCancelled()) return null

        val view = graph.camera.view(request.width.toDouble(), request.height.toDouble()).widened(MARGIN)
        val columns = (request.width * (1 + 2 * MARGIN)).toInt()
        val rows = (request.height * (1 + 2 * MARGIN)).toInt()
        val place = listOf(view, columns, rows)
        val known = if (place == lastView) lastCurves else emptyMap()
        val sampler = Sampler(view, columns, rows, options.degrees, isCancelled)

        val curves = LinkedHashMap<PlotResult, Curve>()
        graph.lines.forEachIndexed { i, line ->
            val result = lastResults[i]
            val plot = result.plot
            if (!line.isShown || plot == null || plot is Plot.Value) return@forEachIndexed
            if (isCancelled()) return null
            val old = known[result]
            curves[result] = try {
                Curve(line, plot, old?.parts ?: sampler.lines(plot), if (plot is Plot.Region) old?.mask ?: mask(plot, view, columns, rows, isCancelled) else null)
            } catch (_: MathError) {
                Curve(line, plot, emptyList(), null)
            }
        }
        if (isCancelled()) return null
        lastView = place
        lastCurves = curves

        val ids = graph.lines.map { it.id }.zip(lastResults).toMap()
        val chosen = curves.values.find { it.line.id == request.selected }
        val points = if (chosen == null || !options.points) emptyList() else points(chosen, curves.values, graph.camera.view(request.width.toDouble(), request.height.toDouble()), options.degrees)
        return Scene(view, ids, curves.values.toList(), request.selected, points)
    }

    private fun points(chosen: Curve, all: Collection<Curve>, view: Viewport, degrees: Boolean): List<SpecialPoint> {
        val plot = chosen.plot as? Plot.OfX ?: return emptyList()
        val analyzer = Analyzer(view.left, view.right, degrees)
        return try {
            val crossings = all.filter { it !== chosen }.mapNotNull { it.plot as? Plot.OfX }.flatMap { analyzer.intersections(plot.f, it.f) }
            val own = analyzer.points(plot.f).filter { p -> crossings.none { abs(it.x - p.x) < view.width * 1e-6 } }
            (crossings + own).filter { it.y in view.bottom - view.height..view.top + view.height }
        } catch (_: MathError) {
            emptyList()
        }
    }

    private fun mask(plot: Plot.Region, view: Viewport, width: Int, height: Int, isCancelled: () -> Boolean): Mask? {
        val columns = max(width / CELL, 1)
        val rows = max(height / CELL, 1)
        val inside = BooleanArray(columns * rows)
        for (row in 0 until rows) {
            if (isCancelled()) return null
            val y = view.top - view.height * (row + 0.5) / rows
            for (column in 0 until columns) inside[row * columns + column] = plot.f(view.left + view.width * (column + 0.5) / columns, y) > 0
        }
        return Mask(columns, rows, inside)
    }

    companion object {
        /** How much is drawn on each side of the screen. */
        const val MARGIN = 0.4
        private const val CELL = 3
    }
}
