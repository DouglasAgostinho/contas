package br.com.ares.contas.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class RecurrenceAmountMode { REPEAT_AMOUNT, INSTALLMENTS }

/** Rule identity is separate from each expense occurrence generated in later phases. */
@Entity(tableName = "recurrence_rules")
data class RecurrenceEntity(
    @PrimaryKey val id: String,
    val frequency: String,
    val interval: Int,
    val anchorDateEpochDay: Long,
    val createdAtEpochMillis: Long,
    val description: String = "",
    val amountCents: Long = 0,
    val categoryId: String = "",
    val notes: String? = null,
    val endDateEpochDay: Long? = null,
    val amountMode: String = RecurrenceAmountMode.REPEAT_AMOUNT.name,
    val installmentCount: Int? = null,
    /** Number of occurrences after the anchor; null means no end for full-amount recurrence. */
    val futureOccurrenceCount: Int? = null,
)
