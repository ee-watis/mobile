package ua.kpi.energyhousing.core.streams

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Показання датчика потужності. kw = null – датчик не надіслав даних. */
data class SensorReading(val tick: Int, val kw: Double?) {
    val label: String get() = "t+${tick * 5} хв"
}

/** Виняток збою датчика (обрив зв'язку з лічильником). */
class SensorException(message: String) : Exception(message)

/** Оброблена точка середнього рівня ПР13: потужність, енергія за інтервал і вартість. */
data class ProcessedPoint(val tick: Int, val kw: Double, val kwh: Double, val costUah: Double, val overThreshold: Boolean)

/**
 * Імітація датчиків комплексу для ПР13. Усі потоки детерміновані (без Random), тому
 * результати відтворювані. Один «тік» – 5 хв модельного часу, у реальному часі – [periodMs].
 */
class EnergySensors(private val periodMs: Long = 1_000) {

    /** Потужність будинку на тіку: ранковий пік + невеликі коливання. */
    fun houseKw(tick: Int): Double = r1(42 + 18 * sin(tick / 3.0) + (tick * 7 % 5))

    /**
     * Базовий рівень: «холодний» скінченний потік. Кожен collect запускає генерацію заново
     * з першого показання – код у flow { } виконується лише для активного збирача.
     */
    fun meter(points: Int = 10): Flow<SensorReading> = flow {
        for (t in 1..points) {
            delay(periodMs)
            emit(SensorReading(t, houseKw(t)))
        }
    }

    /**
     * Середній рівень: «брудний» потік, як від реального лічильника: кожне 4-те показання
     * відсутнє (null), на 6-му – стрибок до від'ємного значення, а на [failAt] датчик обривається.
     */
    fun noisyMeter(points: Int = 14, failAt: Int? = null): Flow<SensorReading> = flow {
        for (t in 1..points) {
            delay(periodMs)
            if (t == failAt) throw SensorException("Лічильник секції A не відповідає (тік $t)")
            val kw = when {
                t % 4 == 0 -> null
                t == 6 -> -999.0
                else -> houseKw(t)
            }
            emit(SensorReading(t, kw))
        }
    }

    /** Генерація СЕС на тіку модельного дня: синусоїда від 0 до ~95 кВт. */
    fun solarKw(tick: Int): Double = r1(max(0.0, 95 * sin(PI * ((tick % 48) - 6) / 36.0)))

    /** Споживання комплексу на тіку. */
    fun consumptionKw(tick: Int): Double = r1(70 + 25 * sin(tick / 4.0) + (tick * 3 % 7))

    /** Прогноз генерації (для zip з фактом): трохи завищений відносно факту. */
    fun forecastSolarKw(tick: Int): Double = r1(solarKw(tick) * 1.08 + 1.5)

    private fun r1(v: Double) = (v * 10).roundToInt() / 10.0
}

/**
 * Конвеєр обробки середнього рівня: filter відкидає відсутні та неможливі значення,
 * map перетворює потужність у енергію за 5 хв і вартість. Помилки обробляє catch у ViewModel.
 */
fun Flow<SensorReading>.toProcessed(tariff: Double, threshold: Double): Flow<ProcessedPoint> =
    filter { it.kw != null && it.kw in 0.0..500.0 }
        .map { r ->
            val kw = r.kw!!
            val kwh = kw * 5 / 60
            ProcessedPoint(r.tick, kw, (kwh * 100).roundToInt() / 100.0, (kwh * tariff * 100).roundToInt() / 100.0, kw > threshold)
        }

/** Енергобаланс просунутого рівня в один момент часу. */
data class EnergyBalance(
    val tick: Int,
    val solarKw: Double,
    val consumptionKw: Double,
    val batterySoc: Double,
    val batteryKw: Double,
    val gridKw: Double,
) {
    /** Додатне gridKw – імпорт з мережі, від'ємне – віддача в мережу. */
    val exporting: Boolean get() = gridKw < 0
}

/**
 * Модель накопичувача: надлишок СЕС заряджає батарею (до 100 кВт), дефіцит – розряджає.
 * Ємність 200 кВт·год, тривалість кроку [hours] (за замовчуванням 5 хв). Чиста функція – для оператора scan.
 */
object BatteryModel {
    const val CAPACITY_KWH = 200.0
    const val MAX_KW = 100.0

    fun step(prev: EnergyBalance?, tick: Int, solar: Double, consumption: Double, hours: Double = 5.0 / 60): EnergyBalance {
        val soc = prev?.batterySoc ?: 50.0
        val surplus = solar - consumption
        val energyRoomKwh = (if (surplus > 0) (100 - soc) else soc) / 100 * CAPACITY_KWH
        val maxByEnergy = energyRoomKwh / hours // кВт, які вмістяться за крок
        val batteryKw = (if (surplus > 0) minOf(surplus, MAX_KW, maxByEnergy) else -minOf(-surplus, MAX_KW, maxByEnergy))
        val newSoc = (soc + batteryKw * hours / CAPACITY_KWH * 100).coerceIn(0.0, 100.0)
        val grid = consumption - solar + batteryKw
        return EnergyBalance(tick, solar, consumption, (newSoc * 10).roundToInt() / 10.0, (batteryKw * 10).roundToInt() / 10.0, (grid * 10).roundToInt() / 10.0)
    }
}
