package ua.kpi.ecodim.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val title: String) { SYSTEM("Як у системі"), LIGHT("Світла"), DARK("Темна") }

data class Settings(val limitKw: Double = 180.0, val theme: ThemeMode = ThemeMode.SYSTEM)

interface SettingsRepository {
    val settings: Flow<Settings>
    suspend fun setLimit(kw: Double)
    suspend fun setTheme(mode: ThemeMode)
}

class SettingsStore(private val store: DataStore<Preferences>) : SettingsRepository {
    override val settings: Flow<Settings> = store.data.map { p ->
        Settings(
            limitKw = p[LIMIT] ?: Settings().limitKw,
            theme = ThemeMode.entries.firstOrNull { it.name == p[THEME] } ?: ThemeMode.SYSTEM,
        )
    }

    override suspend fun setLimit(kw: Double) { store.edit { it[LIMIT] = kw } }
    override suspend fun setTheme(mode: ThemeMode) { store.edit { it[THEME] = mode.name } }

    private companion object {
        val LIMIT = doublePreferencesKey("limit_kw")
        val THEME = stringPreferencesKey("theme")
    }
}
