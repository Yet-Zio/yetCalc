package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yetzio.yetcalc.engine.MathError
import yetzio.yetcalc.graph.Analyzer
import yetzio.yetcalc.graph.Camera
import yetzio.yetcalc.graph.Fit
import yetzio.yetcalc.graph.GRAPH_EXAMPLES
import yetzio.yetcalc.graph.Graph
import yetzio.yetcalc.graph.GraphLine
import yetzio.yetcalc.graph.GraphOptions
import yetzio.yetcalc.graph.GraphSlider
import yetzio.yetcalc.graph.Labels
import yetzio.yetcalc.graph.LineStyle
import yetzio.yetcalc.graph.Plot
import yetzio.yetcalc.graph.PlotReader
import yetzio.yetcalc.graph.PointKind
import yetzio.yetcalc.graph.Sampler
import yetzio.yetcalc.graph.SavedGraph
import yetzio.yetcalc.graph.SceneMaker
import yetzio.yetcalc.graph.SceneRequest
import yetzio.yetcalc.graph.Symmetry
import yetzio.yetcalc.graph.Viewport
import yetzio.yetcalc.graph.formulaOf
import yetzio.yetcalc.graph.parseGraphs
import yetzio.yetcalc.graph.writeGraphs
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

class GraphTest {
    private val view = Viewport(-10.0, 10.0, -20.0, 20.0)

    private fun read(vararg lines: String, sliders: Map<String, Double> = emptyMap(), degrees: Boolean = false) = PlotReader(degrees).read(lines.toList(), sliders)
    private fun plot(text: String) = read(text)[0].let { it.plot ?: throw AssertionError("$text: ${it.error}") }
    private fun lines(text: String) = Sampler(view, 1000, 2000, false).lines(plot(text))
    private fun f(text: String) = (plot(text) as Plot.OfX).f
    private fun analyze(text: String, degrees: Boolean = false) =
        Analyzer(-10.0, 10.0, degrees).analyze((PlotReader(degrees).read(listOf(text), emptyMap())[0].plot as Plot.OfX).f)

    private fun points(text: String, kind: PointKind) = analyze(text).points.filter { it.kind == kind }.map { it.x }
    private fun near(expected: List<Double>, actual: List<Double>, error: Double = 1e-6) {
        assertEquals("$expected $actual", expected.size, actual.size)
        expected.zip(actual).forEach { (a, b) -> assertEquals(a, b, error) }
    }

    @Test
    fun linesAreRecognized() {
        assertTrue(plot("x^2") is Plot.OfX)
        assertTrue(plot("y=2x+1") is Plot.OfX)
        assertTrue(plot("f(x)=x^3") is Plot.OfX)
        assertTrue(plot("x=y^2") is Plot.OfY)
        assertTrue(plot("x=3") is Plot.OfY)
        assertTrue(plot("r=2sin(3θ)") is Plot.Polar)
        assertTrue(plot("sin(θ)") is Plot.Polar)
        assertTrue(plot("x²+y²=25") is Plot.Implicit)
        assertTrue(plot("(cos(t),sin(t))") is Plot.Parametric)
        assertTrue(plot("y>x^2") is Plot.OfX)
        assertTrue(plot("x^2+y^2<9") is Plot.Region)
        assertTrue(plot("0<x<5") is Plot.Region)
        assertEquals(listOf(Pair(1.0, 2.0), Pair(3.0, 4.0)), (plot("(1,2),(3,4)") as Plot.Points).points)
        assertEquals(6.0, (plot("2*3") as Plot.Value).value)
        assertEquals(MathError.Reason.INVALID, read("x+")[0].error)
        assertEquals(MathError.Reason.INVALID, read("sin(y)")[0].error)
    }

    @Test
    fun lettersBecomeSliders() {
        val result = read("a*x+b", sliders = mapOf("a" to 3.0))[0]
        assertEquals(setOf("a", "b"), result.parameters)
        assertEquals(7.0, (result.plot as Plot.OfX).f(2.0), 0.0)
        val defined = read("a=5", "y=a*x")
        assertEquals("a", (defined[0].plot as Plot.Value).name)
    }

