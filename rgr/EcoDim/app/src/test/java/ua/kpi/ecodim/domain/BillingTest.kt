package ua.kpi.ecodim.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class BillingTest {
    private val nov = YearMonth.of(2026, 11)
    private val dec = YearMonth.of(2026, 12)
    private val previous = MeterReading(12, nov, 1000.0, 400.0)

    private fun check(day: String, night: String, average: Double = 200.0) =
        ReadingValidator.check(day, night, 12, dec, previous, average)

    @Test
    fun `two-zone bill counts night at half price`() {
        val bill = Billing.bill(MonthUsage(nov, 150.0, 50.0), Tariff(4.32, 2.16))
        assertEquals(648.0, bill.dayCost, 1e-6)
        assertEquals(108.0, bill.nightCost, 1e-6)
        assertEquals(756.0, bill.total, 1e-6)
        assertEquals(108.0, bill.saved, 1e-6)
    }

    @Test
    fun `usage is a difference of neighbour months and skips gaps`() {
        val list = listOf(
            MeterReading(1, YearMonth.of(2026, 8), 100.0, 10.0),
            MeterReading(1, YearMonth.of(2026, 9), 180.0, 30.0),
            MeterReading(1, nov, 400.0, 90.0),
            MeterReading(1, dec, 470.0, 115.0),
        )
        assertEquals(listOf(MonthUsage(YearMonth.of(2026, 9), 80.0, 20.0), MonthUsage(dec, 70.0, 25.0)), Billing.usage(list.shuffled()))
    }

    @Test
    fun `valid reading accepts comma and spaces`() {
        val r = check("1 150,5", "450") as ReadingCheck.Ok
        assertEquals(1150.5, r.reading.dayKwh, 1e-9)
        assertEquals(dec, r.reading.period)
    }

    @Test
    fun `invalid input is explained per field`() {
        val r = check("", "abc") as ReadingCheck.Invalid
        assertEquals("Введіть показ", r.dayError)
        assertEquals("Це не число", r.nightError)
        val less = check("999", "450") as ReadingCheck.Invalid
        assertTrue(less.dayError!!.startsWith("Менше за попередній"))
        assertNull(less.nightError)
    }

    @Test
    fun `NaN and negative values are rejected`() {
        assertEquals("Це не число", (check("NaN", "450") as ReadingCheck.Invalid).dayError)
        assertEquals("Показ не може бути від'ємним", (check("-5", "450") as ReadingCheck.Invalid).dayError)
    }

    @Test
    fun `unusually high usage needs confirmation`() {
        assertTrue(check("1600", "500") is ReadingCheck.Suspicious)
        assertTrue(check("1400", "500") is ReadingCheck.Ok)
    }
}
