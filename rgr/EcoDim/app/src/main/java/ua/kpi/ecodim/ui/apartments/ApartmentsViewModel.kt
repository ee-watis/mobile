package ua.kpi.ecodim.ui.apartments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.ecodim.data.remote.userMessage
import ua.kpi.ecodim.data.repository.ApartmentRepository
import ua.kpi.ecodim.domain.Apartment
import ua.kpi.ecodim.domain.AppClock
import ua.kpi.ecodim.domain.Billing
import ua.kpi.ecodim.domain.MonthUsage
import ua.kpi.ecodim.domain.Section
import ua.kpi.ecodim.domain.now
import java.time.YearMonth

enum class ApartmentSort(val title: String) { NUMBER("За номером"), USAGE("За споживанням") }

data class ApartmentFilter(val query: String = "", val section: Int? = null, val sort: ApartmentSort = ApartmentSort.NUMBER, val onlyMissing: Boolean = false)

data class ApartmentRow(val apartment: Apartment, val lastUsage: MonthUsage?, val submitted: Boolean, val pending: Boolean)

data class ApartmentsState(
    val rows: List<ApartmentRow> = emptyList(),
    val sections: List<Section> = emptyList(),
    val filter: ApartmentFilter = ApartmentFilter(),
    val total: Int = 0,
    val submittedCount: Int = 0,
    val refreshing: Boolean = true,
    val error: String? = null,
)

class ApartmentsViewModel(private val repository: ApartmentRepository, private val clock: AppClock) : ViewModel() {
    private data class Load(val refreshing: Boolean, val error: String?)

    private val filter = MutableStateFlow(ApartmentFilter())
    private val load = MutableStateFlow(Load(true, null))

    private val rows = combine(repository.apartments, repository.readings) { apartments, readings ->
        val period = YearMonth.from(clock.now())
        val byApartment = readings.groupBy { it.apartment }
        apartments.map { a ->
            val own = byApartment[a.number].orEmpty()
            ApartmentRow(a, Billing.usage(own).lastOrNull(), own.any { it.period == period }, own.any { !it.synced })
        }
    }

    val state: StateFlow<ApartmentsState> = combine(rows, repository.sections, filter, load) { rows, sections, f, l ->
        ApartmentsState(rows.filtered(f), sections, f, rows.size, rows.count { it.submitted }, l.refreshing, l.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), ApartmentsState())

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            load.value = Load(true, null)
            load.value = Load(false, repository.refresh().exceptionOrNull()?.userMessage())
        }
    }

    fun setFilter(change: ApartmentFilter.() -> ApartmentFilter) = filter.update(change)

    private fun List<ApartmentRow>.filtered(f: ApartmentFilter) = this
        .filter { f.section == null || it.apartment.sectionId == f.section }
        .filter { f.query.isBlank() || it.apartment.number.toString().startsWith(f.query.trim()) }
        .filter { !f.onlyMissing || !it.submitted }
        .let { l -> if (f.sort == ApartmentSort.USAGE) l.sortedByDescending { it.lastUsage?.total ?: 0.0 } else l }
}
