package br.com.ares.contas

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.ares.contas.data.BackupRepository
import br.com.ares.contas.data.AppPreferencesStore
import br.com.ares.contas.data.InitialScreen
import br.com.ares.contas.data.InitialScreenSettingsStore
import br.com.ares.contas.data.local.*
import br.com.ares.contas.notifications.ReminderSettings
import br.com.ares.contas.notifications.ReminderSettingsStore
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupRepositoryTest {
    private lateinit var db: ContasDatabase
    private lateinit var reminders: TestReminderSettings
    private lateinit var initialScreenSettings: TestInitialScreenSettings
    private lateinit var backups: BackupRepository

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ContasDatabase::class.java).allowMainThreadQueries().build()
        reminders = TestReminderSettings()
        initialScreenSettings = TestInitialScreenSettings()
        backups = BackupRepository(db, db.contasDao(), reminders, initialScreenSettings)
    }

    @After fun tearDown() = db.close()

    @Test fun jsonBackupRoundTripsCategoriesSeriesExceptionsExpensesPaymentsAndSettings() = runBlocking {
        val dao = db.contasDao()
        val due = LocalDate.of(2030, 1, 31).toEpochDay()
        dao.insertCategory(CategoryEntity("home", "Moradia", "#123456", archived = true, createdAtEpochMillis = 11))
        val installmentRule = RecurrenceEntity("series", "MONTHLY", 1, due, 12, "Internet", 15_000, "home", "Plano mensal", null, amountMode = "INSTALLMENTS", installmentCount = 3)
        val limitedRule = RecurrenceEntity("limited-series", "MONTHLY", 1, due, 12, "Seguro", 8_500, "home", amountMode = "REPEAT_AMOUNT", futureOccurrenceCount = 6)
        dao.insertRecurrence(installmentRule)
        dao.insertRecurrence(limitedRule)
        dao.insertExpense(ExpenseEntity("expense", "Internet", 5_000, due, "home", "series", due, "Fibra", 13, occurrenceEdited = true))
        dao.insertRecurrenceException(RecurrenceExceptionEntity("series", due + 31, "DELETED", 14))
        dao.insertPayment(PaymentEntity("payment", "expense", 1_250, due - 1, 15))
        reminders.value = ReminderSettings(true, true, false, true, 7, 45)
        initialScreenSettings.value = InitialScreen.REPORTS

        val json = backups.exportJson()
        dao.insertCategory(CategoryEntity("extra", "Temporária", "#654321", createdAtEpochMillis = 16))
        dao.clearPayments(); dao.clearRecurrenceExceptions(); dao.clearExpenses(); dao.clearRecurrences(); dao.clearCategories()
        reminders.value = ReminderSettings()
        initialScreenSettings.value = InitialScreen.BILLS

        backups.restoreJson(json)

        assertEquals(listOf(CategoryEntity("home", "Moradia", "#123456", true, 11)), dao.getAllCategories())
        assertEquals(setOf(installmentRule, limitedRule), dao.getAllRecurrences().toSet())
        assertEquals(listOf(ExpenseEntity("expense", "Internet", 5_000, due, "home", "series", due, "Fibra", 13, true)), dao.getAllExpenses())
        assertEquals(listOf(RecurrenceExceptionEntity("series", due + 31, "DELETED", 14)), dao.getAllRecurrenceExceptions())
        assertEquals(listOf(PaymentEntity("payment", "expense", 1_250, due - 1, 15)), dao.getAllPayments())
        assertEquals(ReminderSettings(true, true, false, true, 7, 45), reminders.value)
        assertEquals(InitialScreen.REPORTS, initialScreenSettings.value)
        assertTrue(json.contains("\"initialScreen\": \"reports\""))
        assertTrue(json.contains("\"formatVersion\": 1"))
    }

    @Test fun backupWithoutAppSettingsRestoresBillsAsDefault() = runBlocking {
        val oldBackup = JSONObject(backups.exportJson())
        oldBackup.remove("appSettings")
        val json = oldBackup.toString()
        initialScreenSettings.value = InitialScreen.CALENDAR

        backups.restoreJson(json)

        assertEquals(InitialScreen.BILLS, initialScreenSettings.value)
    }

    @Test fun selectedInitialScreenPersistsAcrossStoreInstancesAndDefaultsToBills() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("app_preferences", Context.MODE_PRIVATE).edit().clear().commit()
        val firstStore = AppPreferencesStore(context)
        assertEquals(InitialScreen.BILLS, firstStore.initialScreen())

        firstStore.saveInitialScreen(InitialScreen.CALENDAR)

        assertEquals(InitialScreen.CALENDAR, AppPreferencesStore(context).initialScreen())
        context.getSharedPreferences("app_preferences", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun invalidBackupDoesNotChangeExistingDatabase() = runBlocking {
        val dao = db.contasDao()
        dao.insertCategory(CategoryEntity("current", "Dados atuais", "#123456", createdAtEpochMillis = 1))
        dao.insertExpense(ExpenseEntity("current-expense", "Conta local", 8_000, 20_000, "current", createdAtEpochMillis = 2))
        val beforeCategories = dao.getAllCategories()
        val beforeExpenses = dao.getAllExpenses()
        val invalid = JSONObject(backups.exportJson()).put("formatVersion", 999).toString()

        assertTrue(runCatching { backups.restoreJson(invalid) }.isFailure)
        assertEquals(beforeCategories, dao.getAllCategories())
        assertEquals(beforeExpenses, dao.getAllExpenses())
    }

    @Test fun databaseFailureDuringRestoreRollsBackAllClearsAndInserts() = runBlocking {
        val dao = db.contasDao()
        dao.insertCategory(CategoryEntity("current", "Dados atuais", "#123456", createdAtEpochMillis = 1))
        dao.insertExpense(ExpenseEntity("current-expense", "Conta local", 8_000, 20_000, "current", createdAtEpochMillis = 2))
        val backupDao = db.contasDao()
        backupDao.insertCategory(CategoryEntity("backup", "Do backup", "#654321", createdAtEpochMillis = 3))
        backupDao.insertExpense(ExpenseEntity("backup-expense", "Conta do backup", 2_000, 21_000, "backup", createdAtEpochMillis = 4))
        backupDao.insertPayment(PaymentEntity("backup-payment", "backup-expense", 500, 21_001, 5))
        val json = backups.exportJson()
        dao.clearPayments(); dao.clearExpenses(); dao.clearRecurrences(); dao.clearCategories()
        dao.insertCategory(CategoryEntity("current", "Dados atuais", "#123456", createdAtEpochMillis = 1))
        dao.insertExpense(ExpenseEntity("current-expense", "Conta local", 8_000, 20_000, "current", createdAtEpochMillis = 2))
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_backup_payment BEFORE INSERT ON payments BEGIN SELECT RAISE(ABORT, 'forced restore failure'); END")

        assertTrue(runCatching { backups.restoreJson(json) }.isFailure)
        assertEquals(listOf(CategoryEntity("current", "Dados atuais", "#123456", false, 1)), dao.getAllCategories())
        assertEquals(listOf(ExpenseEntity("current-expense", "Conta local", 8_000, 20_000, "current", createdAtEpochMillis = 2)), dao.getAllExpenses())
        assertTrue(dao.getAllPayments().isEmpty())
    }

    @Test fun csvSeparatesDueDateFromEffectivePaymentDateAndEscapesFormulas() = runBlocking {
        val dao = db.contasDao()
        val due = LocalDate.of(2025, 1, 31).toEpochDay()
        val paid = LocalDate.of(2025, 2, 2).toEpochDay()
        dao.insertCategory(CategoryEntity("other", "Outros", "#123456", createdAtEpochMillis = 1))
        dao.insertExpense(ExpenseEntity("e", "=FORMULA()", 1_000, due, "other", createdAtEpochMillis = 2))
        dao.insertPayment(PaymentEntity("p", "e", 400, paid, 3))

        val csv = backups.exportCsv()
        assertTrue(csv.startsWith("\uFEFFDescrição;Categoria;Vencimento"))
        assertTrue(csv.contains("'=FORMULA()"))
        assertTrue(csv.contains("31/01/2025"))
        assertTrue(csv.contains("02/02/2025"))
        assertTrue(csv.contains("4,00"))
        assertFalse(csv.contains("R$ 0,00;R$ 4,00"))
    }

    private class TestReminderSettings : ReminderSettingsStore {
        var value = ReminderSettings()
        override fun settings() = value
        override fun save(settings: ReminderSettings) { value = settings }
        override fun reconcile(expenses: List<ExpenseEntity>, payments: List<PaymentEntity>) = Unit
    }

    private class TestInitialScreenSettings : InitialScreenSettingsStore {
        var value = InitialScreen.BILLS
        override fun initialScreen() = value
        override fun saveInitialScreen(screen: InitialScreen) { value = screen }
    }
}
