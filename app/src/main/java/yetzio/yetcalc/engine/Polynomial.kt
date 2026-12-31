package yetzio.yetcalc.engine

import java.math.BigInteger

private const val MAX_TERMS = 2000

/** A sum of products of variables with exact factors. The keys are the exponents of the variables. */
class Polynomial private constructor(val terms: Map<Map<String, Int>, Rational>) {
    val isZero get() = terms.isEmpty()
    val variables: Set<String> get() = terms.keys.flatMapTo(sortedSetOf()) { it.keys }
    val degree get() = terms.keys.maxOfOrNull { it.values.sum() } ?: 0

    fun constantOrNull(): Rational? = if (isZero) Rational.ZERO else terms[emptyMap()]?.takeIf { terms.size == 1 }
    fun degree(x: String) = terms.keys.maxOfOrNull { it[x] ?: 0 } ?: 0

    operator fun plus(o: Polynomial): Polynomial {
        val sum = HashMap(terms)
        for ((key, value) in o.terms) sum[key] = (sum[key] ?: Rational.ZERO) + value
        return of(sum)
    }

    operator fun unaryMinus() = Polynomial(terms.mapValues { -it.value })
    operator fun minus(o: Polynomial) = this + -o
    fun times(factor: Rational) = of(terms.mapValues { it.value * factor })

    operator fun times(o: Polynomial): Polynomial {
        if (terms.size.toLong() * o.terms.size > MAX_TERMS) tooLarge()
        val product = HashMap<Map<String, Int>, Rational>()
        for ((a, x) in terms) for ((b, y) in o.terms) {
            val key = java.util.TreeMap(a)
            for ((name, power) in b) key[name] = (key[name] ?: 0) + power
            product[key] = (product[key] ?: Rational.ZERO) + x * y
        }
        return of(product)
    }

    fun pow(n: Int) = (1..n).fold(ONE) { all, _ -> all * this }

    /** The factors of 1, x, x^2, ... which can have other variables in them. */
    fun coefficients(x: String): List<Polynomial> {
        val parts = List(degree(x) + 1) { HashMap<Map<String, Int>, Rational>() }
        for ((key, value) in terms) parts[key[x] ?: 0][key - x] = value
        return parts.map { of(it) }
    }

    /** The factors as numbers, null if there are other variables. */
    fun numbers(x: String): List<Rational>? = coefficients(x).map { it.constantOrNull() ?: return null }

    /** The square root, if this is only one term that is a square. */
    fun rootOrNull(): Polynomial? {
        if (isZero) return ZERO
        val (key, value) = terms.entries.singleOrNull() ?: return null
        val root = value.takeIf { it.sign > 0 }?.rootOrNull() ?: return null
        return if (key.values.any { it % 2 != 0 }) null else Polynomial(mapOf(key.mapValues { it.value / 2 } to root))
    }

    /** Takes these powers of variables out of every term. */
    fun divideBy(powers: Map<String, Int>) = Polynomial(terms.mapKeys { (key, _) ->
        key.mapValues { (name, n) -> n - (powers[name] ?: 0) }.filterValues { it > 0 }
    })

    /** The largest number that leaves only whole factors, with the sign of the first term. */
    fun content(): Rational {
        val top = terms.values.fold(BigInteger.ZERO) { all, x -> all.gcd(x.num) }
        val bottom = terms.values.fold(BigInteger.ONE) { all, x -> all * x.den / all.gcd(x.den) }
        if (isZero) return Rational.ONE
        val name = variables.singleOrNull()
        val isNegative = if (name == null) terms.values.all { it.sign < 0 } else coefficients(name).last().terms.values.first().sign < 0
        return Rational.of(if (isNegative) top.negate() else top, bottom)
    }

    fun toNode(): Node {
        if (isZero) return Node.ZERO
        val sorted = terms.entries.sortedWith(compareByDescending<Map.Entry<Map<String, Int>, Rational>> { it.key.values.sum() }
            .thenComparator { a, b ->
                for (name in (a.key.keys + b.key.keys).sorted()) {
                    val order = (b.key[name] ?: 0).compareTo(a.key[name] ?: 0)
                    if (order != 0) return@thenComparator order
                }
                0
            })
        var result: Node? = null
        for ((key, value) in sorted) {
            val names = key.entries.map { (name, power) ->
                if (power == 1) Node.Name(name) else Node.Binary(Op.POWER, Node.Name(name), Node.number(power.toLong()))
            }.reduceOrNull<Node, Node> { a, b -> Node.Binary(Op.MULTIPLY, a, b) }
            val before = result
            val size = value.abs()
            val part = when {
                names == null -> Node.Number(size)
                size.isOne -> names
                size.isWhole -> Node.Binary(Op.MULTIPLY, Node.Number(size), names)
                // 3x/4 is easier to read than (3/4)*x
                else -> Node.Binary(Op.DIVIDE,
                    if (size.num == BigInteger.ONE) names else Node.Binary(Op.MULTIPLY, Node.Number(Rational.of(size.num, BigInteger.ONE)), names),
                    Node.Number(Rational.of(size.den, BigInteger.ONE)))
            }
            result = if (before == null) { if (value.sign < 0) if (part is Node.Number) Node.Number(-part.value) else Node.Negate(part) else part } else Node.Binary(if (value.sign < 0) Op.SUBTRACT else Op.ADD, before, part)
        }
        return result!!
    }

