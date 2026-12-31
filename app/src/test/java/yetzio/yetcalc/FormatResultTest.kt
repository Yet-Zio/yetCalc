package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Test
import yetzio.yetcalc.component.formatDecimal
import java.math.BigDecimal

class FormatResultTest {
    private fun formatResult(value: Double, plain: Boolean) = formatDecimal(BigDecimal(value.toString()), plain)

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
    fun hugeNumbersKeepTheirExponent() {
        assertEquals("1.0E5000", formatDecimal(BigDecimal("1E5000"), true))
        assertEquals("1.0E-5000", formatDecimal(BigDecimal("1E-5000"), true))
    }
}
