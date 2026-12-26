package ua.kpi.energyhousing.pr20

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.EcoDimApplication
import ua.kpi.energyhousing.core.sensors.ComplementaryFilter
import ua.kpi.energyhousing.core.sensors.LowPassFilter
import ua.kpi.energyhousing.core.sensors.SampleCheck
import ua.kpi.energyhousing.core.sensors.SensorOrigin
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.core.sensors.SensorValidator
import ua.kpi.energyhousing.core.sensors.Tilt
import ua.kpi.energyhousing.core.sensors.TiltMath
import ua.kpi.energyhousing.data.sensors.PhoneSensors
import ua.kpi.energyhousing.ui.sensors.VectorPanelStyle

/** Стан датчиків руху для компонентів ПР20. */
data class MotionState(
    val accel: List<Float> = listOf(0f, 0f, 9.81f),
    val gyro: List<Float> = listOf(0f, 0f, 0f),
    val magnet: List<Float> = listOf(0f, 30f, -38f),
    val tilt: Tilt = Tilt(0f, 0f, 0f),
    val fusedRoll: Float = 0f,
    val calibration: Float = 0f,
    val updates: Int = 0,
    val origin: SensorOrigin = SensorOrigin.SIMULATED,
) {
    /** Кут нахилу з урахуванням калібрування (користувач «обнуляє» поточне положення). */
    val panelAngle: Float get() = (tilt.tilt - calibration).coerceAtLeast(0f)
    val bubble: Pair<Float, Float> get() = TiltMath.bubbleOffset(accel[0], accel[1])
    val isLevel: Boolean get() = tilt.tilt < 3f
    val heading: Float get() = TiltMath.heading(magnet[0], magnet[1])
}

/**
 * ViewModel ПР20 (спільна для трьох рівнів): збирає акселерометр, гіроскоп і магнітометр,
 * згладжує їх, рахує кути нахилу та комплементарний фільтр і публікує все в одному StateFlow.
 * Composable-компоненти лише відображають MotionState – логіка датчиків у них відсутня.
 */
class Pr20ViewModel(private val sensors: PhoneSensors, types: Set<SensorType>) : ViewModel() {
    private val _state = MutableStateFlow(MotionState(origin = sensors.origin(SensorType.ACCELEROMETER)))
    val state: StateFlow<MotionState> = _state.asStateFlow()

    private val _style = MutableStateFlow(VectorPanelStyle())
    /** Налаштування вигляду компонента (просунутий рівень). */
    val style: StateFlow<VectorPanelStyle> = _style.asStateFlow()

    private val fusion = ComplementaryFilter(0.9f)

    init {
        if (SensorType.ACCELEROMETER in types) collect(SensorType.ACCELEROMETER) { v ->
            val tilt = TiltMath.fromAccelerometer(v[0], v[1], v[2])
            _state.update { it.copy(accel = v, tilt = tilt, updates = it.updates + 1) }
        }
        if (SensorType.GYROSCOPE in types) collect(SensorType.GYROSCOPE) { v ->
            _state.update { s ->
                // гіроскоп дає рад/с навколо осі x → град/с; dt = період оновлення 0,2 с
                val fused = fusion.update(s.tilt.roll, Math.toDegrees(v[0].toDouble()).toFloat(), 0.2f)
                s.copy(gyro = v, fusedRoll = fused)
            }
        }
        if (SensorType.MAGNETOMETER in types) collect(SensorType.MAGNETOMETER) { v -> _state.update { it.copy(magnet = v) } }
    }

    private fun collect(type: SensorType, onValues: (List<Float>) -> Unit) {
        val filter = LowPassFilter(0.5f)
        viewModelScope.launch {
            sensors.stream(type, periodMs = 200).collect { s ->
                if (SensorValidator.check(s) is SampleCheck.Valid) onValues(filter.apply(s.values))
            }
        }
    }

    /** Калібрування: поточний кут вважати нулем (наприклад, телефон лежить на нерівній поверхні). */
    fun calibrate() = _state.update { it.copy(calibration = it.tilt.tilt) }
    fun resetCalibration() = _state.update { it.copy(calibration = 0f) }

    fun updateStyle(f: (VectorPanelStyle) -> VectorPanelStyle) = _style.update(f)

    companion object {
        fun factory(types: Set<SensorType>): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as EcoDimApplication
                Pr20ViewModel(app.container.phoneSensors, types)
            }
        }
    }
}
