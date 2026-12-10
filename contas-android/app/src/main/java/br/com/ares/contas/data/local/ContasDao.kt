package br.com.ares.contas.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ContasDao {
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getCategory(id: String): CategoryEntity?

    @Query("SELECT * FROM categories")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Query("SELECT * FROM expenses ORDER BY dueDateEpochDay, description COLLATE NOCASE")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getExpense(id: String): ExpenseEntity?

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpenses(): List<ExpenseEntity>

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM payments WHERE expenseId = :expenseId")
    suspend fun totalPaidCents(expenseId: String): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIfMissing(categories: List<CategoryEntity>)

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecurrence(recurrence: RecurrenceEntity)

    @Query("SELECT * FROM recurrence_rules")
    suspend fun getRecurrences(): List<RecurrenceEntity>

    @Query("SELECT * FROM recurrence_rules WHERE id = :id")
    suspend fun getRecurrence(id: String): RecurrenceEntity?

    @Update
    suspend fun updateRecurrence(recurrence: RecurrenceEntity)

    @Query("SELECT * FROM recurrence_rules")
    suspend fun getAllRecurrences(): List<RecurrenceEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecurrences(recurrences: List<RecurrenceEntity>)

    @Query("SELECT * FROM recurrence_exceptions")
    suspend fun getAllRecurrenceExceptions(): List<RecurrenceExceptionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecurrenceExceptions(exceptions: List<RecurrenceExceptionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRecurrenceException(exception: RecurrenceExceptionEntity)

    @Query("SELECT occurrenceDateEpochDay FROM recurrence_exceptions WHERE recurrenceId = :id")
    suspend fun getExcludedOccurrences(id: String): List<Long>

    @Query("SELECT * FROM expenses WHERE recurrenceId = :id AND occurrenceDateEpochDay >= :fromDay")
    suspend fun getOccurrencesFrom(id: String, fromDay: Long): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayment(payment: PaymentEntity)

    @Query("SELECT * FROM payments")
    suspend fun getAllPayments(): List<PaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Query("DELETE FROM payments")
    suspend fun clearPayments()

    @Query("DELETE FROM recurrence_exceptions")
    suspend fun clearRecurrenceExceptions()

    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    @Query("DELETE FROM recurrence_rules")
    suspend fun clearRecurrences()

    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Query("SELECT * FROM payments WHERE id = :id")
    suspend fun getPayment(id: String): PaymentEntity?

    @Query("SELECT * FROM payments WHERE expenseId = :expenseId ORDER BY paidAtEpochDay, createdAtEpochMillis, id")
    suspend fun getPayments(expenseId: String): List<PaymentEntity>

    @Update
    suspend fun updatePayment(payment: PaymentEntity)

    @Query("DELETE FROM payments WHERE id = :id")
    suspend fun deletePayment(id: String): Int

    @Query("DELETE FROM payments WHERE expenseId = :expenseId")
    suspend fun deletePaymentsForExpense(expenseId: String): Int

    @Query("SELECT * FROM payments WHERE expenseId = :expenseId ORDER BY paidAtEpochDay, createdAtEpochMillis, id")
    fun observePayments(expenseId: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments ORDER BY paidAtEpochDay, createdAtEpochMillis, id")
    fun observeAllPayments(): Flow<List<PaymentEntity>>
}
