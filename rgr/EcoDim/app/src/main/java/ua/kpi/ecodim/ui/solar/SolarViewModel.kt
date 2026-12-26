package ua.kpi.ecodim.ui.solar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.ecodim.data.remote.userMessage
import ua.kpi.ecodim.data.repository.ApartmentRepository
import ua.kpi.ecodim.data.repository.Forecast
import ua.kpi.ecodim.data.repository.MonitoringRepository
import ua.kpi.ecodim.data.repository.SolarRepository
import ua.kpi.ecodim.domain.AppClock
import ua.kpi.ecodim.domain.Battery
import ua.kpi.ecodim.domain.SolarPlan
import ua.kpi.ecodim.domain.SolarPlanner
import ua.kpi.ecodim.domain.now

enum class SolarDay(val title: String, val offset: Long) { TODAY("Сьогодні", 0), TOMORROW("Завтра", 1) }

data class SolarState(
    val day: SolarDay = SolarDay.TODAY,
    val forecast: Forecast? = null,
    val plan: SolarPlan? = null,
    val kwp: Double = 0.0,
    val battery: Battery = Battery(),
    val loading: Boolean = true,
    val error: String? = null,
)

class SolarViewModel(
    private val solar: SolarRepository,
    private val apartments: ApartmentRepository,
    private val monitoring: MonitoringRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val _state = MutableStateFlow(SolarState())
    val state: StateFlow<SolarState> = _state.asStateFlow()
    private var job: Job? = null

    init { load(SolarDay.TODAY) }

    fun load(day: SolarDay = _state.value.day) {
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(day = day, loading = true, error = null) }
            var sections = apartments.sections.first()
            if (sections.isEmpty()) {
                apartments.refresh().onFailure { e ->
                    _state.update { it.copy(loading = false, error = e.userMessage()) }
                    return@launch
                }
                sections = apartments.sections.first()
            }
            val kwp = sections.sumOf { it.solarKwp }
            val forecast = solar.forecast(clock.now().toLocalDate().plusDays(day.offset))
            val battery = _state.value.battery
            val plan = SolarPlanner.plan(forecast.hours, kwp, monitoring.hourlyProfile(), apartments.tariff(), battery)
            _state.update { it.copy(forecast = forecast, plan = plan, kwp = kwp, loading = false) }
        }
    }
}
