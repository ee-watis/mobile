package ua.kpi.energyhousing.pr2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Co2
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import ua.kpi.energyhousing.core.energy.ComplexParams
import ua.kpi.energyhousing.core.energy.ComplexReport
import ua.kpi.energyhousing.core.energy.EnergyCalculator
import ua.kpi.energyhousing.core.energy.InsulationClass
import ua.kpi.energyhousing.ui.common.MetricCard
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.SkyBlue
import ua.kpi.energyhousing.ui.theme.SolarYellow

private val MONTHS = listOf("С", "Л", "Б", "К", "Т", "Ч", "Л", "С", "В", "Ж", "Л", "Г")

/**
 * ПР2, просунутий рівень: енергобаланс усього комплексу.
 * UI тільки збирає параметри у ComplexParams і показує ComplexReport,
 * а всі формули знаходяться в модулі :core (EnergyCalculator.analyzeComplex).
 * Помісячний баланс показано графіком сторонньої бібліотеки Vico.
 */
@Composable
fun Pr2Advanced() {
    var apartments by remember { mutableStateOf("120") }
    var avgArea by remember { mutableStateOf("65") }
    var solarKwp by remember { mutableStateOf("150") }
    var cop by remember { mutableStateOf("3.5") }
    var tariff by remember { mutableStateOf("4.32") }
    var insulation by remember { mutableStateOf(InsulationClass.B) }
    var report by remember { mutableStateOf<ComplexReport?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Функція перерахунку: State → бізнес-логіка → новий State
    fun recalc() {
        val params = runCatching {
            ComplexParams(
                apartments = apartments.trim().toInt(),
                avgAreaM2 = avgArea.toPositiveDouble()!!,
                insulation = insulation,
                solarKwp = solarKwp.replace(',', '.').toDouble(),
                heatPumpCop = cop.toPositiveDouble()!!,
                tariffUahPerKwh = tariff.toPositiveDouble()!!,
            )
        }.getOrNull()
        if (params == null) { error = "Перевірте введені числа"; report = null; return }
        runCatching { EnergyCalculator.analyzeComplex(params) }
            .onSuccess { report = it; error = null }
            .onFailure { error = it.message; report = null }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Енергобаланс ЖК «ЕкоДім»", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Квартир", apartments, Modifier.weight(1f)) { apartments = it }
            NumberField("Сер. площа, м²", avgArea, Modifier.weight(1f)) { avgArea = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("СЕС, кВт пік", solarKwp, Modifier.weight(1f)) { solarKwp = it }
            NumberField("COP насоса", cop, Modifier.weight(1f)) { cop = it }
            NumberField("Тариф, грн", tariff, Modifier.weight(1f)) { tariff = it }
        }
        Text("Клас утеплення: ${insulation.label}", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            InsulationClass.entries.forEach { c ->
                FilterChip(selected = c == insulation, onClick = { insulation = c }, label = { Text(c.name) })
            }
        }
        Button(onClick = ::recalc, modifier = Modifier.fillMaxWidth()) { Text("Розрахувати енергобаланс") }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        report?.let { ReportBlock(it) }
    }
}

/** Блок результатів: картки з ключовими числами та графік. */
@Composable
private fun ReportBlock(r: ComplexReport) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricCard("Економія", "${r.savingsPercent} %", Icons.Filled.Savings, EcoGreen, Modifier.weight(1f))
        MetricCard("Клас будинку", "${r.energyClass}", Icons.Filled.Verified, SkyBlue, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricCard("СЕС за рік", "${(r.solarYieldKwh / 1000).fmt()} МВт·год", Icons.Filled.WbSunny, SolarYellow, Modifier.weight(1f))
        MetricCard("Менше CO₂", "${r.co2SavedTons.fmt()} т", Icons.Filled.Co2, EcoGreen, Modifier.weight(1f))
    }
    Text(
        "Було: ${(r.baselineKwh / 1000).fmt()} МВт·год → з мережі: ${(r.netGridKwh / 1000).fmt()} МВт·год\n" +
            "Економія: ${r.savingsUah.fmt(0)} грн на рік",
        style = MaterialTheme.typography.bodyMedium,
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("Споживання з мережі за місяцями, МВт·год", style = MaterialTheme.typography.titleMedium)
            MonthlyChart(r.monthlyGridKwh)
        }
    }
}

/** Стовпчикова діаграма Vico зі статичною моделлю даних. */
@Composable
private fun MonthlyChart(monthlyKwh: List<Double>) {
    val model = remember(monthlyKwh) {
        CartesianChartModel(ColumnCartesianLayerModel.build { series(monthlyKwh.map { it / 1000 }) })
    }
    val monthFormatter = remember {
        CartesianValueFormatter { _, x, _ -> MONTHS[x.toInt().coerceIn(0, 11)] }
    }
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(
                ColumnCartesianLayer.ColumnProvider.series(
                    rememberLineComponent(fill = fill(EcoGreen), thickness = 14.dp)
                )
            ),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = monthFormatter),
        ),
        model = model,
        modifier = Modifier.fillMaxWidth().height(200.dp),
    )
}