    override fun equals(other: Any?) = other is Polynomial && terms == other.terms
    override fun hashCode() = terms.hashCode()

    companion object {
        val ZERO = Polynomial(emptyMap())
        val ONE = Polynomial(mapOf(emptyMap<String, Int>() to Rational.ONE))

        private fun of(terms: Map<Map<String, Int>, Rational>) = Polynomial(terms.filterValues { !it.isZero })
        fun of(value: Rational) = of(mapOf(emptyMap<String, Int>() to value))
        fun of(name: String) = Polynomial(mapOf(mapOf(name to 1) to Rational.ONE))

        fun of(name: String, factors: List<Rational>) =
            of(factors.withIndex().associate { (i, factor) -> (if (i == 0) emptyMap() else mapOf(name to i)) to factor })

        /**
         * The expression as one fraction of polynomials, null if it has anything else in it. Such parts can also get a name
         * from [other] and count as a variable.
         */
        fun fraction(node: Node, other: ((Node) -> String)? = null): Pair<Polynomial, Polynomial>? = when (node) {
            is Node.Number -> Pair(of(node.value), ONE)
            is Node.Name -> Pair(of(node.name), ONE)
            is Node.Negate -> fraction(node.of, other)?.let { (a, b) -> Pair(-a, b) }
            is Node.Percent -> fraction(node.of, other)?.let { (a, b) -> Pair(a, b.times(Rational.of(100))) }
            is Node.Binary -> {
                val left = fraction(node.left, other)
                val right = if (left == null) null else fraction(node.right, other)
                if (left == null || right == null) null else combine(node.op, left, right)
            }
            else -> null
        } ?: other?.let { Pair(of(it(node)), ONE) }

        private fun combine(op: Op, x: Pair<Polynomial, Polynomial>, y: Pair<Polynomial, Polynomial>): Pair<Polynomial, Polynomial>? {
            val (a, b) = x
            val (c, d) = y
            return when (op) {
                Op.ADD -> if (b == d) Pair(a + c, b) else Pair(a * d + c * b, b * d)
                Op.SUBTRACT -> if (b == d) Pair(a - c, b) else Pair(a * d - c * b, b * d)
                Op.MULTIPLY -> Pair(a * c, b * d)
                Op.DIVIDE -> if (c.isZero) null else Pair(a * d, b * c)
                Op.POWER -> {
                    val n = c.constantOrNull()?.takeIf { d == ONE }?.toIntOrNull()
                    if (n == null || n !in -60..60 || (n < 0 && a.isZero)) null
                    else if (n >= 0) Pair(a.pow(n), b.pow(n)) else Pair(b.pow(-n), a.pow(-n))
                }
                else -> null
            }
        }
    }
}

/** Polynomials of one variable as a list of the factors of 1, x, x^2, ... */
internal object Univariate {
    fun valueAt(c: List<Rational>, x: Rational) = c.foldRight(Rational.ZERO) { a, sum -> sum * x + a }
    fun derivative(c: List<Rational>) = c.drop(1).mapIndexed { i, a -> a * Rational.of(i + 1L) }

    /** The quotient and what is left. */
    fun divide(a: List<Rational>, b: List<Rational>): Pair<List<Rational>, List<Rational>> {
        val rest = a.toMutableList()
        val quotient = MutableList(maxOf(a.size - b.size + 1, 1)) { Rational.ZERO }
        for (i in a.size - b.size downTo 0) {
            val factor = rest[i + b.size - 1] / b.last()
            quotient[i] = factor
            for (k in b.indices) rest[i + k] = rest[i + k] - factor * b[k]
        }
        return Pair(quotient, rest.dropLastWhile { it.isZero })
    }

    fun gcd(x: List<Rational>, y: List<Rational>): List<Rational> {
        var a = x.dropLastWhile { it.isZero }
        var b = y.dropLastWhile { it.isZero }
        while (b.isNotEmpty()) {
            val next = divide(a, b).second
            a = b
            b = next.map { it / next.last() }
        }
        return if (a.isEmpty()) listOf(Rational.ONE) else a
    }
}
