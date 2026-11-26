package ua.kpi.energyhousing.pr11

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.net.auth.Jwt
import ua.kpi.energyhousing.core.net.auth.JwtClaims
import ua.kpi.energyhousing.core.net.auth.Role
import ua.kpi.energyhousing.core.net.dto.ApartmentDto
import ua.kpi.energyhousing.core.net.mock.MockUsers
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.appContainer
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Поля логіну і пароля з кнопкою входу (спільні для всіх рівнів). */
@Composable
private fun LoginFields(
    username: String,
    password: String,
    onUsername: (String) -> Unit,
    onPassword: (String) -> Unit,
    loading: Boolean,
    onLogin: () -> Unit,
) {
    OutlinedTextField(username, onUsername, Modifier.fillMaxWidth(), label = { Text("Логін") }, singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Person, null) })
    OutlinedTextField(password, onPassword, Modifier.fillMaxWidth(), label = { Text("Пароль") }, singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Lock, null) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    Button(onClick = onLogin, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
        if (loading) CircularProgressIndicator(Modifier.width(18.dp), strokeWidth = 2.dp) else Text("Увійти")
    }
}

@Composable
private fun TestAccountsHint() {
    Text(
        "Тестові користувачі: " + MockUsers.all.joinToString(" · ") { "${it.username} / ${it.password} (${it.role.title})" },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun roleColor(role: Role?) = when (role) { Role.RESIDENT -> EcoGreen; Role.ENGINEER -> SkyBlue; Role.MANAGER -> SolarYellow; null -> ErrorRed }
private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

// ===================== Базовий рівень =====================

/** ПР11, базовий рівень: mocked-логін, токен зберігається у ViewModel. */
@Composable
fun Pr11Basic() {
    val vm: Pr11BasicViewModel = viewModel(key = "pr11-basic", factory = Pr11Factories.basic())
    val s by vm.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Вхід мешканця (mocked)", "Токен генерується локально і зберігається у ViewModel")
        if (s.token == null) {
            LoginFields(s.username, s.password, vm::onUsername, vm::onPassword, loading = false, onLogin = vm::login)
            TestAccountsHint()
        }
        s.message?.let { StatusBanner(it, if (s.isError) BannerKind.ERROR else BannerKind.OK) }
        s.token?.let { token ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Користувач: ${s.userName}", fontWeight = FontWeight.Bold)
                    Text("Тестовий токен:", style = MaterialTheme.typography.bodySmall)
                    Text(token, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = vm::logout) { Text("Вийти") }
                }
            }
        }
    }
}

// ===================== Середній рівень =====================

/** ПР11, середній рівень: JWT від сервера, DataStore, Interceptor, захищений ресурс і термін дії. */
@Composable
fun Pr11Medium() {
    val vm: Pr11MediumViewModel = viewModel(key = "pr11-medium", factory = Pr11Factories.medium(appContainer()))
    val token by vm.token.collectAsStateWithLifecycle()
    val claims by vm.claims.collectAsStateWithLifecycle()
    val s by vm.state.collectAsStateWithLifecycle()
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenHeader("Захищений доступ (JWT)", "Retrofit + AuthInterceptor + DataStore")
        val c = claims
        if (token == null || c == null) {
            LoginFields(username, password, { username = it }, { password = it }, s.loading) { vm.login(username, password) }
            TestAccountsHint()
        } else {
            TokenCard(token!!, c, s.now)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = vm::loadSecure) { Text("Захищені дані") }
                AssistChip(onClick = vm::requestWithoutToken, label = { Text("Запит без токена") })
            }
            AssistChip(onClick = vm::timeTravel, label = { Text("+20 хв (імітація плину часу)") })
        }
        if (s.loading && token != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        s.message?.let { StatusBanner(it, if (s.isError) BannerKind.ERROR else BannerKind.OK) }
        s.apartment?.let { ApartmentCard(it) }
        if (token != null) OutlinedButton(onClick = vm::logout) { Icon(Icons.AutoMirrored.Filled.Logout, null); Text("  Вийти") }
    }
}

