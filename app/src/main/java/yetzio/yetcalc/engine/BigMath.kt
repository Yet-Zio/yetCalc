package yetzio.yetcalc.engine

import java.math.BigDecimal
import java.math.BigDecimal.ONE
import java.math.BigDecimal.ZERO
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Functions of real numbers to any number of digits. Every function calculates with some more digits than [digits], so that
 * the result is right to about [digits] digits.
 */
class BigMath(val digits: Int) {
    val mc = MathContext(digits, RoundingMode.HALF_EVEN)
    private val guard = MathContext(digits + 10, RoundingMode.HALF_EVEN)

    private fun more(extra: Int) = if (extra <= 0) this else BigMath(digits + extra)

    // ---- Constants

    val pi: BigDecimal by lazy { cached(PI, guard.precision) { d ->
        // pi = 16 atan(1/5) - 4 atan(1/239)
        inverseAtan(5, d).multiply(BigInteger.valueOf(16)) - inverseAtan(239, d).multiply(BigInteger.valueOf(4))
    } }

    val ln2: BigDecimal by lazy { cached(LN2, guard.precision) { d ->
        inverseAtanh(26, d) * 18.big - inverseAtanh(4801, d) * 2.big + inverseAtanh(8749, d) * 8.big
    } }

    val ln10: BigDecimal by lazy { cached(LN10, guard.precision) { d ->
        inverseAtanh(31, d) * 46.big + inverseAtanh(49, d) * 34.big + inverseAtanh(161, d) * 20.big
    } }

    val e: BigDecimal by lazy { exp(ONE) }

    /** The Euler-Mascheroni constant, with the method of Brent and McMillan. */
    val eulerGamma: BigDecimal by lazy { cached(GAMMA, guard.precision) { d ->
        val n = (d * 0.6).toLong() + 2
        val one = BigInteger.TEN.pow(d)
        val square = BigInteger.valueOf(n * n)
        var b = one
        var a = BigMath(d + 5).ln(BigDecimal(n)).setScale(d, RoundingMode.HALF_EVEN).unscaledValue().negate()
        var sumA = a
        var sumB = b
        var k = 1L
        while (b.signum() != 0 || a.signum() != 0) {
            val kk = BigInteger.valueOf(k)
            b = b * square / (kk * kk)
            a = (a * square / kk + b) / kk
            sumA += a
            sumB += b
            k++
        }
        sumA * one / sumB
    } }

    /** Catalan's constant. */
    val catalan: BigDecimal by lazy {
        // 8 G = pi ln(2 + sqrt 3) + 3 * sum 1 / ((2k+1)^2 * binomial(2k, k))
        var sum = ZERO
        var binomial = ONE
        var k = 0
        while (true) {
            val odd = (2 * k + 1).dec
            val term = ONE.divide(odd * odd * binomial, guard)
            if (term < tiny()) break
            sum += term
            k++
            binomial = binomial.multiply((2 * (2 * k - 1)).dec).divide(k.dec, MathContext.UNLIMITED)
        }
        (pi * ln(2.dec + sqrt(3.dec)) + 3.dec * sum).divide(8.dec, mc)
    }

    private fun tiny() = ONE.movePointLeft(digits + 12)

    // ---- Powers and roots

    fun sqrt(x: BigDecimal): BigDecimal {
        if (x.signum() < 0) undefined()
        if (x.signum() == 0) return ZERO
        // An even shift gives a whole number with twice as many digits as the result needs
        var shift = 2 * guard.precision - x.precision() + 2
        if ((x.scale() + shift) % 2 != 0) shift++
        val whole = x.setScale(maxOf(x.scale() + shift, 0), RoundingMode.DOWN)
        val even = if (whole.scale() % 2 == 0) whole else whole.setScale(whole.scale() + 1)
        return BigDecimal(sqrt(even.unscaledValue()), even.scale() / 2).round(mc)
    }

    private fun sqrt(n: BigInteger): BigInteger {
        if (n.signum() == 0) return n
        var x = BigInteger.ONE.shiftLeft((n.bitLength() + 1) / 2)
        while (true) {
            val y = (x + n / x).shiftRight(1)
            if (y >= x) return x
            x = y
        }
    }

