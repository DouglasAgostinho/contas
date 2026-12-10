package br.com.ares.contas.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class,
        RecurrenceEntity::class,
        ExpenseEntity::class,
        RecurrenceExceptionEntity::class,
        PaymentEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class ContasDatabase : RoomDatabase() {
    abstract fun contasDao(): ContasDao
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurrence_rules ADD COLUMN description TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE recurrence_rules ADD COLUMN amountCents INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE recurrence_rules ADD COLUMN categoryId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE recurrence_rules ADD COLUMN notes TEXT")
        db.execSQL("ALTER TABLE recurrence_rules ADD COLUMN endDateEpochDay INTEGER")
        db.execSQL("ALTER TABLE expenses ADD COLUMN occurrenceEdited INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurrence_rules ADD COLUMN amountMode TEXT NOT NULL DEFAULT 'REPEAT_AMOUNT'")
        db.execSQL("ALTER TABLE recurrence_rules ADD COLUMN installmentCount INTEGER")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurrence_rules ADD COLUMN futureOccurrenceCount INTEGER")
        // Recurrence frequency now determines the cadence; the numeric limit counts occurrences.
        db.execSQL("UPDATE recurrence_rules SET `interval` = 1")
    }
}
