package ua.kpi.energyhousing.core.analytics

import ua.kpi.energyhousing.core.energy.EnergyCalculator
import ua.kpi.energyhousing.core.net.dto.ApartmentDto
import ua.kpi.energyhousing.core.net.dto.SectionDto
import ua.kpi.energyhousing.core.net.dto.TariffDto
import ua.kpi.energyhousing.core.net.dto.WeatherDayDto
import kotlin.math.max
import kotlin.math.roundToInt

/** Підсумок по квартирі, розрахований з вкладених даних JSON. */
data class ApartmentSummary(
    val number: Int,
    val sectionId: Int,
    val areaM2: Double,
    val residents: Int,
    val meterSerial: String,
    val meterType: String,
    val lastReading: Double,
    val totalKwh: Double,
    val lastMonthKwh: Double,
    val kwhPerM2Year: Double,
    val energyClass: Char,
    val monthlyCost: Double,
)

/** Агрегати по секції для карток просунутого рівня. */
data class SectionStats(
    val id: Int,
    val name: String,
    val floors: Int,
    val solarKwp: Double,
    val apartments: Int,
    val totalKwh: Double,
    val avgKwhPerApartment: Double,
    val kwhPerM2Year: Double,
    val energyClass: Char,
)

/** Прогноз на один день: споживання комплексу, генерація СЕС, сальдо і вартість. */
data class DayForecast(
    val date: String,
    val tempC: Double,
    val cloudPct: Int,
    val consumptionKwh: Double,
    val solarKwh: Double,
    val gridKwh: Double,
    val costUah: Double,
)

/** Зведення прогнозу на N днів. */
data class ForecastSummary(
    val days: List<DayForecast>,
    val totalConsumption: Double,
    val totalSolar: Double,
    val totalCost: Double,
    val solarShare: Double,
)

/**
 * Бізнес-логіка на основі отриманих з API даних (ПР10, просунутий рівень).
 * Чисті функції без Android і мережі – тому легко тестуються.
 */
object HousingAnalytics {

    /** Середньозважений тариф двозонного лічильника. */
    fun blendedRate(t: TariffDto) = t.dayRate * (1 - t.nightShare) + t.nightRate * t.nightShare

    fun summarize(a: ApartmentDto, tariff: TariffDto): ApartmentSummary {
        val monthly = a.monthly.orEmpty()
        val total = monthly.sumOf { it.kwh }
        val perYear = if (monthly.isEmpty()) 0.0 else total / monthly.size * 12 / a.areaM2
        val last = monthly.lastOrNull()?.kwh ?: 0.0
        return ApartmentSummary(
            number = a.number, sectionId = a.sectionId, areaM2 = a.areaM2, residents = a.residents,
            meterSerial = a.meter?.serial ?: "—", meterType = a.meter?.type ?: "—", lastReading = a.meter?.lastReading ?: 0.0,
            totalKwh = r1(total), lastMonthKwh = last, kwhPerM2Year = r1(perYear),
            energyClass = EnergyCalculator.energyClassFor(perYear), monthlyCost = r1(last * blendedRate(tariff)),
        )
    }

    fun sectionStats(section: SectionDto, apartments: List<ApartmentSummary>): SectionStats {
        val own = apartments.filter { it.sectionId == section.id }
        val total = own.sumOf { it.totalKwh }
        val area = own.sumOf { it.areaM2 }
        val perM2 = if (area == 0.0) 0.0 else total / 6 * 12 / area
        return SectionStats(
            section.id, section.name, section.floors, section.solarKwp, own.size, r1(total),
            if (own.isEmpty()) 0.0 else r1(total / own.size), r1(perM2), EnergyCalculator.energyClassFor(perM2),
        )
    }

    /**
     * Прогноз на кілька днів:
     *  - базове добове споживання = середнє за останній місяць / 30;
     *  - кожен градус нижче +18 °C додає 3 % (електроопалення, теплові насоси);
     *  - генерація СЕС = кВт·пік × 1,6 год (листопад) × (1 − 0,75 × хмарність).
     */
    fun forecast(weather: List<WeatherDayDto>, apartments: List<ApartmentSummary>, solarKwp: Double, tariff: TariffDto): ForecastSummary {
        val baseDaily = apartments.sumOf { it.lastMonthKwh } / 30.0
        val rate = blendedRate(tariff)
        val days = weather.map { w ->
            val consumption = baseDaily * (1 + 0.03 * max(0.0, 18 - w.tempC))
            val solar = solarKwp * 1.6 * (1 - 0.75 * w.cloudPct / 100.0)
            val grid = max(0.0, consumption - solar)
            DayForecast(w.date, w.tempC, w.cloudPct, r1(consumption), r1(solar), r1(grid), r1(grid * rate))
        }
        val cons = days.sumOf { it.consumptionKwh }
        val solar = days.sumOf { it.solarKwh }
        return ForecastSummary(days, r1(cons), r1(solar), r1(days.sumOf { it.costUah }), if (cons == 0.0) 0.0 else solar / cons)
    }

    private fun r1(v: Double) = (v * 10).roundToInt() / 10.0
}