    /** The positive [n]th root of a positive number. */
    fun root(x: BigDecimal, n: Int): BigDecimal {
        if (x.signum() == 0) return ZERO
        if (n == 2) return sqrt(x)
        return exp(more(4).ln(x).divide(n.dec, guard))
    }

    fun pow(x: BigDecimal, y: BigDecimal): BigDecimal {
        if (x.signum() < 0) undefined()
        if (x.signum() == 0) return if (y.signum() > 0) ZERO else divideByZero()
        val size = exponent(y) + exponent(BigDecimal(maxOf(abs(exponent(x)) * 2.3, 1.0))) + 2
        val better = more(size.coerceIn(0, 20) + 4)
        return exp(better.ln(x).multiply(y, better.guard))
    }

    // ---- Exponential and logarithm

    fun exp(x: BigDecimal): BigDecimal {
        if (x.signum() == 0) return ONE
        val size = exponent(x)
        if (size > 7) if (x.signum() > 0) tooLarge() else return ZERO

        val m = MathContext(guard.precision + maxOf(size, 0) + 4)
        val log = if (m.precision <= guard.precision) ln10 else BigMath(m.precision).ln10
        val tens = x.divide(log, m).setScale(0, RoundingMode.HALF_EVEN).toInt()
        val rest = x.subtract(log.multiply(tens.dec), m)

        // e^r = (e^(r / 2^k))^(2^k)
        val halvings = 4 + sqrt(digits.toDouble()).toInt()
        val small = rest.divide(BigDecimal(BigInteger.ONE.shiftLeft(halvings)), m)
        val wide = MathContext(m.precision + halvings / 3 + 3)
        var term = ONE
        var sum = ONE
        var n = 1
        val limit = ONE.movePointLeft(wide.precision + 1)
        while (true) {
            term = term.multiply(small, wide).divide(n.dec, wide)
            if (term.abs() < limit) break
            sum = sum.add(term, wide)
            n++
        }
        repeat(halvings) { sum = sum.multiply(sum, wide) }
        return sum.scaleByPowerOfTen(tens).round(mc)
    }

    fun ln(x: BigDecimal): BigDecimal {
        if (x.signum() <= 0) undefined()
        if (x.compareTo(ONE) == 0) return ZERO
        val near = x.subtract(ONE)
        // Numbers close to 1 lose digits otherwise
        if (exponent(near) < -4) return more(-exponent(near) + 2).lnFull(x).round(mc)
        return lnFull(x).round(mc)
    }

    private fun lnFull(x: BigDecimal): BigDecimal {
        val tens = exponent(x)
        val m = x.scaleByPowerOfTen(-tens)
        var y = BigDecimal(ln(m.toDouble()))
        var right = 14
        val wide = BigMath(guard.precision)
        while (right < guard.precision) {
            // Each step has about three times as many right digits
            val power = wide.exp(y)
            y = y.add(2.dec.multiply(m - power).divide(m + power, guard), guard)
            right *= 3
        }
        return y.add(ln10.multiply(tens.dec), guard)
    }

    // ---- Trigonometry, all angles in radians

    fun sin(x: BigDecimal) = reduced(x) { r, quarter ->
        when (quarter) {
            0 -> sinSmall(r)
            1 -> cosSmall(r)
            2 -> sinSmall(r).negate()
            else -> cosSmall(r).negate()
        }
    }

    fun cos(x: BigDecimal) = reduced(x) { r, quarter ->
        when (quarter) {
            0 -> cosSmall(r)
            1 -> sinSmall(r).negate()
            2 -> cosSmall(r).negate()
            else -> sinSmall(r)
        }
    }

    /** Calls [use] with x - quarter * pi/2, which is between -pi/4 and pi/4. */
    private inline fun reduced(x: BigDecimal, use: BigMath.(BigDecimal, Int) -> BigDecimal): BigDecimal {
        val size = exponent(x)
        if (size > 1000) undefined()
        val better = if (size > 0) more(size) else this
        val half = better.pi.divide(2.dec, better.guard)
        val quarters = x.divide(half, better.guard).setScale(0, RoundingMode.HALF_EVEN).toBigInteger()
        val rest = x.subtract(half.multiply(BigDecimal(quarters)), better.guard)
        return better.use(rest, quarters.mod(4.big).toInt()).round(mc)
    }

