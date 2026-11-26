package ua.kpi.energyhousing.pr13

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.streams.EnergyBalance
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.MetricCard
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow

/** Горизонтальна смужка, пропорційна значенню (простий «графік» у рядку списку). */
@Composable
private fun ValueBar(value: Double, max: Double, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(8.dp).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))) {
        Box(Modifier.height(8.dp).fillMaxWidth((value / max).toFloat().coerceIn(0f, 1f)).background(color, RoundedCornerShape(4.dp)))
    }
}

// ===================== Базовий рівень =====================

/** ПР13, базовий рівень: холодний потік показань лічильника і його збір у UI. */
@Composable
fun Pr13Basic() {
    val vm: Pr13BasicViewModel = viewModel(key = "pr13-basic")
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Лічильник будинку (холодний Flow)", "Нове показання кожну секунду (5 хв модельного часу)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::start) { Text(if (s.runs == 0) "Почати збір" else "Зібрати знову") }
            OutlinedButton(onClick = vm::stop, enabled = s.collecting) { Text("Зупинити") }
        }
        Text("Отримано ${s.readings.size} з ${s.total}" + if (s.runs > 1) " · збір №${s.runs} почався з першого показання" else "", style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(progress = { s.readings.size / s.total.toFloat() }, modifier = Modifier.fillMaxWidth())
        s.readings.lastOrNull()?.let { r ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Поточна потужність (${r.label})", style = MaterialTheme.typography.bodyMedium)
                    Text("${r.kw?.fmt()} кВт", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (!s.collecting && s.readings.size == s.total) StatusBanner("Потік завершився: усі ${s.total} показань отримано", BannerKind.OK)
        LazyColumn(Modifier.weight(1f)) {
            items(s.readings.reversed(), key = { it.tick }) { r ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.label, Modifier.width(72.dp), style = MaterialTheme.typography.bodySmall)
                    ValueBar(r.kw ?: 0.0, 70.0, SkyBlue, Modifier.weight(1f))
                    Text(" ${r.kw?.fmt()} кВт", Modifier.width(80.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// ===================== Середній рівень =====================

/** ПР13, середній рівень: filter/map/debounce, catch і стан у ViewModel. */
@Composable
fun Pr13Medium() {
    val vm: Pr13MediumViewModel = viewModel(key = "pr13-medium")
    val s by vm.state.collectAsStateWithLifecycle()
    val text by vm.thresholdText.collectAsStateWithLifecycle()
    val threshold by vm.threshold.collectAsStateWithLifecycle()
    val fail by vm.simulateFailure.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenHeader("Обробка потоку лічильника", "filter → map → catch; поріг через debounce(500 мс)")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, vm::onThreshold, Modifier.weight(1f), label = { Text("Поріг тривоги, кВт") }, singleLine = true)
            Button(onClick = vm::start) { Text("Старт") }
        }
        Row(Modifier.fillMaxWidth().toggleable(fail, role = Role.Switch, onValueChange = vm::setSimulateFailure), verticalAlignment = Alignment.CenterVertically) {
            Text("Імітувати збій датчика на 9-му показанні", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = fail, onCheckedChange = null)
        }
        val over = s.points.count { it.kw > threshold }
        Text("Отримано: ${s.received} · відкинуто (null, від'ємні): ${s.dropped} · оброблено: ${s.points.size} · вище порогу: $over",
            style = MaterialTheme.typography.bodySmall)
        Text("Разом: ${s.points.sumOf { it.kwh }.fmt(2)} кВт·год · ${s.points.sumOf { it.costUah }.fmt(2)} грн", fontWeight = FontWeight.Bold)
        if (s.running) LinearProgressIndicator(Modifier.fillMaxWidth())
        s.error?.let { StatusBanner("Збій потоку: $it. Отримані дані збережено.", BannerKind.ERROR) }
        if (s.finished) StatusBanner("Збір завершено без помилок", BannerKind.OK)
        LazyColumn(Modifier.weight(1f)) {
            items(s.points.reversed(), key = { it.tick }) { p ->
                val alarm = p.kw > threshold
                ListItem(
                    headlineContent = { Text("t+${p.tick * 5} хв: ${p.kw.fmt()} кВт", color = if (alarm) ErrorRed else MaterialTheme.colorScheme.onSurface, fontWeight = if (alarm) FontWeight.Bold else null) },
                    supportingContent = { Text("${p.kwh.fmt(2)} кВт·год за 5 хв · ${p.costUah.fmt(2)} грн" + if (alarm) " · перевищення порогу" else "") },
                )
                HorizontalDivider()
            }
        }
    }
}

// ===================== Просунутий рівень =====================

/** ПР13, просунутий рівень: гарячий потік, combine/zip, scan і retryWhen. */
@Composable
fun Pr13Advanced() {
    val vm: Pr13AdvancedViewModel = viewModel(key = "pr13-advanced")
    val s by vm.state.collectAsStateWithLifecycle()
    val balance by vm.balance.collectAsStateWithLifecycle()
    val deviation by vm.deviation.collectAsStateWithLifecycle()
    val subscribers by vm.subscribers.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Енергобаланс у реальному часі", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Pill("підписників: $subscribers", SkyBlue)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::toggleRunning) { Text(if (s.running) "Пауза" else "Продовжити") }
            AssistChip(onClick = vm::injectFailure, label = { Text("Збій датчика ТП-1") })
        }
        balance?.let { b ->
            val time = "%02d:%02d".format((b.tick % 48) * 30 / 60, (b.tick % 48) * 30 % 60) // тік = 30 хв модельної доби
            Text("Модельний час $time · гарячий потік ${if (s.running) "генерує" else "на паузі"}", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("СЕС", "${b.solarKw.fmt()} кВт", Icons.Filled.WbSunny, SolarYellow, Modifier.weight(1f))
                MetricCard("Споживання", "${b.consumptionKw.fmt()} кВт", Icons.Filled.Home, SkyBlue, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("Накопичувач", "${b.batterySoc.fmt()} % (${if (b.batteryKw >= 0) "+" else ""}${b.batteryKw.fmt()})", Icons.Filled.BatteryChargingFull, EcoGreen, Modifier.weight(1f))
                MetricCard(if (b.exporting) "Віддача в мережу" else "З мережі", "${kotlin.math.abs(b.gridKw).fmt()} кВт", Icons.Filled.ElectricalServices, if (b.exporting) EcoGreen else ErrorRed, Modifier.weight(1f))
            }
        }
        deviation?.let { Text("Відхилення прогнозу СЕС від факту (zip): ${it.fmt()} %", style = MaterialTheme.typography.bodyMedium) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp)) {
                Text("Останні ${s.history.size} тіків: СЕС (жовтий), споживання (синій), заряд % (зелений)", style = MaterialTheme.typography.bodySmall)
                BalanceChart(s.history, Modifier.fillMaxWidth().height(140.dp))
            }
        }
        if (s.retries.isNotEmpty()) StatusBanner("Автовідновлення (retryWhen): " + s.retries.joinToString("; "), BannerKind.WARN)
    }
}

/** Простий лінійний графік на Canvas для трьох рядів історії. */
@Composable
private fun BalanceChart(history: List<EnergyBalance>, modifier: Modifier) {
    Canvas(modifier) {
        if (history.size < 2) return@Canvas
        val maxKw = 120.0
        fun line(values: List<Double>, max: Double, color: Color) {
            val path = Path()
            values.forEachIndexed { i, v ->
                val x = size.width * i / 23f
                val y = size.height * (1 - (v / max).toFloat().coerceIn(0f, 1f))
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = 4f))
        }
        drawLine(Color.LightGray, Offset(0f, size.height), Offset(size.width, size.height))
        line(history.map { it.solarKw }, maxKw, SolarYellow)
        line(history.map { it.consumptionKw }, maxKw, SkyBlue)
        line(history.map { it.batterySoc }, 100.0, EcoGreen)
    }
}
