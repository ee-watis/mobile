package ua.kpi.energyhousing.pr2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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

/** Перетворює текст поля на число (кома або крапка), null – якщо некоректно. */
internal fun String.toPositiveDouble(): Double? =
    replace(',', '.').trim().toDoubleOrNull()?.takeIf { it > 0 }

/**
 * ПР2, середній рівень: кілька параметрів (площа, питома потреба, тариф).
 * Логіка винесена в EnergyCalculator.apartmentCostMedium().
 */
@Composable
fun Pr2Medium() {
    var area by remember { mutableStateOf("65") }
    var specific by remember { mutableStateOf("100") }
    var tariff by remember { mutableStateOf("4.32") }
    var cost by remember { mutableStateOf<Double?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Річні витрати квартири на енергію", style = MaterialTheme.typography.titleLarge)
        NumberField("Площа, м²", area) { area = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField("Тепло, кВт·год/м²", specific, Modifier.weight(1f)) { specific = it }
            NumberField("Тариф, грн/кВт·год", tariff, Modifier.weight(1f)) { tariff = it }
        }
        Button(onClick = {
            val a = area.toPositiveDouble(); val s = specific.toPositiveDouble(); val t = tariff.toPositiveDouble()
            if (a == null || s == null || t == null) {
                error = "Усі параметри мають бути додатними числами"; cost = null
            } else {
                error = null; cost = EnergyCalculator.apartmentCostMedium(a, s, t)
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Розрахувати") }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        cost?.let { c ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Витрати на рік: ${c.fmt(0)} грн", style = MaterialTheme.typography.titleMedium)
                    Text("У середньому за місяць: ${(c / 12).fmt(0)} грн", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Повторно використовуване числове поле введення. */
@Composable
internal fun NumberField(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}
