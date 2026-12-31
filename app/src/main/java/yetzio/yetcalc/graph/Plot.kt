package yetzio.yetcalc.graph

import yetzio.yetcalc.engine.CustomFunction
import yetzio.yetcalc.engine.Fast
import yetzio.yetcalc.engine.FastCompiler
import yetzio.yetcalc.engine.Library
import yetzio.yetcalc.engine.MathError
import yetzio.yetcalc.engine.Node
import yetzio.yetcalc.engine.Op
import yetzio.yetcalc.engine.Parser
import yetzio.yetcalc.engine.variables

/** What one line of the graph list draws. The [parameters] are the values of the sliders. */
sealed interface Plot {
    /** y = f(x). */
    class OfX(val node: Node, val f: (Double) -> Double, val strict: Boolean = false, val side: Int = 0) : Plot
    /** x = f(y). */
    class OfY(val f: (Double) -> Double) : Plot
    /** r = f(θ), with θ as it is typed: in degrees or radians. */
    class Polar(val f: (Double) -> Double) : Plot
    class Parametric(val x: (Double) -> Double, val y: (Double) -> Double) : Plot
    /** A curve where f(x, y) is zero. */
    class Implicit(val f: (Double, Double) -> Double) : Plot
    /** All places where [f] is above zero. The border belongs to it unless it is [strict]. */
    class Region(val f: (Double, Double) -> Double, val strict: Boolean) : Plot
    class Points(val points: List<Pair<Double, Double>>) : Plot
    /** A number or the definition of a letter or function, which has nothing to draw. */
    class Value(val name: String?, val value: Double?) : Plot
}

/** One line after it was read: a [plot], or an [error]. The [parameters] are letters that have no value yet. */
class PlotResult(val plot: Plot?, val parameters: Set<String> = emptySet(), val error: MathError.Reason? = null)

private val AXES = listOf("x", "y", "t", "θ")

/** Reads all lines of a graph. Letters and functions that one line defines can be used in the others. */
class PlotReader(private val degrees: Boolean, private val library: Library = Library()) {
    private val definition = Regex("^\\s*([A-Za-z])\\s*\\(\\s*([A-Za-zθ](?:\\s*,\\s*[A-Za-zθ])*)\\s*\\)\\s*=(?!=)(.+)$")

    private val assignment = Regex("^\\s*([A-Za-z])\\s*=(?!=)(.+)$")
    private val restriction = Regex("^(.*)\\{([^{}]*)\\}\\s*$")

    // Letters that have a line of their own, like a=5
    private var defined: Set<String> = emptySet()

    fun read(texts: List<String>, sliders: Map<String, Double>): List<PlotResult> {
        val functions = LinkedHashMap<String, CustomFunction>()
        val names = library.withFunctions(functions)
        val lines = texts.map { restriction.find(it)?.groupValues?.get(1) ?: it }
        val headers = lines.map { line -> definition.find(line)?.takeIf { it.groupValues[1] !in listOf("x", "y", "e") } }

        // The names have to be known before the first line that uses them is read
        for (header in headers) if (header != null) functions[header.groupValues[1]] = CustomFunction(parameters(header), Node.ZERO)
        val broken = HashMap<Int, MathError.Reason>()
        headers.forEachIndexed { i, header ->
            if (header != null) try {
                functions[header.groupValues[1]] = CustomFunction(parameters(header), Parser(header.groupValues[3], names).parse())
            } catch (e: MathError) {
                broken[i] = e.reason
            }
        }
        val results = assignments(lines.mapIndexed { i, line -> line.takeIf { headers[i] == null } }, names, sliders)
        val values = sliders + defined.associateWith { name -> results.values.firstNotNullOf { (it.plot as? Plot.Value)?.takeIf { value -> value.name == name }?.value } }
        return lines.mapIndexed { i, line ->
            val reason = broken[i]
            results[i] ?: if (reason != null) PlotResult(null, error = reason) else try {
                val result = line(line, headers[i], functions, names, values)
                val condition = restriction.find(texts[i])?.groupValues?.get(2)
                if (condition == null) result else restrict(result, Parser(condition, names).parse(), names, values)
            } catch (e: MathError) {
                PlotResult(null, error = e.reason)
            }
        }
    }

