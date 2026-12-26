package ua.kpi.energyhousing.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val title: String) { LIGHT("Світла"), DARK("Темна"), SYSTEM("Як у системі") }
enum class Accent(val title: String) { GREEN("Зелений"), BLUE("Синій"), ORANGE("Помаранчевий") }

data class ThemeSettings(val mode: ThemeMode = ThemeMode.LIGHT, val accent: Accent = Accent.GREEN)

/** Вибір теми переживає перезапуск застосунку (ПР26, просунутий рівень). */
class ThemeStore(private val data: DataStore<Preferences>) {
    private val mode = stringPreferencesKey("theme_mode")
    private val accent = stringPreferencesKey("theme_accent")

    val settings: Flow<ThemeSettings> = data.data.map { p ->
        ThemeSettings(
            ThemeMode.entries.find { it.name == p[mode] } ?: ThemeMode.LIGHT,
            Accent.entries.find { it.name == p[accent] } ?: Accent.GREEN,
        )
    }

    suspend fun save(s: ThemeSettings) { data.edit { it[mode] = s.mode.name; it[accent] = s.accent.name } }
}
