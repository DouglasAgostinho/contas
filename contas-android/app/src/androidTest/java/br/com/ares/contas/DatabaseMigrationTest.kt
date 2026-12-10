package br.com.ares.contas

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.ares.contas.data.local.ContasDatabase
import br.com.ares.contas.data.local.MIGRATION_1_2
import br.com.ares.contas.data.local.MIGRATION_2_3
import br.com.ares.contas.data.local.MIGRATION_3_4
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @Test fun v1FinancialDataSurvivesMigrationToV4() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-${UUID.randomUUID()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE categories (id TEXT NOT NULL, name TEXT NOT NULL, colorHex TEXT NOT NULL, archived INTEGER NOT NULL, createdAtEpochMillis INTEGER NOT NULL, PRIMARY KEY(id))")
                    db.execSQL("CREATE UNIQUE INDEX index_categories_name ON categories(name)")
                    db.execSQL("CREATE TABLE recurrence_rules (id TEXT NOT NULL, frequency TEXT NOT NULL, `interval` INTEGER NOT NULL, anchorDateEpochDay INTEGER NOT NULL, createdAtEpochMillis INTEGER NOT NULL, PRIMARY KEY(id))")
                    db.execSQL("CREATE TABLE expenses (id TEXT NOT NULL, description TEXT NOT NULL, amountCents INTEGER NOT NULL, dueDateEpochDay INTEGER NOT NULL, categoryId TEXT NOT NULL, recurrenceId TEXT, occurrenceDateEpochDay INTEGER, notes TEXT, createdAtEpochMillis INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(recurrenceId) REFERENCES recurrence_rules(id) ON UPDATE NO ACTION ON DELETE SET NULL)")
                    db.execSQL("CREATE INDEX index_expenses_categoryId ON expenses(categoryId)")
                    db.execSQL("CREATE INDEX index_expenses_recurrenceId ON expenses(recurrenceId)")
                    db.execSQL("CREATE INDEX index_expenses_dueDateEpochDay ON expenses(dueDateEpochDay)")
                    db.execSQL("CREATE UNIQUE INDEX index_expenses_recurrenceId_occurrenceDateEpochDay ON expenses(recurrenceId, occurrenceDateEpochDay)")
                    db.execSQL("CREATE TABLE recurrence_exceptions (recurrenceId TEXT NOT NULL, occurrenceDateEpochDay INTEGER NOT NULL, reason TEXT NOT NULL, createdAtEpochMillis INTEGER NOT NULL, PRIMARY KEY(recurrenceId, occurrenceDateEpochDay), FOREIGN KEY(recurrenceId) REFERENCES recurrence_rules(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                    db.execSQL("CREATE INDEX index_recurrence_exceptions_recurrenceId ON recurrence_exceptions(recurrenceId)")
                    db.execSQL("CREATE TABLE payments (id TEXT NOT NULL, expenseId TEXT NOT NULL, amountCents INTEGER NOT NULL, paidAtEpochDay INTEGER NOT NULL, createdAtEpochMillis INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(expenseId) REFERENCES expenses(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                    db.execSQL("CREATE INDEX index_payments_expenseId ON payments(expenseId)")
                    db.execSQL("CREATE INDEX index_payments_paidAtEpochDay ON payments(paidAtEpochDay)")
                    db.execSQL("INSERT INTO categories VALUES ('home', 'Moradia', '#123456', 0, 1)")
                    db.execSQL("INSERT INTO recurrence_rules VALUES ('series', 'MONTHLY', 4, 20000, 2)")
                    db.execSQL("INSERT INTO expenses VALUES ('expense', 'Aluguel', 10000, 20000, 'home', 'series', 20000, NULL, 3)")
                    db.execSQL("INSERT INTO recurrence_exceptions VALUES ('series', 20031, 'DELETED', 4)")
                    db.execSQL("INSERT INTO payments VALUES ('payment', 'expense', 2500, 20001, 5)")
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                    error("The fixture database must start at version 1.")
                }
            }).build()
        val oldDatabase = FrameworkSQLiteOpenHelperFactory().create(config)
        oldDatabase.writableDatabase
        oldDatabase.close()

        val migrated = Room.databaseBuilder(context, ContasDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = migrated.contasDao()
            val expense = dao.getExpense("expense")
            assertNotNull(expense)
            assertFalse(checkNotNull(expense).occurrenceEdited)
            assertEquals(1, dao.getAllCategories().size)
            assertEquals(1, dao.getAllRecurrences().size)
            assertEquals("REPEAT_AMOUNT", dao.getAllRecurrences().single().amountMode)
            assertEquals(1, dao.getAllRecurrences().single().interval)
            assertEquals(null, dao.getAllRecurrences().single().futureOccurrenceCount)
            assertEquals(1, dao.getAllRecurrenceExceptions().size)
            assertEquals(2_500L, dao.totalPaidCents("expense"))
            assertEquals("Aluguel", expense?.description)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
