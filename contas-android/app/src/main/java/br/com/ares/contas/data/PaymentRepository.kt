package br.com.ares.contas.data

import androidx.room.withTransaction
import br.com.ares.contas.data.local.ContasDao
import br.com.ares.contas.data.local.ContasDatabase
import br.com.ares.contas.data.local.PaymentEntity
import br.com.ares.contas.domain.validatePayment
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

interface PaymentRepository {
    fun observePayments(expenseId: String): Flow<List<PaymentEntity>>
    fun observeAllPayments(): Flow<List<PaymentEntity>>
    suspend fun savePayment(expenseId: String, paymentId: String?, requestId: String?, amountCents: Long?, paidAtEpochDay: Long?): PaymentEntity
    suspend fun deletePayment(paymentId: String): Boolean
    suspend fun cancelExpensePayments(expenseId: String): Boolean
}

@Singleton
class RoomPaymentRepository @Inject constructor(
    private val database: ContasDatabase,
    private val dao: ContasDao,
) : PaymentRepository {
    override fun observePayments(expenseId: String): Flow<List<PaymentEntity>> = dao.observePayments(expenseId)
    override fun observeAllPayments(): Flow<List<PaymentEntity>> = dao.observeAllPayments()

    override suspend fun savePayment(
        expenseId: String,
        paymentId: String?,
        requestId: String?,
        amountCents: Long?,
        paidAtEpochDay: Long?,
    ): PaymentEntity = database.withTransaction {
        val expense = checkNotNull(dao.getExpense(expenseId)) { "Conta não encontrada." }
        val payments = dao.getPayments(expenseId)
        val existing = when {
            paymentId != null -> checkNotNull(dao.getPayment(paymentId)) { "Pagamento não encontrado." }
            requestId != null -> dao.getPayment(requestId)
            else -> null
        }?.also { require(it.expenseId == expenseId) { "O pagamento não pertence a esta conta." } }
        val alreadyPaidExcludingEdited = payments
            .filterNot { it.id == existing?.id }
            .fold(0L) { total, payment -> Math.addExact(total, payment.amountCents) }
        val remainingForThisPayment = (expense.amountCents - alreadyPaidExcludingEdited).coerceAtLeast(0L)
        val validation = validatePayment(amountCents, remainingForThisPayment, paidAtEpochDay)
        require(validation.isValid) { listOfNotNull(validation.amountError, validation.dateError).joinToString(" ") }
        val payment = PaymentEntity(
            id = existing?.id ?: requestId ?: java.util.UUID.randomUUID().toString(),
            expenseId = expenseId,
            amountCents = checkNotNull(amountCents),
            paidAtEpochDay = checkNotNull(paidAtEpochDay),
            createdAtEpochMillis = existing?.createdAtEpochMillis ?: System.currentTimeMillis(),
        )
        if (existing == null) dao.insertPayment(payment) else dao.updatePayment(payment)
        payment
    }

    override suspend fun deletePayment(paymentId: String): Boolean = database.withTransaction {
        dao.deletePayment(paymentId) > 0
    }

    override suspend fun cancelExpensePayments(expenseId: String): Boolean = database.withTransaction {
        dao.deletePaymentsForExpense(expenseId) > 0
    }
}
