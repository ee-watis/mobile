package ua.kpi.energyhousing.pr19

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.compose.cartesian.VicoZoomState
import com.patrykandpatrick.vico.core.cartesian.Zoom
import com.patrykandpatrick.vico.core.common.Position
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.core.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.core.cartesian.decoration.HorizontalLine
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import ua.kpi.energyhousing.core.charts.ChartInterval
import ua.kpi.energyhousing.core.charts.ChartPoint
import ua.kpi.energyhousing.core.charts.ZoneUsage
import ua.kpi.energyhousing.core.charts.nearestIndex
import ua.kpi.energyhousing.core.charts.niceStep
import ua.kpi.energyhousing.ui.common.MetricCard
import ua.kpi.energyhousing.ui.common.Pill
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow

// ===================== Базовий рівень =====================

/**
 * Лінійний графік бібліотеки Vico. Модель (CartesianChartModel) будується з поточного списку точок;
 * коли StateFlow віддає новий список, remember(points) створює нову модель і графік перемальовується.
 * Маркер (DefaultCartesianMarker) показує значення при натисканні на точку.
 */
@Composable
private fun LineChartVico(points: List<ChartPoint>, modifier: Modifier) {
    val model = remember(points) { CartesianChartModel(LineCartesianLayerModel.build { series(points.map { it.value }) }) }
    val labels = remember(points) { CartesianValueFormatter { _, x, _ -> points.getOrNull(x.toInt())?.label ?: "" } }
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberLineCartesianLayer(
                LineCartesianLayer.LineProvider.series(
                    LineCartesianLayer.rememberLine(fill = LineCartesianLayer.LineFill.single(fill(SkyBlue))),
                ),
            ),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = labels, itemPlacer = remember { HorizontalAxis.ItemPlacer.aligned(spacing = { 3 }) }),
            marker = rememberDefaultCartesianMarker(label = rememberTextComponent(color = Color.Black, textSize = 11.sp)),
        ),
        model = model,
        modifier = modifier,
        // Zoom.Content – весь набір даних уміщується в ширину; жест «щипок» масштабує графік
        zoomState = remember { VicoZoomState(true, Zoom.Content, Zoom.Content, Zoom.fixed(4f)) },
    )
}

