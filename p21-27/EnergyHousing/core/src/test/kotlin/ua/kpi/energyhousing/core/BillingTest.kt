package ua.kpi.energyhousing.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import ua.kpi.energyhousing.core.tariff.BillingCalculator
import ua.kpi.energyhousing.core.tariff.MeterRules
import ua.kpi.energyhousing.core.tariff.TariffPlan

/**
 * ПР25, базовий рівень. Тестові дані підібрано за класами еквівалентності: звичайні значення,
 * межі (0, рівно пільговий обсяг, +1 до нього) і недопустимі значення.
 */
class BillingTest {
    private fun amount(day: Int, night: Int, heating: Boolean = false) = BillingCalculator.bill(day, night, heating).amount.toPlainString()

    @Test fun `нічна зона рахується за половиною тарифу`() {
        val b = BillingCalculator.bill(100, 50, false)
        assertEquals("540.00", b.amount.toPlainString())       // 100·4,32 + 50·2,16
        assertEquals("108.00", b.savedByNight.toPlainString()) // проти 150·4,32
    }

    @Test fun `нульове споживання дає нульовий рахунок`() {
        assertEquals("0.00", amount(0, 0)); assertEquals("0.00", amount(0, 0, heating = true))
    }

    @Test fun `межа пільгового обсягу для електроопалення`() {
        assertEquals("5280.00", amount(2_000, 0, true))  // рівно 2000 · 2,64
        assertEquals("5284.32", amount(2_001, 0, true))  // остання кВт·год уже за 4,32
    }

    @Test fun `пільговий обсяг ділиться між зонами пропорційно`() {
        val b = BillingCalculator.bill(2_000, 2_000, true)
        assertEquals(2_000, b.cheapKwh)
        assertEquals("10440.00", b.amount.toPlainString()) // 1000·2,64+1000·1,32 + 1000·4,32+1000·2,16
    }

    @Test fun `копійки округлюються за правилом половина вгору`() {
        assertEquals("1.01", BillingCalculator.money(1.005).toPlainString()) // Double-множення дало б 1.00
        val plan = TariffPlan(dayRate = 0.125)
        assertEquals("0.13", BillingCalculator.bill(1, 0, false, plan).amount.toPlainString())
    }

    @Test fun `від'ємне споживання відхиляється`() {
        assertThrows(IllegalArgumentException::class.java) { BillingCalculator.bill(-1, 0, false) }
    }

    @Test fun `лічильник переходить через нуль`() {
        assertEquals(15, MeterRules.consumption(999_990, 5))
        assertNull(MeterRules.error(999_990, "5"))
    }

    @Test fun `перевірка показання`() {
        assertNull(MeterRules.error(8_240, "8400"))
        assertNull(MeterRules.error(8_240, "8240"))
        assertNull(MeterRules.error(0, "3000"))
        assertNotNull(MeterRules.error(0, "3001"))
        assertEquals("Менше за попереднє (8240)", MeterRules.error(8_240, "8000"))
        listOf("", "abc", "12,5", "-5", "1000000").forEach { assertNotNull("«$it» мало бути відхилено", MeterRules.error(100, it)) }
    }
}
