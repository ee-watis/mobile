package ua.kpi.energyhousing.pr22

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.BuildConfig
import ua.kpi.energyhousing.core.files.ConsumptionRecord
import ua.kpi.energyhousing.core.files.FileTime
import ua.kpi.energyhousing.core.files.RecordRules
import ua.kpi.energyhousing.core.files.RecordSort
import ua.kpi.energyhousing.core.files.RecordStatus
import ua.kpi.energyhousing.data.files.FileFormat
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.ChipFlow
import ua.kpi.energyhousing.ui.common.Field
import ua.kpi.energyhousing.ui.common.Hint
import ua.kpi.energyhousing.ui.common.Panel
import ua.kpi.energyhousing.ui.common.ScreenColumn
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.common.vmFactory
import ua.kpi.energyhousing.ui.viz.BarsChart

fun RecordStatus.color(): Color = when (this) {
    RecordStatus.NORMAL -> Color(0xFF43A047)
    RecordStatus.WARNING -> Color(0xFFEF6C00)
    RecordStatus.FAULT -> Color(0xFFE53935)
}

@Composable
private fun NoteBanner(n: Note?) { n?.let { StatusBanner(it.text, if (it.ok) BannerKind.OK else BannerKind.ERROR) } }

@Composable
private fun ParseErrors(s: FileState) {
    if (s.errors.isEmpty()) return
    val text = s.errors.take(3).joinToString("\n") { (if (it.line > 0) "рядок ${it.line}: " else "") + it.reason }
    StatusBanner("Не прочитано записів: ${s.errors.size}\n$text", BannerKind.WARN)
}

@Composable
private fun ColumnScope.MainFields(f: RecordForm, vm: RecordFileViewModel) {
    ChipFlow(RecordRules.sections, { it == f.section }, { it }) { v -> vm.edit { it.copy(section = v) } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field("Спожито, кВт·год", f.kwh, { v -> vm.edit { it.copy(kwh = v) } }, Modifier.weight(1f), number = true)
        Field("Потужність, кВт", f.powerKw, { v -> vm.edit { it.copy(powerKw = v) } }, Modifier.weight(1f), number = true)
    }
}

/** Кнопки роботи з файлом. «Зіпсувати файл» є лише у dev-збірці. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FileActions(s: FileState, vm: RecordFileViewModel, name: String) {
    var showRaw by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton({ showRaw = !showRaw }, enabled = s.exists) { Text(if (showRaw) "Сховати файл" else "Вміст файлу") }
        TextButton(vm::addSample, enabled = s.errors.isEmpty()) { Text("Демодані") }
        TextButton(vm::deleteFile, enabled = s.exists) { Text("Видалити файл") }
        if (BuildConfig.DEMO_TOOLS) TextButton(vm::corrupt) { Text("Зіпсувати файл") }
    }
    if (showRaw && s.exists) Panel(name) {
        Text(s.raw.take(900) + if (s.raw.length > 900) "\n…" else "", Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
    }
}

// ===================== Базовий рівень =====================

/** ПР22, базовий рівень: форма → CSV → список. */
@Composable
fun Pr22Basic() {
    val vm: RecordFileViewModel = viewModel(key = "pr22-basic", factory = vmFactory { RecordFileViewModel(it.basicFiles, FileFormat.CSV) { it.clock() } })
    val s by vm.state.collectAsStateWithLifecycle()
    val f by vm.form.collectAsStateWithLifecycle()
    ScreenColumn {
        ScreenHeader("Показники у CSV", "Файл consumption.csv у внутрішньому сховищі")
        Panel("Новий запис") {
            MainFields(f, vm)
            Button(vm::save, Modifier.fillMaxWidth()) { Text("Зберегти у CSV") }
        }
        NoteBanner(s.note)
        ParseErrors(s)
        FileActions(s, vm, "consumption.csv")
        Panel("Записи у файлі: ${s.records.size}") {
            if (!s.exists) Hint("Файлу ще немає. Він з'явиться після першого збереження.")
            s.sorted.take(30).forEach { r ->
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(r.section, fontWeight = FontWeight.Medium); Hint(FileTime.format(r.time)) }
                    Text("${r.kwh.fmt()} кВт·год\n${r.powerKw.fmt()} кВт", style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
}

// ===================== Середній рівень =====================

@Composable
private fun Cell(text: String, weight: Float, row: androidx.compose.foundation.layout.RowScope, bold: Boolean = false, color: Color = Color.Unspecified) = with(row) {
    Text(text, Modifier.weight(weight), style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.Bold else null, color = color, maxLines = 2)
}

@Composable
private fun RecordTable(records: List<ConsumptionRecord>, limit: Int, onDelete: ((ConsumptionRecord) -> Unit)?) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(6.dp)) {
        Cell("Час", 1.25f, this, true); Cell("Секція", 1.1f, this, true); Cell("кВт·год", .9f, this, true); Cell("кВт", .7f, this, true); Cell("Стан", .8f, this, true)
        if (onDelete != null) Cell("", .4f, this)
    }
    records.take(limit).forEach { r ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Cell(FileTime.format(r.time).drop(5), 1.25f, this)
            Cell(r.section, 1.1f, this)
            Cell(r.kwh.fmt(), .9f, this); Cell(r.powerKw.fmt(), .7f, this)
            Cell(r.status.title, .8f, this, true, r.status.color())
            if (onDelete != null) IconButton({ onDelete(r) }, Modifier.weight(.4f).size(28.dp)) { Icon(Icons.Filled.Delete, "Видалити запис", Modifier.size(18.dp)) }
        }
        HorizontalDivider()
    }
    if (records.size > limit) Hint("Показано $limit з ${records.size}")
}

