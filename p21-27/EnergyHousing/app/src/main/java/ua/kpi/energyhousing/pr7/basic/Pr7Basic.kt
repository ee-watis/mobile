package ua.kpi.energyhousing.pr7.basic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ua.kpi.energyhousing.pr5.components.BackButton
import ua.kpi.energyhousing.ui.common.fmt

/**
 * ПР7, базовий рівень: два екрани (введення і результат) працюють
 * з однією ReadingViewModel. LiveData перетворюється на Compose State
 * функцією observeAsState().
 */
@Composable
fun Pr7Basic(vm: ReadingViewModel = viewModel(key = "pr7-basic")) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "input") {
        composable("input") { InputScreen(vm) { nav.navigate("result") } }
        composable("result") { ResultScreen(vm) { nav.popBackStack() } }
    }
}

/** View: поле введення. Не зберігає стан сам – усе в ViewModel. */
@Composable
private fun InputScreen(vm: ReadingViewModel, onSaved: () -> Unit) {
    val input by vm.input.observeAsState("")
    val saved by vm.saved.observeAsState()
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Показання лічильника", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        OutlinedTextField(input, vm::onInputChange, Modifier.fillMaxWidth(), label = { Text("Спожито за місяць, кВт·год") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Text("Ви ввели: ${input.ifEmpty { "—" }}", style = MaterialTheme.typography.bodyLarge)
        Text("Збережено у ViewModel: ${saved?.let { "${it.fmt()} кВт·год" } ?: "нічого"}", style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { if (vm.save()) onSaved() }, modifier = Modifier.fillMaxWidth()) { Text("Зберегти і переглянути рахунок") }
    }
}

/** View: другий екран читає ті самі LiveData. */
@Composable
private fun ResultScreen(vm: ReadingViewModel, onBack: () -> Unit) {
    val saved by vm.saved.observeAsState()
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BackButton(onBack)
        Text("Рахунок за електроенергію", style = MaterialTheme.typography.titleLarge)
        val kwh = saved ?: 0.0
        Text("Спожито: ${kwh.fmt()} кВт·год", style = MaterialTheme.typography.bodyLarge)
        Text("Тариф: ${vm.tariff} грн/кВт·год", style = MaterialTheme.typography.bodyLarge)
        Text("До сплати: ${(kwh * vm.tariff).fmt(2)} грн", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
    }
}
