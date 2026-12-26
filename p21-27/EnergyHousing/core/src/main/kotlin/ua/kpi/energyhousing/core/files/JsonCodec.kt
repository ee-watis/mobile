package ua.kpi.energyhousing.core.files

import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException

// Структура файлу. Усі поля nullable: Gson створює об'єкти без конструктора Kotlin,
// тож пропущене в JSON поле стало б null навіть у «не-null» властивості.
data class HistoryJson(val version: Int? = null, val complex: String? = null, val sections: List<SectionJson>? = null)
data class SectionJson(val section: String? = null, val readings: List<ReadingJson>? = null)
data class ReadingJson(val time: String? = null, val kwh: Double? = null, val powerKw: Double? = null, val status: String? = null, val params: ParamsJson? = null)
data class ParamsJson(val voltage: Double? = null, val temperature: Double? = null)

/** JSON з вкладеною структурою: комплекс → секції → показання → додаткові параметри. */
object JsonCodec {
    const val VERSION = 1
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun encode(records: List<ConsumptionRecord>): String = gson.toJson(
        HistoryJson(VERSION, "ЖК «ЕкоДім»", records.groupBy { it.section }.map { (s, rs) ->
            SectionJson(s, rs.sortedBy { it.time }.map {
                ReadingJson(FileTime.format(it.time), it.kwh, it.powerKw, it.status.name,
                    if (it.voltage == null && it.temperature == null) null else ParamsJson(it.voltage, it.temperature))
            })
        }),
    )

    fun decode(text: String): ParseResult {
        if (text.isBlank()) return ParseResult(emptyList(), emptyList())
        val root = try {
            gson.fromJson(text, HistoryJson::class.java) ?: return ParseResult(emptyList(), emptyList())
        } catch (e: JsonParseException) {
            return ParseResult(emptyList(), listOf(RowError(0, text.take(60), "файл не є коректним JSON")))
        }
        if (root.version != VERSION) return ParseResult(emptyList(), listOf(RowError(0, "version=${root.version}", "непідтримувана версія формату")))
        val ok = mutableListOf<ConsumptionRecord>()
        val bad = mutableListOf<RowError>()
        root.sections.orEmpty().forEach { s ->
            s.readings.orEmpty().forEachIndexed { i, r ->
                val time = r.time?.let(FileTime::parse)
                val status = RecordStatus.entries.find { it.name == r.status }
                val err = when {
                    time == null -> "неправильна дата"
                    status == null -> "невідомий статус"
                    else -> RecordRules.error(s.section.orEmpty(), r.kwh, r.powerKw)
                }
                if (err != null) bad += RowError(i + 1, "${s.section}: ${r.time}", err)
                else ok += ConsumptionRecord(time!!, s.section!!, r.kwh!!, r.powerKw!!, status!!, r.params?.voltage, r.params?.temperature)
            }
        }
        return ParseResult(ok, bad)
    }
}
