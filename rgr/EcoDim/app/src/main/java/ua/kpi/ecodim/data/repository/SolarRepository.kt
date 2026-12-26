package ua.kpi.ecodim.data.repository

import ua.kpi.ecodim.data.local.EcoDimDatabase
import ua.kpi.ecodim.data.local.WeatherHourEntity
import ua.kpi.ecodim.data.local.toModel
import ua.kpi.ecodim.data.remote.AppError
import ua.kpi.ecodim.data.remote.WeatherApi
import ua.kpi.ecodim.data.remote.apiCall
import ua.kpi.ecodim.data.remote.dto.ForecastDto
import ua.kpi.ecodim.domain.AppClock
import ua.kpi.ecodim.domain.KYIV
import ua.kpi.ecodim.domain.SolarPlanner
import ua.kpi.ecodim.domain.WeatherHour
import java.time.LocalDate

enum class ForecastSource { ONLINE, CACHE, TYPICAL }

data class Forecast(val hours: List<WeatherHour>, val source: ForecastSource, val fetchedAt: Long?)

interface SolarRepository {
    /** Погода на добу [date]: сервіс, потім кеш, потім типовий день без прогнозу. */
    suspend fun forecast(date: LocalDate): Forecast
}

class DefaultSolarRepository(private val api: WeatherApi, db: EcoDimDatabase, private val clock: AppClock) : SolarRepository {
    private val dao = db.weather()

    override suspend fun forecast(date: LocalDate): Forecast {
        val from = date.atStartOfDay(KYIV).toInstant().toEpochMilli()
        val to = date.plusDays(1).atStartOfDay(KYIV).toInstant().toEpochMilli()

        val fresh = dao.range(from, to).takeIf { it.isComplete(from, to) && clock.millis() - it.minOf { h -> h.fetchedAt } < MAX_AGE }
        if (fresh != null) return fresh.toForecast(ForecastSource.ONLINE)

        val loaded = apiCall { api.forecast(SolarPlanner.LATITUDE, SolarPlanner.LONGITUDE).toEntities(clock.millis()) }.onSuccess {
            dao.upsertAll(it)
            dao.deleteOlder(from - DAY)
        }
        val stored = dao.range(from, to)
        return if (stored.isComplete(from, to)) stored.toForecast(if (loaded.isSuccess) ForecastSource.ONLINE else ForecastSource.CACHE)
        else Forecast(typicalDay(from, to), ForecastSource.TYPICAL, null)
    }

    private fun List<WeatherHourEntity>.isComplete(from: Long, to: Long) = isNotEmpty() && size.toLong() == (to - from) / HOUR
    private fun List<WeatherHourEntity>.toForecast(source: ForecastSource) = Forecast(map { it.toModel() }, source, minOf { it.fetchedAt })

    /** Середня хмарність узята сталою: це груба оцінка, і екран прямо про це каже. */
    private fun typicalDay(from: Long, to: Long): List<WeatherHour> = (from until to step HOUR).map {
        WeatherHour(it, temperature = 10.0, cloudCover = 60.0, radiation = SolarPlanner.clearSky(it + HOUR / 2) * 0.5)
    }

    private companion object {
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
        const val MAX_AGE = 3 * HOUR
    }
}

/** Open-Meteo віддає середнє опромінення за попередню годину, тому мітка часу зсувається на годину назад. */
internal fun ForecastDto.toEntities(fetchedAt: Long): List<WeatherHourEntity> {
    val h = hourly ?: throw AppError.BadData()
    val time = h.time ?: throw AppError.BadData()
    if (listOf(h.temperature, h.cloudCover, h.radiation).any { it?.size != time.size }) throw AppError.BadData()
    return time.indices.mapNotNull { i ->
        WeatherHourEntity(
            start = time[i] * 1000 - 3_600_000,
            temperature = h.temperature!![i] ?: return@mapNotNull null,
            cloudCover = h.cloudCover!![i] ?: return@mapNotNull null,
            radiation = h.radiation!![i] ?: return@mapNotNull null,
            fetchedAt = fetchedAt,
        )
    }
}
