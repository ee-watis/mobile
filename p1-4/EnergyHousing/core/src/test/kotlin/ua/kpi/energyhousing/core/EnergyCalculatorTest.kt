package ua.kpi.energyhousing.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.energyhousing.core.energy.ComplexMode
import ua.kpi.energyhousing.core.energy.ComplexParams
import ua.kpi.energyhousing.core.energy.EnergyCalculator
import ua.kpi.energyhousing.core.energy.EnergySimulator
import ua.kpi.energyhousing.core.energy.InsulationClass
import ua.kpi.energyhousing.core.energy.ModeAdvisor
import kotlin.random.Random

class EnergyCalculatorTest {

    @Test
    fun basicHeatingDemand() {
        assertEquals(4200.0, EnergyCalculator.heatingDemandBasic(60.0), 0.001)
    }

    @Test
    fun mediumApartmentCost() {
        // (60 м² × 100 + 2400) × 4.32 = 36 288 грн
        assertEquals(36288.0, EnergyCalculator.apartmentCostMedium(60.0, 100.0, 4.32), 0.001)
    }

    @Test
    fun advancedReportIsConsistent() {
        val r = EnergyCalculator.analyzeComplex(
            ComplexParams(120, 65.0, InsulationClass.B, 150.0, 3.5, 4.32)
        )
        assertEquals(7800.0, r.totalAreaM2, 0.001)
        assertEquals(12, r.monthlyGridKwh.size)
        assertEquals(r.monthlyGridKwh.sum(), r.netGridKwh, 0.001)
        assertTrue(r.netGridKwh < r.optimizedKwh)
        assertTrue(r.optimizedKwh < r.baselineKwh)
        assertTrue(r.savingsPercent in 1..99)
        assertEquals('A', r.energyClass)
    }

    @Test
    fun energyClassBoundaries() {
        assertEquals('A', EnergyCalculator.energyClassFor(50.0))
        assertEquals('C', EnergyCalculator.energyClassFor(120.0))
        assertEquals('G', EnergyCalculator.energyClassFor(500.0))
    }

    @Test
    fun simulatorStaysInRange() {
        val sim = EnergySimulator(Random(11))
        repeat(100) {
            val s = sim.next()
            assertTrue(s.consumptionKw in 120.0..260.0)
            assertTrue(s.batteryPercent in 15..100)
            assertTrue(s.selfSufficiencyPercent in 0..100)
        }
    }

    @Test
    fun modeForecast() {
        assertEquals(200, ModeAdvisor.forecast(ComplexMode.COMFORT).loadKw)
        assertEquals(65, ModeAdvisor.forecast(ComplexMode.AWAY).savedPercent)
    }
}
