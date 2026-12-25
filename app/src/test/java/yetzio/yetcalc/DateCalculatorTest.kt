package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import yetzio.yetcalc.component.DateCalculator
import java.time.LocalDate
import java.time.Period

class DateCalculatorTest {
    private fun date(text: String) = LocalDate.parse(text)

    @Test
    fun differenceWorksInBothDirections() {
        for ((a, b) in listOf("2024-01-31" to "2025-03-01", "2025-03-01" to "2024-01-31")) {
            val result = DateCalculator.difference(date(a), date(b))
            assertEquals(Period.of(1, 1, 1), result.period)
            assertEquals(395, result.totalDays)
            assertEquals(56, result.weeks)
            assertEquals(3, result.daysAfterWeeks)
        }
    }

    @Test
    fun nextBirthdayIsAlwaysInTheFuture() {
        assertEquals(date("2027-05-01"), DateCalculator.nextBirthday(date("1990-05-01"), date("2026-12-25")))
        assertEquals(date("2027-12-25"), DateCalculator.nextBirthday(date("1990-12-25"), date("2026-12-25")))
        assertEquals(date("2026-12-26"), DateCalculator.nextBirthday(date("1990-12-26"), date("2026-12-25")))
        assertEquals(date("2027-02-28"), DateCalculator.nextBirthday(date("2024-02-29"), date("2026-12-25")))
        assertEquals(date("2028-02-29"), DateCalculator.nextBirthday(date("2024-02-29"), date("2027-03-01")))
    }

    @Test
    fun timeCanBeAddedAndSubtracted() {
        assertEquals(date("2024-02-29"), DateCalculator.add(date("2024-01-31"), 0, 1, 0, false))
        assertEquals(date("2023-12-22"), DateCalculator.add(date("2025-01-31"), 1, 1, 9, true))
        assertNull(DateCalculator.add(date("2025-01-31"), 99999, 0, 0, false))
        assertNull(DateCalculator.add(date("2025-01-31"), 9999999999, 0, 0, true))
    }
}
