package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import yetzio.yetcalc.component.CustomUnit
import yetzio.yetcalc.component.UNITS
import yetzio.yetcalc.component.convertUnit
import yetzio.yetcalc.component.parseCustomUnits
import yetzio.yetcalc.component.writeCustomUnits
import yetzio.yetcalc.enums.UnitType

class CustomUnitsTest {
    private val smoot = CustomUnit(5000, UnitType.LENGTH, "smoot", "1.7018", 7)

    @Test
    fun convertsLikeOtherUnits() {
        val metres = UNITS.getValue(UnitType.LENGTH)[7]
        assertEquals("620.13592", convertUnit("364.4", smoot.toConvUnit()!!, metres))
        assertEquals("1", convertUnit("1.7018", metres, smoot.toConvUnit()!!))
    }

    @Test
    fun temperaturesHaveAnOffset() {
        val (celsius, fahrenheit) = UNITS.getValue(UnitType.TEMPERATURE)
        // Fahrenheit, but defined by hand
        val custom = CustomUnit(5001, UnitType.TEMPERATURE, "F", "0.5", 0, "-10").toConvUnit()!!
        assertEquals("40", convertUnit("100", custom, celsius))
        assertEquals("104", convertUnit("100", custom, fahrenheit))
        assertEquals("0", convertUnit("-10", celsius, custom))
    }

    @Test
    fun wrongSizesAreRejected() {
        for (size in listOf("", "0", "-1", "abc", "1e999999999")) assertNull(size, smoot.copy(size = size).toConvUnit())
        assertNull(smoot.copy(reference = 99).toConvUnit())
        // A multiple of dBm makes no sense
        assertNull(CustomUnit(5002, UnitType.POWER, "x", "2", 5).toConvUnit())
    }

    @Test
    fun readsOnlyValidUnits() {
        val units = listOf(smoot, smoot.copy(id = 5001, size = "0"), smoot.copy(id = 3), smoot.copy(id = 5002, name = " "), smoot.copy(name = "same id"))
        assertEquals(listOf(smoot), parseCustomUnits(writeCustomUnits(units)))
        for (text in listOf("", "[]", "{}", "[1]", "[{}]", "null")) assertEquals(text, emptyList<CustomUnit>(), parseCustomUnits(text))
    }
}