/** ПР19, базовий рівень: лінійний графік енергоспоживання за добу (Vico). */
@Composable
fun Pr19Basic() {
    val vm: Pr19BasicViewModel = viewModel(key = "pr19-basic")
    val s by vm.state.collectAsStateWithLifecycle()
    val st = s.stats
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader("Енергоспоживання ЖК за добу", "Лінійний графік Vico: X – година, Y – кВт·год")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::toggleLive) { Text(if (s.live) "Зупинити" else "Наживо") }
            if (s.live) Pill("нових годин: ${s.hourShift}", EcoGreen)
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(8.dp)) {
                Text("кВт·год за годину", style = MaterialTheme.typography.labelSmall)
                LineChartVico(s.points, Modifier.fillMaxWidth().height(240.dp))
                Text("Година доби (останні 24 год)", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
        Text("Разом ${st.total.fmt()} кВт·год · середнє ${st.average.fmt()} · пік ${st.peak.fmt()} о ${s.points[st.peakIndex].label}:00 · мінімум ${st.min.fmt()} о ${s.points[st.minIndex].label}:00",
            style = MaterialTheme.typography.bodyMedium)
        Text("Підказка: натисніть на графік, щоб побачити значення точки.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}

// ===================== Середній рівень =====================

/**
 * Власна стовпчикова діаграма на Canvas з групованими стовпчиками (поточний і попередній місяць).
 * Дотик (detectTapGestures) визначає стовпчик через nearestIndex() і показує підказку-«бульбашку»
 * просто на діаграмі. Висота стовпчиків анімується (animateFloatAsState) при зміні даних.
 */
@Composable
private fun ZoneBarChart(zones: List<ZoneUsage>, selected: Int?, showPrevious: Boolean, onSelect: (Int?) -> Unit, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val grow by animateFloatAsState(1f, tween(600), label = "grow")
    val max = zones.maxOf { maxOf(it.kwh, it.previousKwh) }
    val step = niceStep(max, 4)
    val top = kotlin.math.ceil(max / step) * step
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.testTag("zoneChart").pointerInput(zones) {
        detectTapGestures { pos ->
            val left = 44.dp.toPx()
            onSelect(if (pos.x < left) null else nearestIndex(pos.x - left, size.width - left, zones.size))
        }
    }) {
        val left = 44.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        val w = size.width - left
        val topPad = 16.dp.toPx() // місце над верхньою лінією сітки
        fun y(v: Double) = (bottom - (v / top * (bottom - topPad) * grow)).toFloat()
        // Сітка і підписи осі Y
        var v = 0.0
        while (v <= top + 1) {
            drawLine(gridColor, Offset(left, y(v)), Offset(size.width, y(v)))
            drawText(measurer, "${(v / 1000).fmt(0)}k", Offset(0f, y(v) - 7.dp.toPx()), TextStyle(fontSize = 10.sp, color = labelColor))
            v += step
        }
        val slot = w / zones.size
        val barW = slot * (if (showPrevious) 0.34f else 0.6f)
        zones.forEachIndexed { i, z ->
            val x0 = left + slot * i + (slot - barW * (if (showPrevious) 2 else 1)) / 2
            val sel = selected == i
            if (showPrevious) {
                drawRoundRect(Color(0xFFB0BEC5), Offset(x0, y(z.previousKwh)), Size(barW, bottom - y(z.previousKwh)), CornerRadius(4f))
            }
            val bx = if (showPrevious) x0 + barW else x0
            drawRoundRect(if (sel) SolarYellow else EcoGreen, Offset(bx, y(z.kwh)), Size(barW, bottom - y(z.kwh)), CornerRadius(4f))
            drawText(measurer, z.short, Offset(left + slot * i + 2, bottom + 2.dp.toPx()), TextStyle(fontSize = 10.sp, color = labelColor))
        }
        selected?.let { i -> drawTooltip(measurer, zones[i], zones.sumOf { it.kwh }, left + slot * i + slot / 2, y(zones[i].kwh)) }
    }
}

/** Підказка над стовпчиком: назва зони, значення, частка і зміна до попереднього місяця. */
private fun DrawScope.drawTooltip(measurer: TextMeasurer, z: ZoneUsage, total: Double, cx: Float, top: Float) {
    val change = z.changePct
    val text = "${z.zone}\n${z.kwh.fmt(0)} кВт·год (${(z.kwh / total * 100).fmt()} %)\n" +
        "${if (change >= 0) "▲" else "▼"} ${kotlin.math.abs(change).fmt()} % до попер. місяця\n${z.note}"
    val layout = measurer.measure(text, TextStyle(fontSize = 11.sp, color = Color.White))
    val pad = 8.dp.toPx()
    val bw = layout.size.width + pad * 2
    val bh = layout.size.height + pad * 2
    val x = (cx - bw / 2).coerceIn(0f, size.width - bw)
    val y = (top - bh - 6.dp.toPx()).coerceAtLeast(0f)
    drawRoundRect(Color(0xE6263238), Offset(x, y), Size(bw, bh), CornerRadius(12f))
    drawText(layout, topLeft = Offset(x + pad, y + pad))
}

/** ПР19, середній рівень: порівняння зон споживання з підказками. */
@Composable
fun Pr19Medium() {
    val vm: Pr19MediumViewModel = viewModel(key = "pr19-medium")
    val s by vm.state.collectAsStateWithLifecycle()
    val zones = s.sorted
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenHeader("Споживання за зонами, грудень", "Стовпчикова діаграма: натисніть на стовпчик для підказки")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(s.showPrevious, onClick = vm::togglePrevious, label = { Text("Порівняти з листопадом") })
            ZoneSort.entries.forEach { o -> FilterChip(s.sort == o, onClick = { vm.setSort(o) }, label = { Text(o.title) }) }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(10.dp).background(EcoGreen))
                    Text(" грудень  ", style = MaterialTheme.typography.labelSmall)
                    if (s.showPrevious) { Spacer(Modifier.size(10.dp).background(Color(0xFFB0BEC5))); Text(" листопад", style = MaterialTheme.typography.labelSmall) }
                }
                ZoneBarChart(zones, s.selected, s.showPrevious, vm::select, Modifier.fillMaxWidth().height(300.dp))
            }
        }
        Text("Разом ${s.total.fmt(0)} кВт·год · ${(s.total * TARIFF_UAH).fmt(0)} грн", fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            zones.forEachIndexed { i, z -> FilterChip(s.selected == i, onClick = { vm.select(i) }, label = { Text(z.short) }) }
        }
        s.selected?.let { i ->
            val z = zones[i]
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text(z.zone, style = MaterialTheme.typography.titleSmall)
                    Text("${z.kwh.fmt(0)} кВт·год · ${(z.kwh * TARIFF_UAH).fmt(0)} грн · було ${z.previousKwh.fmt(0)}", style = MaterialTheme.typography.bodySmall)
                    Text(if (z.changePct >= 0) "Зростання на ${z.changePct.fmt()} %" else "Економія ${(-z.changePct).fmt()} %",
                        color = if (z.changePct >= 0) ErrorRed else EcoGreen, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

// ===================== Просунутий рівень =====================

/**
 * Комбінований графік Vico: стовпчики (споживання) і лінія (ковзне середнє) для одного набору даних
 * + горизонтальні лінії середнього та пікового значення (HorizontalLine decorations).
 */
@Composable
private fun CombinedChart(d: Pr19ChartData, s: Pr19AdvancedState, modifier: Modifier) {
    val values = d.visible.map { it.value }
    val model = remember(d, s.showTrend) {
        val layers = buildList {
            add(ColumnCartesianLayerModel.build { series(values) })
            if (s.showTrend) add(LineCartesianLayerModel.build { series(d.trend) })
        }
        CartesianChartModel(layers)
    }
    val labels = remember(d) { CartesianValueFormatter { _, x, _ -> d.visible.getOrNull(x.toInt())?.label ?: "" } }
    val avgLine = HorizontalLine(
        y = { d.visibleStats.average },
        line = rememberLineComponent(fill(SkyBlue), thickness = 2.dp),
        labelComponent = rememberTextComponent(color = SkyBlue, textSize = 10.sp),
        label = { "середнє ${d.visibleStats.average.fmt(0)}" },
        horizontalLabelPosition = Position.Horizontal.End,
        verticalLabelPosition = Position.Vertical.Bottom,
    )
    val peakLine = HorizontalLine(
        y = { d.visibleStats.peak },
        line = rememberLineComponent(fill(ErrorRed), thickness = 2.dp),
        labelComponent = rememberTextComponent(color = ErrorRed, textSize = 10.sp),
        label = { "пік ${d.visibleStats.peak.fmt(0)}" },
        horizontalLabelPosition = Position.Horizontal.End,
        verticalLabelPosition = Position.Vertical.Top,
    )
    val decorations = buildList { if (s.showAverage) add(avgLine); if (s.showPeak) add(peakLine) }
    val columnLayer = rememberColumnCartesianLayer(
        ColumnCartesianLayer.ColumnProvider.series(rememberLineComponent(fill(EcoGreen), thickness = if (d.visible.size > 12) 7.dp else 16.dp)),
    )
    val lineLayer = rememberLineCartesianLayer(
        LineCartesianLayer.LineProvider.series(LineCartesianLayer.rememberLine(fill = LineCartesianLayer.LineFill.single(fill(SolarYellow)))),
    )
    val layers = if (s.showTrend) arrayOf(columnLayer, lineLayer) else arrayOf(columnLayer)
    CartesianChartHost(
        chart = rememberCartesianChart(
            *layers,
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = labels,
                itemPlacer = remember(d.visible.size) { HorizontalAxis.ItemPlacer.aligned(spacing = { if (d.visible.size > 12) 3 else 1 }) }),
            marker = rememberDefaultCartesianMarker(label = rememberTextComponent(color = Color.Black, textSize = 11.sp)),
            decorations = decorations,
        ),
        model = model,
        modifier = modifier,
        // Zoom.Content – весь набір даних уміщується в ширину; жест «щипок» масштабує графік
        zoomState = remember { VicoZoomState(true, Zoom.Content, Zoom.Content, Zoom.fixed(4f)) },
    )
}

/** ПР19, просунутий рівень: інтервали, масштаб, додаткові показники. */
@Composable
fun Pr19Advanced() {
    val vm: Pr19AdvancedViewModel = viewModel(key = "pr19-advanced")
    val s by vm.state.collectAsStateWithLifecycle()
    val d by vm.chart.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        val controls: @Composable () -> Unit = {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ChartInterval.entries.forEachIndexed { i, it ->
                    SegmentedButton(selected = s.interval == it, onClick = { vm.setInterval(it) }, shape = SegmentedButtonDefaults.itemShape(i, 3), label = { Text(it.title) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = vm::zoomOut, enabled = s.zoom > 1) { Text("−") }
                Text("Масштаб ×${s.zoom}", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = vm::zoomIn, enabled = s.zoom < 4) { Text("+") }
                OutlinedButton(onClick = { vm.scroll(-1) }, enabled = d.range.first > 0) { Text("◀") }
                OutlinedButton(onClick = { vm.scroll(1) }, enabled = d.range.last < d.all.size - 1) { Text("▶") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(s.showTrend, onClick = vm::toggleTrend, label = { Text("Лінія тренду") })
                FilterChip(s.showAverage, onClick = vm::toggleAverage, label = { Text("Середнє") })
                FilterChip(s.showPeak, onClick = vm::togglePeak, label = { Text("Пік") })
                FilterChip(false, onClick = vm::refresh, label = { Text("Оновити дані") })
            }
        }
        val chart: @Composable (Modifier) -> Unit = { m ->
            Card(m.fillMaxWidth()) {
                Column(Modifier.padding(8.dp)) {
                    Text("${s.interval.title}: точки ${d.range.first + 1}–${d.range.last + 1} з ${d.all.size} · кВт·год", style = MaterialTheme.typography.labelSmall)
                    // key(): різна кількість шарів – окрема група композиції
                    key(s.showTrend) { CombinedChart(d, s, Modifier.fillMaxWidth().height(if (wide) 330.dp else 250.dp)) }
                }
            }
        }
        val stats: @Composable () -> Unit = {
            val st = d.visibleStats
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricCard("Разом", "${st.total.fmt(0)} кВт·год", Icons.Filled.Functions, EcoGreen, Modifier.weight(1f))
                MetricCard("Вартість", "${(st.total * TARIFF_UAH).fmt(0)} грн", Icons.Filled.Payments, SolarYellow, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricCard("Середнє", st.average.fmt(1), Icons.Filled.Bolt, SkyBlue, Modifier.weight(1f))
                MetricCard("Пік · ${d.visible[st.peakIndex].label}", st.peak.fmt(1), Icons.Filled.TrendingUp, ErrorRed, Modifier.weight(1f))
                MetricCard("Мін · ${d.visible[st.minIndex].label}", st.min.fmt(1), Icons.Filled.TrendingDown, EcoGreen, Modifier.weight(1f))
            }
            val share = (d.visibleStats.peak / d.visibleStats.average - 1) * 100
            Text("Пік перевищує середнє на ${share.fmt()} %. Перенесення частини навантаження (прання, зарядка EV) з пікових годин зменшує плату за потужність.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)).padding(8.dp))
        }
        if (wide) {
            Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(6.dp)) { controls(); chart(Modifier) }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScreenHeader("Аналітика енергоспоживання", "Комбінований графік: стовпчики + тренд"); stats()
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ScreenHeader("Аналітика енергоспоживання", "Комбінований графік: стовпчики + тренд")
                controls(); chart(Modifier); stats()
            }
        }
    }
}
