package yetzio.yetcalc.component

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private const val READABLE = 4.5
private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

/** Moves [color] towards [target] until its contrast is good enough. */
private fun shift(color: Int, target: Int, wanted: Double = READABLE, contrast: (Int) -> Double) =
    (0..20).map { blend(color, target, it / 20.0) }.firstOrNull { contrast(it) >= wanted } ?: target

/** The [color], changed as little as needed to be seen on [background]. */
fun readableOn(color: Int, background: Int) =
    shift(color, if (isDark(background)) WHITE else BLACK) { contrast(it, background) }

/** Returns whether a color is perceptually closer to black than white. */
internal fun isDark(color: Int) = contrast(color, WHITE) >= contrast(color, BLACK)

fun blend(from: Int, to: Int, amount: Double): Int {
    fun channel(shift: Int): Int {
        val start = from shr shift and 0xFF
        return (start + ((to shr shift and 0xFF) - start) * amount).roundToInt() shl shift
    }
    return BLACK or channel(16) or channel(8) or channel(0)
}

/** The contrast ratio as defined by WCAG, from 1 to 21. */
fun contrast(first: Int, second: Int): Double {
    val a = luminance(first)
    val b = luminance(second)
    return (max(a, b) + 0.05) / (min(a, b) + 0.05)
}

private fun luminance(color: Int): Double {
    fun channel(shift: Int): Double {
        val value = (color shr shift and 0xFF) / 255.0
        return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}
