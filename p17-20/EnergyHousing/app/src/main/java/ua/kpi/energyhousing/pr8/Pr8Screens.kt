package ua.kpi.energyhousing.pr8

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.EcoDimApplication
import ua.kpi.energyhousing.data.repository.ApartmentStats
import ua.kpi.energyhousing.data.repository.SectionSummary
import ua.kpi.energyhousing.data.repository.StatsSort
import ua.kpi.energyhousing.data.repository.TariffInfo
import ua.kpi.energyhousing.data.repository.TariffSource
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SolarYellow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Доступ до контейнера залежностей з composable. */
@Composable
private fun container() = (LocalContext.current.applicationContext as EcoDimApplication).container

// ===================== Базовий рівень =====================

/**
 * ПР8, базовий рівень: Entity EnergyParameter → DAO (insert, observeAll) →
 * EnergyParameterRepository → Pr8BasicViewModel → цей екран.
 * Після вставки Room сам надсилає новий список через Flow.
 */
@Composable
fun Pr8Basic() {
    val c = container()
    val vm: Pr8BasicViewModel = viewModel(key = "pr8-basic", factory = Pr8Factories.basic(c))
    val items by vm.items.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("dd.MM HH:mm:ss", Locale.forLanguageTag("uk")) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Загальний лічильник будинку", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), label = { Text("Показання, кВт·год") }, singleLine = true,
                isError = error != null, supportingText = error?.let { { Text(it) } })
            Button(onClick = { if (vm.add(input)) input = "" }) { Text("Зберегти") }
        }
        Text("Збережено в Room: ${items.size}", style = MaterialTheme.typography.titleMedium)
        LazyColumn {
            items(items, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text("${p.value.fmt()} ${p.unit}") },
                    supportingContent = { Text("${p.name} · ${fmt.format(Date(p.createdAt))}") },
                    leadingContent = { Text("#${p.id}", fontWeight = FontWeight.Bold) },
                )
                HorizontalDivider()
            }
        }
    }
}

// ===================== Середній рівень =====================

/**
 * ПР8, середній рівень: декілька таблиць (секції → квартири → показання),
 * пошук, додавання, оновлення, видалення і тариф з двох джерел.
 */
@Composable
fun Pr8Medium() {
    val c = container()
    val vm: Pr8MediumViewModel = viewModel(key = "pr8-medium", factory = Pr8Factories.medium(c))
    val items by vm.items.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val form by vm.form.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val tariff by vm.tariff.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TariffBar(tariff, onRefresh = { vm.refreshTariff(false) }, onOffline = { vm.refreshTariff(true) })
        // Форма додавання / редагування
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp)) {
                Text(if (form.editing == null) "Нове показання" else "Редагування запису #${form.editing!!.id}", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(form.apartment, { vm.updateForm(form.copy(apartment = it)) }, Modifier.weight(0.8f), label = { Text("Кв.") }, singleLine = true)
                    OutlinedTextField(form.month, { vm.updateForm(form.copy(month = it)) }, Modifier.weight(1.2f), label = { Text("Місяць") }, singleLine = true)
                    OutlinedTextField(form.kwh, { vm.updateForm(form.copy(kwh = it)) }, Modifier.weight(1f), label = { Text("кВт·год") }, singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Button(onClick = { vm.save() }) { Text(if (form.editing == null) "Додати" else "Оновити") }
                    if (form.editing != null) OutlinedButton(onClick = vm::cancelEdit) { Text("Скасувати") }
                }
                message?.let { Text(it, color = if (it.startsWith("Показання д") || it.startsWith("Показання о") || it.startsWith("Видалено")) EcoGreen else ErrorRed) }
            }
        }
        OutlinedTextField(query, vm::setQuery, Modifier.fillMaxWidth(), label = { Text("Пошук: № квартири або місяць") },
            leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true)
        Text("Знайдено записів: ${items.size}", style = MaterialTheme.typography.bodyMedium)
        // Новий запис з'являється першим: прокручуємо список угору, коли змінюється перший елемент
        val listState = rememberLazyListState()
        LaunchedEffect(items.firstOrNull()?.id) { listState.scrollToItem(0) }
        LazyColumn(Modifier.weight(1f), state = listState) {
            items(items, key = { it.id }) { r ->
                ListItem(
                    headlineContent = { Text("Кв. ${r.apartment} · ${r.month}") },
                    supportingContent = { Text("${r.kwh.fmt()} кВт·год · ${(r.kwh * (tariff?.value ?: 0.0)).fmt(2)} грн") },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { vm.edit(r) }) { Icon(Icons.Filled.Edit, "Редагувати") }
                            IconButton(onClick = { vm.delete(r) }) { Icon(Icons.Filled.Delete, "Видалити", tint = ErrorRed) }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }
}

