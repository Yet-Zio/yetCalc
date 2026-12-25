package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import yetzio.yetcalc.component.currencyFlag
import yetzio.yetcalc.component.currencyName
import yetzio.yetcalc.component.formatAmount
import java.math.BigDecimal
import java.util.Locale

class CurrencyListTest {
    @Test
    fun amounts() {
        fun check(expected: String, amount: String) = assertEquals(expected, formatAmount(BigDecimal(amount), Locale.US))
        check("1,234,567.89", "1234567.891")
        check("1.00", "1")
        check("0.00", "0")
        check("0.8765", "0.87654")
        check("0.00001235", "0.0000123456")
        assertEquals("1.234,50", formatAmount(BigDecimal("1234.5"), Locale.GERMANY))
    }

    @Test
    fun namesAndFlags() {
        assertEquals("US Dollar", currencyName("usd", Locale.US))
        assertNull(currencyName("1INCH"))
        assertEquals("\uD83C\uDDEA\uD83C\uDDFA", currencyFlag("EUR"))
        assertNull(currencyFlag("XAF"))
        assertNull(currencyFlag("BTC"))
    }
}
