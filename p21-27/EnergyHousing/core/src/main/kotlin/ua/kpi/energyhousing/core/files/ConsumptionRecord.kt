package ua.kpi.energyhousing.core.files

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Час у файлах – рядок «2026-12-24 18:00» за київським часом.
 * java.time тут не використано, бо minSdk = 24, а він доступний лише з API 26.
 */
object FileTime {
    private const val PATTERN = "yyyy-MM-dd HH:mm"
    val zone: TimeZone = TimeZone.getTimeZone("Europe/Kiev")
    const val DAY_MS = 86_400_000L

    private fun fmt(p: String) = SimpleDateFormat(p, Locale.US).apply { timeZone = zone; isLenient = false }

    fun format(ms: Long): String = fmt(PATTERN).format(ms)
    fun day(ms: Long): String = fmt("dd.MM").format(ms)
    fun date(ms: Long): String = fmt("dd.MM.yyyy").format(ms)

    /** null, якщо рядок не відповідає формату або такої дати не існує (31 лютого). */
    fun parse(text: String): Long? = try {
        val t = text.trim()
        fmt(PATTERN).parse(t)?.time?.takeIf { format(it) == t }
    } catch (_: ParseException) { null }

    fun startOfDay(ms: Long): Long = Calendar.getInstance(zone).apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

enum class RecordStatus(val title: String) { NORMAL("норма"), WARNING("увага"), FAULT("аварія") }

/** Один запис про енергоспоживання секції будинку. */
data class ConsumptionRecord(
    val time: Long,
    val section: String,
    val kwh: Double,
    val powerKw: Double,
    val status: RecordStatus = RecordStatus.NORMAL,
    val voltage: Double? = null,
    val temperature: Double? = null,
)

/** Перевірка даних форми: одна й та сама для CSV, JSON і введення вручну. */
object RecordRules {
    val sections = listOf("Секція A", "Секція B", "Секція C", "ІТП", "Паркінг")
    const val MAX_KWH = 5_000.0
    const val MAX_KW = 1_000.0

    fun number(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    /** Текст помилки або null, якщо запис коректний. */
    fun error(section: String, kwh: Double?, powerKw: Double?): String? = when {
        section.isBlank() -> "не вказано секцію"
        kwh == null -> "споживання не є числом"
        kwh !in 0.0..MAX_KWH -> "споживання поза межами 0–5000 кВт·год"
        powerKw == null -> "потужність не є числом"
        powerKw !in 0.0..MAX_KW -> "потужність поза межами 0–1000 кВт"
        else -> null
    }
}

/** Демонстраційні дані: детерміновані, щоб графіки і звіти можна було відтворити. */
object SampleConsumption {
    fun generate(days: Int, lastDay: Long, sections: List<String> = RecordRules.sections): List<ConsumptionRecord> {
        val start = FileTime.startOfDay(lastDay)
        return (0 until days).flatMap { d ->
            // +12 год і повторне вирівнювання: доба переходу на літній час має 23 або 25 годин
            val day = FileTime.startOfDay(start - (days - 1 - d) * FileTime.DAY_MS + FileTime.DAY_MS / 2)
            sections.mapIndexed { i, s ->
                val base = listOf(610.0, 560.0, 490.0, 705.0, 190.0)[i % 5]
                val k = 1 + 0.14 * kotlin.math.sin(d * 0.9 + i) + 0.05 * kotlin.math.sin(d * 2.3 + i * 2)
                val kwh = Math.round(base * k * 10) / 10.0
                val voltage = Math.round((229 + 9 * kotlin.math.sin(d * 1.1 + i * 1.7)) * 10) / 10.0
                val status = when { d % 11 == 7 && i == 3 -> RecordStatus.FAULT; voltage > 236.5 -> RecordStatus.WARNING; else -> RecordStatus.NORMAL }
                ConsumptionRecord(day + (8 + i * 2) * 3_600_000L, s, kwh, Math.round(kwh / 24 * 1.6 * 10) / 10.0, status, voltage,
                    Math.round((21 + 2 * kotlin.math.sin(d + i.toDouble())) * 10) / 10.0)
            }
        }
    }
}
