package ua.kpi.energyhousing.ui.sensors

import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ElectricMeter
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import ua.kpi.energyhousing.core.sensors.SensorOrigin
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow

/** Іконка для типу датчика. */
fun SensorType.icon(): ImageVector = when (this) {
    SensorType.LIGHT -> Icons.Filled.LightMode
    SensorType.ACCELEROMETER -> Icons.Filled.Vibration
    SensorType.GYROSCOPE -> Icons.Filled.ScreenRotation
    SensorType.MAGNETOMETER -> Icons.Filled.Explore
    SensorType.PRESSURE -> Icons.Filled.Compress
    SensorType.TEMPERATURE -> Icons.Filled.Thermostat
    SensorType.VOLTAGE -> Icons.Filled.Bolt
    SensorType.CURRENT -> Icons.Filled.ElectricMeter
}

/** Колір ряду даних для типу датчика. */
fun SensorType.color(): Color = when (this) {
    SensorType.LIGHT -> SolarYellow
    SensorType.ACCELEROMETER -> SkyBlue
    SensorType.GYROSCOPE -> Color(0xFF6A1B9A)
    SensorType.MAGNETOMETER -> Color(0xFF00838F)
    SensorType.PRESSURE -> Color(0xFF5D4037)
    SensorType.TEMPERATURE -> Color(0xFFE65100)
    SensorType.VOLTAGE -> EcoGreen
    SensorType.CURRENT -> Color(0xFF283593)
}

/** Мітка джерела даних: апаратний датчик чи імітація. */
@Composable
fun OriginBadge(origin: SensorOrigin, virtual: Boolean = false) {
    val text = if (virtual) "IoT ВРП · імітація" else origin.title
    Pill(text, if (origin == SensorOrigin.PHONE) EcoGreen else MaterialTheme.colorScheme.outline)
}

/**
 * Мінімалістичний лінійний графік (sparkline) на Canvas з необов'язковими пороговими лініями.
 * @param values значення в порядку надходження
 * @param min нижня межа осі Y
 * @param max верхня межа осі Y
 * @param thresholds горизонтальні пунктирні лінії порогів
 */
@Composable
fun Sparkline(
    values: List<Float>,
    color: Color,
    min: Float,
    max: Float,
    modifier: Modifier = Modifier,
    thresholds: List<Float> = emptyList(),
    capacity: Int = values.size,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val range = (max - min).takeIf { it > 0f } ?: 1f
        fun y(v: Float) = size.height * (1f - ((v - min) / range).coerceIn(0f, 1f))
        // сітка: 3 горизонтальні лінії
        for (i in 0..2) {
            val gy = size.height * i / 2f
            drawLine(grid, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
        }
        thresholds.forEach { t ->
            drawLine(ErrorRed, Offset(0f, y(t)), Offset(size.width, y(t)), strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        if (values.size < 2) return@Canvas
        val n = capacity.coerceAtLeast(values.size)
        val step = size.width / (n - 1).coerceAtLeast(1)
        val offset = (n - values.size) * step // нові значення праворуч, графік «їде» вліво
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = offset + i * step
            if (i == 0) path.moveTo(x, y(v)) else path.lineTo(x, y(v))
        }
        drawPath(path, color, style = Stroke(width = 4f))
        drawCircle(color, 6f, Offset(offset + (values.size - 1) * step, y(values.last())))
    }
}
