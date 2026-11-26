package ua.kpi.energyhousing.pr15

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import ua.kpi.energyhousing.core.geo.ComplexObjects
import ua.kpi.energyhousing.core.geo.ObjectFilter
import ua.kpi.energyhousing.core.geo.ObjectQuery
import ua.kpi.energyhousing.core.geo.ObjectStatus
import ua.kpi.energyhousing.core.geo.ObjectType
import ua.kpi.energyhousing.core.geo.SortField
import ua.kpi.energyhousing.core.geo.SortRule
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.objects.ObjectCard

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, label: String = "Пошук за назвою") {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Clear, contentDescription = "Очистити пошук") } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun EmptyResult(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ===================== Базовий рівень =====================

/** ПР15, базовий рівень: пошук за назвою і сортування за назвою або типом (стан у Composable). */
@Composable
fun Pr15Basic() {
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(SortField.NAME) }
    val list = ObjectQuery.apply(ComplexObjects.all, ObjectFilter(query = query), listOf(SortRule(sort), SortRule(SortField.NAME)))
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Пошук об'єктів", "Фільтр застосовується під час введення")
        SearchField(query, { query = it })
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Сортувати:", style = MaterialTheme.typography.labelLarge)
            FilterChip(selected = sort == SortField.NAME, onClick = { sort = SortField.NAME }, label = { Text("За назвою") })
            FilterChip(selected = sort == SortField.TYPE, onClick = { sort = SortField.TYPE }, label = { Text("За типом") })
        }
        Text("Знайдено ${list.size} з ${ComplexObjects.all.size}", style = MaterialTheme.typography.bodySmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (list.isEmpty()) item { EmptyResult("Нічого не знайдено за запитом «$query»") }
            items(list, key = { it.id }) { o -> ObjectCard(o, Modifier.animateItem(), showDescription = false) }
        }
    }
}

// ===================== Середній рівень =====================

