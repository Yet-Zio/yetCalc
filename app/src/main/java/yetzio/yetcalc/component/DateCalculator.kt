package yetzio.yetcalc.component

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.temporal.ChronoUnit

data class DateDifference(
    val period: Period,
    val totalDays: Long,
    val hours: Long = 0,
    val minutes: Long = 0
) {
    val weeks: Long get() = totalDays / 7
    val daysAfterWeeks: Long get() = totalDays % 7
}

object DateCalculator {
    fun difference(first: LocalDate, second: LocalDate): DateDifference =
        difference(first.atStartOfDay(), second.atStartOfDay())

    /** Calendar-aware difference between two date/time values, in either order. */
    fun difference(first: LocalDateTime, second: LocalDateTime): DateDifference {
        val from = minOf(first, second)
        val to = maxOf(first, second)
        val years = ChronoUnit.YEARS.between(from, to).toInt()
        val afterYears = from.plusYears(years.toLong())
        val months = ChronoUnit.MONTHS.between(afterYears, to).toInt()
        val afterMonths = afterYears.plusMonths(months.toLong())
        val days = ChronoUnit.DAYS.between(afterMonths, to).toInt()
        val afterDays = afterMonths.plusDays(days.toLong())
        val remainder = Duration.between(afterDays, to)
        val hours = remainder.toHours()
        val minutes = remainder.minusHours(hours).toMinutes()
        return DateDifference(
            Period.of(years, months, days),
            ChronoUnit.DAYS.between(from.toLocalDate(), to.toLocalDate()),
            hours,
            minutes
        )
    }

    fun add(date: LocalDate, years: Long, months: Long, days: Long, subtract: Boolean): LocalDate? {
        val sign = if (subtract) -1 else 1
        return try {
            date.plusYears(sign * years).plusMonths(sign * months).plusDays(sign * days).takeIf { it.year in 1..9999 }
        } catch (e: java.time.DateTimeException) {
            null
        }
    }

    fun addDateTime(
        date: LocalDate,
        years: Long,
        months: Long,
        days: Long,
        hours: Long,
        minutes: Long,
        subtract: Boolean
    ): LocalDateTime? = addDateTime(date.atStartOfDay(), years, months, days, hours, minutes, subtract)

    /** Adds calendar and clock units to a selected start date/time. */
    fun addDateTime(
        date: LocalDateTime,
        years: Long,
        months: Long,
        days: Long,
        hours: Long,
        minutes: Long,
        subtract: Boolean
    ): LocalDateTime? {
        val sign = if (subtract) -1L else 1L
        return try {
            date.plusYears(sign * years)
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
