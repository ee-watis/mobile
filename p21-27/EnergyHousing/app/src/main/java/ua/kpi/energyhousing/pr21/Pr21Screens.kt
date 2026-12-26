package ua.kpi.energyhousing.pr21

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SolarPower
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.energy.EnergyFlowModel
import ua.kpi.energyhousing.core.energy.LoadZone
import ua.kpi.energyhousing.core.energy.Trend
import ua.kpi.energyhousing.ui.common.ChipFlow
import ua.kpi.energyhousing.ui.common.Hint
import ua.kpi.energyhousing.ui.common.Panel
import ua.kpi.energyhousing.ui.common.ScreenColumn
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.common.vmFactory
import ua.kpi.energyhousing.ui.sensors.OriginBadge
import ua.kpi.energyhousing.ui.sensors.Sparkline
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow
import ua.kpi.energyhousing.ui.viz.EnergyFlowDiagram
import kotlin.math.roundToInt

private fun Float.f(d: Int = 1) = toDouble().fmt(d)

fun LoadZone.color(): Color = when (this) {
    LoadZone.LOW -> SkyBlue
    LoadZone.NORMAL -> EcoGreen
    LoadZone.HIGH -> Color(0xFFEF6C00)
    LoadZone.CRITICAL -> ErrorRed
}

// ===================== Базовий рівень =====================

/** Значок панелі «котиться» в бік нахилу. Пружина згладжує стрибки між показаннями датчика. */
@Composable
private fun TiltPlate(s: TiltState) {
    val x by animateFloatAsState(s.dx, spring(dampingRatio = .6f, stiffness = 90f), label = "x")
    val y by animateFloatAsState(s.dy, spring(dampingRatio = .6f, stiffness = 90f), label = "y")
    val color by animateColorAsState(if (s.tilt < 5f) EcoGreen else if (s.tilt < 20f) Color(0xFFEF6C00) else ErrorRed, tween(500), label = "color")
    val grid = MaterialTheme.colorScheme.outlineVariant
    BoxWithConstraints(Modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .5f)).testTag("plate"), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            for (k in 1..3) drawCircle(grid, size.minDimension * k / 6.4f, style = Stroke(2f))
            drawLine(grid, Offset(0f, center.y), Offset(size.width, center.y), 2f)
            drawLine(grid, Offset(center.x, 0f), Offset(center.x, size.height), 2f)
        }
        val reach = maxWidth * .38f
        // graphicsLayer переміщує вже намальований елемент: без повторного вимірювання розмітки
        Box(Modifier.size(56.dp).graphicsLayer { translationX = x * reach.toPx(); translationY = y * reach.toPx(); rotationZ = x * 25 }
            .background(color, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.SolarPower, "Панель", tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}

/** Смуга, що плавно росте до нового значення і змінює колір. */
@Composable
private fun AnimatedBar(share: Float, color: Color, modifier: Modifier = Modifier) {
    val w by animateFloatAsState(share.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "bar")
    Box(modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(w).background(color, RoundedCornerShape(11.dp)))
    }
}

/** ПР21, базовий рівень: індикатор нахилу і анімована смуга генерації. */
@Composable
fun Pr21Basic() {
    val vm: Pr21BasicViewModel = viewModel(key = "pr21-basic", factory = vmFactory { Pr21BasicViewModel(it.phoneSensors) })
    val s by vm.state.collectAsStateWithLifecycle()
    val power by animateFloatAsState(s.powerKw, tween(700), label = "power")
    val barColor by animateColorAsState(if (s.sunPct < 30) SkyBlue else if (s.sunPct < 70) SolarYellow else EcoGreen, tween(700), label = "barColor")
    ScreenColumn {
        ScreenHeader("Нахил і генерація", "Елемент зміщується за акселерометром, смуга – за повзунком")
        Panel("Нахил кріплення панелі") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TiltPlate(s)
                Text("${s.tilt.f()}°", style = MaterialTheme.typography.headlineSmall)
                OriginBadge(s.origin)
            }
        }
        Panel("Потужність СЕС: ${power.f()} кВт") {
            AnimatedBar(s.powerKw / EnergyFlowModel.SOLAR_PEAK_KW, barColor)
            Text("Сонце: ${s.sunPct.roundToInt()} %", style = MaterialTheme.typography.bodyMedium)
            Slider(s.sunPct, vm::setSun, valueRange = 0f..100f)
        }
    }
}

