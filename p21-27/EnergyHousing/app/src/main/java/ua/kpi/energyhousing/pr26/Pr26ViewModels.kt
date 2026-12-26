package ua.kpi.energyhousing.pr26

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import ua.kpi.energyhousing.core.monitor.History
import ua.kpi.energyhousing.core.monitor.Metric
import ua.kpi.energyhousing.core.monitor.ResourceSnapshot
import ua.kpi.energyhousing.data.monitor.ResourceSource
import ua.kpi.energyhousing.data.settings.ThemeSettings
import ua.kpi.energyhousing.data.settings.ThemeStore

/** Базовий і середній рівні: останній зріз ресурсів раз на секунду. */
class ResourceViewModel(source: ResourceSource) : ViewModel() {
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    // WhileSubscribed: коли екран закрито, опитування зупиняється і не витрачає батарею
    val state = source.stream(1_000).catch { _error.value = it.message ?: "Показники недоступні" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), null as ResourceSnapshot?)
}

data class MonitorState(
    val history: History = History(60),
    val metrics: Set<Metric> = Metric.entries.toSet(),
    val focus: Metric = Metric.CPU,
    val periodMs: Long = 1_000,
    val paused: Boolean = false,
    val stress: Boolean = false,
) { val last: ResourceSnapshot? get() = history.items.lastOrNull() }

/** Просунутий рівень: історія, вибір метрик і частоти, тестове навантаження, збережена тема. */
@OptIn(ExperimentalCoroutinesApi::class)
class MonitorViewModel(source: ResourceSource, private val themes: ThemeStore) : ViewModel() {
    private val _state = MutableStateFlow(MonitorState())
    val state = _state.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()
    val theme = themes.settings.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeSettings())
    private var stress: Job? = null

    init {
        viewModelScope.launch {
            // Нова частота або пауза скасовує попередній потік: два опитування одночасно не працюють.
            // subscriptionCount зупиняє збір, коли на стан ніхто не підписаний.
            combine(_state.map { it.periodMs to it.paused }.distinctUntilChanged(), _state.subscriptionCount.map { it > 0 }.distinctUntilChanged()) { (p, paused), visible -> p.takeIf { visible && !paused } }
                .distinctUntilChanged()
                .flatMapLatest { p -> if (p == null) emptyFlow() else source.stream(p) }
                .catch { _error.value = it.message ?: "Показники недоступні" }
                .collect { s -> _state.update { it.copy(history = it.history + s) } }
        }
    }

    fun toggle(m: Metric) = _state.update { s ->
        val next = if (m in s.metrics) s.metrics - m else s.metrics + m
        if (next.isEmpty()) s else s.copy(metrics = next, focus = if (s.focus in next) s.focus else next.first())
    }
    fun focus(m: Metric) = _state.update { it.copy(focus = m) }
    fun period(ms: Long) = _state.update { it.copy(periodMs = ms) }
    fun togglePause() = _state.update { it.copy(paused = !it.paused) }
    fun saveTheme(t: ThemeSettings) = viewModelScope.launch { themes.save(t) }

    /** 8 секунд обчислень на двох потоках Dispatchers.Default: CPU росте, а інтерфейс лишається плавним. */
    fun toggleStress() {
        if (stress?.isActive == true) { stress?.cancel(); return }
        stress = viewModelScope.launch {
            _state.update { it.copy(stress = true) }
            try {
                withTimeoutOrNull(8_000) {
                    repeat(2) { launch(Dispatchers.Default) { var x = 1.0; while (isActive) repeat(20_000) { x = kotlin.math.sqrt(x + it) } } }
                    delay(Long.MAX_VALUE)
                }
            } finally { _state.update { it.copy(stress = false) } }
        }
    }
}
