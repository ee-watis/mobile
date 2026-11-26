package ua.kpi.energyhousing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import ua.kpi.energyhousing.pr1.Pr1Advanced
import ua.kpi.energyhousing.pr1.Pr1Basic
import ua.kpi.energyhousing.pr1.Pr1Medium
import ua.kpi.energyhousing.pr2.Pr2Advanced
import ua.kpi.energyhousing.pr2.Pr2Basic
import ua.kpi.energyhousing.pr2.Pr2Medium
import ua.kpi.energyhousing.pr3.Pr3Advanced
import ua.kpi.energyhousing.pr3.Pr3Basic
import ua.kpi.energyhousing.pr3.Pr3Medium
import ua.kpi.energyhousing.pr4.Pr4Advanced
import ua.kpi.energyhousing.pr4.Pr4Basic
import ua.kpi.energyhousing.pr4.Pr4Medium
import ua.kpi.energyhousing.ui.common.DisplayModeSelector
import ua.kpi.energyhousing.ui.theme.EnergyHousingTheme

/**
 * Єдина Activity застосунку – точка входу. Через setContent вона
 * передає керування Jetpack Compose і більше не працює з XML-розмітками.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EnergyHousingTheme {
                EnergyHousingApp()
            }
        }
    }
}

/**
 * Кореневий composable: зверху заголовок і перемикач ПР/рівня,
 * нижче – екран обраного завдання. Стан вибору зберігається через
 * rememberSaveable, тому не скидається при повороті екрана.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnergyHousingApp(
    initialPractice: Practice = Practice.PR1,
    initialLevel: Level = Level.BASIC,
) {
    var practice by rememberSaveable { mutableStateOf(initialPractice) }
    var level by rememberSaveable { mutableStateOf(initialLevel) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ЕкоДім · ${practice.title}", style = MaterialTheme.typography.titleMedium) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            DisplayModeSelector(
                practice = practice,
                level = level,
                onPracticeChange = { practice = it },
                onLevelChange = { level = it },
            )
            // Вибір екрана залежно від стану: Compose перемалює лише цю частину
            PracticeScreen(practice, level)
        }
    }
}

/** Відображає екран для пари (заняття, рівень). */
@Composable
fun PracticeScreen(practice: Practice, level: Level) {
    when (practice) {
        Practice.PR1 -> when (level) {
            Level.BASIC -> Pr1Basic()
            Level.MEDIUM -> Pr1Medium()
            Level.ADVANCED -> Pr1Advanced()
        }
        Practice.PR2 -> when (level) {
            Level.BASIC -> Pr2Basic()
            Level.MEDIUM -> Pr2Medium()
            Level.ADVANCED -> Pr2Advanced()
        }
        Practice.PR3 -> when (level) {
            Level.BASIC -> Pr3Basic()
            Level.MEDIUM -> Pr3Medium()
            Level.ADVANCED -> Pr3Advanced()
        }
        Practice.PR4 -> when (level) {
            Level.BASIC -> Pr4Basic()
            Level.MEDIUM -> Pr4Medium()
            Level.ADVANCED -> Pr4Advanced()
        }
    }
}

@Preview(showBackground = true, widthDp = 400, heightDp = 800)
@Composable
private fun AppPreview() {
    EnergyHousingTheme { EnergyHousingApp() }
}
