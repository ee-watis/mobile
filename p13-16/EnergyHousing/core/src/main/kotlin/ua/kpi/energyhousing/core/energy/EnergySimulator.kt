package ua.kpi.energyhousing.core.energy

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Миттєвий стан енергосистеми житлового комплексу (ПР1).
 *
 * @property consumptionKw поточне споживання комплексу, кВт
 * @property solarKw поточна генерація сонячних панелей на дахах, кВт
 * @property batteryPercent заряд спільного акумулятора, %
 * @property indoorTempC середня температура в квартирах, °C
 */
data class EnergySnapshot(
    val consumptionKw: Double,
    val solarKw: Double,
    val batteryPercent: Int,
    val indoorTempC: Double,
) {
    /** Частка споживання, яку покриває власна сонячна генерація, %. */
    val selfSufficiencyPercent: Int
        get() = if (consumptionKw <= 0.0) 100
        else ((solarKw / consumptionKw) * 100).coerceIn(0.0, 100.0).roundToInt()

    /** Потужність, яку доводиться брати із зовнішньої мережі, кВт. */
    val gridKw: Double
        get() = (consumptionKw - solarKw).coerceAtLeast(0.0)
}

/**
 * Симулятор показників лічильників комплексу. Генерує випадкові, але
 * правдоподібні значення, щоб показати динаміку UI без реальних датчиків.
 *
 * @param random джерело випадковості (у тестах передаємо Random з фіксованим seed)
 */
class EnergySimulator(private val random: Random = Random.Default) {

    /** Початкові показники, які видно одразу після запуску застосунку. */
    fun initial(): EnergySnapshot = EnergySnapshot(
        consumptionKw = 182.4,
        solarKw = 64.0,
        batteryPercent = 72,
        indoorTempC = 21.5,
    )

    /** Нове «зчитування» лічильників. */
    fun next(): EnergySnapshot = EnergySnapshot(
        consumptionKw = round1(random.nextDouble(120.0, 260.0)),
        solarKw = round1(random.nextDouble(0.0, 140.0)),
        batteryPercent = random.nextInt(15, 101),
        indoorTempC = round1(random.nextDouble(19.5, 23.5)),
    )

    private fun round1(v: Double) = (v * 10).roundToInt() / 10.0
}
