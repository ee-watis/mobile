package ua.kpi.ecodim.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ua.kpi.ecodim.LocalContainer
import ua.kpi.ecodim.data.settings.Settings
import ua.kpi.ecodim.ui.apartments.ApartmentScreen
import ua.kpi.ecodim.ui.apartments.ApartmentViewModel
import ua.kpi.ecodim.ui.apartments.ApartmentsScreen
import ua.kpi.ecodim.ui.apartments.ApartmentsViewModel
import ua.kpi.ecodim.ui.audit.AuditScreen
import ua.kpi.ecodim.ui.audit.AuditViewModel
import ua.kpi.ecodim.ui.devices.DevicesScreen
import ua.kpi.ecodim.ui.devices.DevicesViewModel
import ua.kpi.ecodim.ui.events.EventsScreen
import ua.kpi.ecodim.ui.events.EventsViewModel
import ua.kpi.ecodim.ui.overview.OverviewScreen
import ua.kpi.ecodim.ui.overview.OverviewViewModel
import ua.kpi.ecodim.ui.settings.SettingsScreen
import ua.kpi.ecodim.ui.settings.SettingsViewModel
import ua.kpi.ecodim.ui.solar.SolarScreen
import ua.kpi.ecodim.ui.solar.SolarViewModel
import ua.kpi.ecodim.ui.theme.EcoDimTheme

private enum class Tab(val route: String, val label: String, val title: String, val icon: ImageVector) {
    OVERVIEW("overview", "Огляд", "ЖК «ЕкоДім»", Icons.Filled.Dashboard),
    APARTMENTS("apartments", "Квартири", "Квартири", Icons.Filled.Apartment),
    DEVICES("devices", "Техніка", "Обладнання", Icons.Filled.SettingsInputComponent),
    SOLAR("solar", "Сонце", "Сонячна станція", Icons.Filled.WbSunny),
    AUDIT("audit", "Аудит", "Енергоаудит", Icons.Filled.Assessment),
}

private const val EVENTS = "events"
private const val SETTINGS = "settings"
private const val APARTMENT = "apartment/{number}"

@Composable
fun EcoDimRoot() {
    val container = LocalContainer.current
    // дані будинку потрібні кільком вкладкам, тож вони мають бути в базі ще до втрати зв'язку
    LaunchedEffect(container) {
        container.apartments.refresh()
        container.devices.refresh()
    }
    val settings by container.settings.settings.collectAsStateWithLifecycle(Settings())
    EcoDimTheme(settings.theme) {
        BoxWithConstraints(Modifier.fillMaxSize()) { EcoDimScaffold(wide = maxWidth >= 600.dp) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EcoDimScaffold(wide: Boolean) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Tab.OVERVIEW.route
    val tab = Tab.entries.firstOrNull { it.route == route }
    val title = when (route) {
        EVENTS -> "Журнал подій"
        SETTINGS -> "Налаштування"
        APARTMENT -> "Квартира ${entry?.arguments?.getInt("number")}"
        else -> tab?.title.orEmpty()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (tab == null) IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                },
                actions = {
                    if (route != SETTINGS) IconButton({ nav.navigate(SETTINGS) { launchSingleTop = true } }) { Icon(Icons.Filled.Settings, "Налаштування") }
                },
            )
        },
        bottomBar = {
            if (!wide && tab != null) NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(t == tab, { nav.openTab(t) }, { Icon(t.icon, null) }, label = { Text(t.label, maxLines = 1) })
                }
            }
        },
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            if (wide) NavigationRail {
                Tab.entries.forEach { t ->
                    NavigationRailItem(t == tab, { nav.openTab(t) }, { Icon(t.icon, null) }, label = { Text(t.label) })
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { Routes(nav) }
        }
    }
}

private fun NavHostController.openTab(tab: Tab) = navigate(tab.route) {
    popUpTo(Tab.OVERVIEW.route) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun Routes(nav: NavHostController) {
    val c = LocalContainer.current
    val openApartment: (Int) -> Unit = { nav.navigate("apartment/$it") }
    NavHost(nav, Tab.OVERVIEW.route, Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        composable(Tab.OVERVIEW.route) {
            OverviewScreen(viewModel { OverviewViewModel(c.monitoring, c.settings) }, onOpenEvents = { nav.navigate(EVENTS) })
        }
        composable(Tab.APARTMENTS.route) {
            ApartmentsScreen(viewModel { ApartmentsViewModel(c.apartments, c.clock) }, openApartment)
        }
        composable(APARTMENT, listOf(navArgument("number") { type = NavType.IntType })) {
            val number = it.arguments?.getInt("number") ?: 0
            ApartmentScreen(viewModel { ApartmentViewModel(number, c.apartments, c.clock) })
        }
        composable(Tab.DEVICES.route) {
            DevicesScreen(viewModel { DevicesViewModel(c.devices, c.monitoring, c.settings) })
        }
        composable(Tab.SOLAR.route) {
            SolarScreen(viewModel { SolarViewModel(c.solar, c.apartments, c.monitoring, c.clock) })
        }
        composable(Tab.AUDIT.route) {
            AuditScreen(viewModel { AuditViewModel(c.apartments, c.devices) }, openApartment)
        }
        composable(EVENTS) {
            val vm = viewModel { EventsViewModel(c.monitoring) }
            val events by vm.events.collectAsStateWithLifecycle()
            EventsScreen(events, vm::clear)
        }
        composable(SETTINGS) { SettingsScreen(viewModel { SettingsViewModel(c.settings, c.faults) }) }
    }
}
