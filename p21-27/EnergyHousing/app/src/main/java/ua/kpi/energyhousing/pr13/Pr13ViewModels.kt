package ua.kpi.energyhousing.pr13

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.zip
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.streams.BatteryModel
import ua.kpi.energyhousing.core.streams.EnergyBalance
import ua.kpi.energyhousing.core.streams.EnergySensors
import ua.kpi.energyhousing.core.streams.ProcessedPoint
import ua.kpi.energyhousing.core.streams.SensorException
import ua.kpi.energyhousing.core.streams.SensorReading
import ua.kpi.energyhousing.core.streams.toProcessed

// ===================== Базовий рівень =====================

data class Pr13BasicState(
    val readings: List<SensorReading> = emptyList(),
    val collecting: Boolean = false,
    val runs: Int = 0,
    val total: Int = 10,
)

/**
 * ПР13, базовий рівень: «холодний» Flow лічильника збирається в корутині viewModelScope.
 * Кожне натискання «Почати збір» запускає НОВИЙ collect, і потік генерує дані з початку –
 * це і є головна властивість холодного потоку. Попередній збір скасовується (job.cancel()).
 */
class Pr13BasicViewModel(private val sensors: EnergySensors = EnergySensors()) : ViewModel() {
    private val _state = MutableStateFlow(Pr13BasicState())
    val state = _state.asStateFlow()
    private var job: Job? = null

    fun start() {
        job?.cancel()
        _state.update { it.copy(readings = emptyList(), collecting = true, runs = it.runs + 1) }
        job = viewModelScope.launch {
            // collect – термінальний оператор: саме він «вмикає» потік і отримує кожне значення
            sensors.meter(_state.value.total).collect { r ->
                _state.update { it.copy(readings = it.readings + r) }
            }
            _state.update { it.copy(collecting = false) }
        }
    }

    fun stop() { job?.cancel(); _state.update { it.copy(collecting = false) } }
}

// ===================== Середній рівень =====================

data class Pr13MediumState(
    val points: List<ProcessedPoint> = emptyList(),
    val received: Int = 0,
    val dropped: Int = 0,
    val running: Boolean = false,
    val finished: Boolean = false,
    val error: String? = null,
)

/**
 * ПР13, середній рівень: трансформація потоку і обробка помилок.
 *  noisyMeter → onEach (рахуємо сирі значення) → filter + map (toProcessed) → catch → collect.
 * Поріг тривоги вводиться в текстове поле; debounce(500) чекає, поки користувач перестане друкувати,
 * і лише тоді перераховує, які точки перевищують поріг.
 */
@OptIn(FlowPreview::class)
class Pr13MediumViewModel(private val sensors: EnergySensors = EnergySensors(), private val tariff: Double = 4.32) : ViewModel() {
    private val _state = MutableStateFlow(Pr13MediumState())
    val state = _state.asStateFlow()

    private val _thresholdText = MutableStateFlow("55")
    val thresholdText = _thresholdText.asStateFlow()

    /** Поріг після debounce: оновлюється через 0,5 с після останнього натискання клавіші. */
    val threshold: StateFlow<Double> = _thresholdText
        .debounce(500)
        .map { it.replace(',', '.').toDoubleOrNull() ?: Double.MAX_VALUE }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 55.0)

    private val _simulateFailure = MutableStateFlow(false)
    val simulateFailure = _simulateFailure.asStateFlow()
    private var job: Job? = null

    fun onThreshold(v: String) { _thresholdText.value = v }
    fun setSimulateFailure(v: Boolean) { _simulateFailure.value = v }

    fun start() {
        job?.cancel()
        _state.value = Pr13MediumState(running = true)
        job = viewModelScope.launch {
            sensors.noisyMeter(failAt = if (_simulateFailure.value) 9 else null)
                .onEach { raw -> _state.update { it.copy(received = it.received + 1, dropped = it.dropped + if (raw.kw == null || raw.kw!! !in 0.0..500.0) 1 else 0) } }
                .toProcessed(tariff, threshold.value)
                .onCompletion { cause -> if (cause == null) _state.update { it.copy(running = false, finished = true) } }
                // catch перехоплює виняток вище за течією і не дає корутині впасти
                .catch { e ->
                    val msg = if (e is SensorException) e.message else "Невідома помилка: ${e.message}"
                    _state.update { it.copy(running = false, error = msg) }
                }
                .collect { p -> _state.update { it.copy(points = it.points + p) } }
        }
    }
}

