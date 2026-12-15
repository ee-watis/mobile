package ua.kpi.energyhousing.core.sensors

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * ПР17: типи датчиків, з якими працює застосунок «ЕкоДім».
 *
 * Частина датчиків – апаратні датчики телефону (світло, акселерометр, гіроскоп, магнітометр, барометр).
 * Інша частина – «віртуальні» датчики вводно-розподільного пристрою (ВРП) будинку: температура щитової,
 * напруга і струм вводу. На телефоні їх немає, тому вони імітуються так, ніби дані надходять
 * від IoT-модуля кіберфізичної системи. Для кожного типу задано фізично можливий діапазон –
 * за ним перевіряється коректність показань.
 *
 * @param axes кількість осей (1 – скалярне значення, 3 – вектор x, y, z)
 * @param min мінімальне фізично можливе значення (для 3-осьових – для кожної осі)
 * @param max максимальне фізично можливе значення
 * @param virtual true – датчик ВРП (імітація IoT), false – апаратний датчик телефону
 */
enum class SensorType(
    val title: String,
    val unit: String,
    val axes: Int,
    val min: Float,
    val max: Float,
    val description: String,
    val virtual: Boolean = false,
) {
    LIGHT("Освітленість", "лк", 1, 0f, 120_000f,
        "Датчик світла: автоматичне керування освітленням сходових клітин і під'їздів"),
    ACCELEROMETER("Акселерометр", "м/с²", 3, -80f, 80f,
        "Прискорення по осях x, y, z: вібрація насосів ІТП, нахил сонячних панелей"),
    GYROSCOPE("Гіроскоп", "рад/с", 3, -35f, 35f,
        "Кутова швидкість обертання: поворот трекера СЕС, удари й коливання обладнання"),
    MAGNETOMETER("Магнітометр", "мкТл", 3, -2000f, 2000f,
        "Магнітне поле: орієнтація панелей за компасом, поле біля кабельних трас"),
    PRESSURE("Барометр", "гПа", 1, 300f, 1100f,
        "Атмосферний тиск: прогноз погоди для планування генерації СЕС"),
    TEMPERATURE("Температура щитової", "°C", 1, -40f, 125f,
        "Температура у щитовій ВРП (IoT-модуль): перегрів шин і автоматів", virtual = true),
    VOLTAGE("Напруга вводу", "В", 1, 0f, 400f,
        "Фазна напруга на вводі будинку: норма 230 В ± 10 % (207–253 В)", virtual = true),
    CURRENT("Струм вводу", "А", 1, 0f, 630f,
        "Струм фази на вводі будинку: навантаження комплексу", virtual = true);

    /** Діапазон для графіків (типові, а не граничні значення). */
    val chartMax: Float
        get() = when (this) {
            LIGHT -> 400f
            ACCELEROMETER -> 15f
            GYROSCOPE -> 3f
            MAGNETOMETER -> 80f
            PRESSURE -> 1100f
            TEMPERATURE -> 60f
            VOLTAGE -> 280f
            CURRENT -> 400f
        }
}

/** Звідки надійшло показання: з апаратного датчика телефону чи з імітатора. */
enum class SensorOrigin(val title: String) { PHONE("датчик телефону"), SIMULATED("імітація") }

/**
 * Одне показання датчика.
 * @param values значення по осях (1 або 3 числа)
 * @param timestampMs час показання, мс
 */
data class SensorSample(
    val type: SensorType,
    val values: List<Float>,
    val timestampMs: Long,
    val origin: SensorOrigin = SensorOrigin.SIMULATED,
) {
    /** Скалярне значення: для 1-осьових – саме значення, для 3-осьових – модуль вектора. */
    val value: Float get() = if (values.size == 1) values[0] else magnitude(values)
}

fun magnitude(v: List<Float>): Float = sqrt(v.sumOf { (it * it).toDouble() }).toFloat()

/** Результат перевірки показання. */
sealed interface SampleCheck {
    data object Valid : SampleCheck
    data class Invalid(val reason: String) : SampleCheck
}

