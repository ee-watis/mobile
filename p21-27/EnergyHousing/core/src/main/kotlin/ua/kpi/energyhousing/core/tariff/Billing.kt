package ua.kpi.energyhousing.core.tariff

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.math.BigDecimal
import java.math.RoundingMode

/** Тарифний план мешканця. Ставки задаються параметрами, бо вони змінюються рішеннями регулятора. */
data class TariffPlan(
    val dayRate: Double = 4.32,
    val nightFactor: Double = 0.5,
    val heatingRate: Double = 2.64,
    val heatingLimitKwh: Int = 2_000,
)

data class Bill(val dayKwh: Int, val nightKwh: Int, val cheapKwh: Int, val amount: BigDecimal, val savedByNight: BigDecimal)

/**
 * Бізнес-логіка, яку перевіряють юніт-тести ПР25: рахунок за двозонним лічильником
 * з пільговим обсягом для електроопалення.
 */
object BillingCalculator {
    fun bill(dayKwh: Int, nightKwh: Int, electricHeating: Boolean, plan: TariffPlan = TariffPlan()): Bill {
        require(dayKwh >= 0 && nightKwh >= 0) { "Споживання не може бути від'ємним" }
        val total = dayKwh + nightKwh
        val cheap = if (electricHeating) minOf(total, plan.heatingLimitKwh) else 0
        // Пільговий обсяг ділиться між зонами пропорційно до фактичного споживання
        val cheapDay = if (total == 0) 0.0 else cheap.toDouble() * dayKwh / total
        val cheapNight = cheap - cheapDay
        fun cost(day: Double, night: Double, rate: Double) = day * rate + night * rate * plan.nightFactor
        val sum = cost(cheapDay, cheapNight, plan.heatingRate) + cost(dayKwh - cheapDay, nightKwh - cheapNight, plan.dayRate)
        val withoutZones = cheap * plan.heatingRate + (total - cheap) * plan.dayRate
        return Bill(dayKwh, nightKwh, cheap, money(sum), money(withoutZones - sum))
    }

    fun money(v: Double): BigDecimal = BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP)
}

/** Перевірка нового показання лічильника. */
object MeterRules {
    const val MAX_MONTH = 3_000
    const val MAX_VALUE = 999_999

    /** Споживання з урахуванням переходу шестирозрядного лічильника через нуль. */
    fun consumption(previous: Int, current: Int): Int =
        if (current >= previous) current - previous else current + MAX_VALUE + 1 - previous

    fun error(previous: Int, text: String): String? {
        val v = text.trim().toIntOrNull() ?: return "Введіть ціле число"
        return when {
            v !in 0..MAX_VALUE -> "Показання має від 1 до 6 цифр"
            consumption(previous, v) > MAX_MONTH ->
                if (v < previous) "Менше за попереднє ($previous)" else "Споживання понад $MAX_MONTH кВт·год – перевірте цифри"
            else -> null
        }
    }
}

data class Apartment(val number: Int, val place: String, val previous: Int)
data class MeterReading(val apartment: Int, val value: Int)

/** Джерело даних екранів ПР25. У тестах підміняється фейком – UI перевіряється без мережі. */
interface MeterRepository {
    suspend fun apartments(): List<Apartment>
    /** Кидає виняток, якщо сервер недоступний. */
    suspend fun send(reading: MeterReading)
}

/** Стан надсилання пакета показань. */
sealed interface SyncState {
    data object Idle : SyncState
    data class Sending(val done: Int, val total: Int, val attempt: Int) : SyncState
    data class Finished(val sent: List<MeterReading>, val failed: List<MeterReading>) : SyncState
}

/**
 * Надсилає чергу показань по одному; невдалі повторює з експоненційною затримкою.
 * @param retryable чи є сенс повторювати після цієї помилки (відмову сервера «вже подано» повтор не виправить)
 */
class SyncEngine(
    private val repo: MeterRepository,
    private val attempts: Int = 3,
    private val baseDelayMs: Long = 500,
    private val retryable: (Exception) -> Boolean = { true },
) {
    init { require(attempts >= 1) }

    fun sync(queue: List<MeterReading>): Flow<SyncState> = flow {
        val sent = mutableListOf<MeterReading>()
        val failed = mutableListOf<MeterReading>()
        for (r in queue) {
            var ok = false
            for (attempt in 1..attempts) {
                emit(SyncState.Sending(sent.size + failed.size, queue.size, attempt))
                var again = true
                ok = try { repo.send(r); true } catch (e: CancellationException) { throw e } catch (e: Exception) { again = retryable(e); false }
                if (ok || !again) break
                if (attempt < attempts) delay(baseDelayMs shl (attempt - 1))
            }
            if (ok) sent += r else failed += r
        }
        emit(SyncState.Finished(sent, failed))
    }
}
