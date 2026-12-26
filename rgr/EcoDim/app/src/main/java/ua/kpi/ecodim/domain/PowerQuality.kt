package ua.kpi.ecodim.domain

import kotlin.math.abs

data class Issue(val kind: EventKind, val message: String)

/** Перевірка показників вводу за межами ДСТУ EN 50160 і лімітом приєднаної потужності. */
object PowerQuality {
    const val NOMINAL_VOLTAGE = 230.0
    const val VOLTAGE_TOLERANCE = 0.10
    const val NOMINAL_FREQUENCY = 50.0
    const val FREQUENCY_TOLERANCE = 0.01
    const val MIN_POWER_FACTOR = 0.90

    fun check(t: Telemetry, limitKw: Double): List<Issue> = buildList {
        val dU = (t.voltage - NOMINAL_VOLTAGE) / NOMINAL_VOLTAGE
        if (abs(dU) > VOLTAGE_TOLERANCE)
            add(Issue(EventKind.VOLTAGE, "Напруга ${t.voltage.fmt(0)} В, відхилення ${(dU * 100).fmtSigned(1)} %"))

        val dF = (t.frequency - NOMINAL_FREQUENCY) / NOMINAL_FREQUENCY
        if (abs(dF) > FREQUENCY_TOLERANCE)
            add(Issue(EventKind.FREQUENCY, "Частота ${t.frequency.fmt(2)} Гц"))

        if (t.loadKw > limitKw)
            add(Issue(EventKind.OVERLOAD, "Навантаження ${t.loadKw.fmt(0)} кВт за ліміту ${limitKw.fmt(0)} кВт"))

        if (t.powerFactor < MIN_POWER_FACTOR)
            add(Issue(EventKind.POWER_FACTOR, "cos φ = ${t.powerFactor.fmt(2)}"))
    }
}
