package br.com.ares.contas.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class RecurrenceFrequency { DAILY, WEEKLY, MONTHLY, YEARLY }

/** Stable schedule dates; month and leap-year clamping never changes the anchor day. */
fun scheduledDates(anchor: LocalDate, frequency: RecurrenceFrequency, interval: Int, month: YearMonth): List<LocalDate> {
    require(interval > 0)
    val first = month.atDay(1)
    val last = month.atEndOfMonth()
    if (last < anchor) return emptyList()
    val result = mutableListOf<LocalDate>()
    when (frequency) {
        RecurrenceFrequency.DAILY, RecurrenceFrequency.WEEKLY -> {
            val step = interval.toLong() * if (frequency == RecurrenceFrequency.DAILY) 1 else 7
            var day = anchor
            if (day < first) day = day.plusDays(((java.time.temporal.ChronoUnit.DAYS.between(day, first) + step - 1) / step) * step)
            while (day <= last) { if (day >= first) result += day; day = day.plusDays(step) }
        }
        RecurrenceFrequency.MONTHLY -> {
            val months = java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(anchor), month)
            if (months >= 0 && months % interval == 0L) result += month.atDay(minOf(anchor.dayOfMonth, month.lengthOfMonth()))
        }
        RecurrenceFrequency.YEARLY -> {
            val years = month.year - anchor.year
            if (years >= 0 && years % interval == 0 && month.month == anchor.month) result += month.atDay(minOf(anchor.dayOfMonth, month.lengthOfMonth()))
        }
    }
    return result.filter { it >= anchor }
}

/** Zero-based position of a scheduled occurrence, or null when date is off the rule's schedule. */
fun recurrenceOccurrenceIndex(anchor: LocalDate, frequency: RecurrenceFrequency, interval: Int, date: LocalDate): Int? {
    require(interval > 0)
    if (date < anchor) return null
    val index = when (frequency) {
        RecurrenceFrequency.DAILY -> {
            val days = ChronoUnit.DAYS.between(anchor, date)
            if (days % interval != 0L) return null
            days / interval
        }
        RecurrenceFrequency.WEEKLY -> {
            val step = interval.toLong() * 7L
            val days = ChronoUnit.DAYS.between(anchor, date)
            if (days % step != 0L) return null
            days / step
        }
        RecurrenceFrequency.MONTHLY -> {
            val months = ChronoUnit.MONTHS.between(YearMonth.from(anchor), YearMonth.from(date))
            if (months % interval != 0L || date.dayOfMonth != minOf(anchor.dayOfMonth, YearMonth.from(date).lengthOfMonth())) return null
            months / interval
        }
        RecurrenceFrequency.YEARLY -> {
            val years = date.year - anchor.year
            if (years % interval != 0 || date.month != anchor.month || date.dayOfMonth != minOf(anchor.dayOfMonth, YearMonth.from(date).lengthOfMonth())) return null
            years.toLong() / interval
        }
    }
    return index.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt()
}

/** Splits cents evenly and assigns any remainder cents to the first installments. */
fun installmentAmount(totalCents: Long, installmentCount: Int, zeroBasedIndex: Int): Long {
    require(totalCents > 0 && installmentCount > 0 && zeroBasedIndex in 0 until installmentCount)
    val base = totalCents / installmentCount
    val remainder = totalCents % installmentCount
    return base + if (zeroBasedIndex < remainder) 1 else 0
}