/**
 * Базова перевірка коректності показань (домашнє завдання ПР17).
 * Дані датчиків бувають «шумними», з пропусками або фізично неможливими значеннями,
 * тому перед відображенням кожне показання проходить перевірку.
 */
object SensorValidator {
    fun check(sample: SensorSample, previousTimestamp: Long? = null): SampleCheck {
        val t = sample.type
        if (sample.values.size != t.axes) return SampleCheck.Invalid("очікувалося осей: ${t.axes}, отримано ${sample.values.size}")
        if (sample.values.any { it.isNaN() || it.isInfinite() }) return SampleCheck.Invalid("NaN або нескінченність")
        sample.values.firstOrNull { it < t.min || it > t.max }?.let {
            return SampleCheck.Invalid("значення $it поза діапазоном ${t.min}…${t.max} ${t.unit}")
        }
        if (previousTimestamp != null && sample.timestampMs < previousTimestamp) return SampleCheck.Invalid("час показання менший за попередній")
        return SampleCheck.Valid
    }
}

/**
 * Фільтр нижніх частот (експоненційне згладжування): out = out + α·(in − out).
 * Прибирає дрібний шум датчика; що менше α, то плавніший, але «повільніший» сигнал.
 */
class LowPassFilter(private val alpha: Float = 0.25f) {
    init { require(alpha in 0f..1f) { "alpha має бути в межах 0..1" } }
    private var state: FloatArray? = null

    fun apply(values: List<Float>): List<Float> {
        val s = state
        if (s == null || s.size != values.size) {
            state = values.toFloatArray()
            return values
        }
        for (i in values.indices) s[i] = s[i] + alpha * (values[i] - s[i])
        return s.toList()
    }

    fun reset() { state = null }
}

/** Стан значення відносно порогів. */
enum class ThresholdStatus(val title: String) { NORMAL("норма"), LOW("нижче порогу"), HIGH("вище порогу") }

/** Порогові значення для датчика: null – межа не задана. */
data class ThresholdRule(val type: SensorType, val min: Float? = null, val max: Float? = null) {
    fun status(value: Float): ThresholdStatus = when {
        max != null && value > max -> ThresholdStatus.HIGH
        min != null && value < min -> ThresholdStatus.LOW
        else -> ThresholdStatus.NORMAL
    }

    companion object {
        /** Типові пороги для житлового комплексу. */
        fun defaults(): Map<SensorType, ThresholdRule> = mapOf(
            SensorType.LIGHT to ThresholdRule(SensorType.LIGHT, min = 50f, max = 350f),
            SensorType.ACCELEROMETER to ThresholdRule(SensorType.ACCELEROMETER, max = 11f),
            SensorType.GYROSCOPE to ThresholdRule(SensorType.GYROSCOPE, max = 1.5f),
            SensorType.MAGNETOMETER to ThresholdRule(SensorType.MAGNETOMETER, max = 70f),
            SensorType.PRESSURE to ThresholdRule(SensorType.PRESSURE, min = 990f),
            SensorType.TEMPERATURE to ThresholdRule(SensorType.TEMPERATURE, max = 45f),
            SensorType.VOLTAGE to ThresholdRule(SensorType.VOLTAGE, min = 207f, max = 253f),
            SensorType.CURRENT to ThresholdRule(SensorType.CURRENT, max = 220f),
        )
    }
}

/** Рядок таблиці панелі моніторингу. */
data class SensorRow(val sample: SensorSample, val status: ThresholdStatus)

enum class SensorSort(val title: String) {
    TYPE("За типом"),
    VALUE_DESC("Значення ↓"),
    VALUE_ASC("Значення ↑"),
    TIME_DESC("Спочатку нові"),
}

/**
 * Запит до таблиці показань (просунутий рівень ПР17): фільтр за типами датчиків,
 * за діапазоном значень, «лише перевищення» і сортування.
 */