/** ПР22, середній рівень: історія показників у JSON з додатковими параметрами. */
@Composable
fun Pr22Medium() {
    val vm: RecordFileViewModel = viewModel(key = "pr22-medium", factory = vmFactory { RecordFileViewModel(it.recordFiles, FileFormat.JSON) { it.clock() } })
    val s by vm.state.collectAsStateWithLifecycle()
    val f by vm.form.collectAsStateWithLifecycle()
    ScreenColumn {
        ScreenHeader("Історія у JSON", "Комплекс → секції → показання → параметри")
        Panel("Новий запис") {
            MainFields(f, vm)
            Field("Час", f.time, { v -> vm.edit { it.copy(time = v) } }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Напруга, В", f.voltage, { v -> vm.edit { it.copy(voltage = v) } }, Modifier.weight(1f), number = true)
                Field("Температура, °C", f.temperature, { v -> vm.edit { it.copy(temperature = v) } }, Modifier.weight(1f), number = true)
            }
            ChipFlow(RecordStatus.entries, { it == f.status }, { it.title }) { v -> vm.edit { it.copy(status = v) } }
            Button(vm::save, Modifier.fillMaxWidth()) { Text("Зберегти у JSON") }
        }
        NoteBanner(s.note)
        ParseErrors(s)
        FileActions(s, vm, "consumption.json")
        Panel("Таблиця: ${s.records.size} записів") {
            ChipFlow(RecordSort.entries, { it == s.sort }, { it.title }, vm::sort)
            if (s.records.isEmpty()) Hint("Записів немає") else RecordTable(s.sorted, 25, vm::remove)
        }
    }
}

// ===================== Просунутий рівень =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeDialog(onDismiss: () -> Unit, onPick: (Long, Long) -> Unit) {
    val st = rememberDateRangePickerState()
    val a = st.selectedStartDateMillis
    val b = st.selectedEndDateMillis
    DatePickerDialog(onDismiss, confirmButton = { TextButton({ onPick(a!!, b!!) }, enabled = a != null && b != null) { Text("Застосувати") } },
        dismissButton = { TextButton(onDismiss) { Text("Скасувати") } }) {
        DateRangePicker(st, Modifier.height(460.dp), title = { Text("Період", Modifier.padding(16.dp)) })
    }
}

