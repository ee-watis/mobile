package ua.kpi.energyhousing.ui.viz

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import ua.kpi.energyhousing.core.energy.EnergyFlowModel
import ua.kpi.energyhousing.core.energy.FlowBalance
import ua.kpi.energyhousing.pr21.FlowNode
import ua.kpi.energyhousing.pr21.FlowStyle
import kotlin.math.abs
import kotlin.math.roundToInt

private val positions = mapOf(FlowNode.SOLAR to Offset(.5f, .17f), FlowNode.HOUSE to Offset(.83f, .5f), FlowNode.GRID to Offset(.17f, .5f), FlowNode.BATTERY to Offset(.5f, .83f))

/**
 * Схема перетоків енергії. Товщина лінії і розмір вузла залежать від потужності, частинки біжать у напрямку
 * передачі енергії. Числа анімуються пружиною, а рух частинок – нескінченним переходом.
 * У центрі – вектори акселерометра (нахил) і гіроскопа (обертання).
 */
@Composable
fun EnergyFlowDiagram(
    balance: FlowBalance, batteryPct: Float, selected: FlowNode, accel: List<Float>, gyro: List<Float>,
    style: FlowStyle, running: Boolean, onTap: (FlowNode) -> Unit, modifier: Modifier = Modifier,
) {
    @Composable fun smooth(v: Float, label: String) = animateFloatAsState(v, spring(stiffness = 120f), label = label)
    val solar by smooth(balance.solarKw, "solar")
    val load by smooth(balance.loadKw, "load")
    val battery by smooth(balance.batteryKw, "battery")
    val grid by smooth(balance.gridKw, "grid")
    val charge by smooth(batteryPct, "charge")
    val ax by smooth(accel[0] / 9.81f, "ax"); val ay by smooth(accel[1] / 9.81f, "ay")
    val gx by smooth(gyro[0], "gx"); val gy by smooth(gyro[1], "gy")
    val phase by rememberInfiniteTransition(label = "flow").animateFloat(0f, 1f,
        infiniteRepeatable(tween((1800 / style.speed).roundToInt(), easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val measurer = rememberTextMeasurer()
    val c = MaterialTheme.colorScheme
    val tap by rememberUpdatedState(onTap)

    Canvas(modifier.aspectRatio(1.12f).testTag("flow").semantics {
        contentDescription = "Схема перетоків: СЕС ${balance.solarKw.roundToInt()}, будинок ${balance.loadKw.roundToInt()}, акумулятор ${balance.batteryKw.roundToInt()}, мережа ${balance.gridKw.roundToInt()} кВт"
    }.pointerInput(Unit) {
        detectTapGestures { p ->
            val hit = positions.entries.minBy { (_, o) -> (Offset(o.x * size.width, o.y * size.height) - p).getDistance() }
            if ((Offset(hit.value.x * size.width, hit.value.y * size.height) - p).getDistance() < size.width * .17f) tap(hit.key)
        }
    }) {
        fun at(n: FlowNode) = positions.getValue(n).let { Offset(it.x * size.width, it.y * size.height) }
        val center = Offset(size.width / 2, size.height / 2)
        val p = style.palette
        val moving = if (running) phase else 0f
        // Усі потоки сходяться в центральному щиті: значення > 0 – до щита, < 0 – від нього
        link(at(FlowNode.SOLAR), center, solar, p.solar, moving, style.scale)
        link(at(FlowNode.HOUSE), center, -load, c.primary, moving, style.scale)
        link(at(FlowNode.BATTERY), center, -battery, p.battery, moving, style.scale)
        link(at(FlowNode.GRID), center, grid, p.grid, moving, style.scale)

        val r = size.minDimension * .085f
        drawCircle(c.surface, r * 1.15f, center)
        drawCircle(c.outline, r * 1.15f, center, style = Stroke(3f))
        if (style.vectors) {
            val k = r * 1.05f
            arrow(center, center + Offset((-ax * 2 * k).coerceIn(-k, k), (ay * 2 * k).coerceIn(-k, k)), Color(0xFF0288D1))
            arrow(center, center + Offset((gx * k).coerceIn(-k, k), (gy * k).coerceIn(-k, k)), Color(0xFF8E24AA))
        }

        node(measurer, at(FlowNode.SOLAR), FlowNode.SOLAR.title, "${solar.roundToInt()} кВт", solar / EnergyFlowModel.SOLAR_PEAK_KW, p.solar, selected == FlowNode.SOLAR, style.scale, c.surface, c.onSurface)
        node(measurer, at(FlowNode.HOUSE), FlowNode.HOUSE.title, "${load.roundToInt()} кВт", load / EnergyFlowModel.LOAD_MAX_KW, c.primary, selected == FlowNode.HOUSE, style.scale, c.surface, c.onSurface)
        node(measurer, at(FlowNode.BATTERY), FlowNode.BATTERY.title, "${charge.roundToInt()} %", charge / 100, p.battery, selected == FlowNode.BATTERY, style.scale, c.surface, c.onSurface)
        node(measurer, at(FlowNode.GRID), FlowNode.GRID.title, "${if (grid < -.5f) "−" else ""}${abs(grid).roundToInt()} кВт", abs(grid) / 150f, p.grid, selected == FlowNode.GRID, style.scale, c.surface, c.onSurface)
    }
}

private fun DrawScope.link(from: Offset, to: Offset, kw: Float, color: Color, phase: Float, scale: Float) {
    val on = abs(kw) > .5f
    val w = (3f + abs(kw) / 150f * 14f) * scale * density / 2.6f
    drawLine(color.copy(alpha = if (on) .35f else .12f), from, to, w, StrokeCap.Round)
    if (!on) return
    repeat(4) { i ->
        val t = ((phase + i / 4f) % 1f).let { if (kw > 0) it else 1f - it }
        drawCircle(color, w * .75f + 1.5f, from + (to - from) * t)
    }
}

private fun DrawScope.arrow(from: Offset, to: Offset, color: Color) {
    drawLine(color, from, to, 6f, StrokeCap.Round)
    drawCircle(color, 8f, to)
}

private fun DrawScope.node(m: TextMeasurer, at: Offset, title: String, value: String, share: Float, color: Color, selected: Boolean, scale: Float, bg: Color, ink: Color) {
    val r = size.minDimension * .135f * (.85f + .15f * scale)
    drawCircle(bg, r, at)
    if (selected) drawCircle(color.copy(alpha = .22f), r * 1.18f, at)
    drawCircle(bg, r * .98f, at)
    val s = r * .16f
    drawCircle(color.copy(alpha = .22f), r - s / 2, at, style = Stroke(s))
    drawArc(color, -90f, 360f * share.coerceIn(0f, 1f), false, at - Offset(r - s / 2, r - s / 2), Size(2 * r - s, 2 * r - s), style = Stroke(s, cap = StrokeCap.Round))
    val v = m.measure(value, TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ink))
    val t = m.measure(title, TextStyle(fontSize = 9.sp, color = ink))
    drawText(v, topLeft = at - Offset(v.size.width / 2f, v.size.height * .85f))
    drawText(t, topLeft = at + Offset(-t.size.width / 2f, v.size.height * .18f))
}
