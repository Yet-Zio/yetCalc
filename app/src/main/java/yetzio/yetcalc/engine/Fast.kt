package yetzio.yetcalc.engine

import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.acosh
import kotlin.math.asinh
import kotlin.math.atanh
import kotlin.math.cbrt
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

/** An expression as a function of ordinary numbers, for graphs and searches. It is NaN where the expression has no value. */
fun interface Fast {
    fun at(x: DoubleArray): Double
}

/** Prepares expressions for many quick calculations. The values of the [variables] are passed in the same order. */
class FastCompiler(private val variables: List<String>, private val degrees: Boolean, private val library: Library) {
    private val slow = Evaluator(8, degrees, library)
    private var depth = 0

    fun compile(node: Node): Fast {
        if (node.variables().isEmpty() && !usesRandom(node)) {
            val value = try {
                slow.dec(Evaluator(20, degrees, library).evaluate(node)).toDouble()
            } catch (e: MathError) {
                if (node != Node.Constant("inf") && e.reason == MathError.Reason.INVALID) throw e
                if (node == Node.Constant("inf")) Double.POSITIVE_INFINITY else Double.NaN
            }
            return Fast { value }
        }
        return when (node) {
            is Node.Number -> node.value.toDouble().let { value -> Fast { value } }
            is Node.Constant -> fallback(node)
            is Node.Name -> {
                val place = variables.indexOf(node.name)
                if (place < 0) invalid()
                Fast { it[place] }
            }
            is Node.Negate -> compile(node.of).let { a -> Fast { -a.at(it) } }
            is Node.Percent -> compile(node.of).let { a -> Fast { a.at(it) / 100 } }
            is Node.Not -> compile(node.of).let { a -> Fast { truth(a.at(it) == 0.0) } }
            is Node.Factorial -> compile(node.of).let { a -> Fast { gamma(a.at(it) + 1) } }
            is Node.Binary -> binary(node)
            is Node.Call -> call(node)
        }
    }

    private fun usesRandom(node: Node): Boolean {
        var found = false
        node.forEach { if (it is Node.Call && it.function in setOf("rand", "rUni", "rUnid", "randint")) found = true }
        return found
    }

    private fun truth(value: Boolean) = if (value) 1.0 else 0.0

    private fun binary(node: Node.Binary): Fast {
        val a = compile(node.left)
        val b = compile(node.right)
        return when (node.op) {
            Op.ADD -> Fast { a.at(it) + b.at(it) }
            Op.SUBTRACT -> Fast { a.at(it) - b.at(it) }
            Op.MULTIPLY -> Fast { a.at(it) * b.at(it) }
            Op.DIVIDE -> Fast { a.at(it) / b.at(it) }
            Op.MODULO -> Fast { a.at(it).rem(b.at(it)) }
            Op.POWER -> power(a, b, constant(node.right))
            Op.TOWER -> fallback(node)
            Op.EQUAL -> Fast { truth(a.at(it) == b.at(it)) }
            Op.NOT_EQUAL -> Fast { truth(a.at(it) != b.at(it)) }
            Op.LESS -> Fast { truth(a.at(it) < b.at(it)) }
            Op.GREATER -> Fast { truth(a.at(it) > b.at(it)) }
            Op.AT_MOST -> Fast { truth(a.at(it) <= b.at(it)) }
            Op.AT_LEAST -> Fast { truth(a.at(it) >= b.at(it)) }
            Op.AND -> Fast { truth(a.at(it) != 0.0 && b.at(it) != 0.0) }
            Op.OR -> Fast { truth(a.at(it) != 0.0 || b.at(it) != 0.0) }
        }
    }

    private fun constant(node: Node): Rational? = if (node.variables().isNotEmpty()) null else try {
        (slow.evaluate(node) as? Num.Exact)?.value
    } catch (_: MathError) {
        null
    }

    private fun power(a: Fast, b: Fast, exponent: Rational?): Fast {
        if (exponent == null) return Fast { a.at(it).pow(b.at(it)) }
        val n = exponent.toDouble()
        val oddRoot = !exponent.isWhole && exponent.den.testBit(0)
        val oddPower = exponent.num.testBit(0)
        return when {
            n == 2.0 -> Fast { a.at(it).let { x -> x * x } }
            n == 0.5 -> Fast { sqrt(a.at(it)) }
            // Odd roots of negative numbers are real
            oddRoot -> Fast { a.at(it).let { x -> if (x >= 0) x.pow(n) else (-x).pow(n).let { r -> if (oddPower) -r else r } } }
            else -> Fast { a.at(it).pow(n) }
        }
    }

