package ua.kpi.energyhousing.pr17

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.EcoDimApplication
import ua.kpi.energyhousing.core.sensors.LowPassFilter
import ua.kpi.energyhousing.core.sensors.SampleCheck
import ua.kpi.energyhousing.core.sensors.SensorOrigin
import ua.kpi.energyhousing.core.sensors.SensorQuery
import ua.kpi.energyhousing.core.sensors.SensorRow
import ua.kpi.energyhousing.core.sensors.SensorSample
import ua.kpi.energyhousing.core.sensors.SensorSort
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.core.sensors.SensorValidator
import ua.kpi.energyhousing.core.sensors.ThresholdRule
import ua.kpi.energyhousing.core.sensors.ThresholdStatus
import ua.kpi.energyhousing.core.sensors.threePhasePowerKw
import ua.kpi.energyhousing.data.sensors.PhoneSensors

/** Фабрика: передає у ViewModel джерело датчиків із контейнера залежностей. */
inline fun <reified VM : ViewModel> pr17Factory(crossinline create: (PhoneSensors) -> VM): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as EcoDimApplication
        create(app.container.phoneSensors)
    }
}

// ===================== Базовий рівень =====================

data class LightState(
    val current: Float? = null,
    val history: List<Float> = emptyList(),
    val received: Int = 0,
    val rejected: Int = 0,
    val lastError: String? = null,
    val running: Boolean = true,
    val origin: SensorOrigin = SensorOrigin.SIMULATED,
) {
    val min get() = history.minOrNull()
    val max get() = history.maxOrNull()
    /** Сходова клітина потребує освітлення, коли природного світла менше 50 лк. */
    val lampsOn get() = (current ?: 0f) < LAMP_ON_LUX

    companion object { const val LAMP_ON_LUX = 50f; const val CAPACITY = 40 }
}

/**
 * ПР17, базовий рівень: один датчик (освітленість).
 * Показання приходять у Flow від PhoneSensors, проходять перевірку SensorValidator
 * і записуються в MutableStateFlow. Compose-екран підписаний на StateFlow через
 * collectAsStateWithLifecycle, тож кожне нове значення автоматично перемальовує UI («реактивність»).
 */
class Pr17BasicViewModel(private val sensors: PhoneSensors) : ViewModel() {
    private val _state = MutableStateFlow(LightState(origin = sensors.origin(SensorType.LIGHT)))
    val state: StateFlow<LightState> = _state.asStateFlow()
    private var job: Job? = null
    private var lastTs: Long? = null

    init { start() }

    fun toggle() = if (_state.value.running) stop() else start()

    private fun start() {
        job?.cancel()
        _state.update { it.copy(running = true) }
        job = viewModelScope.launch {
            sensors.stream(SensorType.LIGHT, periodMs = 500).collect { s ->
                when (val check = SensorValidator.check(s, lastTs)) {
                    SampleCheck.Valid -> {
                        lastTs = s.timestampMs
                        _state.update { st -> st.copy(current = s.value, history = (st.history + s.value).takeLast(LightState.CAPACITY), received = st.received + 1, lastError = null) }
                    }
                    is SampleCheck.Invalid -> _state.update { it.copy(rejected = it.rejected + 1, lastError = check.reason) }
                }
            }
        }
    }

    private fun stop() { job?.cancel(); _state.update { it.copy(running = false) } }

    /** Для перевірки валідації: «зламане» показання (NaN) має бути відкинуте. */
    fun injectInvalid() {
        val bad = SensorSample(SensorType.LIGHT, listOf(Float.NaN), (lastTs ?: 0L) + 1)
        val check = SensorValidator.check(bad, lastTs)
        if (check is SampleCheck.Invalid) _state.update { it.copy(rejected = it.rejected + 1, lastError = check.reason) }
    }
}

// ===================== Середній рівень =====================

data class SensorCardState(
    val type: SensorType,
    val origin: SensorOrigin,
    val values: List<Float> = emptyList(),
    val history: List<Float> = emptyList(),
    val updates: Int = 0,
) {
    val value: Float? get() = history.lastOrNull()
}

/**
 * ПР17, середній рівень: кілька датчиків одночасно – світло, акселерометр, гіроскоп, магнітометр
 * і три віртуальні датчики ВРП будинку (температура, напруга, струм).
 * Кожен датчик збирається у своїй корутині; дані згладжуються фільтром нижніх частот.
 */
class Pr17MediumViewModel(private val sensors: PhoneSensors) : ViewModel() {
    val types = listOf(
        SensorType.LIGHT, SensorType.ACCELEROMETER, SensorType.GYROSCOPE, SensorType.MAGNETOMETER,
        SensorType.TEMPERATURE, SensorType.VOLTAGE, SensorType.CURRENT,
    )
    private val _cards = MutableStateFlow(types.associateWith { SensorCardState(it, sensors.origin(it)) })
    val cards: StateFlow<Map<SensorType, SensorCardState>> = _cards.asStateFlow()

