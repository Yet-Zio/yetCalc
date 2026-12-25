package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Test
import yetzio.yetcalc.component.UNITS
import yetzio.yetcalc.component.convertUnit
import yetzio.yetcalc.enums.UnitType
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class UnitsTest {
    // The same names the app shows, so a unit in the wrong place is noticed
    private val names: Map<String, List<String>> by lazy {
        val file = listOf(File("src/main/res/values/strings.xml"), File("app/src/main/res/values/strings.xml")).first { it.exists() }
        val arrays = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("string-array")
        (0 until arrays.length).map { arrays.item(it) as org.w3c.dom.Element }.associate { array ->
            val items = array.getElementsByTagName("item")
            array.getAttribute("name") to (0 until items.length).map { items.item(it).textContent }
        }
    }

    private val lists = mapOf(
        UnitType.LENGTH to "lengthlist", UnitType.VOLUME to "volumelist", UnitType.AREA to "arealist",
        UnitType.WEIGHT to "weightormasslist", UnitType.TEMPERATURE to "temperaturelist", UnitType.SPEED to "speedlist",
        UnitType.POWER to "powerlist", UnitType.ENERGY to "energylist", UnitType.PRESSURE to "pressurelist",
        UnitType.TIME to "timelist", UnitType.ANGLE to "anglelist", UnitType.DATA to "datalist"
    )

    private fun check(type: UnitType, amount: String, from: String, to: String, expected: String) {
        val list = names.getValue(lists.getValue(type))
        fun unit(name: String) = UNITS.getValue(type)[list.indices.single { list[it] == name || list[it].startsWith("$name(") }]
        assertEquals("$amount $from in $to", expected, convertUnit(amount, unit(from), unit(to)))
    }

    @Test
    fun everyNameHasAUnit() {
        for ((type, list) in lists) assertEquals(list, names.getValue(list).size, UNITS.getValue(type).size)
    }

    @Test
    fun lengthAndArea() {
        check(UnitType.LENGTH, "1", "Miles", "Metres", "1609.344")
        check(UnitType.LENGTH, "1", "Millimetres", "Inches", "0.03937007874015748")
        check(UnitType.LENGTH, "1", "Nautical Miles", "Kilometres", "1.852")
        check(UnitType.LENGTH, "8", "Furlongs", "Miles", "1")
        check(UnitType.AREA, "1", "Acres", "Square metres", "4046.8564224")
        check(UnitType.AREA, "1", "Square miles", "Acres", "640")
        check(UnitType.AREA, "1", "Square feet", "Square inches", "144")
        check(UnitType.AREA, "1", "Square nautical miles", "Square metres", "3429904")
        check(UnitType.AREA, "121", "Tsubos", "Square metres", "400")
    }

    @Test
    fun volume() {
        check(UnitType.VOLUME, "1", "Gallons(US)", "Litres", "3.785411784")
        check(UnitType.VOLUME, "1", "Gallons(UK)", "Litres", "4.54609")
        check(UnitType.VOLUME, "1", "Gallons(US)", "Cups(US)", "16")
        check(UnitType.VOLUME, "1", "Cups(US)", "Tablespoons(US)", "16")
        check(UnitType.VOLUME, "1", "Tablespoons(US)", "Teaspoons(US)", "3")
        check(UnitType.VOLUME, "1", "Pints(UK)", "Fluid Ounces(UK)", "20")
        check(UnitType.VOLUME, "1", "Oil Barrels(US)", "Gallons(US)", "42")
        check(UnitType.VOLUME, "1", "Barrels(UK)", "Gallons(UK)", "36")
        check(UnitType.VOLUME, "0.001", "Teaspoons(US)", "Microlitres", "4.92892159375")
        check(UnitType.VOLUME, "20", "Drops", "Millilitres", "1")
    }

    @Test
    fun weight() {
        // The reported numbers of #54 ended in a rounding error
        check(UnitType.WEIGHT, "3.3", "Milligrams", "Grams", "0.0033")
        check(UnitType.WEIGHT, "1", "Pounds", "Grams", "453.59237")
        check(UnitType.WEIGHT, "1", "Pounds", "Ounces", "16")
        check(UnitType.WEIGHT, "1", "Pounds", "Grains", "7000")
        check(UnitType.WEIGHT, "1", "Ounces", "Grams", "28.349523125")
        check(UnitType.WEIGHT, "1", "Tons(UK)", "Stones", "160")
        check(UnitType.WEIGHT, "1", "Tons(US)", "Kilograms", "907.18474")
        check(UnitType.WEIGHT, "1", "Kilograms", "Newtons", "9.80665")
        check(UnitType.WEIGHT, "1", "Catties(China 市斤)", "Grams", "500")
        check(UnitType.WEIGHT, "1", "Catties(Taiwan 台斤)", "Grams", "600")
    }

    @Test
    fun temperature() {
        check(UnitType.TEMPERATURE, "-40", "Celsius", "Fahrenheit", "-40")
        check(UnitType.TEMPERATURE, "98.6", "Fahrenheit", "Celsius", "37")
        check(UnitType.TEMPERATURE, "0", "Kelvin", "Celsius", "-273.15")
        check(UnitType.TEMPERATURE, "0", "Kelvin", "Fahrenheit", "-459.67")
        check(UnitType.TEMPERATURE, "100", "Celsius", "Rankine scale", "671.67")
        check(UnitType.TEMPERATURE, "100", "Celsius", "Delisle scale", "0")
        check(UnitType.TEMPERATURE, "100", "Celsius", "Newton scale", "33")
        check(UnitType.TEMPERATURE, "100", "Celsius", "Réaumur scale", "80")
        check(UnitType.TEMPERATURE, "100", "Celsius", "Rømer scale", "60")
    }

    @Test
    fun speedPowerAndEnergy() {
        check(UnitType.SPEED, "1", "Miles per hour", "Metres per second", "0.44704")
        check(UnitType.SPEED, "1", "Knots", "Kilometres per hour", "1.852")
        check(UnitType.SPEED, "1", "Metres per second", "Kilometres per hour", "3.6")
        check(UnitType.POWER, "1", "Horsepower", "Watts", "745.69987158227022")
        check(UnitType.POWER, "1", "Horsepower", "Foot-pounds per minute", "33000")
        check(UnitType.POWER, "1", "Tons of refrigeration", "BTUs per hour", "12000")
        check(UnitType.ENERGY, "1", "Kilowatt hours", "Kilojoules", "3600")
        check(UnitType.ENERGY, "1", "Foot-pounds", "Joules", "1.3558179483314004")
        check(UnitType.ENERGY, "1", "Electron volts", "Joules", "1.602176634E-19")
    }

    @Test
    fun decibelMilliwattsAreALogarithm() {
        check(UnitType.POWER, "0", "Decibel-milliwatts", "Watts", "0.001")
        check(UnitType.POWER, "30", "Decibel-milliwatts", "Watts", "1")
        check(UnitType.POWER, "1", "Kilowatts", "Decibel-milliwatts", "60")
        check(UnitType.POWER, "-30", "Decibel-milliwatts", "Watts", "0.000001")
        check(UnitType.POWER, "0", "Watts", "Decibel-milliwatts", "")
        check(UnitType.POWER, "100000", "Decibel-milliwatts", "Watts", "")
    }

    @Test
    fun pressure() {
        check(UnitType.PRESSURE, "1", "Atmospheres", "Torrs", "760")
        check(UnitType.PRESSURE, "1", "Atmospheres", "Millibars", "1013.25")
        check(UnitType.PRESSURE, "1", "Pounds per square inch", "Pascals", "6894.757293168361")
        check(UnitType.PRESSURE, "1", "Inches of mercury", "Millimetres of mercury", "25.4")
        check(UnitType.PRESSURE, "1", "Inches of water", "Pascals", "249.08891")
    }

    @Test
    fun timeAngleAndData() {
        check(UnitType.TIME, "1", "Years", "Days", "365")
        check(UnitType.TIME, "1", "Years", "Months", "12")
        check(UnitType.TIME, "1", "Fortnights", "Days", "14")
        check(UnitType.ANGLE, "180", "Degrees", "Radians", "3.141592653589793")
        check(UnitType.ANGLE, "1", "Turns", "Gradians", "400")
        check(UnitType.ANGLE, "1", "Degrees", "Seconds of arc", "3600")
        check(UnitType.DATA, "1", "Tebibytes", "Bytes", "1099511627776")
        check(UnitType.DATA, "1", "Yobibytes", "Zebibytes", "1024")
        check(UnitType.DATA, "8", "Gigabits", "Gigabytes", "1")
        check(UnitType.DATA, "1", "Bytes", "Crumbs", "4")
    }

    @Test
    fun ignoresWhatIsNotANumber() {
        for (text in listOf("", ".", "-", "abc", "1e999999999", "NaN")) check(UnitType.LENGTH, text, "Metres", "Feet", "")
        check(UnitType.LENGTH, "1.0E-9", "Metres", "Nanometres", "1")
        check(UnitType.LENGTH, "1.", "Metres", "Centimetres", "100")
    }

    @Test
    fun convertingBackGivesTheSameNumber() {
        // Tiny temperatures disappear next to the 273.15 of Celsius
        for ((type, units) in UNITS - UnitType.TEMPERATURE) for (from in units) for (to in units) {
            val there = convertUnit("12.5", from, to)
            val back = convertUnit(there, to, from).toDouble()
            assertEquals("$type ${units.indexOf(from)} ${units.indexOf(to)}", 12.5, back, 1e-9)
        }
    }
}
