package ua.kpi.energyhousing

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.kpi.energyhousing.ui.theme.EnergyHousingTheme

/**
 * Скріншот-тести ПР13–ПР16 (Robolectric + Roborazzi). Потоки з delay() просуваються
 * віртуальним годинником Compose; геолокація – тестовий маршрут або імітований LocationManager.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class Pr1316ScreenshotTest {

    @get:Rule(order = 0)
    val rule = createComposeRule()

    @get:Rule(order = 1)
    val onFail = object : TestWatcher() {
        override fun failed(e: Throwable?, description: Description) {
            runCatching { rule.onRoot().captureRoboImage("build/fail/${description.methodName}.png") }
        }
    }

    private fun open(practice: Practice, level: Level) {
        rule.setContent { EnergyHousingTheme { EnergyHousingApp(practice, level) } }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private fun click(text: String) = rule.onAllNodesWithText(text).onFirst().performClick()
    private fun clickSub(text: String) = rule.onAllNodesWithText(text, substring = true).onFirst().performClick()
    private fun clickNth(text: String, i: Int) = rule.onAllNodesWithText(text, substring = true)[i].performClick()
    private fun clickDesc(desc: String) = rule.onAllNodesWithContentDescription(desc).onFirst().performClick()
    private fun type(label: String, value: String) = rule.onNodeWithText(label).performTextReplacement(value)

    private fun waitText(text: String, substring: Boolean = true) {
        val deadline = System.currentTimeMillis() + 40_000
        while (rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isEmpty()) {
            check(System.currentTimeMillis() < deadline) { "Не дочекалися тексту: $text" }
            rule.mainClock.advanceTimeBy(200)
            Thread.sleep(20)
        }
        rule.waitForIdle()
    }

    /** Просуває віртуальний час (наприклад, щоб пройшло кілька тіків гарячого потоку). */
    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) { rule.mainClock.advanceTimeBy(200); Thread.sleep(10); left -= 200 }
        rule.waitForIdle()
    }

    private val sliders = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
    private fun setSlider(index: Int, value: Float) =
        rule.onAllNodes(sliders)[index].performSemanticsAction(SemanticsActions.SetProgress) { it(value) }

    // ---------- ПР13 ----------
    @Test fun pr13Basic() {
        open(Practice.PR13, Level.BASIC); shot("pr13_basic_start")
        click("Почати збір"); waitText("Отримано 4 з 10"); shot("pr13_basic_collecting")
        waitText("Потік завершився"); shot("pr13_basic_done")
    }

    @Test fun pr13Medium() {
        open(Practice.PR13, Level.MEDIUM)
        type("Поріг тривоги, кВт", "60"); advance(800); click("Старт"); waitText("Збір завершено без помилок"); shot("pr13_medium_ok")
        click("Імітувати збій датчика на 9-му показанні"); click("Старт"); waitText("Збій потоку"); shot("pr13_medium_error")
    }

    @Test fun pr13Advanced() {
        open(Practice.PR13, Level.ADVANCED); waitText("Відхилення прогнозу"); waitText("Останні 8 тіків"); shot("pr13_advanced")
        click("Збій датчика ТП-1"); waitText("Автовідновлення"); advance(3_000); shot("pr13_advanced_retry")
        click("Пауза"); waitText("Продовжити")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr13AdvancedWide() {
        open(Practice.PR13, Level.ADVANCED); waitText("Відхилення прогнозу"); waitText("Останні 10 тіків"); shot("pr13_advanced_tablet")
        click("Пауза"); waitText("Продовжити")
    }

    // ---------- ПР14 ----------
    @Test fun pr14Basic() {
        open(Practice.PR14, Level.BASIC); shot("pr14_basic_list")
        click("Додати об'єкт"); click("Додати об'єкт"); clickDesc("Видалити СЕС даху секції A")
        waitText("У списку: 9"); advance(1_000); shot("pr14_basic_changed")
    }

    @Test fun pr14Medium() {
        open(Practice.PR14, Level.MEDIUM); shot("pr14_medium_cards")
        click("Потужність"); click("ІТП"); waitText("Показано 2 з 14"); shot("pr14_medium_filtered")
        click("Лише аварії"); waitText("Немає об'єктів"); shot("pr14_medium_empty")
        click("Лише аварії"); click("Усі"); click("Трансформаторна підстанція ТП-1"); waitText("Подробиці об'єкта"); advance(1_000); shot("pr14_medium_details")
        clickDesc("Назад"); waitText("Каталог об'єктів")
    }

    @Test fun pr14Advanced() {
        open(Practice.PR14, Level.ADVANCED); advance(1_000); shot("pr14_advanced_map")
        click("СЕС даху секції B"); waitText("Вибрано: СЕС даху секції B"); advance(1_000); shot("pr14_advanced_selected")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr14AdvancedWide() {
        open(Practice.PR14, Level.ADVANCED); click("ІТП секції A"); waitText("Вибрано: ІТП секції A"); advance(1_000); shot("pr14_advanced_tablet")
    }

    // ---------- ПР15 ----------
    @Test fun pr15Basic() {
        open(Practice.PR15, Level.BASIC); shot("pr15_basic_all")
        type("Пошук за назвою", "сек"); waitText("Знайдено 6 з 14"); click("За типом"); shot("pr15_basic_search")
        type("Пошук за назвою", "гідро"); waitText("Нічого не знайдено"); shot("pr15_basic_empty")
    }

    @Test fun pr15Medium() {
        open(Practice.PR15, Level.MEDIUM); shot("pr15_medium_all")
        setSlider(0, 50f); click("Потужність"); waitText("Знайдено 8 з 14"); shot("pr15_medium_power")
        type("Пошук за назвою або типом", "станція"); click("Оновлено"); waitText("Знайдено"); shot("pr15_medium_search")
    }

    @Test fun pr15Advanced() {
        open(Practice.PR15, Level.ADVANCED); shot("pr15_advanced_all")
        clickSub("Фільтри (0)"); click("СЕС"); click("ТН"); click("EV"); click("Працює"); waitText("Фільтри (2)"); shot("pr15_advanced_filters")
        clickSub("Фільтри ("); waitText("Знайдено 4 з 14"); click("Вибрати всі знайдені"); waitText("Вибрано: 4"); click("СЕС даху секції A"); waitText("Вибрано: 3"); shot("pr15_advanced_selected")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr15AdvancedWide() {
        open(Practice.PR15, Level.ADVANCED); clickSub("Фільтри (0)"); click("Аварія"); click("Обслуговування"); waitText("Фільтри (1)"); shot("pr15_advanced_tablet")
    }

    // ---------- ПР16 ----------
    @Test fun pr16Basic() {
        open(Practice.PR16, Level.BASIC); advance(500); shot("pr16_basic_permission")
        click("Тестова позиція"); waitText("тестова позиція · 1"); advance(500); shot("pr16_basic_mock")
    }

    @Test fun pr16Medium() {
        open(Practice.PR16, Level.MEDIUM); click("Тестова позиція"); waitText("Від вас:"); advance(500); shot("pr16_medium_distance")
        clickNth("Від вас:", 1); advance(1_500); shot("pr16_medium_info")
    }

    @Test fun pr16Advanced() {
        open(Practice.PR16, Level.ADVANCED); click("Тестова позиція"); waitText("Найближчий працюючий"); advance(500); shot("pr16_advanced_start")
        advance(6_000); waitText("тестова позиція · 4"); shot("pr16_advanced_moved")
        click("Лише працюючі"); setSlider(0, 200f); waitText("Радіус: 200 м"); shot("pr16_advanced_filtered")
        click("Потужність"); clickNth("завантаження", 0); advance(1_500); shot("pr16_advanced_selected")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr16AdvancedWide() {
        open(Practice.PR16, Level.ADVANCED); click("Тестова позиція"); waitText("Найближчий працюючий"); advance(2_500); shot("pr16_advanced_tablet")
    }
}
