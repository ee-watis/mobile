package ua.kpi.energyhousing.core.charts

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Точка графіка: підпис для осі X і значення (кВт·год). */
data class ChartPoint(val label: String, val value: Double)

/** Часовий інтервал відображення (просунутий рівень ПР19). */
enum class ChartInterval(val title: String, val points: Int, val unitLabel: String) {
    DAY("Доба", 24, "год"),
    WEEK("Тиждень", 7, "дні"),
    MONTH("Місяць", 30, "дні"),
}

/** Зона (категорія) споживання житлового комплексу для стовпчикової діаграми. */
data class ZoneUsage(val zone: String, val short: String, val kwh: Double, val previousKwh: Double, val note: String) {
    val changePct: Double get() = if (previousKwh == 0.0) 0.0 else (kwh - previousKwh) / previousKwh * 100
}

/** Додаткові показники для набору даних. */
data class ChartStats(val total: Double, val average: Double, val peak: Double, val peakIndex: Int, val min: Double, val minIndex: Int) {
    companion object {
        fun of(values: List<Double>): ChartStats {
            require(values.isNotEmpty()) { "порожній набір даних" }
            val peakIdx = values.indices.maxBy { values[it] }
            val minIdx = values.indices.minBy { values[it] }
            return ChartStats(values.sum(), values.average(), values[peakIdx], peakIdx, values[minIdx], minIdx)
        }
    }
}

/**
 * Генератор даних енергоспоживання комплексу (≈ 300 квартир, 3 секції).
 * Дані детерміновані (залежать лише від номера години/доби), тож графіки відтворювані.
 */
object EnergyDataGenerator {
    private val dayNames = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд")

    /** Погодинне споживання за добу: нічний мінімум, ранковий і вечірній піки. */
    fun hourKwh(hour: Int, day: Int = 0): Double {
        val h = hour % 24
        val base = 95.0
        val morning = 70 * exp(-((h - 8.0) * (h - 8.0)) / 4.0)
        val evening = 125 * exp(-((h - 20.0) * (h - 20.0)) / 6.0)
        val dayLoad = 25 * sin(PI * (h - 6).coerceIn(0, 12) / 12.0)
        val weekend = if (day % 7 >= 5) 1.08 else 1.0
        val noise = 4 * sin(hour * 2.3 + day * 1.7)
        return ((base + morning + evening + dayLoad + noise) * weekend * 10).roundToInt() / 10.0
    }

    fun day(day: Int = 0): List<ChartPoint> = (0 until 24).map { h -> ChartPoint("%02d".format(h), hourKwh(h, day)) }

    fun dayTotal(day: Int): Double = (0 until 24).sumOf { hourKwh(it, day) } * (1 + 0.06 * sin(day / 4.0)) // сезонний тренд

    fun week(): List<ChartPoint> = (0 until 7).map { d -> ChartPoint(dayNames[d], (dayTotal(d)).roundTo1()) }

    fun month(): List<ChartPoint> = (0 until 30).map { d -> ChartPoint("${d + 1}", dayTotal(d).roundTo1()) }

    fun series(interval: ChartInterval): List<ChartPoint> = when (interval) {
        ChartInterval.DAY -> day()
        ChartInterval.WEEK -> week()
        ChartInterval.MONTH -> month()
    }

    /** Споживання за зонами за поточний місяць і попередній (для порівняння у підказці). */
    fun zones(): List<ZoneUsage> = listOf(
        ZoneUsage("Секція A (квартири)", "Сек. A", 18_420.0, 19_310.0, "112 квартир, індукційні плити"),
        ZoneUsage("Секція B (квартири)", "Сек. B", 16_980.0, 16_450.0, "98 квартир"),
        ZoneUsage("Секція C (квартири)", "Сек. C", 14_760.0, 15_820.0, "86 квартир, СЕС на даху"),
        ZoneUsage("ІТП і теплові насоси", "ІТП", 21_350.0, 18_900.0, "опалення і ГВП, сезонне зростання"),
        ZoneUsage("Ліфти і насоси", "Ліфти", 4_120.0, 4_260.0, "6 ліфтів, підкачка води"),
        ZoneUsage("Освітлення МЗК", "Світло", 2_310.0, 2_980.0, "LED + датчики руху й світла"),
        ZoneUsage("Зарядні станції EV", "EV", 5_640.0, 4_720.0, "8 портів у паркінгу"),
    )

    private fun Double.roundTo1() = (this * 10).roundToInt() / 10.0
}

/** Ковзне середнє (для лінії тренду поверх стовпчиків). */
fun movingAverage(values: List<Double>, window: Int): List<Double> {
    require(window >= 1)
    return values.indices.map { i ->
        val from = (i - window + 1).coerceAtLeast(0)
        values.subList(from, i + 1).average()
    }
}

/**
 * Вікно відображення при масштабуванні: zoom = 1 – усі точки, zoom = 2 – половина і т. д.
 * @param offset зсув початку вікна (прокрутка), обмежується межами даних
 */
fun zoomWindow(count: Int, zoom: Float, offset: Int = 0): IntRange {
    if (count <= 0) return IntRange.EMPTY
    val visible = ceil(count / zoom.coerceAtLeast(1f)).toInt().coerceIn(minOf(4, count), count)
    val start = offset.coerceIn(0, count - visible)
    return start until start + visible
}

/** Індекс найближчої точки до координати дотику x (для підказки при натисканні на графік). */
fun nearestIndex(x: Float, width: Float, count: Int): Int {
    if (count <= 1 || width <= 0f) return 0
    val step = width / count
    return floor(x / step).toInt().coerceIn(0, count - 1)
}

/** «Гарний» крок сітки осі Y: 1, 2, 5 × 10^n. */
fun niceStep(max: Double, ticks: Int = 5): Double {
    if (max <= 0) return 1.0
    val raw = max / ticks
    val mag = 10.0.pow(floor(log10(raw)))
    val norm = raw / mag
    val nice = when {
        norm <= 1 -> 1.0
        norm <= 2 -> 2.0
        norm <= 5 -> 5.0
        else -> 10.0
    }
    return nice * mag
}
