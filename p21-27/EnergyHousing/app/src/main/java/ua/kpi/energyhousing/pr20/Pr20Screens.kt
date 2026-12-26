package ua.kpi.energyhousing.pr20

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.core.sensors.TiltMath
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.sensors.ArcGauge
import ua.kpi.energyhousing.ui.sensors.AxisBar
import ua.kpi.energyhousing.ui.sensors.OriginBadge
import ua.kpi.energyhousing.ui.sensors.SensorVectorPanel
import ua.kpi.energyhousing.ui.sensors.TiltBubble
import ua.kpi.energyhousing.ui.sensors.VectorPanelStyle
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.SkyBlue

private fun Float.f(d: Int = 1) = this.toDouble().fmt(d)

// ===================== Базовий рівень =====================

/** ПР20, базовий рівень: індикатор нахилу (бульбашковий рівень) на акселерометрі. */
@Composable
fun Pr20Basic() {
    val vm: Pr20ViewModel = viewModel(key = "pr20-basic", factory = Pr20ViewModel.factory(setOf(SensorType.ACCELEROMETER)))
    val s by vm.state.collectAsStateWithLifecycle()
    val (bx, by) = s.bubble
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeader("Рівень для монтажу обладнання", "TiltBubble: бульбашка зміщується за нахилом телефону (акселерометр)")
        OriginBadge(s.origin)
        TiltBubble(bx, by, Modifier.widthIn(max = 300.dp).fillMaxWidth(), level = s.isLevel)
        Text(if (s.isLevel) "Горизонтально – можна кріпити" else "Нахил ${s.tilt.tilt.f()}°", style = MaterialTheme.typography.headlineSmall,
            color = if (s.isLevel) EcoGreen else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
        Text("Тангаж ${s.tilt.pitch.f()}° · крен ${s.tilt.roll.f()}°", style = MaterialTheme.typography.bodyLarge)
        Text("a = (${s.accel[0].f(2)}; ${s.accel[1].f(2)}; ${s.accel[2].f(2)}) м/с² · оновлень ${s.updates}", style = MaterialTheme.typography.bodySmall)
        Text("Покладіть телефон на щиток, бойлер чи кронштейн – індикатор покаже, чи рівно встановлено обладнання.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}

// ===================== Середній рівень =====================

/** ПР20, середній рівень: інклінометр сонячної панелі – дугова шкала з анімацією і шкали осей. */
@Composable
fun Pr20Medium() {
    val vm: Pr20ViewModel = viewModel(key = "pr20-medium", factory = Pr20ViewModel.factory(setOf(SensorType.ACCELEROMETER)))
    val s by vm.state.collectAsStateWithLifecycle()
    val angle = s.panelAngle
    val dev = TiltMath.panelDeviation(angle)
    val loss = TiltMath.panelLossPct(angle)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Кут нахилу сонячної панелі", "ArcGauge: Canvas + animateFloatAsState; ціль ${TiltMath.OPTIMAL_PANEL_ANGLE.toInt()}° ± 5° для Києва")
        Card(Modifier.fillMaxWidth()) {
            ArcGauge(angle, 90f, Modifier.fillMaxWidth().padding(12.dp), target = TiltMath.OPTIMAL_PANEL_ANGLE, color = SkyBlue,
                caption = "кут до горизонту")
        }
        StatusBanner(
            when {
                kotlin.math.abs(dev) <= 5f -> "Кут оптимальний: втрат генерації немає"
                dev < 0 -> "Збільште кут на ${(-dev).f()}° · орієнтовні втрати ${loss.f()} %"
                else -> "Зменште кут на ${dev.f()}° · орієнтовні втрати ${loss.f()} %"
            },
            if (kotlin.math.abs(dev) <= 5f) BannerKind.OK else BannerKind.WARN,
        )
        Text("Прискорення по осях, м/с²", style = MaterialTheme.typography.labelLarge)
        listOf("x" to SkyBlue, "y" to EcoGreen, "z" to Color(0xFF6A1B9A)).forEachIndexed { i, (name, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.width(18.dp), fontWeight = FontWeight.Bold)
                AxisBar(s.accel[i], 12f, color, Modifier.weight(1f).height(14.dp))
                Text(" ${s.accel[i].f(2)}", Modifier.width(56.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = vm::calibrate) { Text("Калібрувати") }
            OutlinedButton(onClick = vm::resetCalibration, enabled = s.calibration != 0f) { Text("Скинути") }
            if (s.calibration != 0f) Text("зсув ${s.calibration.f()}°", style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ===================== Просунутий рівень =====================

private val palette = listOf(Color(0xFF0277BD), Color(0xFF6A1B9A), Color(0xFF2E7D32), Color(0xFFE65100), Color(0xFFC62828), Color(0xFF263238))

@Composable
private fun ColorPicker(label: String, selected: Color, onPick: (Color) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, Modifier.width(96.dp), style = MaterialTheme.typography.bodySmall)
        palette.forEach { c ->
            Spacer(Modifier.size(26.dp).background(c, CircleShape)
                .border(if (c == selected) 3.dp else 0.dp, if (c == selected) Color(0xFFFFB300) else Color.Transparent, CircleShape)
                .clickable { onPick(c) }.semantics { contentDescription = "$label колір" })
        }
    }
}

@Composable
private fun Toggle(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null)
        Text(" $text", style = MaterialTheme.typography.bodySmall)
    }
}

/** ПР20, просунутий рівень: векторна панель трьох датчиків із налаштуванням вигляду. */
@Composable
fun Pr20Advanced() {
    val vm: Pr20ViewModel = viewModel(key = "pr20-advanced",
        factory = Pr20ViewModel.factory(setOf(SensorType.ACCELEROMETER, SensorType.GYROSCOPE, SensorType.MAGNETOMETER)))
    val s by vm.state.collectAsStateWithLifecycle()
    val st by vm.style.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        val panel: @Composable (Modifier) -> Unit = { m ->
            Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                SensorVectorPanel(s.accel, s.gyro, s.heading, Modifier.widthIn(max = if (wide) 330.dp else 300.dp).fillMaxWidth(), st)
                Text("Азимут ${s.heading.f(0)}° (${TiltMath.compassPoint(s.heading)}) · |a| = ${kotlin.math.sqrt(s.accel.sumOf { (it * it).toDouble() }).fmt(2)} м/с²",
                    style = MaterialTheme.typography.bodyMedium)
                Text("ω = (${s.gyro[0].f(2)}; ${s.gyro[1].f(2)}; ${s.gyro[2].f(2)}) рад/с · крен (фільтр) ${s.fusedRoll.f()}°",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        val settings: @Composable () -> Unit = {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Налаштування компонента", style = MaterialTheme.typography.titleSmall)
                    Row {
                        Toggle("Акселерометр", st.showAccel) { v -> vm.updateStyle { it.copy(showAccel = v) } }
                        Toggle("Гіроскоп", st.showGyro) { v -> vm.updateStyle { it.copy(showGyro = v) } }
                    }
                    Row {
                        Toggle("Компас", st.showCompass) { v -> vm.updateStyle { it.copy(showCompass = v) } }
                        Toggle("Сітка", st.showGrid) { v -> vm.updateStyle { it.copy(showGrid = v) } }
                    }
                    ColorPicker("Акселерометр", st.accelColor) { c -> vm.updateStyle { it.copy(accelColor = c) } }
                    ColorPicker("Гіроскоп", st.gyroColor) { c -> vm.updateStyle { it.copy(gyroColor = c) } }
                    Text("Масштаб векторів ×${st.scale.f()}", style = MaterialTheme.typography.bodySmall)
                    Slider(st.scale, { v -> vm.updateStyle { it.copy(scale = v) } }, valueRange = 0.5f..3f, modifier = Modifier.height(30.dp))
                    Text("Товщина ліній ${st.strokeWidth.f(0)} px", style = MaterialTheme.typography.bodySmall)
                    Slider(st.strokeWidth, { v -> vm.updateStyle { it.copy(strokeWidth = v) } }, valueRange = 2f..16f, modifier = Modifier.height(30.dp))
                    OutlinedButton(onClick = { vm.updateStyle { VectorPanelStyle() } }) { Text("Скинути вигляд") }
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    ScreenHeader("Векторна панель датчиків", "Акселерометр + гіроскоп + магнітометр в одному компоненті")
                    panel(Modifier.fillMaxWidth().padding(top = 8.dp))
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { settings() }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ScreenHeader("Векторна панель датчиків", "Акселерометр + гіроскоп + магнітометр")
                OriginBadge(s.origin)
                panel(Modifier.fillMaxWidth())
                if (!st.showAccel && !st.showGyro && !st.showCompass) StatusBanner("Усі шари вимкнено", BannerKind.WARN)
                settings()
            }
        }
    }
}

