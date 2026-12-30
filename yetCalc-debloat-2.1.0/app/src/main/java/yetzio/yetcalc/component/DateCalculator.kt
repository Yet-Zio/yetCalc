package yetzio.yetcalc.component

import java.time.LocalDate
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

    /** The next birthday after [today]. Someone born on 29 February has it on the 28th in common years. */
    fun nextBirthday(birth: LocalDate, today: LocalDate): LocalDate {
        var years = ChronoUnit.YEARS.between(birth, today).coerceAtLeast(0)
        while (!birth.plusYears(years).isAfter(today)) years++
        return birth.plusYears(years)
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
}
