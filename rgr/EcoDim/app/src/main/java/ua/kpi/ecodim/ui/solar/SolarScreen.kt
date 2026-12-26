package ua.kpi.ecodim.ui.solar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.ecodim.data.repository.Forecast
import ua.kpi.ecodim.data.repository.ForecastSource
import ua.kpi.ecodim.domain.SolarPlan
import ua.kpi.ecodim.domain.SolarPlanner
import ua.kpi.ecodim.domain.dateTime
import ua.kpi.ecodim.domain.fmt
import ua.kpi.ecodim.domain.time
import ua.kpi.ecodim.domain.toKyiv
import ua.kpi.ecodim.ui.components.Banner
import ua.kpi.ecodim.ui.components.EmptyState
import ua.kpi.ecodim.ui.components.Hint
import ua.kpi.ecodim.ui.components.LineChart
import ua.kpi.ecodim.ui.components.MaxContentWidth
import ua.kpi.ecodim.ui.components.Panel
import ua.kpi.ecodim.ui.components.ScreenPadding
import ua.kpi.ecodim.ui.components.Series
import ua.kpi.ecodim.ui.components.Stat
import ua.kpi.ecodim.ui.components.StatRow
import ua.kpi.ecodim.ui.theme.LocalChartColors

@Composable
fun SolarScreen(viewModel: SolarViewModel) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    Column(MaxContentWidth.verticalScroll(rememberScrollState()).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SolarDay.entries.forEachIndexed { i, d ->
                SegmentedButton(d == s.day, { viewModel.load(d) }, SegmentedButtonDefaults.itemShape(i, SolarDay.entries.size)) { Text(d.title) }
            }
        }
        val plan = s.plan
        val forecast = s.forecast
        if (plan == null || forecast == null) {
            EmptyState(s.error ?: "Рахуємо прогноз…", loading = s.loading, action = "Повторити".takeIf { !s.loading }, onAction = { viewModel.load() })
            return@Column
        }
        SourceNote(forecast) { viewModel.load() }
        SummaryPanel(s, plan)
        PlanCharts(s, plan)
    }
}

@Composable
private fun SourceNote(f: Forecast, onRetry: () -> Unit) = when (f.source) {
    ForecastSource.ONLINE -> Hint("Погода: Open-Meteo, оновлено ${f.fetchedAt?.toKyiv()?.dateTime()}")
    ForecastSource.CACHE -> Banner("Немає зв'язку, прогноз збережено ${f.fetchedAt?.toKyiv()?.dateTime()}", action = "Оновити", onAction = onRetry)
    ForecastSource.TYPICAL -> Banner("Прогноз погоди недоступний. Показано оцінку для типового дня.", action = "Оновити", onAction = onRetry)
}

@Composable
private fun SummaryPanel(s: SolarState, plan: SolarPlan) = Panel(title = "Станція ${s.kwp.fmt(0)} кВт") {
    StatRow {
        Stat("Генерація за добу", "${plan.generatedKwh.fmt(0)} кВт·год", Modifier.weight(1f))
        Stat("Частка власної енергії", "${(plan.selfSufficiency * 100).fmt(0)} %", Modifier.weight(1f))
    }
    StatRow {
        Stat("З мережі", "${plan.gridKwh.fmt(0)} кВт·год", Modifier.weight(1f))
        Stat("Економія", "${plan.savedUah.fmt(0)} грн", Modifier.weight(1f))
    }
    Hint(plan.bestStart?.toKyiv()?.let { "Прати й заряджати авто найкраще з ${it.time()} до ${it.plusHours(SolarPlanner.BEST_WINDOW_HOURS.toLong()).time()}" }
        ?: "Сонця майже не буде. Енергоємні прилади вигідніше вмикати після 23:00.")
}

@Composable
private fun PlanCharts(s: SolarState, plan: SolarPlan) {
    val colors = LocalChartColors.current
    val labels = plan.hours.map { it.start.toKyiv().time() }
    Panel(title = "Генерація і споживання, кВт") {
        LineChart(
            listOf(Series("Споживання", colors.load, plan.hours.map { it.loadKw }), Series("Сонце", colors.solar, plan.hours.map { it.solarKw })),
            labels, "кВт", "Прогноз генерації і споживання за годинами",
        )
    }
    Panel(title = "Заряд накопичувача, кВт·год") {
        LineChart(listOf(Series("Заряд", colors.battery, plan.hours.map { it.socKwh })), labels, "кВт·год", "Заряд накопичувача за годинами")
        Hint("Ємність ${s.battery.capacityKwh.fmt(0)} кВт·год. Уночі заряджається за нічним тарифом, з 17:00 до 23:00 живить будинок.")
    }
}
