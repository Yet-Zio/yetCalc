package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.ProgrammerCalculator
import yetzio.yetcalc.component.convertNumbers
import yetzio.yetcalc.enums.NumberSystem
import yetzio.yetcalc.enums.NumberSystem.BIN
import yetzio.yetcalc.enums.NumberSystem.DEC
import yetzio.yetcalc.enums.NumberSystem.HEX
import yetzio.yetcalc.enums.NumberSystem.OCT

class ProgrammerCalculatorTest {
    private fun result(expr: String, system: NumberSystem) = (ProgrammerCalculator().evaluate(expr, system) as CalcResult.Value).text

    @Test
    fun calculatesInEveryNumberSystem() {
        assertEquals("F", result("FF AND F", HEX))
        assertEquals("15", result("255 AND 15", DEC))
        assertEquals("17", result("377 AND 17", OCT))
        assertEquals("1000", result("1010 - 10", BIN))
        assertEquals(CalcResult.Error.TOO_LARGE, ProgrammerCalculator().evaluate("FFFFFFFFFFFFFFFFF", HEX))
    }

    @Test
    fun writesNumbersInAnotherSystem() {
        assertEquals("255 AND 15", convertNumbers("FF AND F", HEX, DEC))
        assertEquals("-1010*(11+1)", convertNumbers("-10*(3+1)", DEC, BIN))
        assertEquals(" NOT A RoL 2", convertNumbers(" NOT 12 RoL 2", OCT, HEX))
        assertEquals("FF AND F", convertNumbers("FF AND F", HEX, HEX))
        assertThrows(NumberFormatException::class.java) { convertNumbers("99999999999999999999", DEC, HEX) }
    }
}
