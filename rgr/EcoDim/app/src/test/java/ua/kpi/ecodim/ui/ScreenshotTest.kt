package ua.kpi.ecodim.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.kpi.ecodim.LocalContainer
import ua.kpi.ecodim.TestClock
import ua.kpi.ecodim.TestContainer
import ua.kpi.ecodim.data.settings.ThemeMode
import kotlinx.coroutines.runBlocking
import java.time.LocalDateTime

/** Знімки всіх екранів для записки: ./gradlew recordRoborazziDebug, результат у screenshots/. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun open(at: LocalDateTime = LocalDateTime.of(2026, 12, 23, 19, 10), clearness: Double = 0.55, temperature: Double = -1.0, prepare: TestContainer.() -> Unit = {}): TestContainer {
        val app = TestContainer(TestClock(at, tickMs = 5), clearness, temperature).apply(prepare)
        compose.setContent { CompositionLocalProvider(LocalContainer provides app) { EcoDimRoot() } }
        waitFor("Навантаження комплексу")
        waitFor("Споживання")
        return app
    }

    private fun waitFor(text: String) = compose.waitUntil(15_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tab(text: String) = compose.onNode(hasText(text) and isSelectable()).performClick()
    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private fun shot(name: String) { compose.waitForIdle(); captureScreenRoboImage("../screenshots/$name.png") }

    @Test
    fun overview() {
        open()
        shot("01_overview")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Останні події"))
        compose.onNodeWithContentDescription("Графік споживання і сонячної генерації").performClick()
        shot("02_overview_chart")
    }

    @Test
    fun overviewFaults() {
        val app = open(LocalDateTime.of(2026, 6, 18, 13, 20), 0.85, 24.0) { faults.voltageDip = true }
        shot("03_voltage_dip")
        app.faults.voltageDip = false
        app.faults.offline = true
        app.clock.plus(3_000)
        waitFor("Показано останні збережені дані")
        shot("04_offline")
    }

    @Test
    fun events() {
        val app = open { faults.voltageDip = true }
        app.faults.voltageDip = false
        app.clock.plus(95_000)
        runBlocking { app.monitoring.poll() }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Усі події"))
        tap("Усі події")
        waitFor("Прибрати завершені")
        shot("05_events")
    }

    @Test
    fun apartments() {
        open()
        tab("Квартири")
        waitFor("Квартира 1")
        shot("06_apartments")
        compose.onNodeWithText("Номер квартири").performTextInput("12")
        tap("Квартира 12")
        waitFor("Рахунок за")
        shot("07_apartment")
        compose.onNodeWithTag("day").performTextInput("100")
        tap("Подати покази")
        shot("08_reading_errors")
        compose.onNodeWithTag("day").performTextClearance()
        compose.onNodeWithTag("day").performTextInput("5480")
        compose.onNodeWithTag("night").performTextInput("9000")
        tap("Подати покази")
        waitFor("Перевірте показ")
        shot("09_reading_confirm")
        tap("Виправити")
        compose.onNodeWithTag("night").performTextClearance()
        compose.onNodeWithTag("night").performTextInput("2290")
        tap("Подати покази")
        waitFor("Покази прийнято")
        shot("10_reading_sent")
        compose.onNodeWithText("Споживання за рік, кВт·год").performScrollTo()
        compose.onNodeWithText("На 1 м²").performScrollTo()
        compose.onNodeWithContentDescription("Споживання квартири за місяцями").performClick()
        shot("11_apartment_year")
    }

    @Test
    fun devices() {
        open()
        tab("Техніка")
        waitFor("Режим роботи")
        shot("12_devices")
        tap("Знизити пік")
        waitFor("Застосувати")
        shot("13_peak_plan")
        tap("Застосувати")
        waitFor("втручання не потрібне")
        shot("14_peak_applied")
    }

    @Test
    fun solarWinter() {
        open()
        tab("Сонце")
        waitFor("Генерація за добу")
        shot("15_solar_winter")
    }

    @Test
    fun solarSummer() {
        open(LocalDateTime.of(2026, 6, 18, 9, 5), 0.85, 24.0)
        tab("Сонце")
        waitFor("Генерація за добу")
        shot("16_solar_summer")
        compose.onNodeWithText("Ємність", substring = true).performScrollTo()
        shot("17_battery")
    }

    @Test
    fun solarOffline() {
        open { runBlocking { apartments.refresh() } }.faults.offline = true
        tab("Сонце")
        waitFor("Прогноз погоди недоступний")
        shot("18_solar_no_forecast")
    }

    @Test
    fun audit() {
        open()
        tab("Аудит")
        waitFor("Квартира 88")
        shot("19_audit")
        compose.onNodeWithText("Поділитися звітом").performScrollTo()
        shot("20_audit_measures")
    }

    @Test
    fun settings() {
        open()
        compose.onNodeWithContentDescription("Налаштування").performClick()
        waitFor("Демонстрація збоїв")
        shot("21_settings")
    }

    @Test
    fun darkTheme() {
        open { runBlocking { settings.setTheme(ThemeMode.DARK) } }
        shot("22_overview_dark")
    }

    @Test
    @Config(qualifiers = "w1000dp-h640dp-land-hdpi")
    fun tablet() {
        open(LocalDateTime.of(2026, 6, 18, 13, 20), 0.85, 24.0)
        shot("23_tablet")
    }
}