    private fun sinSmall(x: BigDecimal) = alternating(x, x, 2)
    private fun cosSmall(x: BigDecimal) = alternating(x, ONE, 1)

    // The sum of first - first * x^2 / (n (n+1)) + ...
    private fun alternating(x: BigDecimal, first: BigDecimal, start: Int): BigDecimal {
        if (x.signum() == 0) return first
        val square = x.multiply(x, guard)
        val limit = ONE.movePointLeft(guard.precision + 1 - minOf(exponent(first), 0))
        var term = first
        var sum = first
        var n = start
        while (term.abs() > limit) {
            term = term.multiply(square, guard).divide((n * (n + 1)).dec, guard).negate()
            sum = sum.add(term, guard)
            n += 2
        }
        return sum
    }

    fun atan(x: BigDecimal): BigDecimal {
        if (x.signum() == 0) return ZERO
        if (x.signum() < 0) return atan(x.negate()).negate()
        if (x > ONE) return pi.divide(2.dec, guard).subtract(atan(ONE.divide(x, guard)), mc)
        if (exponent(x) < -digits) return x

        val wide = more(6)
        var y = BigDecimal(kotlin.math.atan(x.toDouble()))
        var right = 14 + minOf(exponent(x), 0)
        repeat(12) {
            val tan = wide.sin(y).divide(wide.cos(y), wide.guard)
            y = y.add((x - tan).divide(ONE + x * tan, wide.guard), wide.guard)
            right *= 3
            if (right > digits + 4) return y.round(mc)
            if (right <= 0) right = 1
        }
        return y.round(mc)
    }

    fun asin(x: BigDecimal): BigDecimal {
        val size = x.abs().compareTo(ONE)
        if (size > 0) undefined()
        if (size == 0) return pi.divide(2.dec, mc).let { if (x.signum() < 0) it.negate() else it }
        return atan(x.divide(more(5).sqrt((ONE - x) * (ONE + x)), guard))
    }

    fun acos(x: BigDecimal): BigDecimal {
        if (x.abs() > ONE) undefined()
        // acos(x) = 2 atan(sqrt((1 - x) / (1 + x))) keeps the digits of numbers close to 1
        if (x.compareTo(ONE.negate()) == 0) return pi.round(mc)
        return atan(more(5).sqrt((ONE - x).divide(ONE + x, guard))).multiply(2.dec, mc)
    }

    fun atan2(y: BigDecimal, x: BigDecimal): BigDecimal = when {
        x.signum() > 0 -> atan(y.divide(x, guard))
        x.signum() == 0 -> if (y.signum() == 0) undefined() else pi.divide(2.dec, mc).multiply(y.signum().dec)
        else -> atan(y.divide(x, guard)).add(if (y.signum() < 0) pi.negate() else pi, mc)
    }

    // ---- Hyperbolic functions

    fun sinh(x: BigDecimal): BigDecimal {
        if (x.signum() == 0) return ZERO
        val better = more(maxOf(-exponent(x), 0) + 2)
        val power = better.exp(x)
        return power.subtract(ONE.divide(power, better.guard)).divide(2.dec, mc)
    }

    fun cosh(x: BigDecimal): BigDecimal {
        val power = more(2).exp(x.abs())
        return power.add(ONE.divide(power, guard)).divide(2.dec, mc)
    }

    fun tanh(x: BigDecimal): BigDecimal {
        if (x.abs() > BigDecimal(digits * 3)) return x.signum().dec
        return more(3).let { it.sinh(x).divide(it.cosh(x), mc) }
    }

    fun asinh(x: BigDecimal): BigDecimal {
        if (x.signum() < 0) return asinh(x.negate()).negate()
        if (x.signum() == 0) return ZERO
        val better = more(maxOf(-exponent(x), 0) + 3)
        return better.ln(x + better.sqrt(x * x + ONE)).round(mc)
    }

