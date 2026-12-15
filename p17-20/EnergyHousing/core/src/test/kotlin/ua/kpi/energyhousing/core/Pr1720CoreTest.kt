package ua.kpi.energyhousing.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.energyhousing.core.charts.ChartInterval
import ua.kpi.energyhousing.core.charts.ChartStats
import ua.kpi.energyhousing.core.charts.EnergyDataGenerator
import ua.kpi.energyhousing.core.charts.movingAverage
import ua.kpi.energyhousing.core.charts.nearestIndex
import ua.kpi.energyhousing.core.charts.niceStep
import ua.kpi.energyhousing.core.charts.zoomWindow
import ua.kpi.energyhousing.core.notify.AlertBook
import ua.kpi.energyhousing.core.notify.AlertChange
import ua.kpi.energyhousing.core.notify.AlertStatus
import ua.kpi.energyhousing.core.notify.MockPushServer
import ua.kpi.energyhousing.core.notify.NotificationCategory
import ua.kpi.energyhousing.core.notify.NotificationPlanner
import ua.kpi.energyhousing.core.notify.PushParser
import ua.kpi.energyhousing.core.sensors.ComplementaryFilter
import ua.kpi.energyhousing.core.sensors.GRAVITY
import ua.kpi.energyhousing.core.sensors.LowPassFilter
import ua.kpi.energyhousing.core.sensors.SampleCheck
import ua.kpi.energyhousing.core.sensors.SensorQuery
import ua.kpi.energyhousing.core.sensors.SensorRow
import ua.kpi.energyhousing.core.sensors.SensorSample
import ua.kpi.energyhousing.core.sensors.SensorSimulator
import ua.kpi.energyhousing.core.sensors.SensorSort
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.core.sensors.SensorValidator
import ua.kpi.energyhousing.core.sensors.ThresholdRule
import ua.kpi.energyhousing.core.sensors.ThresholdStatus
import ua.kpi.energyhousing.core.sensors.TiltMath
import ua.kpi.energyhousing.core.sensors.threePhasePowerKw

/** Тести логіки ПР17–ПР20: датчики, пороги, тривоги, push, дані графіків, нахил. */
class Pr1720CoreTest {

    private fun s(type: SensorType, vararg v: Float, t: Long = 0) = SensorSample(type, v.toList(), t)

    // ---------- ПР17 ----------
    @Test fun validatorAcceptsNormalValues() {
        assertEquals(SampleCheck.Valid, SensorValidator.check(s(SensorType.LIGHT, 120f)))
        assertEquals(SampleCheck.Valid, SensorValidator.check(s(SensorType.ACCELEROMETER, 0.1f, 0.2f, 9.8f)))
    }

    @Test fun validatorRejectsBadValues() {
        assertTrue(SensorValidator.check(s(SensorType.LIGHT, Float.NaN)) is SampleCheck.Invalid)
        assertTrue(SensorValidator.check(s(SensorType.LIGHT, -5f)) is SampleCheck.Invalid)
        assertTrue(SensorValidator.check(s(SensorType.ACCELEROMETER, 1f)) is SampleCheck.Invalid)
        assertTrue(SensorValidator.check(s(SensorType.VOLTAGE, 230f, t = 5), previousTimestamp = 10) is SampleCheck.Invalid)
    }

    @Test fun magnitudeOfVector() {
        assertEquals(5f, s(SensorType.ACCELEROMETER, 3f, 4f, 0f).value, 1e-4f)
    }

    @Test fun lowPassSmoothsSpike() {
        val f = LowPassFilter(0.25f)
        f.apply(listOf(100f))
        val out = f.apply(listOf(200f))[0]
        assertEquals(125f, out, 1e-4f)
    }

