package ua.kpi.energyhousing.pr17

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LightbulbCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.sensors.SensorRow
import ua.kpi.energyhousing.core.sensors.SensorSort
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.core.sensors.ThresholdStatus
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.sensors.OriginBadge
import ua.kpi.energyhousing.ui.sensors.Sparkline
import ua.kpi.energyhousing.ui.sensors.color
import ua.kpi.energyhousing.ui.sensors.icon
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun Float.f(d: Int = 1) = this.toDouble().fmt(d)

private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

// ===================== Базовий рівень =====================

/** ПР17, базовий рівень: датчик освітленості й керування світлом сходової клітини. */
@Composable
fun Pr17Basic() {
    val vm: Pr17BasicViewModel = viewModel(key = "pr17-basic", factory = pr17Factory(::Pr17BasicViewModel))
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Датчик освітленості під'їзду", "Sensor.TYPE_LIGHT → Flow → StateFlow → Compose, оновлення кожні 0,5 с")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OriginBadge(s.origin)
            Pill(if (s.running) "отримання даних" else "на паузі", if (s.running) EcoGreen else ErrorRed)
        }
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = if (s.lampsOn) Color(0xFF263238) else Color(0xFFFFF8E1))) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (s.lampsOn) Icons.Filled.Lightbulb else Icons.Filled.LightbulbCircle, null,
                    tint = if (s.lampsOn) SolarYellow else Color(0xFF8D6E63), modifier = Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("${s.current?.f() ?: "—"} лк", style = MaterialTheme.typography.headlineLarge,
                        color = if (s.lampsOn) Color.White else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text(if (s.lampsOn) "Темно (< ${LightState.LAMP_ON_LUX.toInt()} лк): світильники сходової клітини УВІМКНЕНО" else "Достатньо денного світла: світильники вимкнено, економія",
                        color = if (s.lampsOn) Color.White else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text("Мін ${s.min?.f() ?: "—"} · макс ${s.max?.f() ?: "—"} лк · отримано ${s.received} · відкинуто ${s.rejected}", style = MaterialTheme.typography.bodySmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp)) {
                Text("Останні ${s.history.size} показань (пунктир – поріг увімкнення світла)", style = MaterialTheme.typography.bodySmall)
                Sparkline(s.history, SolarYellow, 0f, SensorType.LIGHT.chartMax, Modifier.fillMaxWidth().height(110.dp),
                    thresholds = listOf(LightState.LAMP_ON_LUX), capacity = LightState.CAPACITY)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::toggle) { Text(if (s.running) "Пауза" else "Продовжити") }
            OutlinedButton(onClick = vm::injectInvalid) { Text("Надіслати хибне значення") }
        }
        s.lastError?.let { StatusBanner("Показання відкинуто: $it", BannerKind.WARN) }
        LazyColumn(Modifier.weight(1f)) {
            items(s.history.takeLast(12).reversed()) { v ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${v.f()} лк", Modifier.width(90.dp), style = MaterialTheme.typography.bodySmall)
                    Box(Modifier.height(8.dp).weight(1f).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))) {
                        Box(Modifier.height(8.dp).fillMaxWidth((v / SensorType.LIGHT.chartMax).coerceIn(0f, 1f))
                            .background(if (v < LightState.LAMP_ON_LUX) SkyBlue else SolarYellow, RoundedCornerShape(4.dp)))
                    }
                }
            }
        }
    }
}

// ===================== Середній рівень =====================

