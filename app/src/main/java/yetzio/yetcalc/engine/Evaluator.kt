package yetzio.yetcalc.engine

import java.math.BigDecimal
import java.math.BigDecimal.ONE
import java.math.BigDecimal.ZERO
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/** Fractions with more bits than this are rounded. */
private const val MAX_BITS = 8000
private const val MAX_TERMS = 1_000_000

/**
 * Calculates the value of an expression. Whole numbers and fractions stay exact, everything else has more digits than
 * the [digits] that are shown, so that rounding errors are not visible.
 */
class Evaluator(val digits: Int, val degrees: Boolean, private val library: Library) {
    private val working = digits + 12
    val math = BigMath(working)
    internal var calls = 0
    private val mc: MathContext get() = math.mc
    private val tiny = ONE.movePointLeft(working - 4)

    private fun withDigits(count: Int) = Evaluator(count, degrees, library)

    fun evaluate(node: Node, variables: Map<String, Num> = emptyMap()): Num = when (node) {
        is Node.Number -> library.recall(node) ?: Num.Exact(node.value)
        is Node.Name -> variables[node.name] ?: invalid()
        is Node.Constant -> library.constant(node.name, this)
        is Node.Negate -> negate(evaluate(node.of, variables))
        is Node.Percent -> divide(evaluate(node.of, variables), Num.of(100))
        is Node.Factorial -> factorial(evaluate(node.of, variables))
        is Node.Not -> Num.of(evaluate(node.of, variables).isZero)
        is Node.Binary -> binary(node, variables)
        is Node.Call -> call(node, variables)
    }

    private fun binary(node: Node.Binary, variables: Map<String, Num>): Num {
        val a = evaluate(node.left, variables)
        val b = evaluate(node.right, variables)
        return when (node.op) {
            Op.ADD -> add(a, b)
            Op.SUBTRACT -> subtract(a, b)
            Op.MULTIPLY -> multiply(a, b)
            Op.DIVIDE -> divide(a, b)
            Op.MODULO -> modulo(a, b)
            Op.POWER -> power(a, b)
            Op.TOWER -> tower(a, b)
            Op.EQUAL -> Num.of(compare(a, b) == 0)
            Op.NOT_EQUAL -> Num.of(compare(a, b) != 0)
            Op.LESS -> Num.of(compare(a, b) < 0)
            Op.GREATER -> Num.of(compare(a, b) > 0)
            Op.AT_MOST -> Num.of(compare(a, b) <= 0)
            Op.AT_LEAST -> Num.of(compare(a, b) >= 0)
            Op.AND -> Num.of(!a.isZero && !b.isZero)
            Op.OR -> Num.of(!a.isZero || !b.isZero)
        }
    }

    // ---- Conversion

    fun dec(x: Num): BigDecimal = when (x) {
        is Num.Exact -> x.value.round(mc)
        is Num.Approx -> x.value
    }

    fun approx(x: BigDecimal): Num {
        if (x.signum() != 0 && Math.abs(BigMath.exponent(x)) > 10_000_000) if (BigMath.exponent(x) > 0) tooLarge() else return Num.ZERO
        return Num.Approx(x.round(mc))
    }

    private fun exact(x: Rational): Num = if (x.bits <= MAX_BITS) Num.Exact(x) else approx(x.round(mc))

    private inline fun exactOr(a: Num, b: Num, exact: (Rational, Rational) -> Rational, other: (BigDecimal, BigDecimal) -> BigDecimal) =
        if (a is Num.Exact && b is Num.Exact) exact(exact(a.value, b.value)) else approx(other(dec(a), dec(b)))

    fun wholeOrNull(x: Num): BigInteger? = when (x) {
        is Num.Exact -> x.value.num.takeIf { x.value.isWhole }
        is Num.Approx -> x.value.setScale(0, RoundingMode.HALF_EVEN).takeIf { (x.value - it).abs() < tiny.max(x.value.abs() * tiny) }?.toBigInteger()
    }

    fun whole(x: Num): BigInteger = wholeOrNull(x) ?: undefined()

