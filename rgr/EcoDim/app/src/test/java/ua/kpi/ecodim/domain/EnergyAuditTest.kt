package ua.kpi.ecodim.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergyAuditTest {
    private fun flat(n: Int, area: Double = 50.0) = Apartment(n, 1, 1, area, 2)

    @Test
    fun `class borders depend on the number of floors`() {
        assertEquals(EnergyClass.A, EnergyAudit.classify(43.9, 10))
        assertEquals(EnergyClass.B, EnergyAudit.classify(44.0, 10))
        assertEquals(EnergyClass.C, EnergyAudit.classify(83.0, 10))
        assertEquals(EnergyClass.D, EnergyAudit.classify(102.0, 10))
        assertEquals(EnergyClass.G, EnergyAudit.classify(200.0, 10))
        assertEquals(EnergyClass.F, EnergyAudit.classify(200.0, 2))
    }

    @Test
    fun `outlier is found and ordinary flats are not`() {
        val usage = (1..20).associate { flat(it) to 150.0 + it } + (flat(21) to 420.0)
        val found = EnergyAudit.anomalies(usage)
        assertEquals(listOf(21), found.map { it.apartment.number })
        assertTrue(found.single().ratio > 2.5)
    }

    @Test
    fun `big flat with big bill is not an anomaly`() {
        val usage = (1..20).associate { flat(it) to 150.0 + it } + (flat(21, area = 140.0) to 440.0)
        assertTrue(EnergyAudit.anomalies(usage).isEmpty())
    }

    @Test
    fun `too little or identical data gives no anomalies`() {
        assertTrue(EnergyAudit.anomalies(mapOf(flat(1) to 10.0, flat(2) to 900.0)).isEmpty())
        assertTrue(EnergyAudit.anomalies((1..10).associate { flat(it) to 100.0 }).isEmpty())
    }

    @Test
    fun `measures are sorted by payback`() {
        val sections = listOf(Section(1, "А", 10, 1000.0, 10.0, 60_000.0), Section(2, "Б", 10, 1000.0, 10.0, 100_000.0))
        val devices = listOf(
            Device(1, "Світло", DeviceCategory.LIGHTING, 5.0, true, 100, true, 20, 3),
            Device(2, "Зарядка", DeviceCategory.CHARGING, 11.0, true, 100, true, 30, 3),
        )
        val report = EnergyAudit.report(sections, emptyMap(), devices, Tariff(4.32, 2.16))
        assertEquals(listOf(EnergyClass.B, EnergyClass.D), report.sections.map { it.energyClass })
        assertEquals(report.measures.sortedBy { it.paybackYears }, report.measures)
        assertEquals(1, report.measures.count { it.title.startsWith("Балансування") })
    }
}
