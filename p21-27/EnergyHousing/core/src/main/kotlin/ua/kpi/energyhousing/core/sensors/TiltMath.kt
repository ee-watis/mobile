package ua.kpi.energyhousing.core.sensors

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** Земне прискорення, м/с². */
const val GRAVITY = 9.80665f

/**
 * Нахил пристрою.
 * @param pitch тангаж (нахил уперед/назад), градуси
 * @param roll крен (нахил уліво/вправо), градуси
 * @param tilt загальний кут відхилення площини екрана від горизонталі, градуси
 */
data class Tilt(val pitch: Float, val roll: Float, val tilt: Float)

/**
 * ПР20: математика для користувацьких компонентів (індикатор нахилу, шкала, компас).
 * Телефон, покладений на сонячну панель, працює як інклінометр: показує кут нахилу панелі
 * і відхилення від оптимального кута для широти Києва (≈ 35°).
 */
object TiltMath {
    /** Оптимальний кут нахилу панелей СЕС для Києва (широта 50,4°), градуси. */
    const val OPTIMAL_PANEL_ANGLE = 35f

    private fun deg(rad: Double) = (rad * 180 / PI).toFloat()

    /** Кути нахилу з вектора гравітації (показання акселерометра у спокої). */
    fun fromAccelerometer(ax: Float, ay: Float, az: Float): Tilt {
        val pitch = deg(atan2(-ax.toDouble(), sqrt((ay * ay + az * az).toDouble())))
        val roll = deg(atan2(ay.toDouble(), az.toDouble()))
        val g = sqrt((ax * ax + ay * ay + az * az).toDouble())
        val tilt = if (g == 0.0) 0f else deg(kotlin.math.acos((az / g).coerceIn(-1.0, 1.0)))
        return Tilt(pitch, roll, tilt)
    }

    /**
     * Зміщення «бульбашки» рівня у діапазоні −1…1 по кожній осі.
     * Бульбашка рухається в бік, протилежний до вектора гравітації в площині екрана.
     */
    fun bubbleOffset(ax: Float, ay: Float, maxTiltG: Float = GRAVITY / 2): Pair<Float, Float> =
        (-ax / maxTiltG).coerceIn(-1f, 1f) to (ay / maxTiltG).coerceIn(-1f, 1f)

    /** Відхилення від оптимального кута панелі, градуси (знак: + круто, − полого). */
    fun panelDeviation(tiltDeg: Float, optimal: Float = OPTIMAL_PANEL_ANGLE) = tiltDeg - optimal

    /** Оцінка втрат генерації через неоптимальний кут (спрощено: ≈ 0,8 % на кожен градус понад 5°). */
    fun panelLossPct(tiltDeg: Float, optimal: Float = OPTIMAL_PANEL_ANGLE): Float =
        ((abs(tiltDeg - optimal) - 5f).coerceAtLeast(0f) * 0.8f).coerceAtMost(60f)

    /** Азимут (курс) з магнітометра для пристрою, що лежить горизонтально, градуси 0…360. */
    fun heading(mx: Float, my: Float): Float {
        val h = deg(atan2(-mx.toDouble(), my.toDouble()))
        return (h + 360f) % 360f
    }

    /** Назва сторони світу для азимуту. */
    fun compassPoint(heading: Float): String {
        val names = listOf("Пн", "ПнСх", "Сх", "ПдСх", "Пд", "ПдЗх", "Зх", "ПнЗх")
        return names[(((heading % 360) + 22.5f) / 45f).toInt() % 8]
    }
}

/**
 * Комплементарний фільтр: поєднує гіроскоп (точний на коротких інтервалах, але «дрейфує»)
 * і акселерометр (стабільний у середньому, але шумний). angle = α·(angle + ω·dt) + (1 − α)·accAngle.
 * Це приклад комбінування даних кількох датчиків в одному компоненті (просунутий рівень ПР20).
 */
class ComplementaryFilter(private val alpha: Float = 0.96f) {
    var angle: Float = 0f
        private set
    private var initialized = false

    fun update(accAngleDeg: Float, gyroRateDegPerSec: Float, dtSec: Float): Float {
        angle = if (!initialized) {
            initialized = true
            accAngleDeg
        } else {
            alpha * (angle + gyroRateDegPerSec * dtSec) + (1 - alpha) * accAngleDeg
        }
        return angle
    }
}
