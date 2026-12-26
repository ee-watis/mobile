package ua.kpi.ecodim.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import ua.kpi.ecodim.data.local.EcoDimDatabase
import ua.kpi.ecodim.data.local.EventEntity
import ua.kpi.ecodim.data.local.toEntity
import ua.kpi.ecodim.data.local.toModel
import ua.kpi.ecodim.data.remote.ComplexApi
import ua.kpi.ecodim.data.remote.apiCall
import ua.kpi.ecodim.data.remote.dto.TelemetryDto
import ua.kpi.ecodim.data.settings.SettingsRepository
import ua.kpi.ecodim.domain.AppClock
import ua.kpi.ecodim.domain.EnergyEvent
import ua.kpi.ecodim.domain.PowerQuality
import ua.kpi.ecodim.domain.Telemetry
import ua.kpi.ecodim.domain.toKyiv

interface MonitoringRepository {
    val latest: Flow<Telemetry?>
    fun live(windowMs: Long): Flow<List<Telemetry>>
    fun lastDay(): Flow<List<Telemetry>>
    fun events(limit: Int): Flow<List<EnergyEvent>>
    /** Один такт опитування: запит, запис у базу, оновлення журналу подій. */
    suspend fun poll(): Result<Unit>
    suspend fun hourlyProfile(): List<Double>
    suspend fun clearClosedEvents()
}

class DefaultMonitoringRepository(
    private val api: ComplexApi,
    db: EcoDimDatabase,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) : MonitoringRepository {
    private val readings = db.energyReadings()
    private val events = db.events()

    override val latest: Flow<Telemetry?> = readings.observeLatest().map { it?.toModel() }

    override fun live(windowMs: Long) = readings.observeWindow(windowMs).map { l -> l.map { it.toModel() } }

    override fun lastDay(): Flow<List<Telemetry>> =
        readings.observeAverages(clock.millis() - DAY, QUARTER).map { l -> l.map { it.toModel() } }

    override fun events(limit: Int) = events.observe(limit).map { l -> l.map { it.toModel() } }

    override suspend fun poll(): Result<Unit> = apiCall {
        val last = readings.lastTimestamp()
        if (last == null || clock.millis() - last > QUARTER) {
            readings.insertAll(api.history(24).map { it.toModel().toEntity() })
            readings.deleteOlder(clock.millis() - 2 * DAY)
        }
        val now = api.telemetry().toModel()
        readings.insertAll(listOf(now.toEntity()))
        updateEvents(now)
    }

    /** Подія відкривається з першим відхиленням і закривається, коли показник повертається в норму. */
    private suspend fun updateEvents(t: Telemetry) {
        val issues = PowerQuality.check(t, settings.settings.first().limitKw)
        val open = events.open()
        open.filter { e -> issues.none { it.kind == e.kind } }.forEach { events.close(it.id, t.timestamp) }
        issues.filter { i -> open.none { it.kind == i.kind } }
            .forEach { events.insert(EventEntity(kind = it.kind, message = it.message, startedAt = t.timestamp)) }
    }

    override suspend fun hourlyProfile(): List<Double> {
        val day = lastDay().first()
        val average = if (day.isEmpty()) DEFAULT_LOAD else day.map { it.loadKw }.average()
        val byHour = day.groupBy({ it.timestamp.toKyiv().hour }, { it.loadKw })
        return List(24) { h -> byHour[h]?.average() ?: average }
    }

    override suspend fun clearClosedEvents() = events.deleteClosed()

    private fun TelemetryDto.toModel() = Telemetry(timestamp, loadKw, solarKw, voltage, frequency, powerFactor)

    private companion object {
        const val QUARTER = 15 * 60_000L
        const val DAY = 24 * 3_600_000L
        const val DEFAULT_LOAD = 150.0
    }
}
