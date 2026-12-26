package ua.kpi.ecodim.ui.apartments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.ecodim.domain.fmt
import ua.kpi.ecodim.domain.short
import ua.kpi.ecodim.ui.components.Banner
import ua.kpi.ecodim.ui.components.EmptyState
import ua.kpi.ecodim.ui.components.Hint
import ua.kpi.ecodim.ui.components.MaxContentWidth
import ua.kpi.ecodim.ui.components.ScreenPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApartmentsScreen(viewModel: ApartmentsViewModel, onOpen: (Int) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PullToRefreshBox(state.refreshing && state.total > 0, viewModel::refresh, MaxContentWidth) {
        LazyColumn(contentPadding = ScreenPadding) {
            item(key = "filters") { Filters(state, viewModel) }
            when {
                state.total == 0 -> item {
                    EmptyState(state.error ?: "Завантажуємо квартири…", loading = state.refreshing, action = "Повторити".takeIf { !state.refreshing }, onAction = viewModel::refresh)
                }
                state.rows.isEmpty() -> item { EmptyState("Немає квартир за цими умовами") }
            }
            items(state.rows, key = { it.apartment.number }) { row ->
                ApartmentItem(row) { onOpen(row.apartment.number) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun Filters(state: ApartmentsState, viewModel: ApartmentsViewModel) {
    val f = state.filter
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.total > 0) state.error?.let { Banner("$it. Показано збережені дані.", action = "Повторити", onAction = viewModel::refresh) }
        OutlinedTextField(
            f.query, { q -> viewModel.setFilter { copy(query = q.filter(Char::isDigit).take(3)) } }, Modifier.fillMaxWidth(),
            label = { Text("Номер квартири") }, leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(f.section == null, { viewModel.setFilter { copy(section = null) } }, { Text("Усі секції") })
            state.sections.forEach { s ->
                FilterChip(f.section == s.id, { viewModel.setFilter { copy(section = s.id) } }, { Text(s.name) })
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(f.onlyMissing, { viewModel.setFilter { copy(onlyMissing = !onlyMissing) } }, { Text("Без показів") })
            ApartmentSort.entries.forEach { s ->
                FilterChip(f.sort == s, { viewModel.setFilter { copy(sort = s) } }, { Text(s.title) })
            }
        }
        if (state.total > 0) Hint("Покази за цей місяць подали ${state.submittedCount} із ${state.total} квартир")
    }
}

@Composable
private fun ApartmentItem(row: ApartmentRow, onClick: () -> Unit) {
    val a = row.apartment
    ListItem(
        headlineContent = { Text("Квартира ${a.number}") },
        supportingContent = { Text("${a.floor} поверх, ${a.areaM2.fmt()} м², мешканців: ${a.residents}") },
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.lastUsage?.let { Text("${it.period.short()}: ${it.total.fmt(0)} кВт·год", style = MaterialTheme.typography.bodyMedium) }
                when {
                    row.pending -> Icon(Icons.Filled.CloudUpload, "Показ чекає на відправлення", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    row.submitted -> Icon(Icons.Filled.CheckCircle, "Показ подано", tint = MaterialTheme.colorScheme.primary)
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
