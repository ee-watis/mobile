package ua.kpi.ecodim.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ua.kpi.ecodim.TestContainer
import ua.kpi.ecodim.domain.DeviceChange
import ua.kpi.ecodim.domain.EventKind

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MonitoringRepositoryTest {
    private val app = TestContainer()
    private val repo = app.monitoring

    @After fun close() = app.db.close()

    @Test
    fun `first poll loads a day of history and the current value`() = runTest {
        assertNull(repo.latest.first())
        repo.poll().getOrThrow()
        assertEquals(app.clock.now, repo.latest.first()!!.timestamp)
        assertTrue(repo.lastDay().first().size in 95..98)
        val profile = repo.hourlyProfile()
        assertEquals(24, profile.size)
        assertTrue("вечір навантажений більше за ніч", profile[19] > profile[3])
    }

    @Test
    fun `voltage dip opens one event and closes it after recovery`() = runTest {
        app.settings.setLimit(300.0)
        app.faults.voltageDip = true
        repeat(3) { repo.poll().getOrThrow(); app.clock.plus(2_000) }
        val open = repo.events(10).first().single()
        assertEquals(EventKind.VOLTAGE, open.kind)
        assertNull(open.endedAt)

        app.faults.voltageDip = false
        repo.poll().getOrThrow()
        assertNotNull(repo.events(10).first().single().endedAt)
        repo.clearClosedEvents()
        assertTrue(repo.events(10).first().isEmpty())
    }

    @Test
    fun `failed poll keeps the last saved value`() = runTest {
        repo.poll().getOrThrow()
        val before = repo.latest.first()
        app.faults.offline = true
        app.clock.plus(2_000)
        assertEquals("Немає зв'язку з сервером", repo.poll().exceptionOrNull()?.message)
        assertEquals(before, repo.latest.first())
    }

    @Test
    fun `switching a device off lowers the total load`() = runTest {
        app.devices.refresh().getOrThrow()
        repo.poll().getOrThrow()
        val before = repo.latest.first()!!.loadKw
        val heat = app.devices.devices.first().first { it.id == 1 }
        app.devices.apply(DeviceChange(heat, isOn = false, level = heat.level)).getOrThrow()
        app.clock.plus(2_000)
        repo.poll().getOrThrow()
        assertEquals(22.4, before - repo.latest.first()!!.loadKw, 6.0)
    }
}
