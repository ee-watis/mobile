package ua.kpi.energyhousing.core.energy

import kotlin.math.roundToInt

/**
 * Клас енергоефективності утеплення будинку та відповідна питома
 * потреба в тепловій енергії на опалення, кВт·год/м² на рік.
 */
enum class InsulationClass(val label: String, val heatDemandKwhPerM2: Double) {
    A("A – пасивний будинок", 40.0),
    B("B – енергоефективний", 70.0),
    C("C – сучасний стандарт", 100.0),
    D("D – типова забудова", 150.0),
    E("E – стара забудова", 200.0),
}

/** Вхідні параметри житлового комплексу для розширеного розрахунку (ПР2, просунутий рівень). */
data class ComplexParams(
    val apartments: Int,
    val avgAreaM2: Double,
    val insulation: InsulationClass,
    val solarKwp: Double,
    val heatPumpCop: Double,
    val tariffUahPerKwh: Double,
)

/** Результати розрахунку енергобалансу комплексу. */
data class ComplexReport(
    val totalAreaM2: Double,
    /** Споживання без енергоефективних рішень (старий будинок клас E, котел), кВт·год/рік. */
    val baselineKwh: Double,
    /** Споживання з утепленням і тепловим насосом, кВт·год/рік. */
    val optimizedKwh: Double,
    /** Річна генерація сонячних панелей, кВт·год. */
    val solarYieldKwh: Double,
    /** Скільки енергії потрібно купити з мережі, кВт·год/рік. */
    val netGridKwh: Double,
    val savingsUah: Double,
    val savingsPercent: Int,
    val co2SavedTons: Double,
    val energyClass: Char,
    /** Помісячне споживання з мережі (12 значень), кВт·год. */
    val monthlyGridKwh: List<Double>,
)

/**
 * Бізнес-логіка розрахунків для енергоефективного житлового комплексу.
 * Винесена в окремий модуль :core, щоб UI лише відображав результат.
 */
object EnergyCalculator {

    /** Середнє побутове споживання електроенергії однією квартирою, кВт·год/рік. */
    const val HOUSEHOLD_KWH_PER_APARTMENT = 2400.0

    /** Середня річна генерація 1 кВт пік сонячних панелей в Україні, кВт·год. */
    const val SOLAR_YIELD_PER_KWP = 1150.0

    /** ККД газового котла / електрокотла для базового сценарію. */
    const val BOILER_EFFICIENCY = 0.9

    /** Коефіцієнт викидів CO₂ енергосистеми, кг/кВт·год. */
    const val CO2_KG_PER_KWH = 0.37

    /** Розподіл опалювального навантаження за місяцями (сума = 1). */
    private val heatingShare = listOf(0.19, 0.16, 0.13, 0.07, 0.02, 0.0, 0.0, 0.0, 0.02, 0.08, 0.14, 0.19)

    /** Розподіл сонячної генерації за місяцями (сума = 1). */
    private val solarShare = listOf(0.03, 0.05, 0.08, 0.10, 0.12, 0.13, 0.13, 0.12, 0.09, 0.07, 0.04, 0.04)

    /**
     * Базовий рівень: один параметр – площа квартири.
     * Повертає річну потребу в теплі для класу B, кВт·год.
     */
    fun heatingDemandBasic(areaM2: Double): Double =
        areaM2 * InsulationClass.B.heatDemandKwhPerM2

    /**
     * Середній рівень: декілька параметрів.
     * Річна вартість енергії квартири = (тепло + побут) × тариф, грн.
     */
    fun apartmentCostMedium(areaM2: Double, heatDemandKwhPerM2: Double, tariffUahPerKwh: Double): Double {
        val heat = areaM2 * heatDemandKwhPerM2
        return (heat + HOUSEHOLD_KWH_PER_APARTMENT) * tariffUahPerKwh
    }

    /** Енергетичний клас будинку за питомим споживанням з мережі, кВт·год/м². */
    fun energyClassFor(kwhPerM2: Double): Char = when {
        kwhPerM2 <= 50 -> 'A'
        kwhPerM2 <= 90 -> 'B'
        kwhPerM2 <= 130 -> 'C'
        kwhPerM2 <= 180 -> 'D'
        kwhPerM2 <= 230 -> 'E'
        kwhPerM2 <= 280 -> 'F'
        else -> 'G'
    }

    /**
     * Просунутий рівень: повний енергобаланс комплексу.
     * Порівнює «старий» сценарій (клас E + котел) з енергоефективним
     * (обране утеплення + тепловий насос + сонячні панелі).
     */
    fun analyzeComplex(p: ComplexParams): ComplexReport {
        require(p.apartments > 0) { "Кількість квартир має бути більше нуля" }
        require(p.avgAreaM2 > 0) { "Площа має бути більше нуля" }
        require(p.heatPumpCop >= 1.0) { "COP теплового насоса не може бути меншим за 1" }

        val area = p.apartments * p.avgAreaM2
        val household = p.apartments * HOUSEHOLD_KWH_PER_APARTMENT

        val baselineHeat = area * InsulationClass.E.heatDemandKwhPerM2 / BOILER_EFFICIENCY
        val baseline = baselineHeat + household

        val optimizedHeat = area * p.insulation.heatDemandKwhPerM2 / p.heatPumpCop
        val optimized = optimizedHeat + household

        val solar = p.solarKwp * SOLAR_YIELD_PER_KWP

        // Помісячний баланс: побут рівномірно, опалення за сезонністю, мінус сонце
        val monthly = (0 until 12).map { m ->
            val demand = household / 12 + optimizedHeat * heatingShare[m]
            (demand - solar * solarShare[m]).coerceAtLeast(0.0)
        }
        val net = monthly.sum()

        val savedKwh = baseline - net
        return ComplexReport(
            totalAreaM2 = area,
            baselineKwh = baseline,
            optimizedKwh = optimized,
            solarYieldKwh = solar,
            netGridKwh = net,
            savingsUah = savedKwh * p.tariffUahPerKwh,
            savingsPercent = ((savedKwh / baseline) * 100).roundToInt(),
            co2SavedTons = savedKwh * CO2_KG_PER_KWH / 1000.0,
            energyClass = energyClassFor(net / area),
            monthlyGridKwh = monthly,
        )
    }
}
