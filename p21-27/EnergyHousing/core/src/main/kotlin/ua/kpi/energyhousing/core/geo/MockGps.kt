package ua.kpi.energyhousing.core.geo

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Одна позиція користувача від GPS або тестового джерела. */
data class LocationFix(val point: LatLon, val accuracyM: Float, val provider: String, val timeMs: Long)

/**
 * Тестове (mocked) джерело геолокації: «прогулянка» мешканця територією комплексу.
 * Використовується в емуляторі без GPS, у тестах і коли користувач не надав дозвіл.
 */
object MockGps {
    val route = listOf(
        LatLon(50.44320, 30.44760), LatLon(50.44300, 30.44830), LatLon(50.44270, 30.44950),
        LatLon(50.44215, 30.45000), LatLon(50.44175, 30.45060), LatLon(50.44130, 30.45090),
        LatLon(50.44160, 30.45200), LatLon(50.44230, 30.45220),
    )

    /** Нескінченний «холодний» потік позицій з інтервалом [intervalMs]. */
    fun track(intervalMs: Long = 2_000, start: Int = 0): Flow<LocationFix> = flow {
        var i = start
        while (true) {
            emit(LocationFix(route[i % route.size], 8f, "mock", System.currentTimeMillis()))
            i++
            delay(intervalMs)
        }
    }
}
