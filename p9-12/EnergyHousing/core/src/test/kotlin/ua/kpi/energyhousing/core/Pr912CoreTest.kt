package ua.kpi.energyhousing.core

import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import ua.kpi.energyhousing.core.analytics.Device
import ua.kpi.energyhousing.core.analytics.DeviceAudit
import ua.kpi.energyhousing.core.analytics.DeviceCategory
import ua.kpi.energyhousing.core.analytics.DtoValidator
import ua.kpi.energyhousing.core.analytics.HousingAnalytics
import ua.kpi.energyhousing.core.net.ApiClient
import ua.kpi.energyhousing.core.net.DemoClock
import ua.kpi.energyhousing.core.net.api.AuthApi
import ua.kpi.energyhousing.core.net.api.ComplexApi
import ua.kpi.energyhousing.core.net.api.HousingApi
import ua.kpi.energyhousing.core.net.api.ReadingApi
import ua.kpi.energyhousing.core.net.auth.Base64Url
import ua.kpi.energyhousing.core.net.auth.Jwt
import ua.kpi.energyhousing.core.net.auth.Role
import ua.kpi.energyhousing.core.net.dto.LoginRequest
import ua.kpi.energyhousing.core.net.dto.ReadingRequest
import ua.kpi.energyhousing.core.net.error.AppError
import ua.kpi.energyhousing.core.net.error.AppErrorException
import ua.kpi.energyhousing.core.net.error.ErrorEntry
import ua.kpi.energyhousing.core.net.error.ErrorMapper
import ua.kpi.energyhousing.core.net.error.FileErrorLogger
import ua.kpi.energyhousing.core.net.error.RetryPolicy
import ua.kpi.energyhousing.core.net.error.retrying
import ua.kpi.energyhousing.core.net.mock.Fault
import ua.kpi.energyhousing.core.net.mock.MockEcoDimServer
import java.io.File

/** Тести мережевого шару ПР9–ПР12 на сервері-заглушці (без Android і без мережі). */
class Pr912CoreTest {
    private lateinit var server: MockEcoDimServer
    private lateinit var client: ApiClient
    private var token: String? = null

    @Before fun setUp() {
        DemoClock.reset()
        server = MockEcoDimServer(latencyMs = 0)
        client = ApiClient(server, tokenProvider = { token })
    }

    @After fun tearDown() = DemoClock.reset()

    private suspend fun <T> expectError(block: suspend () -> T): AppError =
        try { block(); fail("Очікувалась помилка"); throw IllegalStateException() } catch (e: Exception) { ErrorMapper.map(e) }

