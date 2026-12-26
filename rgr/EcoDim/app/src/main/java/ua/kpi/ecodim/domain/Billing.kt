package ua.kpi.ecodim.domain

import java.time.YearMonth

data class Bill(val usage: MonthUsage, val dayCost: Double, val nightCost: Double, val singleZoneCost: Double) {
    val total: Double get() = dayCost + nightCost
    val saved: Double get() = singleZoneCost - total
}

object Billing {
    fun bill(usage: MonthUsage, tariff: Tariff) = Bill(
        usage = usage,
        dayCost = usage.dayKwh * tariff.day,
        nightCost = usage.nightKwh * tariff.night,
        singleZoneCost = usage.total * tariff.day,
    )

    /** Лічильник накопичує, тому споживання місяця – різниця двох сусідніх показів. */
    fun usage(readings: List<MeterReading>): List<MonthUsage> = readings
        .sortedBy { it.period }
        .zipWithNext()
        .filter { (a, b) -> b.period == a.period.plusMonths(1) }
        .map { (a, b) -> MonthUsage(b.period, b.dayKwh - a.dayKwh, b.nightKwh - a.nightKwh) }
}

sealed interface ReadingCheck {
    data class Ok(val reading: MeterReading) : ReadingCheck
    /** Значення можливе, але незвичне: мешканець має підтвердити його ще раз. */
    data class Suspicious(val reading: MeterReading, val reason: String) : ReadingCheck
    data class Invalid(val dayError: String?, val nightError: String?) : ReadingCheck
}

object ReadingValidator {
    private const val SUSPICIOUS_FACTOR = 2.5

    fun check(
        dayText: String,
        nightText: String,
        apartment: Int,
        period: YearMonth,
        previous: MeterReading?,
        averageMonth: Double,
    ): ReadingCheck {
        val day = parse(dayText)
        val night = parse(nightText)
        val dayError = error(day, dayText, previous?.dayKwh)
        val nightError = error(night, nightText, previous?.nightKwh)
        if (day == null || night == null || dayError != null || nightError != null)
            return ReadingCheck.Invalid(dayError, nightError)

        val reading = MeterReading(apartment, period, day, night, synced = false)
        val used = day + night - (previous?.let { it.dayKwh + it.nightKwh } ?: (day + night))
        return if (averageMonth > 0 && used > averageMonth * SUSPICIOUS_FACTOR)
            ReadingCheck.Suspicious(reading, "За місяць виходить ${used.fmt(0)} кВт·год, а зазвичай близько ${averageMonth.fmt(0)}.")
        else ReadingCheck.Ok(reading)
    }

    fun parse(text: String): Double? = text.trim().replace(" ", "").replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun error(value: Double?, text: String, previous: Double?): String? = when {
        text.isBlank() -> "Введіть показ"
        value == null -> "Це не число"
        value < 0 -> "Показ не може бути від'ємним"
        previous != null && value < previous -> "Менше за попередній (${previous.fmt(0)})"
        else -> null
    }
}
