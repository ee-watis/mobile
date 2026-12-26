package ua.kpi.energyhousing.pr5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ua.kpi.energyhousing.core.housing.SampleData
import ua.kpi.energyhousing.pr5.components.BackButton
import ua.kpi.energyhousing.pr5.components.InfoRow
import ua.kpi.energyhousing.pr5.components.ScreenTitle

/** Ключ, під яким екран форми повертає результат у меню. */
private const val LAST_READING = "last_reading"

/**
 * ПР5, середній рівень: три екрани (меню, деталі квартири, форма показань),
 * передача даних через аргументи маршруту (apartment/{number}, reading?apartment=)
 * і повернення результату в меню через savedStateHandle.
 */
@Composable
fun Pr5Medium(navController: NavHostController = rememberNavController()) {
    NavHost(navController, startDestination = "menu") {
        composable("menu") { entry ->
            // Результат від форми: читаємо з savedStateHandle поточного запису стеку як StateFlow
            val last by entry.savedStateHandle.getStateFlow<String?>(LAST_READING, null).collectAsState()
            MediumMenu(
                lastReading = last,
                onApartment = { navController.navigate("apartment/$it") },
                onReading = { navController.navigate("reading") },
            )
        }
        // Обов'язковий аргумент number типу Int
        composable("apartment/{number}", arguments = listOf(navArgument("number") { type = NavType.IntType })) { entry ->
            val number = entry.arguments?.getInt("number") ?: 0
            ApartmentScreen(number, onBack = { navController.popBackStack() }, onReading = { navController.navigate("reading?apartment=$number") })
        }
        // Необов'язковий аргумент apartment зі значенням за замовчуванням
        composable("reading?apartment={apartment}", arguments = listOf(navArgument("apartment") { type = NavType.StringType; defaultValue = "" })) { entry ->
            ReadingFormScreen(
                initialApartment = entry.arguments?.getString("apartment").orEmpty(),
                onBack = { navController.popBackStack() },
                onSubmit = { result ->
                    // Записуємо результат у меню і повертаємося одразу туди
                    navController.getBackStackEntry("menu").savedStateHandle[LAST_READING] = result
                    navController.popBackStack("menu", inclusive = false)
                },
            )
        }
    }
}

/** Меню: швидкий вибір квартир у Row та кнопка подання показань. */
@Composable
private fun MediumMenu(lastReading: String?, onApartment: (Int) -> Unit, onReading: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Головне меню", "Оберіть квартиру або подайте показання")
        Text("Мої квартири:", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(3, 42, 85).forEach { n ->
                OutlinedButton(onClick = { onApartment(n) }, modifier = Modifier.weight(1f)) { Text("Кв. $n") }
            }
        }
        Button(onClick = onReading, modifier = Modifier.fillMaxWidth()) { Text("Подати показання лічильника") }
        // Блок оновлюється автоматично після повернення з форми
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(14.dp)) {
                Text("Останнє подане показання", style = MaterialTheme.typography.bodyMedium)
                Text(lastReading ?: "ще не подавалося", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Деталі квартири: дані беруться за аргументом number. */
@Composable
private fun ApartmentScreen(number: Int, onBack: () -> Unit, onReading: () -> Unit) {
    val apt = SampleData.apartments.firstOrNull { it.number == number }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        BackButton(onBack)
        ScreenTitle("Квартира №$number", apt?.let { SampleData.section(it.sectionId).name })
        if (apt != null) {
            InfoRow("Площа", "${apt.areaM2} м²")
            InfoRow("Мешканців", "${apt.residents}")
            InfoRow("Жовтень 2026", "${SampleData.readings.last { it.apartment == number }.kwh} кВт·год")
        }
        Button(onClick = onReading, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Подати показання для кв. $number") }
    }
}

/** Третій екран – форма: номер квартири та показання в одному Row. */
@Composable
private fun ReadingFormScreen(initialApartment: String, onBack: () -> Unit, onSubmit: (String) -> Unit) {
    var apartment by remember { mutableStateOf(initialApartment) }
    var kwh by remember { mutableStateOf("") }
    val valid = apartment.toIntOrNull() != null && kwh.replace(',', '.').toDoubleOrNull() != null
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BackButton(onBack)
        ScreenTitle("Подання показань", "Дані повернуться в головне меню")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(apartment, { apartment = it }, Modifier.weight(1f), label = { Text("Квартира") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(kwh, { kwh = it }, Modifier.weight(1.4f), label = { Text("Показання, кВт·год") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        Button(onClick = { onSubmit("Кв. $apartment: $kwh кВт·год") }, enabled = valid, modifier = Modifier.fillMaxWidth()) { Text("Надіслати") }
    }
}
