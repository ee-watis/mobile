package ua.kpi.energyhousing.pr3

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.R
import ua.kpi.energyhousing.core.energy.ComplexMode
import ua.kpi.energyhousing.core.energy.ModeAdvisor

/**
 * ПР3, середній рівень: декілька кнопок режимів у Row,
 * загальна розмітка в Column, взаємодія через параметри composable.
 */
@Composable
fun Pr3Medium() {
    var mode by remember { mutableStateOf(ComplexMode.COMFORT) }
    val forecast = ModeAdvisor.forecast(mode)

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Режим роботи комплексу", style = MaterialTheme.typography.titleLarge)
        Image(painterResource(R.drawable.ic_eco_building), contentDescription = null, modifier = Modifier.fillMaxWidth().height(150.dp))
        // Кнопки режимів: стан передається параметрами selected/onSelect
        ModeButtonsRow(selected = mode, onSelect = { mode = it })
        Text("Навантаження: ${forecast.loadKw} кВт (−${forecast.savedPercent} %)", style = MaterialTheme.typography.titleMedium)
        Text("Температура: ${mode.targetTempC} °C", style = MaterialTheme.typography.bodyLarge)
        Text(mode.description, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

/**
 * Рядок кнопок вибору режиму. Обрана кнопка – заповнена (Button),
 * інші – контурні (OutlinedButton).
 */
@Composable
fun ModeButtonsRow(selected: ComplexMode, onSelect: (ComplexMode) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ComplexMode.entries.forEach { m ->
            val btnModifier = Modifier.weight(1f)
            if (m == selected) {
                Button(onClick = { onSelect(m) }, modifier = btnModifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)) {
                    Text(m.title, maxLines = 1)
                }
            } else {
                OutlinedButton(onClick = { onSelect(m) }, modifier = btnModifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)) {
                    Text(m.title, maxLines = 1)
                }
            }
        }
    }
}