    // One definition can use another one, in any order
    private fun assignments(lines: List<String?>, names: Library, sliders: Map<String, Double>): Map<Int, PlotResult> {
        val waiting = LinkedHashMap<Int, Pair<String, Node>>()
        lines.forEachIndexed { i, line ->
            val (name, text) = assignment.find(line ?: return@forEachIndexed)?.destructured ?: return@forEachIndexed
            if (name in listOf("x", "y", "r", "t", "e", "i") || waiting.values.any { it.first == name }) return@forEachIndexed
            val node = try { Parser(text, names).parse() } catch (_: MathError) { return@forEachIndexed }
            if (node.variables().none { it in AXES }) waiting[i] = Pair(name, node)
        }
        defined = waiting.values.mapTo(HashSet()) { it.first }
        val open = HashSet(defined)
        val values = HashMap(sliders)
        val results = HashMap<Int, PlotResult>()
        while (waiting.isNotEmpty()) {
            val (i, next) = waiting.entries.find { (_, it) -> it.second.variables().none { name -> name in open } } ?: break
            val (name, node) = next
            val parameters = free(node)
            val value = try {
                compile(node, names, values + unset(parameters, values))(0.0, 0.0, 0.0, 0.0)
            } catch (_: MathError) {
                Double.NaN
            }
            values[name] = value
            open -= name
            waiting -= i
            results[i] = PlotResult(Plot.Value(name, value), parameters)
        }
        // The rest is defined by itself
        for (i in waiting.keys) results[i] = PlotResult(null, error = MathError.Reason.INVALID)
        defined = defined - open
        return results
    }

    // y=x^2{x>0} is only drawn where the condition is true
    private fun restrict(result: PlotResult, condition: Node, names: Library, values: Map<String, Double>): PlotResult {
        val parameters = result.parameters + free(condition)
        val fits = condition(condition, names, values + unset(parameters, values))
        val plot = when (val plot = result.plot) {
            is Plot.OfX -> Plot.OfX(plot.node, { x -> plot.f(x).let { y -> if (fits(x, y, 0.0, 0.0)) y else Double.NaN } }, plot.strict, plot.side)
            is Plot.OfY -> Plot.OfY { y -> plot.f(y).let { x -> if (fits(x, y, 0.0, 0.0)) x else Double.NaN } }
            is Plot.Polar -> Plot.Polar { angle ->
                val r = plot.f(angle)
                val radians = if (degrees) Math.toRadians(angle) else angle
                if (fits(r * kotlin.math.cos(radians), r * kotlin.math.sin(radians), 0.0, angle)) r else Double.NaN
            }
            is Plot.Parametric -> Plot.Parametric({ t -> plot.x(t).let { x -> if (fits(x, plot.y(t), t, 0.0)) x else Double.NaN } }, plot.y)
            is Plot.Implicit -> Plot.Implicit { x, y -> if (fits(x, y, 0.0, 0.0)) plot.f(x, y) else Double.NaN }
            is Plot.Region -> Plot.Region({ x, y -> plot.f(x, y).let { if (it > 0 && !fits(x, y, 0.0, 0.0)) -1.0 else it } }, plot.strict)
            else -> throw MathError(MathError.Reason.INVALID)
        }
        return PlotResult(plot, parameters)
    }

    private fun interface Condition { operator fun invoke(x: Double, y: Double, t: Double, angle: Double): Boolean }

    private fun condition(node: Node, names: Library, values: Map<String, Double>): Condition {
        val inner = (node as? Node.Binary)?.left as? Node.Binary
        if (node is Node.Binary && node.op.isComparison && inner != null && inner.op.isComparison) {
            val first = condition(inner, names, values)
            val second = compile(Node.Binary(node.op, inner.right, node.right), names, values)
            return Condition { x, y, t, angle -> first(x, y, t, angle) && second(x, y, t, angle) != 0.0 }
        }
        val f = compile(node, names, values)
        return Condition { x, y, t, angle -> f(x, y, t, angle).let { it != 0.0 && !it.isNaN() } }
    }

