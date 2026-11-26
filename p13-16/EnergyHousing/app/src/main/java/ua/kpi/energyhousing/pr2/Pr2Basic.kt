package ua.kpi.energyhousing.pr2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.core.energy.EnergyCalculator
import ua.kpi.energyhousing.ui.common.fmt

/**
 * ПР2, базовий рівень: один параметр (площа квартири) і результат
 * – річна потреба в теплі. Розрахунок виконує модуль :core.
 */
@Composable
fun Pr2Basic() {
    // Введений текст зберігаємо як String, щоб користувач міг вільно редагувати поле
    var area by remember { mutableStateOf("65") }
    var result by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Потреба квартири в теплі", style = MaterialTheme.typography.titleLarge)
        Text("Будинок класу B (70 кВт·год/м² на рік)", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = area,
            onValueChange = { area = it },
            label = { Text("Площа квартири, м²") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                // toDoubleOrNull: некоректне введення не «валить» застосунок
                val a = area.replace(',', '.').toDoubleOrNull()
                result = if (a == null || a <= 0) "Введіть додатне число"
                else "Потреба в теплі: ${EnergyCalculator.heatingDemandBasic(a).fmt(0)} кВт·год/рік"
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Розрахувати") }
        Spacer(Modifier.height(16.dp))
        result?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
    }
}
