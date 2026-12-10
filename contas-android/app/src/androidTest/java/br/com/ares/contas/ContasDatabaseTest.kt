package br.com.ares.contas

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.ares.contas.data.local.CategoryEntity
import br.com.ares.contas.data.local.ContasDatabase
import br.com.ares.contas.data.local.ExpenseEntity
import br.com.ares.contas.data.local.PaymentEntity
import br.com.ares.contas.data.local.RecurrenceEntity
import br.com.ares.contas.data.RoomCategoryRepository
import br.com.ares.contas.data.RoomExpenseRepository
import br.com.ares.contas.data.RoomPaymentRepository
import br.com.ares.contas.data.RecurrenceRepository
import br.com.ares.contas.data.local.RecurrenceAmountMode
import br.com.ares.contas.domain.RecurrenceFrequency
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.YearMonth
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContasDatabaseTest {
    private lateinit var database: ContasDatabase

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, ContasDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDatabase() = database.close()

    @Test
    fun recurringInstallmentsDivideTotalAndStopAtSelectedCount() = runBlocking {
        val dao = database.contasDao()
        dao.insertCategory(CategoryEntity("home", "Moradia", "#2861B8", createdAtEpochMillis = 1L))
        val anchor = java.time.LocalDate.of(2025, 1, 31)
        val expense = ExpenseEntity("installment-plan", "Notebook", 10_000, anchor.toEpochDay(), "home", createdAtEpochMillis = 2L)
        val recurrence = RecurrenceRepository(database, dao)
        recurrence.create(expense, RecurrenceFrequency.MONTHLY, RecurrenceAmountMode.INSTALLMENTS, 3)

        recurrence.ensureMonth(YearMonth.of(2025, 2))
        recurrence.ensureMonth(YearMonth.of(2025, 3))
        recurrence.ensureMonth(YearMonth.of(2025, 4))

        val occurrences = dao.observeExpenses().first().filter { it.recurrenceId != null }.sortedBy { it.dueDateEpochDay }
        assertEquals(listOf(3_334L, 3_333L, 3_333L), occurrences.map { it.amountCents })
        assertEquals(10_000L, occurrences.sumOf { it.amountCents })
    }

    @Test
    fun repeatingFullAmountContinuesWhenInstallmentCountIsOne() = runBlocking {
        val dao = database.contasDao()
        dao.insertCategory(CategoryEntity("home", "Moradia", "#2861B8", createdAtEpochMillis = 1L))
        val anchor = java.time.LocalDate.of(2026, 10, 12)
        val expense = ExpenseEntity("monthly-bill", "Internet", 12_300, anchor.toEpochDay(), "home", createdAtEpochMillis = 2L)
        val recurrence = RecurrenceRepository(database, dao)
        recurrence.create(expense, RecurrenceFrequency.MONTHLY, RecurrenceAmountMode.REPEAT_AMOUNT, installmentCount = 1)

        recurrence.ensureMonth(YearMonth.of(2026, 11))
        recurrence.ensureMonth(YearMonth.of(2026, 12))

        val occurrences = dao.observeExpenses().first().filter { it.recurrenceId != null }.sortedBy { it.dueDateEpochDay }
        assertEquals(listOf(anchor, java.time.LocalDate.of(2026, 11, 12), java.time.LocalDate.of(2026, 12, 12)), occurrences.map { java.time.LocalDate.ofEpochDay(it.dueDateEpochDay) })
        assertEquals(listOf(12_300L, 12_300L, 12_300L), occurrences.map { it.amountCents })
    }

    @Test
    fun repeatingFullAmountStopsAfterRequestedFutureOccurrences() = runBlocking {
        val dao = database.contasDao()
        dao.insertCategory(CategoryEntity("home", "Moradia", "#2861B8", createdAtEpochMillis = 1L))
        val anchor = java.time.LocalDate.of(2026, 10, 12)
        val expense = ExpenseEntity("limited-monthly-bill", "Seguro", 8_500, anchor.toEpochDay(), "home", createdAtEpochMillis = 2L)
        val recurrence = RecurrenceRepository(database, dao)
        recurrence.create(expense, RecurrenceFrequency.MONTHLY, RecurrenceAmountMode.REPEAT_AMOUNT, futureOccurrenceCount = 2)

        listOf(11, 12, 1).forEach { month -> recurrence.ensureMonth(YearMonth.of(if (month == 1) 2027 else 2026, month)) }

        val occurrences = dao.observeExpenses().first().filter { it.recurrenceId != null }.sortedBy { it.dueDateEpochDay }
        assertEquals(listOf(anchor, java.time.LocalDate.of(2026, 11, 12), java.time.LocalDate.of(2026, 12, 12)), occurrences.map { java.time.LocalDate.ofEpochDay(it.dueDateEpochDay) })
        assertEquals(listOf(8_500L, 8_500L, 8_500L), occurrences.map { it.amountCents })
    }

    @Test
    fun savesExpenseAndItsPaymentLocally() = runBlocking {
        val dao = database.contasDao()
        dao.insertCategory(CategoryEntity("home", "Moradia", "#2861B8", createdAtEpochMillis = 1L))
        dao.insertExpense(
            ExpenseEntity(
                id = "expense-1",
                description = "Aluguel",
                amountCents = 125000,
                dueDateEpochDay = 20_000,
                categoryId = "home",
                createdAtEpochMillis = 2L,
            ),
        )
        dao.insertPayment(PaymentEntity("payment-1", "expense-1", 25000, 20_001, 3L))

        assertEquals("Aluguel", dao.getExpense("expense-1")?.description)
        assertEquals(1, dao.observePayments("expense-1").first().size)
        assertEquals(1, dao.observeExpenses().first().size)
    }

    @Test
    fun expenseCanReferenceStableRecurrenceIdentity() = runBlocking {
        val dao = database.contasDao()
        dao.insertCategory(CategoryEntity("other", "Outros", "#2861B8", createdAtEpochMillis = 1L))
        dao.insertRecurrence(RecurrenceEntity("series-1", "MONTHLY", 1, 20_000, 1L))
        dao.insertExpense(
            ExpenseEntity(
                id = "occurrence-1",
                description = "Internet",
                amountCents = 9990,
                dueDateEpochDay = 20_000,
                categoryId = "other",
                recurrenceId = "series-1",
                occurrenceDateEpochDay = 20_000,
                createdAtEpochMillis = 2L,
            ),
        )

        assertNotNull(dao.getExpense("occurrence-1"))
    }

    @Test
    fun oneTimeExpenseCrudAndCategoryLifecycle() = runBlocking {
        val dao = database.contasDao()
        val categories = RoomCategoryRepository(dao)
        val expenses = RoomExpenseRepository(database, dao)
        categories.ensureDefaults()
        assertEquals(10, categories.observeCategories().first().size)
        categories.saveCategory(null, "Pets")
        val pets = categories.observeCategories().first().first { it.name == "Pets" }
        expenses.saveExpense(ExpenseEntity("e1", "Veterinário", 8500, 20_000, pets.id, notes = "Consulta", createdAtEpochMillis = 1L))
        expenses.saveExpense(checkNotNull(expenses.getExpense("e1")).copy(amountCents = 9000))
        assertEquals(9000L, expenses.getExpense("e1")?.amountCents)
        categories.setArchived(pets.id, true)
        assertEquals(pets.id, expenses.getExpense("e1")?.categoryId)
        categories.setArchived(pets.id, false)
        assertTrue(expenses.deleteExpense("e1"))
        assertEquals(null, expenses.getExpense("e1"))
    }

    @Test
    fun paymentHistorySupportsPartialFullEditDeleteAndBlocksConcurrentOverpayment() = runBlocking {
        val dao = database.contasDao()
        dao.insertCategory(CategoryEntity("home", "Moradia", "#2861B8", createdAtEpochMillis = 1L))
        dao.insertExpense(ExpenseEntity("rent", "Aluguel", 10_000, 20_000, "home", createdAtEpochMillis = 2L))
        val payments = RoomPaymentRepository(database, dao)
        val partial = payments.savePayment("rent", null, "partial-request", 3_000L, 20_001)
        val retriedPartial = payments.savePayment("rent", null, "partial-request", 3_000L, 20_001)
        assertEquals(partial.id, retriedPartial.id)
        val balance = payments.savePayment("rent", null, "balance-request", 4_000L, 20_002)
        assertEquals(2, payments.observePayments("rent").first().size)

        val expenseRepository = RoomExpenseRepository(database, dao)
        assertTrue(runCatching { expenseRepository.saveExpense(checkNotNull(dao.getExpense("rent")).copy(amountCents = 6_999)) }.isFailure)
        assertEquals(10_000L, dao.getExpense("rent")?.amountCents)

        payments.savePayment("rent", balance.id, null, 5_000L, 20_003)
        assertEquals(8_000L, payments.observePayments("rent").first().sumOf { it.amountCents })
        payments.deletePayment(partial.id)
        assertEquals(5_000L, payments.observePayments("rent").first().sumOf { it.amountCents })

        val outcomes = coroutineScope {
            listOf(
                async { runCatching { payments.savePayment("rent", null, "race-request-1", 3_000L, 20_004) }.isSuccess },
                async { runCatching { payments.savePayment("rent", null, "race-request-2", 3_000L, 20_005) }.isSuccess },
            ).map { it.await() }
        }
        assertEquals(1, outcomes.count { it })
        assertEquals(8_000L, payments.observePayments("rent").first().sumOf { it.amountCents })
        assertTrue(runCatching { payments.savePayment("rent", null, "overpay-request", 2_001L, 20_006) }.isFailure)
        assertTrue(runCatching { expenseRepository.deleteExpense("rent") }.isFailure)
        assertNotNull(dao.getExpense("rent"))
    }
}
