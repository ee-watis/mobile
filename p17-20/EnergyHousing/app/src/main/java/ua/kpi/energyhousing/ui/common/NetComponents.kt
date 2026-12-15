package ua.kpi.energyhousing.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.energyhousing.AppContainer
import ua.kpi.energyhousing.EcoDimApplication
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SolarYellow

/** Доступ до контейнера залежностей з будь-якого composable. */
@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as EcoDimApplication).container

/** Заголовок екрана практичного заняття. */
@Composable
fun ScreenHeader(title: String, subtitle: String? = null) {
    Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

enum class BannerKind { INFO, OK, WARN, ERROR }

/** Кольорова плашка стану операції: інформація, успіх, попередження або помилка. */
@Composable
fun StatusBanner(text: String, kind: BannerKind, modifier: Modifier = Modifier) {
    val (bg, fg, icon) = when (kind) {
        BannerKind.INFO -> Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, Icons.Filled.Info)
        BannerKind.OK -> Triple(Color(0xFFE3F4E4), EcoGreen, Icons.Filled.CheckCircle)
        BannerKind.WARN -> Triple(Color(0xFFFFF4D6), Color(0xFF8A6100), Icons.Filled.WarningAmber)
        BannerKind.ERROR -> Triple(Color(0xFFFDE7E7), ErrorRed, Icons.Filled.ErrorOutline)
    }
    Row(
        modifier.fillMaxWidth().background(bg, RoundedCornerShape(10.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = fg, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Перемикач «Режим польоту (імітація)»: вимикає мережу для перевірки офлайн-сценаріїв.
 * Увесь рядок клікабельний (toggleable), а не лише сам Switch.
 */
@Composable
fun AirplaneToggle(modifier: Modifier = Modifier) {
    val network = appContainer().network
    val airplane by network.airplaneMode.collectAsStateWithLifecycle()
    Row(
        modifier.fillMaxWidth()
            .toggleable(value = airplane, role = Role.Switch, onValueChange = network::setAirplaneMode)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.AirplanemodeActive, null, tint = if (airplane) ErrorRed else MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Режим польоту (імітація)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = airplane, onCheckedChange = null)
    }
}

/** Кольоровий значок енергокласу (A – зелений ... G – червоний). */
@Composable
fun EnergyClassBadge(c: Char, size: Int = 34) {
    val color = when (c) { 'A' -> EcoGreen; 'B' -> Color(0xFF7CB342); 'C' -> SolarYellow; 'D' -> Color(0xFFFB8C00); else -> ErrorRed }
    Box(Modifier.size(size.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Text("$c", color = Color.White, fontWeight = FontWeight.Bold)
    }
}

/** Маленька «пігулка» з текстом (джерело даних, роль тощо). */
@Composable
fun Pill(text: String, color: Color = MaterialTheme.colorScheme.primary) {
    Text(
        text,
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.background(color, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
