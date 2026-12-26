package ua.kpi.ecodim.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadManagerTest {
    private val pump = Device(1, "Насос", DeviceCategory.PUMPS, 6.0, true, 100, false, 100, 1)
    private val heat = Device(2, "Тепловий насос", DeviceCategory.HEATING, 30.0, true, 80, true, 40, 2)
    private val charger = Device(3, "Зарядна станція", DeviceCategory.CHARGING, 10.0, true, 100, true, 30, 3)
    private val facade = Device(4, "Фасад", DeviceCategory.LIGHTING, 2.0, true, 100, true, 0, 3)
    private val all = listOf(pump, heat, charger, facade)

    @Test
    fun `no plan while load is under the limit`() {
        assertTrue(LoadManager.plan(all, 180.0, 180.0).changes.isEmpty())
    }

    @Test
    fun `small excess only lowers the least important device`() {
        val plan = LoadManager.plan(all, 183.0, 180.0)
        assertEquals(listOf(DeviceChange(charger, true, 70)), plan.changes)
        assertEquals(3.0, plan.savedKw, 1e-9)
        assertEquals(0.0, plan.shortageKw, 1e-9)
    }

    @Test
    fun `low priority devices are switched off before important ones are touched`() {
        val plan = LoadManager.plan(all, 191.0, 180.0)
        assertFalse(plan.changes.first { it.device.id == charger.id }.isOn)
        assertTrue(plan.changes.none { it.device.id == heat.id })
        assertTrue(plan.savedKw >= 11.0)
    }

    @Test
    fun `critical devices stay on and shortage is reported`() {
        val plan = LoadManager.plan(all, 300.0, 180.0)
        assertTrue(plan.changes.none { it.device.isCritical })
        // 24 + 10 + 2 = 36 кВт можна зняти, бракує ще 84
        assertEquals(36.0, plan.savedKw, 1e-9)
        assertEquals(84.0, plan.shortageKw, 1e-9)
    }

    @Test
    fun `mode is recognised after applying it and respects minimum level`() {
        val changes = LoadManager.changesFor(ComplexMode.NIGHT, all).associateBy { it.device.id }
        val after = all.map { d -> changes[d.id]?.let { d.copy(level = it.level) } ?: d }
        assertEquals(ComplexMode.NIGHT, LoadManager.detectMode(after))
        assertTrue(after.all { it.level >= it.minLevel })
        assertEquals(pump, after.first { it.id == pump.id })
        assertNull(LoadManager.detectMode(after.map { if (it.id == heat.id) it.copy(level = 41) else it }))
    }

    @Test
    fun `reserve makes the plan deeper but is not reported as shortage`() {
        val plan = LoadManager.plan(all, 183.0, 180.0, reserveKw = 5.0)
        assertTrue(plan.savedKw >= 8.0)
        assertEquals(84.0, LoadManager.plan(all, 300.0, 180.0, reserveKw = 5.0).shortageKw, 1e-9)
    }
}
