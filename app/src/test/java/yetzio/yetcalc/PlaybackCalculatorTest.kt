package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import yetzio.yetcalc.component.UnitConv
import yetzio.yetcalc.component.playbackDuration
import java.math.BigDecimal

class PlaybackCalculatorTest {
    @Test
    fun durationsFollowTheSpeed() {
        assertEquals(3600L, playbackDuration(5400, BigDecimal("1.5")))
        assertEquals(200L, playbackDuration(100, BigDecimal("0.5")))
        assertEquals(33L, playbackDuration(100, BigDecimal("3")))
        assertNull(playbackDuration(100, BigDecimal.ZERO))
    }

    @Test
    fun pressureUnits() {
        assertEquals(29.9212556, UnitConv.Pressure.convert(0, 12, 1.0), 1e-6) // atm to inHg
        assertEquals(406.782, UnitConv.Pressure.convert(0, 13, 1.0), 1e-3) // atm to inH2O
        assertEquals(1013.25, UnitConv.Pressure.convert(0, 14, 1.0), 1e-9) // atm to mbar
        assertEquals(1.0, UnitConv.Pressure.convert(12, 11, 1.0) / 25.4, 1e-9) // inHg to mmHg
        assertEquals(760.0, UnitConv.Pressure.convert(0, 1, 1.0), 1e-9) // atm to Torr
        assertEquals(14.6959488, UnitConv.Pressure.convert(0, 5, 1.0), 1e-6) // atm to psi
        for (unit in 0..14) assertEquals(5.0, UnitConv.Pressure.convert(2, unit, UnitConv.Pressure.convert(unit, 2, 5.0)), 1e-9)
    }
}
