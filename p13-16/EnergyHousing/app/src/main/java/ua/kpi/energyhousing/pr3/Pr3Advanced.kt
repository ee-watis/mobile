package ua.kpi.energyhousing.pr3

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.R
import ua.kpi.energyhousing.core.energy.ComplexMode
import ua.kpi.energyhousing.core.energy.ModeAdvisor
import ua.kpi.energyhousing.core.energy.ModeForecast
import ua.kpi.energyhousing.ui.common.MetricCard
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue

/** Ширина, після якої екран вважається «широким» (планшет, альбомна орієнтація). */
private val WIDE_BREAKPOINT = 600.dp

/**
 * ПР3, просунутий рівень (+ домашнє завдання): UI з кількох composable-функцій,
 * стан через remember/mutableStateOf, бізнес-логіка в ModeAdvisor (:core)
 * і адаптивна розмітка через BoxWithConstraints.
 */
@Composable
fun Pr3Advanced() {
    var mode by remember { mutableStateOf(ComplexMode.ECO) }
    var baseLoad by remember { mutableDoubleStateOf(ModeAdvisor.BASE_LOAD_KW) }
    val forecast = ModeAdvisor.forecast(mode, baseLoad)

    BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp)) {
        if (maxWidth >= WIDE_BREAKPOINT) {
            // Широкий екран: дві колонки поруч
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) { HeaderSection() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ControlSection(mode, { mode = it }, forecast, baseLoad) { baseLoad = it }
                }
            }
        } else {
            // Вузький екран (телефон): одна колонка
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderSection()
                ControlSection(mode, { mode = it }, forecast, baseLoad) { baseLoad = it }
            }
        }
    }
}

/** Заголовок: зображення комплексу та назва. */
@Composable
private fun HeaderSection() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.ic_eco_building), contentDescription = null, modifier = Modifier.fillMaxWidth().height(130.dp))
            Text("ЖК «ЕкоДім»", style = MaterialTheme.typography.titleLarge)
            Text("3 секції · 120 квартир · СЕС 150 кВт", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Блок керування: кнопки режимів, базове навантаження, картки прогнозу і порада. */
@Composable
private fun ControlSection(
    mode: ComplexMode,
    onModeChange: (ComplexMode) -> Unit,
    forecast: ModeForecast,
    baseLoad: Double,
    onBaseLoadChange: (Double) -> Unit,
) {
    ModeButtonsRow(selected = mode, onSelect = onModeChange)
    BaseLoadStepper(baseLoad, onBaseLoadChange)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricCard("Прогноз", "${forecast.loadKw} кВт", Icons.Filled.Bolt, ErrorRed, Modifier.weight(1f))
        MetricCard("Економія", "${forecast.savedPercent} %", Icons.Filled.Savings, EcoGreen, Modifier.weight(1f))
    }
    MetricCard("Уставка температури", "${mode.targetTempC} °C – ${mode.description}", Icons.Filled.Thermostat, SkyBlue, Modifier.fillMaxWidth())
    TipCard(ModeAdvisor.tip(mode))
}

/** Зміна базового навантаження кнопками IconButton (±10 кВт). */
@Composable
private fun BaseLoadStepper(value: Double, onChange: (Double) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Базове навантаження:", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = { onChange((value - 10).coerceAtLeast(50.0)) }) { Icon(Icons.Filled.Remove, "Менше") }
        Text("${value.toInt()} кВт", style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onChange((value + 10).coerceAtMost(400.0)) }) { Icon(Icons.Filled.Add, "Більше") }
        IconButton(onClick = { onChange(ModeAdvisor.BASE_LOAD_KW) }) { Icon(Icons.Filled.RestartAlt, "Скинути") }
    }
}

/** Картка з порадою для мешканців. */
@Composable
private fun TipCard(text: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lightbulb, null)
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