data class SensorQuery(
    val types: Set<SensorType> = SensorType.entries.toSet(),
    val onlyAlerts: Boolean = false,
    val minValue: Float? = null,
    val maxValue: Float? = null,
    val sort: SensorSort = SensorSort.TIME_DESC,
) {
    fun apply(rows: List<SensorRow>): List<SensorRow> {
        val filtered = rows.filter { r ->
            r.sample.type in types &&
                (!onlyAlerts || r.status != ThresholdStatus.NORMAL) &&
                (minValue == null || r.sample.value >= minValue) &&
                (maxValue == null || r.sample.value <= maxValue)
        }
        return when (sort) {
            SensorSort.TYPE -> filtered.sortedWith(compareBy<SensorRow> { it.sample.type.ordinal }.thenByDescending { it.sample.timestampMs })
            SensorSort.VALUE_DESC -> filtered.sortedByDescending { it.sample.value }
            SensorSort.VALUE_ASC -> filtered.sortedBy { it.sample.value }
            SensorSort.TIME_DESC -> filtered.sortedByDescending { it.sample.timestampMs }
        }
    }
}

/** Миттєва потужність трифазного вводу, кВт: P = 3 · Uф · I · cos φ. */
fun threePhasePowerKw(phaseVoltage: Float, current: Float, cosPhi: Float = 0.95f): Float =
    3f * phaseVoltage * current * cosPhi / 1000f

/**
 * Детермінований імітатор датчиків. Використовується, коли на пристрої (або в емуляторі)
 * немає відповідного апаратного датчика, а також для віртуальних датчиків ВРП.
 * Значення залежать лише від номера тіку, тож сценарії відтворювані:
 * – напруга має «стрибок» до 258 В на тіках 7–9 кожні 40 тіків;
 * – температура щитової поступово зростає і на 12-му тіку перевищує 45 °C, потім охолоджується;
 * – освітленість змінюється як «день/ніч» і періодично падає нижче 50 лк.
 */
class SensorSimulator(private val startMs: Long = 1_765_000_000_000L, private val periodMs: Long = 500) {

    fun sample(type: SensorType, tick: Int): SensorSample {
        val t = tick.toDouble()
        val values: List<Float> = when (type) {
            SensorType.LIGHT -> listOf((165 + 140 * sin(t / 4.0) + 6 * sin(t * 1.7)).toFloat().coerceAtLeast(0f))
            SensorType.ACCELEROMETER -> listOf(
                (2.2 * sin(t / 3.0)).toFloat(),
                (1.6 * cos(t / 4.0)).toFloat(),
                (9.3 + 0.25 * sin(t * 1.3)).toFloat(),
            )
            SensorType.GYROSCOPE -> listOf(
                (0.35 * sin(t / 2.0)).toFloat(),
                (0.22 * cos(t / 2.5)).toFloat(),
                (if (tick % 15 in 5..6) 1.9 else 0.12 * sin(t)).toFloat(),
            )
            SensorType.MAGNETOMETER -> {
                val heading = (t * 9.0) * PI / 180
                listOf((30 * cos(heading)).toFloat(), (-30 * sin(heading)).toFloat(), (-38f + sin(t).toFloat()))
            }
            SensorType.PRESSURE -> listOf((1012 + 4 * sin(t / 10.0)).toFloat())
            SensorType.TEMPERATURE -> {
                val phase = tick % 30
                val v = if (phase <= 15) 33.0 + phase * 1.05 else 48.75 - (phase - 15) * 1.0
                listOf((v + 0.2 * sin(t * 2.1)).toFloat())
            }
            SensorType.VOLTAGE -> {
                val spike = tick % 40 in 7..9
                listOf((if (spike) 258.0 + (tick % 40 - 7) else 229.5 + 3.5 * sin(t / 3.0)).toFloat())
            }
            SensorType.CURRENT -> listOf((172 + 58 * sin(t / 6.0) + 9 * sin(t * 1.1)).toFloat().coerceAtLeast(0f))
        }
        return SensorSample(type, values, startMs + tick * periodMs, SensorOrigin.SIMULATED)
    }
}

/** Допоміжне: |a − b| для порівняння float у тестах і логіці. */
internal fun Float.near(other: Float, eps: Float = 1e-3f) = abs(this - other) <= eps
