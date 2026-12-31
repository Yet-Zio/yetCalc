package yetzio.yetcalc.engine

import java.math.BigDecimal
import java.math.BigInteger

/** A result, which is exact as long as nothing had to be rounded. */
sealed interface Num {
    data class Exact(val value: Rational) : Num
    data class Approx(val value: BigDecimal) : Num

    val sign: Int get() = when (this) {
        is Exact -> value.sign
        is Approx -> value.signum()
    }
    val isZero get() = sign == 0

    companion object {
        val ZERO = Exact(Rational.ZERO)
        val ONE = Exact(Rational.ONE)
        fun of(value: Long) = Exact(Rational.of(value))
        fun of(value: BigInteger) = Exact(Rational.of(value, BigInteger.ONE))
        fun of(value: Boolean) = if (value) ONE else ZERO
    }
}
