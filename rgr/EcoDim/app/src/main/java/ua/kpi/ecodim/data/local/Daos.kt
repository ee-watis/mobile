package ua.kpi.ecodim.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EnergyReadingDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<EnergyReadingEntity>)

    /** Вікно рахується від останнього запису, тому графік не порожніє, коли зв'язок пропав. */
    @Query("SELECT * FROM energy_readings WHERE timestamp > (SELECT MAX(timestamp) FROM energy_readings) - :windowMs ORDER BY timestamp")
    fun observeWindow(windowMs: Long): Flow<List<EnergyReadingEntity>>

    @Query("SELECT * FROM energy_readings ORDER BY timestamp DESC LIMIT 1")
    fun observeLatest(): Flow<EnergyReadingEntity?>

    @Query("SELECT MAX(timestamp) FROM energy_readings")
    suspend fun lastTimestamp(): Long?

    @Query(
        """SELECT 0 AS id, (timestamp / :stepMs) * :stepMs AS timestamp, AVG(load_kw) AS load_kw, AVG(solar_kw) AS solar_kw,
           AVG(voltage) AS voltage, AVG(frequency) AS frequency, AVG(power_factor) AS power_factor
           FROM energy_readings WHERE timestamp >= :since GROUP BY timestamp / :stepMs ORDER BY 2"""
    )
    fun observeAverages(since: Long, stepMs: Long): Flow<List<EnergyReadingEntity>>

    @Query("DELETE FROM energy_readings WHERE timestamp < :before")
    suspend fun deleteOlder(before: Long)
}

@Dao
interface HousingDao {
    @Upsert suspend fun upsertSections(items: List<SectionEntity>)
    @Upsert suspend fun upsertApartments(items: List<ApartmentEntity>)
    @Upsert suspend fun upsertReadings(items: List<MeterReadingEntity>)
    @Upsert suspend fun upsertReading(item: MeterReadingEntity)

    @Transaction
    suspend fun replaceFromServer(sections: List<SectionEntity>, apartments: List<ApartmentEntity>, readings: List<MeterReadingEntity>) {
        val pending = pendingReadings().map { it.apartment to it.period }.toSet()
        upsertSections(sections)
        upsertApartments(apartments)
        upsertReadings(readings.filter { (it.apartment to it.period) !in pending })
    }

    @Query("SELECT * FROM sections ORDER BY id")
    fun observeSections(): Flow<List<SectionEntity>>

    @Query("SELECT * FROM apartments ORDER BY number")
    fun observeApartments(): Flow<List<ApartmentEntity>>

    @Query("SELECT * FROM meter_readings ORDER BY apartment, period")
    fun observeReadings(): Flow<List<MeterReadingEntity>>

    @Query("SELECT * FROM meter_readings WHERE apartment = :number ORDER BY period")
    fun observeReadings(number: Int): Flow<List<MeterReadingEntity>>

    @Query("SELECT * FROM meter_readings WHERE synced = 0 ORDER BY period")
    suspend fun pendingReadings(): List<MeterReadingEntity>

    @Query("DELETE FROM meter_readings WHERE apartment = :apartment AND period = :period AND synced = 0")
    suspend fun deletePending(apartment: Int, period: String)
}

@Dao
interface DeviceDao {
    @Upsert suspend fun upsertAll(items: List<DeviceEntity>)

    @Query("SELECT * FROM devices ORDER BY category, id")
    fun observeAll(): Flow<List<DeviceEntity>>

    @Query("UPDATE devices SET is_on = :isOn, level = :level WHERE id = :id")
    suspend fun setState(id: Int, isOn: Boolean, level: Int)
}

@Dao
interface WeatherDao {
    @Upsert suspend fun upsertAll(items: List<WeatherHourEntity>)

    @Query("SELECT * FROM weather_hours WHERE start >= :from AND start < :to ORDER BY start")
    suspend fun range(from: Long, to: Long): List<WeatherHourEntity>

    @Query("DELETE FROM weather_hours WHERE start < :before")
    suspend fun deleteOlder(before: Long)
}

@Dao
interface EventDao {
    @Insert suspend fun insert(event: EventEntity): Long

    @Query("SELECT * FROM events WHERE ended_at IS NULL")
    suspend fun open(): List<EventEntity>

    @Query("UPDATE events SET ended_at = :endedAt WHERE id = :id")
    suspend fun close(id: Long, endedAt: Long)

    @Query("SELECT * FROM events ORDER BY started_at DESC, id DESC LIMIT :limit")
    fun observe(limit: Int): Flow<List<EventEntity>>

    @Query("DELETE FROM events WHERE ended_at IS NOT NULL")
    suspend fun deleteClosed()
}