    /** A whole number that is not too large for a loop. */
    fun int(x: Num, range: IntRange = -1_000_000..1_000_000): Int {
        val value = whole(x)
        if (value.bitLength() > 31) tooLarge()
        if (value.toInt() < range.first) undefined()
        if (value.toInt() > range.last) tooLarge()
        return value.toInt()
    }

    // ---- Arithmetic

    fun negate(a: Num) = when (a) {
        is Num.Exact -> Num.Exact(-a.value)
        is Num.Approx -> Num.Approx(a.value.negate())
    }

    fun abs(a: Num) = if (a.sign < 0) negate(a) else a

    fun add(a: Num, b: Num): Num {
        if (a is Num.Exact && b is Num.Exact) return exact(a.value + b.value)
        val x = dec(a)
        val y = dec(b)
        val sum = x.add(y, mc)
        // What is left of numbers that should be the same is only a rounding error
        return if (sum.abs() < x.abs().max(y.abs()).multiply(tiny)) Num.ZERO else approx(sum)
    }

    fun subtract(a: Num, b: Num) = add(a, negate(b))

    fun multiply(a: Num, b: Num): Num {
        if (a == Num.ZERO || b == Num.ZERO) return Num.ZERO
        return exactOr(a, b, { x, y -> x * y }, { x, y -> x.multiply(y, mc) })
    }

    fun divide(a: Num, b: Num): Num {
        if (b.isZero) divideByZero()
        return exactOr(a, b, { x, y -> x / y }, { x, y -> x.divide(y, mc) })
    }

    fun modulo(a: Num, b: Num): Num {
        if (b.isZero) divideByZero()
        if (a is Num.Exact && b is Num.Exact) {
            val quotient = a.value / b.value
            val whole = quotient.num / quotient.den
            return exact(a.value - b.value * Rational.of(whole, BigInteger.ONE))
        }
        return approx(dec(a).remainder(dec(b), mc))
    }

    fun compare(a: Num, b: Num) = if (a is Num.Exact && b is Num.Exact) a.value.compareTo(b.value) else subtract(a, b).sign

    fun power(a: Num, b: Num): Num {
        if (b.isZero) return Num.ONE
        if (a.isZero) return if (b.sign > 0) Num.ZERO else divideByZero()

        val exponent = (b as? Num.Exact)?.value ?: wholeOrNull(b)?.let { Rational.of(it, BigInteger.ONE) }
        if (exponent == null) return if (a.sign < 0) undefined() else approx(math.pow(dec(a), dec(b)))

        // Odd roots of negative numbers are real: (-8)^(1/3) is -2
        if (a.sign < 0 && !exponent.den.testBit(0)) undefined()
        val result = positivePower(abs(a), exponent)
        return if (a.sign < 0 && exponent.num.testBit(0)) negate(result) else result
    }

    private fun positivePower(a: Num, exponent: Rational): Num {
        val steps = if (exponent.num.bitLength() < 31) Math.abs(exponent.num.toInt()) else Int.MAX_VALUE
        val degree = if (exponent.den.bitLength() < 12) exponent.den.toInt() else 0
        val base = a as? Num.Exact

        if (base != null && degree > 0 && base.value.bits.toLong() * steps / degree <= 2 * MAX_BITS) {
            val top = exactRoot(base.value.num, degree)
            val bottom = exactRoot(base.value.den, degree)
            if (top != null && bottom != null) return exact(Rational.of(top, bottom).pow(exponent.num.toInt()))
        }
        val x = dec(a)
        if (exponent.isWhole && steps < 1000) {
            val power = x.pow(steps, MathContext(working + 5))
            return approx(if (exponent.sign < 0) ONE.divide(power, mc) else power)
        }
        if (degree == 2 && steps < 1000) return positivePower(approx(BigMath(working + 5).sqrt(x)), Rational.of(exponent.num, BigInteger.ONE))
        return approx(math.pow(x, exponent.round(MathContext(working + 10))))
    }

    private fun exactRoot(n: BigInteger, degree: Int): BigInteger? {
        if (degree == 1 || n == BigInteger.ONE) return n
        if (n.bitLength() > 2000) return null
        val m = BigMath(n.bitLength() / 3 + 10)
        val root = m.root(BigDecimal(n), degree).setScale(0, RoundingMode.HALF_EVEN).toBigInteger()
        return root.takeIf { it.pow(degree) == n }
    }