    @Test fun thresholdStatus() {
        val r = ThresholdRule(SensorType.VOLTAGE, 207f, 253f)
        assertEquals(ThresholdStatus.NORMAL, r.status(230f))
        assertEquals(ThresholdStatus.HIGH, r.status(258f))
        assertEquals(ThresholdStatus.LOW, r.status(200f))
    }

    @Test fun queryFiltersAndSorts() {
        val rows = listOf(
            SensorRow(s(SensorType.LIGHT, 30f, t = 1), ThresholdStatus.LOW),
            SensorRow(s(SensorType.VOLTAGE, 231f, t = 2), ThresholdStatus.NORMAL),
            SensorRow(s(SensorType.VOLTAGE, 258f, t = 3), ThresholdStatus.HIGH),
        )
        assertEquals(listOf(258f, 30f), SensorQuery(onlyAlerts = true, sort = SensorSort.VALUE_DESC).apply(rows).map { it.sample.value })
        assertEquals(2, SensorQuery(types = setOf(SensorType.VOLTAGE)).apply(rows).size)
        assertEquals(listOf(231f), SensorQuery(minValue = 100f, maxValue = 240f).apply(rows).map { it.sample.value })
        assertEquals(3L, SensorQuery().apply(rows).first().sample.timestampMs)
    }

    @Test fun simulatorScenarioIsDeterministicAndValid() {
        val sim = SensorSimulator()
        SensorType.entries.forEach { t -> (0 until 50).forEach { assertEquals(SampleCheck.Valid, SensorValidator.check(sim.sample(t, it))) } }
        assertTrue(sim.sample(SensorType.VOLTAGE, 8).value > 253f)
        assertTrue(sim.sample(SensorType.TEMPERATURE, 12).value > 45f)
        assertEquals(sim.sample(SensorType.LIGHT, 3), SensorSimulator().sample(SensorType.LIGHT, 3))
    }

    @Test fun threePhasePower() {
        assertEquals(118.0f, threePhasePowerKw(230f, 180f), 0.1f)
    }

    // ---------- ПР18 ----------
    @Test fun plannerFiltersByCategory() {
        val enabled = setOf(NotificationCategory.TEMPERATURE, NotificationCategory.REMINDER)
        val result = NotificationPlanner.filter(NotificationPlanner.demoSeries(), enabled)
        assertEquals(2, result.size)
        assertTrue(result.all { it.category in enabled })
    }

    @Test fun alertLifecycle() {
        val rule = ThresholdRule(SensorType.TEMPERATURE, max = 45f)
        var book = AlertBook()
        val (b1, c1) = book.onSample(s(SensorType.TEMPERATURE, 46f), rule, 0); book = b1
        assertTrue(c1 is AlertChange.Raised)
        val id = (c1 as AlertChange.Raised).alert.id
        val (b2, c2) = book.onSample(s(SensorType.TEMPERATURE, 47f), rule, 1); book = b2
        assertTrue(c2 is AlertChange.Updated)
        book = book.acknowledge(id, "сповіщення")
        assertEquals(AlertStatus.ACKNOWLEDGED, book.byId(id)!!.status)
        val (b3, c3) = book.onSample(s(SensorType.TEMPERATURE, 48f), rule, 2); book = b3
        assertTrue("підтверджена тривога не піднімається знову", c3 is AlertChange.Updated)
        val (b4, c4) = book.onSample(s(SensorType.TEMPERATURE, 40f), rule, 3); book = b4
        assertTrue(c4 is AlertChange.Resolved)
        val (_, c5) = book.onSample(s(SensorType.TEMPERATURE, 50f), rule, 4)
        assertTrue("після нормалізації – нова тривога", c5 is AlertChange.Raised)
    }

