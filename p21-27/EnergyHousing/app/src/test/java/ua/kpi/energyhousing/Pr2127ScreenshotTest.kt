package ua.kpi.energyhousing

import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.kpi.energyhousing.core.files.FileTime
import ua.kpi.energyhousing.ui.theme.EnergyHousingTheme
import java.time.Duration

/**
 * Скриншот-тести ПР21–ПР27. Дата, ресурси пристрою і сервер лічильників підмінені, датчики імітуються.
 * Сторінки PDF і release-збірку перевірено на емуляторі: у Robolectric немає PdfRenderer.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class Pr2127ScreenshotTest {
    @get:Rule(order = 0) val rule = createComposeRule()
    @get:Rule(order = 1) val onFail = object : TestWatcher() {
        override fun failed(e: Throwable?, description: Description) { runCatching { capture("build/fail/${description.methodName}.png") } }
    }

    @Before fun setUp() {
        val c = (ApplicationProvider.getApplicationContext<Application>() as EcoDimApplication).container
        c.clock = { FileTime.parse("2026-12-20 18:00")!! }
        c.resourceSource = fakeResources
        c.meterRepository = FakeMeterRepository()
    }

    private fun open(p: Practice, l: Level) = rule.setContent { EnergyHousingTheme { EnergyHousingApp(p, l) } }
    // Діалог живе в окремому вікні, тому знімаємо останній корінь
    private fun capture(path: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage(path)
    private fun shot(name: String) { rule.waitForIdle(); capture("build/screenshots/$name.png") }

    private fun tick() {
        rule.mainClock.advanceTimeBy(200)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        Thread.sleep(5)
    }
    private fun advance(ms: Int) { repeat(ms / 200) { tick() }; rule.waitForIdle() }
    private fun waitText(text: String) {
        val deadline = System.currentTimeMillis() + 60_000
        while (rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isEmpty()) {
            check(System.currentTimeMillis() < deadline) { "Не дочекалися тексту: $text" }
            tick()
        }
    }
    private fun click(text: String) { rule.onAllNodesWithText(text).onFirst().performClick(); advance(400) }
    private fun type(label: String, value: String) = rule.onNode(hasText(label) and hasSetTextAction()).performTextReplacement(value)
    private fun slider(i: Int, v: Float) = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))[i]
        .performSemanticsAction(SemanticsActions.SetProgress) { it(v) }

    @Test fun pr21Basic() { open(Practice.PR21, Level.BASIC); advance(3_000); slider(0, 85f); advance(2_000); shot("pr21_basic") }
    @Test @Config(qualifiers = TALL_PHONE) fun pr21Medium() { open(Practice.PR21, Level.MEDIUM); advance(8_000); shot("pr21_medium"); click(" Нахил панелі"); advance(2_000); shot("pr21_medium_tilt") }
    @Test @Config(qualifiers = TALL_PHONE) fun pr21Advanced() { open(Practice.PR21, Level.ADVANCED); advance(4_000); shot("pr21_advanced") }
    @Test @Config(qualifiers = TABLET_LAND) fun pr21Tablet() { open(Practice.PR21, Level.ADVANCED); advance(4_000); slider(0, 95f); slider(1, 25f); advance(2_000); shot("pr21_advanced_tablet") }

    @Test @Config(qualifiers = TALL_PHONE) fun pr22Basic() {
        open(Practice.PR22, Level.BASIC); advance(400)
        type("Спожито, кВт·год", "багато"); type("Потужність, кВт", "5"); click("Зберегти у CSV"); waitText("Не збережено"); shot("pr22_basic_error")
        type("Спожито, кВт·год", "42,5"); type("Потужність, кВт", "18"); click("Зберегти у CSV"); waitText("Запис додано")
        click("Демодані"); waitText("Додано демодані"); shot("pr22_basic")
        click("Зіпсувати файл"); waitText("Не прочитано"); click("Вміст файлу"); shot("pr22_basic_corrupt")
    }
    @Test @Config(qualifiers = TALL_PHONE) fun pr22Medium() { open(Practice.PR22, Level.MEDIUM); advance(400); click("Демодані"); waitText("Додано демодані"); shot("pr22_medium"); click("Вміст файлу"); shot("pr22_medium_raw") }
    @Test @Config(qualifiers = TALL_PHONE) fun pr22Advanced() {
        open(Practice.PR22, Level.ADVANCED); waitText("Демодані (30"); click("Демодані (30 днів)"); waitText("Створено"); advance(1_000); shot("pr22_advanced")
        click("7 днів"); click("Секція A"); advance(1_000); shot("pr22_advanced_filtered")
    }
    @Test @Config(qualifiers = TABLET_LAND) fun pr22Tablet() { open(Practice.PR22, Level.ADVANCED); waitText("Демодані (30"); click("Демодані (30 днів)"); waitText("Створено"); advance(1_000); shot("pr22_advanced_tablet") }

    @Test fun pr23Basic() { open(Practice.PR23, Level.BASIC); advance(400); click("Додати зразки"); waitText("Додано файлів: 3"); advance(2_000); shot("pr23_basic")
        click("Зразок ТП-1"); advance(1_000); shot("pr23_viewer_photo") }

    @Test @Config(qualifiers = TALL_PHONE) fun pr26Basic() { open(Practice.PR26, Level.BASIC); advance(4_000); shot("pr26_basic") }
    @Test fun pr26Medium() { open(Practice.PR26, Level.MEDIUM); advance(3_000); shot("pr26_medium"); rule.onNodeWithTag("dark").performClick(); advance(1_000); shot("pr26_medium_dark") }
    @Test @Config(qualifiers = TALL_PHONE) fun pr26Advanced() { open(Practice.PR26, Level.ADVANCED); advance(30_000); shot("pr26_advanced") }
    @Test @Config(qualifiers = TABLET_LAND) fun pr26Tablet() { open(Practice.PR26, Level.ADVANCED); advance(30_000); shot("pr26_advanced_tablet") }

    @Test fun pr25Basic() { open(Practice.PR25, Level.BASIC); type("День, кВт·год", "180"); type("Ніч, кВт·год", "95"); click("Розрахувати"); shot("pr25_basic") }
    @Test fun pr25Medium() {
        open(Practice.PR25, Level.MEDIUM); waitText("Квартира 12"); shot("pr25_medium_list"); click("Квартира 12"); advance(1_000)
        type("Нове показання", "8415"); shot("pr25_medium_input"); click("Надіслати"); waitText("Показання прийнято"); advance(1_000); shot("pr25_medium_done")
    }
    @Test fun pr25Advanced() { open(Practice.PR25, Level.ADVANCED); click("Зібрати показання"); waitText("У черзі: 2"); shot("pr25_advanced"); click("Надіслати всі"); waitText("Прийнято: 2"); shot("pr25_advanced_done") }
}