    private fun tower(a: Num, b: Num): Num {
        val steps = int(b, 0..1000)
        var result: Num = Num.ONE
        repeat(steps) {
            BigMath.checkRunning()
            result = power(a, result)
        }
        return result
    }

    fun factorial(a: Num): Num {
        val whole = wholeOrNull(a) ?: return approx(math.gamma(dec(a) + ONE))
        if (whole.signum() < 0) undefined()
        if (whole.bitLength() > 20) tooLarge()
        return if (whole.toInt() < 1000) exact(Rational.of(BigMath.factorial(whole.toInt()), BigInteger.ONE))
        else approx(math.gamma(BigDecimal(whole) + ONE))
    }

    fun sqrt(a: Num): Num = if (a.sign < 0) undefined() else power(a, Num.Exact(Rational.of(1, 2)))

    fun floor(a: Num): Num {
        wholeOrNull(a)?.let { return Num.of(it) }
        return Num.of(if (a is Num.Exact) a.value.floor() else dec(a).setScale(0, RoundingMode.FLOOR).toBigInteger())
    }

    fun round(a: Num, places: Int): Num {
        val value = if (a is Num.Exact) a.value.toDecimalOrNull() ?: dec(a) else dec(a).round(MathContext(digits + 4))
        return Num.Exact(Rational.of(value.setScale(places, RoundingMode.HALF_UP)))
    }

    // ---- Angles

    fun toRadians(a: Num): BigDecimal = if (degrees) degreesToRadians(a) else dec(a)
    fun degreesToRadians(a: Num): BigDecimal = dec(a).multiply(math.pi).divide(BigDecimal(180), mc)
    fun fromRadians(a: BigDecimal): Num = approx(if (degrees) a.multiply(BigDecimal(180)).divide(math.pi, mc) else a)

    // The angle as a number of twelfths of a half turn, where many values are exact
    private fun twelfths(a: Num): Int? {
        if (a == Num.ZERO) return 0
        if (!degrees || a !is Num.Exact) return null
        val steps = a.value / Rational.of(15)
        return if (steps.isWhole) steps.num.mod(BigInteger.valueOf(24)).toInt() else null
    }

    private fun snap(x: BigDecimal): Num = if (x.abs() < tiny) Num.ZERO else approx(x)

    fun sin(a: Num): Num = when (twelfths(a)) {
        0, 12 -> Num.ZERO
        2, 10 -> Num.Exact(Rational.of(1, 2))
        6 -> Num.ONE
        14, 22 -> Num.Exact(Rational.of(-1, 2))
        18 -> Num.of(-1)
        else -> snap(math.sin(reducedRadians(a)))
    }

    fun cos(a: Num): Num = when (twelfths(a)) {
        0 -> Num.ONE
        4, 20 -> Num.Exact(Rational.of(1, 2))
        6, 18 -> Num.ZERO
        8, 16 -> Num.Exact(Rational.of(-1, 2))
        12 -> Num.of(-1)
        else -> snap(math.cos(reducedRadians(a)))
    }

    // Large angles keep their digits
    private fun reducedRadians(a: Num) =
        if (degrees && a is Num.Exact) degreesToRadians(modulo(a, Num.of(360))) else toRadians(a)

    fun tan(a: Num): Num = when (twelfths(a)) {
        3, 15 -> Num.ONE
        9, 21 -> Num.of(-1)
        else -> cos(a).let { if (it.isZero) undefined() else divide(sin(a), it) }
    }

    fun cot(a: Num): Num = sin(a).let { if (it.isZero) undefined() else if (cos(a).isZero) Num.ZERO else divide(Num.ONE, tan(a)) }

    // ---- Functions

