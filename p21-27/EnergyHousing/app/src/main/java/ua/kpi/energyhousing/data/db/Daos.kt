package ua.kpi.energyhousing.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** DAO базового рівня: вставка та отримання. Flow сам повідомляє про зміни таблиці. */
@Dao
interface EnergyParameterDao {
    @Insert
    suspend fun insert(p: EnergyParameter): Long

    @Query("SELECT * FROM energy_parameters ORDER BY created_at DESC")
    fun observeAll(): Flow<List<EnergyParameter>>

    @Query("DELETE FROM energy_parameters")
    suspend fun clear()
}

/** DAO середнього рівня: повний CRUD і пошук показань. */
@Dao
interface ReadingDao {
    /** Пошук за номером квартири (початок числа) або за місяцем (рядок «2026-10»). */
    @Query(
        """SELECT * FROM readings
           WHERE :q = '' OR CAST(apartment AS TEXT) LIKE :q || '%' OR month LIKE '%' || :q || '%'
           ORDER BY month DESC, apartment ASC"""
    )
    fun search(q: String): Flow<List<ReadingEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(r: ReadingEntity): Long

    @Update
    suspend fun update(r: ReadingEntity)

    @Delete
    suspend fun delete(r: ReadingEntity)

    @Query("SELECT COUNT(*) FROM apartments WHERE number = :n")
    suspend fun apartmentExists(n: Int): Int
}

/** DAO кешу тарифу. */
@Dao
interface TariffDao {
    @Query("SELECT * FROM tariff_cache WHERE id = 1")
    suspend fun get(): TariffCacheEntity?

    @Upsert
    suspend fun save(t: TariffCacheEntity)
}

/**
 * DAO просунутого рівня: багатотаблична структура, транзакції,
 * обчислювані поля, фільтрація та сортування на рівні SQL.
 */
@Dao
abstract class HousingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertSections(s: List<SectionEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertApartments(a: List<ApartmentEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun insertReadings(r: List<ReadingEntity>)

    @Query("SELECT COUNT(*) FROM sections") abstract suspend fun sectionCount(): Int

    /** Початкове наповнення в одній транзакції: або все, або нічого. */
    @Transaction
    open suspend fun seed(sections: List<SectionEntity>, apartments: List<ApartmentEntity>, readings: List<ReadingEntity>) {
        insertSections(sections); insertApartments(apartments); insertReadings(readings)
    }

    /** Секції разом з квартирами (зв'язок один-до-багатьох). @Transaction – щоб два запити Room виконались атомарно. */
    @Transaction
    @Query("SELECT * FROM sections ORDER BY id")
    abstract fun observeSectionsWithApartments(): Flow<List<SectionWithApartments>>

    /**
     * Статистика квартир з обчислюваними полями. Фільтр за секцією (NULL – усі)
     * і сортування задаються параметрами запиту.
     */
    @Query(
        """SELECT a.number, a.area, a.residents, a.section_id, s.name AS section_name,
                  IFNULL(SUM(r.kwh), 0) AS total_kwh,
                  IFNULL(AVG(r.kwh), 0) AS avg_kwh,
                  IFNULL(SUM(r.kwh), 0) / a.area AS kwh_per_m2,
                  COUNT(r.id) AS months
           FROM apartments a
           JOIN sections s ON s.id = a.section_id
           LEFT JOIN readings r ON r.apartment = a.number
           WHERE :sectionId IS NULL OR a.section_id = :sectionId
           GROUP BY a.number
           ORDER BY
             CASE WHEN :sort = 'TOTAL' THEN total_kwh END DESC,
             CASE WHEN :sort = 'PER_M2' THEN kwh_per_m2 END DESC,
             CASE WHEN :sort = 'PER_M2_ASC' THEN kwh_per_m2 END ASC,
             a.number ASC"""
    )
    abstract fun observeApartmentStats(sectionId: Int?, sort: String): Flow<List<ApartmentStatsRow>>

    /** Додати квартиру разом з показаннями атомарно. */
    @Transaction
    open suspend fun addApartmentWithReadings(a: ApartmentEntity, readings: List<ReadingEntity>) {
        insertApartments(listOf(a)); insertReadings(readings)
    }
}

/** ПР9: DAO обладнання – локальне джерело даних. */
@Dao
abstract class DeviceDao {
    @Query("SELECT * FROM devices WHERE (:q = '' OR name LIKE '%' || :q || '%' OR category LIKE '%' || :q || '%') ORDER BY section_id, name")
    abstract fun observe(q: String = ""): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE (:q = '' OR name LIKE '%' || :q || '%' OR category LIKE '%' || :q || '%') ORDER BY section_id, name")
    abstract suspend fun search(q: String = ""): List<DeviceEntity>

    @Query("SELECT * FROM devices WHERE remote_id = :remoteId")
    abstract suspend fun findByRemote(remoteId: Long): DeviceEntity?

    @Insert
    abstract suspend fun insert(device: DeviceEntity): Long

    @Update
    abstract suspend fun update(device: DeviceEntity)

    @Delete
    abstract suspend fun delete(device: DeviceEntity)

    @Query("SELECT COUNT(*) FROM devices")
    abstract suspend fun count(): Int

    /** Синхронізація з сервером в одній транзакції: оновлюємо наявні записи за remoteId, нові додаємо. */
    @Transaction
    open suspend fun upsertRemote(items: List<DeviceEntity>) {
        items.forEach { item ->
            val existing = item.remoteId?.let { findByRemote(it) }
            if (existing == null) insert(item) else update(item.copy(id = existing.id))
        }
    }
}

/** ПР10: DAO кешу відповідей API. */
@Dao
interface ApiCacheDao {
    @Query("SELECT * FROM api_cache WHERE `key` = :key")
    suspend fun get(key: String): ApiCacheEntity?

    @Upsert
    suspend fun put(entry: ApiCacheEntity)

    @Query("DELETE FROM api_cache")
    suspend fun clear()
}
