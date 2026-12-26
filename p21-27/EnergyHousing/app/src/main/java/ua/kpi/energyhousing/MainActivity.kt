package ua.kpi.energyhousing

import android.content.Intent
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import ua.kpi.energyhousing.pr5.Pr5Advanced
import ua.kpi.energyhousing.pr5.Pr5Basic
import ua.kpi.energyhousing.pr5.Pr5Medium
import ua.kpi.energyhousing.pr6.Pr6Advanced
import ua.kpi.energyhousing.pr6.Pr6Basic
import ua.kpi.energyhousing.pr6.Pr6Medium
import ua.kpi.energyhousing.pr7.advanced.ui.Pr7Advanced
import ua.kpi.energyhousing.pr7.basic.Pr7Basic
import ua.kpi.energyhousing.pr7.medium.Pr7Medium
import ua.kpi.energyhousing.pr8.Pr8Advanced
import ua.kpi.energyhousing.pr8.Pr8Basic
import ua.kpi.energyhousing.pr8.Pr8Medium
import ua.kpi.energyhousing.pr9.Pr9Advanced
import ua.kpi.energyhousing.pr9.Pr9Basic
import ua.kpi.energyhousing.pr9.Pr9Medium
import ua.kpi.energyhousing.pr10.Pr10Advanced
import ua.kpi.energyhousing.pr10.Pr10Basic
import ua.kpi.energyhousing.pr10.Pr10Medium
import ua.kpi.energyhousing.pr11.Pr11Advanced
import ua.kpi.energyhousing.pr11.Pr11Basic
import ua.kpi.energyhousing.pr11.Pr11Medium
import ua.kpi.energyhousing.pr12.Pr12Advanced
import ua.kpi.energyhousing.pr12.Pr12Basic
import ua.kpi.energyhousing.pr12.Pr12Medium
import ua.kpi.energyhousing.pr13.Pr13Advanced
import ua.kpi.energyhousing.pr13.Pr13Basic
import ua.kpi.energyhousing.pr13.Pr13Medium
import ua.kpi.energyhousing.pr14.Pr14Advanced
import ua.kpi.energyhousing.pr14.Pr14Basic
import ua.kpi.energyhousing.pr14.Pr14Medium
import ua.kpi.energyhousing.pr15.Pr15Advanced
import ua.kpi.energyhousing.pr15.Pr15Basic
import ua.kpi.energyhousing.pr15.Pr15Medium
import ua.kpi.energyhousing.pr16.Pr16Advanced
import ua.kpi.energyhousing.pr16.Pr16Basic
import ua.kpi.energyhousing.pr16.Pr16Medium
import ua.kpi.energyhousing.pr17.Pr17Advanced
import ua.kpi.energyhousing.pr17.Pr17Basic
import ua.kpi.energyhousing.pr17.Pr17Medium
import ua.kpi.energyhousing.pr18.Pr18Advanced
import ua.kpi.energyhousing.pr18.Pr18Basic
import ua.kpi.energyhousing.pr18.Pr18Medium
import ua.kpi.energyhousing.pr19.Pr19Advanced
import ua.kpi.energyhousing.pr19.Pr19Basic
import ua.kpi.energyhousing.pr19.Pr19Medium
import ua.kpi.energyhousing.pr20.Pr20Advanced
import ua.kpi.energyhousing.pr20.Pr20Basic
import ua.kpi.energyhousing.pr20.Pr20Medium
import ua.kpi.energyhousing.pr21.Pr21Advanced
import ua.kpi.energyhousing.pr21.Pr21Basic
import ua.kpi.energyhousing.pr21.Pr21Medium
import ua.kpi.energyhousing.pr22.Pr22Advanced
import ua.kpi.energyhousing.pr22.Pr22Basic
import ua.kpi.energyhousing.pr22.Pr22Medium
import ua.kpi.energyhousing.pr23.Pr23Advanced
import ua.kpi.energyhousing.pr23.Pr23Basic
import ua.kpi.energyhousing.pr23.Pr23Medium
import ua.kpi.energyhousing.pr24.Pr24Advanced
import ua.kpi.energyhousing.pr24.Pr24Basic
import ua.kpi.energyhousing.pr24.Pr24Medium
import ua.kpi.energyhousing.pr25.Pr25Advanced
import ua.kpi.energyhousing.pr25.Pr25Basic
import ua.kpi.energyhousing.pr25.Pr25Medium
import ua.kpi.energyhousing.pr26.Pr26Advanced
import ua.kpi.energyhousing.pr26.Pr26Basic
import ua.kpi.energyhousing.pr26.Pr26Medium
import ua.kpi.energyhousing.pr27.Pr27Advanced
import ua.kpi.energyhousing.pr27.Pr27Basic
import ua.kpi.energyhousing.pr27.Pr27Medium
import ua.kpi.energyhousing.data.notify.EcoNotifier
import ua.kpi.energyhousing.data.settings.ThemeSettings
import ua.kpi.energyhousing.ui.common.DisplayModeSelector
import ua.kpi.energyhousing.ui.theme.EnergyHousingTheme

