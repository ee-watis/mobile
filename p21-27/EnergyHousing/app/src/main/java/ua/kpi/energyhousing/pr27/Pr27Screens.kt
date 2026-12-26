package ua.kpi.energyhousing.pr27

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.BuildConfig
import ua.kpi.energyhousing.core.monitor.formatBytes
import ua.kpi.energyhousing.data.release.BuildInspector
import ua.kpi.energyhousing.data.release.CheckResult
import ua.kpi.energyhousing.data.release.SelfCheck
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.Hint
import ua.kpi.energyhousing.ui.common.Panel
import ua.kpi.energyhousing.ui.common.ScreenColumn
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.appContainer
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed

@Composable
private fun Fact(name: String, value: String) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
    Text(name, Modifier.weight(.8f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
}

// ===================== Базовий рівень =====================

/** ПР27, базовий рівень: що саме встановлено на пристрої і яким ключем підписано. */
@Composable
fun Pr27Basic() {
    val ctx = LocalContext.current
    val f = remember { BuildInspector.facts(ctx) }
    ScreenColumn {
        ScreenHeader("Про збірку", "Дані встановленого пакета")
        Panel("Пакет") {
            Fact("Застосунок", f.appId); Fact("Версія", f.version); Fact("Варіант", f.variant)
            Fact("Розмір APK", formatBytes(f.apkBytes)); Fact("Пристрій", f.device)
        }
        StatusBanner(if (f.debuggable) "Налагоджувальна збірка: для публікації не підходить" else "Release-збірка: налагодження вимкнено", if (f.debuggable) BannerKind.WARN else BannerKind.OK)
        Panel("Сертифікат підпису (SHA-256)") {
            SelectionContainer { Text(f.certificate, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
            Hint("Оновлення встановиться лише тоді, коли його підписано тим самим ключем.")
        }
    }
}

// ===================== Середній рівень =====================

data class CheckState(val running: Boolean = false, val total: Int = 0, val results: List<CheckResult> = emptyList()) {
    val done get() = !running && results.isNotEmpty()
}

class SelfCheckViewModel(private val check: SelfCheck) : ViewModel() {
    private val _state = MutableStateFlow(CheckState(total = check.total))
    val state = _state.asStateFlow()

    fun start() {
        if (_state.value.running) return
        _state.update { CheckState(true, check.total) }
        viewModelScope.launch {
            check.run().collect { r -> _state.update { it.copy(results = it.results + r) } }
            _state.update { it.copy(running = false) }
        }
    }
}

@Composable
private fun checkVm(): SelfCheckViewModel {
    val ctx = LocalContext.current.applicationContext
    val c = appContainer()
    return viewModel(key = "pr27-check") { SelfCheckViewModel(SelfCheck(ctx, c)) }
}

@Composable
private fun Checks(s: CheckState, onStart: () -> Unit) {
    Button(onStart, Modifier.fillMaxWidth(), enabled = !s.running) { Text(if (s.done) "Перевірити ще раз" else "Запустити перевірку") }
    if (s.running) LinearProgressIndicator({ s.results.size.toFloat() / s.total }, Modifier.fillMaxWidth())
    if (s.done) {
        val bad = s.results.count { !it.ok }
        StatusBanner(if (bad == 0) "Усі перевірки пройдено: ${s.results.size} з ${s.total}" else "Не пройдено: $bad з ${s.total}", if (bad == 0) BannerKind.OK else BannerKind.ERROR)
    }
    if (s.results.isNotEmpty() || s.running) Panel("Результати") {
        s.results.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (r.ok) Icons.Filled.CheckCircle else Icons.Filled.Error, if (r.ok) "Пройдено" else "Помилка", tint = if (r.ok) EcoGreen else ErrorRed)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) { Text(r.name, style = MaterialTheme.typography.bodyMedium); Hint(r.detail) }
                Hint("${r.ms} мс")
            }
        }
        if (s.running) CircularProgressIndicator(Modifier.size(22.dp))
    }
}

/** ПР27, середній рівень: варіант збірки, R8 і перевірка функцій після оптимізації. */
@Composable
fun Pr27Medium() {
    val ctx = LocalContext.current
    val f = remember { BuildInspector.facts(ctx) }
    val vm = checkVm()
    val s by vm.state.collectAsStateWithLifecycle()
    ScreenColumn {
        ScreenHeader("Робота після оптимізації", "Перевірка функцій, які може зламати R8")
        Panel("Збірка") {
            Fact("Варіант", f.variant)
            Fact("Обфускація R8", if (f.minified) "увімкнена, класи перейменовано" else "вимкнена")
            Fact("Навчальні інструменти", if (BuildConfig.DEMO_TOOLS) "є (dev)" else "немає (prod)")
        }
        Checks(s, vm::start)
    }
}

// ===================== Просунутий рівень =====================

private data class Slide(val icon: ImageVector, val title: String, val text: String)

private val slides = listOf(
    Slide(Icons.Filled.Apartment, "ЕкоДім", "Застосунок для мешканців та інженерів енергоефективного житлового комплексу: споживання, генерація, обладнання."),
    Slide(Icons.AutoMirrored.Filled.ShowChart, "Енергія в реальному часі", "Перетоки між сонячною станцією, будинком, акумулятором і мережею. Кут панелі береться з акселерометра."),
    Slide(Icons.Filled.Folder, "Дані й документи", "Показання зберігаються у CSV та JSON, а фото, PDF і DOCX прикріплюються до конкретного об'єкта."),
    Slide(Icons.Filled.PictureAsPdf, "Звіти PDF", "Багатосторінковий звіт із графіками, таблицями та порадами, створений просто на телефоні."),
    Slide(Icons.Filled.Memory, "Надійність", "Модульна архітектура, автоматичні тести, підписана release-збірка з R8."),
)

/** ПР27, просунутий рівень: коротка презентація застосунку і перевірка ключових функцій перед демонстрацією. */
@Composable
fun Pr27Advanced() {
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    val vm = checkVm()
    val s by vm.state.collectAsStateWithLifecycle()
    ScreenColumn {
        ScreenHeader("Презентація застосунку", "Версія ${BuildConfig.VERSION_NAME}")
        Panel {
            HorizontalPager(pager) { i ->
                Column(Modifier.fillMaxWidth().heightIn(min = 230.dp).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(92.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(slides[i].icon, null, Modifier.size(50.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Text(slides[i].title, style = MaterialTheme.typography.headlineSmall)
                    Text(slides[i].text, style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    slides.indices.forEach { i ->
                        Box(Modifier.size(if (i == pager.currentPage) 12.dp else 8.dp).background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable { scope.launch { pager.animateScrollToPage(i) } })
                    }
                }
                TextButton({ scope.launch { pager.animateScrollToPage((pager.currentPage + 1) % slides.size) } }) { Icon(Icons.Filled.PlayArrow, null); Text("Далі") }
            }
        }
        Text("Готовність до демонстрації", style = MaterialTheme.typography.titleMedium)
        Checks(s, vm::start)
    }
}