/** Три частини JWT і термін дії. */
@Composable
private fun TokenCard(token: String, c: JwtClaims, now: Long) {
    val parts = Jwt.readableParts(token)
    val expired = c.isExpired(now)
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(c.name, fontWeight = FontWeight.Bold)
                Pill(c.role?.title ?: "?", roleColor(c.role))
            }
            Text("Дійсний до ${timeFmt.format(Date(c.expiresAt * 1000))}" + if (expired) " — ПРОСТРОЧЕНО" else " (ще ${c.secondsLeft(now) / 60} хв)",
                color = if (expired) ErrorRed else EcoGreen, style = MaterialTheme.typography.bodyMedium)
            parts?.let { (h, p, sig) ->
                Text("Header: $h", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
                Text("Payload: $p", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
                Text("Signature: ${sig.take(22)}…", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ApartmentCard(a: ApartmentDto) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Квартира №${a.number} · ${a.areaM2.fmt()} м² · ${a.residents} меш.", fontWeight = FontWeight.Bold)
            a.meter?.let { Text("Лічильник ${it.serial} (${it.type}): ${it.lastReading.fmt(0)} кВт·год") }
            a.monthly?.takeLast(3)?.forEach { Text("${it.month}: ${it.kwh.fmt()} кВт·год", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

// ===================== Просунутий рівень =====================

private fun Section.icon(): ImageVector = when (this) {
    Section.PROFILE -> Icons.Filled.Person
    Section.APARTMENT -> Icons.Filled.Home
    Section.DEVICES -> Icons.Filled.Build
    Section.REPORT -> Icons.Filled.AdminPanelSettings
}

/**
 * ПР11, просунутий рівень: інтерфейс залежить від ролі з токена. Меню (NavigationBar або
 * NavigationRail на планшеті) містить лише дозволені розділи; перевірка на сервері дублює її.
 */
@Composable
fun Pr11Advanced() {
    val vm: Pr11AdvancedViewModel = viewModel(key = "pr11-advanced", factory = Pr11Factories.advanced(appContainer()))
    val claims by vm.claims.collectAsStateWithLifecycle()
    val s by vm.state.collectAsStateWithLifecycle()
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    if (s.restoring) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(); Text("Перевірка збереженої сесії…")
        }
        return
    }
    val c = claims
    if (c == null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ScreenHeader("Кабінет ЖК «ЕкоДім»", "Оберіть тестового користувача або введіть дані")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MockUsers.all.forEach { u -> AssistChip(onClick = { username = u.username; password = u.password }, label = { Text(u.role.title) }) }
            }
            LoginFields(username, password, { username = it }, { password = it }, s.loading) { vm.login(username, password) }
            s.message?.let { StatusBanner(it, if (s.isError) BannerKind.ERROR else BannerKind.INFO) }
        }
        return
    }
    val sections = sectionsFor(c.role)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 600.dp) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail {
                    sections.forEach { sec -> NavigationRailItem(selected = s.section == sec, onClick = { vm.open(sec) }, icon = { Icon(sec.icon(), null) }, label = { Text(sec.title) }) }
                }
                CabinetContent(c, s, vm, Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                CabinetContent(c, s, vm, Modifier.weight(1f))
                NavigationBar {
                    sections.forEach { sec -> NavigationBarItem(selected = s.section == sec, onClick = { vm.open(sec) }, icon = { Icon(sec.icon(), null) }, label = { Text(sec.title) }) }
                }
            }
        }
    }
}

@Composable
private fun CabinetContent(c: JwtClaims, s: Pr11AdvancedState, vm: Pr11AdvancedViewModel, modifier: Modifier) {
    Column(modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(c.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Pill(c.role?.title ?: "?", roleColor(c.role))
            Text("", Modifier.weight(1f))
            IconButton(onClick = vm::logout) { Icon(Icons.AutoMirrored.Filled.Logout, "Вийти") }
        }
        if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        s.message?.let { StatusBanner(it, if (s.isError) BannerKind.ERROR else BannerKind.OK) }
        Column(Modifier.weight(1f)) {
            when (s.section) {
                Section.APARTMENT -> s.apartment?.let { ApartmentCard(it) }
                Section.DEVICES -> LazyColumn {
                    items(s.devices, key = { it.id }) { d ->
                        ListItem(headlineContent = { Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text("${d.category} · ${d.powerKw.fmt()} кВт · ${d.hoursPerDay.fmt(0)} год/добу") })
                        HorizontalDivider()
                    }
                }
                Section.REPORT -> s.report?.let { r ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Звіт по комплексу (лише MANAGER)", fontWeight = FontWeight.Bold)
                            Text("Квартир: ${r.apartments} · спожито за 6 міс: ${r.totalKwh.fmt(0)} кВт·год")
                            Text("Середнє на квартиру: ${r.avgKwh.fmt(0)} кВт·год")
                            Text("Найбільші споживачі:", style = MaterialTheme.typography.bodySmall)
                            r.topConsumers.forEach { Text("  кв. ${it.number} — ${it.kwh.fmt(0)} кВт·год", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                Section.PROFILE -> ProfileSecurity(c, vm)
            }
        }
    }
}

/** Профіль і перевірки безпеки: дані з токена, спроба доступу до чужого розділу, підробка токена. */
@Composable
private fun ProfileSecurity(c: JwtClaims, vm: Pr11AdvancedViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Логін: ${c.subject} · роль у токені: ${c.role?.name}" + (c.apartment?.let { " · кв. $it" } ?: ""))
        Text("Доступні розділи: " + sectionsFor(c.role).joinToString { it.title }, style = MaterialTheme.typography.bodySmall)
        Text("Перевірка захисту API:", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (c.role != Role.MANAGER) AssistChip(onClick = vm::probeAdminReport, label = { Text("Відкрити звіт ЖК") })
            AssistChip(onClick = vm::tamperToken, label = { Text("Підробити роль у токені") })
        }
    }
}
