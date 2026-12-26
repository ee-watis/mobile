package ua.kpi.energyhousing.core.pdf

import ua.kpi.energyhousing.core.files.ConsumptionRecord
import ua.kpi.energyhousing.core.files.FileTime
import ua.kpi.energyhousing.core.files.RecordAnalytics
import ua.kpi.energyhousing.core.files.RecordStatus
import java.util.Locale

/** Блок звіту. Модель нічого не знає про Android: малює її PdfReportWriter у модулі :app. */
sealed interface Block {
    data class Title(val text: String, val subtitle: String) : Block
    data class Heading(val text: String) : Block
    data class Text(val text: String) : Block
    data class Facts(val items: List<Pair<String, String>>) : Block
    data class Table(val head: List<String>, val rows: List<List<String>>, val weights: List<Float>, val alert: Set<Int> = emptySet()) : Block
    data class Bars(val caption: String, val points: List<Pair<String, Double>>) : Block
    data class Line(val caption: String, val points: List<Pair<String, Double>>) : Block
    data class Pie(val caption: String, val parts: List<Pair<String, Double>>) : Block
    data object PageBreak : Block
}

enum class ReportSection(val title: String) {
    SUMMARY("Підсумок"), CHARTS("Графіки"), TABLE("Таблиця показань"), STATUS("Стан мережі"), ADVICE("Рекомендації")
}

/** Що вводить користувач на просунутому рівні. */
data class ReportRequest(
    val title: String = "Звіт про енергоспоживання",
    val author: String = "",
    val comment: String = "",
    val tariff: Double = 4.32,
    val sections: Set<ReportSection> = ReportSection.entries.toSet(),
) {
    fun error(): String? = when {
        title.isBlank() -> "Вкажіть назву звіту"
        author.isBlank() -> "Вкажіть, хто склав звіт"
        !tariff.isFinite() || tariff <= 0 || tariff > 100 -> "Тариф має бути від 0 до 100 грн"
        sections.isEmpty() -> "Оберіть хоча б один розділ"
        else -> null
    }
}

object ReportBuilder {
    private val uk = Locale.forLanguageTag("uk-UA")
    private fun Double.f(d: Int = 1) = String.format(uk, "%,.${d}f", this)

    private fun period(r: List<ConsumptionRecord>) = "${FileTime.date(r.minOf { it.time })} – ${FileTime.date(r.maxOf { it.time })}"

    private fun table(r: List<ConsumptionRecord>): Block.Table {
        val rows = r.sortedBy { it.time }
        return Block.Table(
            listOf("Дата і час", "Секція", "кВт·год", "кВт", "Стан"),
            rows.map { listOf(FileTime.format(it.time), it.section, it.kwh.f(), it.powerKw.f(), it.status.title) },
            listOf(1.5f, 1.2f, 1f, .8f, .9f),
            rows.indices.filter { rows[it].status == RecordStatus.FAULT }.toSet(),
        )
    }

    private fun facts(r: List<ConsumptionRecord>, tariff: Double): Block.Facts {
        val days = RecordAnalytics.byDay(r)
        val total = r.sumOf { it.kwh }
        val peak = days.maxBy { it.kwh }
        return Block.Facts(listOf(
            "Спожито за період" to "${total.f()} кВт·год",
            "Середнє за добу" to "${(total / days.size).f()} кВт·год",
            "Найбільша доба" to "${FileTime.date(peak.day)} – ${peak.kwh.f()} кВт·год",
            "Вартість за тарифом ${tariff.f(2)} грн" to "${(total * tariff).f(2)} грн",
        ))
    }

    /** Базовий рівень: одна сторінка з текстом і таблицею. */
    fun basic(section: String, records: List<ConsumptionRecord>): List<Block> {
        require(records.isNotEmpty()) { "немає даних для звіту" }
        return listOf(
            Block.Title("Показники: $section", "ЖК «ЕкоДім» · ${period(records)}"),
            Block.Text("Звіт містить добові показники лічильника. Споживання наведено у кВт·год за добу, потужність – максимальна за добу, кВт."),
            table(records),
            Block.Text("Разом: ${records.sumOf { it.kwh }.f()} кВт·год за ${RecordAnalytics.byDay(records).size} діб."),
        )
    }

