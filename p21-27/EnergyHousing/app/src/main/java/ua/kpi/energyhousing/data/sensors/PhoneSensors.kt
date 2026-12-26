package ua.kpi.energyhousing.data.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import ua.kpi.energyhousing.core.sensors.SensorOrigin
import ua.kpi.energyhousing.core.sensors.SensorSample
import ua.kpi.energyhousing.core.sensors.SensorSimulator
import ua.kpi.energyhousing.core.sensors.SensorType

/**
 * Джерело даних датчиків (ПР17). ViewModel працює лише з цим інтерфейсом і не знає,
 * звідки беруться показання: з апаратного датчика телефону чи з імітатора.
 */
interface PhoneSensors {
    /** Чи є на пристрої апаратний датчик цього типу. */
    fun hasHardware(type: SensorType): Boolean

    /** Звідки надходитимуть дані для типу. */
    fun origin(type: SensorType): SensorOrigin = if (hasHardware(type)) SensorOrigin.PHONE else SensorOrigin.SIMULATED

    /**
     * Потік показань. Потік «холодний»: слухач реєструється при collect і знімається
     * при скасуванні корутини, тому датчик не працює, коли екран закрито (економія батареї).
     */
    fun stream(type: SensorType, periodMs: Long = 500): Flow<SensorSample>
}

/** Відповідність наших типів константам Android (Sensor.TYPE_*). Віртуальні датчики ВРП – null. */
fun SensorType.androidType(): Int? = when (this) {
    SensorType.LIGHT -> Sensor.TYPE_LIGHT
    SensorType.ACCELEROMETER -> Sensor.TYPE_ACCELEROMETER
    SensorType.GYROSCOPE -> Sensor.TYPE_GYROSCOPE
    SensorType.MAGNETOMETER -> Sensor.TYPE_MAGNETIC_FIELD
    SensorType.PRESSURE -> Sensor.TYPE_PRESSURE
    SensorType.TEMPERATURE, SensorType.VOLTAGE, SensorType.CURRENT -> null
}

/**
 * Реалізація на SensorManager.
 *
 * Як працює підключення датчика:
 * 1) SensorManager.getDefaultSensor(TYPE) повертає об'єкт Sensor або null, якщо датчика немає;
 * 2) registerListener(listener, sensor, period) – система викликає onSensorChanged() з новими значеннями;
 * 3) callbackFlow перетворює колбеки у Flow: trySend() передає значення, awaitClose знімає слухача
 *    (unregisterListener), коли збір потоку скасовано – так не буває витоків ресурсів.
 *
 * Якщо датчика немає (емулятор, тести, старий телефон) або він віртуальний (ВРП),
 * використовується детермінований імітатор SensorSimulator.
 */
class AndroidPhoneSensors(
    context: Context,
    private val simulator: SensorSimulator = SensorSimulator(),
) : PhoneSensors {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager?

    private fun hardware(type: SensorType): Sensor? = type.androidType()?.let { manager?.getDefaultSensor(it) }

    override fun hasHardware(type: SensorType): Boolean = hardware(type) != null

    override fun stream(type: SensorType, periodMs: Long): Flow<SensorSample> {
        val sensor = hardware(type) ?: return simulated(type, periodMs)
        return callbackFlow {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    // event.values – масив float: 1 значення (світло, тиск) або 3 (x, y, z)
                    val values = event.values.take(type.axes)
                    trySend(SensorSample(type, values, System.currentTimeMillis(), SensorOrigin.PHONE))
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager!!.registerListener(listener, sensor, (periodMs * 1000).toInt())
            awaitClose { manager.unregisterListener(listener) }
        }.conflate() // UI отримує лише найсвіжіше значення, якщо не встигає перемальовуватися
    }

    /** Імітація: нове показання кожні periodMs мс. */
    private fun simulated(type: SensorType, periodMs: Long): Flow<SensorSample> = flow {
        var tick = 0
        while (true) {
            emit(simulator.sample(type, tick++))
            delay(periodMs)
        }
    }
}
