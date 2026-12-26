package ua.kpi.energyhousing.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ua.kpi.energyhousing.data.settings.Accent
import ua.kpi.energyhousing.data.settings.ThemeMode
import ua.kpi.energyhousing.data.settings.ThemeSettings

// Світла колірна схема Material 3 для застосунку «ЕкоДім»
private val LightColors = lightColorScheme(
    primary = EcoGreen,
    onPrimary = Color.White,
    primaryContainer = EcoGreenLight,
    onPrimaryContainer = EcoGreenDark,
    secondary = SolarYellow,
    secondaryContainer = SolarYellowLight,
    tertiary = SkyBlue,
    tertiaryContainer = SkyBlueLight,
    background = Mint,
    surface = Color.White,
    error = ErrorRed,
)

// ПР26: темна схема – ті самі відтінки, але світліші, щоб зберегти контраст на темному тлі
private val DarkColors = darkColorScheme(
    primary = Color(0xFF81C784),
    onPrimary = Color(0xFF00390A),
    primaryContainer = Color(0xFF1E4D24),
    onPrimaryContainer = EcoGreenLight,
    secondary = Color(0xFFFFCA28),
    secondaryContainer = Color(0xFF4A3B00),
    onSecondaryContainer = SolarYellowLight,
    tertiary = Color(0xFF64B5F6),
    background = Color(0xFF101411),
    surface = Color(0xFF181D19),
    error = Color(0xFFEF9A9A),
)

/** Акцент змінює лише основні кольори, решта схеми залишається спільною. */
fun ecoColors(dark: Boolean, accent: Accent): ColorScheme {
    val base = if (dark) DarkColors else LightColors
    return when (accent) {
        Accent.GREEN -> base
        Accent.BLUE -> if (dark) base.copy(primary = Color(0xFF90CAF9), onPrimary = Color(0xFF00315B), primaryContainer = Color(0xFF0D3C61), onPrimaryContainer = SkyBlueLight)
        else base.copy(primary = SkyBlue, primaryContainer = Color(0xFFCDE9FA), onPrimaryContainer = Color(0xFF003A5C), background = Color(0xFFF2F8FC))
        Accent.ORANGE -> if (dark) base.copy(primary = Color(0xFFFFB74D), onPrimary = Color(0xFF4A2800), primaryContainer = Color(0xFF5D3600), onPrimaryContainer = SolarYellowLight)
        else base.copy(primary = Color(0xFFBF4F00), primaryContainer = Color(0xFFFFDCC2), onPrimaryContainer = Color(0xFF4A1E00), background = Color(0xFFFFF8F3))
    }
}

@Composable
fun ThemeSettings.isDark(): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

/** Тема застосунку: всі екрани обгортаються в неї, щоб мати однаковий стиль. */
@Composable
fun EnergyHousingTheme(settings: ThemeSettings = ThemeSettings(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ecoColors(settings.isDark(), settings.accent), typography = AppTypography) {
        // Surface задає колір тексту за замовчуванням – без нього в темній темі він лишився б чорним
        Surface(color = MaterialTheme.colorScheme.background, content = content)
    }
}
