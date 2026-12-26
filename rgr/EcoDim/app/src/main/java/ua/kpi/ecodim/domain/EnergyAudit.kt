package ua.kpi.ecodim.domain

import kotlin.math.abs

enum class EnergyClass { A, B, C, D, E, F, G }

data class SectionAudit(val section: Section, val specificKwh: Double, val energyClass: EnergyClass)

data class ApartmentAnomaly(val apartment: Apartment, val monthlyPerM2: Double, val medianPerM2: Double) {
    val ratio: Double get() = monthlyPerM2 / medianPerM2
}

data class Measure(val title: String, val details: String, val savedKwhYear: Double, val savedUahYear: Double, val costUah: Double) {
    val paybackYears: Double get() = if (savedUahYear <= 0) Double.POSITIVE_INFINITY else costUah / savedUahYear
}

data class AuditReport(val sections: List<SectionAudit>, val anomalies: List<ApartmentAnomaly>, val measures: List<Measure>)

object EnergyAudit {
    private const val ANOMALY_SCORE = 3.5
    private const val HOURS_YEAR = 8760

    /** Верхні межі класів, кВт·год/м² на рік: наказ Мінрегіону № 169, житлові будівлі. */
    private val LOW_RISE = listOf(66.0, 119.0, 132.0, 165.0, 198.0, 231.0)
    private val HIGH_RISE = listOf(44.0, 79.0, 87.0, 109.0, 131.0, 153.0)

    fun classify(specificKwh: Double, floors: Int): EnergyClass {
        val limits = if (floors <= 3) LOW_RISE else HIGH_RISE
        val i = limits.indexOfFirst { specificKwh < it }
        return if (i < 0) EnergyClass.G else EnergyClass.entries[i]
    }

    /**
     * Модифікована z-оцінка через медіану і MAD. На відміну від середнього, медіану
     * не зсувають самі ж аномальні квартири.
     */
    fun anomalies(usageByApartment: Map<Apartment, Double>): List<ApartmentAnomaly> {
        val perM2 = usageByApartment.filter { it.key.areaM2 > 0 }.mapValues { (a, kwh) -> kwh / a.areaM2 }
        if (perM2.size < 5) return emptyList()
        val median = perM2.values.median()
        val mad = perM2.values.map { abs(it - median) }.median()
        if (mad == 0.0 || median == 0.0) return emptyList()
        return perM2.filter { (_, v) -> 0.6745 * (v - median) / mad > ANOMALY_SCORE }
            .map { (a, v) -> ApartmentAnomaly(a, v, median) }
            .sortedByDescending { it.ratio }
    }

    fun measures(sections: List<SectionAudit>, devices: List<Device>, tariff: Tariff): List<Measure> = buildList {
        val lighting = devices.filter { it.category == DeviceCategory.LIGHTING }.sumOf { it.currentKw }
        if (lighting > 0) {
            val kwh = lighting * HOURS_YEAR * 0.5 * 0.35
            add(Measure("Датчики руху для освітлення", "Світло в під'їздах і паркінгу горить лише тоді, коли там є люди",
                kwh, kwh * tariff.day, 48_000.0))
        }
        val ventilation = devices.filter { it.category == DeviceCategory.VENTILATION }.sumOf { it.currentKw }
        if (ventilation > 0) {
            val kwh = ventilation * HOURS_YEAR * 0.25
            add(Measure("Керування вентиляцією за CO₂", "Продуктивність підлаштовується під кількість людей",
                kwh, kwh * tariff.day, 95_000.0))
        }
        val charging = devices.filter { it.category == DeviceCategory.CHARGING }.sumOf { it.currentKw }
        if (charging > 0) {
            val shifted = charging * 4 * 365 * 0.6
            add(Measure("Зарядка електромобілів уночі", "60 % зарядок переноситься на 23:00–07:00, споживання не змінюється",
                0.0, shifted * (tariff.day - tariff.night), 12_000.0))
        }
        sections.filter { it.energyClass >= EnergyClass.C }.forEach {
            // теплонасос дає приблизно 3 кВт·год тепла з 1 кВт·год електрики
            val kwh = it.section.heatKwhYear * 0.12 / 3
            add(Measure("Балансування опалення, ${it.section.name.replaceFirstChar { c -> c.lowercase() }}", "Автоматичні клапани на стояках зменшують перегрів",
                kwh, kwh * tariff.day, 60_000.0))
        }
    }.sortedBy { it.paybackYears }

    fun report(
        sections: List<Section>,
        yearlyUsage: Map<Apartment, Double>,
        devices: List<Device>,
        tariff: Tariff,
    ): AuditReport {
        val audited = sections.map {
            val specific = if (it.areaM2 > 0) it.heatKwhYear / it.areaM2 else 0.0
            SectionAudit(it, specific, classify(specific, it.floors))
        }
        return AuditReport(audited, anomalies(yearlyUsage.mapValues { it.value / 12 }), measures(audited, devices, tariff))
    }

    private fun Collection<Double>.median(): Double {
        val s = sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}
