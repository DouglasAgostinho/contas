package br.com.ares.contas.data

import androidx.room.withTransaction
import br.com.ares.contas.data.local.*
import br.com.ares.contas.domain.RecurrenceFrequency
import br.com.ares.contas.domain.installmentAmount
import br.com.ares.contas.domain.recurrenceOccurrenceIndex
import br.com.ares.contas.domain.scheduledDates
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class SeriesEditMode { THIS, THIS_AND_FUTURE, ENTIRE_SERIES }

@Singleton
class RecurrenceRepository @Inject constructor(private val db: ContasDatabase, private val dao: ContasDao) {
    suspend fun getRule(id: String) = dao.getRecurrence(id)
    suspend fun create(template: ExpenseEntity, frequency: RecurrenceFrequency, amountMode: RecurrenceAmountMode = RecurrenceAmountMode.REPEAT_AMOUNT, installmentCount: Int? = null, futureOccurrenceCount: Int? = null) = db.withTransaction {
        validateAmountMode(amountMode, installmentCount)
        validateFutureOccurrenceCount(amountMode, futureOccurrenceCount)
        val date = LocalDate.ofEpochDay(template.dueDateEpochDay)
        val rule = RecurrenceEntity(UUID.randomUUID().toString(), frequency.name, 1, date.toEpochDay(), System.currentTimeMillis(), template.description, template.amountCents, template.categoryId, template.notes, amountMode = amountMode.name, installmentCount = installmentCount, futureOccurrenceCount = futureOccurrenceCount)
        if (amountMode == RecurrenceAmountMode.INSTALLMENTS) require(checkNotNull(installmentCount) <= template.amountCents) { "A quantidade de parcelas não pode exceder o valor em centavos." }
        dao.insertRecurrence(rule)
        val occurrenceAmount = amountFor(rule, date, template.amountCents)
        require(occurrenceAmount >= dao.totalPaidCents(template.id)) { "O valor da primeira parcela não pode ficar abaixo do valor já pago." }
        dao.insertExpense(template.copy(amountCents = occurrenceAmount, recurrenceId = rule.id, occurrenceDateEpochDay = date.toEpochDay()))
    }

    suspend fun attachExisting(expense: ExpenseEntity, frequency: RecurrenceFrequency, amountMode: RecurrenceAmountMode, installmentCount: Int?, futureOccurrenceCount: Int?) = db.withTransaction {
        validateAmountMode(amountMode, installmentCount)
        validateFutureOccurrenceCount(amountMode, futureOccurrenceCount)
        val date = LocalDate.ofEpochDay(expense.dueDateEpochDay)
        val rule = RecurrenceEntity(UUID.randomUUID().toString(), frequency.name, 1, date.toEpochDay(), System.currentTimeMillis(), expense.description, expense.amountCents, expense.categoryId, expense.notes, amountMode = amountMode.name, installmentCount = installmentCount, futureOccurrenceCount = futureOccurrenceCount)
        if (amountMode == RecurrenceAmountMode.INSTALLMENTS) require(checkNotNull(installmentCount) <= expense.amountCents) { "A quantidade de parcelas não pode exceder o valor em centavos." }
        val occurrenceAmount = amountFor(rule, date, expense.amountCents)
        require(occurrenceAmount >= dao.totalPaidCents(expense.id)) { "O valor da primeira parcela não pode ficar abaixo do valor já pago." }
        dao.insertRecurrence(rule)
        dao.updateExpense(expense.copy(amountCents = occurrenceAmount, recurrenceId = rule.id, occurrenceDateEpochDay = date.toEpochDay(), occurrenceEdited = false))
    }

    suspend fun ensureMonth(month: YearMonth) = db.withTransaction {
        dao.getRecurrences().forEach { rule -> ensure(rule, month) }
    }

    private suspend fun ensure(rule: RecurrenceEntity, month: YearMonth) {
        if (rule.description.isBlank() || rule.amountCents <= 0 || rule.categoryId.isBlank()) return
        val excluded = dao.getExcludedOccurrences(rule.id).toSet()
        val existing = dao.getOccurrencesFrom(rule.id, month.atDay(1).toEpochDay()).mapNotNull { it.occurrenceDateEpochDay }.toSet()
        val dates = scheduledDates(LocalDate.ofEpochDay(rule.anchorDateEpochDay), RecurrenceFrequency.valueOf(rule.frequency), rule.interval, month)
        dates.filter { rule.endDateEpochDay == null || it.toEpochDay() <= rule.endDateEpochDay }
            .filter { date ->
                val index = recurrenceOccurrenceIndex(LocalDate.ofEpochDay(rule.anchorDateEpochDay), RecurrenceFrequency.valueOf(rule.frequency), rule.interval, date)
                when (rule.amountMode) {
                    RecurrenceAmountMode.INSTALLMENTS.name -> rule.installmentCount?.let { count -> index?.let { it < count } == true } == true
                    else -> rule.futureOccurrenceCount?.let { count -> index?.let { it <= count } == true } ?: true
                }
            }
            .filterNot { it.toEpochDay() in excluded || it.toEpochDay() in existing }
            .forEach { date -> dao.insertExpense(ExpenseEntity(UUID.randomUUID().toString(), rule.description, amountFor(rule, date), date.toEpochDay(), rule.categoryId, rule.id, date.toEpochDay(), rule.notes, System.currentTimeMillis())) }
    }

