package ua.kpi.energyhousing.pr5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.auth.Resident
import ua.kpi.energyhousing.core.energy.EnergySimulator
import ua.kpi.energyhousing.core.housing.SampleData
import ua.kpi.energyhousing.pr4.AuthFormState
import ua.kpi.energyhousing.pr4.components.AuthHeader
import ua.kpi.energyhousing.pr4.components.AuthTextField
import ua.kpi.energyhousing.pr4.components.MessageBanner
import ua.kpi.energyhousing.pr4.components.PasswordField
import ua.kpi.energyhousing.pr4.components.PrimaryButton
import ua.kpi.energyhousing.pr5.components.BackButton
import ua.kpi.energyhousing.pr5.components.InfoRow
import ua.kpi.energyhousing.pr5.components.MenuButton
import ua.kpi.energyhousing.pr5.components.ScreenTitle
import ua.kpi.energyhousing.ui.common.fmt
import androidx.compose.material.icons.filled.Person

/**
 * ПР5, просунутий рівень (+ домашнє завдання – екран входу):
 * маршрути в sealed class Screen, екран входу як стартовий,
 * меню зі станом користувача і налаштуваннями, адаптивна навігація
 * (NavigationBar на телефоні, NavigationRail на широкому екрані).
 */
@Composable
fun Pr5Advanced(
    navController: NavHostController = rememberNavController(),
    authState: AuthFormState = remember { AuthFormState(networkDelayMs = 600) },
) {
    // Бізнес-стан рівня застосунку: хто увійшов і які налаштування збережено
    var settings by remember { mutableStateOf(AppSettings()) }
    val resident = authState.resident
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showNav = resident != null && currentRoute != Screen.Login.route

    // Перехід між вкладками без накопичення дублікатів у стеку
    fun openTab(screen: Screen) = navController.navigate(screen.route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Row(Modifier.fillMaxSize()) {
            if (showNav && wide) {
                NavigationRail {
                    Screen.tabs.forEach { s ->
                        NavigationRailItem(selected = currentRoute == s.route, onClick = { openTab(s) },
                            icon = { Icon(s.icon, null) }, label = { Text(s.title) })
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                NavHost(navController, startDestination = Screen.Login.route, modifier = Modifier.weight(1f)) {
                    composable(Screen.Login.route) {
                        LoginScreen(authState, onLoggedIn = {
                            // Після входу прибираємо екран входу зі стеку
                            navController.navigate(Screen.Menu.route) { popUpTo(Screen.Login.route) { inclusive = true } }
                        })
                    }
                    composable(Screen.Menu.route) {
                        MainMenuScreen(resident, settings, wide, onOpen = ::openTab, onLogout = {
                            authState.logout()
                            navController.navigate(Screen.Login.route) { popUpTo(0) }
                        })
                    }
                    composable(Screen.Dashboard.route) { DashboardScreen(settings) }
                    composable(Screen.Apartments.route) {
                        ApartmentsScreen(onOpen = { navController.navigate(Screen.ApartmentDetails.create(it)) })
                    }
                    composable(Screen.ApartmentDetails.route, arguments = listOf(navArgument("number") { type = NavType.IntType })) {
                        ApartmentDetailsScreen(it.arguments!!.getInt("number"), settings) { navController.popBackStack() }
                    }
                    composable(Screen.Settings.route) { SettingsScreen(settings) { settings = it } }
                }
                if (showNav && !wide) {
                    NavigationBar {
                        Screen.tabs.forEach { s ->
                            NavigationBarItem(selected = currentRoute == s.route, onClick = { openTab(s) },
                                icon = { Icon(s.icon, null) }, label = { Text(s.title) })
                        }
                    }
                }
            }
        }
    }
}

/** Екран входу (домашнє завдання): компоненти та логіка повторно взяті з ПР4. */
@Composable
private fun LoginScreen(state: AuthFormState, onLoggedIn: () -> Unit) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AuthHeader("Вхід", "Кабінет мешканця ЖК «ЕкоДім»")
        AuthTextField(state.login, { state.login = it }, "E-mail або № квартири", Icons.Filled.Person, error = state.error(ua.kpi.energyhousing.core.auth.Field.LOGIN))
        PasswordField(state.password, { state.password = it }, error = state.error(ua.kpi.energyhousing.core.auth.Field.PASSWORD))
        MessageBanner(state.message, state.isError)
        PrimaryButton("Увійти", loading = state.isLoading, onClick = {
            scope.launch { state.submit(); if (state.resident != null) onLoggedIn() }
        })
        Text("Тестовий мешканець: кв. 12, пароль Eco2026!", style = MaterialTheme.typography.bodyMedium)
    }
}

