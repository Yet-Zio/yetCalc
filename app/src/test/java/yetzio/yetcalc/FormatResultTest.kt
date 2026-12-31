package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Test
import yetzio.yetcalc.component.formatResult
import yetzio.yetcalc.component.displayNumber
import yetzio.yetcalc.component.groupThousands
import yetzio.yetcalc.component.removeThousandsSeparators

class FormatResultTest {
    @Test
    fun wholeNumbersHaveNoDecimals() {
        assertEquals("0", formatResult(0.0, false))
        assertEquals("9999999", formatResult(9999999.0, false))
        assertEquals("-12345678", formatResult(-12345678.0, false))
    }

    @Test
    fun scientificNotationIsKeptByDefault() {
        assertEquals("10000000000", formatResult(1e10, false))
        assertEquals("1.0E-7", formatResult(1e-7, false))
        assertEquals("-1.0E20", formatResult(-1e20, false))
    }

    @Test
    fun scientificNotationCanBeDisabled() {
        assertEquals("10000000000", formatResult(1e10, true))
        assertEquals("0.0000001", formatResult(1e-7, true))
        assertEquals("-100000000000000000000", formatResult(-1e20, true))
        assertEquals("0.5", formatResult(0.5, true))
    }

    @Test
    fun displayedNumbersUseSpacesAndSelectedDecimalPlaces() {
        assertEquals("1 234 567.891", displayNumber("1234567.891234", 3))
        assertEquals("-1 234 567.9", displayNumber("-1234567.8999", 1))
        assertEquals("1 234 567.89E8", groupThousands("1234567.89E8"))
        assertEquals("1.23E-7", displayNumber("1.234E-7", 2))
    }

    @Test
    fun groupedNumbersAreNormalizedBeforeParsing() {
        assertEquals("1234567.89 + 20", removeThousandsSeparators("1 234 567.89 + 20"))
        assertEquals("1, 234", removeThousandsSeparators("1, 234"))
        assertEquals("-12345", removeThousandsSeparators("-12 345"))
    }

    @Test
    fun invalidResultsAreNotConverted() {
        assertEquals("NaN", formatResult(Double.NaN, true))
        assertEquals("Infinity", formatResult(Double.POSITIVE_INFINITY, true))
    }
}
