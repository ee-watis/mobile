package ua.kpi.ecodim.data.remote.demo

import ua.kpi.ecodim.data.remote.dto.ApartmentDto
import ua.kpi.ecodim.data.remote.dto.DeviceDto
import ua.kpi.ecodim.data.remote.dto.ReadingDto
import ua.kpi.ecodim.data.remote.dto.SectionDto
import ua.kpi.ecodim.data.remote.dto.TelemetryDto
import ua.kpi.ecodim.domain.DeviceCategory
import ua.kpi.ecodim.domain.SolarPlanner
import ua.kpi.ecodim.domain.toKyiv
import java.time.DayOfWeek
import java.time.YearMonth
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Модель будинку для демонстраційного сервера. Значення залежать лише від часу і стану обладнання,
 * тому однаковий момент завжди дає однакові покази.
 */
object ComplexSimulator {
    private const val APARTMENTS_PER_SECTION = 40
    private val START: YearMonth = YearMonth.of(2025, 1)
    private val SEASON = listOf(1.22, 1.15, 1.05, 0.95, 0.85, 0.88, 0.96, 0.95, 0.87, 0.98, 1.10, 1.22)
    private val HOUR_PROFILE = listOf(0.55, 0.48, 0.44, 0.42, 0.43, 0.52, 0.78, 1.05, 1.08, 0.92, 0.85, 0.86,
        0.95, 0.93, 0.86, 0.90, 1.08, 1.38, 1.68, 1.86, 1.84, 1.62, 1.18, 0.79)

    /** Квартири з несправною або забутою технікою, які має знайти аудит. */
    private val WASTEFUL = mapOf(17 to 2.4, 88 to 2.9)

    val sections: List<SectionDto> = listOf(
        Triple("Секція А", 42.0, 61.0), Triple("Секція Б", 34.0, 83.0), Triple("Секція В", 28.0, 102.0),
    ).mapIndexed { i, (name, kwp, specificHeat) ->
        val area = apartmentsOf(i + 1).sumOf { it.areaM2 }
        SectionDto(i + 1, name, 10, area, kwp, (area * specificHeat).round(0))
    }

    val apartments: List<ApartmentDto> get() = sections.flatMap { apartmentsOf(it.id) }

    private fun apartmentsOf(section: Int) = (0 until APARTMENTS_PER_SECTION).map { i ->
        val number = (section - 1) * APARTMENTS_PER_SECTION + i + 1
        val area = listOf(43.5, 58.0, 76.2, 91.4)[i % 4]
        ApartmentDto(number, section, i / 4 + 1, area, 1 + Random(number).nextInt(4))
    }

    val devices: List<DeviceDto> = listOf(
        device(1, "Тепловий насос, секція А", DeviceCategory.HEATING, 28.0, 80, minLevel = 40, priority = 2),
        device(2, "Тепловий насос, секція Б", DeviceCategory.HEATING, 28.0, 80, minLevel = 40, priority = 2),
        device(3, "Тепловий насос, секція В", DeviceCategory.HEATING, 28.0, 80, minLevel = 40, priority = 2),
        device(4, "Припливна вентиляція", DeviceCategory.VENTILATION, 12.0, 70, minLevel = 30, priority = 2),
        device(5, "Вентиляція паркінгу", DeviceCategory.VENTILATION, 7.5, 70, minLevel = 30, priority = 2),
        device(6, "Насоси холодної води", DeviceCategory.PUMPS, 6.0, 100, adjustable = false, priority = 1),
        device(7, "Циркуляційні насоси", DeviceCategory.PUMPS, 4.4, 100, adjustable = false, priority = 1),
        device(8, "Освітлення під'їздів", DeviceCategory.LIGHTING, 4.5, 100, minLevel = 20, priority = 2),
        device(9, "Освітлення паркінгу", DeviceCategory.LIGHTING, 4.0, 100, minLevel = 20, priority = 3),
        device(10, "Фасадне підсвічування", DeviceCategory.LIGHTING, 3.2, 100, minLevel = 0, priority = 3),
        device(11, "Ліфти", DeviceCategory.ELEVATORS, 22.5, 15, adjustable = false, priority = 1),
        device(12, "Зарядна станція 1", DeviceCategory.CHARGING, 11.0, 100, minLevel = 30, priority = 3),
        device(13, "Зарядна станція 2", DeviceCategory.CHARGING, 11.0, 100, minLevel = 30, priority = 3),
    )

    private fun device(
        id: Int, name: String, category: DeviceCategory, kw: Double, level: Int,
        adjustable: Boolean = true, minLevel: Int = level, priority: Int,
    ) = DeviceDto(id, name, category.name, kw, true, level, adjustable, minLevel, priority)

    /** Сума за формулою накопичувального лічильника: 2025-01 і далі до [period] включно. */
    fun reading(a: ApartmentDto, period: YearMonth): ReadingDto {
        var day = 1200.0 + a.number * 13
        var night = 420.0 + a.number * 5
        var m = START
        while (!m.isAfter(period)) {
            val (d, n) = monthUsage(a, m)
            day += d
            night += n
            m = m.plusMonths(1)
        }
        return ReadingDto(a.number, period.toString(), day.round(0), night.round(0))
    }

    private fun monthUsage(a: ApartmentDto, m: YearMonth): Pair<Double, Double> {
        val rnd = Random(a.number * 1000 + m.year * 12 + m.monthValue)
        val habit = 0.85 + Random(a.number * 31).nextDouble() * 0.3
        val total = a.areaM2 * 2.9 * habit * SEASON[m.monthValue - 1] * (0.93 + rnd.nextDouble() * 0.14) * (WASTEFUL[a.number] ?: 1.0)
        val nightShare = 0.22 + Random(a.number * 7).nextDouble() * 0.16
        return total * (1 - nightShare) to total * nightShare
    }

    fun telemetry(at: Long, devices: List<DeviceDto>, voltageFault: Boolean = false): TelemetryDto {
        val t = at.toKyiv()
        val rnd = Random(at / 1000)
        val h = t.hour + t.minute / 60.0
        val profile = HOUR_PROFILE[t.hour] + (HOUR_PROFILE[(t.hour + 1) % 24] - HOUR_PROFILE[t.hour]) * (h - t.hour)
        val weekend = if (t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY) 1.12 else 1.0
        val flats = 34.0 * SEASON[t.monthValue - 1] * profile * weekend * (0.97 + rnd.nextDouble() * 0.06)
        val common = devices.sumOf { if (it.isOn) it.ratedKw * it.level / 100 else 0.0 }
        val load = flats + common
        val solar = SolarPlanner.power(sections.sumOf { it.solarKwp }, SolarPlanner.clearSky(at) * daily(at), 10.0) * (0.96 + rnd.nextDouble() * 0.08)
        val voltage = if (voltageFault) 198.0 + rnd.nextDouble() * 4 else 233.0 - load * 0.035 + rnd.nextDouble() * 2 - 1
        return TelemetryDto(at, load.round(1), solar.round(1), voltage.round(1), (49.97 + rnd.nextDouble() * 0.06).round(2),
            (0.93 + rnd.nextDouble() * 0.03).round(3))
    }

    private fun daily(at: Long) = 0.45 + Random(at.toKyiv().toLocalDate().toEpochDay()).nextDouble() * 0.5

    fun Double.round(digits: Int): Double {
        val k = 10.0.pow(digits)
        return (this * k).roundToInt() / k
    }
}
