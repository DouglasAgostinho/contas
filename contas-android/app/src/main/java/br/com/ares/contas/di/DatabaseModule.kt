package br.com.ares.contas.di

import android.content.Context
import androidx.room.Room
import br.com.ares.contas.data.ExpenseRepository
import br.com.ares.contas.data.CategoryRepository
import br.com.ares.contas.data.RoomCategoryRepository
import br.com.ares.contas.data.RoomExpenseRepository
import br.com.ares.contas.data.PaymentRepository
import br.com.ares.contas.data.RoomPaymentRepository
import br.com.ares.contas.data.local.ContasDao
import br.com.ares.contas.data.local.ContasDatabase
import br.com.ares.contas.notifications.LocalReminderManager
import br.com.ares.contas.notifications.ReminderSettingsStore
import br.com.ares.contas.data.AppPreferencesStore
import br.com.ares.contas.data.InitialScreenSettingsStore
import br.com.ares.contas.data.local.MIGRATION_1_2
import br.com.ares.contas.data.local.MIGRATION_2_3
import br.com.ares.contas.data.local.MIGRATION_3_4
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindings {
    @Binds
    abstract fun bindExpenseRepository(repository: RoomExpenseRepository): ExpenseRepository

    @Binds
    abstract fun bindCategoryRepository(repository: RoomCategoryRepository): CategoryRepository

    @Binds
    abstract fun bindPaymentRepository(repository: RoomPaymentRepository): PaymentRepository

    @Binds
    abstract fun bindReminderSettingsStore(manager: LocalReminderManager): ReminderSettingsStore

    @Binds
    abstract fun bindInitialScreenSettingsStore(store: AppPreferencesStore): InitialScreenSettingsStore
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ContasDatabase =
        Room.databaseBuilder(context, ContasDatabase::class.java, "contas-a-pagar.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()

    @Provides
    fun provideContasDao(database: ContasDatabase): ContasDao = database.contasDao()
}
