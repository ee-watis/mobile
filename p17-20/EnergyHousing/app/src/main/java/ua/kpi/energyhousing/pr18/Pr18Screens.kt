package ua.kpi.energyhousing.pr18

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkInfo
import ua.kpi.energyhousing.core.notify.Alert
import ua.kpi.energyhousing.core.notify.AlertStatus
import ua.kpi.energyhousing.core.notify.Importance
import ua.kpi.energyhousing.core.notify.NotificationCategory
import ua.kpi.energyhousing.core.notify.NotificationRecord
import ua.kpi.energyhousing.core.sensors.ThresholdStatus
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.appContainer
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.sensors.color
import ua.kpi.energyhousing.ui.sensors.icon
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

private fun NotificationCategory.color(): Color = when (this) {
    NotificationCategory.TEMPERATURE -> Color(0xFFE65100)
    NotificationCategory.VOLTAGE -> ErrorRed
    NotificationCategory.REMINDER -> SkyBlue
    NotificationCategory.SYSTEM -> Color(0xFF607D8B)
    NotificationCategory.PUSH -> EcoGreen
}

/**
 * Перевірка дозволу POST_NOTIFICATIONS (Android 13+). Якщо дозволу немає – плашка з кнопкою,
 * яка запускає системний діалог через rememberLauncherForActivityResult.
 */
@Composable
private fun NotificationPermissionBanner() {
    val notifier = appContainer().notifier
    var version by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { version++ }
    val allowed = remember(version) { notifier.canPost() }
    if (!allowed) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4D6))) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.NotificationsOff, null, tint = Color(0xFF8A6100))
                Text(" Немає дозволу на сповіщення – вони потраплять лише в журнал", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                if (Build.VERSION.SDK_INT >= 33) {
                    TextButton(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Дозволити") }
                }
            }
        }
    }
}

/**
 * Попередній перегляд сповіщення в стилі системної шторки – щоб у застосунку (і на скриншотах)
 * було видно, що саме показав NotificationManager: канал, заголовок, текст і кнопки дій.
 */
@Composable
fun NotificationPreview(r: NotificationRecord, actions: List<String> = emptyList()) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF3F1F6)),
        elevation = CardDefaults.cardElevation(3.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(18.dp).background(r.category.color(), CircleShape))
                Text("  ЕкоДім · ${r.category.title} · ${timeFmt.format(Date(r.timeMs))}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1)
                if (!r.delivered) Pill("не показано", ErrorRed)
            }
            Text(r.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            Text(r.text, style = MaterialTheme.typography.bodySmall, maxLines = 3)
            if (actions.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 4.dp)) {
                    actions.forEach { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
                }
            }
            r.note?.let { Text("($it)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline) }
        }
    }
}

// ===================== Базовий рівень =====================

/** ПР18, базовий рівень: сповіщення за кнопкою і за таймером. */
@Composable
fun Pr18Basic() {
    val vm: Pr18BasicViewModel = viewModel(key = "pr18-basic", factory = pr18Factory(::Pr18BasicViewModel))
    val s by vm.state.collectAsStateWithLifecycle()
    val last by vm.last.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Локальні сповіщення", "NotificationManager: заголовок, текст, іконка, канал «Нагадування»")
        NotificationPermissionBanner()
        OutlinedTextField(s.title, vm::onTitle, Modifier.fillMaxWidth(), label = { Text("Заголовок") }, singleLine = true)
        OutlinedTextField(s.text, vm::onText, Modifier.fillMaxWidth(), label = { Text("Текст сповіщення") }, minLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::showNow) { Text("Показати зараз") }
            if (s.countdown == null) OutlinedButton(onClick = { vm.startTimer(5) }) { Text("Таймер 5 с") }
            else OutlinedButton(onClick = vm::cancelTimer) { Text("Скасувати (${s.countdown} с)") }
        }
        s.countdown?.let { StatusBanner("Сповіщення з'явиться через $it с", BannerKind.INFO) }
        Text("Надіслано сповіщень: ${s.sent}", style = MaterialTheme.typography.bodyMedium)
        last?.let {
            Text("Останнє сповіщення (так воно виглядає у шторці):", style = MaterialTheme.typography.labelLarge)
            NotificationPreview(it)
        }
    }
}

// ===================== Середній рівень =====================