    fun acosh(x: BigDecimal): BigDecimal {
        if (x < ONE) undefined()
        val better = more(5)
        return better.ln(x + better.sqrt((x - ONE) * (x + ONE))).round(mc)
    }

    fun atanh(x: BigDecimal): BigDecimal {
        if (x.abs() >= ONE) undefined()
        if (x.signum() == 0) return ZERO
        val better = more(maxOf(-exponent(x), 0) + 3)
        return better.ln((ONE + x).divide(ONE - x, better.guard)).divide(2.dec, mc)
    }

    // ---- Gamma and related functions

    /** ln(Gamma(x)) for positive numbers, with the series of Stirling. */
    fun lnGamma(x: BigDecimal): BigDecimal {
        if (x.signum() <= 0) undefined()
        val better = more(6)
        val (z, product) = better.shiftUp(x)
        val zz = z.multiply(z, better.guard)
        var power = z
        var sum = ZERO
        for (k in 1..200) {
            val term = bernoulli(2 * k).round(better.guard).divide((2 * k * (2 * k - 1)).dec.multiply(power, better.guard), better.guard)
            sum = sum.add(term, better.guard)
            if (term.abs() < ONE.movePointLeft(better.digits + 4)) break
            power = power.multiply(zz, better.guard)
        }
        val half = BigDecimal("0.5")
        val log = (z - half) * better.ln(z) - z + better.ln(better.pi * 2.dec) * half + sum
        return log.subtract(better.ln(product), mc)
    }

    // Stirling's series needs a large number: Gamma(x) = Gamma(x + n) / (x (x+1) ... (x+n-1))
    private fun shiftUp(x: BigDecimal): Pair<BigDecimal, BigDecimal> {
        var z = x
        var product = ONE
        val large = BigDecimal(digits * 0.5 + 5)
        while (z < large) {
            product = product.multiply(z, guard)
            z += ONE
        }
        return Pair(z, product)
    }

    fun gamma(x: BigDecimal): BigDecimal {
        if (isWhole(x)) {
            if (x.signum() <= 0) undefined()
            if (x < BigDecimal(2000)) return BigDecimal(factorial(x.toInt() - 1)).round(mc)
        }
        if (x.signum() < 0) {
            // Gamma(x) Gamma(1 - x) = pi / sin(pi x)
            val better = more(5)
            return better.pi.divide(better.sin(better.pi.multiply(x)).multiply(better.gamma(ONE - x)), mc)
        }
        if (exponent(x) > 7) tooLarge()
        val better = more(exponent(x).coerceAtLeast(0) * 2 + 6)
        return better.exp(better.lnGamma(x)).round(mc)
    }

    fun digamma(x: BigDecimal): BigDecimal {
        if (x.signum() <= 0) {
            if (isWhole(x)) undefined()
            val better = more(5)
            val angle = better.pi.multiply(x)
            return better.digamma(ONE - x).subtract(better.pi.multiply(better.cos(angle)).divide(better.sin(angle), better.guard), mc)
        }
        val better = more(6)
        var z = x
        var shift = ZERO
        while (z < BigDecimal(better.digits * 0.5 + 5)) {
            shift = shift.add(ONE.divide(z, better.guard))
            z += ONE
        }
        val zz = z.multiply(z, better.guard)
        var power = zz
        var sum = ZERO
        for (k in 1..200) {
            val term = bernoulli(2 * k).round(better.guard).divide((2 * k).dec.multiply(power, better.guard), better.guard)
            sum = sum.add(term, better.guard)
            if (term.abs() < ONE.movePointLeft(better.digits + 4)) break
            power = power.multiply(zz, better.guard)
        }
        return (better.ln(z) - ONE.divide(2.dec * z, better.guard) - sum).subtract(shift, mc)
    }