    private fun call(node: Node.Call, variables: Map<String, Num>): Num {
        if (node.function in BOUND_VARIABLE) return calculus(node, variables)
        when (node.function) {
            "if" -> {
                if (node.args.size != 3) invalid()
                return evaluate(node.args[if (!evaluate(node.args[0], variables).isZero) 1 else 2], variables)
            }
            "iff" -> {
                if (node.args.isEmpty() || node.args.size % 2 != 0) invalid()
                for ((condition, value) in node.args.chunked(2)) if (!evaluate(condition, variables).isZero) return evaluate(value, variables)
                undefined()
            }
            "coalesce" -> {
                for (arg in node.args) try {
                    return evaluate(arg, variables)
                } catch (e: MathError) {
                    if (e.reason == MathError.Reason.INVALID) throw e
                }
                undefined()
            }
        }
        val args = node.args.map { evaluate(it, variables) }
        return library.call(node.function, args, this)
    }

    private fun calculus(node: Node.Call, variables: Map<String, Num>): Num {
        val args = node.args
        val name = (args.getOrNull(BOUND_VARIABLE.getValue(node.function)) as? Node.Name)?.name ?: invalid()
        val expression = args.getOrNull(expressionOf(node.function)) ?: invalid()
        fun value(place: Int) = evaluate(args.getOrNull(place) ?: invalid(), variables)
        fun at(x: Num) = evaluate(expression, variables + (name to x))
        fun size(range: IntRange) { if (args.size !in range) invalid() }

        return when (node.function) {
            "sum" -> { size(4..5); series(value(1), args[2], value2(args, 4, variables), variables) { at(it) }.sum }
            "prod" -> {
                size(4..5)
                terms(value(1), value(2), value2(args, 4, variables)).fold(Num.ONE as Num) { all, i -> multiply(all, at(i)) }
            }
            "avg", "vari", "stdi" -> {
                size(4..5)
                val values = terms(value(1), value(2), value2(args, 4, variables)).map { at(it) }.toList()
                library.call(when (node.function) { "avg" -> "mean"; "vari" -> "var"; else -> "std" }, values, this)
            }
            "mini", "maxi" -> {
                size(4..5)
                val from = value(1)
                val to = value(2)
                val step = value2(args, 4, variables) ?: divide(subtract(to, from), Num.of(1000))
                val values = terms(from, to, step).map { at(it) }.toList()
                library.call(if (node.function == "mini") "min" else "max", values, this)
            }
            "int" -> {
                size(4..4)
                Integration(this).integrate(bound(args[2], variables), bound(args[3], variables)) { at(approx(it)).let(::dec) }
            }
            "der", "der-", "der+" -> {
                size(2..3)
                val point = if (args.size == 3) value(2) else variables[name] ?: invalid()
                derivative(node.function, expression, name, 1, point, variables)
            }
            "dern" -> {
                size(3..4)
                val point = if (args.size == 4) value(3) else variables[name] ?: invalid()
                derivative("der", expression, name, int(value(1), 0..20), point, variables)
            }
            "diff", "difb" -> {
                size(2..4)
                val point = if (args.size > 2) value(2) else variables[name] ?: invalid()
                val step = value2(args, 3, variables) ?: Num.ONE
                if (node.function == "diff") subtract(at(add(point, step)), at(point)) else subtract(at(point), at(subtract(point, step)))
            }
            "solve" -> {
                size(4..4)
                Roots(this, library).inRange(expression, name, value(2), value(3), variables) ?: throw MathError(MathError.Reason.NO_SOLUTION)
            }
            "lim" -> { size(3..3); limit(expression, name, args[2], variables) }
            else -> invalid()
        }
    }

    private fun value2(args: List<Node>, place: Int, variables: Map<String, Num>) = args.getOrNull(place)?.let { evaluate(it, variables) }

    /** Null for infinity, with its sign. */
    private fun bound(node: Node, variables: Map<String, Num>): Bound = infinity(node)?.let { Bound(null, it) }
        ?: Bound(dec(evaluate(node, variables)), 0)

    private fun infinity(node: Node): Int? = when {
        node == Node.Constant("inf") -> 1
        node is Node.Negate && node.of == Node.Constant("inf") -> -1
        else -> null
    }

