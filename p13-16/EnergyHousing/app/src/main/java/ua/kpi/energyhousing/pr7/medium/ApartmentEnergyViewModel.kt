package ua.kpi.energyhousing.pr7.medium

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import ua.kpi.energyhousing.core.energy.EnergyCalculator
import ua.kpi.energyhousing.core.energy.InsulationClass
import ua.kpi.energyhousing.core.forms.FormRules

/** Похідні величини, які обчислює ViewModel. */
data class ApartmentEstimate(
    val errors: Map<String, String> = emptyMap(),
    val annualKwh: Double = 0.0,
    val annualCost: Double = 0.0,
    val perPersonKwh: Double = 0.0,
    val energyClass: Char = '-',
) {
    val isValid get() = errors.isEmpty()
}

/**
 * ПР7, середній рівень: кілька StateFlow (вхідні параметри) і похідний
 * StateFlow estimate, отриманий оператором combine. Будь-яка зміна входу
 * автоматично перераховує результат, а UI підписаний через collectAsStateWithLifecycle.
 */
class ApartmentEnergyViewModel : ViewModel() {
    private val _area = MutableStateFlow("62")
    val area: StateFlow<String> = _area.asStateFlow()
    private val _residents = MutableStateFlow("3")
    val residents: StateFlow<String> = _residents.asStateFlow()
    private val _insulation = MutableStateFlow(InsulationClass.C)
    val insulation: StateFlow<InsulationClass> = _insulation.asStateFlow()
    private val _tariff = MutableStateFlow("4.32")
    val tariff: StateFlow<String> = _tariff.asStateFlow()

    fun setArea(v: String) { _area.value = v }
    fun setResidents(v: String) { _residents.value = v }
    fun setInsulation(v: InsulationClass) { _insulation.value = v }
    fun setTariff(v: String) { _tariff.value = v }

    /** Валідація + обчислення похідних величин (бізнес-логіка з :core). */
    val estimate: StateFlow<ApartmentEstimate> = combine(_area, _residents, _insulation, _tariff) { a, r, ins, t ->
        val errors = buildMap {
            FormRules.area(a)?.let { put("area", it) }
            FormRules.residents(r)?.let { put("residents", it) }
            if (t.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } == null) put("tariff", "Тариф має бути > 0")
        }
        if (errors.isNotEmpty()) return@combine ApartmentEstimate(errors)
        val area = a.replace(',', '.').toDouble(); val people = r.toInt(); val tariff = t.replace(',', '.').toDouble()
        val household = EnergyCalculator.HOUSEHOLD_KWH_PER_APARTMENT * (0.6 + 0.2 * people)
        val heat = area * ins.heatDemandKwhPerM2 / 3.0 // тепловий насос, COP = 3
        val total = household + heat
        ApartmentEstimate(
            annualKwh = total,
            annualCost = total * tariff,
            perPersonKwh = total / people,
            energyClass = EnergyCalculator.energyClassFor(total / area * 2), // первинна енергія ≈ ×2
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ApartmentEstimate())
}
