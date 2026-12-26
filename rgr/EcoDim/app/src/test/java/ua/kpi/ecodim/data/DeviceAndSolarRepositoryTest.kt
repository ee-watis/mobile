package ua.kpi.ecodim.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.create
import ua.kpi.ecodim.TestContainer
import ua.kpi.ecodim.data.remote.Network
import ua.kpi.ecodim.data.remote.apiCall
import ua.kpi.ecodim.data.repository.DefaultSolarRepository
import ua.kpi.ecodim.data.repository.ForecastSource
import ua.kpi.ecodim.domain.DeviceChange
import ua.kpi.ecodim.domain.now
import ua.kpi.ecodim.domain.toKyiv
import ua.kpi.ecodim.weatherJson

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DeviceAndSolarRepositoryTest {
    private val app = TestContainer()
    private val server = MockWebServer()
    private val solar by lazy { DefaultSolarRepository(Network.retrofit(server.url("/").toString()).create(), app.db, app.clock) }
    private val today = app.clock.now().toLocalDate()

    @After fun close() {
        server.close()
        app.db.close()
    }

    @Test
    fun `failed command rolls the device back`() = runTest {
        app.devices.refresh().getOrThrow()
        val d = app.devices.devices.first().first { it.id == 4 }
        app.faults.offline = true
        assertTrue(app.devices.apply(DeviceChange(d, false, d.level)).isFailure)
        assertEquals(d, app.devices.devices.first().first { it.id == 4 })
    }

    @Test
    fun `server refuses to control critical equipment`() = runTest {
        app.devices.refresh().getOrThrow()
        val pump = app.devices.devices.first().first { it.isCritical }
        val e = app.devices.apply(DeviceChange(pump, false, pump.level)).exceptionOrNull()
        assertEquals("Критичне обладнання керується лише на місці", e?.message)
    }

    @Test
    fun `forecast request and hour shift match Open-Meteo rules`() = runTest {
        server.enqueue(MockResponse().setBody(weatherJson(app.clock, 0.5, 3.0)))
        val f = solar.forecast(today)
        assertEquals(ForecastSource.ONLINE, f.source)
        assertEquals(24, f.hours.size)
        assertEquals(0, f.hours.first().start.toKyiv().hour)
        val url = server.takeRequest().requestUrl!!
        assertEquals("temperature_2m,cloud_cover,shortwave_radiation", url.queryParameter("hourly"))
        assertEquals("unixtime", url.queryParameter("timeformat"))
    }

    @Test
    fun `fresh forecast is not requested twice and old one becomes cache`() = runTest {
        server.enqueue(MockResponse().setBody(weatherJson(app.clock, 0.5, 3.0)))
        solar.forecast(today)
        solar.forecast(today.plusDays(1))
        assertEquals(1, server.requestCount)

        app.clock.plus(4 * 3_600_000L)
        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(ForecastSource.CACHE, solar.forecast(today).source)
    }

    @Test
    fun `typical day is used when there is neither network nor cache`() = runTest {
        server.enqueue(MockResponse().setBody("""{"hourly":{"time":[1,2],"temperature_2m":[1]}}"""))
        val f = solar.forecast(today)
        assertEquals(ForecastSource.TYPICAL, f.source)
        assertEquals(24, f.hours.size)
    }

    @Test
    fun `network problems turn into readable messages`() = runTest {
        val api = Network.retrofit(server.url("/").toString()).create<ua.kpi.ecodim.data.remote.ComplexApi>()
        suspend fun message(r: MockResponse): String? {
            server.enqueue(r)
            return apiCall { api.telemetry() }.exceptionOrNull()?.message
        }
        assertEquals("Помилка сервера (500), спробуйте пізніше", message(MockResponse().setResponseCode(500)))
        assertEquals("Не можна", message(MockResponse().setResponseCode(403).setBody("""{"message":"Не можна"}""")))
        assertEquals("Запит відхилено (404)", message(MockResponse().setResponseCode(404).setBody("<html>")))
        assertEquals("Сервер повернув некоректні дані", message(MockResponse().setBody("""{"timestamp": """)))
        assertEquals("Сервер повернув некоректні дані", message(MockResponse().setBody("не json")))
    }
}
