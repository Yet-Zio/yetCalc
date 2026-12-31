package yetzio.yetcalc.engine

import java.math.BigDecimal
import java.math.BigDecimal.ONE
import java.math.BigInteger
import kotlin.random.Random

/** A function that is defined by an expression, for example by an extension. */
class CustomFunction(val parameters: List<String>, val body: Node)

/**
 * All functions and constants. [customFunctions] and [customConstants] come on top of the ones that are built in, and cannot
 * replace them.
 */
class Library(
    private val customFunctions: Map<String, CustomFunction> = emptyMap(),
    private val customConstants: Map<String, Node> = emptyMap()
) : Names {
    // Results that were rounded for display, so that 1/3 = and then *3 gives 1
    private val rounded = object : LinkedHashMap<String, Num>() {
        override fun removeEldestEntry(eldest: Map.Entry<String, Num>) = size > 50
    }

    fun remember(text: String, value: Num) = synchronized(rounded) {
        rounded[text.removePrefix("-")] = when (value) {
            is Num.Exact -> Num.Exact(value.value.abs())
            is Num.Approx -> Num.Approx(value.value.abs())
        }
    }

    internal fun recall(number: Node.Number): Num? = if (number.text.length < 6) null else synchronized(rounded) { rounded[number.text] }

    /** The same functions and more, which can still change while expressions are read. */
    fun withFunctions(more: Map<String, CustomFunction>) = Library(LayeredMap(more, customFunctions), customConstants)

    private class LayeredMap<K, V>(private val top: Map<K, V>, private val below: Map<K, V>) : AbstractMap<K, V>() {
        override val entries get() = (below + top).entries
        override fun get(key: K) = top[key] ?: below[key]
        override fun containsKey(key: K) = key in top || key in below
    }

    override fun isFunction(name: String) = name in FUNCTIONS || name in BOUND_VARIABLE || name in SPECIAL || name in customFunctions
    override fun isConstant(name: String) = name in CONSTANTS || name in customConstants

    fun constant(name: String, evaluator: Evaluator): Num {
        CONSTANTS[name]?.let { return it(evaluator) }
        return evaluator.evaluate(customConstants[name] ?: invalid())
    }

    fun call(name: String, args: List<Num>, evaluator: Evaluator): Num {
        FUNCTIONS[name]?.let {
            if (args.size !in it.arguments) invalid()
            return it.calculate(evaluator, args)
        }
        val custom = customFunctions[name] ?: invalid()
        if (args.size != custom.parameters.size) invalid()
        // A function that calls itself never ends
        if (++evaluator.calls > 100) tooLarge()
        try {
            return evaluator.evaluate(custom.body, custom.parameters.zip(args).toMap())
        } finally {
            evaluator.calls--
        }
    }

    fun custom(name: String) = customFunctions[name]

    internal class Function(val arguments: IntRange, val calculate: Evaluator.(List<Num>) -> Num)

    companion object {
        private val SPECIAL = setOf("if", "iff", "coalesce", "cbrt", "root4", "simplify", "expand", "factor")
        private val ANY = 1..Int.MAX_VALUE

        /** The names of the built in functions. */
        val functionNames: Set<String> get() = FUNCTIONS.keys + BOUND_VARIABLE.keys + SPECIAL

        private val FUNCTIONS = HashMap<String, Function>()

        private fun define(vararg names: String, arguments: IntRange = 1..1, calculate: Evaluator.(List<Num>) -> Num) {
            for (name in names) FUNCTIONS[name] = Function(arguments, calculate)
        }

        /** A function of one number that is not exact. */
        private fun real(vararg names: String, calculate: BigMath.(BigDecimal) -> BigDecimal) =
            define(*names) { approx(math.calculate(dec(it[0]))) }

        private fun Evaluator.half() = Num.Exact(Rational.of(1, 2))
        private fun Evaluator.inverse(x: Num) = if (x.isZero) undefined() else divide(Num.ONE, x)
        private fun Evaluator.total(values: List<Num>) = values.fold(Num.ZERO as Num) { a, b -> add(a, b) }
        private fun Evaluator.mean(values: List<Num>) = divide(total(values), Num.of(values.size.toLong()))
        private fun Evaluator.variance(values: List<Num>, all: Boolean = false): Num {
            if (values.size < 2 && !all) undefined()
            val mean = mean(values)
            val squares = values.map { subtract(it, mean).let { d -> multiply(d, d) } }
            return divide(total(squares), Num.of(values.size - if (all) 0L else 1L))
        }
        private fun Evaluator.sorted(values: List<Num>) = values.sortedWith { a, b -> compare(a, b) }
        private fun Evaluator.quantile(values: List<Num>, part: Num): Num {
            if (part.sign < 0 || compare(part, Num.ONE) > 0) undefined()
            val sorted = sorted(values)
            val place = multiply(part, Num.of(values.size - 1L))
            val below = int(floor(place))
            val above = minOf(below + 1, values.size - 1)
            return add(sorted[below], multiply(subtract(place, Num.of(below.toLong())), subtract(sorted[above], sorted[below])))
        }

        private fun Evaluator.choose(n: Num, k: Num): Num {
            val count = int(k, Int.MIN_VALUE..100_000)
            if (count < 0) return Num.ZERO
            val whole = wholeOrNull(n)
            if (whole != null && whole.signum() >= 0) {
                val rest = whole - BigInteger.valueOf(count.toLong())
                if (rest.signum() < 0) return Num.ZERO
                if (rest < BigInteger.valueOf(count.toLong())) return choose(n, Num.of(rest))
            }
            var result: Num = Num.ONE
            for (i in 0 until count) {
                BigMath.checkRunning()
                result = divide(multiply(result, subtract(n, Num.of(i.toLong()))), Num.of(i + 1L))
            }
            return result
        }

        private fun Evaluator.powerOf(base: Long, exponent: Int) = Num.of(BigInteger.valueOf(base).pow(exponent))

        private fun isPrime(n: BigInteger) = n.bitLength() > 1 && n.isProbablePrime(60)

        /** The prime factors and how often they are in [n], which has to be positive. */
        fun factorize(n: BigInteger): Map<BigInteger, Int> {
            val factors = java.util.TreeMap<BigInteger, Int>()
            var rest = n
            for (p in 2L..20_000L) {
                val prime = BigInteger.valueOf(p)
                while (rest.mod(prime).signum() == 0) {
                    factors.merge(prime, 1, Int::plus)
                    rest /= prime
                }
                if (rest == BigInteger.ONE) return factors
            }
            val open = ArrayDeque(listOf(rest))
            while (open.isNotEmpty()) {
                val m = open.removeLast()
                if (m == BigInteger.ONE) continue
                if (isPrime(m)) { factors.merge(m, 1, Int::plus); continue }
                val divisor = findDivisor(m)
                open += divisor
                open += m / divisor
            }
            return factors
        }

        // The rho method of Pollard
        private fun findDivisor(n: BigInteger): BigInteger {
            var c = BigInteger.ONE
            while (true) {
                var x = BigInteger.valueOf(2)
                var y = x
                var steps = 0
                while (true) {
                    if (++steps % 256 == 0) BigMath.checkRunning()
                    if (steps > 4_000_000) tooLarge()
                    x = (x * x + c).mod(n)
                    y = (y * y + c).mod(n)
                    y = (y * y + c).mod(n)
                    val gcd = (x - y).gcd(n)
                    if (gcd == n) break
                    if (gcd != BigInteger.ONE) return gcd
                }
                c += BigInteger.ONE
            }
        }

        private fun Evaluator.normalCdf(z: BigDecimal): Num {
            val scaled = z.divide(math.sqrt(BigDecimal(2)), math.mc)
            return approx(math.erfc(scaled.negate()).divide(BigDecimal(2), math.mc))
        }

        private fun Evaluator.spread(args: List<Num>): Triple<Num, Num, Num> {
            val mean = args.getOrNull(1) ?: Num.ZERO
            val deviation = args.getOrNull(2) ?: Num.ONE
            if (deviation.sign <= 0) undefined()
            return Triple(args[0], mean, deviation)
        }

        init {
            // Angles
            define("sin") { sin(it[0]) }
            define("cos") { cos(it[0]) }
            define("tan", "tg") { tan(it[0]) }
            define("cot", "ctan", "ctg") { cot(it[0]) }
            define("sec") { inverse(cos(it[0])) }
            define("csc", "cosec") { inverse(sin(it[0])) }
            define("arcsin", "asin", "arsin") { fromRadians(math.asin(dec(it[0]))) }
            define("arccos", "acos", "arcos") { fromRadians(math.acos(dec(it[0]))) }
            define("arctan", "atan", "arctg", "atg") { fromRadians(math.atan(dec(it[0]))) }
            define("arccot", "acot", "actan", "arcctg", "actg", "arcctan") {
                fromRadians(math.pi.divide(BigDecimal(2), math.mc).subtract(math.atan(dec(it[0])), math.mc))
            }
            define("arcsec", "asec") { fromRadians(math.acos(dec(inverse(it[0])))) }
            define("arccsc", "acsc", "arccosec") { fromRadians(math.asin(dec(inverse(it[0])))) }
            define("atan2", "arctan2", arguments = 2..2) { fromRadians(math.atan2(dec(it[0]), dec(it[1]))) }
            define("rad") { if (it[0].isZero) Num.ZERO else approx(degreesToRadians(it[0])) }
            define("deg") { if (it[0].isZero) Num.ZERO else approx(dec(it[0]).multiply(BigDecimal(180)).divide(math.pi, math.mc)) }
            define("grad") {
                if (degrees) multiply(it[0], Num.Exact(Rational.of(10, 9)))
                else if (it[0].isZero) Num.ZERO else approx(dec(it[0]).multiply(BigDecimal(200)).divide(math.pi, math.mc))
            }

            // Hyperbolic functions
            real("sinh") { sinh(it) }
            real("cosh") { cosh(it) }
            real("tanh", "tgh") { tanh(it) }
            define("coth", "ctanh", "ctgh") { inverse(approx(math.tanh(dec(it[0])))) }
            define("sech") { inverse(approx(math.cosh(dec(it[0])))) }
            define("csch", "cosech") { inverse(approx(math.sinh(dec(it[0])))) }
            real("arcsinh", "asinh", "arsinh") { asinh(it) }
            real("arccosh", "acosh", "arcosh") { acosh(it) }
            real("arctanh", "atanh", "artanh") { atanh(it) }
            define("arccoth", "acoth", "arcoth") { approx(math.atanh(dec(inverse(it[0])))) }
            define("arcsech", "asech", "arsech") { approx(math.acosh(dec(inverse(it[0])))) }
            define("arccsch", "acsch", "arcsch") { approx(math.asinh(dec(inverse(it[0])))) }

            // Powers and logarithms
            real("ln") { ln(it) }
            define("log2") { log(Num.of(2), it[0]) }
            define("log10", "lg") { log(Num.of(10), it[0]) }
            define("log", arguments = 1..2) { if (it.size == 1) log(Num.of(10), it[0]) else log(it[0], it[1]) }
            define("exp") { if (it[0].isZero) Num.ONE else approx(math.exp(dec(it[0]))) }
            define("sqrt") { sqrt(it[0]) }
            define("root", arguments = 2..2) {
                val degree = int(it[0], 1..100_000)
                power(it[1], Num.Exact(Rational.of(1, degree.toLong())))
            }
            define("hypot", arguments = 2..2) { sqrt(add(multiply(it[0], it[0]), multiply(it[1], it[1]))) }

            // Signs and rounding
            define("abs") { abs(it[0]) }
            define("sgn", "sign") { Num.of(it[0].sign.toLong()) }
            define("floor") { floor(it[0]) }
            define("ceil") { negate(floor(negate(it[0]))) }
            define("trunc") { if (it[0].sign < 0) negate(floor(negate(it[0]))) else floor(it[0]) }
            define("frac") { subtract(it[0], if (it[0].sign < 0) negate(floor(negate(it[0]))) else floor(it[0])) }
            define("round", arguments = 1..2) { round(it[0], if (it.size == 2) int(it[1], -1000..1000) else 0) }
            define("not") { Num.of(it[0].isZero) }
            define("sinc", "Sa", "sa") {
                val x = dec(it[0])
                if (x.signum() == 0) Num.ONE else if (BigMath.isWhole(x)) Num.ZERO
                else math.pi.multiply(x).let { angle -> approx(math.sin(angle).divide(angle, math.mc)) }
            }
            define("Sinc") {
                val x = dec(it[0])
                if (x.signum() == 0) Num.ONE else approx(math.sin(x).divide(x, math.mc))
            }

            // Special functions
            define("Gamma", "gamma") {
                val whole = wholeOrNull(it[0])
                if (whole != null) factorial(subtract(it[0], Num.ONE)) else approx(math.gamma(dec(it[0])))
            }
            define("logGamma", "lnGamma") {
                val x = dec(it[0])
                if (x.signum() > 0) approx(math.lnGamma(x)) else approx(math.ln(math.gamma(x).abs()))
            }
            define("sgnGamma") { if (it[0].sign > 0) Num.ONE else Num.of(math.gamma(dec(it[0])).signum().toLong()) }
            real("diGamma", "digamma", "psi") { digamma(it) }
            define("GammaP", "RegL", arguments = 2..2) { approx(math.gammaP(dec(it[0]), dec(it[1]))) }
            define("GammaQ", "RegU", arguments = 2..2) { approx(math.gammaQ(dec(it[0]), dec(it[1]))) }
            define("GammaL", arguments = 2..2) { approx(math.gammaP(dec(it[0]), dec(it[1])).multiply(math.gamma(dec(it[0])))) }
            define("GammaU", arguments = 2..2) { approx(math.gammaQ(dec(it[0]), dec(it[1])).multiply(math.gamma(dec(it[0])))) }
            define("Beta", "beta", arguments = 2..2) { approx(math.exp(math.lnBeta(dec(it[0]), dec(it[1])))) }
            define("logBeta", arguments = 2..2) { approx(math.lnBeta(dec(it[0]), dec(it[1]))) }
            define("BetaReg", "BetaI", arguments = 3..3) { approx(math.betaRegularized(dec(it[0]), dec(it[1]), dec(it[2]))) }
            define("BetaInc", arguments = 3..3) {
                approx(math.betaRegularized(dec(it[0]), dec(it[1]), dec(it[2])).multiply(math.exp(math.lnBeta(dec(it[1]), dec(it[2])))))
            }
            real("erf") { erf(it) }
            real("erfc") { erfc(it) }
            real("erfInv") { erfInverse(it) }
            real("erfcInv") { erfcInverse(it) }
            real("LambW0", "LambW") { lambertW(it, false) }
            real("LambW1") { lambertW(it, true) }
            real("Ei") { expIntegral(it) }
            define("li") { if (it[0].isZero) Num.ZERO else approx(math.expIntegral(math.ln(dec(it[0])))) }
            define("Li") {
                val two = math.expIntegral(math.ln2)
                if (it[0].isZero) approx(two.negate()) else subtract(approx(math.expIntegral(math.ln(dec(it[0])))), approx(two))
            }
            define("zeta") { approx(zeta(math, dec(it[0]))) }

            // Whole numbers
            define("mod", arguments = 2..2) { modulo(it[0], it[1]) }
            define("gcd", arguments = ANY) { args -> Num.of(args.map { whole(it).abs() }.reduce { a, b -> a.gcd(b) }) }
            define("lcm", arguments = ANY) { args ->
                Num.of(args.map { whole(it).abs() }.reduce { a, b -> if (a.signum() == 0 || b.signum() == 0) BigInteger.ZERO else a * b / a.gcd(b) })
            }
            define("ispr", "isprime") { x -> Num.of(wholeOrNull(x[0])?.let(::isPrime) == true) }
            define("Pi", "primes") { x ->
                val limit = int(floor(x[0]), Int.MIN_VALUE..5_000_000)
                val sieve = BooleanArray(maxOf(limit + 1, 0))
                var count = 0L
                for (n in 2..limit) if (!sieve[n]) {
                    count++
                    for (m in n.toLong() * n..limit step n.toLong()) sieve[m.toInt()] = true
                }
                Num.of(count)
            }
            define("nextprime") { x -> Num.of(generateSequence(floor(x[0]).let(::whole) + BigInteger.ONE) { it + BigInteger.ONE }.first(::isPrime)) }
            define("nfact") { x -> whole(x[0]).abs().let { if (it.bitLength() < 2) Num.ZERO else Num.of(factorize(it).size.toLong()) } }
            define("ndiv") { x ->
                val n = whole(x[0]).abs()
                if (n.signum() == 0) undefined()
                Num.of(factorize(n).values.fold(1L) { all, power -> all * (power + 1) })
            }
            define("phi") { x ->
                val n = whole(x[0])
                if (n.signum() <= 0) undefined()
                Num.of(factorize(n).keys.fold(n) { all, p -> all / p * (p - BigInteger.ONE) })
            }
            define("ndig10") { x -> Num.of(whole(x[0]).abs().toString().length.toLong()) }
            define("dig10", arguments = 2..2) { x ->
                val text = whole(x[0]).abs().toString()
                val place = int(x[1])
                Num.of((text.getOrNull(if (place > 0) place - 1 else text.length - 1 + place) ?: undefined()).digitToInt().toLong())
            }
            define("base", arguments = 2..Int.MAX_VALUE) { x -> x.drop(1).fold(Num.ZERO as Num) { all, digit -> add(multiply(all, x[0]), digit) } }

            // Counting
            define("nCk", "nCr", "C", arguments = 2..2) { choose(it[0], it[1]) }
            define("nPk", "nPr", arguments = 2..2) {
                val count = int(it[1], Int.MIN_VALUE..100_000)
                if (count < 0) Num.ZERO else (0 until count).fold(Num.ONE as Num) { all, i -> multiply(all, subtract(it[0], Num.of(i.toLong()))) }
            }
            define("Fib", "fib") { fibonacci(int(it[0], 0..100_000), Num.ZERO, Num.ONE) }
            define("Luc") { fibonacci(int(it[0], 0..100_000), Num.of(2), Num.ONE) }
            define("Bell") {
                val n = int(it[0], 0..500)
                (0..n).fold(Num.ZERO as Num) { all, k -> add(all, stirlingSecond(n, k)) }
            }
            define("Stirl1", arguments = 2..2) {
                val n = int(it[0], 0..500)
                val k = int(it[1])
                var row = listOf(BigInteger.ONE)
                for (m in 0 until n) row = List(row.size + 1) { i ->
                    (row.getOrNull(i - 1) ?: BigInteger.ZERO) + (row.getOrNull(i) ?: BigInteger.ZERO) * BigInteger.valueOf(m.toLong())
                }
                Num.of(row.getOrNull(k) ?: BigInteger.ZERO)
            }
            define("Stirl2", arguments = 2..2) { stirlingSecond(int(it[0], 0..500), int(it[1])) }
            define("Worp", arguments = 2..2) {
                val n = int(it[0], 0..500)
                val k = int(it[1], 0..500)
                var sum = BigInteger.ZERO
                for (j in 0..k) {
                    val term = BigInteger.valueOf(j + 1L).pow(n) * BigMath.binomial(k, j)
                    sum = if ((k + j) % 2 == 0) sum + term else sum - term
                }
                Num.of(sum)
            }
            define("Bern", arguments = 2..2) {
                val m = int(it[0], 0..200)
                (0..m).fold(Num.ZERO as Num) { all, k ->
                    val factor = BigMath.bernoulli(k) * Rational.of(BigMath.binomial(m, k), BigInteger.ONE)
                    if (factor.isZero) all else add(all, multiply(Num.Exact(factor), if (m == k) Num.ONE else power(it[1], Num.of(m - k.toLong()))))
                }
            }
            define("Euler", arguments = 2..2) {
                val n = int(it[0], 0..500)
                val k = int(it[1])
                var sum = BigInteger.ZERO
                for (j in 0..k) {
                    val term = BigMath.binomial(n + 1, j) * BigInteger.valueOf(k + 1L - j).pow(n)
                    sum = if (j % 2 == 0) sum + term else sum - term
                }
                Num.of(if (k < 0 || k >= maxOf(n, 1)) BigInteger.ZERO else sum)
            }
            define("harm") {
                if (it[0].sign <= 0) Num.ZERO
                else if (wholeOrNull(it[0]) != null) harmonic(int(it[0], 0..100_000), Num.ONE)
                else approx(math.digamma(dec(it[0]) + ONE).add(math.eulerGamma))
            }
            define("Harm", arguments = 2..2) { harmonic(int(it[1], 0..100_000), it[0]) }
            define("KDelta", arguments = 2..Int.MAX_VALUE) { x -> Num.of(x.all { compare(it, x[0]) == 0 }) }

            // Lists of numbers
            define("min", arguments = ANY) { x -> x.reduce { a, b -> if (compare(a, b) <= 0) a else b } }
            define("max", arguments = ANY) { x -> x.reduce { a, b -> if (compare(a, b) >= 0) a else b } }
            define("argmin", arguments = ANY) { x -> Num.of(x.indices.reduce { a, b -> if (compare(x[b], x[a]) < 0) b else a } + 1L) }
            define("argmax", arguments = ANY) { x -> Num.of(x.indices.reduce { a, b -> if (compare(x[b], x[a]) > 0) b else a } + 1L) }
            define("add", arguments = ANY) { total(it) }
            define("multi", arguments = ANY) { x -> x.reduce { a, b -> multiply(a, b) } }
            define("mean", arguments = ANY) { mean(it) }
            define("geomean", arguments = ANY) { x -> power(x.reduce { a, b -> multiply(a, b) }, Num.Exact(Rational.of(1, x.size.toLong()))) }
            define("harmean", arguments = ANY) { x -> inverse(mean(x.map { inverse(it) })) }
            define("var", arguments = ANY) { variance(it) }
            define("std", arguments = ANY) { sqrt(variance(it)) }
            define("varp", arguments = ANY) { variance(it, true) }
            define("stdp", arguments = ANY) { sqrt(variance(it, true)) }
            define("med", "median", arguments = ANY) { quantile(it, half()) }
            define("quant", arguments = 2..Int.MAX_VALUE) { quantile(it.drop(1), it[0]) }
            define("mode", arguments = ANY) { x -> x.maxByOrNull { a -> x.count { compare(a, it) == 0 } }!! }
            define("ndist", arguments = ANY) { x ->
                Num.of(x.indices.count { i -> (0 until i).none { compare(x[i], x[it]) == 0 } }.toLong())
            }
            define("ConFrac", arguments = ANY) { x -> x.dropLast(1).foldRight(x.last()) { a, rest -> add(a, inverse(rest)) } }
            define("ConPol", arguments = ANY) { x ->
                var before: Num = Num.ONE
                var now = x[0]
                for (a in x.drop(1)) { val next = add(multiply(a, now), before); before = now; now = next }
                now
            }

            // Probability
            define("chi", arguments = 3..3) { Num.of(compare(it[0], it[1]) > 0 && compare(it[0], it[2]) < 0) }
            define("pUni", arguments = 3..3) {
                if (compare(it[0], it[1]) < 0 || compare(it[0], it[2]) > 0) Num.ZERO else inverse(subtract(it[2], it[1]))
            }
            define("cUni", arguments = 3..3) {
                if (compare(it[0], it[1]) <= 0) Num.ZERO else if (compare(it[0], it[2]) >= 0) Num.ONE
                else divide(subtract(it[0], it[1]), subtract(it[2], it[1]))
            }
            define("qUni", arguments = 3..3) {
                if (it[0].sign < 0 || compare(it[0], Num.ONE) > 0) undefined()
                add(it[1], multiply(it[0], subtract(it[2], it[1])))
            }
            define("pNor", arguments = 1..3) { args ->
                val (x, mean, deviation) = spread(args)
                val z = dec(divide(subtract(x, mean), deviation))
                val bell = math.exp(z.multiply(z).divide(BigDecimal(-2), math.mc)).divide(math.sqrt(math.pi.multiply(BigDecimal(2))), math.mc)
                divide(approx(bell), deviation)
            }
            define("cNor", arguments = 1..3) { args ->
                val (x, mean, deviation) = spread(args)
                normalCdf(dec(divide(subtract(x, mean), deviation)))
            }
            define("qNor", arguments = 1..3) { args ->
                val (q, mean, deviation) = spread(args)
                val z = math.erfcInverse(dec(q).multiply(BigDecimal(2))).multiply(math.sqrt(BigDecimal(2))).negate()
                add(mean, multiply(deviation, approx(z)))
            }
            define("binompdf", arguments = 3..3) { binomialPart(it[0], it[1], it[2]) }
            define("binomcdf", arguments = 3..3) { x ->
                (0..int(x[0], -1..100_000)).fold(Num.ZERO as Num) { all, k -> add(all, binomialPart(Num.of(k.toLong()), x[1], x[2])) }
            }
            define("poissonpdf", arguments = 2..2) { poissonPart(int(it[0], 0..100_000), it[1]) }
            define("poissoncdf", arguments = 2..2) { x ->
                (0..int(x[0], 0..100_000)).fold(Num.ZERO as Num) { all, k -> add(all, poissonPart(k, x[1])) }
            }
            define("tcdf", arguments = 2..2) {
                val t = dec(it[0])
                val n = dec(it[1])
                if (n.signum() <= 0) undefined()
                val tail = math.betaRegularized(n.divide(n + t * t, math.mc), n.divide(BigDecimal(2)), BigDecimal("0.5")).divide(BigDecimal(2), math.mc)
                approx(if (t.signum() > 0) ONE - tail else tail)
            }
            define("chi2cdf", arguments = 2..2) {
                if (it[0].sign <= 0) Num.ZERO else approx(math.gammaP(dec(it[1]).divide(BigDecimal(2)), dec(it[0]).divide(BigDecimal(2))))
            }
            define("rand", arguments = 0..0) { Num.Exact(Rational.of(BigDecimal.valueOf(Random.nextLong(1_000_000_000_000L), 12))) }
            define("rUni", arguments = 2..2) {
                add(it[0], multiply(subtract(it[1], it[0]), Num.Exact(Rational.of(BigDecimal.valueOf(Random.nextLong(1_000_000_000_000L), 12)))))
            }
            define("rUnid", "randint", arguments = 2..2) {
                val from = int(it[0], Int.MIN_VALUE..Int.MAX_VALUE).toLong()
                val to = int(it[1], Int.MIN_VALUE..Int.MAX_VALUE).toLong()
                if (from > to) undefined()
                Num.of(Random.nextLong(from, to + 1))
            }

            // Money: the rate is for one period
            define("pmt", arguments = 3..3) {
                if (it[0].isZero) divide(it[2], it[1])
                else divide(multiply(it[2], it[0]), subtract(Num.ONE, power(add(Num.ONE, it[0]), negate(it[1]))))
            }
            define("fv", arguments = 3..3) { multiply(it[2], power(add(Num.ONE, it[0]), it[1])) }
            define("pv", arguments = 3..3) { divide(it[2], power(add(Num.ONE, it[0]), it[1])) }
        }

        private fun Evaluator.log(base: Num, x: Num): Num {
            if (x.sign <= 0 || base.sign <= 0 || compare(base, Num.ONE) == 0) undefined()
            val result = approx(math.ln(dec(x)).divide(math.ln(dec(base)), math.mc))
            // log2(8) is exactly 3
            val whole = wholeOrNull(result)
            return if (whole != null && whole.bitLength() < 14 && compare(power(base, Num.of(whole)), x) == 0) Num.of(whole) else result
        }

        private fun Evaluator.fibonacci(n: Int, first: Num.Exact, second: Num.Exact): Num {
            var a = first.value.num
            var b = second.value.num
            repeat(n) { val next = a + b; a = b; b = next }
            return Num.of(a)
        }

        private fun Evaluator.stirlingSecond(n: Int, k: Int): Num {
            if (k < 0 || k > n) return Num.ZERO
            var sum = BigInteger.ZERO
            for (j in 0..k) {
                val term = BigMath.binomial(k, j) * BigInteger.valueOf(j.toLong()).pow(n)
                sum = if ((k - j) % 2 == 0) sum + term else sum - term
            }
            return Num.of(sum / BigMath.factorial(k))
        }

        private fun Evaluator.harmonic(n: Int, exponent: Num) = (1..n).fold(Num.ZERO as Num) { all, k ->
            BigMath.checkRunning()
            val next = add(all, power(Num.of(k.toLong()), negate(exponent)))
            if (next is Num.Exact && next.value.den.bitLength() > 500) approx(dec(next)) else next
        }

        private fun Evaluator.binomialPart(k: Num, n: Num, p: Num): Num {
            val rest = subtract(n, k)
            if (p.sign < 0 || compare(p, Num.ONE) > 0) undefined()
            if (k.sign < 0 || rest.sign < 0) return Num.ZERO
            return multiply(choose(n, k), multiply(power(p, k), power(subtract(Num.ONE, p), rest)))
        }

        private fun Evaluator.poissonPart(k: Int, mean: Num): Num {
            if (mean.sign <= 0) undefined()
            return divide(multiply(power(mean, Num.of(k.toLong())), approx(math.exp(dec(mean).negate()))), factorial(Num.of(k.toLong())))
        }

        // The sum of the first terms and the formula of Euler and Maclaurin for the others
        private fun zeta(m: BigMath, s: BigDecimal): BigDecimal {
            if (s.compareTo(ONE) == 0) undefined()
            if (s.signum() < 0) {
                val angle = m.pi.multiply(s).divide(BigDecimal(2), m.mc)
                if (BigMath.isWhole(s.divide(BigDecimal(2), m.mc))) return BigDecimal.ZERO
                return m.exp(s.multiply(m.ln(m.pi.multiply(BigDecimal(2))))).multiply(m.sin(angle)).multiply(m.gamma(ONE - s))
                    .multiply(zeta(m, ONE - s)).divide(m.pi, m.mc)
            }
            val n = m.digits / 2 + 5
            fun power(k: Int) = m.exp(m.ln(BigDecimal(k)).multiply(s).negate())
            var sum = (1 until n).fold(BigDecimal.ZERO) { all, k -> all + if (k == 1) ONE else power(k) }
            val last = power(n)
            sum += last.multiply(BigDecimal(n)).divide(s - ONE, m.mc) + last.divide(BigDecimal(2))
            var factor = s.multiply(last).divide(BigDecimal(n), m.mc)
            for (k in 1..m.digits) {
                val term = factor.multiply(BigMath.bernoulli(2 * k).round(m.mc)).divide(BigDecimal(BigMath.factorial(2 * k)), m.mc)
                sum = sum.add(term, m.mc)
                if (term.abs() < ONE.movePointLeft(m.digits)) break
                factor = factor.multiply(s + BigDecimal(2 * k - 1)).multiply(s + BigDecimal(2 * k)).divide(BigDecimal(n.toLong() * n), m.mc)
            }
            return sum
        }

        private fun fixed(text: String): (Evaluator) -> Num = Num.Exact(Rational.of(BigDecimal(text))).let { value -> { value } }
        private fun computed(value: BigMath.() -> BigDecimal): (Evaluator) -> Num = { it.approx(it.math.value()) }

        private val CONSTANTS: Map<String, (Evaluator) -> Num> = mapOf(
            "pi" to computed { pi },
            "e" to computed { e },
            "inf" to { _ -> tooLarge() },
            "[phi]" to computed { (ONE + sqrt(BigDecimal(5))).divide(BigDecimal(2), mc) },
            "[gam]" to computed { eulerGamma },
            "[Kat]" to computed { catalan },
            "[P2]" to computed { sqrt(BigDecimal(2)).let { it + ln(ONE + it) } },
            "[PN]" to computed {
                val root = sqrt(BigDecimal(69))
                fun part(x: BigDecimal) = root(x.divide(BigDecimal(18), mc), 3)
                part(BigDecimal(9) + root) + part(BigDecimal(9) - root)
            },
            "[Om]" to computed { lambertW(ONE, false) },
            "[li2]" to computed { expIntegral(ln2) },
            // Known to a limited number of digits
            "[K.]" to fixed("1.13198824"),
            "[C2]" to fixed("0.6601618158468695739"),
            "[M1]" to fixed("0.2614972128476427837"),
            "[Kh]" to fixed("2.6854520010653064453"),
            "[Ks]" to fixed("2.5849817595792532170"),
            "[FR]" to fixed("2.8077702420285193652"),
            "[Nv]" to fixed("1.7052111401053677643"),
            "[Cah]" to fixed("0.6434105463"),
            "[La]" to fixed("0.5"),
            "[B'L]" to fixed("1"),
            // Physics, in SI units
            "[c]" to fixed("299792458"),
            "[hP]" to fixed("6.62607015E-34"),
            "[h-]" to computed { BigDecimal("6.62607015E-34").divide(pi.multiply(BigDecimal(2)), mc) },
            "[kB]" to fixed("1.380649E-23"),
            "[NA]" to fixed("6.02214076E23"),
            "[qe]" to fixed("1.602176634E-19"),
            "[R]" to fixed("8.31446261815324"),
            "[G.]" to fixed("6.67430E-11"),
            "[g]" to fixed("9.80665"),
            "[me]" to fixed("9.1093837139E-31"),
            "[mp]" to fixed("1.67262192595E-27"),
            "[mn]" to fixed("1.67492750056E-27"),
            "[eps0]" to fixed("8.8541878188E-12"),
            "[mu0]" to fixed("1.25663706127E-6"),
            "[sig]" to fixed("5.670374419E-8"),
            "[alpha]" to fixed("7.2973525643E-3"),
            "[a0]" to fixed("5.29177210544E-11"),
            "[Ry]" to fixed("10973731.568157"),
            "[F]" to fixed("96485.33212331"),
            "[au]" to fixed("149597870700"),
            "[ly]" to fixed("9460730472580800"),
            "[atm]" to fixed("101325"),
            "[true]" to fixed("1"),
            "[false]" to fixed("0")
        )

        val constantNames: Set<String> get() = CONSTANTS.keys
    }
}
