package br.com.ares.contas.domain

import br.com.ares.contas.data.local.CategoryEntity
import br.com.ares.contas.data.local.ExpenseEntity
import java.time.YearMonth

fun filterExpenses(
    expenses: List<ExpenseEntity>,
    categories: List<CategoryEntity>,
    month: YearMonth,
    query: String,
    categoryId: String?,
): List<ExpenseEntity> {
    val categoryNames = categories.associate { it.id to it.name }
    val startDay = month.atDay(1).toEpochDay()
    val endDay = month.atEndOfMonth().toEpochDay()
    val normalizedQuery = query.trim()
    return expenses.filter { expense ->
        expense.dueDateEpochDay in startDay..endDay &&
            (categoryId == null || expense.categoryId == categoryId) &&
            (normalizedQuery.isBlank() ||
                expense.description.contains(normalizedQuery, ignoreCase = true) ||
                expense.notes.orEmpty().contains(normalizedQuery, ignoreCase = true) ||
                categoryNames[expense.categoryId].orEmpty().contains(normalizedQuery, ignoreCase = true))
    }
}
