package ua.kpi.ecodim.ui.audit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.kpi.ecodim.data.remote.userMessage
import ua.kpi.ecodim.data.repository.ApartmentRepository
import ua.kpi.ecodim.data.repository.DeviceRepository
import ua.kpi.ecodim.domain.AuditReport
import ua.kpi.ecodim.domain.Billing
import ua.kpi.ecodim.domain.EnergyAudit
import ua.kpi.ecodim.domain.Tariff
import ua.kpi.ecodim.domain.fmt

data class AuditState(val report: AuditReport? = null, val loading: Boolean = true, val error: String? = null)

class AuditViewModel(private val apartments: ApartmentRepository, private val devices: DeviceRepository) : ViewModel() {
    private data class Load(val loading: Boolean, val error: String?, val tariff: Tariff)

    private val load = MutableStateFlow(Load(true, null, Tariff(0.0, 0.0)))

    val state: StateFlow<AuditState> = combine(
        apartments.sections, apartments.apartments, apartments.readings, devices.devices, load,
    ) { sections, flats, readings, devices, l ->
        val byApartment = readings.groupBy { it.apartment }
        val yearly = flats.mapNotNull { a ->
            val year = Billing.usage(byApartment[a.number].orEmpty()).takeLast(12)
            if (year.size == 12) a to year.sumOf { it.total } else null
        }.toMap()
        // без тарифу економія вийшла б нульовою, тому звіт чекає на нього
        val report = if (sections.isEmpty() || l.tariff.day == 0.0) null else EnergyAudit.report(sections, yearly, devices, l.tariff)
        AuditState(report, l.loading, l.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), AuditState())

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            load.value = load.value.copy(loading = true, error = null)
            // тариф іде першим, щоб звіт за збереженими даними з'явився ще до оновлення
            load.value = load.value.copy(tariff = apartments.tariff())
            val housing = apartments.refresh()
            val equipment = devices.refresh()
            val error = (housing.exceptionOrNull() ?: equipment.exceptionOrNull())?.userMessage()
            load.value = load.value.copy(loading = false, error = error)
        }
    }
}

fun AuditReport.asText(): String = buildString {
    appendLine("Енергоаудит ЖК «ЕкоДім»")
    appendLine()
    sections.forEach { appendLine("${it.section.name}: клас ${it.energyClass}, ${it.specificKwh.fmt(0)} кВт·год/м² на рік") }
    appendLine()
    appendLine("Незвично високе споживання:")
    if (anomalies.isEmpty()) appendLine("не виявлено")
    anomalies.forEach { appendLine("квартира ${it.apartment.number}: у ${it.ratio.fmt()} раза більше за звичайне") }
    appendLine()
    appendLine("Рекомендовані заходи:")
    measures.forEach { appendLine("${it.title}: ${it.savedUahYear.fmt(0)} грн на рік, окупність ${it.paybackYears.fmt()} р.") }
}