    @Test fun base64UrlAndJwtRoundTrip() {
        val bytes = "ЕкоДім ✓ 2026".toByteArray()
        assertEquals(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes), Base64Url.encode(bytes))
        assertEquals("ЕкоДім ✓ 2026", String(Base64Url.decode(Base64Url.encode(bytes))))
    }

    @Test fun restComplexIsValidAndValidatorRejectsBrokenDto() = runTest {
        val dto = client.create<ComplexApi>().complex()
        val info = DtoValidator.complex(dto).getOrThrow()
        assertEquals(3, info.sections)
        assertEquals(18, info.apartments)
        assertTrue(DtoValidator.complex(dto.copy(name = null, sections = 0)).isFailure)
    }

    @Test fun nestedApartmentsAndMissingSection() = runTest {
        val api = client.create<HousingApi>()
        val apartments = api.apartments(2)
        assertEquals(6, apartments.size)
        assertTrue(apartments.all { it.meter != null && it.monthly!!.size == 6 })
        assertTrue(expectError { api.apartments(9) } is AppError.NotFound)
    }

    @Test fun loginRolesAndProtectedResources() = runTest {
        val api = client.create<AuthApi>()
        assertTrue(expectError { api.login(LoginRequest("olena", "wrong")) } is AppError.Unauthorized)
        assertTrue(expectError { api.myApartment() } is AppError.Unauthorized) // без токена

        token = api.login(LoginRequest("olena", "Eco2026!")).token
        assertEquals(Role.RESIDENT, Jwt.decode(token!!)!!.role)
        assertEquals(42, api.myApartment().number)
        assertTrue(expectError { api.adminReport() } is AppError.Forbidden)

        token = api.login(LoginRequest("admin", "Admin2026!")).token
        assertEquals(18, api.adminReport().apartments)
    }

    @Test fun expiredAndTamperedTokensAreRejected() = runTest {
        val api = client.create<AuthApi>()
        token = api.login(LoginRequest("olena", "Eco2026!")).token
        token = Jwt.tamperRole(token!!, Role.MANAGER)
        assertFalse(Jwt.verify(token!!, "any"))
        assertTrue(expectError { api.adminReport() } is AppError.Unauthorized)

        token = api.login(LoginRequest("olena", "Eco2026!")).token
        DemoClock.travel(20)
        assertTrue(Jwt.decode(token!!)!!.isExpired(DemoClock.nowSec()))
        assertTrue(expectError { api.profile() } is AppError.Unauthorized)
    }

    @Test fun retryRecoversFromTransientButNotFrom500() = runTest {
        val api = client.create<ReadingApi>()
        val prev = client.create<HousingApi>().apartments(3).first { it.number == 81 }.meter!!.lastReading
        server.enqueueFault(Fault.Http(503), times = 2)
        var attempts = 0
        val ack = retrying(RetryPolicy(3, 10)) { attempts = it; api.submit(ReadingRequest(81, prev + 300)) }
        assertEquals(3, attempts)
        assertTrue(ack.consumed > 0)

        server.enqueueFault(Fault.Http(500))
        attempts = 0
        try {
            retrying(RetryPolicy(3, 10)) { attempts = it; api.submit(ReadingRequest(82, 99_999.0)) }
            fail()
        } catch (e: AppErrorException) {
            assertEquals(500, e.error.code)
        }
        assertEquals(1, attempts)
    }

    @Test fun errorMappingForOfflineTimeoutAndBrokenJson() = runTest {
        val api = client.create<ComplexApi>()
        server.offline = true
        assertEquals(AppError.NoInternet, expectError { api.complex() })
        server.offline = false
        server.enqueueFault(Fault.Timeout)
        assertEquals(AppError.Timeout, expectError { api.complex() })
        server.enqueueFault(Fault.MalformedJson)
        val parsing = try { api.complex(); null } catch (e: Exception) { e }
        assertTrue("$parsing → ${parsing?.let(ErrorMapper::map)}", ErrorMapper.map(parsing!!) is AppError.Parsing)
    }

    @Test fun readingsValidationAndConflict() = runTest {
        val api = client.create<ReadingApi>()
        assertTrue(expectError { api.submit(ReadingRequest(42, 1.0)) } is AppError.Validation)
        assertTrue(expectError { api.submit(ReadingRequest(999, 1.0)) } is AppError.NotFound)
        api.submit(ReadingRequest(42, 12_500.0))
        assertTrue(expectError { api.submit(ReadingRequest(42, 20_000.0)) } is AppError.Conflict)
    }

    @Test fun auditAndForecastBusinessLogic() = runTest {
        val devices = listOf(
            Device(1, 1, "LED", DeviceCategory.LIGHTING, 1.0, 10.0, 1),
            Device(2, 2, "Ліфт", DeviceCategory.LIFTS, 10.0, 5.0, 1),
        )
        val report = DeviceAudit.report(devices, 4.0)
        assertEquals(1800.0, report.totalMonthlyKwh, 0.01)       // (10 + 50) × 30
        assertEquals((300 * 0.6 + 1500 * 0.25) * 4, report.totalSavingUah, 0.01)
        assertEquals(DeviceCategory.LIFTS, report.categories.first().category)

        val api = client.create<HousingApi>()
        val tariff = api.tariff()
        val summaries = api.sections().flatMap { api.apartments(it.id) }.map { HousingAnalytics.summarize(it, tariff) }
        val f = HousingAnalytics.forecast(api.forecast(7), summaries, 150.0, tariff)
        assertEquals(7, f.days.size)
        assertTrue(f.days.all { it.gridKwh <= it.consumptionKwh && it.solarKwh > 0 })
    }

    @Test fun fileLoggerPersistsEntries() {
        val file = File.createTempFile("errors", ".log").also { it.delete() }
        val logger = FileErrorLogger(file)
        logger.log(ErrorEntry(1_000, "POST /api/readings", "Server", 503, "Сервіс\tнедоступний", 2))
        logger.log(ErrorEntry(2_000, "GET /api/tariff", "Timeout", null, "таймаут"))
        val entries = FileErrorLogger(file).entries()
        assertEquals(2, entries.size)
        assertEquals("Timeout", entries.first().kind)
        assertEquals(503, entries.last().code)
        assertNotNull(entries.last().format())
        logger.clear()
        assertTrue(logger.entries().isEmpty())
    }
}
