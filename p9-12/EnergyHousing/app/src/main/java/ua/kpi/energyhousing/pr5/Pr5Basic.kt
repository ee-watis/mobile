package ua.kpi.energyhousing.pr5

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ua.kpi.energyhousing.pr5.components.BackButton

/**
 * ПР5, базовий рівень: головне меню з заголовком і двома кнопками,
 * які ведуть на екрани-заглушки. Навігація – NavController + NavHost.
 */
@Composable
fun Pr5Basic() {
    // NavController зберігає стек екранів і виконує переходи
    val navController = rememberNavController()

    // NavHost описує граф: маршрут → composable; startDestination – перший екран
    NavHost(navController = navController, startDestination = "menu") {
        composable("menu") {
            BasicMenu(
                onConsumption = { navController.navigate("consumption") },
                onAbout = { navController.navigate("about") },
            )
        }
        composable("consumption") {
            StubScreen("Енергоспоживання", "Тут буде графік споживання комплексу за добу.") { navController.popBackStack() }
        }
        composable("about") {
            StubScreen("Про комплекс", "ЖК «ЕкоДім»: 3 секції, 120 квартир, СЕС 150 кВт пік, теплові насоси.") { navController.popBackStack() }
        }
    }
}

/** Головне меню: заголовок і дві кнопки у Column. */
@Composable
private fun BasicMenu(onConsumption: () -> Unit, onAbout: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text("Головне меню ЖК «ЕкоДім»", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
        Button(onClick = onConsumption, modifier = Modifier.fillMaxWidth()) { Text("Енергоспоживання") }
        Button(onClick = onAbout, modifier = Modifier.fillMaxWidth()) { Text("Про комплекс") }
    }
}

/** Екран-заглушка з заголовком, текстом і кнопкою повернення. */
@Composable
private fun StubScreen(title: String, text: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BackButton(onBack)
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
