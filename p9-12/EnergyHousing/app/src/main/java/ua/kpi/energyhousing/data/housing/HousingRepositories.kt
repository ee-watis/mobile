package ua.kpi.energyhousing.data.housing

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ua.kpi.energyhousing.core.analytics.ApartmentSummary
import ua.kpi.energyhousing.core.analytics.DtoValidator
import ua.kpi.energyhousing.core.analytics.ForecastSummary
import ua.kpi.energyhousing.core.analytics.HousingAnalytics
import ua.kpi.energyhousing.core.analytics.SectionStats
import ua.kpi.energyhousing.core.net.api.HousingApi
import ua.kpi.energyhousing.core.net.dto.ApartmentDto
import ua.kpi.energyhousing.core.net.dto.SectionDto
import ua.kpi.energyhousing.core.net.dto.TariffDto
import ua.kpi.energyhousing.core.net.dto.WeatherDayDto
import ua.kpi.energyhousing.core.net.error.AppError
import ua.kpi.energyhousing.core.net.error.AppErrorException
import ua.kpi.energyhousing.core.net.error.ErrorMapper
import ua.kpi.energyhousing.core.net.error.RetryPolicy
import ua.kpi.energyhousing.core.net.error.retrying
import ua.kpi.energyhousing.data.db.ApiCacheDao
import ua.kpi.energyhousing.data.db.ApiCacheEntity
import ua.kpi.energyhousing.data.network.NetworkStatus

/** Дані середнього рівня ПР10: результати трьох ендпоінтів, зведені разом. */
data class HousingSnapshot(
    val sections: List<SectionDto>,
    val apartments: List<ApartmentSummary>,
    val tariff: TariffDto,
    val fromCache: Boolean,
    val skipped: Int,
)

/**
 * ПР10, середній рівень: Repository над кількома REST-ендпоінтами з кешем у пам'яті.
 * Кеш (TTL 60 с) зменшує кількість запитів: повторне відкриття екрана або зміна
 * фільтра не викликають мережу, доки дані «свіжі».
 */
class HousingRestRepository(
    private val api: HousingApi,
    private val ttlMs: Long = 60_000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var cached: Pair<Long, HousingSnapshot>? = null
    private val mutex = Mutex()

    suspend fun load(force: Boolean = false): HousingSnapshot = mutex.withLock {
        cached?.takeIf { !force && clock() - it.first < ttlMs }?.let { return it.second.copy(fromCache = true) }
        val sections = api.sections()
        val tariff = api.tariff()
        // Вкладені JSON: кожна квартира містить об'єкт meter і масив monthly
        val raw = sections.flatMap { api.apartments(it.id) }
        val valid = raw.filter(DtoValidator::isValid)
        val snapshot = HousingSnapshot(sections, valid.map { HousingAnalytics.summarize(it, tariff) }, tariff, false, raw.size - valid.size)
        cached = clock() to snapshot
        snapshot
    }
}

/** Повний набір даних просунутого рівня. */
data class DashboardData(
    val sections: List<SectionStats>,
    val apartments: List<ApartmentSummary>,
    val forecast: ForecastSummary,
    val tariff: TariffDto,
    val offline: Boolean,
    val cachedAt: Long?,
)

/**
 * ПР10, просунутий рівень: асинхронна робота з кількома джерелами.
 *
 * Архітектура: ViewModel → цей Repository → (Retrofit + Gson) або (Room api_cache).
 *  - Незалежні запити (секції, тариф, прогноз) виконуються паралельно через async/awaitAll,
 *    квартири всіх секцій – теж паралельно;
 *  - кожен запит обгорнуто retrying(): тимчасові збої (503, таймаут) повторюються з паузою 0,5 → 1 → 2 с;
 *  - після успіху «сирий» JSON зберігається в Room, тому без мережі показуємо останні дані (офлайн-режим);
 *  - Gson використовується двічі: Retrofit-конвертером для відповіді і вручну для кешу.
 */
