package ua.kpi.energyhousing.ui.sensors

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * ПР20: користувацькі Compose-компоненти для специфічних датчиків.
 * Усі компоненти «тупі» (stateless): отримують дані датчика параметрами, а не підписуються на датчик самі.
 * Тому їх можна перевикористати з будь-яким джерелом (StateFlow, LiveData, тестові значення) і показати в Preview.
 * Плавність забезпечує animate*AsState: коли нове значення датчика приходить у параметр, компонент
 * не «стрибає», а анімує перехід пружиною (spring).
 */

/**
 * Індикатор нахилу («бульбашковий рівень»). Бульбашка зміщується від центру пропорційно до нахилу.
 * @param offsetX зміщення по X у діапазоні −1…1
 * @param offsetY зміщення по Y у діапазоні −1…1
 * @param level true – пристрій майже горизонтальний (бульбашка в центральному колі)
 */
@Composable
fun TiltBubble(
    offsetX: Float,
    offsetY: Float,
    modifier: Modifier = Modifier,
    bubbleColor: Color = Color(0xFF2E7D32),
    level: Boolean = false,
) {
    val x by animateFloatAsState(offsetX, spring(stiffness = Spring.StiffnessLow), label = "bubbleX")
    val y by animateFloatAsState(offsetY, spring(stiffness = Spring.StiffnessLow), label = "bubbleY")
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = "Індикатор нахилу" }) {
        val r = size.minDimension / 2
        val c = center
        drawCircle(Brush.radialGradient(listOf(Color(0xFFE8F5E9), Color(0xFFA5D6A7)), c, r), r, c)
        drawCircle(Color(0xFF1B5E20), r, c, style = Stroke(4f))
        drawCircle(Color(0xFF1B5E20), r * 0.18f, c, style = Stroke(3f))
        drawLine(Color(0x661B5E20), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 2f)
        drawLine(Color(0x661B5E20), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 2f)
        listOf(0.4f, 0.7f).forEach { drawCircle(Color(0x331B5E20), r * it, c, style = Stroke(2f)) }
        val br = r * 0.14f
        val travel = r - br - 6f
        val pos = Offset(c.x + x * travel, c.y + y * travel)
        drawCircle(if (level) Color(0xFFFFB300) else bubbleColor, br, pos)
        drawCircle(Color.White.copy(alpha = 0.6f), br * 0.35f, pos + Offset(-br * 0.3f, -br * 0.3f))
    }
}

/**
 * Дугова шкала (gauge) для кута нахилу з цільовою зоною.
 * @param value поточне значення
 * @param max максимум шкали
 * @param target ціль (наприклад, оптимальний кут панелі 35°), позначається рискою
 * @param tolerance допуск навколо цілі – зелений сектор
 */
@Composable
fun ArcGauge(
    value: Float,
    max: Float,
    modifier: Modifier = Modifier,
    target: Float? = null,
    tolerance: Float = 5f,
    color: Color = Color(0xFF0277BD),
    unit: String = "°",
    caption: String = "",
) {
    val animated by animateFloatAsState(value.coerceIn(0f, max), spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow), label = "gauge")
    val measurer = rememberTextMeasurer()
    Canvas(modifier.aspectRatio(1.6f).semantics { contentDescription = "Шкала: ${"%.1f".format(value)}$unit" }) {
        val stroke = size.minDimension * 0.09f
        val d = min(size.width, size.height * 2f) - stroke * 2
        val topLeft = Offset((size.width - d) / 2, stroke)
        val arc = Size(d, d)
        // фон шкали (півколо від 180° до 360°)
        drawArc(Color(0xFFE0E0E0), 180f, 180f, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        if (target != null) {
            val a0 = 180f + (target - tolerance).coerceAtLeast(0f) / max * 180f
            val sweep = (tolerance * 2) / max * 180f
            drawArc(Color(0x662E7D32), a0, sweep, false, topLeft, arc, style = Stroke(stroke))
        }
        drawArc(color, 180f, animated / max * 180f, false, topLeft, arc, style = Stroke(stroke * 0.6f, cap = StrokeCap.Round))
        val c = Offset(size.width / 2, topLeft.y + d / 2)
        val r = d / 2
        if (target != null) {
            val a = Math.toRadians((180.0 + target / max * 180.0))
            drawLine(Color(0xFF1B5E20), c + Offset((cos(a) * (r - stroke)).toFloat(), (sin(a) * (r - stroke)).toFloat()),
                c + Offset((cos(a) * (r + stroke)).toFloat(), (sin(a) * (r + stroke)).toFloat()), 5f)
        }
        // стрілка
        val a = Math.toRadians((180.0 + animated / max * 180.0))
        drawLine(Color(0xFF263238), c, c + Offset((cos(a) * r * 0.8).toFloat(), (sin(a) * r * 0.8).toFloat()), 7f, StrokeCap.Round)
        drawCircle(Color(0xFF263238), stroke * 0.5f, c)
        val label = measurer.measure("${"%.1f".format(animated)}$unit", TextStyle(fontSize = 26.sp, color = color))
        drawText(label, topLeft = Offset(c.x - label.size.width / 2, c.y - r * 0.45f - label.size.height / 2))
        if (caption.isNotEmpty()) {
            val cap = measurer.measure(caption, TextStyle(fontSize = 12.sp, color = Color(0xFF546E7A)))
            drawText(cap, topLeft = Offset(c.x - cap.size.width / 2, c.y + 6f))
        }
    }
}

