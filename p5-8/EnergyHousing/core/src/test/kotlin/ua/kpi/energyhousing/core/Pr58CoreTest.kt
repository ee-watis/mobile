package ua.kpi.energyhousing.core

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.energyhousing.core.forms.ApartmentRegistration
import ua.kpi.energyhousing.core.forms.FormRules
import ua.kpi.energyhousing.core.forms.RegField
import ua.kpi.energyhousing.core.forms.RegistrationService
import ua.kpi.energyhousing.core.housing.SampleData
import ua.kpi.energyhousing.core.monitoring.FakeMonitoringService
import ua.kpi.energyhousing.core.monitoring.MonitoringException

class Pr58CoreTest {
    private val good = ApartmentRegistration("Іван Петренко", "ivan@ecocity.ua", "77", "62,5", "3", "Solar#2026", "Solar#2026", true)

    @Test fun fieldRules() {
        assertEquals("Формат: name@domain.ua", FormRules.email("ivan.ecocity"))
        assertNull(FormRules.area("62,5"))
        assertEquals("Площа від 15 до 300 м²", FormRules.area("5"))
        assertEquals(4, FormRules.passwordRequirements("Solar#2026").count { it.second })
    }

    @Test fun syncValidation() {
        val s = RegistrationService(delayMs = 0)
        assertTrue(s.validate(good).isEmpty())
        val bad = s.validate(good.copy(password = "solar2026", confirm = "x", acceptedRules = false))
        assertEquals(setOf(RegField.PASSWORD, RegField.CONFIRM, RegField.RULES), bad.keys)
    }

    @Test fun uniquenessCheck() = runTest {
        val s = RegistrationService(delayMs = 0)
        assertEquals(setOf(RegField.EMAIL, RegField.APARTMENT), s.register(good.copy(email = "olena@ecocity.ua", apartment = "12")).keys)
        assertTrue(s.register(good).isEmpty())
        assertTrue(RegField.EMAIL in s.register(good.copy(apartment = "78")))
    }

    @Test fun sampleDataIsDeterministic() {
        assertEquals(18, SampleData.apartments.size)
        assertEquals(18 * 6, SampleData.readings.size)
        assertEquals(SampleData.readings, SampleData.readings.toList())
    }

    @Test fun monitoringService() = runTest {
        val svc = FakeMonitoringService(delayMs = 0)
        val st = svc.fetchStatus()
        assertEquals(3, st.sections.size)
        svc.failNext = true
        try { svc.fetchStatus(); throw AssertionError() } catch (_: MonitoringException) {}
    }
}
