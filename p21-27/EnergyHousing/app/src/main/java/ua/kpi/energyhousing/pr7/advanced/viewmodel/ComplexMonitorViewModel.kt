package ua.kpi.energyhousing.pr7.advanced.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.monitoring.ComplexStatus
import ua.kpi.energyhousing.core.monitoring.FakeMonitoringService
import ua.kpi.energyhousing.core.monitoring.MonitoringService

/**
 * Стан екрана моніторингу. Sealed interface гарантує, що UI обробить
 * усі три випадки: завантаження, успіх і помилку.
 */
sealed interface MonitorUiState {
    data object Loading : MonitorUiState
    data class Success(val status: ComplexStatus) : MonitorUiState
    data class Error(val message: String) : MonitorUiState
}

/**
 * ViewModel у MVVM: отримує дані від Model (MonitoringService з модуля :core)
 * асинхронно в корутині viewModelScope і публікує результат як StateFlow.
 * View (Compose) нічого не знає про джерело даних – лише відображає стан.
 */
class ComplexMonitorViewModel(private val service: MonitoringService) : ViewModel() {
    private val _state = MutableStateFlow<MonitorUiState>(MonitorUiState.Loading)
    val state: StateFlow<MonitorUiState> = _state.asStateFlow()

    /** Перемикач для демонстрації обробки помилки (імітація втрати зв'язку). */
    private val _simulateFailure = MutableStateFlow(false)
    val simulateFailure: StateFlow<Boolean> = _simulateFailure.asStateFlow()

    init { refresh() }

    fun setSimulateFailure(v: Boolean) {
        _simulateFailure.value = v
        (service as? FakeMonitoringService)?.failNext = v
    }

    /** Завантаження: Loading → Success або Error. viewModelScope скасує корутину, якщо ViewModel знищено. */
    fun refresh() {
        _state.value = MonitorUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                MonitorUiState.Success(service.fetchStatus())
            } catch (e: Exception) {
                MonitorUiState.Error(e.message ?: "Невідома помилка")
            }
        }
    }

    companion object {
        /** Фабрика: так ViewModel отримує залежність (сервіс) через конструктор. */
        fun factory(service: MonitoringService = FakeMonitoringService()): ViewModelProvider.Factory = viewModelFactory {
            initializer { ComplexMonitorViewModel(service) }
        }
    }
}