/** Налаштування вигляду компонента SensorVectorPanel (передаються параметром – компонент кастомізується). */
@Immutable
data class VectorPanelStyle(
    val accelColor: Color = Color(0xFF0277BD),
    val gyroColor: Color = Color(0xFF6A1B9A),
    val compassColor: Color = Color(0xFFC62828),
    val scale: Float = 1f,
    val strokeWidth: Float = 8f,
    val showGrid: Boolean = true,
    val showAccel: Boolean = true,
    val showGyro: Boolean = true,
    val showCompass: Boolean = true,
)

/**
 * Комбінований компонент для кількох датчиків одночасно (просунутий рівень ПР20):
 *  – компас: картушка повертається за азимутом із магнітометра;
 *  – синя стрілка: проєкція вектора прискорення (акселерометр) на площину екрана;
 *  – фіолетова дуга і стрілка: кутова швидкість навколо осі z (гіроскоп) і проєкція (x, y).
 * Масштаб, кольори, товщина ліній і видимість шарів задаються через VectorPanelStyle.
 */
@Composable
fun SensorVectorPanel(
    accel: List<Float>,
    gyro: List<Float>,
    headingDeg: Float,
    modifier: Modifier = Modifier,
    style: VectorPanelStyle = VectorPanelStyle(),
) {
    val ax by animateFloatAsState(accel.getOrElse(0) { 0f }, label = "ax")
    val ay by animateFloatAsState(accel.getOrElse(1) { 0f }, label = "ay")
    val gx by animateFloatAsState(gyro.getOrElse(0) { 0f }, label = "gx")
    val gy by animateFloatAsState(gyro.getOrElse(1) { 0f }, label = "gy")
    val gz by animateFloatAsState(gyro.getOrElse(2) { 0f }, label = "gz")
    val heading by animateFloatAsState(headingDeg, label = "heading")
    val measurer = rememberTextMeasurer()
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = "Векторна панель датчиків" }) {
        val r = size.minDimension / 2 * 0.92f
        val c = center
        if (style.showGrid) {
            listOf(0.33f, 0.66f, 1f).forEach { drawCircle(Color(0x22000000), r * it, c, style = Stroke(2f)) }
            drawLine(Color(0x22000000), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 2f)
            drawLine(Color(0x22000000), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 2f)
        }
        if (style.showCompass) {
            rotate(-heading, c) {
                listOf("Пн" to 0f, "Сх" to 90f, "Пд" to 180f, "Зх" to 270f).forEach { (name, deg) ->
                    val a = Math.toRadians(deg - 90.0)
                    val t = measurer.measure(name, TextStyle(fontSize = 13.sp, color = if (deg == 0f) style.compassColor else Color(0xFF455A64)))
                    val p = c + Offset((cos(a) * r * 0.86).toFloat(), (sin(a) * r * 0.86).toFloat())
                    drawText(t, topLeft = Offset(p.x - t.size.width / 2, p.y - t.size.height / 2))
                }
                for (deg in 0 until 360 step 15) {
                    val a = Math.toRadians(deg - 90.0)
                    val inner = if (deg % 45 == 0) 0.93f else 0.97f
                    drawLine(Color(0xFF90A4AE), c + Offset((cos(a) * r * inner).toFloat(), (sin(a) * r * inner).toFloat()),
                        c + Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat()), 2f)
                }
                val needle = Path().apply {
                    moveTo(c.x, c.y - r * 0.7f); lineTo(c.x - r * 0.06f, c.y); lineTo(c.x + r * 0.06f, c.y); close()
                }
                drawPath(needle, style.compassColor.copy(alpha = 0.35f))
            }
        }
        if (style.showAccel) arrow(c, Offset(-ax, ay) * (r / 10f * style.scale), style.accelColor, style.strokeWidth, r)
        if (style.showGyro) {
            arrow(c, Offset(gy, gx) * (r / 2f * style.scale), style.gyroColor, style.strokeWidth * 0.7f, r)
            val sweep = (gz * 90f * style.scale).coerceIn(-300f, 300f)
            drawArc(style.gyroColor, -90f, sweep, false, Offset(c.x - r * 0.25f, c.y - r * 0.25f), Size(r * 0.5f, r * 0.5f),
                style = Stroke(style.strokeWidth * 0.6f, cap = StrokeCap.Round))
        }
        drawCircle(Color(0xFF263238), 6f, c)
    }
}

/** Стрілка вектора з наконечником; довжина обмежена радіусом компонента. */
private fun DrawScope.arrow(from: Offset, vec: Offset, color: Color, width: Float, maxLen: Float) {
    val len = sqrt(vec.x * vec.x + vec.y * vec.y)
    if (len < 1f) return
    val v = if (len > maxLen) vec * (maxLen / len) else vec
    val end = from + v
    drawLine(color, from, end, width, StrokeCap.Round)
    val ang = atan2(v.y, v.x)
    val head = width * 3
    val p = Path().apply {
        moveTo(end.x + cos(ang) * head * 0.6f, end.y + sin(ang) * head * 0.6f)
        lineTo(end.x + cos(ang + 2.5f) * head, end.y + sin(ang + 2.5f) * head)
        lineTo(end.x + cos(ang - 2.5f) * head, end.y + sin(ang - 2.5f) * head)
        close()
    }
    drawPath(p, color)
}

/** Лінійна шкала однієї осі (−max…+max) з анімованим заповненням від центру. */
@Composable
fun AxisBar(value: Float, max: Float, color: Color, modifier: Modifier = Modifier) {
    val v by animateFloatAsState((value / max).coerceIn(-1f, 1f), label = "axis")
    Canvas(modifier) {
        val h = size.height
        drawRoundRect(Color(0xFFE0E0E0), size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
        val mid = size.width / 2
        val w = mid * v
        drawRect(color, Offset(if (w >= 0) mid else mid + w, 0f), Size(kotlin.math.abs(w), h))
        drawLine(Color(0xFF263238), Offset(mid, 0f), Offset(mid, h), 2f)
    }
}
