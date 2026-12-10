package br.com.ares.contas.domain

import br.com.ares.contas.data.local.ExpenseEntity
import br.com.ares.contas.data.local.PaymentEntity
import java.time.LocalDate

enum class PaymentStatus { PENDING, PARTIAL, PAID }

data class ExpensePaymentSummary(
    val totalPaidCents: Long,
    val balanceCents: Long,
    val status: PaymentStatus,
    val overdue: Boolean,
)

data class PaymentValidation(val amountError: String? = null, val dateError: String? = null) {
    val isValid: Boolean get() = amountError == null && dateError == null
}

fun validatePayment(amountCents: Long?, remainingCents: Long, paidAtEpochDay: Long?): PaymentValidation =
    PaymentValidation(
        amountError = when {
            amountCents == null || amountCents <= 0L -> "Informe um pagamento maior que zero."
            amountCents > remainingCents -> "O pagamento excede o saldo de ${Money.formatCents(remainingCents)}."
            else -> null
        },
        dateError = if (paidAtEpochDay == null) "Informe uma data válida para o pagamento." else null,
    )

fun paymentSummary(
    expense: ExpenseEntity,
    payments: List<PaymentEntity>,
    today: LocalDate = LocalDate.now(),
): ExpensePaymentSummary {
    val totalPaid = payments.fold(0L) { total, payment -> Math.addExact(total, payment.amountCents) }
    require(totalPaid in 0L..expense.amountCents) { "Histórico de pagamentos inconsistente com o valor da conta." }
    val balance = expense.amountCents - totalPaid
    val status = when {
        balance == 0L -> PaymentStatus.PAID
        totalPaid > 0L -> PaymentStatus.PARTIAL
        else -> PaymentStatus.PENDING
    }
    return ExpensePaymentSummary(
        totalPaidCents = totalPaid,
        balanceCents = balance,
        status = status,
        overdue = balance > 0L && expense.dueDateEpochDay < today.toEpochDay(),
    )
}
