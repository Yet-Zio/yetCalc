package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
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
}