    /** The regularized lower incomplete gamma function P(s, x). */
    fun gammaP(s: BigDecimal, x: BigDecimal): BigDecimal {
        if (s.signum() <= 0 || x.signum() < 0) undefined()
        if (x.signum() == 0) return ZERO
        val better = more(8)
        if (x > s + BigDecimal(digits * 3)) return ONE.subtract(better.gammaQFraction(s, x), mc)
        var term = ONE.divide(s, better.guard)
        var sum = term
        var n = 1
        while (term > sum.movePointLeft(better.digits + 2)) {
            checkRunning()
            term = term.multiply(x, better.guard).divide(s + n.dec, better.guard)
            sum = sum.add(term, better.guard)
            n++
        }
        return sum.multiply(better.exp(s * better.ln(x) - x - better.lnGamma(s)), mc)
    }

    fun gammaQ(s: BigDecimal, x: BigDecimal): BigDecimal =
        if (x > s + BigDecimal(digits * 3)) gammaQFraction(s, x) else more(20).let { ONE.subtract(it.gammaP(s, x), mc) }

    private fun gammaQFraction(s: BigDecimal, x: BigDecimal): BigDecimal {
        val fraction = continuedFraction { k ->
            if (k == 0) Pair(ONE, x + ONE - s) else Pair(k.dec * (s - k.dec), x + (2 * k + 1).dec - s)
        }
        return fraction.multiply(exp(s * ln(x) - x - lnGamma(s)), mc)
    }

    /** The regularized incomplete beta function. */
    fun betaRegularized(x: BigDecimal, a: BigDecimal, b: BigDecimal): BigDecimal {
        if (x.signum() < 0 || x > ONE || a.signum() <= 0 || b.signum() <= 0) undefined()
        if (x.signum() == 0 || x.compareTo(ONE) == 0) return x
        if (x > (a + ONE).divide(a + b + 2.dec, guard)) return ONE.subtract(more(3).betaRegularized(ONE - x, b, a), mc)

        val better = more(5)
        val front = better.exp(a * better.ln(x) + b * better.ln(ONE - x) - better.lnBeta(a, b)).divide(a, better.guard)
        val fraction = better.continuedFraction { k ->
            val m = (k / 2).dec
            val top = when {
                k == 0 -> ONE
                k % 2 == 0 -> (m * (b - m) * x).divide((a + 2.dec * m - ONE) * (a + 2.dec * m), better.guard)
                else -> ((a + m) * (a + b + m) * x).negate().divide((a + 2.dec * m) * (a + 2.dec * m + ONE), better.guard)
            }
            Pair(top, ONE)
        }
        return front.multiply(fraction, mc)
    }

    fun lnBeta(a: BigDecimal, b: BigDecimal): BigDecimal = more(3).let { it.lnGamma(a).add(it.lnGamma(b)).subtract(it.lnGamma(a + b), mc) }

    // a0 / (b0 + a1 / (b1 + a2 / (b2 + ...))), with the method of Lentz
    private fun continuedFraction(part: (Int) -> Pair<BigDecimal, BigDecimal>): BigDecimal {
        val small = ONE.movePointLeft(digits * 3)
        fun safe(x: BigDecimal) = if (x.signum() == 0) small else x
        var f = small
        var c = f
        var d = ZERO
        for (k in 0..5000) {
            checkRunning()
            val (a, b) = part(k)
            d = ONE.divide(safe(b.add(a.multiply(d, guard), guard)), guard)
            c = safe(b.add(a.divide(c, guard), guard))
            val delta = c.multiply(d, guard)
            f = f.multiply(delta, guard)
            if ((delta - ONE).abs() < ONE.movePointLeft(digits + 2)) return f
        }
        undefined()
    }

    // ---- Error function

    fun erf(x: BigDecimal): BigDecimal {
        if (x.signum() < 0) return erf(x.negate()).negate()
        if (x.signum() == 0) return ZERO
        val square = x.multiply(x, guard)
        if (square > BigDecimal(digits * 2.4 + 5)) return ONE
        var term = x
        var sum = x
        var n = 1
        while (term > sum.movePointLeft(guard.precision + 1)) {
            term = term.multiply(2.dec * square, guard).divide((2 * n + 1).dec, guard)
            sum = sum.add(term, guard)
            n++
        }
        return sum.multiply(2.dec).multiply(exp(square.negate()), guard).divide(more(2).sqrt(pi), mc)
    }