    suspend fun editOccurrence(expenseId: String, edited: ExpenseEntity, mode: SeriesEditMode, frequency: RecurrenceFrequency, futureOccurrenceCount: Int?) = db.withTransaction {
        val current = checkNotNull(dao.getExpense(expenseId))
        val ruleId = current.recurrenceId ?: run { dao.updateExpense(edited.copy(occurrenceEdited = false)); return@withTransaction }
        val rule = checkNotNull(dao.getRecurrence(ruleId))
        validateFutureOccurrenceCount(RecurrenceAmountMode.valueOf(rule.amountMode), futureOccurrenceCount)
        val rows = when (mode) {
            SeriesEditMode.THIS -> listOf(current)
            SeriesEditMode.THIS_AND_FUTURE -> dao.getOccurrencesFrom(ruleId, current.occurrenceDateEpochDay ?: current.dueDateEpochDay)
            SeriesEditMode.ENTIRE_SERIES -> dao.getOccurrencesFrom(ruleId, rule.anchorDateEpochDay)
        }
        if (mode != SeriesEditMode.THIS) {
            val updatedRule = rule.copy(frequency = frequency.name, interval = 1, futureOccurrenceCount = futureOccurrenceCount, description = edited.description, amountCents = edited.amountCents, categoryId = edited.categoryId, notes = edited.notes,
                anchorDateEpochDay = if (mode == SeriesEditMode.THIS_AND_FUTURE) (current.occurrenceDateEpochDay ?: current.dueDateEpochDay) else rule.anchorDateEpochDay)
            dao.updateRecurrence(updatedRule)
        }
        rows.forEach { row ->
            if (row.id != current.id && row.occurrenceEdited) return@forEach
            val isSelected = row.id == current.id
            val candidateBase = if (isSelected) edited else row.copy(description = edited.description, categoryId = edited.categoryId, notes = edited.notes)
            val amount = if (mode == SeriesEditMode.THIS) edited.amountCents else {
                val updatedRule = checkNotNull(dao.getRecurrence(ruleId))
                amountFor(updatedRule, LocalDate.ofEpochDay(row.occurrenceDateEpochDay ?: row.dueDateEpochDay), edited.amountCents)
            }
            val candidate = candidateBase.copy(amountCents = amount)
            val paid = dao.totalPaidCents(row.id)
            require(candidate.amountCents >= paid) { "O valor não pode ficar abaixo do total já pago." }
            dao.updateExpense(candidate.copy(id = row.id, recurrenceId = ruleId, occurrenceDateEpochDay = row.occurrenceDateEpochDay, occurrenceEdited = mode == SeriesEditMode.THIS || row.occurrenceEdited))
        }
    }

    private fun validateAmountMode(mode: RecurrenceAmountMode, installmentCount: Int?) {
        if (mode == RecurrenceAmountMode.INSTALLMENTS) require(installmentCount != null && installmentCount > 0) { "Informe a quantidade de parcelas." }
    }

    private fun validateFutureOccurrenceCount(mode: RecurrenceAmountMode, count: Int?) {
        if (mode == RecurrenceAmountMode.REPEAT_AMOUNT) require(count == null || count > 0) { "A quantidade de ocorrências futuras deve ser maior que zero." }
    }

    private fun amountFor(rule: RecurrenceEntity, date: LocalDate, fallback: Long = rule.amountCents): Long {
        if (rule.amountMode != RecurrenceAmountMode.INSTALLMENTS.name) return fallback
        val count = checkNotNull(rule.installmentCount)
        val index = checkNotNull(recurrenceOccurrenceIndex(LocalDate.ofEpochDay(rule.anchorDateEpochDay), RecurrenceFrequency.valueOf(rule.frequency), rule.interval, date))
        return installmentAmount(rule.amountCents, count, index)
    }

    suspend fun deleteOccurrence(id: String): Boolean = db.withTransaction {
        val expense = dao.getExpense(id) ?: return@withTransaction false
        require(dao.totalPaidCents(id) == 0L) { "Esta conta tem pagamentos no histórico e não pode ser excluída." }
        if (expense.recurrenceId != null && expense.occurrenceDateEpochDay != null) dao.insertRecurrenceException(RecurrenceExceptionEntity(expense.recurrenceId, expense.occurrenceDateEpochDay, "DELETED", System.currentTimeMillis()))
        dao.deleteExpense(id) > 0
    }
}