/** Головне меню: картка стану користувача, налаштування і плитки переходів. */
@Composable
private fun MainMenuScreen(resident: Resident?, settings: AppSettings, wide: Boolean, onOpen: (Screen) -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UserStatusCard(resident, settings)
        val items = listOf(
            Triple(Screen.Dashboard, "Енергобаланс", "Споживання, сонце, акумулятор"),
            Triple(Screen.Apartments, "Квартири", "Список і показання лічильників"),
            Triple(Screen.Settings, "Налаштування", "Еко-режим, сповіщення, одиниці"),
        )
        // На широкому екрані плитки по дві в рядку, на телефоні – по одній
        items.chunked(if (wide) 2 else 1).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (s, t, d) -> MenuButton(t, d, s.icon, { onOpen(s) }, Modifier.weight(1f)) }
            }
        }
        TextButton(onClick = onLogout) { Icon(Icons.AutoMirrored.Filled.Logout, null); Text("  Вийти") }
    }
}

/** Картка зі станом користувача та збереженими налаштуваннями. */
@Composable
private fun UserStatusCard(resident: Resident?, settings: AppSettings) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Вітаємо, ${resident?.name ?: "гість"}!", style = MaterialTheme.typography.titleLarge)
            resident?.let { Text("Квартира №${it.apartment} · ${it.email}", style = MaterialTheme.typography.bodyMedium) }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatusChip(Icons.Filled.Eco, if (settings.ecoMode) "Еко-режим увімкнено" else "Еко-режим вимкнено")
                StatusChip(if (settings.notifications) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                    if (settings.notifications) "Сповіщення" else "Без сповіщень")
            }
        }
    }
}

@Composable
private fun StatusChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row { Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Text(" $text", style = MaterialTheme.typography.bodyMedium) }
}

/** Енергобаланс: значення з EnergySimulator, одиниці – з налаштувань. */
@Composable
private fun DashboardScreen(settings: AppSettings) {
    val s = remember { EnergySimulator().initial() }
    val k = if (settings.ecoMode) 0.85 else 1.0
    fun power(kw: Double) = if (settings.showInMwh) "${(kw / 1000).fmt(3)} МВт" else "${kw.fmt()} кВт"
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        ScreenTitle("Енергобаланс", if (settings.ecoMode) "З урахуванням еко-режиму (−15 %)" else "Звичайний режим")
        InfoRow("Споживання", power(s.consumptionKw * k))
        InfoRow("Сонячні панелі", power(s.solarKw))
        InfoRow("З мережі", power((s.consumptionKw * k - s.solarKw).coerceAtLeast(0.0)))
        InfoRow("Акумулятор", "${s.batteryPercent} %")
    }
}

/** Список квартир (LazyColumn); натискання відкриває деталі з аргументом. */
@Composable
private fun ApartmentsScreen(onOpen: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenTitle("Квартири", "Натисніть, щоб переглянути деталі")
        LazyColumn {
            items(SampleData.apartments.take(10)) { a ->
                ListItem(
                    headlineContent = { Text("Квартира №${a.number}") },
                    supportingContent = { Text("${SampleData.section(a.sectionId).name} · ${a.areaM2} м² · ${a.residents} меш.") },
                    modifier = Modifier.padding(vertical = 0.dp).let { m -> m },
                    trailingContent = { TextButton(onClick = { onOpen(a.number) }) { Text("Деталі") } },
                )
            }
        }
    }
}

/** Деталі квартири: показання за 6 місяців. */
@Composable
private fun ApartmentDetailsScreen(number: Int, settings: AppSettings, onBack: () -> Unit) {
    val a = SampleData.apartments.first { it.number == number }
    val readings = SampleData.readings.filter { it.apartment == number }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        BackButton(onBack)
        ScreenTitle("Квартира №$number", "${SampleData.section(a.sectionId).name}, ${a.areaM2} м²")
        readings.forEach { InfoRow(it.month, "${it.kwh.fmt()} кВт·год") }
        InfoRow("Разом за 6 міс.", "${readings.sumOf { it.kwh }.fmt()} кВт·год")
        if (settings.ecoMode) Text("Порада: еко-режим знизить споживання ще на ~15 %.", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.primary)
    }
}

/** Налаштування: зміни одразу видно в меню, бо стан піднято на рівень NavHost. */
@Composable
private fun SettingsScreen(settings: AppSettings, onChange: (AppSettings) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        ScreenTitle("Налаштування")
        SettingSwitch("Еко-режим", "Знижені уставки опалення та освітлення", settings.ecoMode) { onChange(settings.copy(ecoMode = it)) }
        SettingSwitch("Сповіщення", "Попередження про перевищення ліміту", settings.notifications) { onChange(settings.copy(notifications = it)) }
        SettingSwitch("Показувати в МВт", "Одиниці потужності на екрані енергобалансу", settings.showInMwh) { onChange(settings.copy(showInMwh = it)) }
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // Увесь рядок перемикає налаштування, а не лише сам Switch
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}
