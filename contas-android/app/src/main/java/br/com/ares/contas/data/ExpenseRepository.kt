package br.com.ares.contas.data

import androidx.room.withTransaction
import br.com.ares.contas.data.local.ContasDao
import br.com.ares.contas.data.local.ContasDatabase
import br.com.ares.contas.data.local.ExpenseEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

interface ExpenseRepository {
    fun observeExpenses(): Flow<List<ExpenseEntity>>
    suspend fun getExpense(id: String): ExpenseEntity?
    suspend fun saveExpense(expense: ExpenseEntity)
    suspend fun deleteExpense(id: String): Boolean
}

@Singleton
class RoomExpenseRepository @Inject constructor(
    private val database: ContasDatabase,
    private val dao: ContasDao,
) : ExpenseRepository {
    override fun observeExpenses(): Flow<List<ExpenseEntity>> = dao.observeExpenses()

    override suspend fun getExpense(id: String): ExpenseEntity? = dao.getExpense(id)

    override suspend fun saveExpense(expense: ExpenseEntity) {
        database.withTransaction {
            val current = dao.getExpense(expense.id)
            if (current == null) {
                dao.insertExpense(expense)
            } else {
                val paidCents = dao.totalPaidCents(expense.id)
                require(expense.amountCents >= paidCents) {
                    "O valor da conta não pode ficar abaixo do total já pago (${br.com.ares.contas.domain.Money.formatCents(paidCents)})."
                }
                dao.updateExpense(expense)
            }
        }
    }

    override suspend fun deleteExpense(id: String): Boolean = database.withTransaction {
        require(dao.totalPaidCents(id) == 0L) { "Esta conta tem pagamentos no histórico e não pode ser excluída." }
        dao.deleteExpense(id) > 0
    }
}
