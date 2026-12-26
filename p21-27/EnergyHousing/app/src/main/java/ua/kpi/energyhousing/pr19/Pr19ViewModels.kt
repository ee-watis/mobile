package ua.kpi.energyhousing.pr19

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.charts.ChartInterval
import ua.kpi.energyhousing.core.charts.ChartPoint
import ua.kpi.energyhousing.core.charts.ChartStats
import ua.kpi.energyhousing.core.charts.EnergyDataGenerator
import ua.kpi.energyhousing.core.charts.ZoneUsage
import ua.kpi.energyhousing.core.charts.movingAverage
import ua.kpi.energyhousing.core.charts.zoomWindow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Тариф для оцінки вартості, грн/кВт·год (як у попередніх роботах). */
const val TARIFF_UAH = 4.32

// ===================== Базовий рівень =====================

data class Pr19BasicState(val points: List<ChartPoint>, val live: Boolean = false, val hourShift: Int = 0) {
    val stats get() = ChartStats.of(points.map { it.value })
}

/**
 * ПР19, базовий рівень: погодинне споживання комплексу за добу (лінійний графік).
 * Режим «Наживо» щосекунди зсуває вікно на одну годину (нове показання справа) –
 * StateFlow змінюється, Compose перебудовує модель графіка (реактивне оновлення).
 */
class Pr19BasicViewModel : ViewModel() {
    private val _state = MutableStateFlow(Pr19BasicState(EnergyDataGenerator.day()))
    val state = _state.asStateFlow()
    private var job: Job? = null

    fun toggleLive() {
        if (_state.value.live) { job?.cancel(); _state.update { it.copy(live = false) }; return }
        _state.update { it.copy(live = true) }
        job = viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                _state.update { s ->
                    val h = s.hourShift + 24 // наступна година після останньої у вікні
                    val next = ChartPoint("%02d".format(h % 24), EnergyDataGenerator.hourKwh(h, h / 24))
                    s.copy(points = s.points.drop(1) + next, hourShift = s.hourShift + 1)
                }
            }
        }
    }
}

// ===================== Середній рівень =====================

enum class ZoneSort(val title: String) { DEFAULT("Як у плані"), DESC("За спаданням") }

data class Pr19MediumState(
    val zones: List<ZoneUsage> = EnergyDataGenerator.zones(),
    val selected: Int? = null,
    val showPrevious: Boolean = true,
    val sort: ZoneSort = ZoneSort.DEFAULT,
) {
    val sorted: List<ZoneUsage> get() = if (sort == ZoneSort.DESC) zones.sortedByDescending { it.kwh } else zones
    val total: Double get() = zones.sumOf { it.kwh }
}

/** ПР19, середній рівень: стовпчикова діаграма зон споживання з інтерактивними підказками. */
class Pr19MediumViewModel : ViewModel() {
    private val _state = MutableStateFlow(Pr19MediumState())
    val state = _state.asStateFlow()

    /** Вибір стовпчика (дотик до діаграми або чіп під нею); повторний дотик ховає підказку. */
    fun select(i: Int?) = _state.update { it.copy(selected = if (it.selected == i) null else i) }
    fun togglePrevious() = _state.update { it.copy(showPrevious = !it.showPrevious) }
    fun setSort(s: ZoneSort) = _state.update { it.copy(sort = s, selected = null) }
}

// ===================== Просунутий рівень =====================

data class Pr19AdvancedState(
    val interval: ChartInterval = ChartInterval.WEEK,
    val zoom: Int = 1,
    val offset: Int = 0,
    val showAverage: Boolean = true,
    val showPeak: Boolean = true,
    val showTrend: Boolean = true,
    val revision: Int = 0,
)

/** Підготовлені для графіка дані: видиме вікно + показники. */
data class Pr19ChartData(
    val all: List<ChartPoint>,
    val visible: List<ChartPoint>,
    val range: IntRange,
    val trend: List<Double>,
    val stats: ChartStats,
    val visibleStats: ChartStats,
)

/**
 * ПР19, просунутий рівень: комбінований графік (стовпчики + лінія тренду) для одного набору даних,
 * вибір інтервалу (доба/тиждень/місяць), масштабування і прокрутка, середнє й пікове споживання.
 * Похідний StateFlow chart перераховує все автоматично при будь-якій зміні налаштувань.
 */
class Pr19AdvancedViewModel : ViewModel() {
    private val _state = MutableStateFlow(Pr19AdvancedState())
    val state = _state.asStateFlow()

    val chart: StateFlow<Pr19ChartData> = _state.map(::build).stateIn(viewModelScope, SharingStarted.Eagerly, build(_state.value))

    private fun build(s: Pr19AdvancedState): Pr19ChartData {
        // revision > 0 – «нові дані з лічильників»: невелика детермінована зміна значень
        val all = EnergyDataGenerator.series(s.interval).mapIndexed { i, p ->
            if (s.revision == 0) p else p.copy(value = (p.value * (1 + 0.05 * sin(i * 1.3 + s.revision))).times(10).roundToInt() / 10.0)
        }
        val range = zoomWindow(all.size, s.zoom.toFloat(), s.offset)
        val visible = all.slice(range)
        val window = if (s.interval == ChartInterval.DAY) 3 else 3
        return Pr19ChartData(
            all = all,
            visible = visible,
            range = range,
            trend = movingAverage(visible.map { it.value }, window),
            stats = ChartStats.of(all.map { it.value }),
            visibleStats = ChartStats.of(visible.map { it.value }),
        )
    }

    fun setInterval(i: ChartInterval) = _state.update { it.copy(interval = i, zoom = 1, offset = 0) }
    fun zoomIn() = _state.update { it.copy(zoom = (it.zoom * 2).coerceAtMost(4)) }
    fun zoomOut() = _state.update { it.copy(zoom = (it.zoom / 2).coerceAtLeast(1), offset = if (it.zoom <= 2) 0 else it.offset) }
    fun scroll(dir: Int) = _state.update { s ->
        val count = s.interval.points
        val visible = zoomWindow(count, s.zoom.toFloat()).count()
        s.copy(offset = (s.offset + dir * (visible / 2).coerceAtLeast(1)).coerceIn(0, (count - visible).coerceAtLeast(0)))
    }
    fun toggleAverage() = _state.update { it.copy(showAverage = !it.showAverage) }
    fun togglePeak() = _state.update { it.copy(showPeak = !it.showPeak) }
    fun toggleTrend() = _state.update { it.copy(showTrend = !it.showTrend) }
    fun refresh() = _state.update { it.copy(revision = it.revision + 1) }
}
