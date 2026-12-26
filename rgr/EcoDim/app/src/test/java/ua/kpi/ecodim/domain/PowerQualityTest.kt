package ua.kpi.ecodim.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerQualityTest {
    private val normal = Telemetry(0, loadKw = 120.0, solarKw = 30.0, voltage = 230.0, frequency = 50.0, powerFactor = 0.95)

    private fun kinds(t: Telemetry, limit: Double = 180.0) = PowerQuality.check(t, limit).map { it.kind }

    @Test
    fun `phase current follows three-phase power formula`() {
        // 120 000 / (3 · 230 · 0,95) = 183,07 А
        assertEquals(183.07, normal.current, 0.01)
        assertEquals(90.0, normal.gridKw, 1e-9)
    }

    @Test
    fun `current is zero when the line is dead`() {
        assertEquals(0.0, normal.copy(voltage = 0.0).current, 0.0)
    }

    @Test
    fun `values inside limits raise no issues`() {
        assertTrue(kinds(normal).isEmpty())
        assertTrue(kinds(normal.copy(voltage = 207.0, frequency = 50.5, loadKw = 180.0, powerFactor = 0.9)).isEmpty())
    }

    @Test
    fun `each violated limit gives its own issue`() {
        assertEquals(listOf(EventKind.VOLTAGE), kinds(normal.copy(voltage = 206.9)))
        assertEquals(listOf(EventKind.VOLTAGE), kinds(normal.copy(voltage = 253.1)))
        assertEquals(listOf(EventKind.FREQUENCY), kinds(normal.copy(frequency = 49.4)))
        assertEquals(listOf(EventKind.OVERLOAD), kinds(normal.copy(loadKw = 180.1)))
        assertEquals(listOf(EventKind.POWER_FACTOR), kinds(normal.copy(powerFactor = 0.85)))
    }
}
