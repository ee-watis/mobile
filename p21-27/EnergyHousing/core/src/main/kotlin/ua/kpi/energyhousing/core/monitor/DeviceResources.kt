package ua.kpi.energyhousing.core.monitor

import java.util.Locale

/** Звідки взято завантаження CPU: з Android 8 файл /proc/stat закритий для звичайних застосунків. */
enum class CpuScope(val title: String) { SYSTEM("весь пристрій"), PROCESS("процес застосунку") }

/** Один зріз стану пристрою. Швидкості мережі – байт/с. */
data class ResourceSnapshot(
    val time: Long,
    val cpuPct: Float,
    val cpuScope: CpuScope,
    val cores: Int,
    val ramUsed: Long,
    val ramTotal: Long,
    val batteryPct: Int,
    val charging: Boolean,
    val batteryTempC: Float,
    val rxPerSec: Long = 0,
    val txPerSec: Long = 0,
    val storageUsed: Long = 0,
    val storageTotal: Long = 1,
) {
    val ramPct: Float get() = pct(ramUsed, ramTotal)
    val storagePct: Float get() = pct(storageUsed, storageTotal)
}

fun pct(part: Long, total: Long): Float = if (total <= 0) 0f else (part.toDouble() / total * 100).toFloat().coerceIn(0f, 100f)

enum class ResourceLevel(val title: String) { OK("норма"), WARN("увага"), CRITICAL("критично") }

/** Метрики, які користувач може вмикати на дашборді. */
enum class Metric(val title: String, private val warn: Float, private val critical: Float, private val lowIsBad: Boolean = false) {
    CPU("Процесор", 60f, 85f),
    RAM("Пам'ять", 75f, 90f),
    BATTERY("Батарея", 30f, 15f, lowIsBad = true),
    NETWORK("Мережа", 70f, 95f),
    STORAGE("Сховище", 80f, 95f);

    fun level(pct: Float): ResourceLevel = when {
        if (lowIsBad) pct <= critical else pct >= critical -> ResourceLevel.CRITICAL
        if (lowIsBad) pct <= warn else pct >= warn -> ResourceLevel.WARN
        else -> ResourceLevel.OK
    }

    fun value(s: ResourceSnapshot): Float = when (this) {
        CPU -> s.cpuPct
        RAM -> s.ramPct
        BATTERY -> s.batteryPct.toFloat()
        NETWORK -> networkPct(s.rxPerSec + s.txPerSec)
        STORAGE -> s.storagePct
    }

    companion object {
        /** Логарифмічна шкала: 1 КБ/с ≈ 0 %, 10 МБ/с = 100 %, інакше фоновий трафік не видно. */
        fun networkPct(bytesPerSec: Long): Float {
            if (bytesPerSec <= 1024) return 0f
            return (kotlin.math.log10(bytesPerSec / 1024.0) / 4 * 100).toFloat().coerceIn(0f, 100f)
        }
    }
}

/** Лічильники часу CPU: корисна робота і загальний час (у будь-яких однакових одиницях). */
data class CpuTimes(val busy: Long, val total: Long) {
    companion object {
        /** Перший рядок /proc/stat: cpu user nice system idle iowait irq softirq steal … */
        fun parse(line: String): CpuTimes? {
            val p = line.trim().split(Regex("\\s+"))
            if (p.firstOrNull() != "cpu" || p.size < 5) return null
            val v = p.drop(1).take(8).map { it.toLongOrNull() ?: return null }
            val idle = v[3] + v.getOrElse(4) { 0 }
            return CpuTimes(v.sum() - idle, v.sum())
        }

        /** Завантаження між двома вимірами; лічильники накопичувальні, тому потрібна різниця. */
        fun usage(prev: CpuTimes, cur: CpuTimes): Float = pct(cur.busy - prev.busy, cur.total - prev.total)
    }
}

/** Буфер фіксованого розміру: графік не накопичує пам'ять, скільки б не працював екран. */
data class History(val capacity: Int, val items: List<ResourceSnapshot> = emptyList()) {
    init { require(capacity > 0) }
    operator fun plus(s: ResourceSnapshot) = copy(items = (items + s).takeLast(capacity))
    fun series(m: Metric): List<Float> = items.map(m::value)
}

fun formatBytes(b: Long): String {
    if (b < 1024) return "$b Б"
    val units = listOf("КБ", "МБ", "ГБ", "ТБ")
    var v = b / 1024.0
    var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return String.format(Locale.forLanguageTag("uk-UA"), if (v >= 100) "%.0f %s" else "%.1f %s", v, units[i])
}