    private fun call(node: Node.Call): Fast {
        if (node.function in BOUND_VARIABLE) return calculus(node)
        library.custom(node.function)?.let { return custom(it, node) }

        val args = node.args.map(::compile)
        val toRadians = if (degrees) Math.PI / 180 else 1.0
        val fromRadians = 1 / toRadians
        fun one(f: (Double) -> Double): Fast {
            if (args.size != 1) invalid()
            val a = args[0]
            return Fast { f(a.at(it)) }
        }
        return when (node.function) {
            "sin" -> one { kotlin.math.sin(it * toRadians) }
            "cos" -> one { kotlin.math.cos(it * toRadians) }
            "tan" -> one { kotlin.math.tan(it * toRadians) }
            "cot" -> one { 1 / kotlin.math.tan(it * toRadians) }
            "sec" -> one { 1 / kotlin.math.cos(it * toRadians) }
            "csc" -> one { 1 / kotlin.math.sin(it * toRadians) }
            "arcsin", "asin" -> one { kotlin.math.asin(it) * fromRadians }
            "arccos", "acos" -> one { kotlin.math.acos(it) * fromRadians }
            "arctan", "atan" -> one { kotlin.math.atan(it) * fromRadians }
            "arccot", "acot" -> one { (Math.PI / 2 - kotlin.math.atan(it)) * fromRadians }
            "sinh" -> one { kotlin.math.sinh(it) }
            "cosh" -> one { kotlin.math.cosh(it) }
            "tanh" -> one { kotlin.math.tanh(it) }
            "coth" -> one { 1 / kotlin.math.tanh(it) }
            "sech" -> one { 1 / kotlin.math.cosh(it) }
            "csch" -> one { 1 / kotlin.math.sinh(it) }
            "arcsinh", "asinh" -> one { asinh(it) }
            "arccosh", "acosh" -> one { acosh(it) }
            "arctanh", "atanh" -> one { atanh(it) }
            "ln" -> one { if (it > 0) ln(it) else Double.NaN }
            "log2" -> one { if (it > 0) kotlin.math.log2(it) else Double.NaN }
            "log10", "lg" -> one { if (it > 0) kotlin.math.log10(it) else Double.NaN }
            "log" -> if (args.size == 1) one { if (it > 0) kotlin.math.log10(it) else Double.NaN } else pair(args) { b, x -> if (x > 0) ln(x) / ln(b) else Double.NaN }
            "exp" -> one { kotlin.math.exp(it) }
            "sqrt" -> one { sqrt(it) }
            "root" -> pair(args) { n, x -> if (n == 3.0) cbrt(x) else if (x < 0 && n % 2 != 0.0) -(-x).pow(1 / n) else x.pow(1 / n) }
            "abs" -> one { abs(it) }
            "Gamma", "gamma" -> one(::gamma)
            "sgn", "sign" -> one { sign(it) }
            "floor" -> one { floor(it) }
            "ceil" -> one { kotlin.math.ceil(it) }
            "trunc" -> one { kotlin.math.truncate(it) }
            "frac" -> one { it - kotlin.math.truncate(it) }
            "round" -> if (args.size == 1) one { floor(abs(it) + 0.5) * sign(it) } else fallback(node)
            "rad" -> one { it * Math.PI / 180 }
            "deg" -> one { it * 180 / Math.PI }
            "sinc" -> one { if (it == 0.0) 1.0 else (it * Math.PI).let { x -> kotlin.math.sin(x) / x } }
            "Sinc" -> one { if (it == 0.0) 1.0 else kotlin.math.sin(it) / it }
            "mod" -> pair(args) { a, b -> a.rem(b) }
            "hypot" -> pair(args) { a, b -> kotlin.math.hypot(a, b) }
            "atan2" -> pair(args) { a, b -> kotlin.math.atan2(a, b) * fromRadians }
            "min" -> Fast { x -> args.minOf { it.at(x) } }
            "max" -> Fast { x -> args.maxOf { it.at(x) } }
            "if" -> {
                if (args.size != 3) invalid()
                Fast { if (args[0].at(it) != 0.0) args[1].at(it) else args[2].at(it) }
            }
            else -> if (library.isFunction(node.function)) fallback(node) else invalid()
        }
    }

