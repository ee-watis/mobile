package ua.kpi.energyhousing.pr26

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.monitor.Metric
import ua.kpi.energyhousing.core.monitor.ResourceSnapshot
import ua.kpi.energyhousing.core.monitor.formatBytes
import ua.kpi.energyhousing.data.settings.Accent
import ua.kpi.energyhousing.data.settings.ThemeMode
import ua.kpi.energyhousing.data.settings.ThemeSettings
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.ChipFlow
import ua.kpi.energyhousing.ui.common.Hint
import ua.kpi.energyhousing.ui.common.Panel
import ua.kpi.energyhousing.ui.common.ScreenColumn
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.common.vmFactory
import ua.kpi.energyhousing.ui.theme.EnergyHousingTheme
import ua.kpi.energyhousing.ui.viz.HistoryChart
import ua.kpi.energyhousing.ui.viz.TickGauge
import ua.kpi.energyhousing.ui.viz.color
import kotlin.math.roundToInt

/** Пояснення під показником: одиниці виміру замість самих відсотків. */
private fun detail(m: Metric, s: ResourceSnapshot): String = when (m) {
    Metric.CPU -> "${s.cpuScope.title}, ядер: ${s.cores}"
    Metric.RAM -> "${formatBytes(s.ramUsed)} з ${formatBytes(s.ramTotal)}"
    Metric.BATTERY -> (if (s.charging) "заряджається" else "від батареї") + ", ${s.batteryTempC.toDouble().fmt()} °C"
    Metric.NETWORK -> "↓ ${formatBytes(s.rxPerSec)}/с  ↑ ${formatBytes(s.txPerSec)}/с"
    Metric.STORAGE -> "${formatBytes(s.storageUsed)} з ${formatBytes(s.storageTotal)}"
}

@Composable
private fun resourceVm(level: String): ResourceViewModel = viewModel(key = "pr26-$level", factory = vmFactory { ResourceViewModel(it.resourceSource) })

@Composable
private fun Waiting(error: String?) = if (error != null) StatusBanner(error, BannerKind.ERROR) else CircularProgressIndicator()

// ===================== Базовий рівень =====================

@Composable
private fun ResourceBar(m: Metric, s: ResourceSnapshot) {
    val pct = m.value(s)
    val v by animateFloatAsState(pct / 100, tween(600), label = "bar")
    val color by animateColorAsState(m.level(pct).color(), label = "c")
    Panel(m.title) {
        Row { Text("${pct.roundToInt()} %", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall); Text(m.level(pct).title, color = color, fontWeight = FontWeight.Bold) }
        LinearProgressIndicator({ v }, Modifier.fillMaxWidth().height(10.dp), color = color)
        Hint(detail(m, s))
    }
}

/** ПР26, базовий рівень: CPU, пам'ять і батарея у смугах прогресу. */
@Composable
fun Pr26Basic() {
    val vm = resourceVm("basic")
    val s by vm.state.collectAsStateWithLifecycle()
    val e by vm.error.collectAsStateWithLifecycle()
    ScreenColumn {
        ScreenHeader("Ресурси пристрою", "Оновлення щосекунди")
        s?.let { listOf(Metric.CPU, Metric.RAM, Metric.BATTERY).forEach { m -> ResourceBar(m, it) } } ?: Waiting(e)
    }
}

// ===================== Середній рівень =====================

