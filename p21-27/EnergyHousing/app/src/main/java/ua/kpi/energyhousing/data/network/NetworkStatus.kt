package ua.kpi.energyhousing.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ua.kpi.energyhousing.core.net.mock.MockEcoDimServer

/** Перевірка підключення до інтернету перед запитом (ПР12, базовий рівень). */
interface NetworkStatus {
    fun isOnline(): Boolean
}

/**
 * Реальна перевірка через ConnectivityManager: чи є активна мережа з можливістю
 * виходу в інтернет. Потребує дозволу ACCESS_NETWORK_STATE у маніфесті.
 */
class AndroidNetworkStatus(context: Context) : NetworkStatus {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    @Suppress("DEPRECATION")
    override fun isOnline(): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) return true
        // Запасний варіант для старих API / Robolectric, де capabilities можуть бути неповними
        return cm.activeNetworkInfo?.isConnected == true
    }
}

/**
 * Обгортка для занять: дозволяє «вимкнути інтернет» кнопкою в UI. Режим польоту
 * одночасно впливає на перевірку (isOnline = false) і на сервер-заглушку
 * (запити падають з UnknownHostException), тобто поводиться як справжня відсутність мережі.
 */
class SimulatedNetwork(
    private val real: NetworkStatus,
    private val server: MockEcoDimServer,
) : NetworkStatus {
    private val _airplane = MutableStateFlow(false)
    val airplaneMode: StateFlow<Boolean> = _airplane.asStateFlow()

    fun setAirplaneMode(enabled: Boolean) {
        _airplane.value = enabled
        server.offline = enabled
    }

    override fun isOnline(): Boolean = !_airplane.value && real.isOnline()
}