    /** Середній рівень: стилі, графіки, таблиця з динамічних даних. */
    fun styled(records: List<ConsumptionRecord>, tariff: Double = 4.32): List<Block> {
        require(records.isNotEmpty()) { "немає даних для звіту" }
        return listOf(Block.Title("Енергозвіт комплексу", "ЖК «ЕкоДім» · ${period(records)}"), facts(records, tariff)) + charts(records) +
            Block.Heading("Показання секцій") + table(records)
    }

    private fun charts(r: List<ConsumptionRecord>): List<Block> {
        val days = RecordAnalytics.byDay(r).map { FileTime.day(it.day) to it.kwh }
        val sections = RecordAnalytics.bySection(r)
        return listOf(
            Block.Line("Споживання комплексу за добу, кВт·год", days),
            Block.Bars("Споживання за секціями, кВт·год", sections),
            Block.Pie("Частка секцій у споживанні", sections),
        )
    }

    /** Просунутий рівень: титульна сторінка і вибрані користувачем розділи, кожен з нової сторінки. */
    fun full(q: ReportRequest, records: List<ConsumptionRecord>, createdAt: Long): List<Block> {
        q.error()?.let { throw IllegalArgumentException(it) }
        require(records.isNotEmpty()) { "немає даних для звіту" }
        val chosen = ReportSection.entries.filter { it in q.sections }
        val out = mutableListOf<Block>(
            Block.Title(q.title.trim(), "ЖК «ЕкоДім» · ${period(records)}"),
            Block.Facts(listOf("Склав(-ла)" to q.author.trim(), "Дата створення" to FileTime.format(createdAt), "Записів у звіті" to "${records.size}")),
        )
        if (q.comment.isNotBlank()) { out += Block.Heading("Коментар"); out += Block.Text(q.comment.trim()) }
        out += Block.Heading("Зміст")
        chosen.forEachIndexed { i, s -> out += Block.Text("${i + 1}. ${s.title}") }
        chosen.forEachIndexed { i, s ->
            out += Block.PageBreak
            out += Block.Heading("${i + 1}. ${s.title}")
            out += when (s) {
                ReportSection.SUMMARY -> listOf(facts(records, q.tariff), Block.Text(summary(records)))
                ReportSection.CHARTS -> charts(records)
                ReportSection.TABLE -> listOf(table(records))
                ReportSection.STATUS -> status(records)
                ReportSection.ADVICE -> advice(records, q.tariff).map { Block.Text("• $it") }
            }
        }
        return out
    }

    private fun summary(r: List<ConsumptionRecord>): String {
        val (name, kwh) = RecordAnalytics.bySection(r).first()
        return "Найбільше споживає $name: ${(kwh / r.sumOf { it.kwh } * 100).f()} % від загального обсягу."
    }

    private fun status(r: List<ConsumptionRecord>): List<Block> {
        val bad = r.filter { it.status != RecordStatus.NORMAL }.sortedBy { it.time }
        val counts = RecordStatus.entries.map { s -> s.title to "${r.count { it.status == s }}" }
        return listOf(Block.Facts(counts)) + if (bad.isEmpty()) listOf(Block.Text("Відхилень за період не зафіксовано.")) else listOf(
            Block.Text("Записи з відхиленнями:"),
            Block.Table(listOf("Дата і час", "Секція", "Напруга, В", "Стан"),
                bad.map { listOf(FileTime.format(it.time), it.section, it.voltage?.f() ?: "–", it.status.title) }, listOf(1.4f, 1.2f, 1f, 1f),
                bad.indices.filter { bad[it].status == RecordStatus.FAULT }.toSet()),
        )
    }

    /** Поради залежать від даних: порівнюємо секції, шукаємо аварії та стрибки напруги. */
    fun advice(r: List<ConsumptionRecord>, tariff: Double): List<String> = buildList {
        val total = r.sumOf { it.kwh }
        val (name, kwh) = RecordAnalytics.bySection(r).first()
        if (kwh / total > 0.25) add("Провести енергоаудит об'єкта «$name»: зниження споживання на 10 % заощадить ${(kwh * 0.1 * tariff).f(0)} грн за такий самий період.")
        val faults = r.filter { it.status == RecordStatus.FAULT }.map { it.section }.distinct()
        if (faults.isNotEmpty()) add("Перевірити обладнання, де були аварії: ${faults.joinToString()}.")
        val high = r.count { (it.voltage ?: 0.0) > 236.5 }
        if (high > 0) add("Підвищену напругу зафіксовано $high разів: варто перевірити стабілізатор на вводі.")
        if (isEmpty()) add("Показники в нормі, додаткових дій не потрібно.")
    }
}
