package ua.kpi.energyhousing.pr24

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.files.RecordRules
import ua.kpi.energyhousing.core.monitor.formatBytes
import ua.kpi.energyhousing.core.pdf.ReportSection
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.ChipFlow
import ua.kpi.energyhousing.ui.common.Field
import ua.kpi.energyhousing.ui.common.Hint
import ua.kpi.energyhousing.ui.common.Panel
import ua.kpi.energyhousing.ui.common.ScreenColumn
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.shareFile
import ua.kpi.energyhousing.ui.common.vmFactory
import ua.kpi.energyhousing.ui.viz.PdfPages

@Composable
private fun reportVm(prefix: String): ReportViewModel =
    viewModel(key = "pr24-$prefix", factory = vmFactory { ReportViewModel(it.reports, it.recordFiles, prefix) { it.clock() } })

@Composable
private fun CreateButton(s: ReportState, vm: ReportViewModel, onClick: () -> Unit) {
    if (s.busy) {
        val (d, t) = s.progress!!
        LinearProgressIndicator({ d.toFloat() / t }, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Сторінка $d з $t", Modifier.weight(1f)); OutlinedButton(vm::cancel) { Text("Скасувати") }
        }
    } else Button(onClick, Modifier.fillMaxWidth()) { Text("Створити PDF") }
    s.message?.let { (t, ok) -> StatusBanner(t, if (ok) BannerKind.OK else BannerKind.ERROR) }
}

@Composable
private fun Preview(s: ReportState) { s.opened?.let { Panel(it.name) { PdfPages(it.file) } } }

@Composable
private fun Files(s: ReportState, vm: ReportViewModel) {
    val ctx = LocalContext.current
    Panel("Збережені звіти: ${s.files.size}") {
        if (s.files.isEmpty()) Hint("Звіти зберігаються у внутрішньому сховищі застосунку.")
        s.files.take(8).forEach { r ->
            HorizontalDivider()
            Row(Modifier.clickable { vm.open(r) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(r.name, style = MaterialTheme.typography.bodyMedium); Hint("${r.pages} стор. · ${formatBytes(r.file.length())}") }
                IconButton({ if (!ctx.shareFile(vm.uri(r), "application/pdf")) vm.report("Немає застосунку, щоб надіслати файл") }) { Icon(Icons.Filled.Share, "Надіслати звіт") }
                IconButton({ vm.delete(r) }) { Icon(Icons.Filled.Delete, "Видалити звіт") }
            }
        }
    }
}

@Composable
private fun DataSource(s: ReportState, vm: ReportViewModel) {
    ChipFlow(listOf(7, 14, 30, 60), { it == s.days }, { "$it днів" }, vm::days)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text("Дані з файлу ПР22"); Hint(if (s.fromFile) "consumption.json" else "зараз – демонстраційні дані") }
        Switch(s.fromFile, vm::fromFile)
    }
}

/** ПР24, базовий рівень: текст і таблиця на одній сторінці. */
@Composable
fun Pr24Basic() {
    val vm = reportVm("basic")
    val s by vm.state.collectAsStateWithLifecycle()
    ScreenColumn {
        ScreenHeader("Звіт по секції", "Текст і таблиця, демонстраційні дані за 7 днів")
        Panel("Об'єкт") {
            ChipFlow(RecordRules.sections, { it == s.section }, { it }, vm::section)
            CreateButton(s, vm, vm::basic)
        }
        Preview(s); Files(s, vm)
    }
}

/** ПР24, середній рівень: стилі, графіки, таблиця з динамічних даних. */
@Composable
fun Pr24Medium() {
    val vm = reportVm("styled")
    val s by vm.state.collectAsStateWithLifecycle()
    ScreenColumn {
        ScreenHeader("Звіт із графіками", "Лінія, стовпчики, кругова діаграма і таблиця")
        Panel("Дані") { DataSource(s, vm); CreateButton(s, vm, vm::styled) }
        Preview(s); Files(s, vm)
    }
}

/** ПР24, просунутий рівень: багатосторінковий звіт із даними користувача. */
@Composable
fun Pr24Advanced() {
    val vm = reportVm("full")
    val s by vm.state.collectAsStateWithLifecycle()
    val q = s.request
    val form: @Composable () -> Unit = {
        Panel("Параметри звіту") {
            Field("Назва звіту", q.title, { v -> vm.edit { it.copy(title = v) } }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Хто склав", q.author, { v -> vm.edit { it.copy(author = v) } }, Modifier.weight(1.6f))
                Field("Тариф, грн", s.tariffText, vm::tariff, Modifier.weight(1f), number = true)
            }
            Field("Коментар", q.comment, { v -> vm.edit { it.copy(comment = v) } }, Modifier.fillMaxWidth())
            DataSource(s, vm)
            Text("Розділи", style = MaterialTheme.typography.labelLarge)
            ChipFlow(ReportSection.entries, { it in q.sections }, { it.title }, vm::toggle)
            CreateButton(s, vm, vm::full)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 700.dp) Row {
            ScreenColumn(Modifier.weight(1f)) { ScreenHeader("Конструктор звіту"); form(); Files(s, vm) }
            ScreenColumn(Modifier.weight(1f)) { if (s.opened == null) Hint("Тут з'явиться створений звіт") else Preview(s) }
        } else ScreenColumn {
            ScreenHeader("Конструктор звіту", "Кілька сторінок, розділи на вибір, номери сторінок")
            form(); Preview(s); Files(s, vm)
        }
    }
}
