package ua.kpi.ecodim.ui.apartments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.ecodim.domain.Bill
import ua.kpi.ecodim.domain.fmt
import ua.kpi.ecodim.domain.short
import ua.kpi.ecodim.domain.title
import ua.kpi.ecodim.ui.components.EmptyState
import ua.kpi.ecodim.ui.components.Hint
import ua.kpi.ecodim.ui.components.MaxContentWidth
import ua.kpi.ecodim.ui.components.Panel
import ua.kpi.ecodim.ui.components.ScreenPadding
import ua.kpi.ecodim.ui.components.Series
import ua.kpi.ecodim.ui.components.StackedBarChart
import ua.kpi.ecodim.ui.components.Stat
import ua.kpi.ecodim.ui.components.StatRow
import ua.kpi.ecodim.ui.theme.LocalChartColors

@Composable
fun ApartmentScreen(viewModel: ApartmentViewModel) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val a = s.apartment
    if (a == null) {
        EmptyState("Завантажуємо квартиру…", loading = true)
        return
    }
    val colors = LocalChartColors.current
    Column(MaxContentWidth.verticalScroll(rememberScrollState()).padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint("${a.floor} поверх, ${a.areaM2.fmt()} м², мешканців: ${a.residents}")
        ReadingPanel(s, viewModel)
        s.bill?.let { BillPanel(it) }
        Panel(title = "Споживання за рік, кВт·год") {
            StackedBarChart(
                listOf(Series("День", colors.solar, s.history.map { it.dayKwh }), Series("Ніч", colors.load, s.history.map { it.nightKwh })),
                s.history.map { it.period.short() }, "кВт·год", "Споживання квартири за місяцями",
            )
            StatRow {
                Stat("У середньому за місяць", "${s.average.fmt(0)} кВт·год", Modifier.weight(1f))
                Stat("На 1 м²", "${(s.average / a.areaM2).fmt()} кВт·год", Modifier.weight(1f))
            }
        }
    }
    s.form.confirm?.let { c ->
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("Перевірте показ") },
            text = { Text("${c.reason} Подати такі покази?") },
            confirmButton = { TextButton(viewModel::confirm) { Text("Подати") } },
            dismissButton = { TextButton(viewModel::dismiss) { Text("Виправити") } },
        )
    }
}

@Composable
private fun ReadingPanel(s: ApartmentState, viewModel: ApartmentViewModel) {
    val f = s.form
    Panel(title = "Покази за ${s.period.title()}") {
        s.current?.let { Hint("Уже подано: день ${it.dayKwh.fmt(0)}, ніч ${it.nightKwh.fmt(0)}" + if (it.synced) "" else " (чекає на відправлення)") }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ReadingField("День", f.day, f.dayError, s.previous?.dayKwh, "day", Modifier.weight(1f)) { viewModel.edit(day = it) }
            ReadingField("Ніч", f.night, f.nightError, s.previous?.nightKwh, "night", Modifier.weight(1f)) { viewModel.edit(night = it) }
        }
        Button(viewModel::submit, Modifier.fillMaxWidth(), enabled = !f.sending) {
            Text(when { f.sending -> "Надсилаємо…"; s.current != null -> "Виправити покази"; else -> "Подати покази" })
        }
        f.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun ReadingField(label: String, value: String, error: String?, previous: Double?, tag: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, modifier.testTag(tag), label = { Text(label) }, singleLine = true, isError = error != null,
        supportingText = { Text(error ?: previous?.let { "було ${it.fmt(0)}" }.orEmpty()) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
    )
}

@Composable
private fun BillPanel(b: Bill) = Panel(title = "Рахунок за ${b.usage.period.title()}") {
    BillLine("День, ${b.usage.dayKwh.fmt(0)} кВт·год", b.dayCost)
    BillLine("Ніч, ${b.usage.nightKwh.fmt(0)} кВт·год", b.nightCost)
    HorizontalDivider()
    Row {
        Text("Разом", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text("${b.total.fmt(2)} грн", style = MaterialTheme.typography.titleMedium)
    }
    Hint("Двозонний лічильник заощадив ${b.saved.fmt(2)} грн порівняно з однозонним")
}

@Composable
private fun BillLine(text: String, cost: Double) = Row {
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    Text("${cost.fmt(2)} грн", style = MaterialTheme.typography.bodyMedium)
}
