package ua.kpi.energyhousing.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// Світла колірна схема Material 3 для застосунку «ЕкоДім»
private val LightColors = lightColorScheme(
    primary = EcoGreen,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = EcoGreenLight,
    onPrimaryContainer = EcoGreenDark,
    secondary = SolarYellow,
    secondaryContainer = SolarYellowLight,
    tertiary = SkyBlue,
    tertiaryContainer = SkyBlueLight,
    background = Mint,
    surface = androidx.compose.ui.graphics.Color.White,
    error = ErrorRed,
)

/** Тема застосунку: всі екрани обгортаються в неї, щоб мати однаковий стиль. */
@Composable
fun EnergyHousingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content,
    )
}
