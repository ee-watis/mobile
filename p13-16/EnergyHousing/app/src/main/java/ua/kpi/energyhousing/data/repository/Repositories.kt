package ua.kpi.energyhousing.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ua.kpi.energyhousing.core.energy.EnergyCalculator
import ua.kpi.energyhousing.core.housing.SampleData
import ua.kpi.energyhousing.data.db.ApartmentEntity
import ua.kpi.energyhousing.data.db.EcoDimDatabase
import ua.kpi.energyhousing.data.db.EnergyParameter
import ua.kpi.energyhousing.data.db.ReadingEntity
import ua.kpi.energyhousing.data.db.SectionEntity
import ua.kpi.energyhousing.data.db.TariffCacheEntity
import ua.kpi.energyhousing.data.remote.TariffRemoteSource

/** Репозиторій базового рівня: тонкий шар між ViewModel і DAO. */
class EnergyParameterRepository(private val db: EcoDimDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    val parameters: Flow<List<EnergyParameter>> = db.energyParameterDao().observeAll()

    suspend fun add(value: Double) {
        require(value >= 0) { "Показання не може бути від'ємним" }
        db.energyParameterDao().insert(EnergyParameter(name = "Загальний лічильник", value = value, unit = "кВт·год", createdAt = clock()))
    }
}

/** Звідки взято тариф. */
enum class TariffSource(val label: String) { REMOTE("мережа"), CACHE("кеш"), CACHE_OFFLINE("кеш, мережа недоступна"), DEFAULT("типовий") }
data class TariffInfo(val value: Double, val source: TariffSource)

/**
 * Репозиторій тарифу: об'єднує віддалене джерело і локальний кеш у Room.
 * Якщо кеш свіжий (до 1 год) – беремо його, інакше йдемо в мережу;
 * при помилці мережі повертаємо кеш або типове значення.
 */
class TariffRepository(
    private val db: EcoDimDatabase,
    val remote: TariffRemoteSource,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val ttlMs = 60 * 60 * 1000L

    suspend fun current(forceRefresh: Boolean = false): TariffInfo {
        val cached = db.tariffDao().get()
        if (!forceRefresh && cached != null && clock() - cached.fetchedAt < ttlMs) return TariffInfo(cached.value, TariffSource.CACHE)
        return try {
            val v = remote.fetchTariff()
            db.tariffDao().save(TariffCacheEntity(value = v, fetchedAt = clock()))
            TariffInfo(v, TariffSource.REMOTE)
        } catch (e: Exception) {
            cached?.let { TariffInfo(it.value, TariffSource.CACHE_OFFLINE) } ?: TariffInfo(4.32, TariffSource.DEFAULT)
        }
    }
}

/** Репозиторій середнього рівня: CRUD показань + пошук. */
class ReadingRepository(private val db: EcoDimDatabase) {
    fun search(q: String): Flow<List<ReadingEntity>> = db.readingDao().search(q.trim())

    /** Додає або оновлює показання; повертає текст помилки або null. */
    suspend fun save(existing: ReadingEntity?, apartment: Int, month: String, kwh: Double): String? {
        if (db.readingDao().apartmentExists(apartment) == 0) return "Квартири №$apartment немає в базі"
        if (!Regex("""\d{4}-\d{2}""").matches(month)) return "Місяць у форматі РРРР-ММ"
        if (kwh <= 0 || kwh > 5000) return "Показання від 0 до 5000 кВт·год"
        return try {
            if (existing == null) db.readingDao().insert(ReadingEntity(apartment = apartment, month = month, kwh = kwh))
            else db.readingDao().update(existing.copy(apartment = apartment, month = month, kwh = kwh))
            null
        } catch (e: Exception) {
            "Показання кв. $apartment за $month уже є"
        }
    }

    suspend fun delete(r: ReadingEntity) = db.readingDao().delete(r)
}

/** Сортування для статистики квартир. */
enum class StatsSort(val sql: String, val title: String) {
    NUMBER("NUMBER", "№"), TOTAL("TOTAL", "Спожито ↓"), PER_M2("PER_M2", "На м² ↓"), EFFICIENT("PER_M2_ASC", "На м² ↑")
}

/** Доменна модель квартири для UI просунутого рівня. */
data class ApartmentStats(
    val number: Int, val sectionName: String, val area: Double, val residents: Int,
    val totalKwh: Double, val avgKwh: Double, val kwhPerM2: Double, val energyClass: Char, val cost: Double,
)

/** Зведення по секції. */
data class SectionSummary(val id: Int, val name: String, val apartments: Int, val totalKwh: Double, val avgPerApartment: Double)

/**
 * Репозиторій просунутого рівня: агрегує Room (секції, квартири, показання)
 * і тариф (мережа + кеш), обчислює енергоклас і вартість, кешує результат
 * обчислень у пам'яті для однакових параметрів фільтра.
 */
class HousingRepository(private val db: EcoDimDatabase, private val tariffs: TariffRepository) {
    private val seedMutex = Mutex()
    private val classCache = HashMap<Pair<Int, Double>, Char>()

    /** Наповнює базу демо-даними один раз (у транзакції). */
    suspend fun ensureSeeded() = seedMutex.withLock {
        val dao = db.housingDao()
        if (dao.sectionCount() > 0) return@withLock
        dao.seed(
            SampleData.sections.map { SectionEntity(it.id, it.name, it.floors, it.solarKwp) },
            SampleData.apartments.map { ApartmentEntity(it.number, it.sectionId, it.areaM2, it.residents) },
            SampleData.readings.map { ReadingEntity(apartment = it.apartment, month = it.month, kwh = it.kwh) },
        )
    }

    suspend fun tariff(force: Boolean = false) = tariffs.current(force)

    fun sections(): Flow<List<SectionSummary>> = db.housingDao().observeSectionsWithApartments().map { list ->
        list.map { swa -> SectionSummary(swa.section.id, swa.section.name, swa.apartments.size, 0.0, 0.0) }
    }

    /** Статистика з фільтром і сортуванням + бізнес-логіка (клас, вартість). */
    fun stats(sectionId: Int?, sort: StatsSort, tariff: Double): Flow<List<ApartmentStats>> =
        db.housingDao().observeApartmentStats(sectionId, sort.sql).map { rows ->
            rows.map { r ->
                val annualPerM2 = if (r.months == 0) 0.0 else r.kwhPerM2 * 12 / r.months
                val cls = classCache.getOrPut(r.number to annualPerM2) { EnergyCalculator.energyClassFor(annualPerM2) }
                ApartmentStats(r.number, r.sectionName, r.area, r.residents, r.totalKwh, r.avgKwh, r.kwhPerM2, cls, r.totalKwh * tariff)
            }
        }

    /** Зведення по секціях, обчислене зі статистики квартир. */
    fun summarize(stats: List<ApartmentStats>): List<SectionSummary> =
        stats.groupBy { it.sectionName }.map { (name, l) ->
            SectionSummary(0, name, l.size, l.sumOf { it.totalKwh }, l.sumOf { it.totalKwh } / l.size)
        }.sortedBy { it.name }
}
