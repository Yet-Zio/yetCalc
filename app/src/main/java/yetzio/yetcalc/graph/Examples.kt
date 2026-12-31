package yetzio.yetcalc.graph

import yetzio.yetcalc.engine.Antiderivative
import yetzio.yetcalc.engine.Library
import yetzio.yetcalc.engine.MathError
import yetzio.yetcalc.engine.Node
import yetzio.yetcalc.engine.Symbolic

class GraphExample(val lines: List<String>, private val sliders: Map<String, GraphSlider> = emptyMap()) {
    fun toGraph(options: GraphOptions) = Graph(lines.mapIndexed { i, text -> GraphLine(i + 1, text, i % Graph.COLORS) }, sliders, options)
}

/** Shows what can be typed into a line. */
val GRAPH_EXAMPLES = listOf(
    GraphExample(listOf("y=x^2-4", "y=x+1")),
    GraphExample(listOf("f(x)=a*sin(b*x+c)"), mapOf("a" to GraphSlider(2.0, 0.0, 5.0), "b" to GraphSlider(1.0, 0.0, 5.0), "c" to GraphSlider(0.0, -5.0, 5.0))),
    GraphExample(listOf("x^2+y^2=25", "y>x")),
    GraphExample(listOf("r=3cos(5θ)")),
    GraphExample(listOf("(3cos(t),2sin(t))")),
    GraphExample(listOf("(x^2+y^2-1)^3=x^2*y^3")),
    GraphExample(listOf("f(x)=x^3-3x", "y=f(x-a)"), mapOf("a" to GraphSlider(2.0, -5.0, 5.0))),
    GraphExample(listOf("y=x^2{x<0}", "y=x{x≥0}")),
    GraphExample(listOf("(1,2),(2,3),(3,5),(4,8)")),
    GraphExample(listOf("sin(x)+sin(y)=cos(x*y)"))
)

/** The derivative or an antiderivative of [node] by x as text, null if there is no formula. */
fun formulaOf(node: Node, isDerivative: Boolean, degrees: Boolean, library: Library = Library()): String? = try {
    val symbolic = Symbolic(degrees)
    val result = if (isDerivative) symbolic.simplify(symbolic.derivative(node, "x")) else Antiderivative(degrees, library).of(node, "x")
    result?.let(Symbolic::format)
} catch (_: Symbolic.Unknown) {
    null
} catch (_: MathError) {
    null
}
