package ua.kpi.ecodim.domain

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Усі розрахунки прив'язані до Києва, де стоїть комплекс, а не до поясу телефону.
 * Назва стара навмисно: Europe/Kyiv з'явилася у 2022 році, і Android 9 її не знає.
 */
val KYIV: ZoneId = ZoneId.of("Europe/Kiev")

fun interface AppClock {
    fun millis(): Long
}

fun AppClock.now(): ZonedDateTime = Instant.ofEpochMilli(millis()).atZone(KYIV)
fun Long.toKyiv(): ZonedDateTime = Instant.ofEpochMilli(this).atZone(KYIV)

data class Telemetry(
    val timestamp: Long,
    val loadKw: Double,
    val solarKw: Double,
    val voltage: Double,
    val frequency: Double,
    val powerFactor: Double,
) {
    /** Додатне значення означає споживання з мережі, від'ємне – віддачу в мережу. */
    val gridKw: Double get() = loadKw - solarKw

    /** Струм однієї фази, А: I = P / (3 · U · cos φ). */
    val current: Double get() = if (voltage < 1 || powerFactor <= 0) 0.0 else loadKw * 1000 / (3 * voltage * powerFactor)
}

data class Section(
    val id: Int,
    val name: String,
    val floors: Int,
    val areaM2: Double,
    val solarKwp: Double,
    val heatKwhYear: Double,
)

data class Apartment(
    val number: Int,
    val sectionId: Int,
    val floor: Int,
    val areaM2: Double,
    val residents: Int,
)

/** Накопичувальні покази двозонного лічильника на кінець місяця. */
data class MeterReading(
    val apartment: Int,
    val period: YearMonth,
    val dayKwh: Double,
    val nightKwh: Double,
    val synced: Boolean = true,
)

data class MonthUsage(val period: YearMonth, val dayKwh: Double, val nightKwh: Double) {
    val total: Double get() = dayKwh + nightKwh
}

enum class DeviceCategory(val title: String) {
    HEATING("Опалення і ГВП"),
    VENTILATION("Вентиляція"),
    PUMPS("Насоси"),
    LIGHTING("Освітлення"),
    ELEVATORS("Ліфти"),
    CHARGING("Зарядка електромобілів"),
}

/**
 * [priority]: 1 – критичне обладнання, яке автоматика ніколи не чіпає, 3 – те, чим жертвуємо першим.
 */
data class Device(
    val id: Int,
    val name: String,
    val category: DeviceCategory,
    val ratedKw: Double,
    val isOn: Boolean,
    val level: Int,
    val adjustable: Boolean,
    val minLevel: Int,
    val priority: Int,
) {
    val isCritical: Boolean get() = priority == 1
    val currentKw: Double get() = if (isOn) ratedKw * level / 100 else 0.0
}

data class Tariff(val day: Double, val night: Double)

data class WeatherHour(val start: Long, val temperature: Double, val cloudCover: Double, val radiation: Double)

enum class EventKind(val title: String, val critical: Boolean) {
    VOLTAGE("Відхилення напруги", true),
    FREQUENCY("Відхилення частоти", true),
    OVERLOAD("Перевищення ліміту потужності", true),
    POWER_FACTOR("Низький коефіцієнт потужності", false),
}

data class EnergyEvent(
    val id: Long,
    val kind: EventKind,
    val message: String,
    val startedAt: Long,
    val endedAt: Long?,
)
