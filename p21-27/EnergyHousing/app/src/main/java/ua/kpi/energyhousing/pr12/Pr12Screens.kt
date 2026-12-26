package ua.kpi.energyhousing.pr12

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.net.error.ErrorEntry
import ua.kpi.energyhousing.core.net.mock.Fault
import ua.kpi.energyhousing.ui.common.AirplaneToggle
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.appContainer
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed

/** Поля «квартира + показання» і кнопка надсилання. */
@Composable
private fun ReadingFields(apartment: String, value: String, onApartment: (String) -> Unit, onValue: (String) -> Unit, loading: Boolean, onSubmit: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(apartment, onApartment, Modifier.weight(0.7f), label = { Text("Квартира") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(value, onValue, Modifier.weight(1.3f), label = { Text("Показання, кВт·год") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    }
    Button(onClick = onSubmit, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
        if (loading) CircularProgressIndicator(Modifier.width(18.dp), strokeWidth = 2.dp) else Text("Надіслати показання")
    }
}

/** Компактний список записів журналу помилок. */
@Composable
private fun JournalList(entries: List<ErrorEntry>) {
    if (entries.isEmpty()) Text("Журнал порожній", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    entries.forEach {
        Text(it.format(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
        HorizontalDivider()
    }
}

// ===================== Базовий рівень =====================

/** ПР12, базовий рівень: перевірка введення та інтернет-з'єднання перед запитом. */
@Composable
fun Pr12Basic() {
    val vm: Pr12BasicViewModel = viewModel(key = "pr12-basic", factory = Pr12Factories.basic(appContainer()))
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Подання показань лічильника", "POST /api/readings · перед запитом перевіряється мережа")
        AirplaneToggle()
        ReadingFields(s.apartment, s.value, vm::onApartment, vm::onValue, s.loading, vm::submit)
        s.error?.let { StatusBanner(it, BannerKind.ERROR) }
        s.result?.let {
            StatusBanner("Показання прийнято: ${it.previous} → ${it.current}, спожито ${it.consumed} кВт·год", BannerKind.OK)
        }
        Text("Підказка: попереднє показання кв. 42 видно в ПР10; менше значення поверне 422, повторне подання – 409.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ===================== Середній рівень =====================

/**
 * ПР12, середній рівень: усі помилки приходять з ViewModel як події.
 * Тимчасові – Snackbar з кнопкою «Повторити», помилки даних – діалогове вікно.
 */
@Composable
fun Pr12Medium() {
    val vm: Pr12MediumViewModel = viewModel(key = "pr12-medium", factory = Pr12Factories.medium(appContainer()))
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<UiEvent.Dialog?>(null) }

    // Збираємо одноразові події з каналу ViewModel
    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is UiEvent.Dialog -> dialog = e
                is UiEvent.Snackbar -> {
                    val r = snackbar.showSnackbar(e.message, actionLabel = if (e.canRetry) "Повторити" else null, duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) vm.submit()
                }
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ScreenHeader("Централізована обробка помилок", "Interceptor → журнал, CoroutineExceptionHandler → Snackbar / діалог")
            AirplaneToggle()
            ReadingFields(s.apartment, s.value, vm::onApartment, vm::onValue, s.loading, vm::submit)
            Text("Надіслати з імітацією збою сервера:", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = { vm.submitWith(Fault.Http(500)) }, label = { Text("500") })
                AssistChip(onClick = { vm.submitWith(Fault.Http(503)) }, label = { Text("503") })
                AssistChip(onClick = { vm.submitWith(Fault.Timeout) }, label = { Text("Таймаут") })
                AssistChip(onClick = { vm.submitWith(Fault.MalformedJson) }, label = { Text("Битий JSON") })
            }
            s.success?.let { StatusBanner(it, BannerKind.OK) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Журнал помилок (${s.journal.size})", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = vm::clearJournal) { Text("Очистити") }
            }
            JournalList(s.journal.take(8))
        }
    }
    dialog?.let { d ->
        AlertDialog(
            onDismissRequest = { dialog = null },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Зрозуміло") } },
            icon = { Icon(Icons.Filled.ErrorOutline, null, tint = ErrorRed) },
            title = { Text(d.title) },
            text = { Text(d.message) },
        )
    }
}

// ===================== Просунутий рівень =====================

/**
 * ПР12, просунутий рівень: retry з експоненційною затримкою, різні повідомлення для HTTP-кодів
 * і журнал у файлі. На широкому екрані форма і журнал розташовані поруч.
 */
@Composable
fun Pr12Advanced() {
    val vm: Pr12AdvancedViewModel = viewModel(key = "pr12-advanced", factory = Pr12Factories.advanced(appContainer()))
    val s by vm.state.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 600.dp) {
            Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { SubmitPanel(s, vm) }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { LogPanel(s, vm) }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SubmitPanel(s, vm)
                LogPanel(s, vm)
            }
        }
    }
}

@Composable
private fun ColumnScope.SubmitPanel(s: Pr12AdvancedState, vm: Pr12AdvancedViewModel) {
    ScreenHeader("Retry і журнал помилок", "3 спроби: пауза 0,5 с → 1 с; повторюються лише тимчасові збої")
    AirplaneToggle()
    ReadingFields(s.apartment, s.value, vm::onApartment, vm::onValue, s.loading, vm::submit)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AssistChip(onClick = { vm.submitWith(Fault.Http(503), 2) }, label = { Text("503 ×2") })
        AssistChip(onClick = { vm.submitWith(Fault.Timeout, 3) }, label = { Text("Таймаут ×3") })
        AssistChip(onClick = { vm.submitWith(Fault.Http(500)) }, label = { Text("500") })
        AssistChip(onClick = { vm.submitWith(Fault.Http(429)) }, label = { Text("429") })
        AssistChip(onClick = { vm.submitWith(Fault.Http(401, "Сесія недійсна")) }, label = { Text("401") })
    }
    if (s.attempts.isNotEmpty()) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Хронологія спроб", fontWeight = FontWeight.Bold)
                s.attempts.forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (a.ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline, null, tint = if (a.ok) EcoGreen else ErrorRed, modifier = Modifier.width(18.dp))
                        Text("  " + a.text, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    s.outcome?.let { StatusBanner(it, if (s.outcomeOk) BannerKind.OK else BannerKind.ERROR) }
    s.advice?.let { StatusBanner("Що робити: $it", BannerKind.INFO) }
}

@Composable
private fun LogPanel(s: Pr12AdvancedState, vm: Pr12AdvancedViewModel) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Файл журналу (${s.logSize} байт)", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                TextButton(onClick = vm::clearLog) { Text("Очистити") }
            }
            Text(s.logPath.substringAfter("files/").let { "files/$it" }, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
            JournalList(s.log)
        }
    }
}
