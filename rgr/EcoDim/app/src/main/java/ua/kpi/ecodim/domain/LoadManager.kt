package ua.kpi.ecodim.domain

import kotlin.math.ceil

data class DeviceChange(val device: Device, val isOn: Boolean, val level: Int) {
    val savedKw: Double get() = device.currentKw - device.copy(isOn = isOn, level = level).currentKw
}

/** [shortageKw] – скільки ще бракує до ліміту, коли зменшувати вже нічого. */
data class SheddingPlan(val changes: List<DeviceChange>, val shortageKw: Double) {
    val savedKw: Double get() = changes.sumOf { it.savedKw }
}

enum class ComplexMode(val title: String, val hint: String, private val levels: Map<DeviceCategory, Int>) {
    NORMAL("Звичайний", "Усе обладнання працює за робочими рівнями",
        mapOf(DeviceCategory.HEATING to 80, DeviceCategory.VENTILATION to 70, DeviceCategory.LIGHTING to 100, DeviceCategory.CHARGING to 100)),
    ECO("Економний", "Опалення, вентиляція і світло трохи знижені",
        mapOf(DeviceCategory.HEATING to 60, DeviceCategory.VENTILATION to 45, DeviceCategory.LIGHTING to 60, DeviceCategory.CHARGING to 50)),
    NIGHT("Нічний", "Зарядка на повну за дешевим тарифом, решта на мінімумі",
        mapOf(DeviceCategory.HEATING to 70, DeviceCategory.VENTILATION to 30, DeviceCategory.LIGHTING to 40, DeviceCategory.CHARGING to 100));

    fun levelFor(d: Device): Int = maxOf(levels[d.category] ?: d.level, d.minLevel)
}

object LoadManager {
    /**
     * Спершу знижує регульоване обладнання до мінімального рівня, і лише якщо цього мало, вимикає.
     * Порядок – від найменш важливого; у межах одного пріоритету першим іде найпотужніше.
     * [reserveKw] – запас, щоб звичайні коливання споживання квартир не повернули перевантаження.
     */
    fun plan(devices: List<Device>, loadKw: Double, limitKw: Double, reserveKw: Double = 0.0): SheddingPlan {
        if (loadKw <= limitKw) return SheddingPlan(emptyList(), 0.0)
        var excess = loadKw - limitKw + reserveKw

        val changes = linkedMapOf<Int, DeviceChange>()
        val queue = devices.filter { !it.isCritical && it.currentKw > 0 }
            .sortedWith(compareByDescending<Device> { it.priority }.thenByDescending { it.currentKw })

        for (group in queue.groupBy { it.priority }.values) {
            for (d in group.filter { it.adjustable && it.level > it.minLevel }) {
                if (excess <= 0) break
                val needed = ceil(excess / d.ratedKw * 100).toInt()
                val change = DeviceChange(d, true, maxOf(d.level - needed, d.minLevel))
                changes[d.id] = change
                excess -= change.savedKw
            }
            for (d in group) {
                if (excess <= 0) break
                excess += changes[d.id]?.savedKw ?: 0.0
                val off = DeviceChange(d, false, d.level)
                changes[d.id] = off
                excess -= off.savedKw
            }
        }
        return SheddingPlan(changes.values.toList(), maxOf(excess - reserveKw, 0.0))
    }

    fun changesFor(mode: ComplexMode, devices: List<Device>): List<DeviceChange> = devices
        .filter { it.adjustable && !it.isCritical }
        .map { DeviceChange(it, it.isOn, mode.levelFor(it)) }
        .filter { it.level != it.device.level }

    fun detectMode(devices: List<Device>): ComplexMode? {
        val tuned = devices.filter { it.adjustable && !it.isCritical }
        return ComplexMode.entries.firstOrNull { m -> tuned.isNotEmpty() && tuned.all { it.level == m.levelFor(it) } }
    }
}