class OfflineHousingRepository(
    private val api: HousingApi,
    private val cacheDao: ApiCacheDao,
    private val network: NetworkStatus,
    private val gson: Gson = Gson(),
    private val retryPolicy: RetryPolicy = RetryPolicy(maxAttempts = 3, initialDelayMs = 500),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Повідомлення про повторні спроби – ViewModel показує їх у UI. */
    var onRetry: (String) -> Unit = {}

    suspend fun load(days: Int = 7): DashboardData {
        if (!network.isOnline()) return fromCache(days) ?: throw AppErrorException(AppError.NoInternet)
        return try {
            fromNetwork(days)
        } catch (e: Exception) {
            val error = ErrorMapper.map(e)
            fromCache(days) ?: throw AppErrorException(error)
        }
    }

    private suspend fun fromNetwork(days: Int): DashboardData = coroutineScope {
        val sectionsJob = async { call("sections") { api.sections() } }
        val tariffJob = async { call("tariff") { api.tariff() } }
        val forecastJob = async { call("forecast") { api.forecast(days) } }
        val sections = sectionsJob.await()
        val apartments = sections.map { s -> async { call("apartments ${s.name}") { api.apartments(s.id) } } }.awaitAll().flatten()
        val tariff = tariffJob.await()
        val weather = forecastJob.await()

        // Зберігаємо в Room для офлайн-доступу
        val now = clock()
        cacheDao.put(ApiCacheEntity(KEY_SECTIONS, gson.toJson(sections), now))
        cacheDao.put(ApiCacheEntity(KEY_APARTMENTS, gson.toJson(apartments), now))
        cacheDao.put(ApiCacheEntity(KEY_TARIFF, gson.toJson(tariff), now))
        cacheDao.put(ApiCacheEntity(KEY_FORECAST, gson.toJson(weather), now))
        build(sections, apartments, tariff, weather, offline = false, cachedAt = null)
    }

    private suspend fun fromCache(days: Int): DashboardData? {
        val s = cacheDao.get(KEY_SECTIONS) ?: return null
        val a = cacheDao.get(KEY_APARTMENTS) ?: return null
        val t = cacheDao.get(KEY_TARIFF) ?: return null
        val f = cacheDao.get(KEY_FORECAST) ?: return null
        val sections: List<SectionDto> = gson.fromJson(s.json, object : TypeToken<List<SectionDto>>() {}.type)
        val apartments: List<ApartmentDto> = gson.fromJson(a.json, object : TypeToken<List<ApartmentDto>>() {}.type)
        val weather: List<WeatherDayDto> = gson.fromJson(f.json, object : TypeToken<List<WeatherDayDto>>() {}.type)
        return build(sections, apartments, gson.fromJson(t.json, TariffDto::class.java), weather.take(days), offline = true, cachedAt = s.fetchedAt)
    }

    private fun build(sections: List<SectionDto>, raw: List<ApartmentDto>, tariff: TariffDto, weather: List<WeatherDayDto>, offline: Boolean, cachedAt: Long?): DashboardData {
        val apartments = raw.filter(DtoValidator::isValid).map { HousingAnalytics.summarize(it, tariff) }
        val stats = sections.map { HousingAnalytics.sectionStats(it, apartments) }
        val forecast = HousingAnalytics.forecast(weather, apartments, sections.sumOf { it.solarKwp }, tariff)
        return DashboardData(stats, apartments, forecast, tariff, offline, cachedAt)
    }

    private suspend fun <T> call(name: String, block: suspend () -> T): T =
        retrying(retryPolicy, onRetry = { attempt, error, wait -> onRetry("$name: ${error.kind}, спроба ${attempt + 1} через ${wait} мс") }) { block() }

    companion object {
        const val KEY_SECTIONS = "GET /api/sections"
        const val KEY_APARTMENTS = "GET /api/sections/*/apartments"
        const val KEY_TARIFF = "GET /api/tariff"
        const val KEY_FORECAST = "GET /api/forecast"
    }
}
