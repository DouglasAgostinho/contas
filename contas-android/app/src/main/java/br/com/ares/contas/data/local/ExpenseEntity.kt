package br.com.ares.contas.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** One-time expenses and stable recurring occurrences share this local record. */
@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = RecurrenceEntity::class,
            parentColumns = ["id"],
            childColumns = ["recurrenceId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("categoryId"),
        Index("recurrenceId"),
        Index("dueDateEpochDay"),
        Index(value = ["recurrenceId", "occurrenceDateEpochDay"], unique = true),
    ],
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val description: String,
    val amountCents: Long,
    val dueDateEpochDay: Long,
    val categoryId: String,
    val recurrenceId: String? = null,
    val occurrenceDateEpochDay: Long? = null,
    val notes: String? = null,
    val createdAtEpochMillis: Long,
    val occurrenceEdited: Boolean = false,
)
