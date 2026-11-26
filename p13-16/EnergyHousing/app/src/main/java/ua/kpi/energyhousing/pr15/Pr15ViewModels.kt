package ua.kpi.energyhousing.pr15

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import ua.kpi.energyhousing.core.geo.ComplexObjects
import ua.kpi.energyhousing.core.geo.EnergyObject
import ua.kpi.energyhousing.core.geo.ObjectFilter
import ua.kpi.energyhousing.core.geo.ObjectQuery
import ua.kpi.energyhousing.core.geo.ObjectStatus
import ua.kpi.energyhousing.core.geo.ObjectType
import ua.kpi.energyhousing.core.geo.SortField
import ua.kpi.energyhousing.core.geo.SortRule

/**
 * ПР15, середній рівень. Кожен критерій – окремий MutableStateFlow; combine() перераховує
 * результат при зміні будь-якого з них, а stateIn() робить його StateFlow для UI.
 */
class Pr15MediumViewModel(private val source: List<EnergyObject> = ComplexObjects.all) : ViewModel() {
    val query = MutableStateFlow("")
    val type = MutableStateFlow<ObjectType?>(null)
    val minPower = MutableStateFlow(0f)
    val sort = MutableStateFlow(SortRule(SortField.NAME))

    val result: StateFlow<List<EnergyObject>> =
        combine(query, type, minPower, sort) { q, t, p, s ->
            ObjectQuery.apply(source, ObjectFilter(query = q, types = setOfNotNull(t), minPowerKw = p.toDouble()), listOf(s, SortRule(SortField.NAME)))
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ObjectQuery.apply(source, ObjectFilter(), listOf(SortRule(SortField.NAME))))

    /** Повторне натискання того самого поля змінює напрямок сортування. */
    fun onSort(f: SortField) = sort.update { if (it.key == f) it.copy(descending = !it.descending) else SortRule(f, descending = f != SortField.NAME) }
    fun reset() { query.value = ""; type.value = null; minPower.value = 0f; sort.value = SortRule(SortField.NAME) }
    val total get() = source.size
}

/** Стан розширеного пошуку (ПР15, високий рівень). */
data class Pr15AdvancedState(
    val filter: ObjectFilter = ObjectFilter(),
    val primary: SortRule = SortRule(SortField.TYPE),
    val secondary: SortRule? = SortRule(SortField.POWER, descending = true),
    val selectedIds: Set<Int> = emptySet(),
    val filtersOpen: Boolean = false,
) {
    val sorts: List<SortRule> get() = listOfNotNull(primary, secondary)
}

/**
 * ПР15, високий рівень: множинний вибір (чекбокси), багаторівнева фільтрація
 * (типи × статуси × діапазон потужності × «лише вибрані») і двоступеневе сортування.
 */
class Pr15AdvancedViewModel(private val source: List<EnergyObject> = ComplexObjects.all) : ViewModel() {
    private val _state = MutableStateFlow(Pr15AdvancedState())
    val state: StateFlow<Pr15AdvancedState> = _state.asStateFlow()

    val result: StateFlow<List<EnergyObject>> = combine(_state, MutableStateFlow(source)) { s, items ->
        ObjectQuery.apply(items, s.filter.copy(selectedIds = s.selectedIds), s.sorts)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ObjectQuery.apply(source, ObjectFilter(), Pr15AdvancedState().sorts))

    val maxPower: Double = source.maxOf { it.powerKw }

    fun onQuery(q: String) = updateFilter { it.copy(query = q) }
    fun toggleType(t: ObjectType) = updateFilter { it.copy(types = it.types.toggle(t)) }
    fun toggleStatus(st: ObjectStatus) = updateFilter { it.copy(statuses = it.statuses.toggle(st)) }
    fun setPowerRange(min: Double, max: Double) = updateFilter { it.copy(minPowerKw = min, maxPowerKw = if (max >= maxPower) Double.MAX_VALUE else max) }
    fun setOnlySelected(v: Boolean) = updateFilter { it.copy(onlySelected = v) }
    fun toggleFilters() = _state.update { it.copy(filtersOpen = !it.filtersOpen) }

    fun setPrimary(f: SortField) = _state.update { s ->
        val p = if (s.primary.key == f) s.primary.copy(descending = !s.primary.descending) else SortRule(f)
        s.copy(primary = p, secondary = s.secondary?.takeIf { it.key != f })
    }
    fun setSecondary(f: SortField?) = _state.update { s ->
        when {
            f == null || f == s.primary.key -> s.copy(secondary = null)
            s.secondary?.key == f -> s.copy(secondary = s.secondary.copy(descending = !s.secondary.descending))
            else -> s.copy(secondary = SortRule(f))
        }
    }

    fun toggleSelected(id: Int) = _state.update { it.copy(selectedIds = it.selectedIds.toggle(id)) }
    fun selectAllVisible() = _state.update { it.copy(selectedIds = it.selectedIds + result.value.map { o -> o.id }) }
    fun clearSelection() = _state.update { it.copy(selectedIds = emptySet(), filter = it.filter.copy(onlySelected = false)) }
    fun reset() = _state.update { Pr15AdvancedState(filtersOpen = it.filtersOpen) }

    private fun updateFilter(f: (ObjectFilter) -> ObjectFilter) = _state.update { it.copy(filter = f(it.filter)) }
    private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v
}
