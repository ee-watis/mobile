package ua.kpi.energyhousing.core.energy

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Зона навантаження: визначає колір і темп анімації індикаторів (ПР21). */
enum class LoadZone(val title: String, val upToPct: Float) {
    LOW("Низьке", 35f), NORMAL("Нормальне", 65f), HIGH("Підвищене", 85f), CRITICAL("Критичне", Float.MAX_VALUE);

    companion object {
        fun of(pct: Float): LoadZone = entries.first { pct <= it.upToPct }
    }
}

enum class Trend(val sign: String, val title: String) {
    UP("▲", "зростає"), DOWN("▼", "спадає"), FLAT("●", "без змін");

    companion object {
        /** Зміни, менші за eps, вважаємо шумом – інакше стрілка постійно «миготить». */
        fun of(previous: Float, current: Float, eps: Float = 1f): Trend = when {
            current - previous > eps -> UP
            previous - current > eps -> DOWN
            else -> FLAT
        }
    }
}

/** Що змінює користувач (або датчик): сонце, кут панелі, споживання; заряд змінюється сам. */
data class FlowInputs(val sunPct: Float = 80f, val panelTilt: Float = 35f, val loadKw: Float = 60f, val batteryPct: Float = 55f)

/**
 * Баланс потужностей комплексу, кВт.
 * batteryKw > 0 – акумулятор заряджається, < 0 – віддає енергію;
 * gridKw > 0 – купуємо з мережі, < 0 – продаємо надлишок.
 */
data class FlowBalance(val solarKw: Float, val loadKw: Float, val batteryKw: Float, val gridKw: Float) {
    /** Яку частку споживання покривають власні джерела, %. */
    val autonomyPct: Float get() = if (loadKw <= 0f) 100f else ((loadKw - gridKw.coerceAtLeast(0f)) / loadKw * 100f).coerceIn(0f, 100f)
}

/** Модель перетоків «СЕС – будинок – акумулятор – мережа» для дашборда ПР21. */
object EnergyFlowModel {
    const val SOLAR_PEAK_KW = 120f
    const val LOAD_MAX_KW = 150f
    const val BATTERY_KWH = 200f
    const val BATTERY_MAX_KW = 50f
    const val BATTERY_RESERVE_PCT = 10f
    private const val OPTIMAL_TILT = 35.0

    /** Генерація: сонце × косинус відхилення панелі від оптимального кута. */
    fun solarKw(sunPct: Float, tiltDeg: Float): Float {
        val k = cos((tiltDeg - OPTIMAL_TILT) * PI / 180).coerceAtLeast(0.0)
        return (SOLAR_PEAK_KW * sunPct.coerceIn(0f, 100f) / 100f * k).toFloat()
    }

    fun balance(i: FlowInputs): FlowBalance {
        val solar = solarKw(i.sunPct, i.panelTilt)
        val load = i.loadKw.coerceIn(0f, LOAD_MAX_KW)
        val surplus = solar - load
        val battery = when {
            surplus > 0 && i.batteryPct < 100f -> surplus.coerceAtMost(BATTERY_MAX_KW)
            surplus < 0 && i.batteryPct > BATTERY_RESERVE_PCT -> surplus.coerceAtLeast(-BATTERY_MAX_KW)
            else -> 0f
        }
        // Закон збереження: СЕС + мережа = споживання + заряд акумулятора
        return FlowBalance(solar, load, battery, load + battery - solar)
    }

    /** Новий стан через hours годин: заряд акумулятора змінюється відповідно до балансу. */
    fun step(i: FlowInputs, hours: Float): FlowInputs {
        val delta = balance(i).batteryKw * hours / BATTERY_KWH * 100f
        val floor = minOf(BATTERY_RESERVE_PCT, i.batteryPct)
        return i.copy(batteryPct = (i.batteryPct + delta).coerceIn(floor, 100f))
    }

    /** Імітація навантаження будинку для «живих» індикаторів (без Random – сценарій відтворюваний). */
    fun simulatedLoadKw(tick: Int): Float {
        val wave = 68 + 34 * sin(tick / 5.0) + 14 * sin(tick / 1.9)
        val peak = if (tick % 24 in 15..18) 26 else 0
        return (wave + peak).toFloat().coerceIn(8f, LOAD_MAX_KW)
    }

    /** Вібрація кріплення: наскільки модуль прискорення відрізняється від g, м/с². */
    fun vibration(ax: Float, ay: Float, az: Float): Float =
        abs(kotlin.math.sqrt(ax * ax + ay * ay + az * az) - 9.80665f)
}