    fun erfc(x: BigDecimal): BigDecimal {
        val square = x.multiply(x, guard).toDouble()
        if (x.signum() < 0 || square < 1) return ONE.subtract(more(2).erf(x), mc)
        if (square < 200) return more((square * 0.4343).toInt() + 4).let { ONE.subtract(it.erf(x)).round(mc) }
        return gammaQFraction(BigDecimal("0.5"), x.multiply(x))
    }

    fun erfInverse(y: BigDecimal): BigDecimal {
        if (y.abs() >= ONE) undefined()
        if (y.signum() < 0) return erfInverse(y.negate()).negate()
        if (y > BigDecimal("0.5")) return more(4).erfcInverse(ONE - y).round(mc)
        val value = y.toDouble()
        val a = 0.147
        val log = ln(1 - value * value)
        val part = 2 / (Math.PI * a) + log / 2
        return newtonErf(BigDecimal(sqrt(sqrt(part * part - log / a) - part))) { erf(it) - y }
    }

    fun erfcInverse(y: BigDecimal): BigDecimal {
        if (y.signum() <= 0 || y >= 2.dec) undefined()
        if (y >= BigDecimal("0.5")) return if (y > ONE) erfInverse(y - ONE).negate() else erfInverse(ONE - y)
        // erfc(x) is close to exp(-x^2) / (x sqrt(pi)), and Newton's method works well with logarithms
        val wanted = more(4).ln(y)
        var x = BigDecimal(sqrt(maxOf(-wanted.toDouble() - 0.5 * ln(maxOf(-wanted.toDouble() * Math.PI, 1.0)), 0.2)))
        val better = more(6)
        repeat(60) {
            val value = better.erfc(x)
            val slope = better.exp(x.multiply(x).negate()).multiply(2.dec).divide(better.sqrt(pi), guard)
            val step = (better.ln(value) - wanted).multiply(value).divide(slope, guard)
            x = x.add(step, guard)
            if (step.abs() < x.movePointLeft(digits / 2 + 2)) return x.round(mc)
        }
        undefined()
    }

    private fun newtonErf(start: BigDecimal, error: (BigDecimal) -> BigDecimal): BigDecimal {
        var x = start
        repeat(60) {
            val slope = exp(x.multiply(x).negate()).multiply(2.dec).divide(sqrt(pi), guard)
            val step = error(x).divide(slope, guard)
            x = x.subtract(step, guard)
            if (step.abs() < x.abs().movePointLeft(digits - 1) || step.signum() == 0) return x.round(mc)
        }
        return x.round(mc)
    }

    // ---- Lambert W and exponential integral

    /** The solution w of w e^w = x, on the lower branch if [lower]. */
    fun lambertW(x: BigDecimal, lower: Boolean): BigDecimal {
        if (x.signum() == 0) return if (lower) undefined() else ZERO
        val better = more(6)
        val edge = better.exp(ONE.negate()).negate()
        val distance = x.subtract(edge)
        if (distance.signum() < 0 || (lower && x.signum() >= 0)) {
            if (distance.abs() > ONE.movePointLeft(digits)) undefined()
        }
        if (distance.abs() < ONE.movePointLeft(digits)) return ONE.negate()

        val v = x.toDouble()
        var w = BigDecimal(when {
            distance.toDouble() < 0.05 -> sqrt(2 * Math.E * distance.toDouble()).let { if (lower) -1 - it else -1 + it }
            lower -> ln(-v).let { it - ln(-it) }
            v < 3 -> ln(1 + v) * 0.75
            else -> better.ln(x).toDouble().let { it - ln(it) }
        })
        repeat(100) {
            val power = better.exp(w)
            val f = w.multiply(power, better.guard) - x
            val next = w + ONE
            if (next.signum() == 0) return w.round(mc)
            val bottom = power * next - ((w + 2.dec) * f).divide(2.dec * next, better.guard)
            val step = f.divide(bottom, better.guard)
            w = w.subtract(step, better.guard)
            if (step.abs() <= w.abs().movePointLeft(digits / 2 + 3)) return w.round(mc)
        }
        return w.round(mc)
    }

