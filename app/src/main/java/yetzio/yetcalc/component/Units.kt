package yetzio.yetcalc.component

import yetzio.yetcalc.engine.Rational
import yetzio.yetcalc.enums.UnitType
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlin.math.log10
import kotlin.math.pow

// Longer numbers, like a pasted 1e999999999, would take forever
private const val MAX_EXPONENT = 400

/** Converts to and from the base unit of its group. The result is null if there is none, e.g. dBm for 0 W. */
internal interface ConvUnit {
    fun toBase(value: Rational): Rational?
    fun fromBase(value: Rational): Rational?
}

/** [factor] is the size in the base unit, [offset] the value of zero in the base unit. */
internal class LinearUnit(val factor: Rational, val offset: Rational = r("0")) : ConvUnit {
    override fun toBase(value: Rational) = value * factor + offset
    override fun fromBase(value: Rational) = (value - offset) / factor
}

/** Decibels of a milliwatt are a logarithm: 0 dBm is 1 mW, 10 dBm is 10 mW and 20 dBm is 100 mW. */
private object DecibelMilliwatt : ConvUnit {
    override fun toBase(value: Rational): Rational? = of(10.0.pow((value.round(17).toDouble() - 30) / 10)).takeIf { it?.isZero == false }

    override fun fromBase(value: Rational): Rational? =
        if (value.num.signum() <= 0) null else of(10 * log10(value.round(17).toDouble()) + 30)

    private fun of(value: Double) =
        if (value.isNaN() || value.isInfinite()) null else Rational.of(BigDecimal(value).round(MathContext(14)))
}

/** A decimal number or a fraction of two. */
internal fun r(text: String): Rational {
    val parts = text.split("/").map { Rational.of(BigDecimal(it)) }
    return if (parts.size == 2) parts[0] / parts[1] else parts[0]
}

private fun units(vararg factors: Any): List<ConvUnit> = factors.map {
    when (it) {
        is Rational -> LinearUnit(it)
        is String -> LinearUnit(r(it))
        else -> it as ConvUnit
    }
}

private val INCH = r("0.0254")
private val FOOT = r("0.3048")
private val YARD = r("0.9144")
private val MILE = r("1609.344")
private val NAUTICAL_MILE = r("1852")
private val FURLONG = r("201.168")

private val GALLON_US = INCH.pow(3) * r("231")
private val GALLON_UK = r("0.00454609")

private val POUND = r("0.45359237")
private val GRAVITY = r("9.80665")
private val FOOT_POUND = FOOT * POUND * GRAVITY
private val PSI = POUND * GRAVITY / INCH.pow(2)
private val MMHG = r("133.322387415")
private val CALORIE = r("4.184")
private val BTU = r("1055.05585262")

private val HOUR = r("3600")
private val FORTNIGHT = r("1209600")
private val YEAR = r("31536000")

private val PI = Rational.of(BigDecimal("3.14159265358979323846264338327950288419716939937510"))

private fun temperature(factor: String, offset: String) = LinearUnit(r(factor), r(offset))

private fun dataUnits(): List<ConvUnit> {
    val prefixes = (1..8).flatMap { power ->
        val decimal = Rational.of(BigInteger.valueOf(1000).pow(power), BigInteger.ONE)
        val binary = Rational.of(BigInteger.valueOf(1024).pow(power), BigInteger.ONE)
        listOf(decimal, binary, decimal * r("8"), binary * r("8"))
    }
    return units("1", "4", "2", "8", *prefixes.toTypedArray())
}