// ===================== Середній рівень =====================

private val ringColors = mapOf(RingId.TILT to Color(0xFF0288D1), RingId.VIBRATION to Color(0xFF8E24AA))

/** Кругова діаграма з трьох кілець. Одна Transition веде кути, колір і товщину, тому вони змінюються разом. */
@Composable
private fun Rings(s: RingsState, modifier: Modifier) {
    val tr = updateTransition(s, label = "rings")
    val load by tr.animateFloat({ tween(800, easing = FastOutSlowInEasing) }, label = "load") { it.pct(RingId.LOAD) }
    val tilt by tr.animateFloat({ tween(800, easing = FastOutSlowInEasing) }, label = "tilt") { it.pct(RingId.TILT) }
    val vib by tr.animateFloat({ tween(800, easing = FastOutSlowInEasing) }, label = "vib") { it.pct(RingId.VIBRATION) }
    val color by tr.animateColor({ tween(800) }, label = "zone") { it.zone.color() }
    val focus = RingId.entries.map { id -> tr.animateFloat({ spring() }, label = "w$id") { if (it.selected == id) 1.35f else 1f }.value }
    // Пульсація привертає увагу лише в критичній зоні
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(1f, 1.04f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "p")
    val track = MaterialTheme.colorScheme.surfaceVariant
    val sel = s.rings.getValue(s.selected)
    Box(modifier.aspectRatio(1f).graphicsLayer { val k = if (s.zone == LoadZone.CRITICAL) pulse else 1f; scaleX = k; scaleY = k }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val base = size.minDimension * .062f
            listOf(load to color, tilt to ringColors.getValue(RingId.TILT), vib to ringColors.getValue(RingId.VIBRATION)).forEachIndexed { i, (v, c) ->
                val r = size.minDimension / 2 - base * (1f + i * 1.6f)
                val tl = Offset(center.x - r, center.y - r)
                drawArc(track, 0f, 360f, false, tl, Size(r * 2, r * 2), style = Stroke(base * focus[i]))
                drawArc(c, -90f, v * 3.6f, false, tl, Size(r * 2, r * 2), style = Stroke(base * focus[i], cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Нове число заїжджає знизу, якщо зростає, і зверху, якщо спадає
            AnimatedContent(sel.current.f() to sel.trend, transitionSpec = {
                val dir = if (targetState.second == Trend.DOWN) -1 else 1
                (slideInVertically { it * dir / 2 } + fadeIn()) togetherWith (slideOutVertically { -it * dir / 2 } + fadeOut())
            }, label = "number") { (text, _) -> Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
            Text(s.selected.unit, style = MaterialTheme.typography.bodyMedium)
            Text("${sel.trend.sign} ${sel.trend.title}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** ПР21, середній рівень: кілька показників у русі, вибір кільця, зона навантаження. */
@Composable
fun Pr21Medium() {
    val vm: Pr21MediumViewModel = viewModel(key = "pr21-medium", factory = vmFactory { Pr21MediumViewModel(it.phoneSensors) })
    val s by vm.state.collectAsStateWithLifecycle()
    val zoneColor by animateColorAsState(s.zone.color(), tween(800), label = "z")
    ScreenColumn {
        ScreenHeader("Показники в реальному часі", "Кільця: навантаження, нахил панелі, вібрація кріплення")
        Panel {
            Rings(s, Modifier.widthIn(max = 250.dp).fillMaxWidth().align(Alignment.CenterHorizontally))
            Text("Зона навантаження: ${s.zone.title.lowercase()}", color = zoneColor, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        RingId.entries.forEach { id ->
            val v = s.rings.getValue(id)
            val c = if (id == RingId.LOAD) zoneColor else ringColors.getValue(id)
            Panel(modifier = Modifier.clickable { vm.select(id) }.animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(12.dp).background(c, CircleShape))
                    Text(" ${id.title}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text("${v.current.f()} ${id.unit} ${v.trend.sign}", fontWeight = FontWeight.Bold)
                }
                if (s.selected == id) {
                    Sparkline(v.history, c, 0f, id.max, Modifier.fillMaxWidth().height(54.dp), capacity = 40)
                    if (v.history.isNotEmpty()) Hint("мін ${v.history.min().f()} · сер ${v.history.average().fmt()} · макс ${v.history.max().f()} ${id.unit}")
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(vm::togglePause) { Text(if (s.paused) "Продовжити" else "Пауза") }
            OriginBadge(s.origin)
        }
    }
}

// ===================== Просунутий рівень =====================

@Composable
private fun NodeDetails(s: DashboardState) {
    val b = s.balance
    Panel(s.selected.title, Modifier.animateContentSize()) {
        Text(when (s.selected) {
            FlowNode.SOLAR -> "Генерація ${b.solarKw.f()} кВт при куті ${s.inputs.panelTilt.f(0)}° і сонці ${s.inputs.sunPct.f(0)} %. Найкращий кут – 35°."
            FlowNode.HOUSE -> "Споживання ${b.loadKw.f()} кВт. Власні джерела покривають ${b.autonomyPct.f(0)} %."
            FlowNode.BATTERY -> "Заряд ${s.inputs.batteryPct.f()} %, " + if (b.batteryKw > .5f) "заряджається: ${b.batteryKw.f()} кВт." else if (b.batteryKw < -.5f) "віддає ${(-b.batteryKw).f()} кВт." else "в очікуванні."
            FlowNode.GRID -> if (b.gridKw > .5f) "Купуємо ${b.gridKw.f()} кВт." else if (b.gridKw < -.5f) "Продаємо надлишок: ${(-b.gridKw).f()} кВт." else "Обміну з мережею немає."
        }, style = MaterialTheme.typography.bodyMedium)
        if (s.selected == FlowNode.SOLAR || s.selected == FlowNode.HOUSE) Hint("Натисніть на вузол ще раз, щоб змінити значення.")
    }
}

@Composable
private fun LabeledSlider(text: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(text, style = MaterialTheme.typography.bodySmall)
        Slider(value, onChange, valueRange = range, modifier = Modifier.height(30.dp))
    }
}

@Composable
private fun DashboardControls(s: DashboardState, vm: Pr21AdvancedViewModel) {
    Panel("Керування") {
        LabeledSlider("Сонце ${s.inputs.sunPct.f(0)} %", s.inputs.sunPct, 0f..100f, vm::setSun)
        LabeledSlider("Споживання ${s.inputs.loadKw.f(0)} кВт", s.inputs.loadKw, 0f..150f, vm::setLoad)
        LabeledSlider("Кут панелі ${s.inputs.panelTilt.f(0)}°", s.inputs.panelTilt, 0f..90f, vm::setTilt)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Кут з акселерометра", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(s.tiltFromSensor, vm::useSensor)
        }
    }
    Panel("Вигляд") {
        ChipFlow(FlowPalette.entries, { it == s.style.palette }, { it.title }) { p -> vm.style { it.copy(palette = p) } }
        LabeledSlider("Масштаб ×${s.style.scale.f()}", s.style.scale, .6f..1.6f) { v -> vm.style { it.copy(scale = v) } }
        LabeledSlider("Швидкість ×${s.style.speed.f()}", s.style.speed, .3f..3f) { v -> vm.style { it.copy(speed = v) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Вектори датчиків", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(s.style.vectors, { v -> vm.style { it.copy(vectors = v) } })
        }
    }
}

/** ПР21, просунутий рівень: пов'язані показники, два датчики, налаштування вигляду. */
@Composable
fun Pr21Advanced() {
    val vm: Pr21AdvancedViewModel = viewModel(key = "pr21-advanced", factory = vmFactory { Pr21AdvancedViewModel(it.phoneSensors) })
    val s by vm.state.collectAsStateWithLifecycle()
    val diagram: @Composable () -> Unit = {
        Panel {
            EnergyFlowDiagram(s.balance, s.inputs.batteryPct, s.selected, s.accel, s.gyro, s.style, s.running, vm::tap, Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(vm::toggleRun) { Text(if (s.running) "Пауза" else "Продовжити") }
                Column { OriginBadge(s.origin); Hint("синя стрілка – прискорення, фіолетова – обертання") }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 700.dp) Row {
            ScreenColumn(Modifier.weight(1f)) { ScreenHeader("Перетоки енергії"); diagram() }
            ScreenColumn(Modifier.weight(1f)) { NodeDetails(s); DashboardControls(s, vm) }
        } else ScreenColumn {
            ScreenHeader("Перетоки енергії", "Зміна одного вузла впливає на решту")
            diagram(); NodeDetails(s); DashboardControls(s, vm)
        }
    }
}
