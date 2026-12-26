package ua.kpi.ecodim

import android.app.Application
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import retrofit2.create
import ua.kpi.ecodim.data.local.EcoDimDatabase
import ua.kpi.ecodim.data.remote.ComplexApi
import ua.kpi.ecodim.data.remote.Network
import ua.kpi.ecodim.data.remote.WeatherApi
import ua.kpi.ecodim.data.remote.demo.DemoFaults
import ua.kpi.ecodim.data.remote.demo.DemoServer
import ua.kpi.ecodim.data.remote.demo.OfflineInterceptor
import ua.kpi.ecodim.data.remote.demo.ServerStorage
import ua.kpi.ecodim.data.repository.ApartmentRepository
import ua.kpi.ecodim.data.repository.DefaultApartmentRepository
import ua.kpi.ecodim.data.repository.DefaultDeviceRepository
import ua.kpi.ecodim.data.repository.DefaultMonitoringRepository
import ua.kpi.ecodim.data.repository.DefaultSolarRepository
import ua.kpi.ecodim.data.repository.DeviceRepository
import ua.kpi.ecodim.data.repository.MonitoringRepository
import ua.kpi.ecodim.data.repository.SolarRepository
import ua.kpi.ecodim.data.settings.SettingsRepository
import ua.kpi.ecodim.data.settings.SettingsStore
import ua.kpi.ecodim.domain.AppClock
import java.io.File

/** Залежності екранів. Інтерфейс дозволяє тестам підставити власні реалізації. */
interface AppContainer {
    val clock: AppClock
    val faults: DemoFaults
    val settings: SettingsRepository
    val monitoring: MonitoringRepository
    val apartments: ApartmentRepository
    val devices: DeviceRepository
    val solar: SolarRepository
}

class DefaultAppContainer(app: Application) : AppContainer {
    override val clock = AppClock { System.currentTimeMillis() }
    override val faults = DemoFaults()

    private val db by lazy { EcoDimDatabase.create(app) }
    private val offline = OfflineInterceptor(faults)
    private val complexApi: ComplexApi by lazy {
        Network.retrofit(Network.COMPLEX_URL, offline, DemoServer(clock, faults, FileStorage(File(app.filesDir, "server.json")))).create()
    }
    private val weatherApi: WeatherApi by lazy { Network.retrofit(Network.WEATHER_URL, offline).create() }

    override val settings: SettingsRepository by lazy {
        SettingsStore(PreferenceDataStoreFactory.create { app.preferencesDataStoreFile("settings") })
    }
    override val monitoring: MonitoringRepository by lazy { DefaultMonitoringRepository(complexApi, db, settings, clock) }
    override val apartments: ApartmentRepository by lazy { DefaultApartmentRepository(complexApi, db) }
    override val devices: DeviceRepository by lazy { DefaultDeviceRepository(complexApi, db) }
    override val solar: SolarRepository by lazy { DefaultSolarRepository(weatherApi, db, clock) }
}

private class FileStorage(private val file: File) : ServerStorage {
    override fun load(): String? = if (file.exists()) file.readText() else null
    override fun save(json: String) = file.writeText(json)
}

class EcoDimApp : Application() {
    val container: AppContainer by lazy { DefaultAppContainer(this) }
}

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer не передано") }
