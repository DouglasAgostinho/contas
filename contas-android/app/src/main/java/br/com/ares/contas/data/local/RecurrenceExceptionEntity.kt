package br.com.ares.contas.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "recurrence_exceptions",
    primaryKeys = ["recurrenceId", "occurrenceDateEpochDay"],
    foreignKeys = [
        ForeignKey(
            entity = RecurrenceEntity::class,
            parentColumns = ["id"],
            childColumns = ["recurrenceId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recurrenceId")],
)
data class RecurrenceExceptionEntity(
    val recurrenceId: String,
    val occurrenceDateEpochDay: Long,
    val reason: String,
    val createdAtEpochMillis: Long,
)
