package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import yetzio.yetcalc.component.DateCalculator
import java.time.LocalDate
import java.time.LocalDateTime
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
    fun dateTimeSupportsHoursAndMinutes() {
        assertEquals(
            java.time.LocalDateTime.parse("2024-02-29T02:45"),
            DateCalculator.addDateTime(date("2024-02-28"), 0, 0, 1, 2, 45, false)
        )
        assertEquals(
            java.time.LocalDateTime.parse("2024-02-29T22:30"),
            DateCalculator.addDateTime(date("2024-03-01"), 0, 0, 0, 1, 30, true)
        )
    }

    @Test
    fun differenceIncludesHoursAndMinutesAcrossMidnight() {
        val result = DateCalculator.difference(
            LocalDateTime.parse("2024-01-01T23:00"),
            LocalDateTime.parse("2024-01-02T01:30")
        )
        assertEquals(Period.ZERO, result.period)
        assertEquals(2, result.hours)
        assertEquals(30, result.minutes)
    }

    @Test
    fun dateTimeAddSubtractPreservesStartTime() {
        val start = LocalDateTime.parse("2024-03-01T10:25")
        assertEquals(
            LocalDateTime.parse("2024-03-02T12:40"),
            DateCalculator.addDateTime(start, 0, 0, 1, 2, 15, false)
        )
    }

    @Test
    fun timeCanBeAddedAndSubtracted() {
        assertEquals(date("2024-02-29"), DateCalculator.add(date("2024-01-31"), 0, 1, 0, false))
        assertEquals(date("2023-12-22"), DateCalculator.add(date("2025-01-31"), 1, 1, 9, true))
        assertNull(DateCalculator.add(date("2025-01-31"), 99999, 0, 0, false))
        assertNull(DateCalculator.add(date("2025-01-31"), 9999999999, 0, 0, true))
    }
}
