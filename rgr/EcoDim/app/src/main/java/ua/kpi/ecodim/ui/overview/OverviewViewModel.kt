package ua.kpi.ecodim.ui.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import ua.kpi.ecodim.data.remote.userMessage
import ua.kpi.ecodim.data.repository.MonitoringRepository
import ua.kpi.ecodim.data.settings.SettingsRepository
import ua.kpi.ecodim.domain.EnergyEvent
import ua.kpi.ecodim.domain.EventKind
import ua.kpi.ecodim.domain.PowerQuality
import ua.kpi.ecodim.domain.Telemetry

enum class ChartRange(val title: String) { LIVE("Зараз"), DAY("Доба") }

data class OverviewState(
    val latest: Telemetry? = null,
    val points: List<Telemetry> = emptyList(),
    val range: ChartRange = ChartRange.DAY,
    val events: List<EnergyEvent> = emptyList(),
    val limitKw: Double = 0.0,
    val error: String? = null,
) {
    val problems: Set<EventKind> = latest?.let { t -> PowerQuality.check(t, limitKw).map { it.kind }.toSet() }.orEmpty()
}

class OverviewViewModel(
    private val repository: MonitoringRepository,
    settings: SettingsRepository,
    private val pollMs: Long = 2_000,
) : ViewModel() {
    private val range = MutableStateFlow(ChartRange.DAY)

    /** Опитування живе, доки на екран хтось дивиться, і саме відновлюється після збою. */
    private val connection: Flow<String?> = flow {
        while (true) {
            emit(repository.poll().exceptionOrNull()?.userMessage())
            delay(pollMs)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val points = range.flatMapLatest { r ->
        val source = if (r == ChartRange.LIVE) repository.live(LIVE_WINDOW) else repository.lastDay()
        source.map { r to it }
    }

    val state: StateFlow<OverviewState> = combine(
        repository.latest, points, repository.events(3), settings.settings, connection,
    ) { latest, (range, list), events, s, error ->
        OverviewState(latest, list, range, events, s.limitKw, error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), OverviewState())

    fun setRange(value: ChartRange) { range.value = value }

    private companion object { const val LIVE_WINDOW = 3 * 60_000L }
}