    @Test fun snoozedAlertReturnsAfterTimeout() {
        val rule = ThresholdRule(SensorType.VOLTAGE, 207f, 253f)
        var (book, c) = AlertBook().onSample(s(SensorType.VOLTAGE, 258f), rule, 0)
        val id = (c as AlertChange.Raised).alert.id
        book = book.snooze(id, untilMs = 10_000, via = "UI")
        assertTrue(book.onSample(s(SensorType.VOLTAGE, 259f), rule, 5_000).second is AlertChange.Updated)
        assertTrue(book.onSample(s(SensorType.VOLTAGE, 259f), rule, 10_000).second is AlertChange.Raised)
    }

    @Test fun pushRoundTrip() {
        val json = MockPushServer().compose("Тест", "Тіло", NotificationCategory.VOLTAGE, mapOf("k" to "v"))
        val msg = PushParser.parse(json).getOrThrow()
        assertEquals("Тест", msg.title)
        assertEquals(NotificationCategory.VOLTAGE, msg.category)
        assertEquals("v", msg.data["k"])
        assertTrue(PushParser.parse("""{"message":{"notification":{"title":""}}}""").isFailure)
        assertTrue(PushParser.parse("not json").isFailure)
    }

    // ---------- ПР19 ----------
    @Test fun seriesHaveExpectedSize() {
        ChartInterval.entries.forEach { assertEquals(it.points, EnergyDataGenerator.series(it).size) }
    }

    @Test fun dailyProfileHasEveningPeak() {
        val stats = ChartStats.of(EnergyDataGenerator.day().map { it.value })
        assertTrue(stats.peakIndex in 18..21)
        assertTrue(stats.minIndex in 0..5 || stats.minIndex in 22..23)
        assertEquals(stats.total / 24, stats.average, 1e-9)
    }

    @Test fun movingAverageAndZoom() {
        assertEquals(listOf(1.0, 1.5, 2.5), movingAverage(listOf(1.0, 2.0, 3.0), 2))
        assertEquals(0 until 30, zoomWindow(30, 1f))
        assertEquals(10 until 25, zoomWindow(30, 2f, offset = 10))
        assertEquals(15 until 30, zoomWindow(30, 2f, offset = 99))
    }

    @Test fun tooltipHitTestAndNiceStep() {
        assertEquals(0, nearestIndex(5f, 700f, 7))
        assertEquals(6, nearestIndex(699f, 700f, 7))
        assertEquals(50.0, niceStep(230.0), 1e-9)
        assertEquals(5000.0, niceStep(21_350.0), 1e-9)
    }

    // ---------- ПР20 ----------
    @Test fun tiltFromGravity() {
        val flat = TiltMath.fromAccelerometer(0f, 0f, GRAVITY)
        assertEquals(0f, flat.tilt, 0.01f)
        val t = TiltMath.fromAccelerometer(0f, GRAVITY * 0.5736f, GRAVITY * 0.8192f) // 35°
        assertEquals(35f, t.tilt, 0.1f)
        assertEquals(35f, t.roll, 0.1f)
        assertEquals(0f, TiltMath.panelLossPct(37f), 1e-4f)
        assertTrue(TiltMath.panelLossPct(10f) > 15f)
    }

    @Test fun bubbleAndHeading() {
        val (x, y) = TiltMath.bubbleOffset(GRAVITY, 0f)
        assertEquals(-1f, x, 1e-4f); assertEquals(0f, y, 1e-4f)
        assertEquals(0f, TiltMath.heading(0f, 30f), 0.01f)
        assertEquals("Сх", TiltMath.compassPoint(90f))
        assertEquals("Пн", TiltMath.compassPoint(350f))
    }

    @Test fun complementaryFilterConverges() {
        val f = ComplementaryFilter(0.9f)
        f.update(10f, 0f, 0.1f)
        repeat(100) { f.update(20f, 0f, 0.1f) }
        assertEquals(20f, f.angle, 0.1f)
    }

    @Test fun noRuleNoAlert() {
        val (_, c) = AlertBook().onSample(s(SensorType.LIGHT, 1f), null, 0)
        assertTrue(c is AlertChange.None)
        assertNull(AlertBook().byId(1))
    }
}
