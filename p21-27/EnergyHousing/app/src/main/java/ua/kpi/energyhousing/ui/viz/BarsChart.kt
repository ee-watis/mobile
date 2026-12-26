package ua.kpi.energyhousing.ui.viz

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.energyhousing.core.charts.nearestIndex
import ua.kpi.energyhousing.core.charts.niceStep
import ua.kpi.energyhousing.ui.common.fmt
import kotlin.math.ceil

/** Стовпчикова діаграма: стовпчики «виростають» при кожній зміні даних, дотик показує точне значення. */
@Composable
fun BarsChart(points: List<Pair<String, Double>>, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val grow = remember(points) { Animatable(0f) }
    LaunchedEffect(points) { grow.animateTo(1f, tween(600)) }
    val m = rememberTextMeasurer()
    val c = MaterialTheme.colorScheme
    Canvas(modifier.testTag("bars").pointerInput(points) {
        val left = 40.dp.toPx()
        detectTapGestures { p -> selected = if (p.x < left || points.isEmpty()) null else nearestIndex(p.x - left, size.width - left, points.size) }
    }) {
        if (points.isEmpty()) return@Canvas
        val left = 40.dp.toPx(); val bottom = size.height - 18.dp.toPx(); val top = 20.dp.toPx()
        val step = niceStep(points.maxOf { it.second }, 4)
        val max = ceil(points.maxOf { it.second } / step).coerceAtLeast(1.0) * step
        fun y(v: Double) = (bottom - v / max * (bottom - top)).toFloat()
        val label = TextStyle(fontSize = 10.sp, color = c.onSurfaceVariant)
        var v = 0.0
        while (v <= max + step / 100) {
            drawLine(c.outlineVariant, Offset(left, y(v)), Offset(size.width, y(v)))
            val t = m.measure(v.fmt(0), label)
            drawText(t, topLeft = Offset(left - t.size.width - 5.dp.toPx(), y(v) - t.size.height / 2))
            v += step
        }
        val slot = (size.width - left) / points.size
        val w = slot * .66f
        val every = ceil(points.size / 7f).toInt()
        points.forEachIndexed { i, (name, value) ->
            val x = left + slot * i + (slot - w) / 2
            val yy = y(value * grow.value)
            drawRoundRect(if (selected == null || selected == i) color else color.copy(alpha = .35f), Offset(x, yy), Size(w, bottom - yy), CornerRadius(4f))
            if (i % every == 0) { val t = m.measure(name, label); drawText(t, topLeft = Offset((x + w / 2 - t.size.width / 2).coerceAtMost(size.width - t.size.width), bottom + 2.dp.toPx())) }
        }
        selected?.let { i ->
            val t = m.measure("${points[i].first}: ${points[i].second.fmt()}", TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.inverseOnSurface))
            val bw = t.size.width + 16f
            val x = (left + slot * (i + .5f) - bw / 2).coerceIn(left, size.width - bw)
            drawRoundRect(c.inverseSurface, Offset(x, 0f), Size(bw, t.size.height + 8f), CornerRadius(8f))
            drawText(t, topLeft = Offset(x + 8f, 4f))
        }
    }
}
