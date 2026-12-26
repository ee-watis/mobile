package ua.kpi.energyhousing.core.files

enum class RecordSort(val title: String) { DATE_DESC("Дата ↓"), DATE_ASC("Дата ↑"), POWER_DESC("Потужність ↓"), KWH_DESC("кВт·год ↓"), SECTION("Секція") }

/** Умови відбору після читання файлу. Межі періоду включні, порожній набір секцій = усі. */
data class RecordQuery(
    val from: Long? = null,
    val to: Long? = null,
    val sections: Set<String> = emptySet(),
    val sort: RecordSort = RecordSort.DATE_DESC,
) {
    fun apply(all: List<ConsumptionRecord>): List<ConsumptionRecord> = all
        .filter { (from == null || it.time >= from) && (to == null || it.time <= to) && (sections.isEmpty() || it.section in sections) }
        .sortedWith(
            when (sort) {
                RecordSort.DATE_DESC -> compareByDescending { it.time }
                RecordSort.DATE_ASC -> compareBy { it.time }
                RecordSort.POWER_DESC -> compareByDescending { it.powerKw }
                RecordSort.KWH_DESC -> compareByDescending { it.kwh }
                RecordSort.SECTION -> compareBy<ConsumptionRecord> { it.section }.thenByDescending { it.time }
            },
        )
}

data class DayTotal(val day: Long, val kwh: Double)

/** Підготовка даних для графіків і звітів. */
object RecordAnalytics {
    fun byDay(records: List<ConsumptionRecord>): List<DayTotal> =
        records.groupBy { FileTime.startOfDay(it.time) }.map { (d, rs) -> DayTotal(d, rs.sumOf { it.kwh }) }.sortedBy { it.day }

    fun bySection(records: List<ConsumptionRecord>): List<Pair<String, Double>> =
        records.groupBy { it.section }.map { (s, rs) -> s to rs.sumOf { it.kwh } }.sortedByDescending { it.second }
}
