package ua.kpi.energyhousing.data.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import ua.kpi.energyhousing.core.net.auth.TokenProvider

/**
 * Збереження токена в DataStore Preferences (ПР11, середній рівень).
 * DataStore – асинхронна заміна SharedPreferences на корутинах і Flow:
 * запис не блокує UI, а зміни токена одразу «прилітають» у ViewModel через tokenFlow.
 *
 * @param key окремий ключ для кожного рівня, щоб сесії рівнів не змішувалися
 */
class TokenStore(private val dataStore: DataStore<Preferences>, key: String) : TokenProvider {
    private val tokenKey = stringPreferencesKey(key)

    val tokenFlow: Flow<String?> = dataStore.data.map { it[tokenKey] }

    suspend fun save(token: String) { dataStore.edit { it[tokenKey] = token } }
    suspend fun clear() { dataStore.edit { it.remove(tokenKey) } }
    suspend fun current(): String? = tokenFlow.first()

    /**
     * Викликається з AuthInterceptor у потоці OkHttp (не в головному), тому
     * runBlocking тут допустимий: чекаємо лише читання з DataStore.
     */
    override fun token(): String? = runBlocking { tokenFlow.first() }
}
