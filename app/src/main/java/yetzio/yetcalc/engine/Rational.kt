package yetzio.yetcalc.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

/** A fraction in lowest terms, the denominator is always positive. */
class Rational private constructor(val num: BigInteger, val den: BigInteger) : Comparable<Rational> {
    val isWhole get() = den == BigInteger.ONE
    val isZero get() = num.signum() == 0
    val isOne get() = isWhole && num == BigInteger.ONE
    val sign get() = num.signum()
    val bits get() = maxOf(num.bitLength(), den.bitLength())

    operator fun plus(o: Rational) = of(num * o.den + o.num * den, den * o.den)
    operator fun minus(o: Rational) = of(num * o.den - o.num * den, den * o.den)
    operator fun times(o: Rational) = of(num * o.num, den * o.den)
    operator fun div(o: Rational) = of(num * o.den, den * o.num)
    operator fun unaryMinus() = Rational(num.negate(), den)
    /** The square root, if it is exact. */
    fun rootOrNull(): Rational? {
        val top = num.sqrt()
        val bottom = den.sqrt()
        return if (top * top == num && bottom * bottom == den) of(top, bottom) else null
    }

    fun abs() = Rational(num.abs(), den)

    fun pow(exponent: Int): Rational {
        val n = Math.abs(exponent)
        return if (exponent < 0) of(den.pow(n), num.pow(n)) else Rational(num.pow(n), den.pow(n))
    }

    fun floor(): BigInteger = num.divideAndRemainder(den).let { (q, r) -> if (r.signum() < 0) q - BigInteger.ONE else q }

    fun round(mc: MathContext): BigDecimal = BigDecimal(num).divide(BigDecimal(den), mc)
    fun round(digits: Int): BigDecimal = round(MathContext(digits))

    fun toIntOrNull(): Int? = if (isWhole && num.bitLength() < 32) num.toInt() else null
    fun toDouble(): Double = round(MathContext(20)).toDouble()

    /** All decimals, null if they never end. */
    fun toDecimalOrNull(): BigDecimal? {
        var rest = den
        for (prime in listOf(2L, 5L)) {
            val p = BigInteger.valueOf(prime)
            while (rest.mod(p).signum() == 0) rest /= p
        }
        return if (rest == BigInteger.ONE) BigDecimal(num).divide(BigDecimal(den)) else null
    }

    override fun compareTo(other: Rational) = (num * other.den).compareTo(other.num * den)
    override fun equals(other: Any?) = other is Rational && num == other.num && den == other.den
    override fun hashCode() = 31 * num.hashCode() + den.hashCode()
    override fun toString() = if (isWhole) "$num" else "$num/$den"

    companion object {
        val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = Rational(BigInteger.ONE, BigInteger.ONE)

        fun of(num: BigInteger, den: BigInteger): Rational {
            val gcd = num.gcd(den).let { if (den.signum() < 0) it.negate() else it }
            return Rational(num / gcd, den / gcd)
        }

        fun of(num: Long, den: Long = 1) = of(BigInteger.valueOf(num), BigInteger.valueOf(den))

        fun of(value: BigDecimal): Rational {
            return if (value.scale() > 0) of(value.unscaledValue(), BigInteger.TEN.pow(value.scale()))
            else Rational(value.toBigIntegerExact(), BigInteger.ONE)
        }
    }
}
