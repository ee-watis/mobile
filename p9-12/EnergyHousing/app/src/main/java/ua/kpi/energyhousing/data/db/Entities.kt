package ua.kpi.energyhousing.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** ПР8, базовий рівень: одна таблиця з одним енергетичним параметром (показання загального лічильника). */
@Entity(tableName = "energy_parameters")
data class EnergyParameter(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val value: Double,
    val unit: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** Секція (корпус) комплексу – «батьківська» таблиця для квартир. */
@Entity(tableName = "sections")
data class SectionEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val floors: Int,
    @ColumnInfo(name = "solar_kwp") val solarKwp: Double,
)

/** Квартира. Зовнішній ключ на секцію: видалення секції каскадно видаляє квартири. */
@Entity(
    tableName = "apartments",
    foreignKeys = [ForeignKey(entity = SectionEntity::class, parentColumns = ["id"], childColumns = ["section_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("section_id")],
)
data class ApartmentEntity(
    @PrimaryKey val number: Int,
    @ColumnInfo(name = "section_id") val sectionId: Int,
    val area: Double,
    val residents: Int,
)

/** Місячне показання. Пара (квартира, місяць) унікальна. */
@Entity(
    tableName = "readings",
    foreignKeys = [ForeignKey(entity = ApartmentEntity::class, parentColumns = ["number"], childColumns = ["apartment"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["apartment", "month"], unique = true)],
)
data class ReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val apartment: Int,
    val month: String,
    val kwh: Double,
)

/** Кеш тарифу, отриманого з «віддаленого» джерела. */
@Entity(tableName = "tariff_cache")
data class TariffCacheEntity(
    @PrimaryKey val id: Int = 1,
    val value: Double,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)

/** Зв'язок один-до-багатьох: секція разом із квартирами (@Relation). */
data class SectionWithApartments(
    @Embedded val section: SectionEntity,
    @Relation(parentColumn = "id", entityColumn = "section_id") val apartments: List<ApartmentEntity>,
)

/** Результат агрегатного запиту з обчислюваними полями (SUM, AVG, ділення на площу). */
data class ApartmentStatsRow(
    val number: Int,
    val area: Double,
    val residents: Int,
    @ColumnInfo(name = "section_id") val sectionId: Int,
    @ColumnInfo(name = "section_name") val sectionName: String,
    @ColumnInfo(name = "total_kwh") val totalKwh: Double,
    @ColumnInfo(name = "avg_kwh") val avgKwh: Double,
    @ColumnInfo(name = "kwh_per_m2") val kwhPerM2: Double,
    val months: Int,
)

// ---------------------------- ПР9–ПР10 ----------------------------

/**
 * ПР9: загальнобудинкове обладнання. id – локальний ключ Room, remoteId – id на сервері
 * (null, якщо запис створено офлайн і ще не синхронізовано).
 */
@Entity(tableName = "devices", indices = [Index(value = ["remote_id"], unique = true)])
data class DeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "remote_id") val remoteId: Long? = null,
    val name: String,
    val category: String,
    @ColumnInfo(name = "power_kw") val powerKw: Double,
    @ColumnInfo(name = "hours_per_day") val hoursPerDay: Double,
    @ColumnInfo(name = "section_id") val sectionId: Int,
)

/**
 * ПР10: кеш відповідей API для офлайн-доступу. Зберігаємо «сирий» JSON за ключем
 * запиту і час отримання – так кеш працює для будь-якого ендпоінта без окремих таблиць.
 */
@Entity(tableName = "api_cache")
data class ApiCacheEntity(
    @PrimaryKey val key: String,
    val json: String,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)
