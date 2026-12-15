package ua.kpi.energyhousing.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Клас бази даних Room: перелік таблиць (entities), версія схеми
 * і доступ до DAO. Код реалізації генерує KSP під час збірки.
 */
@Database(
    entities = [EnergyParameter::class, SectionEntity::class, ApartmentEntity::class, ReadingEntity::class, TariffCacheEntity::class,
        DeviceEntity::class, ApiCacheEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class EcoDimDatabase : RoomDatabase() {
    abstract fun energyParameterDao(): EnergyParameterDao
    abstract fun readingDao(): ReadingDao
    abstract fun tariffDao(): TariffDao
    abstract fun housingDao(): HousingDao
    abstract fun deviceDao(): DeviceDao
    abstract fun apiCacheDao(): ApiCacheDao

    companion object {
        fun create(context: Context): EcoDimDatabase =
            Room.databaseBuilder(context, EcoDimDatabase::class.java, "ecodim.db")
                // Версія 2 (ПР9–10) додала таблиці devices і api_cache. Для навчального
                // проєкту стару базу просто перестворюємо; у продакшені тут була б Migration(1, 2).
                .fallbackToDestructiveMigration(true)
                .build()
    }
}
