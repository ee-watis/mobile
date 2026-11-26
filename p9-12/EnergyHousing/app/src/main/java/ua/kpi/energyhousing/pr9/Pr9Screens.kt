package ua.kpi.energyhousing.pr9

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.analytics.AuditReport
import ua.kpi.energyhousing.core.analytics.AuditSort
import ua.kpi.energyhousing.core.analytics.Device
import ua.kpi.energyhousing.core.analytics.DeviceCategory
import ua.kpi.energyhousing.core.analytics.DeviceUsage
import ua.kpi.energyhousing.data.devices.DataOrigin
import ua.kpi.energyhousing.data.devices.SourceMode
import ua.kpi.energyhousing.ui.common.AirplaneToggle
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.appContainer
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow

private fun sectionName(id: Int) = "секц. " + "ABC"[(id - 1).coerceIn(0, 2)]

/** Поля форми обладнання: назва, потужність, години, категорія і секція. */
@Composable
private fun DeviceFormFields(form: DeviceForm, onChange: (DeviceForm) -> Unit) {
    OutlinedTextField(form.name, { onChange(form.copy(name = it)) }, Modifier.fillMaxWidth(), label = { Text("Назва обладнання") }, singleLine = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(form.power, { onChange(form.copy(power = it)) }, Modifier.weight(1f), label = { Text("Потужність, кВт") }, singleLine = true)
        OutlinedTextField(form.hours, { onChange(form.copy(hours = it)) }, Modifier.weight(1f), label = { Text("Годин на добу") }, singleLine = true)
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DeviceCategory.entries.forEach { c ->
            FilterChip(selected = form.category == c, onClick = { onChange(form.copy(category = c)) }, label = { Text(c.title) })
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Секція:", style = MaterialTheme.typography.bodyMedium)
        (1..3).forEach { s ->
            FilterChip(selected = form.sectionId == s, onClick = { onChange(form.copy(sectionId = s)) }, label = { Text("ABC"[s - 1].toString()) })
        }
    }
}

/** Рядок списку обладнання з розрахунком добового споживання. */
@Composable
private fun DeviceRow(d: Device, trailing: (@Composable () -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(d.name, maxLines = 1) },
        supportingContent = {
            Text("${d.category.title} · ${sectionName(d.sectionId)} · ${d.powerKw.fmt()} кВт × ${d.hoursPerDay.fmt(0)} год = ${(d.powerKw * d.hoursPerDay).fmt()} кВт·год/добу")
        },
        leadingContent = {
            Icon(
                if (d.remoteId != null) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                contentDescription = if (d.remoteId != null) "Синхронізовано" else "Лише локально",
                tint = if (d.remoteId != null) EcoGreen else MaterialTheme.colorScheme.outline,
            )
        },
        trailingContent = trailing,
    )
    HorizontalDivider()
}

// ===================== Базовий рівень =====================

/**
 * ПР9, базовий рівень: одне локальне джерело (Room) → BasicDeviceRepository →
 * Pr9BasicViewModel → UI. Екран лише показує стан і передає дії у ViewModel.
 */
@Composable
fun Pr9Basic() {
    val vm: Pr9BasicViewModel = viewModel(key = "pr9-basic", factory = Pr9Factories.basic(appContainer()))
    val items by vm.items.collectAsStateWithLifecycle()
    val form by vm.form.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenHeader("Обладнання будинку", "Локальне джерело даних: Room → Repository → ViewModel")
        DeviceFormFields(form, vm::update)
        error?.let { StatusBanner(it, BannerKind.ERROR) }
        Button(onClick = vm::add, modifier = Modifier.fillMaxWidth()) { Text("Додати обладнання") }
        Text("У базі: ${items.size} од., разом ${items.sumOf { it.powerKw * it.hoursPerDay }.fmt()} кВт·год/добу", style = MaterialTheme.typography.titleSmall)
        LazyColumn(Modifier.weight(1f)) {
            items(items, key = { it.id }) { DeviceRow(it) }
        }
    }
}

// ===================== Середній рівень =====================

/**
 * ПР9, середній рівень: два джерела (Room і REST) за одним Repository.
 * Перемикач показує, звідки брати дані; Repository у режимі «Авто» обирає сам.
 */
