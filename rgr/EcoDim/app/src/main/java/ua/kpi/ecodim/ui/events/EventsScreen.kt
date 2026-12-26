package ua.kpi.ecodim.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.kpi.ecodim.domain.EnergyEvent
import ua.kpi.ecodim.domain.dateTime
import ua.kpi.ecodim.domain.time
import ua.kpi.ecodim.domain.toKyiv
import ua.kpi.ecodim.ui.components.EmptyState
import ua.kpi.ecodim.ui.components.Hint
import ua.kpi.ecodim.ui.components.MaxContentWidth
import ua.kpi.ecodim.ui.components.ScreenPadding

@Composable
fun EventRow(e: EnergyEvent) {
    val open = e.endedAt == null
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(
            if (open) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle, if (open) "Триває" else "Завершено", Modifier.size(22.dp),
            tint = if (open && e.kind.critical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column {
            Text(e.kind.title, style = MaterialTheme.typography.bodyLarge)
            Text(e.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Hint(if (e.endedAt == null) "з ${e.startedAt.toKyiv().dateTime()}, триває"
            else "${e.startedAt.toKyiv().dateTime()} – ${e.endedAt.toKyiv().time()}")
        }
    }
}

@Composable
fun EventsScreen(events: List<EnergyEvent>, onClear: () -> Unit) {
    if (events.isEmpty()) {
        EmptyState("Журнал порожній: відхилень напруги, частоти чи перевантажень не зафіксовано.")
        return
    }
    LazyColumn(MaxContentWidth, contentPadding = ScreenPadding) {
        items(events, key = { it.id }) { EventRow(it) }
        if (events.any { it.endedAt != null }) item { TextButton(onClear) { Text("Прибрати завершені") } }
    }
}