    @Test
    fun definitionsUseEachOther() {
        val results = read("y=b*x", "b=2a", "a=c+1", "d=d+1", sliders = mapOf("c" to 4.0))
        assertEquals(20.0, (results[0].plot as Plot.OfX).f(2.0), 0.0)
        assertEquals(10.0, (results[1].plot as Plot.Value).value!!, 0.0)
        assertEquals(setOf("c"), results[2].parameters)
        assertEquals(emptySet<String>(), results[0].parameters)
        assertEquals(MathError.Reason.INVALID, results[3].error)
    }

    @Test
    fun curvesCanBeRestricted() {
        val f = (plot("x^2{0<x<2}") as Plot.OfX).f
        assertEquals(1.0, f(1.0), 0.0)
        assertTrue(f(-1.0).isNaN() && f(3.0).isNaN())
        val low = (plot("f(x)=x^2{y<4}") as Plot.OfX).f
        assertTrue(low(1.0) == 1.0 && low(3.0).isNaN())
        for (line in lines("x²+y²=25{y>0}")) assertTrue(line[1] > -0.1)
        assertEquals(setOf("a"), read("x{x>a}")[0].parameters)
        assertEquals(MathError.Reason.INVALID, read("x{x>}")[0].error)
    }

    @Test
    fun scenesAreReused() {
        val graph = Graph(listOf(GraphLine(1, "x^2", 0), GraphLine(2, "x+2", 1), GraphLine(3, "", 2), GraphLine(4, "y>x", 3, isShown = false)))
        val maker = SceneMaker()
        val first = maker.make(SceneRequest(graph, 360, 300, 1)) { false }!!
        assertEquals(2, first.curves.size)
        assertEquals(2, first.points.count { it.kind == PointKind.INTERSECTION })
        val second = maker.make(SceneRequest(graph.copy(lines = graph.lines.map { it.copy(color = 5) }), 360, 300, null)) { false }!!
        assertTrue(first.curves[0].parts === second.curves[0].parts)
        assertEquals(5, second.curves[0].line.color)
        assertNull(maker.make(SceneRequest(Graph(), 360, 300, null)) { true })
        val region = maker.make(SceneRequest(Graph(listOf(GraphLine(1, "x^2+y^2<9", 0))), 360, 300, null)) { false }!!.curves[0].mask!!
        assertTrue(region.inside[region.rows / 2 * region.columns + region.columns / 2])
        assertTrue(!region.inside[0])
    }

    @Test
    fun graphsAreSaved() {
        val graph = Graph(
            listOf(GraphLine(1, "a*x^2", 3, false, LineStyle.DASHED), GraphLine(2, "\"", 0)), mapOf("a" to GraphSlider(2.5, 0.0, 5.0, 0.5)),
            GraphOptions(degrees = true, piLabels = true), Camera(1.0, -2.0, 0.5, 0.25)
        )
        assertEquals(graph, Graph.fromText(graph.toJson().toString()))
        assertEquals(listOf(SavedGraph("Name", graph)), parseGraphs(writeGraphs(listOf(SavedGraph("Name", graph)))))
        assertNull(Graph.fromText("{}"))
        assertNull(Graph.fromText("[1"))
        assertTrue(parseGraphs("{}").isEmpty())
        val broken = Graph.fromText("""{"lines":[{"text":"x","color":99}],"sliders":{"a":[5,0,1,1]},"camera":[0,0,-1,1]}""")!!
        assertEquals(GraphLine(1, "x", 7), broken.lines[0])
        assertTrue(broken.sliders.isEmpty())
        assertEquals(Camera(), broken.camera)
        assertEquals(1, Graph(listOf(GraphLine(1, "x", 0))).nextColor())
    }