    private fun gamma(x: Double): Double = when {
        x.isNaN() || x <= 0 && x == floor(x) -> Double.NaN
        x < 0.5 -> Math.PI / (kotlin.math.sin(Math.PI * x) * gamma(1 - x))
        x > 172 -> Double.POSITIVE_INFINITY
        else -> {
            // The formula of Stirling is accurate for larger numbers
            var product = 1.0
            var z = x
            while (z < 12) product *= z++
            val y = 1 / (z * z)
            val rest = (1.0 / 12 - y * (1.0 / 360 - y * (1.0 / 1260 - y * (1.0 / 1680 - y / 1188)))) / z
            // The power is split, z^z alone would be too large
            val half = z.pow(z / 2 - 0.25)
            half * kotlin.math.exp(-z) * half * sqrt(2 * Math.PI) * kotlin.math.exp(rest) / product
        }
    }

    private fun pair(args: List<Fast>, f: (Double, Double) -> Double): Fast {
        if (args.size != 2) invalid()
        val (a, b) = args
        return Fast { f(a.at(it), b.at(it)) }
    }

    private fun custom(function: CustomFunction, node: Node.Call): Fast {
        if (function.parameters.size != node.args.size) invalid()
        if (++depth > 30) invalid()
        val args = node.args.map(::compile)
        val body = FastCompiler(function.parameters, degrees, library).also { it.depth = depth }.compile(function.body)
        depth--
        return Fast { x -> body.at(DoubleArray(args.size) { args[it].at(x) }) }
    }

    private fun calculus(node: Node.Call): Fast {
        val name = (node.args.getOrNull(BOUND_VARIABLE.getValue(node.function)) as? Node.Name)?.name ?: invalid()
        val isDerivative = node.function == "der" || node.function == "dern"
        if (isDerivative) try {
            val orderNode = if (node.function == "dern") node.args[1] else Node.ONE
            var result = node.args[0]
            repeat(constant(orderNode)?.toIntOrNull()?.takeIf { it in 0..10 } ?: invalid()) { result = Symbolic(degrees).derivative(result, name) }
            node.args.getOrNull(if (node.function == "dern") 3 else 2)?.let { result = result.replace(name, it) }
            return compile(result)
        } catch (_: Symbolic.Unknown) {
            return fallback(node)
        }

        if (node.function !in setOf("int", "sum", "prod") || node.args.size < 4) return fallback(node)
        val inner = FastCompiler(variables + name, degrees, library).compile(node.args[expressionOf(node.function)])
        val first = compile(node.args[if (node.function == "int") 2 else 1])
        val last = compile(node.args[if (node.function == "int") 3 else 2])
        val step = if (node.function != "int" && node.args.size > 4) compile(node.args[4]) else Fast { 1.0 }
        return if (node.function == "int") Fast { x ->
            val place = x.copyOf(x.size + 1)
            integrate(first.at(x), last.at(x)) { place[x.size] = it; inner.at(place) }
        } else Fast { x ->
            val place = x.copyOf(x.size + 1)
            val (from, to, by) = Triple(first.at(x), last.at(x), abs(step.at(x)))
            val count = floor(abs(to - from) / by + 1e-9)
            if (!(count < 100_000)) return@Fast Double.NaN
            var result = if (node.function == "sum") 0.0 else 1.0
            for (i in 0..count.toInt()) {
                place[x.size] = from + i * by * (if (to >= from) 1 else -1)
                val value = inner.at(place)
                if (node.function == "sum") result += value else result *= value
            }
            result
        }
    }

    // Gauss-Legendre with 5 places on enough parts for a graph
    private fun integrate(from: Double, to: Double, f: (Double) -> Double): Double {
        if (!from.isFinite() || !to.isFinite()) return Double.NaN
        val parts = 40
        val width = (to - from) / parts
        var sum = 0.0
        for (part in 0 until parts) {
            val middle = from + (part + 0.5) * width
            for (k in PLACES.indices) sum += WEIGHTS[k] * f(middle + PLACES[k] * width / 2)
        }
        return sum * width / 2
    }

    private fun fallback(node: Node): Fast = Fast { x ->
        try {
            val values = variables.indices.associate { variables[it] to toNum(x[it]) }
            // Graphs ask for values on two threads
            synchronized(slow) { slow.dec(slow.evaluate(node, values)).toDouble() }
        } catch (e: MathError) {
            if (e.reason == MathError.Reason.INVALID) throw e
            Double.NaN
        } catch (_: ArithmeticException) {
            Double.NaN
        }
    }

    private fun toNum(x: Double): Num = if (x.isFinite()) slow.approx(BigDecimal(x)) else undefined()

    private companion object {
        val PLACES = doubleArrayOf(0.0, -0.5384693101056831, 0.5384693101056831, -0.9061798459386640, 0.9061798459386640)
        val WEIGHTS = doubleArrayOf(0.5688888888888889, 0.4786286704993665, 0.4786286704993665, 0.2369268850561891, 0.2369268850561891)
    }
}
