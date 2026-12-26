package ua.kpi.energyhousing.core.files

/** Рядок файлу, який не вдалося прочитати: решта даних при цьому не втрачається. */
data class RowError(val line: Int, val text: String, val reason: String)

data class ParseResult(val records: List<ConsumptionRecord>, val errors: List<RowError>)

/**
 * CSV за правилами RFC 4180: кома-розділювач, поля з комою, лапками чи переносом беруться в лапки,
 * лапки всередині подвоюються. Дробова частина завжди з крапкою, тож кома в числах не ламає колонки.
 */
object CsvCodec {
    val header = listOf("time", "section", "kwh", "power_kw", "status")

    private fun quote(s: String) =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun row(r: ConsumptionRecord): String =
        listOf(FileTime.format(r.time), r.section, r.kwh.toString(), r.powerKw.toString(), r.status.name).joinToString(",") { quote(it) }

    fun encode(records: List<ConsumptionRecord>): String =
        (listOf(header.joinToString(",")) + records.map(::row)).joinToString("\n", postfix = "\n")

    /** Розбиває текст на рядки таблиці. Повертає пари (номер рядка у файлі, поля). */
    fun split(text: String): List<Pair<Int, List<String>>> {
        val rows = mutableListOf<Pair<Int, List<String>>>()
        var fields = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var line = 1
        var rowLine = 1
        fun endRow() {
            fields += cell.toString(); cell.clear()
            if (fields.size > 1 || fields[0].isNotBlank()) rows += rowLine to fields
            fields = mutableListOf()
        }
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\n') line++
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                quoted -> cell.append(c)
                c == ',' -> { fields += cell.toString(); cell.clear() }
                c == '\r' -> Unit
                c == '\n' -> { endRow(); rowLine = line }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || fields.isNotEmpty()) endRow()
        return rows
    }

    fun decode(text: String): ParseResult {
        val rows = split(text.removePrefix("\uFEFF")) // Excel додає BOM на початок файлу
        if (rows.isEmpty()) return ParseResult(emptyList(), emptyList())
        val first = rows.first().second.map { it.trim().lowercase() }
        if (first != header) return ParseResult(emptyList(), listOf(RowError(1, first.joinToString(","), "немає заголовка ${header.joinToString(",")}")))
        val ok = mutableListOf<ConsumptionRecord>()
        val bad = mutableListOf<RowError>()
        rows.drop(1).forEach { (n, f) ->
            fun fail(reason: String) { bad += RowError(n, f.joinToString(","), reason) }
            if (f.size != header.size) { fail("очікувалося ${header.size} колонок, є ${f.size}"); return@forEach }
            val time = FileTime.parse(f[0])
            val kwh = RecordRules.number(f[2])
            val kw = RecordRules.number(f[3])
            val status = RecordStatus.entries.find { it.name == f[4].trim() }
            val err = when {
                time == null -> "неправильна дата"
                status == null -> "невідомий статус"
                else -> RecordRules.error(f[1], kwh, kw)
            }
            if (err != null) fail(err) else ok += ConsumptionRecord(time!!, f[1].trim(), kwh!!, kw!!, status!!)
        }
        return ParseResult(ok, bad)
    }
}
