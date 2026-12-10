package br.com.ares.contas

import br.com.ares.contas.domain.Money
import br.com.ares.contas.domain.ExpenseDraft
import br.com.ares.contas.domain.validateExpenseDraft
import br.com.ares.contas.domain.filterExpenses
import br.com.ares.contas.data.local.CategoryEntity
import br.com.ares.contas.data.local.ExpenseEntity
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class MoneyTest {
    @Test fun parsesBrazilianCurrencyPrecisely() {
        assertEquals(123456L, Money.parseCents("R$ 1.234,56"))
        assertEquals(1250L, Money.parseCents("12,5"))
        assertEquals(123456L, Money.parseCents("1.234,56"))
        assertEquals("R$ 1.234,56", Money.formatCents(123456L))
    }

    @Test fun rejectsInvalidOrNonPositiveCurrency() {
        listOf("", "0", "-1,00", "1,234", "abc", "1,23.45").forEach { assertNull(it, Money.parseCents(it)) }
    }

    @Test fun validatesExpenseDescriptionAmountAndActiveCategory() {
        val invalid = validateExpenseDraft(ExpenseDraft(" ", null, 20_000, "archived", ""), emptySet())
        assertNotNull(invalid.descriptionError)
        assertNotNull(invalid.amountError)
        assertNotNull(invalid.categoryError)
        val valid = validateExpenseDraft(ExpenseDraft("Luz", 100, 20_000, "active", ""), setOf("active"))
        assertNull(valid.descriptionError); assertNull(valid.amountError); assertNull(valid.categoryError)
    }

    @Test fun filtersExpensesByMonthTextAndCategory() {
        val categories = listOf(CategoryEntity("food", "Alimentação", "#000000", createdAtEpochMillis = 1))
        val within = ExpenseEntity("1", "Mercado", 3000, YearMonth.of(2026, 10).atDay(10).toEpochDay(), "food", notes = "Compra semanal", createdAtEpochMillis = 1)
        val otherMonth = within.copy(id = "2", dueDateEpochDay = YearMonth.of(2026, 11).atDay(1).toEpochDay())
        val byMonth = filterExpenses(listOf(within, otherMonth), categories, YearMonth.of(2026, 10), "", null)
        assertEquals(listOf("1"), byMonth.map { it.id })
        assertEquals(listOf("1"), filterExpenses(byMonth, categories, YearMonth.of(2026, 10), "semanal", null).map { it.id })
        assertTrue(filterExpenses(byMonth, categories, YearMonth.of(2026, 10), "", "other").isEmpty())
        assertEquals(listOf("1"), filterExpenses(byMonth, categories, YearMonth.of(2026, 10), "alimenta", "food").map { it.id })
    }
}
