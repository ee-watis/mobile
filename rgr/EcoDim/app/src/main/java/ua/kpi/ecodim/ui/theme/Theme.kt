package ua.kpi.ecodim.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import ua.kpi.ecodim.data.settings.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF2E7D32),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF0E3B12),
    secondary = Color(0xFF52634F),
    secondaryContainer = Color(0xFFD5E8CF),
    onSecondaryContainer = Color(0xFF111F0F),
    tertiary = Color(0xFF0277BD),
    background = Color(0xFFF5F8F2),
    onBackground = Color(0xFF191D17),
    surface = Color(0xFFF5F8F2),
    onSurface = Color(0xFF191D17),
    surfaceVariant = Color(0xFFDEE5D8),
    onSurfaceVariant = Color(0xFF424940),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEFF4EB),
    surfaceContainer = Color(0xFFE9EFE5),
    surfaceContainerHigh = Color(0xFFE6ECE1),
    surfaceContainerHighest = Color(0xFFDEE5D8),
    outline = Color(0xFF727970),
    outlineVariant = Color(0xFFC2C9BD),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF81C784),
    onPrimary = Color(0xFF00390A),
    primaryContainer = Color(0xFF1E4D24),
    onPrimaryContainer = Color(0xFFC8E6C9),
    secondary = Color(0xFFB9CCB4),
    secondaryContainer = Color(0xFF3B4B38),
    onSecondaryContainer = Color(0xFFD5E8CF),
    tertiary = Color(0xFF64B5F6),
    background = Color(0xFF101411),
    onBackground = Color(0xFFE0E4DB),
    surface = Color(0xFF101411),
    onSurface = Color(0xFFE0E4DB),
    surfaceVariant = Color(0xFF424940),
    onSurfaceVariant = Color(0xFFC2C9BD),
    surfaceContainerLowest = Color(0xFF181D19),
    surfaceContainerLow = Color(0xFF191E1A),
    surfaceContainer = Color(0xFF1D221E),
    surfaceContainerHigh = Color(0xFF272C28),
    surfaceContainerHighest = Color(0xFF323733),
    outline = Color(0xFF8C9388),
    outlineVariant = Color(0xFF424940),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF601410),
    onErrorContainer = Color(0xFFF9DEDC),
)

/** Кольори рядів на графіках: однакова сутність має однаковий колір на всіх екранах. */
@Immutable
data class ChartColors(val load: Color, val solar: Color, val battery: Color, val warning: Color, val onWarning: Color)

private val LightCharts = ChartColors(Color(0xFF0277BD), Color(0xFFE08600), Color(0xFF2E7D32), Color(0xFFFFECB3), Color(0xFF4A3800))
private val DarkCharts = ChartColors(Color(0xFF3D8FE0), Color(0xFFD98200), Color(0xFF4CAF50), Color(0xFF4A3B00), Color(0xFFFFE08A))

val LocalChartColors = staticCompositionLocalOf { LightCharts }

@Composable
fun EcoDimTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalChartColors provides if (dark) DarkCharts else LightCharts) {
        MaterialTheme(colorScheme = if (dark) Dark else Light) {
            Surface(color = MaterialTheme.colorScheme.background, content = content)
        }
    }
}
