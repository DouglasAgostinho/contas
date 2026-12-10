package br.com.ares.contas.data

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class InitialScreen(val route: String, val label: String) {
    BILLS("bills", "Contas"),
    HOME("home", "Início"),
    CALENDAR("calendar", "Calendário"),
    REPORTS("reports", "Relatórios");

    companion object {
        fun fromRoute(route: String?): InitialScreen = entries.firstOrNull { it.route == route } ?: BILLS
    }
}

interface InitialScreenSettingsStore {
    fun initialScreen(): InitialScreen
    fun saveInitialScreen(screen: InitialScreen)
}

@Singleton
class AppPreferencesStore @Inject constructor(
    @ApplicationContext context: Context,
) : InitialScreenSettingsStore {
    private val preferences = context.getSharedPreferences("app_preferences", Context.MODE_PRIVATE)

    override fun initialScreen(): InitialScreen = InitialScreen.fromRoute(preferences.getString(KEY_INITIAL_SCREEN, null))

    override fun saveInitialScreen(screen: InitialScreen) {
        preferences.edit { putString(KEY_INITIAL_SCREEN, screen.route) }
    }

    private companion object {
        const val KEY_INITIAL_SCREEN = "initial_screen"
    }
}
