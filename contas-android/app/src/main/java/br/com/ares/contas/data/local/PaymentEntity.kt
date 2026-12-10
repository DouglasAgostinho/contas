package br.com.ares.contas.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("expenseId"), Index("paidAtEpochDay")],
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val expenseId: String,
    val amountCents: Long,
    val paidAtEpochDay: Long,
    val createdAtEpochMillis: Long,
)
