package br.com.ares.contas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.ares.contas.data.CategoryRepository
import br.com.ares.contas.data.BackupRepository
import br.com.ares.contas.data.InitialScreen
import br.com.ares.contas.data.InitialScreenSettingsStore
import br.com.ares.contas.data.ExpenseRepository
import br.com.ares.contas.data.PaymentRepository
import br.com.ares.contas.data.RecurrenceRepository
import br.com.ares.contas.data.SeriesEditMode
import br.com.ares.contas.notifications.LocalReminderManager
import br.com.ares.contas.notifications.ReminderSettings
import br.com.ares.contas.data.local.CategoryEntity
import br.com.ares.contas.data.local.ExpenseEntity
import br.com.ares.contas.data.local.PaymentEntity
import br.com.ares.contas.domain.ExpensePaymentSummary
import br.com.ares.contas.domain.paymentSummary
import br.com.ares.contas.domain.ExpenseDraft
import br.com.ares.contas.data.local.RecurrenceAmountMode
import br.com.ares.contas.domain.ExpenseValidation
import br.com.ares.contas.domain.validateExpenseDraft
import br.com.ares.contas.domain.filterExpenses
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import java.time.YearMonth
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val expenseCount: Int = 0,
    val monthlyExpenses: List<ExpenseEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val allCategories: List<CategoryEntity> = emptyList(),
    val selectedMonth: YearMonth = YearMonth.now(),
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val paymentSummaries: Map<String, ExpensePaymentSummary> = emptyMap(),
    val allExpenses: List<ExpenseEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val expenseRepository: ExpenseRepository,
    private val categoryRepository: CategoryRepository,
    private val paymentRepository: PaymentRepository,
    private val recurrenceRepository: RecurrenceRepository,
    private val reminderManager: LocalReminderManager,
    private val backupRepository: BackupRepository,
    private val initialScreenSettingsStore: InitialScreenSettingsStore,
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val searchQuery = MutableStateFlow("")
    private val selectedCategoryId = MutableStateFlow<String?>(null)

    private val expensesCategoriesAndPayments = combine(
        expenseRepository.observeExpenses(),
        categoryRepository.observeCategories(),
        paymentRepository.observeAllPayments(),
    ) { expenses, categories, payments -> Triple(expenses, categories, payments) }

    val uiState = combine(
        expensesCategoriesAndPayments,
        selectedMonth,
        searchQuery,
        selectedCategoryId,
    ) { (expenses, categories, payments), month, query, categoryId ->
        val activeCategories = categories.filterNot { it.archived }
        val filteredExpenses = filterExpenses(expenses, categories, month, query, categoryId)
        val paymentsByExpense = payments.groupBy { it.expenseId }
        MainUiState(
            expenseCount = expenses.size,
            monthlyExpenses = filteredExpenses,
            categories = activeCategories,
            allCategories = categories,
            selectedMonth = month,
            searchQuery = query,
            selectedCategoryId = categoryId,
            paymentSummaries = expenses.associate { expense ->
                expense.id to paymentSummary(expense, paymentsByExpense[expense.id].orEmpty())
            },
            allExpenses = expenses,
            payments = payments,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState())

    init {
        viewModelScope.launch { categoryRepository.ensureDefaults() }
        viewModelScope.launch { recurrenceRepository.ensureMonth(selectedMonth.value) }
        viewModelScope.launch {
            combine(expenseRepository.observeExpenses(), paymentRepository.observeAllPayments()) { expenses, payments -> expenses to payments }
                .collect { (expenses, payments) -> reminderManager.reconcile(expenses, payments) }
        }
    }

    fun selectMonth(month: YearMonth) {
        selectedMonth.value = month
        viewModelScope.launch { recurrenceRepository.ensureMonth(month) }
    }
    fun search(query: String) { searchQuery.value = query }
    fun filterCategory(id: String?) { selectedCategoryId.value = id }
    fun reminderSettings(): ReminderSettings = reminderManager.settings()
    fun initialScreen(): InitialScreen = initialScreenSettingsStore.initialScreen()
    fun saveInitialScreen(screen: InitialScreen) = initialScreenSettingsStore.saveInitialScreen(screen)
    fun saveReminderSettings(settings: ReminderSettings) {
        reminderManager.save(settings)
        viewModelScope.launch { reminderManager.reconcile(expenseRepository.observeExpenses().first(), paymentRepository.observeAllPayments().first()) }
    }
    suspend fun createBackupJson() = backupRepository.exportJson()
    suspend fun restoreBackupJson(json: String) = backupRepository.restoreJson(json)
    suspend fun createReportCsv() = backupRepository.exportCsv()

    suspend fun loadExpense(id: String): ExpenseEntity? = expenseRepository.getExpense(id)
    suspend fun loadRecurrence(expenseId: String) = expenseRepository.getExpense(expenseId)?.recurrenceId?.let { recurrenceRepository.getRule(it) }

    suspend fun saveExpense(id: String?, draft: ExpenseDraft): ExpenseValidation {
        val activeCategories = categoryRepository.observeCategories().first().filterNot { it.archived }
        val validation = validateExpenseDraft(draft, activeCategories.mapTo(mutableSetOf()) { it.id })
        if (validation.descriptionError != null || validation.amountError != null || validation.categoryError != null) {
            return validation
        }
        val existing = id?.let { checkNotNull(expenseRepository.getExpense(it)) { "Conta não encontrada." } }
        expenseRepository.saveExpense(
            ExpenseEntity(
                id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                description = draft.description.trim(),
                amountCents = checkNotNull(draft.amountCents),
                dueDateEpochDay = draft.dueDateEpochDay,
                categoryId = draft.categoryId,
                notes = draft.notes.trim().ifEmpty { null },
                createdAtEpochMillis = existing?.createdAtEpochMillis ?: System.currentTimeMillis(),
                recurrenceId = existing?.recurrenceId,
                occurrenceDateEpochDay = existing?.occurrenceDateEpochDay,
                occurrenceEdited = existing?.occurrenceEdited ?: false,
            ),
        )
        return validation
    }

    suspend fun deleteExpense(id: String): Boolean = expenseRepository.deleteExpense(id)

    suspend fun saveRecurringExpense(id: String?, draft: ExpenseDraft, frequency: br.com.ares.contas.domain.RecurrenceFrequency, mode: SeriesEditMode, amountMode: RecurrenceAmountMode, installmentCount: Int?, futureOccurrenceCount: Int?): ExpenseValidation {
        val activeCategories = categoryRepository.observeCategories().first().filterNot { it.archived }
        val validation = validateExpenseDraft(draft, activeCategories.mapTo(mutableSetOf()) { it.id })
        if (validation.descriptionError != null || validation.amountError != null || validation.categoryError != null) return validation
        if (id == null) {
            val created = ExpenseEntity(java.util.UUID.randomUUID().toString(), draft.description.trim(), checkNotNull(draft.amountCents), draft.dueDateEpochDay, draft.categoryId, notes = draft.notes.trim().ifEmpty { null }, createdAtEpochMillis = System.currentTimeMillis())
            recurrenceRepository.create(created, frequency, amountMode, installmentCount, futureOccurrenceCount)
        } else {
            val existing = checkNotNull(expenseRepository.getExpense(id)) { "Conta não encontrada." }
            val edited = existing.copy(description = draft.description.trim(), amountCents = checkNotNull(draft.amountCents), dueDateEpochDay = draft.dueDateEpochDay, categoryId = draft.categoryId, notes = draft.notes.trim().ifEmpty { null })
            if (existing.recurrenceId == null) recurrenceRepository.attachExisting(edited, frequency, amountMode, installmentCount, futureOccurrenceCount)
            else recurrenceRepository.editOccurrence(id, edited, mode, frequency, futureOccurrenceCount)
        }
        return validation
    }

    fun launchSaveRecurringExpense(id: String?, draft: ExpenseDraft, frequency: br.com.ares.contas.domain.RecurrenceFrequency, mode: SeriesEditMode, amountMode: RecurrenceAmountMode, installmentCount: Int?, futureOccurrenceCount: Int?, result: (ExpenseValidation) -> Unit) {
        viewModelScope.launch {
            try { result(saveRecurringExpense(id, draft, frequency, mode, amountMode, installmentCount, futureOccurrenceCount)) }
            catch (exception: IllegalArgumentException) { result(ExpenseValidation(amountError = exception.message ?: "Regra inválida.")) }
            catch (exception: Exception) { result(ExpenseValidation(amountError = exception.message ?: "Não foi possível salvar a recorrência.")) }
        }
    }

    fun observePayments(expenseId: String) = paymentRepository.observePayments(expenseId)

    fun launchSavePayment(
        expenseId: String,
        paymentId: String?,
        requestId: String?,
        amountCents: Long?,
        paidAtEpochDay: Long?,
        result: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            try { paymentRepository.savePayment(expenseId, paymentId, requestId, amountCents, paidAtEpochDay); result(null) }
            catch (exception: IllegalArgumentException) { result(exception.message ?: "Pagamento inválido.") }
            catch (exception: Exception) { result(exception.message ?: "Não foi possível salvar o pagamento.") }
        }
    }

    fun launchDeletePayment(payment: PaymentEntity, result: (Boolean) -> Unit) {
        viewModelScope.launch { result(paymentRepository.deletePayment(payment.id)) }
    }

    fun launchCancelExpensePayments(expenseId: String, result: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                if (paymentRepository.cancelExpensePayments(expenseId)) result(null)
                else result("Não há pagamentos registrados para cancelar.")
            } catch (exception: Exception) {
                result(exception.message ?: "Não foi possível cancelar o pagamento.")
            }
        }
    }

    suspend fun saveCategory(id: String?, name: String) = categoryRepository.saveCategory(id, name)

    suspend fun setCategoryArchived(id: String, archived: Boolean) {
        categoryRepository.setArchived(id, archived)
        if (archived && selectedCategoryId.value == id) selectedCategoryId.value = null
    }

    fun launchSaveExpense(id: String?, draft: ExpenseDraft, result: (ExpenseValidation) -> Unit) {
        viewModelScope.launch {
            try { result(saveExpense(id, draft)) }
            catch (exception: IllegalArgumentException) { result(ExpenseValidation(amountError = exception.message ?: "Valor inválido.")) }
            catch (exception: Exception) { result(ExpenseValidation(amountError = exception.message ?: "Não foi possível salvar a conta.")) }
        }
    }

    fun launchDeleteExpense(id: String, result: (String?) -> Unit) {
        viewModelScope.launch {
            try { result(if (recurrenceRepository.deleteOccurrence(id)) null else "Conta não encontrada.") }
            catch (exception: IllegalArgumentException) { result(exception.message ?: "Não foi possível excluir a conta.") }
        }
    }

    fun launchArchiveCategory(id: String, archived: Boolean) { viewModelScope.launch { setCategoryArchived(id, archived) } }

    fun launchSaveCategory(id: String?, name: String, result: (String?) -> Unit) {
        viewModelScope.launch {
            try { saveCategory(id, name); result(null) }
            catch (exception: IllegalArgumentException) { result(exception.message ?: "Nome inválido.") }
            catch (exception: Exception) { result(exception.message ?: "Não foi possível salvar a categoria.") }
        }
    }
}