/** ПР18, середній рівень: канали з пріоритетом і звуком, планування серії, фільтр журналу. */
@Composable
fun Pr18Medium() {
    val vm: Pr18MediumViewModel = viewModel(key = "pr18-medium", factory = pr18Factory(::Pr18MediumViewModel))
    val enabled by vm.enabled.collectAsStateWithLifecycle()
    val journal by vm.journal.collectAsStateWithLifecycle()
    val planned by vm.planned.collectAsStateWithLifecycle()
    val filter by vm.journalFilter.collectAsStateWithLifecycle()
    var scheduled by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenHeader("Категорії та планування", "Notification Channels + WorkManager")
        NotificationPermissionBanner()
        Card {
            Column(Modifier.padding(vertical = 4.dp)) {
                NotificationCategory.entries.forEach { cat ->
                    val on = cat in enabled
                    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { vm.setEnabled(cat, it) }.padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.size(12.dp).background(cat.color(), CircleShape))
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(cat.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (cat.sound) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.outline)
                                Text(" важливість: ${cat.importance.title}", style = MaterialTheme.typography.labelSmall,
                                    color = if (cat.importance == Importance.HIGH) ErrorRed else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        TextButton(onClick = { vm.testCategory(cat) }, enabled = on) { Text("Тест") }
                        Switch(on, onCheckedChange = null)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { scheduled = vm.scheduleSeries() }) { Text("Запланувати серію") }
            OutlinedButton(onClick = vm::cancelAll) { Text("Скасувати") }
        }
        scheduled?.let { StatusBanner("У черзі WorkManager: $it сповіщ. (5, 10, 15, 20 с; лише увімкнені категорії)", BannerKind.INFO) }
        planned.forEach { p ->
            val (label, color) = when (p.state) {
                WorkInfo.State.ENQUEUED -> "очікує" to SkyBlue
                WorkInfo.State.RUNNING -> "виконується" to SkyBlue
                WorkInfo.State.SUCCEEDED -> "показано" to EcoGreen
                WorkInfo.State.CANCELLED -> "скасовано" to MaterialTheme.colorScheme.outline
                else -> p.state.name to ErrorRed
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("• ${p.title}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Pill(label, color)
            }
        }
        HorizontalDivider()
        Text("Журнал (${journal.size})", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(filter == null, onClick = { vm.setFilter(null) }, label = { Text("Усі") })
            NotificationCategory.entries.forEach { cat ->
                FilterChip(filter == cat, onClick = { vm.setFilter(cat) }, label = { Text(cat.title.substringBefore(' ').substringBefore(',')) })
            }
        }
        if (journal.isEmpty()) Text("Поки що порожньо", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        journal.take(6).forEach { NotificationPreview(it) }
    }
}

// ===================== Просунутий рівень =====================

/** ПР18, просунутий рівень: інтерактивні тривоги, синхронізовані зі шторкою, і push від ОСББ. */
@Composable
fun Pr18Advanced() {
    val vm: Pr18AdvancedViewModel = viewModel(key = "pr18-advanced", factory = pr18Factory(::Pr18AdvancedViewModel))
    val s by vm.state.collectAsStateWithLifecycle()
    val book by vm.alerts.collectAsStateWithLifecycle()
    val on by vm.alertsEnabled.collectAsStateWithLifecycle()
    val action by vm.lastAction.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        val sensorsPart: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = vm::setAlertsEnabled), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (on) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff, null, tint = if (on) EcoGreen else ErrorRed)
                Text(" Сповіщення про тривоги", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(on, onCheckedChange = null)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.monitored.forEach { t ->
                    val v = s.latest[t]?.value
                    val st = v?.let { vm.rules[t]?.status(it) } ?: ThresholdStatus.NORMAL
                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = if (st == ThresholdStatus.NORMAL) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFFDE7E7))) {
                        Column(Modifier.padding(6.dp)) {
                            Icon(t.icon(), null, tint = t.color(), modifier = Modifier.size(18.dp))
                            Text(v?.toDouble()?.fmt() ?: "—", fontWeight = FontWeight.Bold, color = if (st == ThresholdStatus.NORMAL) MaterialTheme.colorScheme.onSurface else ErrorRed)
                            Text(t.unit, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            action?.let { StatusBanner(it, BannerKind.INFO) }
        }
        val alertsPart: @Composable () -> Unit = {
            val list = book.alerts.values.sortedByDescending { it.raisedAtMs }
            Text("Тривоги (${book.active.size} активних)", style = MaterialTheme.typography.titleSmall)
            if (list.isEmpty()) Text("Поки що всі показники в нормі. Тривога з'явиться, щойно датчик вийде за поріг.", style = MaterialTheme.typography.bodySmall)
            list.forEach { AlertCard(it, onAck = { vm.acknowledge(it.id) }, onSnooze = { vm.snooze(it.id) }) }
        }
        val pushPart: @Composable () -> Unit = {
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Push від сервера ОСББ", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Button(onClick = vm::simulatePush) { Text("Імітувати push") }
            }
            s.pushError?.let { StatusBanner("Помилка розбору push: $it", BannerKind.ERROR) }
            s.pushJson?.let {
                Text(it.replace(",\"", ", \""), fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 12.sp,
                    modifier = Modifier.fillMaxWidth().background(Color(0xFFF5F5F5), RoundedCornerShape(8.dp)).padding(8.dp))
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScreenHeader("Центр тривог ЖК", "Інтерактивні сповіщення + актуальні дані датчиків")
                    NotificationPermissionBanner(); sensorsPart(); pushPart()
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { alertsPart() }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ScreenHeader("Центр тривог ЖК", "Інтерактивні сповіщення + актуальні дані датчиків")
                NotificationPermissionBanner(); sensorsPart(); alertsPart(); pushPart()
            }
        }
    }
}

@Composable
private fun AlertCard(a: Alert, onAck: () -> Unit, onSnooze: () -> Unit) {
    val active = a.status == AlertStatus.ACTIVE
    val color = when (a.status) {
        AlertStatus.ACTIVE -> ErrorRed
        AlertStatus.ACKNOWLEDGED -> EcoGreen
        AlertStatus.SNOOZED -> Color(0xFF8A6100)
        AlertStatus.RESOLVED -> MaterialTheme.colorScheme.outline
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = if (active) Color(0xFFFDE7E7) else MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(a.type.icon(), null, tint = a.type.color(), modifier = Modifier.size(20.dp))
                Text(" ${a.title}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Pill(a.status.title, color)
            }
            Text("#${a.id} · ${a.thresholdText} · з ${timeFmt.format(Date(a.raisedAtMs))}" + (a.acknowledgedVia?.let { " · дія: $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall)
            if (active) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onAck) { Text("Підтвердити") }
                    OutlinedButton(onClick = onSnooze) { Text("Відкласти") }
                }
            }
        }
    }
    Spacer(Modifier.width(1.dp))
}