    private fun terms(from: Num, to: Num, step: Num?): Sequence<Num> {
        val upwards = compare(from, to) <= 0
        val by = step?.let { if (it.isZero) undefined() else if (upwards) abs(it) else negate(abs(it)) } ?: Num.of(if (upwards) 1 else -1)
        val count = floor(divide(subtract(to, from), by))
        if (count is Num.Exact && count.value.num >= BigInteger.valueOf(MAX_TERMS.toLong())) tooLarge()
        return generateSequence(from) { add(it, by) }.take(int(count) + 1).onEach { BigMath.checkRunning() }
    }

    private class Series(val sum: Num)

    private fun series(from: Num, toNode: Node, step: Num?, variables: Map<String, Num>, at: (Num) -> Num): Series {
        if (infinity(toNode) != 1) {
            val to = evaluate(toNode, variables)
            return Series(terms(from, to, step).fold(Num.ZERO as Num) { sum, i ->
                val next = add(sum, at(i))
                // Long fractions are slow and nobody sees them
                if (next is Num.Exact && next.value.den.bitLength() > 500) approx(dec(next)) else next
            })
        }

        // An endless sum has a result here if its terms get small fast enough
        var sum = ZERO
        var i = from
        var small = 0
        repeat(5000) {
            BigMath.checkRunning()
            val term = dec(at(i))
            sum = sum.add(term, mc)
            small = if (term.abs() <= sum.abs().movePointLeft(digits + 4)) small + 1 else 0
            if (small > 4) return Series(approx(sum))
            i = add(i, step ?: Num.ONE)
        }
        undefined()
    }

    private fun derivative(kind: String, expression: Node, name: String, order: Int, point: Num, variables: Map<String, Num>): Num {
        if (kind == "der") try {
            var result = expression
            repeat(order) { result = Symbolic(degrees).derivative(result, name) }
            return evaluate(result, variables + (name to point))
        } catch (e: Symbolic.Unknown) {
            // Not a formula that has rules, so it is calculated from values close to the point
        }

        // The digits that the small step costs are added first
        val wide = withDigits((order + 1) * (digits + 4))
        val h = ONE.movePointLeft(digits + 2)
        val start = wide.dec(point)
        val direction = if (kind == "der-") -1 else 1
        var sum = ZERO
        for (k in 0..order) {
            val offset = if (kind == "der") BigDecimal(k) - BigDecimal(order).divide(BigDecimal(2)) else BigDecimal(k * direction)
            val value = wide.dec(wide.evaluate(expression, variables + (name to wide.approx(start + h * offset))))
            val weight = BigDecimal(BigMath.binomial(order, k)).multiply(BigDecimal(if ((order - k) % 2 == 0) 1 else -1))
            sum += value * weight
        }
        val result = sum.divide(h.pow(order), wide.mc)
        return approx((if (direction < 0 && order % 2 == 1) result.negate() else result).round(MathContext(digits + 1)))
    }

    private fun limit(expression: Node, name: String, target: Node, variables: Map<String, Num>): Num {
        val wide = withDigits(digits * 4)
        val direction = infinity(target)
        fun at(x: BigDecimal) = wide.dec(wide.evaluate(expression, variables + (name to wide.approx(x))))
        fun same(a: BigDecimal, b: BigDecimal) = (a - b).abs() <= a.abs().max(ONE).movePointLeft(8)

        if (direction != null) {
            val near = at(ONE.movePointRight(digits + 1).multiply(BigDecimal(direction)))
            val far = at(ONE.movePointRight(digits + 3).multiply(BigDecimal(direction)))
            if (!same(near, far)) undefined()
            return approx(far.setScale(digits, RoundingMode.HALF_EVEN))
        }

        val point = wide.evaluate(target, variables)
        val step = ONE.movePointLeft(digits + 2)
        val left = at(wide.dec(point) - step)
        val right = at(wide.dec(point) + step)
        if (left.abs() > ONE.movePointRight(digits / 2) || !same(left, right)) undefined()
        return approx(left.add(right).divide(BigDecimal(2)).setScale(digits, RoundingMode.HALF_EVEN))
    }
}

/** One end of an integral, or infinity if [value] is null. */
class Bound(val value: BigDecimal?, val infinity: Int)
