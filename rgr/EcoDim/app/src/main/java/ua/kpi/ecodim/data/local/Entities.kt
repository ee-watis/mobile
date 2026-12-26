package ua.kpi.ecodim.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import ua.kpi.ecodim.domain.Apartment
import ua.kpi.ecodim.domain.Device
import ua.kpi.ecodim.domain.DeviceCategory
import ua.kpi.ecodim.domain.EnergyEvent
import ua.kpi.ecodim.domain.EventKind
import ua.kpi.ecodim.domain.MeterReading
import ua.kpi.ecodim.domain.Section
import ua.kpi.ecodim.domain.Telemetry
import ua.kpi.ecodim.domain.WeatherHour
import java.time.YearMonth

@Entity(tableName = "energy_readings", indices = [Index("timestamp", unique = true)])
data class EnergyReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    @ColumnInfo(name = "load_kw") val loadKw: Double,
    @ColumnInfo(name = "solar_kw") val solarKw: Double,
    val voltage: Double,
    val frequency: Double,
    @ColumnInfo(name = "power_factor") val powerFactor: Double,
)

@Entity(tableName = "sections")
data class SectionEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val floors: Int,
    @ColumnInfo(name = "area_m2") val areaM2: Double,
    @ColumnInfo(name = "solar_kwp") val solarKwp: Double,
    @ColumnInfo(name = "heat_kwh_year") val heatKwhYear: Double,
)

@Entity(
    tableName = "apartments",
    foreignKeys = [ForeignKey(SectionEntity::class, ["id"], ["section_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("section_id")],
)
data class ApartmentEntity(
    @PrimaryKey val number: Int,
    @ColumnInfo(name = "section_id") val sectionId: Int,
    val floor: Int,
    @ColumnInfo(name = "area_m2") val areaM2: Double,
    val residents: Int,
)

/** Складений ключ не дає подати два покази однієї квартири за той самий місяць. */
@Entity(
    tableName = "meter_readings",
    primaryKeys = ["apartment", "period"],
    foreignKeys = [ForeignKey(ApartmentEntity::class, ["number"], ["apartment"], onDelete = ForeignKey.CASCADE)],
)
data class MeterReadingEntity(
    val apartment: Int,
    val period: String,
    @ColumnInfo(name = "day_kwh") val dayKwh: Double,
    @ColumnInfo(name = "night_kwh") val nightKwh: Double,
    val synced: Boolean,
)

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val category: DeviceCategory,
    @ColumnInfo(name = "rated_kw") val ratedKw: Double,
    @ColumnInfo(name = "is_on") val isOn: Boolean,
    val level: Int,
    val adjustable: Boolean,
    @ColumnInfo(name = "min_level") val minLevel: Int,
    val priority: Int,
)

@Entity(tableName = "weather_hours")
data class WeatherHourEntity(
    @PrimaryKey val start: Long,
    val temperature: Double,
    @ColumnInfo(name = "cloud_cover") val cloudCover: Double,
    val radiation: Double,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)

@Entity(tableName = "events", indices = [Index("started_at")])
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: EventKind,
    val message: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long? = null,
)

fun EnergyReadingEntity.toModel() = Telemetry(timestamp, loadKw, solarKw, voltage, frequency, powerFactor)
fun Telemetry.toEntity() = EnergyReadingEntity(0, timestamp, loadKw, solarKw, voltage, frequency, powerFactor)
fun SectionEntity.toModel() = Section(id, name, floors, areaM2, solarKwp, heatKwhYear)
fun ApartmentEntity.toModel() = Apartment(number, sectionId, floor, areaM2, residents)
fun MeterReadingEntity.toModel() = MeterReading(apartment, YearMonth.parse(period), dayKwh, nightKwh, synced)
fun MeterReading.toEntity() = MeterReadingEntity(apartment, period.toString(), dayKwh, nightKwh, synced)
fun DeviceEntity.toModel() = Device(id, name, category, ratedKw, isOn, level, adjustable, minLevel, priority)
fun WeatherHourEntity.toModel() = WeatherHour(start, temperature, cloudCover, radiation)
fun EventEntity.toModel() = EnergyEvent(id, kind, message, startedAt, endedAt)
