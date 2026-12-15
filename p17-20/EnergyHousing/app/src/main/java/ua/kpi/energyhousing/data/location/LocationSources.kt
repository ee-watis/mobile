package ua.kpi.energyhousing.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import ua.kpi.energyhousing.core.geo.LatLon
import ua.kpi.energyhousing.core.geo.LocationFix
import ua.kpi.energyhousing.core.geo.MockGps

/** Джерело позиції користувача (ПР16). */
interface LocationSource {
    fun updates(): Flow<LocationFix>
}

/**
 * Реальна геолокація через системний LocationManager (без Google Play Services):
 *  - перевіряємо дозволи ACCESS_FINE_LOCATION / ACCESS_COARSE_LOCATION;
 *  - одразу віддаємо останню відому позицію, далі – оновлення кожні 2 с або 2 м;
 *  - GPS_PROVIDER точніший, NETWORK_PROVIDER (Wi-Fi, вишки) працює в приміщенні – слухаємо обидва;
 *  - callbackFlow перетворює колбек LocationListener на Flow, а awaitClose знімає підписку,
 *    коли екран перестає збирати потік (немає витоку батареї).
 */
class AndroidLocationSource(private val context: Context) : LocationSource {
    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isEnabled(): Boolean = runCatching {
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }.getOrDefault(false)

    @SuppressLint("MissingPermission") // дозвіл перевіряється в hasPermission() перед викликом
    override fun updates(): Flow<LocationFix> = callbackFlow {
        if (!hasPermission()) { close(SecurityException("Немає дозволу на геолокацію")); return@callbackFlow }
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        providers.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }?.let { trySend(it.toFix()) }
        val listener = LocationListener { loc -> trySend(loc.toFix()) }
        providers.forEach { lm.requestLocationUpdates(it, 2_000L, 2f, listener, Looper.getMainLooper()) }
        awaitClose { lm.removeUpdates(listener) }
    }

    private fun Location.toFix() = LocationFix(LatLon(latitude, longitude), accuracy, provider ?: "gps", time)
}

/** Тестове джерело: маршрут по території комплексу (для емулятора, тестів і без дозволу). */
class MockLocationSource(private val intervalMs: Long = 2_000) : LocationSource {
    override fun updates(): Flow<LocationFix> = MockGps.track(intervalMs)
}