/** The units of each group in the order of their names in strings.xml. Add new ones at the end, positions are saved. */
internal val UNITS: Map<UnitType, List<ConvUnit>> = mapOf(
    // Metres
    UnitType.LENGTH to units(
        "1e-15", "1e-12", "1e-9", "1e-6", "0.001", "0.01", "0.1", "1", "10", "100", "1000",
        INCH, FOOT, YARD, MILE, NAUTICAL_MILE, "1e6", "1e9", "1e12", "1e15", FURLONG
    ),
    // Cubic metres
    UnitType.VOLUME to units(
        "1e-9", "5e-8", "1e-6", "1e-6", "1e-4", "0.001", "1",
        GALLON_US / r("16"), GALLON_UK / r("16"), GALLON_US / r("8"), GALLON_UK / r("8"),
        GALLON_US / r("4"), GALLON_UK / r("4"), GALLON_US, GALLON_UK,
        INCH.pow(3) * r("7056"), GALLON_US * r("31.5"), GALLON_US * r("31"), GALLON_US * r("42"), GALLON_UK * r("36"),
        INCH.pow(3), FOOT.pow(3), YARD.pow(3),
        GALLON_US / r("768"), GALLON_UK / r("768"), GALLON_US / r("256"), GALLON_UK / r("256"),
        GALLON_US / r("128"), GALLON_UK / r("160")
    ),
    // Square metres
    UnitType.AREA to units(
        "1e-6", "1e-4", "0.01", "1", "100", "10000", "1e6", "10000",
        MILE.pow(2), MILE.pow(2) / r("640"), INCH.pow(2), FOOT.pow(2), YARD.pow(2), NAUTICAL_MILE.pow(2),
        "1000", "400/121", "400/121", "3930.395625", "1e12", "1e18", "1e24", "1e30"
    ),
    // Kilograms. The Newton is the mass that weighs 1 N on Earth.
    UnitType.WEIGHT to units(
        "1e-18", "1e-15", "1e-12", "1e-9", "0.0002", "1e-6", "1e-5", "1e-4", "0.001", "0.01", "0.1", "1",
        r("1") / GRAVITY, "1000", POUND / r("16"), POUND, POUND * r("14"), POUND * r("2000"), POUND * r("2240"),
        "0.6", POUND / r("7000"), "1e6", "1e9", "1e12", "0.5", "0.60478982"
    ),
    // Kelvin
    UnitType.TEMPERATURE to units(
        temperature("1", "273.15"), temperature("5/9", "45967/180"), "1", "5/9",
        temperature("-2/3", "373.15"), temperature("100/33", "273.15"), temperature("5/4", "273.15"),
        LinearUnit(r("40/21"), r("273.15") - r("7.5") * r("40/21")),
        "1e-24", "1e-18", "1e-15", "1e-12", "1e-9", "1e-6", "0.001",
        "1000", "1e6", "1e9", "1e12", "1e15", "1e18", "1e21", "1e24"
    ),
    // Metres per second. Mach is for dry air at 20 °C.
    UnitType.SPEED to units(
        "0.01", "1", "5/18", MILE / HOUR, NAUTICAL_MILE / HOUR, FOOT, FOOT / r("60"), INCH, "343",
        FURLONG / FORTNIGHT, r("1e-6") / YEAR, "299792458"
    ),
    // Watts
    UnitType.POWER to units(
        "1", "1000", FOOT_POUND * r("550"), "1e-7", FOOT_POUND / r("60"), DecibelMilliwatt,
        CALORIE / HOUR, BTU / HOUR, BTU * r("12000") / HOUR
    ),
    // Joules
    UnitType.ENERGY to units(
        "1.602176634e-19", "1", "1000", "1e-7", CALORIE, BTU, "3600000", CALORIE * r("1000"), FOOT_POUND
    ),
    // Pascals
    UnitType.PRESSURE to units(
        "101325", "101325/760", "1", "1000", PSI * r("1000"), PSI, "3064.306", "100000", "98066.5", "0.1", "1000",
        MMHG, MMHG * r("25.4"), "249.08891", "100"
    ),
    // Seconds. A year has 365 days and a month is a twelfth of it.
    UnitType.TIME to units(
        "1e-9", "1e-6", "0.001", "0.01", "1", "60", HOUR, "86400", "604800", FORTNIGHT,
        YEAR / r("12"), YEAR, YEAR * r("10"), YEAR * r("100"), YEAR * r("1000"), YEAR * r("230e6")
    ),
    // Degrees
    UnitType.ANGLE to units("1", r("180") / PI, "0.9", "360", r("0.18") / PI, "1/60", "1/3600"),
    // Bits
    UnitType.DATA to dataUnits()
)

/** The number typed in [text], null if it is not one that can be converted. */
internal fun parseAmount(text: String): Rational? {
    val number = text.trim().toBigDecimalOrNull() ?: return null
    return if (number.scale() in -MAX_EXPONENT..MAX_EXPONENT && number.precision() <= MAX_EXPONENT) Rational.of(number) else null
}

/** Returns an empty text if there is no result. */
internal fun convertUnit(text: String, from: ConvUnit, to: ConvUnit): String {
    val result = parseAmount(text)?.let(from::toBase)?.let(to::fromBase) ?: return ""
    return formatDecimal(toDisplayDecimal(result, false), false)
}