    /** Миттєва потужність вводу з напруги і струму – похідний показник, що оновлюється реактивно. */
    val powerKw: StateFlow<Float?> = cards.combine(MutableStateFlow(0.95f)) { c, cos ->
        val u = c[SensorType.VOLTAGE]?.value
        val i = c[SensorType.CURRENT]?.value
        if (u != null && i != null) threePhasePowerKw(u, i, cos) else null
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _smoothing = MutableStateFlow(true)
    val smoothing = _smoothing.asStateFlow()

    init {
        types.forEach { t ->
            val filter = LowPassFilter(0.35f)
            viewModelScope.launch {
                sensors.stream(t, periodMs = 400).collect { s ->
                    if (SensorValidator.check(s) !is SampleCheck.Valid) return@collect
                    val v = if (_smoothing.value) filter.apply(s.values) else s.values.also { filter.reset() }
                    val scalar = if (v.size == 1) v[0] else ua.kpi.energyhousing.core.sensors.magnitude(v)
                    _cards.update { m ->
                        val c = m.getValue(t)
                        m + (t to c.copy(values = v, history = (c.history + scalar).takeLast(30), updates = c.updates + 1))
                    }
                }
            }
        }
    }

    fun setSmoothing(on: Boolean) { _smoothing.value = on }
}

// ===================== Просунутий рівень =====================

data class Pr17AdvancedState(
    val selected: Set<SensorType> = setOf(SensorType.LIGHT, SensorType.TEMPERATURE, SensorType.VOLTAGE, SensorType.CURRENT),
    val thresholds: Map<SensorType, ThresholdRule> = ThresholdRule.defaults(),
    val log: List<SensorRow> = emptyList(),
    val latest: Map<SensorType, SensorRow> = emptyMap(),
    val history: Map<SensorType, List<Float>> = emptyMap(),
    val query: SensorQuery = SensorQuery(),
    val editing: SensorType = SensorType.VOLTAGE,
    val alertsCount: Map<SensorType, Int> = emptyMap(),
    val paused: Boolean = false,
)

/**
 * ПР17, просунутий рівень: інтерактивна панель моніторингу.
 *  – користувач обирає, які датчики показувати: flatMapLatest перепідписується лише на вибрані
 *    (невибрані датчики не реєструються і не витрачають батарею);
 *  – для кожного датчика задаються пороги, кожне показання отримує статус норма/нижче/вище;
 *  – журнал показань фільтрується (тип, діапазон, «лише перевищення») і сортується через SensorQuery.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Pr17AdvancedViewModel(private val sensors: PhoneSensors) : ViewModel() {
    private val _state = MutableStateFlow(Pr17AdvancedState())
    val state: StateFlow<Pr17AdvancedState> = _state.asStateFlow()

    /** Відфільтрований і відсортований журнал – похідний StateFlow (перераховується при зміні стану). */
    val table: StateFlow<List<SensorRow>> = _state.combine(MutableStateFlow(Unit)) { s, _ ->
        s.query.copy(types = s.query.types intersect s.selected).apply(s.log)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val selection = MutableStateFlow(_state.value.selected)
    private val pausedFlow = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            combine(selection, pausedFlow) { sel, paused -> if (paused) emptySet() else sel }
                .flatMapLatest { sel -> if (sel.isEmpty()) emptyFlow() else merge(*sel.map { sensors.stream(it, 600) }.toTypedArray()) }
                .collect(::onSample)
        }
    }

    private fun onSample(s: SensorSample) {
        if (SensorValidator.check(s) !is SampleCheck.Valid) return
        _state.update { st ->
            val status = st.thresholds[s.type]?.status(s.value) ?: ThresholdStatus.NORMAL
            val row = SensorRow(s, status)
            st.copy(
                log = (listOf(row) + st.log).take(120),
                latest = st.latest + (s.type to row),
                history = st.history + (s.type to ((st.history[s.type] ?: emptyList()) + s.value).takeLast(30)),
                alertsCount = if (status != ThresholdStatus.NORMAL) st.alertsCount + (s.type to (st.alertsCount[s.type] ?: 0) + 1) else st.alertsCount,
            )
        }
    }

    fun toggleSensor(t: SensorType) {
        _state.update { s -> s.copy(selected = if (t in s.selected) s.selected - t else s.selected + t) }
        selection.value = _state.value.selected
    }

    fun edit(t: SensorType) = _state.update { it.copy(editing = t) }

    fun setThreshold(t: SensorType, min: Float?, max: Float?) = _state.update { s ->
        // Пороги застосовуються і до вже отриманих рядків – таблиця одразу показує новий статус
        val rule = ThresholdRule(t, min, max)
        s.copy(
            thresholds = s.thresholds + (t to rule),
            log = s.log.map { if (it.sample.type == t) it.copy(status = rule.status(it.sample.value)) else it },
            latest = s.latest.mapValues { (k, r) -> if (k == t) r.copy(status = rule.status(r.sample.value)) else r },
        )
    }

    fun setSort(sort: SensorSort) = _state.update { it.copy(query = it.query.copy(sort = sort)) }

    fun setOnlyAlerts(on: Boolean) = _state.update { it.copy(query = it.query.copy(onlyAlerts = on)) }

    fun setTypeFilter(t: SensorType?) = _state.update {
        it.copy(query = it.query.copy(types = t?.let { x -> setOf(x) } ?: SensorType.entries.toSet()))
    }

    fun setRange(min: Float?, max: Float?) = _state.update { it.copy(query = it.query.copy(minValue = min, maxValue = max)) }

    fun togglePause() {
        _state.update { it.copy(paused = !it.paused) }
        pausedFlow.value = _state.value.paused
    }
}
