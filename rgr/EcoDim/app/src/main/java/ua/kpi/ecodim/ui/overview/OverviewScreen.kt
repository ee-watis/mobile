package ua.kpi.ecodim.ui.overview

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.ecodim.domain.EventKind
import ua.kpi.ecodim.domain.Telemetry
import ua.kpi.ecodim.domain.fmt
import ua.kpi.ecodim.domain.time
import ua.kpi.ecodim.domain.toKyiv
import ua.kpi.ecodim.ui.components.Banner
import ua.kpi.ecodim.ui.components.EmptyState
import ua.kpi.ecodim.ui.components.Hint
import ua.kpi.ecodim.ui.components.Limit
import ua.kpi.ecodim.ui.components.LineChart
import ua.kpi.ecodim.ui.components.MaxContentWidth
import ua.kpi.ecodim.ui.components.Panel
import ua.kpi.ecodim.ui.components.ScreenPadding
import ua.kpi.ecodim.ui.components.Series
import ua.kpi.ecodim.ui.components.Stat
import ua.kpi.ecodim.ui.components.StatRow
import ua.kpi.ecodim.ui.events.EventRow
import ua.kpi.ecodim.ui.theme.LocalChartColors

@Composable
fun OverviewScreen(viewModel: OverviewViewModel, onOpenEvents: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OverviewContent(state, viewModel::setRange, onOpenEvents)
}

@Composable
fun OverviewContent(state: OverviewState, onRange: (ChartRange) -> Unit, onOpenEvents: () -> Unit) {
    val t = state.latest
    if (t == null) {
        EmptyState(state.error ?: "Підключаємося до диспетчерської…", loading = state.error == null)
        return
    }
    LazyColumn(MaxContentWidth, contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.error?.let { item { Banner("$it. Показано останні збережені дані за ${t.timestamp.toKyiv().time()}.") } }
        item { PowerPanel(t, state) }
        item {
            Panel(title = "Якість електроенергії на вводі") {
                StatRow {
                    Stat("Напруга", "${t.voltage.fmt(0)} В", Modifier.weight(1f), "норма 207–253", EventKind.VOLTAGE in state.problems)
                    Stat("Частота", "${t.frequency.fmt(2)} Гц", Modifier.weight(1f), "норма 49,5–50,5", EventKind.FREQUENCY in state.problems)
                }
                StatRow {
                    Stat("cos φ", t.powerFactor.fmt(2), Modifier.weight(1f), "не менше 0,90", EventKind.POWER_FACTOR in state.problems)
                    Stat("Струм фази", "${t.current.fmt(0)} А", Modifier.weight(1f))
                }
            }
        }
        item { LoadChart(state, onRange) }
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Останні події", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onOpenEvents) { Text("Усі події") }
                }
                if (state.events.isEmpty()) Hint("Відхилень не було")
                state.events.forEach { EventRow(it) }
            }
        }
    }
}

@Composable
private fun PowerPanel(t: Telemetry, state: OverviewState) {
    val overload = EventKind.OVERLOAD in state.problems
    val share by animateFloatAsState((t.loadKw / state.limitKw).toFloat().coerceIn(0f, 1f), label = "load")
    Panel {
        Text("Навантаження комплексу", style = MaterialTheme.typography.titleMedium)
        Text("${t.loadKw.fmt(0)} кВт", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold,
            color = if (overload) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        LinearProgressIndicator({ share }, Modifier.fillMaxWidth().height(8.dp),
            color = if (overload) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, drawStopIndicator = {})
        Hint(
            if (overload) "Перевищено ліміт ${state.limitKw.fmt(0)} кВт. Зменшити пік можна на вкладці «Техніка»."
            else "${(t.loadKw / state.limitKw * 100).fmt(0)} % від ліміту ${state.limitKw.fmt(0)} кВт",
            color = if (overload) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        StatRow {
            Stat("Сонячна станція", "${t.solarKw.fmt()} кВт", Modifier.weight(1f))
            Stat(if (t.gridKw >= 0) "З мережі" else "У мережу", "${kotlin.math.abs(t.gridKw).fmt()} кВт", Modifier.weight(1f))
        }
    }
}

@Composable
private fun LoadChart(state: OverviewState, onRange: (ChartRange) -> Unit) {
    val colors = LocalChartColors.current
    Panel(title = "Споживання і генерація, кВт") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ChartRange.entries.forEachIndexed { i, r ->
                SegmentedButton(r == state.range, { onRange(r) }, SegmentedButtonDefaults.itemShape(i, ChartRange.entries.size)) { Text(r.title) }
            }
        }
        LineChart(
            series = listOf(
                Series("Споживання", colors.load, state.points.map { it.loadKw }),
                Series("Сонце", colors.solar, state.points.map { it.solarKw }),
            ),
            labels = state.points.map { it.timestamp.toKyiv().time() },
            unit = "кВт",
            description = "Графік споживання і сонячної генерації",
            limit = Limit("ліміт", state.limitKw),
        )
    }
}