/**
 * Єдина Activity застосунку – точка входу. Через setContent вона
 * передає керування Jetpack Compose і більше не працює з XML-розмітками.
 */
class MainActivity : ComponentActivity() {
    /** ПР18: id тривоги, якщо Activity відкрито кнопкою «Деталі» зі сповіщення. */
    private var openedAlert by mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleAlertIntent(intent)
        setContent {
            // ПР26: збережена тема; поки DataStore її читає, діє світла
            val theme by (application as EcoDimApplication).container.themeStore.settings.collectAsStateWithLifecycle(ThemeSettings())
            EnergyHousingTheme(theme) {
                EnergyHousingApp(openedAlert = openedAlert)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAlertIntent(intent)
    }

    private fun handleAlertIntent(intent: Intent?) {
        val id = intent?.getIntExtra(EcoNotifier.EXTRA_ALERT_ID, -1) ?: -1
        if (id < 0) return
        val center = (application as EcoDimApplication).container.notificationCenter
        center.alerts.value.byId(id)?.let { center.reportAction("Відкрито зі сповіщення: деталі тривоги «${it.title}»") }
        openedAlert = id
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
    initialPractice: Practice = Practice.PR21,
    initialLevel: Level = Level.BASIC,
    openedAlert: Int? = null,
) {
    var practice by rememberSaveable { mutableStateOf(initialPractice) }
    var level by rememberSaveable { mutableStateOf(initialLevel) }
    // Натиснуто «Деталі» у сповіщенні-тривозі – відкриваємо центр тривог (ПР18, просунутий рівень)
    LaunchedEffect(openedAlert) {
        if (openedAlert != null) { practice = Practice.PR18; level = Level.ADVANCED }
    }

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
        Practice.PR5 -> when (level) {
            Level.BASIC -> Pr5Basic()
            Level.MEDIUM -> Pr5Medium()
            Level.ADVANCED -> Pr5Advanced()
        }
        Practice.PR6 -> when (level) {
            Level.BASIC -> Pr6Basic()
            Level.MEDIUM -> Pr6Medium()
            Level.ADVANCED -> Pr6Advanced()
        }
        Practice.PR7 -> when (level) {
            Level.BASIC -> Pr7Basic()
            Level.MEDIUM -> Pr7Medium()
            Level.ADVANCED -> Pr7Advanced()
        }
        Practice.PR8 -> when (level) {
            Level.BASIC -> Pr8Basic()
            Level.MEDIUM -> Pr8Medium()
            Level.ADVANCED -> Pr8Advanced()
        }
        Practice.PR9 -> when (level) {
            Level.BASIC -> Pr9Basic()
            Level.MEDIUM -> Pr9Medium()
            Level.ADVANCED -> Pr9Advanced()
        }
        Practice.PR10 -> when (level) {
            Level.BASIC -> Pr10Basic()
            Level.MEDIUM -> Pr10Medium()
            Level.ADVANCED -> Pr10Advanced()
        }
        Practice.PR11 -> when (level) {
            Level.BASIC -> Pr11Basic()
            Level.MEDIUM -> Pr11Medium()
            Level.ADVANCED -> Pr11Advanced()
        }
        Practice.PR12 -> when (level) {
            Level.BASIC -> Pr12Basic()
            Level.MEDIUM -> Pr12Medium()
            Level.ADVANCED -> Pr12Advanced()
        }
        Practice.PR13 -> when (level) {
            Level.BASIC -> Pr13Basic()
            Level.MEDIUM -> Pr13Medium()
            Level.ADVANCED -> Pr13Advanced()
        }
        Practice.PR14 -> when (level) {
            Level.BASIC -> Pr14Basic()
            Level.MEDIUM -> Pr14Medium()
            Level.ADVANCED -> Pr14Advanced()
        }
        Practice.PR15 -> when (level) {
            Level.BASIC -> Pr15Basic()
            Level.MEDIUM -> Pr15Medium()
            Level.ADVANCED -> Pr15Advanced()
        }
        Practice.PR16 -> when (level) {
            Level.BASIC -> Pr16Basic()
            Level.MEDIUM -> Pr16Medium()
            Level.ADVANCED -> Pr16Advanced()
        }
        Practice.PR17 -> when (level) {
            Level.BASIC -> Pr17Basic()
            Level.MEDIUM -> Pr17Medium()
            Level.ADVANCED -> Pr17Advanced()
        }
        Practice.PR18 -> when (level) {
            Level.BASIC -> Pr18Basic()
            Level.MEDIUM -> Pr18Medium()
            Level.ADVANCED -> Pr18Advanced()
        }
        Practice.PR19 -> when (level) {
            Level.BASIC -> Pr19Basic()
            Level.MEDIUM -> Pr19Medium()
            Level.ADVANCED -> Pr19Advanced()
        }
        Practice.PR20 -> when (level) {
            Level.BASIC -> Pr20Basic()
            Level.MEDIUM -> Pr20Medium()
            Level.ADVANCED -> Pr20Advanced()
        }
        Practice.PR21 -> when (level) {
            Level.BASIC -> Pr21Basic()
            Level.MEDIUM -> Pr21Medium()
            Level.ADVANCED -> Pr21Advanced()
        }
        Practice.PR22 -> when (level) {
            Level.BASIC -> Pr22Basic()
            Level.MEDIUM -> Pr22Medium()
            Level.ADVANCED -> Pr22Advanced()
        }
        Practice.PR23 -> when (level) {
            Level.BASIC -> Pr23Basic()
            Level.MEDIUM -> Pr23Medium()
            Level.ADVANCED -> Pr23Advanced()
        }
        Practice.PR24 -> when (level) {
            Level.BASIC -> Pr24Basic()
            Level.MEDIUM -> Pr24Medium()
            Level.ADVANCED -> Pr24Advanced()
        }
        Practice.PR25 -> when (level) {
            Level.BASIC -> Pr25Basic()
            Level.MEDIUM -> Pr25Medium()
            Level.ADVANCED -> Pr25Advanced()
        }
        Practice.PR26 -> when (level) {
            Level.BASIC -> Pr26Basic()
            Level.MEDIUM -> Pr26Medium()
            Level.ADVANCED -> Pr26Advanced()
        }
        Practice.PR27 -> when (level) {
            Level.BASIC -> Pr27Basic()
            Level.MEDIUM -> Pr27Medium()
            Level.ADVANCED -> Pr27Advanced()
        }
    }
}

@Preview(showBackground = true, widthDp = 400, heightDp = 800)
@Composable
private fun AppPreview() {
    EnergyHousingTheme { EnergyHousingApp() }
}
