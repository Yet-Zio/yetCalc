package yetzio.yetcalc.component

import yetzio.yetcalc.engine.Rational
import java.math.BigDecimal
import java.math.MathContext

private const val MAX_PLAIN_DIGITS = 15
private const val MAX_EXACT_DIGITS = 25
/** Longer numbers are only readable with an exponent. */
private const val MAX_PLAIN_LENGTH = 1000

private val PLAIN_MIN = BigDecimal("0.000001")

/** The value to show for an exact result. Only very long and never ending ones are rounded. */
internal fun toDisplayDecimal(value: Rational, disableScientificNotation: Boolean, digits: Int = DEFAULT_DIGITS): BigDecimal {
    if(value.isWhole && disableScientificNotation) return BigDecimal(value.num)

    val exact = value.toDecimalOrNull()?.stripTrailingZeros()
    if(exact != null && exact.precision() <= maxOf(MAX_EXACT_DIGITS, digits)) return exact

    return value.round(MathContext(digits))
}

internal fun formatDecimal(value: BigDecimal, disableScientificNotation: Boolean): String {
    if(value.signum() == 0) return "0"

    val number = value.stripTrailingZeros()
    val digitsBeforePoint = number.precision() - number.scale()
    val isTooLong = digitsBeforePoint !in -MAX_PLAIN_LENGTH..MAX_PLAIN_LENGTH
    val plain = if(isTooLong) "" else number.toPlainString()
    if(disableScientificNotation && !isTooLong) return plain

    if(digitsBeforePoint <= MAX_PLAIN_DIGITS && number.abs() >= PLAIN_MIN) return plain

    val digits = number.unscaledValue().abs().toString()
    val sign = if(number.signum() < 0) "-" else ""
    val scientific = "$sign${digits[0]}.${digits.drop(1).ifEmpty { "0" }}E${digitsBeforePoint - 1}"

    // 18446744073709551616 is easier to read than 1.8446744073709551616E19
    return if(!isTooLong && number.abs() >= BigDecimal.ONE && plain.length <= scientific.length) plain else scientific
}

/** "3/4" for 0.75, null for whole numbers and fractions that are too long to be useful. */
internal fun formatFraction(value: Rational): String? {
    if(value.isWhole || value.den.bitLength() > 13 || value.num.bitLength() > 20) return null
    return "${value.num}/${value.den}"
}
