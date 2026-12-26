package ua.kpi.energyhousing.pr1

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.energyhousing.core.energy.EnergySimulator
import ua.kpi.energyhousing.ui.common.fmt

/**
 * ПР1, середній рівень: декілька змінних показників, випадкове
 * оновлення (симуляція динаміки) та компонування через Column і Row.
 */
@Composable
fun Pr1Medium(simulator: EnergySimulator = remember { EnergySimulator() }) {
    var snapshot by remember { mutableStateOf(simulator.initial()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF1F8E9))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("ЖК «ЕкоДім» – моніторинг", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1B5E20))
        Spacer(Modifier.height(16.dp))

        // Row: два показники поруч
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ValueBox("Споживання", "${snapshot.consumptionKw.fmt()} кВт", Color(0xFFFFEBEE), Modifier.weight(1f))
            ValueBox("Сонячні панелі", "${snapshot.solarKw.fmt()} кВт", Color(0xFFFFF8E1), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ValueBox("Акумулятор", "${snapshot.batteryPercent} %", Color(0xFFE3F2FD), Modifier.weight(1f))
            ValueBox("Температура", "${snapshot.indoorTempC.fmt()} °C", Color(0xFFF3E5F5), Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))

        // Текстове поле (тільки для читання) з обчисленим значенням
        OutlinedTextField(
            value = "${snapshot.gridKw.fmt()} кВт",
            onValueChange = {},
            readOnly = true,
            label = { Text("Купується з мережі") },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = { snapshot = simulator.next() }, modifier = Modifier.fillMaxWidth()) {
            Text("Оновити показники")
        }
    }
}

/** Прямокутник з назвою і значенням показника. */
@Composable
private fun ValueBox(title: String, value: String, bg: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(bg, RoundedCornerShape(12.dp))
            .padding(12.dp),
    ) {
        Text(title, fontSize = 13.sp, color = Color.DarkGray)
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
}