@Composable
fun Pr9Medium() {
    val vm: Pr9MediumViewModel = viewModel(key = "pr9-medium", factory = Pr9Factories.medium(appContainer()))
    val mode by vm.mode.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val form by vm.form.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SourceMode.entries.forEachIndexed { i, m ->
                SegmentedButton(selected = mode == m, onClick = { vm.setMode(m) }, shape = SegmentedButtonDefaults.itemShape(i, SourceMode.entries.size), label = { Text(m.title) })
            }
        }
        AirplaneToggle()
        // Форма згортається, щоб на телефоні лишалося місце для списку; при редагуванні розгортається сама
        var expanded by rememberSaveable { mutableStateOf(false) }
        val showForm = expanded || form.editing != null
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth().clickable { expanded = !showForm }, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (form.editing == null) "Нове обладнання" else "Редагування: ${form.editing!!.name}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Icon(if (showForm) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (showForm) "Згорнути форму" else "Розгорнути форму")
                }
                if (showForm) {
                    DeviceFormFields(form, vm::updateForm)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = vm::save) { Text(if (form.editing == null) "Додати" else "Зберегти зміни") }
                        if (form.editing != null) OutlinedButton(onClick = vm::cancelEdit) { Text("Скасувати") }
                    }
                }
            }
        }
        message?.let { Text(it, color = if (it.startsWith("Додано") || it.startsWith("Оновлено") || it.startsWith("Видалено")) EcoGreen else ErrorRed, style = MaterialTheme.typography.bodyMedium) }
        OutlinedTextField(query, vm::setQuery, Modifier.fillMaxWidth(), label = { Text("Пошук за назвою або категорією") }, leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Знайдено: ${state.items.size}", style = MaterialTheme.typography.titleSmall)
            state.origin?.let { Pill("Джерело: ${it.title}", if (it == DataOrigin.REMOTE) SkyBlue else if (it == DataOrigin.FALLBACK) ErrorRed else EcoGreen) }
        }
        state.warning?.let { StatusBanner(it, BannerKind.WARN) }
        val listState = rememberLazyListState()
        LaunchedEffect(state.items.firstOrNull()?.id, query) { listState.scrollToItem(0) }
        LazyColumn(Modifier.weight(1f), state = listState) {
            items(state.items, key = { it.id }) { d ->
                DeviceRow(d) {
                    Row {
                        IconButton(onClick = { vm.edit(d) }) { Icon(Icons.Filled.Edit, "Редагувати") }
                        IconButton(onClick = { vm.delete(d) }) { Icon(Icons.Filled.Delete, "Видалити", tint = ErrorRed) }
                    }
                }
            }
        }
    }
}

// ===================== Просунутий рівень =====================

/**
 * ПР9, просунутий рівень: енергоаудит обладнання. Repository агрегує сервер, Room і кеш,
 * рахує вартість та економію; UI адаптивний: на планшеті список і зведення поруч.
 */
@Composable
fun Pr9Advanced() {
    val vm: Pr9AdvancedViewModel = viewModel(key = "pr9-advanced", factory = Pr9Factories.advanced(appContainer()))
    val filter by vm.filter.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
        val wide = maxWidth >= 600.dp
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Енергоаудит обладнання", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    state.result?.let { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Pill(r.origin.title, if (r.origin == DataOrigin.FALLBACK) ErrorRed else if (r.origin == DataOrigin.CACHE) SolarYellow else SkyBlue)
                            Pill("тариф ${r.tariff.fmt(2)} грн", EcoGreen)
                        }
                    }
                }
                IconButton(onClick = { vm.load(force = true) }) { Icon(Icons.Filled.Refresh, "Оновити з сервера") }
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.result?.warning?.let { StatusBanner("Показано локальні дані. $it", BannerKind.WARN) }
            state.error?.let { StatusBanner(it, BannerKind.ERROR) }
            // Фільтр за категорією і сортування
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = filter == null, onClick = { vm.setFilter(null) }, label = { Text("Усі") })
                DeviceCategory.entries.forEach { c -> FilterChip(selected = filter == c, onClick = { vm.setFilter(c) }, label = { Text(c.title) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AuditSort.entries.forEach { s -> FilterChip(selected = sort == s, onClick = { vm.setSort(s) }, label = { Text(s.title) }) }
            }
            val report = state.result?.report
            if (report != null) {
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        UsageList(report.usages, Modifier.weight(1.3f), filter to sort)
                        AuditSummary(report, Modifier.weight(1f))
                    }
                } else {
                    AuditSummary(report, Modifier.fillMaxWidth(), compact = true)
                    UsageList(report.usages, Modifier.fillMaxWidth(), filter to sort)
                }
            }
        }
    }
}

/** Зведення: загальне споживання, вартість, економія і частки категорій. */
@Composable
private fun AuditSummary(r: AuditReport, modifier: Modifier, compact: Boolean = false) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("За місяць: ${r.totalMonthlyKwh.fmt(0)} кВт·год · ${r.totalMonthlyCost.fmt(0)} грн", fontWeight = FontWeight.Bold)
            Text("Потенціал економії: ${r.totalSavingUah.fmt(0)} грн/міс", color = EcoGreen, fontWeight = FontWeight.Bold)
            val list = if (compact) r.categories.take(3) else r.categories
            list.forEach { c ->
                Text("${c.category.title} (${c.count}): ${(c.share * 100).fmt(0)} % · −${c.savingUah.fmt(0)} грн — ${c.category.measure}", style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(progress = { c.share.toFloat() }, modifier = Modifier.fillMaxWidth(), color = EcoGreen)
            }
            if (compact && r.categories.size > 3) Text("…та ще ${r.categories.size - 3} категорії", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun UsageList(items: List<DeviceUsage>, modifier: Modifier, key: Any) {
    val listState = rememberLazyListState()
    LaunchedEffect(key) { listState.scrollToItem(0) }
    LazyColumn(modifier, state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(items, key = { it.device.id }) { u ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text(u.device.name, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("${u.device.category.title} · ${sectionName(u.device.sectionId)} · ${u.dailyKwh.fmt()} кВт·год/добу", style = MaterialTheme.typography.bodySmall)
                    Row {
                        Text("${u.monthlyKwh.fmt(0)} кВт·год = ${u.monthlyCost.fmt(0)} грн/міс", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("−${u.savingUah.fmt(0)} грн", color = EcoGreen, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
