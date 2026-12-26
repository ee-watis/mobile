package ua.kpi.energyhousing.ui.objects

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ua.kpi.energyhousing.core.geo.EnergyObject
import ua.kpi.energyhousing.core.geo.ObjectStatus
import ua.kpi.energyhousing.core.geo.ObjectType
import ua.kpi.energyhousing.ui.map.colorArgb
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed

/** Колір статусу об'єкта (той самий, що й рамка маркера на мапі). */
fun ObjectStatus.color(): Color = when (this) {
    ObjectStatus.WORKING -> EcoGreen
    ObjectStatus.STANDBY -> Color(0xFF607D8B)
    ObjectStatus.MAINTENANCE -> Color(0xFFF57C00)
    ObjectStatus.FAULT -> ErrorRed
}

fun ObjectType.color(): Color = Color(colorArgb())

/** Круглий значок типу з коротким позначенням (СЕС, ТП, EV ...). */
@Composable
fun TypeBadge(type: ObjectType, size: Int = 40) {
    Box(Modifier.size(size.dp).background(type.color(), CircleShape), contentAlignment = Alignment.Center) {
        Text(type.short, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (type.short.length > 3) 10.sp else 12.sp)
    }
}

/** Мітка статусу: кольорова крапка і назва. */
@Composable
fun StatusLabel(status: ObjectStatus) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(status.color(), CircleShape))
        Spacer(Modifier.width(5.dp))
        Text(status.title, style = MaterialTheme.typography.labelMedium, color = status.color())
    }
}

/**
 * Картка об'єкта для списків ПР14–ПР16. Вибрана картка підсвічується рамкою,
 * а [extra] дозволяє додати рядок (відстань, дата оновлення, чекбокс тощо).
 */
@Composable
fun ObjectCard(
    o: EnergyObject,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    showDescription: Boolean = true,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    Card(
        modifier = modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(12.dp),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 4.dp else 1.dp),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            leading?.invoke()
            TypeBadge(o.type)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(o.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${o.type.title} · ${o.powerKw.toInt()} кВт", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StatusLabel(o.status)
                }
                if (showDescription) Text(o.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                extra?.invoke()
            }
        }
    }
}
