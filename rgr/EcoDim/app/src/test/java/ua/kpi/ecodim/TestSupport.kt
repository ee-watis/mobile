package ua.kpi.ecodim

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import retrofit2.create
import ua.kpi.ecodim.data.local.EcoDimDatabase
import ua.kpi.ecodim.data.remote.ComplexApi
import ua.kpi.ecodim.data.remote.Network
import ua.kpi.ecodim.data.remote.demo.DemoFaults
import ua.kpi.ecodim.data.remote.demo.DemoServer
import ua.kpi.ecodim.data.remote.demo.OfflineInterceptor
import ua.kpi.ecodim.data.remote.demo.ServerStorage
import ua.kpi.ecodim.data.repository.DefaultApartmentRepository
import ua.kpi.ecodim.data.repository.DefaultDeviceRepository
import ua.kpi.ecodim.data.repository.DefaultMonitoringRepository
import ua.kpi.ecodim.data.repository.DefaultSolarRepository
import ua.kpi.ecodim.data.settings.Settings
import ua.kpi.ecodim.data.settings.SettingsRepository
import ua.kpi.ecodim.data.settings.ThemeMode
import ua.kpi.ecodim.domain.AppClock
import ua.kpi.ecodim.domain.KYIV
import ua.kpi.ecodim.domain.SolarPlanner
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(private val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

class TestClock(start: LocalDateTime, private val tickMs: Long = 0) : AppClock {
    @Volatile var now: Long = start.atZone(KYIV).toInstant().toEpochMilli()
    override fun millis(): Long { now += tickMs; return now }
    fun plus(ms: Long) { now += ms }
}

class MemorySettings(initial: Settings = Settings(theme = ThemeMode.LIGHT)) : SettingsRepository {
    override val settings = MutableStateFlow(initial)
    override suspend fun setLimit(kw: Double) { settings.value = settings.value.copy(limitKw = kw) }
    override suspend fun setTheme(mode: ThemeMode) { settings.value = settings.value.copy(theme = mode) }
}

class MemoryStorage : ServerStorage {
    var json: String? = null
    override fun load() = json
    override fun save(json: String) { this.json = json }
}

fun memoryDb(): EcoDimDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), EcoDimDatabase::class.java)
        .allowMainThreadQueries().build()

/** Відповідь у форматі Open-Meteo: ясне небо, послаблене коефіцієнтом [clearness]. */
fun weatherJson(clock: AppClock, clearness: Double, temperature: Double): String {
    val day = java.time.Instant.ofEpochMilli(clock.millis()).atZone(KYIV).toLocalDate().atStartOfDay(KYIV).toEpochSecond()
    val time = (0 until 72).map { day + it * 3600L }
    val radiation = time.map { "%.1f".format(java.util.Locale.US, SolarPlanner.clearSky((it - 1800) * 1000) * clearness) }
    return """{"latitude":50.45,"longitude":30.52,"hourly":{"time":$time,"temperature_2m":${time.map { temperature }},
        "cloud_cover":${time.map { 40 }},"shortwave_radiation":$radiation}}"""
}

/** Увесь застосунок зі справжніми Room, Retrofit і репозиторіями, але зі сталим часом. */
class TestContainer(
    override val clock: TestClock = TestClock(LocalDateTime.of(2026, 12, 23, 19, 10)),
    clearness: Double = 0.6,
    temperature: Double = -1.0,
) : AppContainer {
    override val faults = DemoFaults()
    val storage = MemoryStorage()
    val db = memoryDb()
    private val offline = OfflineInterceptor(faults)
    private val weather = Interceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(weatherJson(clock, clearness, temperature).toResponseBody("application/json".toMediaType())).build()
    }
    val api: ComplexApi = Network.retrofit(Network.COMPLEX_URL, offline, DemoServer(clock, faults, storage, latencyMs = 0)).create()
    override val settings = MemorySettings()
    override val monitoring = DefaultMonitoringRepository(api, db, settings, clock)
    override val apartments = DefaultApartmentRepository(api, db)
    override val devices = DefaultDeviceRepository(api, db)
    override val solar = DefaultSolarRepository(Network.retrofit(Network.WEATHER_URL, offline, weather).create(), db, clock)
}
