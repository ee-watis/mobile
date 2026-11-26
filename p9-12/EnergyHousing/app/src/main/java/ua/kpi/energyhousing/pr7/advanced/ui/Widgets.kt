package ua.kpi.energyhousing.pr7.advanced.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.core.monitoring.SectionLoad
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SolarYellow

/** Універсальна плитка показника – використовується для будь-якої величини. */
@Composable
fun StatTile(label: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Card(modifier, elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(12.dp)) {
            Icon(icon, null, tint = tint)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

/** Рядок навантаження секції з кольоровою смужкою (зелена/жовта/червона). */
@Composable
fun SectionLoadRow(s: SectionLoad) {
    val color = when { s.percent >= 85 -> ErrorRed; s.percent >= 65 -> SolarYellow; else -> EcoGreen }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row { Text(s.name, Modifier.weight(1f)); Text("${s.loadKw.toInt()} / ${s.limitKw.toInt()} кВт (${s.percent} %)") }
        LinearProgressIndicator(progress = { (s.percent / 100f).coerceAtMost(1f) }, color = color, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
    }
}

/** Попередження диспетчерської. */
@Composable
fun AlertRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Icon(Icons.Filled.Warning, null, tint = SolarYellow, modifier = Modifier.size(18.dp)); Text("  $text", style = MaterialTheme.typography.bodyMedium)
    }
}

/** Стан «завантаження». */
@Composable
fun LoadingView() {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator()
        Text("Отримуємо дані з диспетчерської…", Modifier.padding(top = 12.dp))
    }
}

/** Стан «помилка» з кнопкою повтору. */
@Composable
fun ErrorView(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        Icon(Icons.Filled.CloudOff, null, tint = ErrorRed, modifier = Modifier.size(56.dp))
        Text(message, style = MaterialTheme.typography.titleMedium, color = ErrorRed)
        Button(onClick = onRetry) { Text("Спробувати ще раз") }
    }
}
