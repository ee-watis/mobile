package ua.kpi.energyhousing.core.monitoring

import kotlinx.coroutines.delay
import ua.kpi.energyhousing.core.housing.SampleData
import kotlin.math.roundToInt
import kotlin.random.Random

/** Навантаження однієї секції комплексу. */
data class SectionLoad(val name: String, val loadKw: Double, val limitKw: Double) {
    val percent: Int get() = (loadKw / limitKw * 100).roundToInt()
}

/** Зведені дані моніторингу комплексу (Model у MVVM, ПР7). */
data class ComplexStatus(
    val consumptionKw: Double,
    val solarKw: Double,
    val batteryPercent: Int,
    val sections: List<SectionLoad>,
    val alerts: List<String>,
    val updatedAt: String,
)

/** Джерело даних моніторингу. Інтерфейс дозволяє підмінити реалізацію в тестах. */
interface MonitoringService {
    suspend fun fetchStatus(): ComplexStatus
}

/** Виняток «немає зв'язку з диспетчерською». */
class MonitoringException(message: String) : Exception(message)

/**
 * Імітація сервера диспетчерської ЖК: відповідає із затримкою,
 * а при failNext = true повертає помилку зв'язку.
 */
class FakeMonitoringService(
    private val random: Random = Random(7),
    private val delayMs: Long = 1500,
) : MonitoringService {
    var failNext = false
    private var tick = 0

    override suspend fun fetchStatus(): ComplexStatus {
        delay(delayMs)
        if (failNext) throw MonitoringException("Немає зв'язку з диспетчерською ЖК")
        tick++
        val sections = SampleData.sections.map {
            SectionLoad(it.name, (40 + random.nextInt(0, 60)).toDouble(), 100.0)
        }
        val consumption = sections.sumOf { it.loadKw } + 12.0 // + місця загального користування
        val solar = (random.nextInt(30, 130)).toDouble()
        val alerts = buildList {
            sections.filter { it.percent >= 85 }.forEach { add("${it.name}: навантаження ${it.percent} %") }
            if (solar > consumption * 0.6) add("Надлишок сонячної енергії – заряджаємо акумулятор")
        }
        return ComplexStatus(
            consumptionKw = consumption,
            solarKw = solar,
            batteryPercent = random.nextInt(30, 100),
            sections = sections,
            alerts = alerts,
            updatedAt = "12:%02d".format(tick * 5 % 60),
        )
    }
}
