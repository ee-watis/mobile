package ua.kpi.energyhousing.pr21

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.energy.EnergyFlowModel
import ua.kpi.energyhousing.core.energy.FlowBalance
import ua.kpi.energyhousing.core.energy.FlowInputs
import ua.kpi.energyhousing.core.energy.LoadZone
import ua.kpi.energyhousing.core.energy.Trend
import ua.kpi.energyhousing.core.sensors.LowPassFilter
import ua.kpi.energyhousing.core.sensors.SensorOrigin
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.core.sensors.TiltMath
import ua.kpi.energyhousing.data.sensors.PhoneSensors
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow

/** Згладжені показання датчика; перетворення у стан екрана робить onValue. */
private fun ViewModel.collectSensor(sensors: PhoneSensors, type: SensorType, onValue: (List<Float>) -> Unit) {
    val filter = LowPassFilter(0.4f)
    viewModelScope.launch { sensors.stream(type, 200).collect { onValue(filter.apply(it.values)) } }
}

// ===================== Базовий рівень =====================

data class TiltState(val dx: Float = 0f, val dy: Float = 0f, val tilt: Float = 0f, val sunPct: Float = 60f, val origin: SensorOrigin = SensorOrigin.SIMULATED) {
    val powerKw: Float get() = EnergyFlowModel.solarKw(sunPct, TiltMath.OPTIMAL_PANEL_ANGLE)
}

class Pr21BasicViewModel(sensors: PhoneSensors) : ViewModel() {
    private val _state = MutableStateFlow(TiltState(origin = sensors.origin(SensorType.ACCELEROMETER)))
    val state = _state.asStateFlow()

    init {
        collectSensor(sensors, SensorType.ACCELEROMETER) { (x, y, z) ->
            val (dx, dy) = TiltMath.bubbleOffset(x, y)
            _state.update { it.copy(dx = dx, dy = dy, tilt = TiltMath.fromAccelerometer(x, y, z).tilt) }
        }
    }

    fun setSun(pct: Float) = _state.update { it.copy(sunPct = pct) }
}

// ===================== Середній рівень =====================

enum class RingId(val title: String, val unit: String, val max: Float) {
    LOAD("Навантаження", "кВт", EnergyFlowModel.LOAD_MAX_KW),
    TILT("Нахил панелі", "°", 90f),
    VIBRATION("Вібрація", "м/с²", 3f),
}

data class RingValue(val current: Float = 0f, val previous: Float = 0f, val history: List<Float> = emptyList()) {
    val trend: Trend get() = Trend.of(previous, current, eps = 0.02f * (history.maxOrNull() ?: 1f).coerceAtLeast(0.5f))
    operator fun plus(v: Float) = RingValue(v, current, (history + v).takeLast(40))
}

data class RingsState(
    val rings: Map<RingId, RingValue> = RingId.entries.associateWith { RingValue() },
    val selected: RingId = RingId.LOAD,
    val paused: Boolean = false,
    val origin: SensorOrigin = SensorOrigin.SIMULATED,
) {
    fun pct(id: RingId) = (rings.getValue(id).current / id.max * 100).coerceIn(0f, 100f)
    val zone: LoadZone get() = LoadZone.of(pct(RingId.LOAD))
}

/** Три показники оновлюються раз на секунду одним станом, тож їхні анімації стартують синхронно. */
class Pr21MediumViewModel(sensors: PhoneSensors) : ViewModel() {
    private val _state = MutableStateFlow(RingsState(origin = sensors.origin(SensorType.ACCELEROMETER)))
    val state = _state.asStateFlow()
    private var accel = listOf(0f, 0f, 9.81f)

    init {
        collectSensor(sensors, SensorType.ACCELEROMETER) { accel = it }
        viewModelScope.launch {
            var tick = 0
            while (true) {
                if (!_state.value.paused) {
                    val (x, y, z) = accel
                    val next = mapOf(
                        RingId.LOAD to EnergyFlowModel.simulatedLoadKw(tick++),
                        RingId.TILT to TiltMath.fromAccelerometer(x, y, z).tilt,
                        RingId.VIBRATION to EnergyFlowModel.vibration(x, y, z),
                    )
                    _state.update { s -> s.copy(rings = s.rings.mapValues { (id, r) -> r + next.getValue(id) }) }
                }
                delay(1_000)
            }
        }
    }

