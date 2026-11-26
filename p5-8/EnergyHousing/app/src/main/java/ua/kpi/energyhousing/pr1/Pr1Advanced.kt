package ua.kpi.energyhousing.pr1

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.core.energy.EnergySimulator
import ua.kpi.energyhousing.ui.common.MetricCard
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow

/**
 * ПР1, просунутий рівень (+ домашнє завдання): стан через State,
 * плавна анімація значень при оновленні, оформлення MaterialTheme,
 * другий показник (самозабезпеченість) та іконка типу системи.
 */
@Composable
fun Pr1Advanced(simulator: EnergySimulator = remember { EnergySimulator() }) {
    var snapshot by remember { mutableStateOf(simulator.initial()) }

    // Анімовані значення: при зміні snapshot Compose плавно «докручує» числа
    val consumption by animateFloatAsState(snapshot.consumptionKw.toFloat(), tween(800), label = "consumption")
    val solar by animateFloatAsState(snapshot.solarKw.toFloat(), tween(800), label = "solar")
    val battery by animateIntAsState(snapshot.batteryPercent, tween(800), label = "battery")
    val selfSufficiency by animateIntAsState(snapshot.selfSufficiencyPercent, tween(800), label = "self")

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Заголовок з іконкою «еко»
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Eco, null, tint = EcoGreen, modifier = Modifier.size(36.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("ЖК «ЕкоДім»", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                    Text("Енергоефективний житловий комплекс", style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Головна картка: споживання + самозабезпеченість
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Поточне споживання", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${consumption.toDouble().fmt()} кВт",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Самозабезпеченість від сонця: $selfSufficiency %", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(
                        progress = { selfSufficiency / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        color = EcoGreen,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("Сонце", "${solar.toDouble().fmt()} кВт", Icons.Filled.WbSunny, SolarYellow, Modifier.weight(1f))
                MetricCard("Мережа", "${(consumption - solar).coerceAtLeast(0f).toDouble().fmt()} кВт", Icons.Filled.Bolt, ErrorRed, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricCard("Акумулятор", "$battery %", Icons.Filled.BatteryChargingFull, SkyBlue, Modifier.weight(1f))
                MetricCard("У квартирах", "${snapshot.indoorTempC.fmt()} °C", Icons.Filled.Thermostat, EcoGreen, Modifier.weight(1f))
            }

            // Кнопка у стилі Material 3
            Button(onClick = { snapshot = simulator.next() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Refresh, null)
                Spacer(Modifier.width(8.dp))
                Text("Оновити прогноз")
            }
        }
    }
}
