package ua.kpi.energyhousing.core.net

/**
 * Годинник, спільний для клієнта і сервера-заглушки. Зсув часу (offset) дозволяє
 * на занятті показати, що станеться після закінчення терміну дії токена,
 * не чекаючи 15 хвилин реального часу.
 */
object DemoClock {
    @Volatile var offsetMs: Long = 0

    fun nowMs(): Long = System.currentTimeMillis() + offsetMs
    fun nowSec(): Long = nowMs() / 1000

    fun travel(minutes: Int) { offsetMs += minutes * 60_000L }
    fun reset() { offsetMs = 0 }
}