    fun select(id: RingId) = _state.update { it.copy(selected = id) }
    fun togglePause() = _state.update { it.copy(paused = !it.paused) }
}

// ===================== Просунутий рівень =====================

enum class FlowNode(val title: String) { SOLAR("СЕС"), HOUSE("Будинок"), BATTERY("Акумулятор"), GRID("Мережа") }

enum class FlowPalette(val title: String, val solar: Color, val battery: Color, val grid: Color) {
    ECO("Еко", SolarYellow, EcoGreen, SkyBlue),
    WARM("Тепла", Color(0xFFFF7043), Color(0xFFAB47BC), Color(0xFF8D6E63)),
    CONTRAST("Контрастна", Color(0xFFE65100), Color(0xFF00695C), Color(0xFF283593)),
}

data class FlowStyle(val palette: FlowPalette = FlowPalette.ECO, val scale: Float = 1f, val speed: Float = 1f, val vectors: Boolean = true)

data class DashboardState(
    val inputs: FlowInputs = FlowInputs(),
    val accel: List<Float> = listOf(0f, 0f, 9.81f),
    val gyro: List<Float> = listOf(0f, 0f, 0f),
    val selected: FlowNode = FlowNode.HOUSE,
    val tiltFromSensor: Boolean = true,
    val running: Boolean = true,
    val style: FlowStyle = FlowStyle(),
    val origin: SensorOrigin = SensorOrigin.SIMULATED,
) {
    val balance: FlowBalance get() = EnergyFlowModel.balance(inputs)
}

/**
 * Дашборд: акселерометр задає кут панелі, кут – генерацію, генерація – заряд акумулятора і обмін з мережею.
 * Усі елементи читають один DashboardState, тому зміна одного показника одразу змінює решту.
 */
class Pr21AdvancedViewModel(sensors: PhoneSensors) : ViewModel() {
    private val _state = MutableStateFlow(DashboardState(origin = sensors.origin(SensorType.ACCELEROMETER)))
    val state = _state.asStateFlow()

    init {
        collectSensor(sensors, SensorType.ACCELEROMETER) { v ->
            val tilt = TiltMath.fromAccelerometer(v[0], v[1], v[2]).tilt
            _state.update { s -> s.copy(accel = v, inputs = if (s.tiltFromSensor) s.inputs.copy(panelTilt = tilt) else s.inputs) }
        }
        collectSensor(sensors, SensorType.GYROSCOPE) { v -> _state.update { it.copy(gyro = v) } }
        viewModelScope.launch {
            while (true) {
                delay(1_000) // одна секунда на екрані = 3 хвилини роботи комплексу
                _state.update { if (it.running) it.copy(inputs = EnergyFlowModel.step(it.inputs, 0.05f)) else it }
            }
        }
    }

    /** Натискання на вузол вибирає його, а повторне натискання змінює його значення. */
    fun tap(n: FlowNode) = _state.update { s ->
        if (s.selected != n) s.copy(selected = n) else s.copy(inputs = when (n) {
            FlowNode.SOLAR -> s.inputs.copy(sunPct = if (s.inputs.sunPct >= 100f) 0f else (s.inputs.sunPct + 20f).coerceAtMost(100f))
            FlowNode.HOUSE -> s.inputs.copy(loadKw = if (s.inputs.loadKw >= 150f) 20f else (s.inputs.loadKw + 30f).coerceAtMost(150f))
            else -> s.inputs
        })
    }

    fun setSun(v: Float) = _state.update { it.copy(inputs = it.inputs.copy(sunPct = v)) }
    fun setLoad(v: Float) = _state.update { it.copy(inputs = it.inputs.copy(loadKw = v)) }
    fun setTilt(v: Float) = _state.update { it.copy(tiltFromSensor = false, inputs = it.inputs.copy(panelTilt = v)) }
    fun useSensor(on: Boolean) = _state.update { it.copy(tiltFromSensor = on) }
    fun toggleRun() = _state.update { it.copy(running = !it.running) }
    fun style(f: (FlowStyle) -> FlowStyle) = _state.update { it.copy(style = f(it.style)) }
}
