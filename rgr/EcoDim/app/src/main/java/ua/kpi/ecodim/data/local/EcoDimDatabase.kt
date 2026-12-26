package ua.kpi.ecodim.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        EnergyReadingEntity::class, SectionEntity::class, ApartmentEntity::class, MeterReadingEntity::class,
        DeviceEntity::class, WeatherHourEntity::class, EventEntity::class,
    ],
    version = 1,
)
abstract class EcoDimDatabase : RoomDatabase() {
    abstract fun energyReadings(): EnergyReadingDao
    abstract fun housing(): HousingDao
    abstract fun devices(): DeviceDao
    abstract fun weather(): WeatherDao
    abstract fun events(): EventDao

    companion object {
        fun create(context: Context): EcoDimDatabase =
            Room.databaseBuilder(context, EcoDimDatabase::class.java, "ecodim.db").build()
    }
}