    private fun parameters(header: MatchResult) = header.groupValues[2].split(",").map { it.trim() }

    private fun line(text: String, header: MatchResult?, functions: Map<String, CustomFunction>, names: Library, sliders: Map<String, Double>): PlotResult {
        if (header != null) {
            val function = functions.getValue(header.groupValues[1])
            val parameters = free(function.body, function.parameters.toSet() + AXES)
            // f(x) is drawn, a function with other arguments is only defined
            if (function.parameters != listOf("x")) return PlotResult(Plot.Value(header.groupValues[1], null), parameters)
            return ofX(function.body, names, sliders, parameters)
        }

        val tuples = tuples(text)
        if (tuples != null) {
            val nodes = tuples.map { (x, y) -> Pair(Parser(x, names).parse(), Parser(y, names).parse()) }
            val parameters = nodes.flatMapTo(sortedSetOf()) { free(it.first) + free(it.second) }
            if (nodes.size == 1 && "t" in nodes[0].first.variables() + nodes[0].second.variables()) {
                val x = compile(nodes[0].first, names, sliders + unset(parameters, sliders))
                val y = compile(nodes[0].second, names, sliders + unset(parameters, sliders))
                return PlotResult(Plot.Parametric({ t -> x(0.0, 0.0, t, 0.0) }, { t -> y(0.0, 0.0, t, 0.0) }), parameters)
            }
            if (nodes.any { (x, y) -> (x.variables() + y.variables()).any { it in AXES } }) throw MathError(MathError.Reason.INVALID)
            val all = sliders + unset(parameters, sliders)
            return PlotResult(Plot.Points(nodes.map { (x, y) -> Pair(compile(x, names, all)(0.0, 0.0, 0.0, 0.0), compile(y, names, all)(0.0, 0.0, 0.0, 0.0)) }), parameters)
        }

        val node = Parser(text, names).parse()
        val binary = node as? Node.Binary
        val parameters = free(node)
        val all = sliders + unset(parameters, sliders)
        if (binary != null && binary.op == Op.EQUAL) return equation(binary, names, sliders, parameters)
        if (binary != null && binary.op.isComparison && binary.op != Op.NOT_EQUAL) {
            // 0 < x < 5 is one comparison inside of another
            val f = region(binary, names, all)
            val left = binary.left
            if (left == Node.Name("y") && binary.right.variables().none { it == "y" || it == "t" || it == "θ" }) {
                val edge = compile(binary.right, names, all)
                val side = if (binary.op == Op.GREATER || binary.op == Op.AT_LEAST) 1 else -1
                return PlotResult(Plot.OfX(binary.right, { x -> edge(x, 0.0, 0.0, 0.0) }, binary.op == Op.LESS || binary.op == Op.GREATER, side), parameters)
            }
            return PlotResult(Plot.Region(f, binary.op == Op.LESS || binary.op == Op.GREATER), parameters)
        }

        val used = node.variables()
        return when {
            "θ" in used && "x" !in used && "y" !in used -> compile(node, names, all).let { f -> PlotResult(Plot.Polar { angle -> f(0.0, 0.0, 0.0, angle) }, parameters) }
            "y" in used -> throw MathError(MathError.Reason.INVALID)
            used.none { it in AXES } -> PlotResult(Plot.Value(null, compile(node, names, all)(0.0, 0.0, 0.0, 0.0)), parameters)
            else -> ofX(node, names, sliders, parameters)
        }
    }