    @Test
    fun examplesWork() {
        for (example in GRAPH_EXAMPLES) {
            val scene = SceneMaker().make(SceneRequest(example.toGraph(GraphOptions()), 360, 500, 1)) { false }!!
            for (line in example.lines.indices) assertNull(example.lines[line], scene.results.getValue(line + 1).error)
            assertTrue(example.lines[0], scene.curves[0].parts.isNotEmpty() || scene.curves[0].plot is Plot.Points)
        }
    }

    @Test
    fun formulasAreFound() {
        fun node(text: String) = (plot(text) as Plot.OfX).node
        assertEquals("2x", formulaOf(node("x^2"), true, false))
        assertEquals("x^3/3", formulaOf(node("x^2"), false, false))
        assertNull(formulaOf(node("e^(x^2)"), false, false))
    }

    @Test
    fun labelsAreShort() {
        assertEquals(listOf("0", "0.5", "-2", "20000", "1E8", "0.00001"), listOf(
            Labels.tick(1e-17, 0.5), Labels.tick(0.5, 0.5), Labels.tick(-2.0, 1.0), Labels.tick(20000.0, 5000.0), Labels.tick(1e8, 1e8), Labels.tick(1e-5, 1e-5)
        ))
        assertEquals("1.4142", Labels.coordinate(1.41421356, 0.05))
        assertEquals("∞", Labels.number(Double.POSITIVE_INFINITY))
        assertEquals("0.3", Labels.number(0.1 + 0.2))
        val step = Labels.piStep(4 * Math.PI, 8)
        assertEquals(listOf("-π", "π/2", "3π/2", "2π"), listOf(-2, 1, 3, 4).map { Labels.piTick(it * step, step) })
    }

    @Test
    fun curvesFitPoints() {
        assertEquals("y=2x+1", Fit.polynomial(listOf(Pair(0.0, 1.0), Pair(1.0, 3.0), Pair(2.0, 5.0)), 1)!!.text)
        assertEquals("y=x^2-3", Fit.polynomial(listOf(Pair(100.0, 9997.0), Pair(101.0, 10198.0), Pair(103.0, 10606.0)), 2)!!.text)
        val growth = Fit.exponential(listOf(Pair(0.0, 3.0), Pair(1.0, 6.0), Pair(3.0, 24.0)))!!
        assertEquals("y=3*2^x", growth.text)
        assertEquals(1.0, growth.quality, 1e-9)
        assertEquals("y=2*x^3", Fit.power(listOf(Pair(1.0, 2.0), Pair(2.0, 16.0), Pair(3.0, 54.0)))!!.text)
        assertNull(Fit.polynomial(listOf(Pair(1.0, 1.0), Pair(1.0, 2.0)), 1))
        assertNull(Fit.exponential(listOf(Pair(0.0, -1.0), Pair(1.0, 2.0))))
    }

    @Test
    fun functionsCanBeUsedInOtherLines() {
        val results = read("g(x)=f(x)+1", "f(x)=x^2", "h(a,b)=a*b", "h(x,2)", "f(f(x))")
        assertEquals(listOf(null, null, null, null, null), results.map { it.error })
        assertEquals(10.0, (results[0].plot as Plot.OfX).f(3.0), 0.0)
        assertEquals(6.0, (results[3].plot as Plot.OfX).f(3.0), 0.0)
        assertEquals(81.0, (results[4].plot as Plot.OfX).f(3.0), 0.0)
        // A function that uses itself has no end
        assertNotNull(read("f(x)=f(x)+1")[0].error)
    }

    @Test
    fun curvesAreFollowed() {
        assertEquals(1, lines("sin(x)").size)
        for (line in lines("sin(x)")) for (i in line.indices step 2) assertEquals(sin(line[i]), line[i + 1], 1e-9)
        assertEquals(2, lines("1/x").size)
        // tan(x) has 6 jumps between -10 and 10
        assertEquals(7, lines("tan(x)").size)
        // The root starts exactly at 0
        assertEquals(0.0, lines("√x").single()[0], 1e-4)
        assertEquals(20, lines("floor(x)").size)
        assertEquals(1, lines("100x").size)
        assertEquals(1, lines("x^3").size)
        assertTrue(lines("ln(-1)").isEmpty())
    }

