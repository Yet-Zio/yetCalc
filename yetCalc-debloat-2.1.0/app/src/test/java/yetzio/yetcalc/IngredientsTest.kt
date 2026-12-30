package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Test
import yetzio.yetcalc.component.INGREDIENTS
import yetzio.yetcalc.component.UNITS
import yetzio.yetcalc.component.parseDensities
import yetzio.yetcalc.component.parseDensity
import yetzio.yetcalc.component.volumeToWeight
import yetzio.yetcalc.component.weightToVolume
import yetzio.yetcalc.component.writeDensities
import yetzio.yetcalc.enums.UnitType

class IngredientsTest {
    private val cups = UNITS.getValue(UnitType.VOLUME)[7]
    private val litres = UNITS.getValue(UnitType.VOLUME)[5]
    private val grams = UNITS.getValue(UnitType.WEIGHT)[8]
    private val pounds = UNITS.getValue(UnitType.WEIGHT)[15]

    @Test
    fun convertsBothWays() {
        assertEquals("1000", volumeToWeight("1", litres, grams, "1"))
        assertEquals("125.39", volumeToWeight("1", cups, grams, "0.53"))
        assertEquals("250.78", volumeToWeight("2", cups, grams, "0.53"))
        assertEquals("2", weightToVolume("250.78", grams, cups, "0.53"))
        assertEquals("3.6174", weightToVolume("1", pounds, cups, "0.53"))
        assertEquals("0", volumeToWeight("0", cups, grams, "0.53"))
    }

    @Test
    fun noResultWithoutAmountOrDensity() {
        for (density in listOf("", "0", "-1", ".")) assertEquals("", volumeToWeight("1", cups, grams, density))
        assertEquals("", weightToVolume("", grams, cups, "1"))
    }

    @Test
    fun densities() {
        for (ingredient in INGREDIENTS) assertEquals(ingredient.density, true, parseDensity(ingredient.density) != null)
        val changed = mapOf(10 to "0.6", 24 to "0.8")
        assertEquals(changed, parseDensities(writeDensities(changed)))
        assertEquals(mapOf(1 to "2"), parseDensities("1=2;999=1;x=3;4;5=0;6=abc;"))
        assertEquals(emptyMap<Int, String>(), parseDensities(""))
    }
}
