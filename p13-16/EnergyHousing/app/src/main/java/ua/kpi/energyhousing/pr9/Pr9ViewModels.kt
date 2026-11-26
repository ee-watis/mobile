package ua.kpi.energyhousing.pr9

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.AppContainer
import ua.kpi.energyhousing.core.analytics.AuditSort
import ua.kpi.energyhousing.core.analytics.Device
import ua.kpi.energyhousing.core.analytics.DeviceCategory
import ua.kpi.energyhousing.core.analytics.DeviceRules
import ua.kpi.energyhousing.core.net.error.ErrorMapper
import ua.kpi.energyhousing.data.devices.AuditResult
import ua.kpi.energyhousing.data.devices.BasicDeviceRepository
import ua.kpi.energyhousing.data.devices.DataOrigin
import ua.kpi.energyhousing.data.devices.DeviceRepository
import ua.kpi.energyhousing.data.devices.EnergyAuditRepository
import ua.kpi.energyhousing.data.devices.SourceMode

/** Стан форми обладнання (спільний для базового і середнього рівнів). */
data class DeviceForm(
    val name: String = "",
    val power: String = "",
    val hours: String = "",
    val category: DeviceCategory = DeviceCategory.LIGHTING,
    val sectionId: Int = 1,
    val editing: Device? = null,
) {
    /** Перетворює форму в доменний об'єкт (викликати лише після успішної перевірки). */
    fun toDevice() = Device(
        id = editing?.id ?: 0, remoteId = editing?.remoteId, name = name.trim(), category = category,
        powerKw = power.replace(',', '.').toDouble(), hoursPerDay = hours.replace(',', '.').toDouble(), sectionId = sectionId,
    )

    companion object {
        fun of(d: Device) = DeviceForm(d.name, d.powerKw.toString(), d.hoursPerDay.toString(), d.category, d.sectionId, d)
    }
}

// ===================== Базовий рівень =====================

/**
 * ViewModel базового рівня: отримує список з Repository (Flow → StateFlow)
 * і передає нові записи в Repository після перевірки полів.
 */
class Pr9BasicViewModel(private val repo: BasicDeviceRepository) : ViewModel() {
    val items: StateFlow<List<Device>> = repo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _form = MutableStateFlow(DeviceForm())
    val form = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun update(f: DeviceForm) { _form.value = f; _error.value = null }

    fun add() {
        val f = _form.value
        DeviceRules.validate(f.name, f.power, f.hours)?.let { _error.value = it; return }
        viewModelScope.launch {
            repo.add(f.toDevice())
            _form.value = DeviceForm(category = f.category, sectionId = f.sectionId)
        }
    }
}

// ===================== Середній рівень =====================

data class Pr9MediumState(
    val items: List<Device> = emptyList(),
    val origin: DataOrigin? = null,
    val warning: String? = null,
    val loading: Boolean = false,
)

/**
 * ViewModel середнього рівня: режим джерела, пошук, CRUD.
 * UI оновлюється через StateFlow після кожної операції (перезапит з обраного джерела).
 */
class Pr9MediumViewModel(private val repo: DeviceRepository) : ViewModel() {
    private val _mode = MutableStateFlow(SourceMode.AUTO)
    val mode = _mode.asStateFlow()
    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()
    private val _state = MutableStateFlow(Pr9MediumState())
    val state = _state.asStateFlow()
    private val _form = MutableStateFlow(DeviceForm())
    val form = _form.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    init { refresh() }

    fun setMode(m: SourceMode) { _mode.value = m; refresh() }
    fun setQuery(q: String) { _query.value = q; refresh() }
    fun updateForm(f: DeviceForm) { _form.value = f; _message.value = null }
    fun edit(d: Device) { _form.value = DeviceForm.of(d); _message.value = null }
    fun cancelEdit() { _form.value = DeviceForm() }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            _state.value = try {
                val r = repo.load(_mode.value, _query.value)
                Pr9MediumState(r.items, r.origin, r.warning)
            } catch (e: Exception) {
                Pr9MediumState(emptyList(), null, ErrorMapper.map(e).userMessage)
            }
        }
    }

    fun save() {
        val f = _form.value
        DeviceRules.validate(f.name, f.power, f.hours)?.let { _message.value = it; return }
        viewModelScope.launch {
            val saved = if (f.editing == null) repo.add(f.toDevice()) else repo.update(f.toDevice())
            _message.value = (if (f.editing == null) "Додано" else "Оновлено") + ": ${saved.name}" + if (saved.remoteId == null) " (лише локально)" else " (синхронізовано)"
            _form.value = DeviceForm()
            refresh()
        }
    }

    fun delete(d: Device) {
        viewModelScope.launch {
            repo.delete(d)
            _message.value = "Видалено: ${d.name}"
            if (_form.value.editing?.id == d.id) _form.value = DeviceForm()
            refresh()
        }
    }
}

// ===================== Просунутий рівень =====================

data class Pr9AdvancedState(
    val result: AuditResult? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

/**
 * ViewModel просунутого рівня: зберігає фільтр і сортування, а розрахунки
 * та вибір джерела делегує EnergyAuditRepository. Зміна фільтра не робить
 * мережевого запиту – дані беруться з кешу Repository.
 */
class Pr9AdvancedViewModel(private val repo: EnergyAuditRepository) : ViewModel() {
    private val _filter = MutableStateFlow<DeviceCategory?>(null)
    val filter = _filter.asStateFlow()
    private val _sort = MutableStateFlow(AuditSort.COST)
    val sort = _sort.asStateFlow()
    private val _state = MutableStateFlow(Pr9AdvancedState())
    val state = _state.asStateFlow()

    init { load(force = false) }

    fun setFilter(c: DeviceCategory?) { _filter.value = c; load(false) }
    fun setSort(s: AuditSort) { _sort.value = s; load(false) }

    fun load(force: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            _state.value = try {
                Pr9AdvancedState(repo.audit(_filter.value, _sort.value, force), loading = false)
            } catch (e: Exception) {
                Pr9AdvancedState(_state.value.result, false, ErrorMapper.map(e).userMessage)
            }
        }
    }
}

/** Фабрики ViewModel: беруть залежності з AppContainer (ручний DI). */
object Pr9Factories {
    fun basic(c: AppContainer) = viewModelFactory { initializer { Pr9BasicViewModel(c.basicDeviceRepository) } }
    fun medium(c: AppContainer) = viewModelFactory { initializer { Pr9MediumViewModel(c.deviceRepository) } }
    fun advanced(c: AppContainer) = viewModelFactory { initializer { Pr9AdvancedViewModel(c.auditRepository) } }
}
