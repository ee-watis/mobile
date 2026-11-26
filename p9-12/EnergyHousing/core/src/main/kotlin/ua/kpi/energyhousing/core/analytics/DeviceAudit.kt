package ua.kpi.energyhousing.core.analytics

import kotlin.math.roundToInt

/** Категорії загальнобудинкового обладнання і потенціал економії від модернізації. */
enum class DeviceCategory(val title: String, val savingShare: Double, val measure: String) {
    LIGHTING("Освітлення", 0.60, "LED + датчики руху"),
    LIFTS("Ліфти", 0.25, "рекуперація енергії"),
    PUMPS("Насоси", 0.30, "частотні перетворювачі"),
    VENTILATION("Вентиляція", 0.20, "рекуператори тепла"),
    HEAT_POINT("ІТП", 0.15, "погодозалежне регулювання");

    companion object {
        fun byTitle(title: String) = entries.firstOrNull { it.title.equals(title, true) } ?: LIGHTING
    }
}

/** Обладнання у доменній формі (без прив'язки до Room чи JSON). */
data class Device(
    val id: Long,
    val remoteId: Long?,
    val name: String,
    val category: DeviceCategory,
    val powerKw: Double,
    val hoursPerDay: Double,
    val sectionId: Int,
)

/** Розрахунок для одного пристрою. */
data class DeviceUsage(
    val device: Device,
    val dailyKwh: Double,
    val monthlyKwh: Double,
    val monthlyCost: Double,
    val savingKwh: Double,
    val savingUah: Double,
)

/** Агрегат по категорії: частка у споживанні і можлива економія. */
data class CategoryTotal(val category: DeviceCategory, val count: Int, val monthlyKwh: Double, val share: Double, val savingUah: Double)

data class AuditReport(
    val usages: List<DeviceUsage>,
    val categories: List<CategoryTotal>,
    val totalMonthlyKwh: Double,
    val totalMonthlyCost: Double,
    val totalSavingUah: Double,
)

/** Сортування списку на екрані ПР9 (просунутий рівень). */
enum class AuditSort(val title: String) { COST("Вартість ↓"), SAVING("Економія ↓"), NAME("Назва") }

/** Перевірка введених даних обладнання; null – якщо все гаразд. */
object DeviceRules {
    fun validate(name: String, power: String, hours: String): String? {
        val p = power.replace(',', '.').toDoubleOrNull()
        val h = hours.replace(',', '.').toDoubleOrNull()
        return when {
            name.isBlank() -> "Вкажіть назву обладнання"
            name.length > 40 -> "Назва до 40 символів"
            p == null || p <= 0 || p > 500 -> "Потужність: число від 0,1 до 500 кВт"
            h == null || h < 0 || h > 24 -> "Години роботи: від 0 до 24"
            else -> null
        }
    }
}

/**
 * Бізнес-логіка енергоаудиту обладнання (ПР9, просунутий рівень): споживання,
 * вартість і потенціал економії від модернізації, агреговані по категоріях.
 */
object DeviceAudit {
    fun usage(d: Device, tariff: Double): DeviceUsage {
        val daily = d.powerKw * d.hoursPerDay
        val monthly = daily * 30
        val saving = monthly * d.category.savingShare
        return DeviceUsage(d, r1(daily), r1(monthly), r1(monthly * tariff), r1(saving), r1(saving * tariff))
    }

    fun report(devices: List<Device>, tariff: Double, filter: DeviceCategory? = null, sort: AuditSort = AuditSort.COST): AuditReport {
        val all = devices.map { usage(it, tariff) }
        val total = all.sumOf { it.monthlyKwh }
        val categories = all.groupBy { it.device.category }.map { (c, list) ->
            val kwh = list.sumOf { it.monthlyKwh }
            CategoryTotal(c, list.size, r1(kwh), if (total == 0.0) 0.0 else kwh / total, r1(list.sumOf { it.savingUah }))
        }.sortedByDescending { it.monthlyKwh }
        val visible = all.filter { filter == null || it.device.category == filter }.let { list ->
            when (sort) {
                AuditSort.COST -> list.sortedByDescending { it.monthlyCost }
                AuditSort.SAVING -> list.sortedByDescending { it.savingUah }
                AuditSort.NAME -> list.sortedBy { it.device.name }
            }
        }
        return AuditReport(visible, categories, r1(total), r1(all.sumOf { it.monthlyCost }), r1(all.sumOf { it.savingUah }))
    }

    private fun r1(v: Double) = (v * 10).roundToInt() / 10.0
}
