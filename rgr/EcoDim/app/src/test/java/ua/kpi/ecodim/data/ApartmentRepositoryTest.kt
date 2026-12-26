package ua.kpi.ecodim.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ua.kpi.ecodim.TestClock
import ua.kpi.ecodim.TestContainer
import ua.kpi.ecodim.data.remote.demo.DemoFaults
import ua.kpi.ecodim.data.remote.demo.DemoServer
import ua.kpi.ecodim.data.remote.Network
import ua.kpi.ecodim.data.remote.ComplexApi
import ua.kpi.ecodim.data.repository.SubmitResult
import ua.kpi.ecodim.domain.Billing
import ua.kpi.ecodim.domain.MeterReading
import java.time.LocalDateTime
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ApartmentRepositoryTest {
    private val app = TestContainer()
    private val repo = app.apartments
    private val december = YearMonth.of(2026, 12)

    @After fun close() = app.db.close()

    private suspend fun next(apartment: Int, extra: Double = 100.0): MeterReading {
        val last = repo.readings(apartment).first().last()
        return MeterReading(apartment, december, last.dayKwh + extra, last.nightKwh + 30, synced = false)
    }

    @Test
    fun `refresh stores the whole complex with a year of history`() = runTest {
        assertTrue(repo.refresh().isSuccess)
        assertEquals(3, repo.sections.first().size)
        assertEquals(120, repo.apartments.first().size)
        val usage = Billing.usage(repo.readings(12).first())
        assertEquals(12, usage.size)
        assertTrue(usage.all { it.dayKwh > 0 && it.nightKwh > 0 })
    }

    @Test
    fun `reading sent online is marked as synced`() = runTest {
        repo.refresh()
        assertEquals(SubmitResult.SENT, repo.submit(next(12)).getOrThrow())
        assertTrue(repo.readings(12).first().last().synced)
    }

    @Test
    fun `offline reading waits and goes out with the next refresh`() = runTest {
        repo.refresh()
        val reading = next(12)
        app.faults.offline = true
        assertEquals(SubmitResult.SAVED_OFFLINE, repo.submit(reading).getOrThrow())
        assertFalse(repo.readings(12).first().last().synced)
        assertTrue(repo.refresh().isFailure)

        app.faults.offline = false
        assertTrue(repo.refresh().isSuccess)
        val stored = repo.readings(12).first().last()
        assertTrue(stored.synced)
        assertEquals(reading.dayKwh, stored.dayKwh, 1e-9)
        assertTrue(app.api.readings().any { it.apartment == 12 && it.period == "2026-12" })
    }

    @Test
    fun `server rejection is returned with its explanation`() = runTest {
        repo.refresh()
        val e = repo.submit(next(12, extra = -50.0)).exceptionOrNull()
        assertEquals("Показ менший за попередній", e?.message)
        assertEquals(13, repo.readings(12).first().size)
    }

    @Test
    fun `rejected pending reading does not block synchronisation`() = runTest {
        repo.refresh()
        app.faults.offline = true
        repo.submit(next(12, extra = -50.0))
        app.faults.offline = false
        assertTrue(repo.refresh().isSuccess)
        assertEquals(13, repo.readings(12).first().size)
    }

    @Test
    fun `server keeps submitted readings after restart in the next month`() = runTest {
        repo.refresh()
        repo.submit(next(12)).getOrThrow()
        val later = TestClock(LocalDateTime.of(2027, 1, 5, 10, 0))
        val restarted: ComplexApi = Network.retrofit(Network.COMPLEX_URL, DemoServer(later, DemoFaults(), app.storage, 0)).create(ComplexApi::class.java)
        val own = restarted.readings().filter { it.apartment == 12 }.sortedBy { it.period }
        assertEquals("2026-12", own.last().period)
        assertEquals(own.map { it.dayKwh }.sorted(), own.map { it.dayKwh })
    }
}
