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
    entities = [EnergyParameter::class, SectionEntity::class, ApartmentEntity::class, ReadingEntity::class, TariffCacheEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class EcoDimDatabase : RoomDatabase() {
    abstract fun energyParameterDao(): EnergyParameterDao
    abstract fun readingDao(): ReadingDao
    abstract fun tariffDao(): TariffDao
    abstract fun housingDao(): HousingDao

    companion object {
        fun create(context: Context): EcoDimDatabase =
            Room.databaseBuilder(context, EcoDimDatabase::class.java, "ecodim.db").build()
    }
}