// ===================== Просунутий рівень =====================

data class Pr13AdvancedState(
    val running: Boolean = true,
    val retries: List<String> = emptyList(),
    val history: List<EnergyBalance> = emptyList(),
    val forecastDeviation: Double? = null,
)

/**
 * ПР13, просунутий рівень: кілька джерел, combine/zip, автоматичне відновлення і гарячий потік.
 *
 *  ticks – ГАРЯЧИЙ MutableSharedFlow: генератор у viewModelScope випромінює тік щосекунди
 *          незалежно від того, чи є підписники (replay = 1 – новий підписник одразу отримує останній тік);
 *  solar, consumption – похідні потоки від одного генератора (два «сенсори»);
 *  consumption може дати збій → retryWhen перепідписується з паузою 0,5 → 1 → 2 с;
 *  combine(solar, consumption) + scan(BatteryModel) → енергобаланс з накопичувачем;
 *  zip(прогноз, факт) – попарне порівняння прогнозу генерації з фактом.
 */
class Pr13AdvancedViewModel(private val sensors: EnergySensors = EnergySensors(), private val periodMs: Long = 1_000) : ViewModel() {
    // DROP_OLDEST: гарячий потік не чекає повільних підписників, а відкидає застарілі значення
    private val ticks = MutableSharedFlow<Int>(replay = 1, extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** Скільки колекторів зараз підписано на гарячий потік. */
    val subscribers: StateFlow<Int> = ticks.subscriptionCount.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _state = MutableStateFlow(Pr13AdvancedState())
    val state = _state.asStateFlow()
    @Volatile private var failNext = false

    init {
        // Генератор гарячого потоку: працює весь час життя ViewModel
        viewModelScope.launch {
            var t = 18 // старт модельної доби о 09:00 (тік = 30 хв, 48 тіків = доба)
            while (isActive) {
                if (_state.value.running) ticks.emit(t++)
                delay(periodMs)
            }
        }
    }

    private val solar = ticks.map { sensors.solarKw(it) to it }

    private val consumption = ticks
        .map { t ->
            if (failNext) { failNext = false; throw SensorException("Обрив зв'язку з лічильником ТП-1 на тіку $t") }
            sensors.consumptionKw(t) to t
        }
        .retryWhen { cause, attempt ->
            val wait = 500L shl attempt.toInt().coerceAtMost(3)
            _state.update { it.copy(retries = (it.retries + "Спроба ${attempt + 1}: ${cause.message}, повтор через $wait мс").takeLast(3)) }
            delay(wait)
            attempt < 5
        }

    /** Енергобаланс: combine бере найсвіжіші значення обох сенсорів, scan накопичує стан батареї. */
    val balance: StateFlow<EnergyBalance?> = combine(solar, consumption) { (s, ts), (c, tc) -> if (ts == tc) Triple(ts, s, c) else null }
        // combine спрацьовує на зміну БУДЬ-ЯКОГО джерела: на кожен тік приходить і «напівоновлена» пара
        // (нова СЕС + старе споживання). Беремо лише узгоджені пари з однаковим тіком.
        .filterNotNull()
        .distinctUntilChangedBy { it.first }
        .scan<Triple<Int, Double, Double>, EnergyBalance?>(null) { prev, (t, s, c) -> BatteryModel.step(prev, t, s, c, hours = 0.5) }
        .filterNotNull()
        .onEach { b -> _state.update { it.copy(history = (it.history + b).takeLast(24)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** zip: кожна пара (прогноз, факт) з однаковим номером → відхилення прогнозу, %. */
    val deviation: StateFlow<Double?> = ticks.map { sensors.forecastSolarKw(it) }
        .zip(ticks.map { sensors.solarKw(it) }) { f, a -> if (f == 0.0) 0.0 else (f - a) / f * 100 }
        .onStart { emit(0.0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun toggleRunning() = _state.update { it.copy(running = !it.running) }
    fun injectFailure() { failNext = true }
}
