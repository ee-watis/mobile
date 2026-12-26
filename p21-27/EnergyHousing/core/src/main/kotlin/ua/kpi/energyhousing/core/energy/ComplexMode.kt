package ua.kpi.energyhousing.core.energy

import kotlin.math.roundToInt

/**
 * Режими роботи будинкової системи керування енергією (ПР3).
 * Кожен режим змінює уставку температури і множник навантаження.
 */
enum class ComplexMode(
    val title: String,
    val targetTempC: Double,
    val loadFactor: Double,
    val description: String,
) {
    COMFORT("Комфорт", 22.0, 1.0, "Усі системи працюють у звичайному режимі"),
    ECO("Еко", 20.0, 0.78, "Знижена температура, освітлення за датчиками руху"),
    NIGHT("Ніч", 19.0, 0.55, "Нічний тариф: заряд акумуляторів, мінімум освітлення"),
    AWAY("Відпустка", 16.0, 0.35, "Квартири порожні, підтримується лише захист від замерзання"),
}

/** Прогноз навантаження комплексу для обраного режиму. */
data class ModeForecast(val mode: ComplexMode, val loadKw: Int, val savedPercent: Int)

object ModeAdvisor {
    /** Базове навантаження комплексу в режимі «Комфорт», кВт. */
    const val BASE_LOAD_KW = 200.0

    fun forecast(mode: ComplexMode, baseLoadKw: Double = BASE_LOAD_KW): ModeForecast =
        ModeForecast(
            mode = mode,
            loadKw = (baseLoadKw * mode.loadFactor).roundToInt(),
            savedPercent = ((1 - mode.loadFactor) * 100).roundToInt(),
        )

    /** Порада мешканцям залежно від режиму. */
    fun tip(mode: ComplexMode): String = when (mode) {
        ComplexMode.COMFORT -> "Порада: зменште температуру на 1 °C – це –6 % витрат на опалення."
        ComplexMode.ECO -> "Чудово! Еко-режим економить енергію без втрати комфорту."
        ComplexMode.NIGHT -> "Вночі вмикайте пральні машини: діє дешевший тариф."
        ComplexMode.AWAY -> "Не забудьте перекрити воду та вимкнути зарядні пристрої."
    }
}
