package ua.kpi.energyhousing.core

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.energyhousing.core.geo.ComplexObjects
import ua.kpi.energyhousing.core.geo.Geo
import ua.kpi.energyhousing.core.geo.LatLon
import ua.kpi.energyhousing.core.geo.MockGps
import ua.kpi.energyhousing.core.geo.ObjectFilter
import ua.kpi.energyhousing.core.geo.ObjectQuery
import ua.kpi.energyhousing.core.geo.ObjectStatus
import ua.kpi.energyhousing.core.geo.ObjectType
import ua.kpi.energyhousing.core.geo.SortField
import ua.kpi.energyhousing.core.geo.SortRule
import ua.kpi.energyhousing.core.streams.BatteryModel
import ua.kpi.energyhousing.core.streams.EnergySensors
import ua.kpi.energyhousing.core.streams.SensorException
import ua.kpi.energyhousing.core.streams.toProcessed

/** Модульні тести ПР13–ПР16: потоки (віртуальний час runTest), фільтри і сортування, геометрія. */
@OptIn(ExperimentalCoroutinesApi::class)
class Pr1316CoreTest {
    private val all = ComplexObjects.all

    // ---------- ПР13: Flow ----------
    @Test fun coldFlowRestartsForEachCollector() = runTest {
        val s = EnergySensors(periodMs = 1_000)
        val a = s.meter(5).toList()
        val b = s.meter(5).toList()
        assertEquals(5, a.size)
        assertEquals(a, b)                 // кожен collect генерує дані заново
        assertEquals(10_000, currentTime)  // 2 × 5 × 1 с віртуального часу, без реального очікування
    }

    @Test fun pipelineFiltersNullAndNegative() = runTest {
        val points = EnergySensors().noisyMeter(12).toProcessed(tariff = 4.32, threshold = 55.0).toList()
        assertTrue(points.none { it.tick % 4 == 0 || it.tick == 6 })
        assertEquals(12 - 3 - 1, points.size)
        val p = points.first()
        assertEquals(p.kw * 5 / 60, p.kwh, 0.01)
    }

    @Test fun catchKeepsReceivedValues() = runTest {
        val got = mutableListOf<Int>()
        var error: Throwable? = null
        EnergySensors().noisyMeter(14, failAt = 9).catch { error = it }.collect { got += it.tick }
        assertEquals((1..8).toList(), got)
        assertTrue(error is SensorException)
    }

    @Test fun hotSharedFlowReplaysLastValue() = runTest {
        val hot = MutableSharedFlow<Int>(replay = 1)
        hot.emit(1); hot.emit(2)
        val late = mutableListOf<Int>()
        val job = launch { hot.take(2).toList(late) }
        testScheduler.runCurrent()
        hot.emit(3)
        job.join()
        assertEquals(listOf(2, 3), late)    // пізній підписник отримав лише останнє значення
    }

    @Test fun batteryChargesOnSurplusAndBalances() {
        val b1 = BatteryModel.step(null, 1, solar = 90.0, consumption = 40.0)
        assertEquals(50.0, b1.batteryKw, 0.01)
        assertEquals(0.0, b1.gridKw, 0.01)
        assertTrue(b1.batterySoc > 50.0)
        val b2 = BatteryModel.step(b1, 2, solar = 0.0, consumption = 150.0)
        assertEquals(-100.0, b2.batteryKw, 0.01)   // розряд обмежено 100 кВт
        assertEquals(50.0, b2.gridKw, 0.01)        // решту бере мережа
    }

    // ---------- ПР14–ПР15: фільтри і сортування ----------
    @Test fun searchIsCaseInsensitiveAndMatchesType() {
        assertEquals(3, ObjectQuery.apply(all, ObjectFilter(query = "сес даху"), emptyList()).size)
        assertEquals(setOf(9, 10), ObjectQuery.apply(all, ObjectFilter(query = "EV"), emptyList()).map { it.id }.toSet())
    }

    @Test fun combinedFiltersIntersect() {
        val f = ObjectFilter(types = setOf(ObjectType.SOLAR, ObjectType.HEAT_PUMP, ObjectType.EV_CHARGER), statuses = setOf(ObjectStatus.WORKING))
        assertEquals(listOf(1, 2, 6, 9), ObjectQuery.apply(all, f, listOf(SortRule(SortField.NAME))).map { it.id }.sorted())
        assertEquals(2, f.activeCount)
        val power = ObjectFilter(minPowerKw = 50.0, maxPowerKw = 100.0)
        assertTrue(ObjectQuery.apply(all, power, emptyList()).all { it.powerKw in 50.0..100.0 })
        val sel = ObjectFilter(onlySelected = true, selectedIds = setOf(3, 7))
        assertEquals(setOf(3, 7), ObjectQuery.apply(all, sel, emptyList()).map { it.id }.toSet())
    }

    @Test fun multiLevelSort() {
        val r = ObjectQuery.apply(all, ObjectFilter(), listOf(SortRule(SortField.TYPE), SortRule(SortField.POWER, descending = true)))
        val heatPoints = r.filter { it.type == ObjectType.HEAT_POINT }
        assertEquals(listOf(350.0, 280.0), heatPoints.map { it.powerKw })
        val types = r.map { it.type.title }
        assertEquals(types.sorted(), types)
        assertEquals(7, ObjectQuery.apply(all, ObjectFilter(), listOf(SortRule(SortField.POWER, true))).first().id)
    }

    // ---------- ПР16: геолокація ----------
    @Test fun haversineDistance() {
        // 0,001° широти ≈ 111 м
        assertEquals(111.2, Geo.distanceM(LatLon(50.0, 30.0), LatLon(50.001, 30.0)), 0.5)
        assertEquals("пн", Geo.direction(Geo.bearingDeg(LatLon(50.0, 30.0), LatLon(50.001, 30.0))))
        assertEquals("сх", Geo.direction(Geo.bearingDeg(LatLon(50.0, 30.0), LatLon(50.0, 30.001))))
        assertEquals("1.2 км", Geo.formatDistance(1234.0))
    }

    @Test fun sortByDistanceFromUser() {
        val user = ComplexObjects.byId(9).location
        val r = ObjectQuery.apply(all, ObjectFilter(), listOf(SortRule(SortField.DISTANCE)), user)
        assertEquals(9, r.first().id)
        val d = r.map { Geo.distanceM(user, it.location) }
        assertEquals(d.sorted(), d)
    }

    @Test fun mockGpsEmitsRouteWithInterval() = runTest {
        val fixes = MockGps.track(intervalMs = 2_000).take(3).toList()
        assertEquals(MockGps.route.take(3), fixes.map { it.point })
        assertEquals(4_000, currentTime)
    }
}