/** ПР15, середній рівень: ViewModel + combine для пошуку, фільтра типу, мінімальної потужності і сортування. */
@Composable
fun Pr15Medium() {
    val vm: Pr15MediumViewModel = viewModel(key = "pr15-medium")
    val query by vm.query.collectAsStateWithLifecycle()
    val type by vm.type.collectAsStateWithLifecycle()
    val minPower by vm.minPower.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val list by vm.result.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenHeader("Пошук і фільтри (ViewModel)", "query × тип × потужність × сортування → combine")
        SearchField(query, { vm.query.value = it }, "Пошук за назвою або типом")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = type == null, onClick = { vm.type.value = null }, label = { Text("Усі типи") })
            ObjectType.entries.forEach { t ->
                FilterChip(selected = type == t, onClick = { vm.type.value = if (type == t) null else t }, label = { Text(t.short) })
            }
        }
        Text("Мінімальна потужність: ${minPower.toInt()} кВт", style = MaterialTheme.typography.labelLarge)
        Slider(value = minPower, onValueChange = { vm.minPower.value = it }, valueRange = 0f..400f, steps = 15)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(SortField.NAME, SortField.POWER, SortField.UPDATED).forEach { f ->
                FilterChip(selected = sort.key == f, onClick = { vm.onSort(f) }, label = { Text(if (sort.key == f) sort.label else f.title) })
            }
            TextButton(onClick = vm::reset) { Text("Скинути") }
        }
        Text("Знайдено ${list.size} з ${vm.total}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (list.isEmpty()) item { EmptyResult("Немає об'єктів за цими умовами") }
            items(list, key = { it.id }) { o ->
                ObjectCard(o, Modifier.animateItem(), showDescription = false) {
                    Text("Оновлено: ${o.updatedAt}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ===================== Високий рівень =====================

/** ПР15, високий рівень: множинний вибір, багаторівневі фільтри і сортування, підсумок вибраного. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun Pr15Advanced() {
    val vm: Pr15AdvancedViewModel = viewModel(key = "pr15-advanced")
    val s by vm.state.collectAsStateWithLifecycle()
    val list by vm.result.collectAsStateWithLifecycle()
    val selected = ComplexObjects.all.filter { it.id in s.selectedIds }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { ScreenHeader("Розширений пошук", "Фільтри поєднуються через «і», сортування – двоступеневе") }
        item { SearchField(s.filter.query, vm::onQuery) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::toggleFilters) {
                    Icon(Icons.Default.FilterList, contentDescription = null)
                    Text(" Фільтри (${s.filter.activeCount})")
                }
                TextButton(onClick = vm::reset) { Text("Скинути все") }
            }
        }
        if (s.filtersOpen) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Типи", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ObjectType.entries.forEach { t -> FilterChip(selected = t in s.filter.types, onClick = { vm.toggleType(t) }, label = { Text(t.short) }) }
                    }
                    Text("Статуси", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ObjectStatus.entries.forEach { st -> FilterChip(selected = st in s.filter.statuses, onClick = { vm.toggleStatus(st) }, label = { Text(st.title) }) }
                    }
                    val maxSel = s.filter.maxPowerKw.coerceAtMost(vm.maxPower)
                    Text("Потужність: ${s.filter.minPowerKw.toInt()}–${maxSel.toInt()} кВт", style = MaterialTheme.typography.labelLarge)
                    RangeSlider(
                        value = s.filter.minPowerKw.toFloat()..maxSel.toFloat(),
                        onValueChange = { r -> vm.setPowerRange(r.start.toDouble(), r.endInclusive.toDouble()) },
                        valueRange = 0f..vm.maxPower.toFloat(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Лише вибрані", Modifier.weight(1f))
                        Switch(checked = s.filter.onlySelected, onCheckedChange = vm::setOnlySelected)
                    }
                    Text("Сортування: 1-й рівень", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SORTABLE.forEach { f -> FilterChip(selected = s.primary.key == f, onClick = { vm.setPrimary(f) }, label = { Text(if (s.primary.key == f) s.primary.label else f.title) }) }
                    }
                    Text("2-й рівень (при рівних значеннях)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = s.secondary == null, onClick = { vm.setSecondary(null) }, label = { Text("Немає") })
                        SORTABLE.filter { it != s.primary.key }.forEach { f ->
                            FilterChip(selected = s.secondary?.key == f, onClick = { vm.setSecondary(f) }, label = { Text(s.secondary?.takeIf { it.key == f }?.label ?: f.title) })
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Знайдено ${list.size} з ${ComplexObjects.all.size}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                Pill(s.sorts.joinToString(" → ") { it.label })
            }
        }
        if (selected.isNotEmpty()) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Вибрано: ${selected.size}", style = MaterialTheme.typography.titleSmall)
                        Text("Сумарно ${selected.sumOf { it.powerKw }.fmt(0)} кВт, зараз ${selected.sumOf { it.currentKw }.fmt()} кВт", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = vm::clearSelection) { Text("Зняти") }
                }
            }
        }
        if (list.isEmpty()) item { EmptyResult("Немає об'єктів за цими умовами") }
        else item {
            Row { TextButton(onClick = vm::selectAllVisible) { Text("Вибрати всі знайдені") } }
        }
        items(list, key = { it.id }) { o ->
            val checked = o.id in s.selectedIds
            ObjectCard(
                o, Modifier.animateItem(), selected = checked, showDescription = false,
                onClick = { vm.toggleSelected(o.id) },
                leading = { Checkbox(checked = checked, onCheckedChange = { vm.toggleSelected(o.id) }) },
            ) {
                Text("Завантаження ${o.loadPct} % · оновлено ${o.updatedAt.substring(5)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val SORTABLE = listOf(SortField.NAME, SortField.TYPE, SortField.POWER, SortField.STATUS, SortField.UPDATED)