/** ПР17, середній рівень: картки кількох датчиків з динамічним оновленням. */
@Composable
fun Pr17Medium() {
    val vm: Pr17MediumViewModel = viewModel(key = "pr17-medium", factory = pr17Factory(::Pr17MediumViewModel))
    val cards by vm.cards.collectAsStateWithLifecycle()
    val power by vm.powerKw.collectAsStateWithLifecycle()
    val smoothing by vm.smoothing.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenHeader("Датчики телефону і ВРП будинку", "Сім датчиків одночасно, кожен у своїй корутині")
        Row(Modifier.fillMaxWidth().toggleable(smoothing, role = Role.Switch, onValueChange = vm::setSmoothing), verticalAlignment = Alignment.CenterVertically) {
            Text("Згладжування (фільтр нижніх частот, α = 0,35)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(smoothing, onCheckedChange = null)
        }
        power?.let { Text("Потужність вводу P = 3·U·I·cos φ = ${it.f()} кВт", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
        LazyVerticalGrid(GridCells.Adaptive(170.dp), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.types, key = { it.name }) { t -> SensorCard(cards.getValue(t)) }
        }
    }
}

@Composable
private fun SensorCard(c: SensorCardState) {
    val t = c.type
    Card(Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(t.icon(), null, tint = t.color(), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text(t.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            }
            val main = c.value?.let { "${it.f(if (t.chartMax < 20) 2 else 1)} ${t.unit}" } ?: "—"
            Text(main, style = MaterialTheme.typography.titleLarge, color = t.color(), fontWeight = FontWeight.Bold)
            if (t.axes == 3 && c.values.size == 3) {
                Text("x ${c.values[0].f(2)} · y ${c.values[1].f(2)} · z ${c.values[2].f(2)}", style = MaterialTheme.typography.bodySmall)
            }
            Sparkline(c.history, t.color(), 0f, t.chartMax, Modifier.fillMaxWidth().height(40.dp), capacity = 30)
            Text(t.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
            OriginBadge(c.origin, t.virtual)
            Text("оновлень: ${c.updates}", style = MaterialTheme.typography.labelSmall)
        }
    }
}

// ===================== Просунутий рівень =====================

/** ПР17, просунутий рівень: панель моніторингу з вибором датчиків, порогами, фільтрами й сортуванням. */
@Composable
fun Pr17Advanced() {
    val vm: Pr17AdvancedViewModel = viewModel(key = "pr17-advanced", factory = pr17Factory(::Pr17AdvancedViewModel))
    val s by vm.state.collectAsStateWithLifecycle()
    val table by vm.table.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        if (wide) {
            Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PanelControls(s, vm)
                    LiveTiles(s)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TableControls(s, vm)
                    ReadingsTable(table, Modifier.weight(1f))
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                PanelControls(s, vm)
                LiveTiles(s, compact = true)
                TableControls(s, vm)
                ReadingsTable(table, Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PanelControls(s: Pr17AdvancedState, vm: Pr17AdvancedViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Панель моніторингу", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        OutlinedButton(onClick = vm::togglePause) { Text(if (s.paused) "Продовжити" else "Пауза") }
    }
    Text("Датчики на панелі:", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SensorType.entries.forEach { t ->
            FilterChip(selected = t in s.selected, onClick = { vm.toggleSensor(t) }, label = { Text(t.title) },
                leadingIcon = { Icon(t.icon(), null, Modifier.size(16.dp), tint = t.color()) })
        }
    }
    ThresholdEditor(s, vm)
}

/** Редактор порогів: вибір датчика і двосторонній повзунок min/max. */
@Composable
private fun ThresholdEditor(s: Pr17AdvancedState, vm: Pr17AdvancedViewModel) {
    val t = s.editing
    val rule = s.thresholds[t]
    val lo = t.min.coerceAtLeast(0f)
    val hi = t.chartMax
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Пороги:", style = MaterialTheme.typography.labelLarge)
                s.selected.sortedBy { it.ordinal }.forEach { x ->
                    FilterChip(selected = x == t, onClick = { vm.edit(x) }, label = { Text(x.title.substringBefore(' ')) })
                }
            }
            Text("${t.title}: від ${rule?.min?.f() ?: "—"} до ${rule?.max?.f() ?: "—"} ${t.unit}", style = MaterialTheme.typography.bodyMedium)
            RangeSlider(
                value = (rule?.min ?: lo).coerceIn(lo, hi)..(rule?.max ?: hi).coerceIn(lo, hi),
                onValueChange = { r -> vm.setThreshold(t, r.start.takeIf { it > lo }, r.endInclusive.takeIf { it < hi }) },
                valueRange = lo..hi,
                modifier = Modifier.height(32.dp),
            )
        }
    }
}

@Composable
private fun LiveTiles(s: Pr17AdvancedState, compact: Boolean = false) {
    val shown = s.selected.sortedBy { it.ordinal }
    if (shown.isEmpty()) { StatusBanner("Оберіть хоча б один датчик", BannerKind.INFO); return }
    val rows = shown.chunked(if (compact) 2 else 2)
    rows.forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { t ->
                val last = s.latest[t]
                val status = last?.status ?: ThresholdStatus.NORMAL
                val bg = if (status == ThresholdStatus.NORMAL) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFFDE7E7)
                Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = bg)) {
                    Column(Modifier.padding(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(t.icon(), null, tint = t.color(), modifier = Modifier.size(16.dp))
                            Text(" ${t.title}", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        Text("${last?.sample?.value?.f() ?: "—"} ${t.unit}", fontWeight = FontWeight.Bold,
                            color = if (status == ThresholdStatus.NORMAL) MaterialTheme.colorScheme.onSurface else ErrorRed)
                        val rule = s.thresholds[t]
                        Sparkline(s.history[t].orEmpty(), t.color(), 0f, t.chartMax, Modifier.fillMaxWidth().height(if (compact) 26.dp else 44.dp),
                            thresholds = listOfNotNull(rule?.min, rule?.max), capacity = 30)
                        Text("${status.title} · перевищень: ${s.alertsCount[t] ?: 0}", style = MaterialTheme.typography.labelSmall,
                            color = if (status == ThresholdStatus.NORMAL) EcoGreen else ErrorRed)
                    }
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TableControls(s: Pr17AdvancedState, vm: Pr17AdvancedViewModel) {
    val filterType = s.query.types.singleOrNull()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SensorSort.entries.forEach { o -> FilterChip(selected = s.query.sort == o, onClick = { vm.setSort(o) }, label = { Text(o.title) }) }
        FilterChip(selected = s.query.onlyAlerts, onClick = { vm.setOnlyAlerts(!s.query.onlyAlerts) }, label = { Text("Лише перевищення") })
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = filterType == null, onClick = { vm.setTypeFilter(null) }, label = { Text("Усі типи") })
        s.selected.sortedBy { it.ordinal }.forEach { t ->
            FilterChip(selected = filterType == t, onClick = { vm.setTypeFilter(t) }, label = { Text("Тип: ${t.title.substringBefore(' ')}") })
        }
        FilterChip(selected = s.query.minValue != null, onClick = {
            if (s.query.minValue == null) vm.setRange(200f, null) else vm.setRange(null, null)
        }, label = { Text("Значення ≥ 200") })
    }
}

@Composable
private fun ReadingsTable(rows: List<SensorRow>, modifier: Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text("Час", Modifier.width(70.dp), style = MaterialTheme.typography.labelMedium)
                Text("Датчик", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Text("Значення", Modifier.width(96.dp), style = MaterialTheme.typography.labelMedium)
                Text("Статус", Modifier.width(92.dp), style = MaterialTheme.typography.labelMedium)
            }
            Text("Рядків: ${rows.size}", Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelSmall)
            LazyColumn {
                items(rows.take(60)) { r ->
                    val alarm = r.status != ThresholdStatus.NORMAL
                    Row(Modifier.fillMaxWidth().clickable { }.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(timeFmt.format(Date(r.sample.timestampMs)), Modifier.width(70.dp), style = MaterialTheme.typography.bodySmall)
                        Text(r.sample.type.title, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        Text("${r.sample.value.f()} ${r.sample.type.unit}", Modifier.width(96.dp), style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (alarm) FontWeight.Bold else null)
                        Text(r.status.title, Modifier.width(92.dp), style = MaterialTheme.typography.bodySmall, color = if (alarm) ErrorRed else EcoGreen)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