@Composable
private fun FiltersPanel(s: AnalyticsState, vm: Pr22AdvancedViewModel, onCustom: () -> Unit) {
    val f = s.filters
    Panel("Фільтри") {
        ChipFlow(FileFormat.entries, { it == f.format }, { "Файл ${it.title}" }, vm::setFormat)
        ChipFlow(Period.entries, { it == f.period }, { p ->
            if (p == Period.CUSTOM && f.period == p && f.from != null) "${FileTime.day(f.from)}–${FileTime.day(f.to!!)}" else p.title
        }) { if (it == Period.CUSTOM) onCustom() else vm.setPeriod(it) }
        ChipFlow(RecordRules.sections, { it in f.sections }, { it }, vm::toggleSection)
    }
}

@Composable
private fun ChartPanel(s: AnalyticsState) {
    Panel("Споживання за добу, кВт·год") {
        if (s.days.isEmpty()) Hint("За цими умовами записів немає. Змініть період або секції.")
        else {
            BarsChart(s.days.map { FileTime.day(it.day) to it.kwh }, Modifier.fillMaxWidth().height(180.dp))
            val sum = s.records.sumOf { it.kwh }
            Text("Разом ${sum.fmt()} · за добу ${(sum / s.days.size).fmt()} · днів ${s.days.size}", style = MaterialTheme.typography.bodyMedium)
            s.bySection.forEach { (n, v) -> Row { Text(n, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall); Text("${v.fmt()} (${(v / sum * 100).fmt(0)} %)", style = MaterialTheme.typography.bodySmall) } }
        }
    }
}

/** ПР22, просунутий рівень: аналітика за даними з CSV або JSON, імпорт і експорт. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Pr22Advanced() {
    val vm: Pr22AdvancedViewModel = viewModel(key = "pr22-advanced", factory = vmFactory { Pr22AdvancedViewModel(it.recordFiles) { it.clock() } })
    val s by vm.state.collectAsStateWithLifecycle()
    val note by vm.note.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    val resolver = LocalContext.current.contentResolver
    // Storage Access Framework: користувач сам обирає файл, тому дозвіл на пам'ять не потрібен
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.import { resolver.openInputStream(uri)!!.bufferedReader().use { it.readText() } }
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(s.filters.format.mime)) { uri ->
        if (uri != null) vm.export { text -> resolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(text) } }
    }
    if (picking) RangeDialog({ picking = false }) { a, b -> vm.setRange(a, b); picking = false }

    val actions: @Composable () -> Unit = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ open.launch(arrayOf("text/*", "application/json", "application/octet-stream")) }) { Text("Імпорт") }
            OutlinedButton({ create.launch("ecodim-export.${s.filters.format.title.lowercase()}") }, enabled = s.records.isNotEmpty()) { Text("Експорт") }
            if (!s.loading && s.total == 0) Button(vm::addDemo) { Text("Демодані (30 днів)") }
        }
        NoteBanner(note)
        if (s.errors > 0) StatusBanner("Пропущено пошкоджених записів: ${s.errors}", BannerKind.WARN)
    }
    val table: @Composable () -> Unit = {
        Panel("Записи: ${s.records.size} з ${s.total}") {
            ChipFlow(RecordSort.entries, { it == s.filters.sort }, { it.title }, vm::setSort)
            if (s.records.isNotEmpty()) RecordTable(s.records, 15, null)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 700.dp) Row {
            ScreenColumn(Modifier.weight(1f)) { ScreenHeader("Аналітика з файлів"); actions(); ChartPanel(s) }
            ScreenColumn(Modifier.weight(1f)) { FiltersPanel(s, vm) { picking = true }; table() }
        } else ScreenColumn {
            ScreenHeader("Аналітика з файлів", "Період, секції та сортування для даних CSV або JSON")
            actions(); FiltersPanel(s, vm) { picking = true }; ChartPanel(s); table()
        }
    }
}
