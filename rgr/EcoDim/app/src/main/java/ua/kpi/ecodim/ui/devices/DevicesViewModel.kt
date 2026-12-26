package ua.kpi.ecodim.ui.devices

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
import ua.kpi.ecodim.data.repository.DeviceRepository
import ua.kpi.ecodim.data.repository.MonitoringRepository
import ua.kpi.ecodim.data.settings.SettingsRepository
import ua.kpi.ecodim.domain.ComplexMode
import ua.kpi.ecodim.domain.Device
import ua.kpi.ecodim.domain.DeviceCategory
import ua.kpi.ecodim.domain.DeviceChange
import ua.kpi.ecodim.domain.LoadManager
import ua.kpi.ecodim.domain.SheddingPlan

data class DevicesState(
    val devices: List<Device> = emptyList(),
    val loadKw: Double? = null,
    val limitKw: Double = 0.0,
    val mode: ComplexMode? = null,
    val plan: SheddingPlan? = null,
    val busy: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
) {
    val groups: Map<DeviceCategory, List<Device>> get() = devices.groupBy { it.category }.toSortedMap()
    val devicesKw: Double get() = devices.sumOf { it.currentKw }
    val overload: Boolean get() = loadKw != null && loadKw > limitKw
}

class DevicesViewModel(
    private val repository: DeviceRepository,
    private val monitoring: MonitoringRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private data class Local(val plan: SheddingPlan? = null, val busy: Boolean = false, val loading: Boolean = true, val error: String? = null)

    private val local = MutableStateFlow(Local())

    val state: StateFlow<DevicesState> = combine(repository.devices, monitoring.latest, settings.settings, local) { devices, t, s, l ->
        DevicesState(devices, t?.loadKw, s.limitKw, LoadManager.detectMode(devices), l.plan, l.busy, l.loading, l.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), DevicesState())

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            local.update { it.copy(loading = true, error = null) }
            val result = repository.refresh()
            monitoring.poll()
            local.update { it.copy(loading = false, error = result.exceptionOrNull()?.userMessage()) }
        }
    }

    fun change(device: Device, isOn: Boolean = device.isOn, level: Int = device.level) =
        run(listOf(DeviceChange(device, isOn, level.coerceIn(device.minLevel, 100))))

    fun setMode(mode: ComplexMode) = run(LoadManager.changesFor(mode, state.value.devices))

    fun makePlan() {
        val s = state.value
        val load = s.loadKw ?: return
        local.update { it.copy(plan = LoadManager.plan(s.devices, load, s.limitKw, reserveKw = s.limitKw * RESERVE)) }
    }

    fun applyPlan() {
        val changes = local.value.plan?.changes.orEmpty()
        dismissPlan()
        run(changes)
    }

    fun dismissPlan() = local.update { it.copy(plan = null) }

    private companion object { const val RESERVE = 0.03 }

    private fun run(changes: List<DeviceChange>) {
        if (changes.isEmpty()) return
        viewModelScope.launch {
            local.update { it.copy(busy = true, error = null) }
            val result = repository.applyAll(changes)
            monitoring.poll() // щоб нове навантаження з'явилося одразу
            local.update { it.copy(busy = false, error = result.exceptionOrNull()?.userMessage()) }
        }
    }
}