    @Test
    fun implicitCurvesAreFollowed() {
        val circle = lines("x²+y²=25")
        assertTrue(circle.size > 100)
        for (line in circle) assertEquals(5.0, hypot(line[0], line[1]), 0.02)
        // The pole of y=1/x is no part of the curve
        for (line in lines("y*x/x=1/x")) assertEquals(1.0, line[0] * line[1], 0.2)
        for (line in lines("r=3")) for (i in line.indices step 2) assertEquals(3.0, hypot(line[i], line[i + 1]), 1e-9)
        for (line in lines("(2cos(t),2sin(t))")) for (i in line.indices step 2) assertEquals(2.0, hypot(line[i], line[i + 1]), 1e-9)
    }

    @Test
    fun specialPointsAreFound() {
        near(listOf(-2.0, 2.0), points("x^2-4", PointKind.ZERO))
        near(listOf(1.0), points("(x-1)^2", PointKind.ZERO))
        near(listOf(-1.0), points("x^3-3x", PointKind.MAXIMUM))
        near(listOf(1.0), points("x^3-3x", PointKind.MINIMUM))
        near(listOf(0.0), points("x^3-3x", PointKind.INFLECTION), 1e-3)
        near((-3..3).map { it * Math.PI }, points("sin(x)", PointKind.ZERO))
        near(listOf(0.0), points("|x|", PointKind.MINIMUM))
        assertEquals(emptyList<Double>(), points("1/x", PointKind.ZERO))
        assertEquals(emptyList<Double>(), points("tan(x)", PointKind.MAXIMUM))
        assertEquals(emptyList<Double>(), points("y=5", PointKind.MINIMUM))
        val cross = Analyzer(-10.0, 10.0, false).intersections(f("x^2"), f("x+2"))
        near(listOf(-1.0, 2.0), cross.map { it.x })
        near(listOf(1.0, 4.0), cross.map { it.y })
    }

    @Test
    fun functionsAreDescribed() {
        assertEquals(Symmetry.EVEN, analyze("x^2").symmetry)
        assertEquals(Symmetry.ODD, analyze("x^3").symmetry)
        assertNull(analyze("x^2+x").symmetry)
        assertEquals(2 * Math.PI, analyze("sin(x)").period!!, 1e-9)
        assertEquals(Math.PI, analyze("tan(x)").period!!, 1e-9)
        assertEquals(360.0, analyze("sin(x)+1", degrees = true).period!!, 1e-9)
        assertNull(analyze("x").period)
        near(listOf(0.0), analyze("1/x").verticalAsymptotes)
        near(listOf(-1.0, 1.0), analyze("1/(x^2-1)").verticalAsymptotes)
        near(listOf(0.0), analyze("ln(x)").verticalAsymptotes, 1e-3)
        assertTrue(analyze("x^2").verticalAsymptotes.isEmpty())
        assertTrue(analyze("e^x").verticalAsymptotes.isEmpty())
        near(listOf(2.0), analyze("2+1/x").horizontalAsymptotes)
        assertEquals(-1.0, analyze("sin(x)").lowest!!, 1e-9)
        assertEquals(1.0, analyze("sin(x)").highest!!, 1e-9)
        assertEquals(0.0, analyze("x^2").lowest!!, 1e-9)
        assertNull(analyze("x^2").highest)
        assertNull(analyze("1/x").highest)
    }

    @Test
    fun gridHasRoundNumbers() {
        assertEquals(2.0, Sampler.gridStep(20.0, 10), 1e-12)
        assertEquals(0.05, Sampler.gridStep(0.5, 10), 1e-12)
        assertEquals(listOf(-2.0, 0.0, 2.0), Sampler.ticks(-3.0, 3.0, 2.0).map { it + 0.0 })
        assertTrue(abs(Sampler.gridStep(1e9, 10)) >= 1e8)
    }
}