/** ПР26, середній рівень: власні шкали, натискання показує подробиці, світла й темна теми. */
@Composable
fun Pr26Medium() {
    val vm = resourceVm("medium")
    val s by vm.state.collectAsStateWithLifecycle()
    val e by vm.error.collectAsStateWithLifecycle()
    var dark by rememberSaveable { mutableStateOf(false) }
    var focus by rememberSaveable { mutableStateOf(Metric.CPU) }
    // Вкладена тема діє лише на цей екран; тему всього застосунку змінює просунутий рівень
    EnergyHousingTheme(ThemeSettings(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)) {
        ScreenColumn {
            ScreenHeader("Шкали ресурсів", "Натисніть на шкалу, щоб побачити подробиці")
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Темна тема", Modifier.weight(1f)); Switch(dark, { dark = it }, Modifier.testTag("dark")) }
            val r = s
            if (r == null) Waiting(e) else {
                Panel(modifier = Modifier.widthIn(max = 520.dp)) {
                    TickGauge(focus, focus.value(r), Modifier.widthIn(max = 230.dp).fillMaxWidth().align(Alignment.CenterHorizontally))
                    Text("Стан: ${focus.level(focus.value(r)).title}", Modifier.align(Alignment.CenterHorizontally), color = focus.level(focus.value(r)).color(), fontWeight = FontWeight.Bold)
                    Text(detail(focus, r), Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.bodyMedium)
                }
                Row(Modifier.widthIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Metric.CPU, Metric.RAM, Metric.BATTERY, Metric.STORAGE).forEach { m ->
                        TickGauge(m, m.value(r), Modifier.weight(1f).clickable { focus = m })
                    }
                }
            }
        }
    }
}

// ===================== Просунутий рівень =====================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Settings(s: MonitorState, theme: ThemeSettings, vm: MonitorViewModel) {
    Panel("Що показувати") {
        ChipFlow(Metric.entries, { it in s.metrics }, { it.title }, vm::toggle)
        Text("Оновлення", style = MaterialTheme.typography.labelLarge)
        ChipFlow(listOf(500L, 1_000L, 3_000L), { it == s.periodMs }, { "${(it / 1000.0).fmt(if (it % 1000 == 0L) 0 else 1)} с" }, vm::period)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(vm::togglePause) { Text(if (s.paused) "Продовжити" else "Пауза") }
            Button(vm::toggleStress) { Text(if (s.stress) "Зупинити навантаження" else "Навантажити CPU") }
        }
    }
    Panel("Тема застосунку") {
        ChipFlow(ThemeMode.entries, { it == theme.mode }, { it.title }) { vm.saveTheme(theme.copy(mode = it)) }
        ChipFlow(Accent.entries, { it == theme.accent }, { it.title }) { vm.saveTheme(theme.copy(accent = it)) }
        Hint("Вибір зберігається і діє на всі екрани")
    }
}

@Composable
private fun Dashboard(s: MonitorState, error: String?, vm: MonitorViewModel, columns: Int) {
    val last = s.last
    if (last == null || error != null) { Waiting(error); return }
    Panel("${s.focus.title}: ${s.focus.value(last).roundToInt()} %", Modifier.animateContentSize()) {
        HistoryChart(s.history.series(s.focus), s.history.capacity, s.focus.level(s.focus.value(last)).color(), Modifier.fillMaxWidth().height(130.dp))
        val v = s.history.series(s.focus)
        Hint("${detail(s.focus, last)} · сер. ${v.average().fmt(0)} % · макс. ${v.max().roundToInt()} %")
    }
    Metric.entries.filter { it in s.metrics }.chunked(columns).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { m -> TickGauge(m, m.value(last), Modifier.weight(1f).clickable { vm.focus(m) }.padding(4.dp)) }
            repeat(columns - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
        }
    }
}

/** ПР26, просунутий рівень: дашборд з історією, мережею, сховищем і збереженою темою. */
@Composable
fun Pr26Advanced() {
    val vm: MonitorViewModel = viewModel(key = "pr26-advanced", factory = vmFactory { MonitorViewModel(it.resourceSource, it.themeStore) })
    val s by vm.state.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 700.dp) Row {
            ScreenColumn(Modifier.weight(1.2f)) { ScreenHeader("Монітор ресурсів"); Dashboard(s, error, vm, 5) }
            ScreenColumn(Modifier.weight(1f)) { Settings(s, theme, vm) }
        } else ScreenColumn {
            ScreenHeader("Монітор ресурсів", "Натисніть на шкалу, щоб відкрити її графік")
            Dashboard(s, error, vm, 3); Settings(s, theme, vm)
        }
    }
}
