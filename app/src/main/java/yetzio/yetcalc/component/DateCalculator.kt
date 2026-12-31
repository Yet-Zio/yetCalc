package yetzio.yetcalc.component

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.temporal.ChronoUnit

data class DateDifference(val period: Period, val totalDays: Long) {
    val weeks: Long get() = totalDays / 7
    val daysAfterWeeks: Long get() = totalDays % 7
}

object DateCalculator {
    /** The time between two dates, in any order. */
    fun difference(first: LocalDate, second: LocalDate): DateDifference {
        val from = minOf(first, second)
        val to = maxOf(first, second)
        return DateDifference(Period.between(from, to), ChronoUnit.DAYS.between(from, to))
    }

    /** Null if the result is outside of the years 1 to 9999. */
    fun add(date: LocalDate, years: Long, months: Long, days: Long, subtract: Boolean): LocalDate? {
        val sign = if (subtract) -1 else 1
        return try {
            date.plusYears(sign * years).plusMonths(sign * months).plusDays(sign * days).takeIf { it.year in 1..9999 }
        } catch (e: java.time.DateTimeException) {
            null
        }
    }

    /** Adds calendar units and clock units to the start date. Returns null outside years 1–9999. */
    fun addDateTime(
        date: LocalDate,
        years: Long,
        months: Long,
        days: Long,
        hours: Long,
        minutes: Long,
        subtract: Boolean
    ): LocalDateTime? {
        val sign = if (subtract) -1L else 1L
        return try {
            date.atStartOfDay()
                .plusYears(sign * years)
                .plusMonths(sign * months)
                .plusDays(sign * days)
                .plusHours(sign * hours)
                .plusMinutes(sign * minutes)
                .takeIf { it.year in 1..9999 }
        } catch (_: java.time.DateTimeException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }
}
