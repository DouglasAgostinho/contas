package br.com.ares.contas

import br.com.ares.contas.data.local.ExpenseEntity
import br.com.ares.contas.data.local.PaymentEntity
import br.com.ares.contas.domain.PaymentStatus
import br.com.ares.contas.domain.paymentSummary
import br.com.ares.contas.domain.validatePayment
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PaymentsTest {
    private val expense = ExpenseEntity("e1", "Internet", 10000, LocalDate.of(2026, 10, 10).toEpochDay(), "cat", createdAtEpochMillis = 1)

    @Test fun identifiesPendingPartialPaidAndOverdueIndependently() {
        val today = LocalDate.of(2026, 10, 12)
        val pending = paymentSummary(expense, emptyList(), today)
        assertEquals(PaymentStatus.PENDING, pending.status)
        assertEquals(10000L, pending.balanceCents)
        assertTrue(pending.overdue)

        val partial = paymentSummary(expense, listOf(payment("p1", 2500)), today)
        assertEquals(PaymentStatus.PARTIAL, partial.status)
        assertEquals(7500L, partial.balanceCents)
        assertTrue(partial.overdue)

        val paid = paymentSummary(expense, listOf(payment("p1", 10000)), today)
        assertEquals(PaymentStatus.PAID, paid.status)
        assertEquals(0L, paid.balanceCents)
        assertFalse(paid.overdue)
    }

    @Test fun validatesPositivePaymentAndRemainingBalance() {
        assertTrue(validatePayment(400L, 500L, 20_000L).isValid)
        assertNotNull(validatePayment(0L, 500L, 20_000L).amountError)
        assertNotNull(validatePayment(-1L, 500L, 20_000L).amountError)
        assertNotNull(validatePayment(501L, 500L, 20_000L).amountError)
        assertNotNull(validatePayment(10L, 500L, null).dateError)
    }

    private fun payment(id: String, cents: Long) = PaymentEntity(id, expense.id, cents, 20_001, 2)
}
