package ua.kpi.energyhousing.pr5

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Маршрути просунутого рівня ПР5, зібрані в sealed class.
 * Компілятор не дасть помилитися в назві маршруту, а новий екран
 * додається одним об'єктом.
 */
sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    data object Login : Screen("login", "Вхід", Icons.Filled.Login)
    data object Menu : Screen("menu", "Меню", Icons.Filled.Home)
    data object Dashboard : Screen("dashboard", "Енергія", Icons.Filled.Insights)
    data object Apartments : Screen("apartments", "Квартири", Icons.Filled.Apartment)
    data object Settings : Screen("settings", "Налаштування", Icons.Filled.Settings)

    /** Екран деталей з аргументом – номером квартири. */
    data object ApartmentDetails : Screen("apartments/{number}", "Квартира", Icons.Filled.Apartment) {
        fun create(number: Int) = "apartments/$number"
    }

    companion object {
        /** Пункти нижньої панелі / бічної рейки навігації. */
        val tabs = listOf(Menu, Dashboard, Apartments, Settings)
    }
}

/** Збережені налаштування користувача (бізнес-стан, який бачить меню). */
data class AppSettings(
    val ecoMode: Boolean = true,
    val notifications: Boolean = false,
    val showInMwh: Boolean = false,
)
