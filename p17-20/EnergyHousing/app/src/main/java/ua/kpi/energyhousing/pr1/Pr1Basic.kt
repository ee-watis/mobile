package ua.kpi.energyhousing.pr1

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.energyhousing.R
import ua.kpi.energyhousing.core.energy.EnergySimulator

/**
 * ПР1, базовий рівень: «Hello World» для житлового комплексу.
 * Текст, кнопка оновлення та простий колір фону.
 */
@Composable
fun Pr1Basic(simulator: EnergySimulator = remember { EnergySimulator() }) {
    // Стан: поточне споживання і кількість оновлень
    var consumption by remember { mutableStateOf(simulator.initial().consumptionKw) }
    var updates by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFE8F5E9)) // простий світло-зелений фон
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.hello_world),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1B5E20),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Споживання комплексу: $consumption кВт",
            fontSize = 18.sp,
            color = Color(0xFF33691E),
            modifier = Modifier.testTag("consumption"),
        )
        Text(text = "Оновлень: $updates", fontSize = 14.sp, color = Color.DarkGray)
        Spacer(Modifier.height(24.dp))
        // Кнопка: при натисканні беремо нове значення з симулятора
        Button(onClick = {
            consumption = simulator.next().consumptionKw
            updates++
        }) {
            Text("Оновити дані")
        }
    }
}
