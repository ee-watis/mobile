package ua.kpi.energyhousing.pr10

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.analytics.ApartmentSummary
import ua.kpi.energyhousing.core.analytics.DayForecast
import ua.kpi.energyhousing.core.analytics.SectionStats
import ua.kpi.energyhousing.core.net.ApiClient
import ua.kpi.energyhousing.core.net.mock.Fault
import ua.kpi.energyhousing.data.housing.DashboardData
import ua.kpi.energyhousing.ui.common.AirplaneToggle
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.EnergyClassBadge
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.appContainer
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ===================== Базовий рівень =====================

/**
 * ПР10, базовий рівень: один REST-запит і відображення JSON-відповіді у простому UI.
 * Кнопки нижче «замовляють» у сервера збій, щоб перевірити обробку помилок.
 */
@Composable
fun Pr10Basic() {
    val c = appContainer()
    val vm: Pr10BasicViewModel = viewModel(key = "pr10-basic", factory = Pr10Factories.basic(c))
    val state by vm.state.observeAsState(ComplexState.Idle)

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Інформація про комплекс", "GET ${ApiClient.BASE_URL}api/complex")
        Button(onClick = vm::load, modifier = Modifier.fillMaxWidth()) { Text("Отримати дані з API") }
        Text("Перевірка помилок:", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip(onClick = { vm.simulate(Fault.Http(500)) }, label = { Text("HTTP 500") })
            AssistChip(onClick = { vm.simulate(Fault.Http(404, "Ресурс /api/complex не знайдено")) }, label = { Text("HTTP 404") })
            AssistChip(onClick = { vm.simulate(Fault.MalformedJson) }, label = { Text("Битий JSON") })
        }
        AirplaneToggle()
        HorizontalDivider()
        when (val s = state) {
            ComplexState.Idle -> Text("Натисніть кнопку, щоб надіслати запит.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            ComplexState.Loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.width(24.dp)); Text("Завантаження…")
            }
            is ComplexState.Error -> StatusBanner(s.message, BannerKind.ERROR)
            is ComplexState.Success -> {
                StatusBanner("Відповідь ${s.httpCode} OK, дані пройшли перевірку", BannerKind.OK)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            EnergyClassBadge(s.info.energyClass.first(), 40)
                            Column {
                                Text(s.info.name, style = MaterialTheme.typography.titleLarge)
                                Text(s.info.address, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Text("Секцій: ${s.info.sections} · квартир: ${s.info.apartments}")
                        Text("Сонячні панелі: ${s.info.solarKwp.fmt(0)} кВт·пік")
                        Text("Енергоклас будинку: ${s.info.energyClass}")
                        Text("Оновлено: ${s.info.updatedAt}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

// ===================== Середній рівень =====================

/**
 * ПР10, середній рівень: секції, квартири (вкладені meter і monthly) і тариф з трьох ендпоінтів.
 * Фільтр і сортування – локальні, кеш у Repository – 60 с.
 */
@Composable
fun Pr10Medium() {
    val vm: Pr10MediumViewModel = viewModel(key = "pr10-medium", factory = Pr10Factories.medium(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val visible by vm.visible.collectAsStateWithLifecycle()
    val section by vm.section.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Квартири з API", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                Text("Запитів до сервера: ${state.requests}" + (state.snapshot?.let { if (it.fromCache) " · дані з кешу" else " · свіжі дані" } ?: ""),
                    style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { vm.load(false) }) { Icon(Icons.Filled.Refresh, "Оновити") }
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { StatusBanner(it, BannerKind.ERROR) }
        state.snapshot?.let { s ->
            Text("Тариф: день ${s.tariff.dayRate} / ніч ${s.tariff.nightRate} грн (з ${s.tariff.validFrom})", style = MaterialTheme.typography.bodyMedium)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = section == null, onClick = { vm.setSection(null) }, label = { Text("Усі") })
            state.snapshot?.sections?.forEach { s -> FilterChip(selected = section == s.id, onClick = { vm.setSection(s.id) }, label = { Text(s.name) }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ApartmentSort.entries.forEach { s -> FilterChip(selected = sort == s, onClick = { vm.setSort(s) }, label = { Text(s.title) }) }
        }
        val listState = rememberLazyListState()
        LaunchedEffect(section, sort) { listState.scrollToItem(0) }
        LazyColumn(Modifier.weight(1f), state = listState) {
            items(visible, key = { it.number }) { a -> ApartmentRow(a) }
        }
    }
}

@Composable
private fun ApartmentRow(a: ApartmentSummary) {
    ListItem(
        leadingContent = { EnergyClassBadge(a.energyClass) },
        headlineContent = { Text("Кв. ${a.number} · ${a.areaM2.fmt()} м², ${a.residents} меш.") },
        supportingContent = {
            Column {
                Text("Лічильник ${a.meterSerial} (${a.meterType}): ${a.lastReading.fmt(0)}", style = MaterialTheme.typography.bodySmall)
                Text("6 міс: ${a.totalKwh.fmt(0)} кВт·год · ${a.kwhPerM2Year.fmt(0)} кВт·год/м²·рік · жовтень ${a.monthlyCost.fmt(0)} грн")
            }
        },
    )
    HorizontalDivider()
}

// ===================== Просунутий рівень =====================

/**
 * ПР10, просунутий рівень: паралельні запити, retry, офлайн-кеш у Room і адаптивні картки.
 * LazyVerticalGrid з GridCells.Adaptive сам обирає кількість колонок: 1 на телефоні, 2–3 на планшеті.
 */
@Composable
fun Pr10Advanced() {
    val vm: Pr10AdvancedViewModel = viewModel(key = "pr10-advanced", factory = Pr10Factories.advanced(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val retries by vm.retries.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Аналітика ЖК", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            AssistChip(onClick = vm::simulateUnstable, label = { Text("Збій 503 ×2") })
            IconButton(onClick = vm::refresh) { Icon(Icons.Filled.Refresh, "Оновити") }
        }
        AirplaneToggle()
        retries.takeIf { it.isNotEmpty() }?.let { StatusBanner("Повторні спроби: " + it.joinToString("; "), BannerKind.WARN) }
        when (val s = state) {
            DashboardState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is DashboardState.Error -> StatusBanner(s.message, BannerKind.ERROR)
            is DashboardState.Success -> Dashboard(s.data)
        }
    }
}

@Composable
private fun Dashboard(d: DashboardData) {
    val time = remember(d.cachedAt) { d.cachedAt?.let { SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date(it)) } }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 300.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (d.offline) item(span = { GridItemSpan(maxLineSpan) }) {
            StatusBanner("Офлайн-режим: дані з локального кешу Room від $time", BannerKind.WARN)
        }
        item(span = { GridItemSpan(maxLineSpan) }) { ForecastCard(d) }
        items(d.sections, key = { "s" + it.id }) { SectionCard(it) }
        item(key = "top") { TopApartmentsCard(d.apartments) }
    }
}

@Composable
private fun ForecastCard(d: DashboardData) {
    val f = d.forecast
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Прогноз на ${f.days.size} днів", fontWeight = FontWeight.Bold)
            Text("Споживання ${f.totalConsumption.fmt(0)} кВт·год · СЕС ${f.totalSolar.fmt(0)} кВт·год (${(f.solarShare * 100).fmt(0)} %) · з мережі ≈ ${f.totalCost.fmt(0)} грн")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(f.days, key = { it.date }) { DayChip(it) }
            }
        }
    }
}

@Composable
private fun DayChip(day: DayForecast) {
    Card(Modifier.width(96.dp)) {
        Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(day.date, fontWeight = FontWeight.Bold)
            Text("${day.tempC.fmt()} °C · ☁${day.cloudPct}%", style = MaterialTheme.typography.labelSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Bolt, null, tint = SkyBlue, modifier = Modifier.width(14.dp))
                Text(day.consumptionKwh.fmt(0), style = MaterialTheme.typography.labelMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.WbSunny, null, tint = SolarYellow, modifier = Modifier.width(14.dp))
                Text(day.solarKwh.fmt(0), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun SectionCard(s: SectionStats) {
    Card {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EnergyClassBadge(s.energyClass, 40)
            Column(Modifier.weight(1f)) {
                Text("${s.name} · ${s.floors} пов.", fontWeight = FontWeight.Bold)
                Text("${s.apartments} кв. · ${s.totalKwh.fmt(0)} кВт·год за 6 міс", style = MaterialTheme.typography.bodySmall)
                Text("≈ ${s.avgKwhPerApartment.fmt(0)} на кв. · ${s.kwhPerM2Year.fmt(0)} кВт·год/м²·рік", style = MaterialTheme.typography.bodySmall)
            }
            Pill("СЕС ${s.solarKwp.fmt(0)} кВт", EcoGreen)
        }
    }
}

@Composable
private fun TopApartmentsCard(list: List<ApartmentSummary>) {
    Card {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Apartment, null, tint = MaterialTheme.colorScheme.primary)
                Text("  Найбільші споживачі", fontWeight = FontWeight.Bold)
            }
            list.sortedByDescending { it.kwhPerM2Year }.take(3).forEach {
                Text("Кв. ${it.number}: ${it.kwhPerM2Year.fmt(0)} кВт·год/м²·рік, клас ${it.energyClass}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