    /** The exponential integral Ei. */
    fun expIntegral(x: BigDecimal): BigDecimal {
        if (x.signum() == 0) undefined()
        val size = x.abs().toDouble()
        if (size > 5000) if (x.signum() < 0) return ZERO else tooLarge()
        // The terms of negative numbers cancel each other out
        val better = more(if (x.signum() < 0) (size * 0.9).toInt() + 6 else 6)
        var term = ONE
        var sum = ZERO
        var n = 1
        while (true) {
            checkRunning()
            term = term.multiply(x, better.guard).divide(n.dec, better.guard)
            val part = term.divide(n.dec, better.guard)
            sum = sum.add(part, better.guard)
            if (n > size && part.abs() < ONE.movePointLeft(better.digits + 2)) break
            n++
        }
        return better.eulerGamma.add(better.ln(x.abs())).add(sum, mc)
    }

    companion object {
        private val PI = Cache()
        private val LN2 = Cache()
        private val LN10 = Cache()
        private val GAMMA = Cache()
        private val bernoulli = ArrayList<Rational>().apply { add(Rational.ONE) }
        private val factorials = ArrayList<BigInteger>().apply { add(BigInteger.ONE) }

        private class Cache { @Volatile var value: BigDecimal = ZERO }

        private fun cached(cache: Cache, digits: Int, calculate: (Int) -> BigInteger): BigDecimal {
            val known = cache.value
            if (known.scale() >= digits + 5) return known.round(MathContext(digits + 3))
            val wanted = maxOf(digits + 15, 60)
            val new = BigDecimal(calculate(wanted), wanted).setScale(wanted - 5, RoundingMode.HALF_EVEN)
            cache.value = new
            return new.round(MathContext(digits + 3))
        }

        private fun inverseAtan(n: Int, digits: Int) = inverseSeries(n, digits, true)
        private fun inverseAtanh(n: Int, digits: Int) = inverseSeries(n, digits, false)

        // atan(1/n) or atanh(1/n) as a whole number with [digits] decimals
        private fun inverseSeries(n: Int, digits: Int, alternate: Boolean): BigInteger {
            val square = BigInteger.valueOf(n.toLong() * n)
            var power = BigInteger.TEN.pow(digits) / n.big
            var sum = power
            var k = 1
            while (power.signum() != 0) {
                power /= square
                val term = power / (2 * k + 1).big
                sum = if (alternate && k % 2 == 1) sum - term else sum + term
                k++
            }
            return sum
        }

        /** The Bernoulli number with B(1) = -1/2. */
        fun bernoulli(n: Int): Rational = synchronized(bernoulli) {
            while (bernoulli.size <= n) {
                val m = bernoulli.size
                var sum = Rational.ZERO
                if (m == 1 || m % 2 == 0) for (k in 0 until m) {
                    if (!bernoulli[k].isZero) sum += Rational.of(binomial(m + 1, k), BigInteger.ONE) * bernoulli[k]
                }
                bernoulli.add(-sum / Rational.of(m + 1L))
            }
            bernoulli[n]
        }

        fun binomial(n: Int, k: Int): BigInteger {
            if (k < 0 || k > n) return BigInteger.ZERO
            var result = BigInteger.ONE
            for (i in 1..minOf(k, n - k)) result = result * (n - i + 1).big / i.big
            return result
        }

        fun factorial(n: Int): BigInteger = synchronized(factorials) {
            while (factorials.size <= n) factorials.add(factorials.last() * factorials.size.big)
            factorials[n]
        }

        /** The power of ten of the first digit. */
        fun exponent(x: BigDecimal): Int = if (x.signum() == 0) 0 else x.precision() - x.scale() - 1

        fun isWhole(x: BigDecimal) = x.signum() == 0 || x.scale() <= 0 || x.stripTrailingZeros().scale() <= 0

        /** Stops a calculation that is not needed anymore. */
        fun checkRunning() {
            if (Thread.currentThread().isInterrupted) throw MathError(MathError.Reason.TOO_SLOW)
        }

        internal val Int.dec: BigDecimal get() = BigDecimal.valueOf(toLong())
        internal val Int.big: BigInteger get() = BigInteger.valueOf(toLong())
    }
}
