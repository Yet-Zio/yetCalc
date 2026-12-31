package yetzio.yetcalc.component

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private const val MAX_PLAIN_DIGITS = 15
private const val MAX_EXACT_DIGITS = 25
internal const val ROUNDED_DIGITS = 16

private val PLAIN_MIN = BigDecimal("0.000001")

internal fun formatResult(value: Double, disableScientificNotation: Boolean): String {
    // invalid expression or result too big, cannot be converted into BigDecimal
    if(value.isNaN() || value.isInfinite()) return value.toString()

    return formatDecimal(removeRoundingError(BigDecimal(value.toString())), disableScientificNotation)
}

/** The value to show for an exact result. Only very long and never ending ones are rounded. */
internal fun toDisplayDecimal(value: Rational, disableScientificNotation: Boolean): BigDecimal {
    if(value.isWhole && disableScientificNotation) return BigDecimal(value.num)

    val exact = value.toDecimalOrNull()?.stripTrailingZeros()
    if(exact != null && exact.precision() <= MAX_EXACT_DIGITS) return exact

    val rounded = value.round(ROUNDED_DIGITS)
    return if(value.isWhole) rounded else removeRoundingError(rounded)
}

// 0.7000000000000001 becomes 0.7, while 1.4142135623730951 stays as it is
private fun removeRoundingError(value: BigDecimal): BigDecimal {
    val shorter = value.round(MathContext(15)).stripTrailingZeros()
    return if(shorter.precision() <= 12) shorter else value
}

internal fun formatDecimal(value: BigDecimal, disableScientificNotation: Boolean): String {
    if(value.signum() == 0) return "0"

    val number = value.stripTrailingZeros()
    val plain = number.toPlainString()
    if(disableScientificNotation) return plain

    val digitsBeforePoint = number.precision() - number.scale()
    if(digitsBeforePoint <= MAX_PLAIN_DIGITS && number.abs() >= PLAIN_MIN) return plain

    val digits = number.unscaledValue().abs().toString()
    val sign = if(number.signum() < 0) "-" else ""
    val scientific = "$sign${digits[0]}.${digits.drop(1).ifEmpty { "0" }}E${digitsBeforePoint - 1}"

    // 18446744073709551616 is easier to read than 1.8446744073709551616E19
    return if(number.abs() >= BigDecimal.ONE && plain.length <= scientific.length) plain else scientific
}

/** "3/4" for 0.75, null for whole numbers and fractions that are too long to be useful. */
internal fun formatFraction(value: Rational): String? {
    if(value.isWhole || value.den.bitLength() > 13 || value.num.bitLength() > 20) return null
    return "${value.num}/${value.den}"
}


internal fun roundDecimal(value: BigDecimal, decimalPlaces: Int): BigDecimal =
    value.setScale(decimalPlaces.coerceIn(0, 15), RoundingMode.HALF_UP).stripTrailingZeros()

/** Adds space group separators to numeric display labels, never to expression input. */
fun groupThousands(text: String): String {
    val exponentAt = text.indexOfFirst { it == 'E' || it == 'e' }
    val mantissa = if (exponentAt >= 0) text.substring(0, exponentAt) else text
    val exponent = if (exponentAt >= 0) text.substring(exponentAt) else ""
    val sign = if (mantissa.startsWith("-") || mantissa.startsWith("+")) mantissa.take(1) else ""
    val unsigned = mantissa.removePrefix(sign)
    val decimalAt = unsigned.indexOf('.')
    val integer = if (decimalAt >= 0) unsigned.substring(0, decimalAt) else unsigned
    val fraction = if (decimalAt >= 0) unsigned.substring(decimalAt) else ""
    if (integer.isEmpty() || !integer.all(Char::isDigit)) return text
    return sign + integer.reversed().chunked(3).joinToString(" ").reversed() + fraction + exponent
}


/** Rounds a numeric result for display without changing the underlying calculation value. */
fun displayNumber(text: String, decimalPlaces: Int): String {
    val exponentIndex = text.indexOfFirst { it == 'E' || it == 'e' }
    if (exponentIndex >= 0) {
        val mantissa = text.substring(0, exponentIndex).toBigDecimalOrNull() ?: return text
        val exponent = text.substring(exponentIndex)
        val roundedMantissa = formatDecimal(roundDecimal(mantissa, decimalPlaces), false)
        return groupThousands(roundedMantissa + exponent)
    }

    val value = text.toBigDecimalOrNull() ?: return groupThousands(text)
    return groupThousands(roundDecimal(value, decimalPlaces).toPlainString())
}


/** Removes only correctly grouped thousands spaces before expression parsing. */
internal fun removeThousandsSeparators(expression: String): String {
    val groupedNumber = Regex("(?<![A-Za-z0-9_.])[-+]?\\d{1,3}(?:\\s+\\d{3})+(?:\\.\\d+)?(?:[Ee][+-]?\\d+)?")
    return groupedNumber.replace(expression) { match ->
        match.value.replace(Regex("\\s+"), "")
    }
}