/** Рядок тарифу з позначкою джерела даних (мережа / кеш). */
@Composable
private fun TariffBar(t: TariffInfo?, onRefresh: () -> Unit, onOffline: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            t?.let { "Тариф: ${it.value} грн/кВт·год (джерело: ${it.source.label})" } ?: "Завантаження тарифу…",
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = if (t?.source == TariffSource.CACHE_OFFLINE) SolarYellow else MaterialTheme.colorScheme.onSurface,
        )
        IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, "Оновити з мережі") }
        IconButton(onClick = onOffline) { Icon(Icons.Filled.CloudOff, "Імітувати офлайн") }
    }
}

// ===================== Просунутий рівень =====================

/**
 * ПР8, просунутий рівень (+ домашнє завдання): аналітика за багатотабличним
 * агрегатним запитом. Фільтр за секцією і сортування виконує SQL, енергоклас
 * і вартість рахує репозиторій. На широкому екрані – список і зведення поруч.
 */
@Composable
fun Pr8Advanced() {
    val c = container()
    val vm: Pr8AdvancedViewModel = viewModel(key = "pr8-adv", factory = Pr8Factories.advanced(c))
    val s by vm.state.collectAsStateWithLifecycle()

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val wide = maxWidth >= 600.dp
        Column {
            FilterBar(s.sections, s.sectionFilter, s.sort, vm::setFilter, vm::setSort)
            if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            s.error?.let { Text(it, color = ErrorRed) }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ApartmentList(s.apartments, Modifier.weight(1.4f), s.sectionFilter to s.sort)
                    Column(Modifier.weight(1f)) { SummaryPanel(s.summary, s.tariff) }
                }
            } else {
                SummaryPanel(s.summary, s.tariff)
                ApartmentList(s.apartments, Modifier.weight(1f), s.sectionFilter to s.sort)
            }
        }
    }
}

/** Фільтр за секцією (чіпи з таблиці sections) та вибір сортування. */
@Composable
private fun FilterBar(sections: List<SectionSummary>, selected: Int?, sort: StatsSort, onFilter: (Int?) -> Unit, onSort: (StatsSort) -> Unit) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected == null, { onFilter(null) }, { Text("Усі") })
            sections.forEach { sec -> FilterChip(selected == sec.id, { onFilter(sec.id) }, { Text(sec.name.removePrefix("Секція ")) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatsSort.entries.forEach { st -> FilterChip(sort == st, { onSort(st) }, { Text(st.title, style = MaterialTheme.typography.bodyMedium) }) }
        }
    }
}

/** Зведення по секціях – повторно використовується в обох макетах. */
@Composable
private fun SummaryPanel(summary: List<SectionSummary>, tariff: TariffInfo?) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(10.dp)) {
            Text("Зведення за травень–жовтень", style = MaterialTheme.typography.titleMedium)
            summary.forEach { sum ->
                Text("${sum.name}: ${sum.apartments} кв., ${sum.totalKwh.fmt(0)} кВт·год (≈${sum.avgPerApartment.fmt(0)} на кв.)", style = MaterialTheme.typography.bodyMedium)
            }
            tariff?.let { Text("Тариф ${it.value} грн (${it.source.label}); разом ${(summary.sumOf { s -> s.totalKwh } * it.value).fmt(0)} грн", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** Список квартир з обчислюваними полями. */
@Composable
private fun ApartmentList(items: List<ApartmentStats>, modifier: Modifier, filterKey: Any) {
    // Після зміни фільтра або сортування показуємо список з початку
    val listState = rememberLazyListState()
    LaunchedEffect(filterKey, items.firstOrNull()?.number) { listState.scrollToItem(0) }
    LazyColumn(modifier, state = listState) {
        items(items, key = { it.number }) { a ->
            ListItem(
                leadingContent = { ClassBadge(a.energyClass) },
                headlineContent = { Text("Кв. ${a.number} · ${a.sectionName}") },
                supportingContent = {
                    Text("${a.area} м², ${a.residents} меш. · ${a.totalKwh.fmt(0)} кВт·год · ${a.kwhPerM2.fmt()} кВт·год/м² · ${a.cost.fmt(0)} грн")
                },
            )
            HorizontalDivider()
        }
    }
}

/** Маленький кольоровий значок енергокласу. */
@Composable
private fun ClassBadge(c: Char) {
    val color = when (c) { 'A' -> EcoGreen; 'B' -> Color(0xFF7CB342); 'C' -> SolarYellow; else -> ErrorRed }
    Box(Modifier.size(36.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Text("$c", color = Color.White, fontWeight = FontWeight.Bold)
    }
}
