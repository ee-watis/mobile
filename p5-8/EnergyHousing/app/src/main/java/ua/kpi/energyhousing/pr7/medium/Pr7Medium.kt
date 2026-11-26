package ua.kpi.energyhousing.pr7.medium

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.energy.InsulationClass
import ua.kpi.energyhousing.pr6.components.ValidatedField
import ua.kpi.energyhousing.ui.common.fmt
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SolarYellow

/**
 * ПР7, середній рівень: три composable-компоненти (форма, підсумок,
 * значок класу) показують різні частини одного стану ApartmentEnergyViewModel.
 */
@Composable
fun Pr7Medium(vm: ApartmentEnergyViewModel = viewModel(key = "pr7-medium")) {
    val estimate by vm.estimate.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Енергопрофіль квартири", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        ParametersCard(vm, estimate.errors)
        SummaryCard(estimate)
    }
}

/** Компонент 1: введення параметрів; кожна зміна йде у ViewModel. */
@Composable
private fun ParametersCard(vm: ApartmentEnergyViewModel, errors: Map<String, String>) {
    val area by vm.area.collectAsStateWithLifecycle()
    val residents by vm.residents.collectAsStateWithLifecycle()
    val tariff by vm.tariff.collectAsStateWithLifecycle()
    val insulation by vm.insulation.collectAsStateWithLifecycle()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ValidatedField(area, vm::setArea, "Площа, м²", Modifier.weight(1f), error = errors["area"], keyboardType = KeyboardType.Decimal)
                ValidatedField(residents, vm::setResidents, "Мешканців", Modifier.weight(1f), error = errors["residents"], keyboardType = KeyboardType.Number)
                ValidatedField(tariff, vm::setTariff, "Тариф, грн", Modifier.weight(1f), error = errors["tariff"], keyboardType = KeyboardType.Decimal)
            }
            Text("Утеплення будинку", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InsulationClass.entries.forEach { c -> FilterChip(c == insulation, { vm.setInsulation(c) }, { Text(c.name) }) }
            }
        }
    }
}

/** Компонент 2: похідні величини або повідомлення про помилки. */
@Composable
private fun SummaryCard(e: ApartmentEstimate) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (e.isValid) {
                    Text("Споживання: ${e.annualKwh.fmt(0)} кВт·год/рік", style = MaterialTheme.typography.titleMedium)
                    Text("Вартість: ${e.annualCost.fmt(0)} грн/рік (${(e.annualCost / 12).fmt(0)} грн/міс.)", style = MaterialTheme.typography.bodyMedium)
                    Text("На одного мешканця: ${e.perPersonKwh.fmt(0)} кВт·год", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Неможливо порахувати:", style = MaterialTheme.typography.titleMedium, color = ErrorRed)
                    e.errors.values.forEach { Text("• $it", color = ErrorRed, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            ClassBadge(e.energyClass)
        }
    }
}

/** Компонент 3: кольоровий значок енергетичного класу. */
@Composable
private fun ClassBadge(c: Char) {
    val color = when (c) { 'A', 'B' -> EcoGreen; 'C', 'D' -> SolarYellow; '-' -> Color.Gray; else -> ErrorRed }
    Box(Modifier.size(56.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Text("$c", style = MaterialTheme.typography.headlineSmall, color = Color.White)
    }
}