    private fun equation(node: Node.Binary, names: Library, sliders: Map<String, Double>, parameters: Set<String>): PlotResult {
        val (left, right) = Pair(node.left, node.right)
        val all = sliders + unset(parameters, sliders)
        val used = right.variables()
        if (left is Node.Name) when {
            left.name == "y" && "y" !in used && "t" !in used && "θ" !in used -> return ofX(right, names, sliders, parameters)
            left.name == "x" && "x" !in used && "t" !in used && "θ" !in used ->
                return compile(right, names, all).let { f -> PlotResult(Plot.OfY { y -> f(0.0, y, 0.0, 0.0) }, parameters) }
            left.name == "r" && used.none { it == "x" || it == "y" || it == "t" || it == "r" } ->
                return compile(right, names, all - "r").let { f -> PlotResult(Plot.Polar { angle -> f(0.0, 0.0, 0.0, angle) }, parameters - "r") }
            left.name !in AXES && used.isEmpty() -> {
                val value = compile(right, names, all)(0.0, 0.0, 0.0, 0.0)
                return PlotResult(Plot.Value(left.name, value))
            }
        }
        val zero = compile(Node.Binary(Op.SUBTRACT, left, right), names, all)
        if (node.variables().none { it == "x" || it == "y" }) throw MathError(MathError.Reason.INVALID)
        return PlotResult(Plot.Implicit { x, y -> zero(x, y, 0.0, 0.0) }, parameters)
    }

    private fun region(node: Node.Binary, names: Library, all: Map<String, Double>): (Double, Double) -> Double {
        val inner = node.left as? Node.Binary
        val left = if (inner != null && inner.op.isComparison) inner.right else node.left
        val isLess = node.op == Op.LESS || node.op == Op.AT_MOST
        val difference = if (isLess) Node.Binary(Op.SUBTRACT, node.right, left) else Node.Binary(Op.SUBTRACT, left, node.right)
        if (difference.variables().any { it == "t" || it == "θ" }) throw MathError(MathError.Reason.INVALID)
        val f = compile(difference, names, all)
        if (inner == null || !inner.op.isComparison) return { x, y -> f(x, y, 0.0, 0.0) }
        val other = region(inner, names, all)
        return { x, y -> minOf(f(x, y, 0.0, 0.0), other(x, y)) }
    }

    private fun ofX(node: Node, names: Library, sliders: Map<String, Double>, parameters: Set<String>): PlotResult {
        if (node.variables().any { it == "y" || it == "t" || it == "θ" }) throw MathError(MathError.Reason.INVALID)
        val f = compile(node, names, sliders + unset(parameters, sliders))
        return PlotResult(Plot.OfX(node, { x -> f(x, 0.0, 0.0, 0.0) }), parameters)
    }

    private fun free(node: Node, known: Set<String> = AXES.toSet()): Set<String> = node.variables() - known - defined
    private fun unset(parameters: Set<String>, sliders: Map<String, Double>) = (parameters - sliders.keys).associateWith { 1.0 }

    private fun interface Compiled { operator fun invoke(x: Double, y: Double, t: Double, angle: Double): Double }

    private fun compile(node: Node, names: Library, values: Map<String, Double>): Compiled {
        val variables = AXES + values.keys
        val fast: Fast = FastCompiler(variables, degrees, names).compile(node)
        // Curves are drawn on another thread than values are read, so each call has its own list
        val start = DoubleArray(variables.size) { if (it < 4) 0.0 else values.getValue(variables[it]) }
        return Compiled { x, y, t, angle ->
            val list = start.copyOf()
            list[0] = x; list[1] = y; list[2] = t; list[3] = angle
            fast.at(list)
        }
    }

    // (1,2), (3,4) as pairs of texts, null if it is something else
    private fun tuples(text: String): List<Pair<String, String>>? {
        val parts = splitOutside(text)
        val pairs = parts.map { part ->
            val trimmed = part.trim()
            if (!trimmed.startsWith("(") || !trimmed.endsWith(")")) return null
            val inner = splitOutside(trimmed.substring(1, trimmed.length - 1))
            if (inner.size != 2) return null
            Pair(inner[0], inner[1])
        }
        return pairs.ifEmpty { null }
    }

    private fun splitOutside(text: String): List<String> {
        val parts = ArrayList<String>()
        var depth = 0
        var start = 0
        text.forEachIndexed { i, c ->
            when (c) {
                '(' -> depth++
                ')' -> depth--
                ',', ';' -> if (depth == 0) { parts += text.substring(start, i); start = i + 1 }
            }
        }
        return parts + text.substring(start)
    }
}
