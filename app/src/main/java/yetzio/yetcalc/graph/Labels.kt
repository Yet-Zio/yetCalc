package yetzio.yetcalc.graph

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToLong

/** Numbers as they are shown on the axes and next to points. */
object Labels {
    /** A number of the axis, with as many digits as the [step] between two of them needs. */
    fun tick(value: Double, step: Double): String {
        if (abs(value) < step / 1000) return "0"
        val power = floor(log10(step) + 1e-9).toInt()
        val rounded = BigDecimal(value).setScale(-power, java.math.RoundingMode.HALF_EVEN)
        return write(rounded, 7)
    }

    /** A coordinate. One dp is worth [unit], more digits would be noise. */
    fun coordinate(value: Double, unit: Double): String {
        if (!value.isFinite()) return "–"
        val scale = (2 - floor(log10(unit))).toInt().coerceIn(0, 12)
        val rounded = BigDecimal(value).setScale(scale, java.math.RoundingMode.HALF_EVEN)
        return write(if (rounded.signum() == 0 && value != 0.0 && abs(value) > unit / 1000) BigDecimal(value).round(MathContext(4)) else rounded, 9)
    }

    /** The value of a slider or a line. */
    fun number(value: Double): String = when {
        value.isNaN() -> "–"
        value.isInfinite() -> if (value > 0) "∞" else "-∞"
        else -> write(BigDecimal(value).round(MathContext(10)), 12)
    }

    private fun write(value: BigDecimal, maxLength: Int): String {
        val plain = value.stripTrailingZeros()
        if (plain.signum() == 0) return "0"
        val text = plain.toPlainString()
        if (text.length <= maxLength + (if (plain.signum() < 0) 1 else 0) + (if ('.' in text) 1 else 0)) return text
        val exponent = plain.precision() - plain.scale() - 1
        if (exponent in -3..maxLength - 1) return text
        return plain.scaleByPowerOfTen(-exponent).stripTrailingZeros().toPlainString() + "E" + exponent
    }

    /** The distance between lines when the axis shows parts of π: π times a power of two. */
    fun piStep(size: Double, count: Int): Double = Math.PI * 2.0.pow(floor(log2(size / count / Math.PI) + 0.5))

    fun piTick(value: Double, step: Double): String {
        val count = (value / step).roundToLong()
        if (count == 0L) return "0"
        val part = step / Math.PI
        var over = count * (if (part >= 1) part.roundToLong() else 1L)
        var under = if (part < 1) (1 / part).roundToLong() else 1L
        while (under > 1 && over % 2 == 0L) { over /= 2; under /= 2 }
        val top = when (over) { 1L -> "π"; -1L -> "-π"; else -> "${over}π" }
        return if (under == 1L) top else "$top/$under"
    }
}

/** A number typed into a field. */
fun graphNumberOrNull(text: String): Double? = text.trim().replace(',', '.').replace('−', '-').toDoubleOrNull()?.takeIf { it.isFinite() }
