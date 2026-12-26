package ua.kpi.energyhousing.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.energyhousing.Level
import ua.kpi.energyhousing.Practice

/**
 * Перемикач практичного заняття (ПР1–ПР27) і рівня складності.
 * Аналог DisplayModeSelector з методички, але компактніший:
 * чіпи для заняття та сегментовані кнопки для рівня.
 *
 * @param practice поточне заняття
 * @param level поточний рівень
 * @param onPracticeChange callback при виборі іншого заняття
 * @param onLevelChange callback при виборі іншого рівня
 */
@Composable
fun DisplayModeSelector(
    practice: Practice,
    level: Level,
    onPracticeChange: (Practice) -> Unit,
    onLevelChange: (Level) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        // По 7 занять у рядку: 27 чіпів уміщуються в чотири рядки і не витісняють сам екран
        Practice.entries.chunked(PER_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { p ->
                    PracticeChip(p.short, p == practice, Modifier.weight(1f)) { onPracticeChange(p) }
                }
                repeat(PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        // Сегментовані кнопки рівня складності
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Level.entries.forEachIndexed { i, l ->
                SegmentedButton(
                    selected = l == level,
                    onClick = { onLevelChange(l) },
                    shape = SegmentedButtonDefaults.itemShape(i, Level.entries.size),
                    label = { Text(l.title) },
                )
            }
        }
    }
}

private const val PER_ROW = 7

@Composable
private fun PracticeChip(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.height(28.dp).clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.primary else colors.surfaceVariant)
            .selectable(selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) colors.onPrimary else colors.onSurfaceVariant, maxLines = 1)
    }
}
