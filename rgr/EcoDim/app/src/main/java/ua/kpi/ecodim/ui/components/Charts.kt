package ua.kpi.ecodim.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import ua.kpi.ecodim.domain.fmt
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

data class Series(val name: String, val color: Color, val values: List<Double>)
data class Limit(val name: String, val value: Double)

/** Округлений крок сітки: 1, 2 або 5 на степінь десяти. */
internal fun niceStep(range: Double, count: Int = 4): Double {
    if (range <= 0) return 1.0
    val raw = range / count
    val power = 10.0.pow(floor(log10(raw)))
    return power * when {
        raw / power <= 1 -> 1
        raw / power <= 2 -> 2
        raw / power <= 5 -> 5
        else -> 10
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(series: List<Series>, selected: Int?, labels: List<String>, unit: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            series.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(10.dp).background(s.color, CircleShape))
                    val value = selected?.let { s.values.getOrNull(it) }?.let { ": ${it.fmt()} $unit" }.orEmpty()
                    Text(s.name + value, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Hint(selected?.let { labels[it] } ?: "Торкніться графіка, щоб побачити значення")
    }
}

/** Вибір точки дотиком або веденням пальця. Вертикальне прокручування екрана не блокується. */
private fun Modifier.pickIndex(count: Int, axis: Float, onPick: (Int?) -> Unit, indexAt: (x: Float, width: Float) -> Int) =
    pointerInput(count) {
        awaitEachGesture {
            var pointer = awaitFirstDown(requireUnconsumed = false)
            while (true) {
                val plot = size.width - axis
                if (count > 0) onPick(indexAt(pointer.position.x - axis, plot).coerceIn(0, count - 1))
                val next = awaitPointerEvent().changes.firstOrNull { it.id == pointer.id } ?: break
                if (!next.pressed || next.isConsumed) break
                pointer = next
            }
        }
    }

@Composable
fun LineChart(
    series: List<Series>,
    labels: List<String>,
    unit: String,
    description: String,
    modifier: Modifier = Modifier,
    limit: Limit? = null,
) {
    val count = labels.size
    if (count < 2) {
        EmptyState("Збираємо дані для графіка…", modifier)
        return
    }
    var selected by remember(count) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerLowest

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Legend(series, selected, labels, unit)
        val axis = 38.dp
        val axisPx = with(androidx.compose.ui.platform.LocalDensity.current) { axis.toPx() }
        Canvas(
            Modifier.fillMaxWidth().height(180.dp).semantics { contentDescription = description }
                .pickIndex(count, axisPx, { selected = it }) { x, w -> (x / w * (count - 1)).roundToInt() },
        ) {
            val plot = plotArea(axisPx)
            val top = maxOf(series.maxOf { it.values.maxOrNull() ?: 0.0 }, limit?.value ?: 0.0)
            val max = drawGrid(plot, top, grid, measurer, style)
            fun x(i: Int) = plot.left + plot.width * i / (count - 1)
            fun y(v: Double) = plot.bottom - (v / max * plot.height).toFloat()

            limit?.let {
                val ly = y(it.value)
                drawLine(ink, Offset(plot.left, ly), Offset(plot.right, ly), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
                val text = measurer.measure("${it.name} ${it.value.fmt(0)}", style)
                // підпис стоїть над верхньою точкою ліній у правій частині графіка, щоб не перекривати їх
                val from = ((count - 1) * (1 - text.size.width / plot.width)).toInt().coerceAtLeast(0)
                val peak = series.maxOf { s -> s.values.drop(from).maxOrNull() ?: 0.0 }
                val bottom = minOf(ly, y(maxOf(peak, 0.0)))
                drawText(text, topLeft = Offset(plot.right - text.size.width, bottom - text.size.height - 3.dp.toPx()))
            }
            series.forEach { s ->
                val line = Path()
                s.values.forEachIndexed { i, v -> if (i == 0) line.moveTo(x(i), y(v)) else line.lineTo(x(i), y(v)) }
                val area = Path().apply { addPath(line); lineTo(x(s.values.lastIndex), plot.bottom); lineTo(x(0), plot.bottom); close() }
                drawPath(area, s.color.copy(alpha = 0.10f))
                drawPath(line, s.color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            selected?.let { i ->
                drawLine(ink, Offset(x(i), plot.top), Offset(x(i), plot.bottom), 1.dp.toPx())
                series.forEach { s ->
                    s.values.getOrNull(i)?.let { v ->
                        drawCircle(surface, 6.dp.toPx(), Offset(x(i), y(v)))
                        drawCircle(s.color, 4.dp.toPx(), Offset(x(i), y(v)))
                    }
                }
            }
            drawXLabels(labels, plot, measurer, style, ::x)
        }
    }
}

/** Стовпчики, складені з кількох рядів: наприклад, день і ніч одного місяця. */
@Composable
fun StackedBarChart(series: List<Series>, labels: List<String>, unit: String, description: String, modifier: Modifier = Modifier) {
    val count = labels.size
    if (count == 0) {
        EmptyState("Поки немає даних", modifier)
        return
    }
    var selected by remember(count) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Legend(series, selected, labels, unit)
        val axisPx = with(androidx.compose.ui.platform.LocalDensity.current) { 38.dp.toPx() }
        Canvas(
            Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = description }
                .pickIndex(count, axisPx, { selected = it }) { x, w -> floor(x / w * count).toInt() },
        ) {
            val plot = plotArea(axisPx)
            val top = labels.indices.maxOf { i -> series.sumOf { it.values[i] } }
            val max = drawGrid(plot, top, grid, measurer, style)
            val slot = plot.width / count
            val bar = minOf(slot * 0.65f, 24.dp.toPx())
            val gap = 2.dp.toPx()
            labels.indices.forEach { i ->
                val left = plot.left + slot * i + (slot - bar) / 2
                var bottom = plot.bottom
                val alpha = if (selected == null || selected == i) 1f else 0.45f
                series.forEachIndexed { k, s ->
                    val h = (s.values[i] / max * plot.height).toFloat()
                    val last = k == series.lastIndex
                    val height = (h - if (last) 0f else gap).coerceAtLeast(0f)
                    drawBar(Rect(Offset(left, bottom - h + if (last) 0f else gap), Size(bar, height)), s.color.copy(alpha = alpha), rounded = last)
                    bottom -= h
                }
            }
            drawXLabels(labels, plot, measurer, style) { plot.left + slot * (it + 0.5f) }
        }
    }
}

private fun DrawScope.plotArea(axis: Float) = Rect(axis, 8.dp.toPx(), size.width - 4.dp.toPx(), size.height - 20.dp.toPx())

private fun DrawScope.drawBar(r: Rect, color: Color, rounded: Boolean) {
    val corner = if (rounded) CornerRadius(minOf(4.dp.toPx(), r.height)) else CornerRadius.Zero
    drawPath(Path().apply { addRoundRect(RoundRect(r, topLeft = corner, topRight = corner)) }, color)
}

private fun DrawScope.drawGrid(plot: Rect, top: Double, color: Color, measurer: TextMeasurer, style: TextStyle): Double {
    val step = niceStep(maxOf(top, 1.0) * 1.05)
    val lines = ceil(maxOf(top, 1.0) * 1.05 / step).toInt()
    val max = lines * step
    for (i in 0..lines) {
        val y = plot.bottom - plot.height * i / lines
        drawLine(color, Offset(plot.left, y), Offset(plot.right, y), 1f)
        val text = measurer.measure((i * step).fmt(if (step < 1) 1 else 0), style)
        drawText(text, topLeft = Offset(plot.left - text.size.width - 6.dp.toPx(), y - text.size.height / 2))
    }
    return max
}

/** Підписи проріджуються так, щоб сусідні не накладалися. */
private fun DrawScope.drawXLabels(labels: List<String>, plot: Rect, measurer: TextMeasurer, style: TextStyle, x: (Int) -> Float) {
    val widest = labels.maxOf { measurer.measure(it, style).size.width } + 16.dp.toPx()
    val every = ceil(widest * labels.size / plot.width).toInt().coerceAtLeast(1)
    var free = 0f
    labels.indices.filter { it % every == 0 }.forEach { i ->
        val text = measurer.measure(labels[i], style)
        val left = (x(i) - text.size.width / 2).coerceIn(plot.left - 4.dp.toPx(), plot.right - text.size.width)
        if (left < free) return@forEach
        drawText(text, topLeft = Offset(left, plot.bottom + 4.dp.toPx()))
        free = left + text.size.width + 6.dp.toPx()
    }
}
