package ua.kpi.ecodim.ui.devices

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.ecodim.domain.ComplexMode
import ua.kpi.ecodim.domain.Device
import ua.kpi.ecodim.domain.DeviceChange
import ua.kpi.ecodim.domain.SheddingPlan
import ua.kpi.ecodim.domain.fmt
import ua.kpi.ecodim.ui.components.Banner
import ua.kpi.ecodim.ui.components.EmptyState
import ua.kpi.ecodim.ui.components.Hint
import ua.kpi.ecodim.ui.components.MaxContentWidth
import ua.kpi.ecodim.ui.components.Panel
import ua.kpi.ecodim.ui.components.ScreenPadding
import ua.kpi.ecodim.ui.components.Stat
import ua.kpi.ecodim.ui.components.StatRow
import kotlin.math.roundToInt

@Composable
fun DevicesScreen(viewModel: DevicesViewModel) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    if (s.devices.isEmpty()) {
        EmptyState(s.error ?: "Завантажуємо обладнання…", loading = s.loading, action = "Повторити".takeIf { !s.loading }, onAction = viewModel::refresh)
        return
    }
    LazyColumn(MaxContentWidth, contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        s.error?.let { item { Banner("$it. Зміни не застосовано.", icon = Icons.Filled.WarningAmber, action = "Оновити", onAction = viewModel::refresh) } }
        item { LoadPanel(s, viewModel) }
        item { ModePanel(s, viewModel::setMode) }
        s.groups.forEach { (category, devices) ->
            item(key = category.name) {
                Panel(title = category.title) {
                    devices.forEach { DeviceRow(it, !s.busy, viewModel::change) }
                }
            }
        }
    }
    s.plan?.let { PlanDialog(it, viewModel::applyPlan, viewModel::dismissPlan) }
}

@Composable
private fun LoadPanel(s: DevicesState, viewModel: DevicesViewModel) = Panel {
    StatRow {
        Stat("Увесь комплекс", s.loadKw?.let { "${it.fmt(0)} кВт" } ?: "–", Modifier.weight(1f), "ліміт ${s.limitKw.fmt(0)}", alert = s.overload)
        Stat("З них обладнання", "${s.devicesKw.fmt(0)} кВт", Modifier.weight(1f))
    }
    Button(viewModel::makePlan, Modifier.fillMaxWidth(), enabled = s.overload && !s.busy) { Text("Знизити пік") }
    if (!s.overload) Hint("Навантаження в межах ліміту, втручання не потрібне")
}

@Composable
private fun ModePanel(s: DevicesState, onMode: (ComplexMode) -> Unit) = Panel(title = "Режим роботи") {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ComplexMode.entries.forEach { m -> FilterChip(s.mode == m, { onMode(m) }, { Text(m.title) }, enabled = !s.busy) }
    }
    Hint(s.mode?.hint ?: "Рівні змінено вручну")
}

@Composable
private fun DeviceRow(d: Device, enabled: Boolean, onChange: (Device, Boolean, Int) -> Unit) {
    var level by remember(d.level) { mutableFloatStateOf(d.level.toFloat()) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.name, style = MaterialTheme.typography.bodyLarge)
                Hint(if (d.isCritical) "${d.currentKw.fmt()} кВт, керується лише на місці" else "${d.currentKw.fmt()} із ${d.ratedKw.fmt()} кВт")
            }
            Switch(d.isOn, { onChange(d, it, d.level) }, Modifier.semantics { contentDescription = d.name }, enabled = enabled && !d.isCritical)
        }
        if (d.adjustable && d.isOn) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Slider(
                level, { level = it }, Modifier.weight(1f).semantics { contentDescription = "Рівень: ${d.name}" }, enabled = enabled,
                valueRange = d.minLevel.toFloat()..100f, onValueChangeFinished = { onChange(d, true, level.roundToInt()) },
            )
            Text("${level.roundToInt()} %", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun PlanDialog(plan: SheddingPlan, onApply: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Зниження на ${plan.savedKw.fmt(0)} кВт") },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            plan.changes.forEach { Text("${it.device.name}: ${it.describe()}") }
            if (plan.shortageKw > 0) Text("До ліміту бракуватиме ще ${plan.shortageKw.fmt(0)} кВт, решта обладнання критична.", color = MaterialTheme.colorScheme.error)
        }
    },
    confirmButton = { TextButton(onApply, enabled = plan.changes.isNotEmpty()) { Text("Застосувати") } },
    dismissButton = { TextButton(onDismiss) { Text("Скасувати") } },
)

private fun DeviceChange.describe() = if (isOn) "з ${device.level} до $level %" else "вимкнути"
