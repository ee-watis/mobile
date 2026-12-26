package ua.kpi.energyhousing.ui.viz

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.energyhousing.core.monitor.Metric
import ua.kpi.energyhousing.core.monitor.ResourceLevel
import kotlin.math.roundToInt

/** У темній темі ті самі рівні позначаються світлішими відтінками. */
@Composable
fun ResourceLevel.color(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < .3f
    return when (this) {
        ResourceLevel.OK -> if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)
        ResourceLevel.WARN -> if (dark) Color(0xFFFFB74D) else Color(0xFFE65100)
        ResourceLevel.CRITICAL -> if (dark) Color(0xFFEF9A9A) else Color(0xFFC62828)
    }
}

/** Поділкова шкала: 30 рисок на дузі 270°, активні риски плавно «заповнюються» і змінюють колір за рівнем. */
@Composable
fun TickGauge(metric: Metric, pct: Float, modifier: Modifier = Modifier, caption: String = metric.title) {
    val v by animateFloatAsState(pct.coerceIn(0f, 100f), tween(700), label = "gauge")
    val color by animateColorAsState(metric.level(pct).color(), tween(700), label = "level")
    val c = MaterialTheme.colorScheme
    val m = rememberTextMeasurer()
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = "$caption: ${pct.roundToInt()} %" }) {
        val r = size.minDimension / 2
        val n = 30
        repeat(n + 1) { i ->
            val a = Math.toRadians(135.0 + 270.0 * i / n)
            val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
            val on = i * 100f / n <= v && v > .5f
            drawLine(if (on) color else c.outlineVariant, center + dir * (r * .74f), center + dir * (r * if (on) .97f else .92f), r * .055f, StrokeCap.Round)
        }
        val num = m.measure("${v.roundToInt()}%", TextStyle(fontSize = (r / density * .42f).sp, fontWeight = FontWeight.Bold, color = c.onSurface))
        val cap = m.measure(caption, TextStyle(fontSize = 12.sp, color = c.onSurfaceVariant))
        drawText(num, topLeft = center - Offset(num.size.width / 2f, num.size.height * .55f))
        drawText(cap, topLeft = Offset(center.x - cap.size.width / 2, center.y + r * .62f))
    }
}

/** Графік останніх вимірів: нові точки з'являються праворуч, вісь Y завжди 0–100 %. */
@Composable
fun HistoryChart(values: List<Float>, capacity: Int, color: Color, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val m = rememberTextMeasurer()
    Canvas(modifier.semantics { contentDescription = "Історія, точок: ${values.size}" }) {
        val left = 34.dp.toPx(); val w = size.width - left; val pad = 6.dp.toPx(); val h = size.height - pad * 2
        fun y(v: Float) = pad + h * (1 - v.coerceIn(0f, 100f) / 100)
        listOf(0, 50, 100).forEach { t ->
            drawLine(c.outlineVariant, Offset(left, y(t.toFloat())), Offset(size.width, y(t.toFloat())))
            val l = m.measure("$t%", TextStyle(fontSize = 10.sp, color = c.onSurfaceVariant))
            drawText(l, topLeft = Offset(0f, (y(t.toFloat()) - l.size.height / 2).coerceIn(0f, size.height - l.size.height)))
        }
        if (values.isEmpty()) return@Canvas
        val step = w / (capacity - 1)
        fun x(i: Int) = size.width - (values.lastIndex - i) * step
        if (values.size > 1) {
            val path = Path().apply { values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
            val area = Path().apply { addPath(path); lineTo(x(values.lastIndex), y(0f)); lineTo(x(0), y(0f)); close() }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = .35f), color.copy(alpha = .03f))))
            drawPath(path, color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        }
        drawCircle(color, 4.dp.toPx(), Offset(size.width - 4.dp.toPx(), y(values.last())))
    }
}
