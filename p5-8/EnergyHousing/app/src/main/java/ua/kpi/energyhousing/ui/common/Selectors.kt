package ua.kpi.energyhousing.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.Level
import ua.kpi.energyhousing.Practice

/**
 * Перемикач практичного заняття (ПР1–ПР4) і рівня складності.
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
        // Два рядки чіпів: ПР1–ПР4 (практична робота №1) і ПР5–ПР8 (практична робота №2)
        Practice.entries.chunked(4).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { p ->
                    FilterChip(
                        selected = p == practice,
                        onClick = { onPracticeChange(p) },
                        label = { Text(p.short) },
                        modifier = Modifier.weight(1f).height(30.dp),
                    )
                }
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
