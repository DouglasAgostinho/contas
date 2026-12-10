package br.com.ares.contas.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** Parses Brazilian currency input without converting money through Float or Double. */
object Money {
    private val brazilianWithComma = Regex("\\d+(?:\\.\\d{3})*(?:,\\d{1,2})?")
    private val dotGroupedInteger = Regex("\\d{1,3}(?:\\.\\d{3})+")
    private val dotDecimal = Regex("\\d+\\.\\d{1,2}")
    private val integer = Regex("\\d+")

    fun parseCents(input: String): Long? {
        val value = input.trim()
            .replace("R$", "", ignoreCase = true)
            .replace(" ", "")
        if (value.isEmpty()) return null

        val normalized = when {
            brazilianWithComma.matches(value) && ',' in value ->
                value.replace(".", "").replace(',', '.')
            dotGroupedInteger.matches(value) -> value.replace(".", "")
            dotDecimal.matches(value) -> value
            integer.matches(value) -> value
            else -> return null
        }
        return runCatching {
            BigDecimal(normalized)
                .setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact()
                .takeIf { it > 0 }
        }.getOrNull()
    }

    fun formatCents(cents: Long, locale: Locale = Locale("pt", "BR")): String =
        NumberFormat.getCurrencyInstance(locale).format(BigDecimal.valueOf(cents, 2))

    fun formatInput(cents: Long): String {
        val whole = cents / 100
        val fraction = (cents % 100).toString().padStart(2, '0')
        return "$whole,$fraction"
    }
}

data class ExpenseDraft(
    val description: String,
    val amountCents: Long?,
    val dueDateEpochDay: Long,
    val categoryId: String,
    val notes: String,
)

data class ExpenseValidation(
    val descriptionError: String? = null,
    val amountError: String? = null,
    val categoryError: String? = null,
)

fun validateExpenseDraft(draft: ExpenseDraft, activeCategoryIds: Set<String>): ExpenseValidation =
    ExpenseValidation(
        descriptionError = when {
            draft.description.isBlank() -> "Informe a descrição."
            draft.description.trim().length > 120 -> "Use até 120 caracteres."
            else -> null
        },
        amountError = if (draft.amountCents == null || draft.amountCents <= 0) "Informe um valor maior que zero." else null,
        categoryError = if (draft.categoryId !in activeCategoryIds) "Selecione uma categoria ativa." else null,
    )

data class CategoryValidation(val nameError: String? = null)

fun validateCategoryName(name: String, existingNames: Collection<String>, currentIdMatchesName: Boolean = false): CategoryValidation {
    val trimmed = name.trim()
    return CategoryValidation(
        nameError = when {
            trimmed.isEmpty() -> "Informe o nome da categoria."
            trimmed.length > 40 -> "Use até 40 caracteres."
            !currentIdMatchesName && existingNames.any { it.equals(trimmed, ignoreCase = true) } -> "Já existe uma categoria com esse nome."
            else -> null
        },
    )
}
