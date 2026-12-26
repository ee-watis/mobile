package ua.kpi.ecodim.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SolarPlannerTest {
    private val tariff = Tariff(4.32, 2.16)
    private val battery = Battery()

    private fun day(date: LocalDate, radiation: (Int) -> Double): List<WeatherHour> {
        val start = date.atStartOfDay(KYIV)
        return (0..23).map { WeatherHour(start.plusHours(it.toLong()).toInstant().toEpochMilli(), 20.0, 0.0, radiation(it)) }
    }

    private val summer = day(LocalDate.of(2026, 6, 18)) { h -> if (h in 6..20) 850 * (1 - Math.abs(h - 13) / 8.0) else 0.0 }
    private val dark = day(LocalDate.of(2026, 12, 26)) { 0.0 }

    @Test
    fun `power uses cell temperature correction`() {
        // Tк = 20 + 25/800·800 = 45 °C, 100 · 0,8 · 0,85 · (1 − 0,004·20) = 62,56
        assertEquals(62.56, SolarPlanner.power(100.0, 800.0, 20.0), 0.01)
        assertEquals(0.0, SolarPlanner.power(100.0, 0.0, 20.0), 0.0)
        assertTrue(SolarPlanner.power(100.0, 800.0, 0.0) > SolarPlanner.power(100.0, 800.0, 30.0))
        assertEquals(100.0, SolarPlanner.power(100.0, 1500.0, -20.0), 1e-9)
    }

    @Test
    fun `battery stays inside its limits`() {
        listOf(summer, dark).forEach { weather ->
            val plan = SolarPlanner.plan(weather, 104.0, List(24) { 60.0 }, tariff, battery)
            plan.hours.forEach {
                assertTrue(it.socKwh in 15.999..160.001)
                assertTrue(Math.abs(it.batteryKw) <= battery.maxPowerKw + 1e-9)
            }
        }
    }

    @Test
    fun `energy balance closes every hour`() {
        SolarPlanner.plan(summer, 104.0, List(24) { 40.0 }, tariff).hours.forEach {
            assertEquals(it.loadKw + it.batteryKw, it.solarKw + it.gridKw, 1e-9)
        }
    }

    @Test
    fun `dark day still saves money on night tariff`() {
        val plan = SolarPlanner.plan(dark, 104.0, List(24) { 60.0 }, tariff)
        assertEquals(0.0, plan.generatedKwh, 0.0)
        assertNull(plan.bestStart)
        // у накопичувач іде 144/0,95 кВт·год уночі, увечері повертається 144·0,95
        assertEquals(144 * 0.95 * 4.32 - 144 / 0.95 * 2.16, plan.savedUah, 0.5)
        assertEquals(0.0, plan.selfSufficiency, 1e-9)
    }

    @Test
    fun `best window sits around the sunniest hours`() {
        val plan = SolarPlanner.plan(summer, 104.0, List(24) { 40.0 }, tariff)
        assertEquals(12, plan.bestStart!!.toKyiv().hour)
        assertTrue(plan.selfSufficiency > 0.5)
    }

    @Test
    fun `clear sky is dark at night and stronger in summer`() {
        fun at(m: Int, h: Int) = LocalDate.of(2026, m, 21).atTime(h, 0).atZone(KYIV).toInstant().toEpochMilli()
        assertEquals(0.0, SolarPlanner.clearSky(at(12, 1)), 0.0)
        assertTrue(SolarPlanner.clearSky(at(6, 13)) in 700.0..950.0)
        assertTrue(SolarPlanner.clearSky(at(12, 12)) in 100.0..350.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `load profile must cover the whole day`() {
        SolarPlanner.plan(dark, 100.0, List(12) { 1.0 }, tariff)
    }
}
