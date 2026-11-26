package ua.kpi.energyhousing.data.remote

import kotlinx.coroutines.delay
import java.io.IOException

/**
 * «Віддалене» джерело даних: сервер постачальника з актуальним тарифом.
 * Імітується затримкою; failNext дозволяє показати роботу при відсутності мережі.
 */
class TariffRemoteSource(private val delayMs: Long = 800) {
    var failNext = false
    var calls = 0
        private set

    suspend fun fetchTariff(): Double {
        delay(delayMs)
        calls++
        if (failNext) throw IOException("Сервер постачальника недоступний")
        return 4.32
    }
}
