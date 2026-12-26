package ua.kpi.ecodim.domain

import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

data class Battery(
    val capacityKwh: Double = 160.0,
    val maxPowerKw: Double = 50.0,
    val minSoc: Double = 0.10,
    val efficiency: Double = 0.95,
)

data class HourBalance(
    val start: Long,
    val solarKw: Double,
    val loadKw: Double,
    /** Додатне – заряджання, від'ємне – віддача в будинок. */
    val batteryKw: Double,
    val socKwh: Double,
) {
    val gridKw: Double get() = loadKw - solarKw + batteryKw
}

data class SolarPlan(
    val hours: List<HourBalance>,
    val generatedKwh: Double,
    val consumedKwh: Double,
    val gridKwh: Double,
    val savedUah: Double,
    val bestStart: Long?,
) {
    val selfSufficiency: Double get() = if (consumedKwh <= 0) 0.0 else (1 - gridKwh / consumedKwh).coerceIn(0.0, 1.0)
}

object SolarPlanner {
    const val LATITUDE = 50.45
    const val LONGITUDE = 30.52
    private const val PERFORMANCE_RATIO = 0.85
    private const val TEMP_COEFFICIENT = -0.004
    private const val NOCT = 45.0
    const val BEST_WINDOW_HOURS = 3

    /** Потужність станції, кВт, за опроміненням [radiation], Вт/м², і температурою повітря. */
    fun power(kwp: Double, radiation: Double, airTemp: Double): Double {
        if (radiation <= 0) return 0.0
        val cell = airTemp + (NOCT - 20) / 800 * radiation
        val p = kwp * radiation / 1000 * PERFORMANCE_RATIO * (1 + TEMP_COEFFICIENT * (cell - 25))
        return p.coerceIn(0.0, kwp)
    }

    /** Опромінення горизонтальної поверхні за ясного неба, Вт/м². */
    fun clearSky(at: Long): Double {
        val t = Instant.ofEpochMilli(at).atZone(ZoneOffset.UTC)
        val declination = Math.toRadians(23.45) * sin(2 * PI * (284 + t.dayOfYear) / 365)
        val solarHour = t.hour + t.minute / 60.0 + LONGITUDE / 15
        val angle = Math.toRadians(15 * (solarHour - 12))
        val lat = Math.toRadians(LATITUDE)
        val height = asin(sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(angle))
        return if (height <= 0) 0.0 else 1000 * 0.95 * sin(height).pow(1.15)
    }

    fun isNight(hour: Int) = hour >= 23 || hour < 7
    private fun isEveningPeak(hour: Int) = hour in 17..22

    /**
     * Погодинний баланс доби. Накопичувач бере надлишок сонця, вночі добирає заряд за нічним тарифом
     * (залишаючи місце під денний надлишок) і віддає енергію у вечірній пік.
     */
    fun plan(weather: List<WeatherHour>, kwp: Double, loadByHour: List<Double>, tariff: Tariff, battery: Battery = Battery()): SolarPlan {
        require(loadByHour.size == 24) { "Профіль навантаження має містити 24 години" }
        val floor = battery.capacityKwh * battery.minSoc
        val hours = weather.map { it.start.toKyiv().hour }
        val solar = weather.map { power(kwp, it.radiation, it.temperature) }
        val expectedSurplus = solar.indices.sumOf { (solar[it] - loadByHour[hours[it]]).coerceAtLeast(0.0) }
        val nightTarget = (battery.capacityKwh - expectedSurplus * battery.efficiency).coerceAtLeast(floor)

        var soc = floor
        var saved = 0.0
        val result = weather.indices.map { i ->
            val hour = hours[i]
            val load = loadByHour[hour]
            val net = load - solar[i]
            val flow = when {
                net < 0 -> minOf(-net, battery.maxPowerKw, (battery.capacityKwh - soc) / battery.efficiency)
                hour < 7 && soc < nightTarget -> minOf(battery.maxPowerKw, (nightTarget - soc) / battery.efficiency)
                isEveningPeak(hour) -> {
                    val hoursLeft = 23 - hour
                    -minOf(net, battery.maxPowerKw, (soc - floor) * battery.efficiency / hoursLeft)
                }
                else -> 0.0
            }
            soc += if (flow >= 0) flow * battery.efficiency else flow / battery.efficiency

            val price = if (isNight(hour)) tariff.night else tariff.day
            val before = load * price
            val after = (net + flow).coerceAtLeast(0.0) * price
            saved += before - after
            HourBalance(weather[i].start, solar[i], load, flow, soc)
        }
        return SolarPlan(
            hours = result,
            generatedKwh = result.sumOf { it.solarKw },
            consumedKwh = result.sumOf { it.loadKw },
            gridKwh = result.sumOf { it.gridKw.coerceAtLeast(0.0) },
            savedUah = saved,
            bestStart = bestWindow(result),
        )
    }

    /** Початок трьох годин поспіль із найбільшою генерацією; похмурого дня або вночі такого вікна немає. */
    fun bestWindow(hours: List<HourBalance>): Long? = hours
        .windowed(BEST_WINDOW_HOURS)
        .maxByOrNull { w -> w.sumOf { it.solarKw } }
        ?.takeIf { w -> w.sumOf { it.solarKw } > 1.0 }
        ?.first()?.start
}
