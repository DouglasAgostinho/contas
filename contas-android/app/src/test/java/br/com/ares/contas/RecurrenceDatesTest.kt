package br.com.ares.contas

import br.com.ares.contas.domain.RecurrenceFrequency
import br.com.ares.contas.domain.installmentAmount
import br.com.ares.contas.domain.recurrenceOccurrenceIndex
import br.com.ares.contas.domain.scheduledDates
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurrenceDatesTest {
    @Test fun installmentSplitPreservesTotalAndOccurrenceOrderAcrossClampedMonths() {
        val anchor = LocalDate.of(2025, 1, 31)
        assertEquals(0, recurrenceOccurrenceIndex(anchor, RecurrenceFrequency.MONTHLY, 1, LocalDate.of(2025, 1, 31)))
        assertEquals(1, recurrenceOccurrenceIndex(anchor, RecurrenceFrequency.MONTHLY, 1, LocalDate.of(2025, 2, 28)))
        assertEquals(2, recurrenceOccurrenceIndex(anchor, RecurrenceFrequency.MONTHLY, 1, LocalDate.of(2025, 3, 31)))
        val portions = (0..2).map { installmentAmount(10_000, 3, it) }
        assertEquals(listOf(3_334L, 3_333L, 3_333L), portions)
        assertEquals(10_000L, portions.sum())
    }

    @Test fun monthly31ClampsInFebruaryAndReturnsTo31() {
        val anchor = LocalDate.of(2025, 1, 31)
        assertEquals(listOf(LocalDate.of(2025, 2, 28)), scheduledDates(anchor, RecurrenceFrequency.MONTHLY, 1, YearMonth.of(2025, 2)))
        assertEquals(listOf(LocalDate.of(2025, 3, 31)), scheduledDates(anchor, RecurrenceFrequency.MONTHLY, 1, YearMonth.of(2025, 3)))
        assertEquals(listOf(LocalDate.of(2024, 2, 29)), scheduledDates(LocalDate.of(2024, 1, 31), RecurrenceFrequency.MONTHLY, 1, YearMonth.of(2024, 2)))
    }

    @Test fun annualLeapDayUsesFebruary28InNonLeapYears() {
        val anchor = LocalDate.of(2024, 2, 29)
        assertEquals(listOf(LocalDate.of(2025, 2, 28)), scheduledDates(anchor, RecurrenceFrequency.YEARLY, 1, YearMonth.of(2025, 2)))
        assertEquals(listOf(LocalDate.of(2028, 2, 29)), scheduledDates(anchor, RecurrenceFrequency.YEARLY, 1, YearMonth.of(2028, 2)))
    }

    @Test fun weeklyAndDailyIntervalsStayAnchored() {
        val anchor = LocalDate.of(2025, 1, 1)
        val daily = scheduledDates(anchor, RecurrenceFrequency.DAILY, 2, YearMonth.of(2025, 1))
        assertEquals(16, daily.size)
        assertEquals(LocalDate.of(2025, 1, 1), daily.first())
        assertEquals(LocalDate.of(2025, 1, 31), daily.last())
        assertEquals(listOf(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 15), LocalDate.of(2025, 1, 29)), scheduledDates(anchor, RecurrenceFrequency.WEEKLY, 2, YearMonth.of(2025, 1)))
    }
}
