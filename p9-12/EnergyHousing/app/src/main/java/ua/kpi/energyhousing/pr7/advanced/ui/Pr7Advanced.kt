package ua.kpi.energyhousing.pr7.advanced.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.monitoring.ComplexStatus
import ua.kpi.energyhousing.pr7.advanced.viewmodel.ComplexMonitorViewModel
import ua.kpi.energyhousing.pr7.advanced.viewmodel.MonitorUiState
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow

/**
 * ПР7, просунутий рівень (+ домашнє завдання). Пакети:
 *  - core.monitoring – Model (дані та джерело даних);
 *  - pr7.advanced.viewmodel – ViewModel і UiState;
 *  - pr7.advanced.ui – View (цей файл і Widgets.kt).
 * View лише підписується на StateFlow і передає події (refresh, перемикач) у ViewModel.
 */
@Composable
fun Pr7Advanced(vm: ComplexMonitorViewModel = viewModel(key = "pr7-adv", factory = ComplexMonitorViewModel.factory())) {
    val state by vm.state.collectAsStateWithLifecycle()
    val fail by vm.simulateFailure.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        // Панель керування: заголовок, імітація збою, оновлення
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Диспетчерська ЖК", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Text("Збій", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = fail, onCheckedChange = vm::setSimulateFailure, modifier = Modifier.padding(horizontal = 6.dp).semantics { contentDescription = "Імітувати збій" })
            IconButton(onClick = vm::refresh) { Icon(Icons.Filled.Refresh, "Оновити") }
        }
        // when по sealed-стану: кожному стану – свій composable
        when (val s = state) {
            MonitorUiState.Loading -> LoadingView()
            is MonitorUiState.Error -> ErrorView(s.message, vm::refresh)
            is MonitorUiState.Success -> StatusContent(s.status)
        }
    }
}

/** Успішний стан: адаптивна сітка плиток + секції + попередження. */
@Composable
private fun StatusContent(st: ComplexStatus) {
    BoxWithConstraints {
        val columns = if (maxWidth >= 600.dp) 4 else 2
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val tiles = listOf(
                Triple("Споживання", "${st.consumptionKw.fmt()} кВт", Icons.Filled.Bolt to ErrorRed),
                Triple("Сонце", "${st.solarKw.fmt()} кВт", Icons.Filled.WbSunny to SolarYellow),
                Triple("З мережі", "${(st.consumptionKw - st.solarKw).coerceAtLeast(0.0).fmt()} кВт", Icons.Filled.ElectricalServices to SkyBlue),
                Triple("Акумулятор", "${st.batteryPercent} %", Icons.Filled.BatteryChargingFull to EcoGreen),
            )
            tiles.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (l, v, it) -> StatTile(l, v, it.first, it.second, Modifier.weight(1f)) }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Навантаження секцій", style = MaterialTheme.typography.titleMedium)
                    st.sections.forEach { SectionLoadRow(it) }
                }
            }
            if (st.alerts.isNotEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Попередження", style = MaterialTheme.typography.titleMedium)
                        st.alerts.forEach { AlertRow(it) }
                    }
                }
            }
            Text("Оновлено о ${st.updatedAt}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
