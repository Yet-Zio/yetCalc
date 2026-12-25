package yetzio.yetcalc.component

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

/** A fraction in lowest terms, the denominator is always positive. */
internal class Rational private constructor(val num: BigInteger, val den: BigInteger) {
    val isWhole get() = den == BigInteger.ONE
    val isZero get() = num.signum() == 0

    operator fun plus(o: Rational) = of(num * o.den + o.num * den, den * o.den)
    operator fun minus(o: Rational) = of(num * o.den - o.num * den, den * o.den)
    operator fun times(o: Rational) = of(num * o.num, den * o.den)
    operator fun div(o: Rational) = of(num * o.den, den * o.num)
    operator fun unaryMinus() = Rational(num.negate(), den)
    fun abs() = Rational(num.abs(), den)

    fun pow(exponent: Int): Rational {
        val n = Math.abs(exponent)
        return if (exponent < 0) of(den.pow(n), num.pow(n)) else Rational(num.pow(n), den.pow(n))
    }

    fun round(digits: Int): BigDecimal = BigDecimal(num).divide(BigDecimal(den), MathContext(digits))

    /** All decimals, null if they never end. */
    fun toDecimalOrNull(): BigDecimal? {
        var rest = den
        for (prime in listOf(2L, 5L)) {
            val p = BigInteger.valueOf(prime)
            while (rest.mod(p).signum() == 0) rest /= p
        }
        return if (rest == BigInteger.ONE) BigDecimal(num).divide(BigDecimal(den)) else null
    }

    companion object {
        fun of(num: BigInteger, den: BigInteger): Rational {
            val gcd = num.gcd(den).let { if (den.signum() < 0) it.negate() else it }
            return Rational(num / gcd, den / gcd)
        }

        fun of(value: BigDecimal): Rational {
            return if (value.scale() > 0) of(value.unscaledValue(), BigInteger.TEN.pow(value.scale()))
            else Rational(value.toBigIntegerExact(), BigInteger.ONE)
        }
    }
}

/**
 * Calculates + - * / % ! brackets and whole powers without rounding errors. Everything else, like
 * functions, constants, roots and invalid input, returns null and is left to mXparser.
 */
internal class ExactCalculator {
    // Results that were rounded for display, so that 1/3 = and then *3 gives 1
    private val rounded = object : LinkedHashMap<String, Rational>() {
        override fun removeEldestEntry(eldest: Map.Entry<String, Rational>) = size > 50
    }

    fun remember(text: String, value: Rational) = synchronized(rounded) {
        rounded[text.removePrefix("-")] = value.abs()
    }

    private fun recall(text: String): Rational? = synchronized(rounded) { rounded[text] }

    fun evaluate(expr: String): Rational? {
        return try {
            Parser(expr.trim()).parse()
        } catch (e: NotExact) {
            null
        }
    }

    private class NotExact : Exception()

    private inner class Parser(private val s: String) {
        private var i = 0
        private var depth = 0

        fun parse(): Rational {
            val value = sum()
            if (i < s.length) throw NotExact()
            return value
        }

        private fun peek(): Char? {
            while (i < s.length && s[i] == ' ') i++
            return s.getOrNull(i)
        }

        private fun accept(c: Char): Boolean {
            if (peek() != c) return false
            i++
            return true
        }

        private fun sum(): Rational {
            var value = product()
            while (true) {
                value = when {
                    accept('+') -> value + product()
                    accept('-') -> value - product()
                    else -> return value
                }.checked()
            }
        }

        private fun product(): Rational {
            var value = signed()
            while (true) {
                value = when {
                    accept('*') -> value * signed()
                    accept('/') -> {
                        val divisor = signed()
                        if (divisor.isZero) throw NotExact()
                        value / divisor
                    }
                    else -> return value
                }.checked()
            }
        }

        private fun signed(): Rational = when {
            accept('-') -> {
                val start = i
                val value = unsigned()
                // mXparser reads -2^2 as (-2)^2, which is what x² after a result of -2 has to do
                if (hasPower(start)) throw NotExact()
                -value
            }
            accept('+') -> unsigned()
            else -> unsigned()
        }

        private fun unsigned(): Rational {
            val base = operand()
            if (!accept('^')) return base

            val negative = accept('-')
            val exponent = operand()
            // 2^3^2 is left to mXparser
            if (peek() == '^' || !exponent.isWhole || exponent.num.bitLength() > 14) throw NotExact()

            val n = exponent.num.toInt() * if (negative) -1 else 1
            val bits = Math.max(base.num.bitLength(), base.den.bitLength()).toLong() * Math.abs(n)
            if ((base.isZero && n <= 0) || bits > 2 * MAX_BITS) throw NotExact()
            return base.pow(n).checked()
        }

        private fun hasPower(start: Int): Boolean {
            var level = 0
            return s.substring(start, i).any { c ->
                if (c == '(') level++
                if (c == ')') level--
                c == '^' && level == 0
            }
        }

        // A number or bracket with the signs after it
        private fun operand(): Rational {
            var value = if (accept('(')) {
                if (++depth > MAX_DEPTH) throw NotExact()
                val inner = sum()
                if (!accept(')')) throw NotExact()
                depth--
                inner
            } else {
                number()
            }

            if (accept('!')) {
                if (!value.isWhole || value.num.signum() < 0 || value.num.bitLength() > 8) throw NotExact()
                val factorial = (2..value.num.toInt()).fold(BigInteger.ONE) { acc, n -> acc * BigInteger.valueOf(n.toLong()) }
                value = Rational.of(factorial, BigInteger.ONE)
            } else if (accept('%')) {
                value /= HUNDRED
                if (peek() == '^') throw NotExact()
            }
            if (peek() == '!' || peek() == '%') throw NotExact()
            return value
        }

        private fun number(): Rational {
            peek()
            val match = NUMBER.matchAt(s, i) ?: throw NotExact()
            i = match.range.last + 1
            recall(match.value)?.let { return it }

            val exponent = match.groupValues[1]
            if (exponent.isNotEmpty() && Math.abs(exponent.toIntOrNull() ?: throw NotExact()) > 1000) throw NotExact()
            return Rational.of(BigDecimal(match.value)).checked()
        }

        private fun Rational.checked(): Rational {
            if (num.bitLength() > MAX_BITS || den.bitLength() > MAX_BITS) throw NotExact()
            return this
        }
    }

    private companion object {
        const val MAX_BITS = 8000
        const val MAX_DEPTH = 100
        val HUNDRED = Rational.of(BigInteger.valueOf(100), BigInteger.ONE)
        val NUMBER = Regex("[0-9]+(?:\\.[0-9]+)?(?:[eE]([+-]?[0-9]+))?")
    }
}
