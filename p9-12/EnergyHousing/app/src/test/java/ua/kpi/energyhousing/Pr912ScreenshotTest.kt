package ua.kpi.energyhousing

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.kpi.energyhousing.core.net.DemoClock
import ua.kpi.energyhousing.ui.theme.EnergyHousingTheme

/**
 * Скріншот-тести ПР9–ПР12 (Robolectric + Roborazzi): кожен тест відтворює сценарій
 * користувача на сервері-заглушці і зберігає знімки в build/screenshots.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class Pr912ScreenshotTest {

    @get:Rule(order = 0)
    val rule = createComposeRule()

    /** При падінні тесту зберігаємо знімок екрана – так легше зрозуміти причину. */
    @get:Rule(order = 1)
    val onFail = object : TestWatcher() {
        override fun failed(e: Throwable?, description: Description) {
            runCatching { rule.onRoot().captureRoboImage("build/fail/${description.methodName}.png") }
        }
    }

    private val container get() = ApplicationProvider.getApplicationContext<EcoDimApplication>().container

    @Before fun resetClock() {
        DemoClock.reset()
        container.server.latencyMs = 50
    }

    private fun open(practice: Practice, level: Level) {
        rule.setContent { EnergyHousingTheme { EnergyHousingApp(practice, level) } }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private fun click(text: String) = rule.onAllNodesWithText(text).onFirst().performClick()
    private fun clickDesc(desc: String) = rule.onAllNodesWithContentDescription(desc).onFirst().performClick()
    private fun type(label: String, value: String) = rule.onNodeWithText(label).performTextReplacement(value)

    /** Чекає появи тексту, просуваючи віртуальний час (потрібно для delay() у retry). */
    private fun waitText(text: String, substring: Boolean = true) {
        val deadline = System.currentTimeMillis() + 15_000
        while (rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isEmpty()) {
            check(System.currentTimeMillis() < deadline) { "Не дочекалися тексту: $text" }
            rule.mainClock.advanceTimeBy(200)
            Thread.sleep(30)
        }
        rule.waitForIdle()
    }

    private fun airplane(on: Boolean) = container.network.setAirplaneMode(on)

    // ---------- ПР9 ----------
    @Test fun pr9Basic() {
        open(Practice.PR9, Level.BASIC)
        click("Додати обладнання"); waitText("Вкажіть назву"); shot("pr9_basic_error")
        type("Назва обладнання", "Освітлення сходів A"); type("Потужність, кВт", "0,8"); type("Годин на добу", "12")
        click("Додати обладнання"); waitText("У базі: 1")
        type("Назва обладнання", "Насос ГВП B"); type("Потужність, кВт", "2.2"); type("Годин на добу", "18"); click("Насоси"); click("B")
        click("Додати обладнання"); waitText("У базі: 2"); shot("pr9_basic_list")
    }

    @Test fun pr9Medium() {
        open(Practice.PR9, Level.MEDIUM); waitText("Джерело: REST API"); shot("pr9_medium_remote")
        rule.onAllNodesWithContentDescription("Редагувати")[0].performClick(); waitText("Редагування:")
        type("Годин на добу", "8"); click("Зберегти зміни"); waitText("Оновлено:"); waitText("× 8 год"); shot("pr9_medium_updated")
        airplane(true); click("Локально"); click("Авто"); waitText("Джерело: Room (сервер недоступний)")
        type("Пошук за назвою або категорією", "ліфт"); waitText("Знайдено: 3"); shot("pr9_medium_offline")
    }

    @Test fun pr9Advanced() {
        open(Practice.PR9, Level.ADVANCED); waitText("Потенціал економії"); shot("pr9_advanced")
        click("Освітлення"); click("Економія ↓"); waitText("кеш у пам'яті"); shot("pr9_advanced_filter")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr9AdvancedWide() {
        open(Practice.PR9, Level.ADVANCED); waitText("Потенціал економії"); shot("pr9_advanced_tablet")
    }

    // ---------- ПР10 ----------
    @Test fun pr10Basic() {
        open(Practice.PR10, Level.BASIC); click("Отримати дані з API"); waitText("пройшли перевірку"); shot("pr10_basic_ok")
        click("HTTP 500"); waitText("Помилка сервера (500)"); shot("pr10_basic_500")
        click("Битий JSON"); waitText("некоректні дані"); shot("pr10_basic_json")
        airplane(true); click("Отримати дані з API"); waitText("Немає підключення"); shot("pr10_basic_offline")
    }

    @Test fun pr10Medium() {
        open(Practice.PR10, Level.MEDIUM); waitText("свіжі дані"); shot("pr10_medium_all")
        click("Секція B"); click("Спожито ↓"); clickDesc("Оновити"); waitText("дані з кешу"); shot("pr10_medium_filtered")
    }

    @Test fun pr10Advanced() {
        open(Practice.PR10, Level.ADVANCED); waitText("Прогноз на 7 днів"); shot("pr10_advanced")
        click("Збій 503 ×2"); waitText("Повторні спроби"); waitText("Прогноз на 7 днів"); shot("pr10_advanced_retry")
        airplane(true); clickDesc("Оновити"); waitText("Офлайн-режим"); shot("pr10_advanced_offline")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr10AdvancedWide() {
        open(Practice.PR10, Level.ADVANCED); waitText("Найбільші споживачі"); shot("pr10_advanced_tablet")
    }

    // ---------- ПР11 ----------
    @Test fun pr11Basic() {
        open(Practice.PR11, Level.BASIC); click("Увійти"); waitText("Заповніть логін і пароль"); shot("pr11_basic_error")
        type("Логін", "olena"); type("Пароль", "Eco2026!"); click("Увійти"); waitText("Успішна авторизація"); shot("pr11_basic_ok")
    }

    @Test fun pr11Medium() {
        open(Practice.PR11, Level.MEDIUM); type("Логін", "olena"); type("Пароль", "Eco2026!"); click("Увійти")
        waitText("Вхід виконано"); shot("pr11_medium_token")
        click("Захищені дані"); waitText("Квартира №42"); shot("pr11_medium_secure")
        click("Запит без токена"); waitText("Без токена"); shot("pr11_medium_no_token")
        click("+20 хв (імітація плину часу)"); waitText("ПРОСТРОЧЕНО"); shot("pr11_medium_travel"); click("Захищені дані"); waitText("Термін дії токена минув"); shot("pr11_medium_expired")
    }

    @Test fun pr11AdvancedResident() {
        open(Practice.PR11, Level.ADVANCED); waitText("Кабінет ЖК"); shot("pr11_advanced_login")
        click("Мешканець"); click("Увійти"); waitText("Лічильник NIK"); shot("pr11_advanced_resident")
        click("Профіль"); waitText("Перевірка захисту API"); click("Відкрити звіт ЖК"); waitText("Недостатньо прав"); shot("pr11_advanced_403")
        click("Підробити роль у токені"); waitText("підпис не збігається"); shot("pr11_advanced_tampered")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr11AdvancedManagerWide() {
        open(Practice.PR11, Level.ADVANCED); click("Керуючий ОСББ"); click("Увійти"); waitText("Найбільші споживачі"); shot("pr11_advanced_manager_tablet")
    }

    @Test fun pr11AdvancedEngineer() {
        open(Practice.PR11, Level.ADVANCED); click("Інженер"); click("Увійти"); waitText("Ліфт пасажирський A-1"); shot("pr11_advanced_engineer")
    }

    // ---------- ПР12 ----------
    @Test fun pr12Basic() {
        open(Practice.PR12, Level.BASIC); type("Показання, кВт·год", "abc"); click("Надіслати показання"); waitText("додатне число"); shot("pr12_basic_invalid")
        type("Показання, кВт·год", "13500"); airplane(true); click("Надіслати показання"); waitText("Немає підключення"); shot("pr12_basic_offline")
        airplane(false); click("Надіслати показання"); waitText("Показання прийнято"); shot("pr12_basic_ok")
    }

    @Test fun pr12Medium() {
        open(Practice.PR12, Level.MEDIUM); type("Показання, кВт·год", "13500")
        click("503"); waitText("Повторити"); shot("pr12_medium_snackbar")
        click("Надіслати показання"); waitText("Прийнято"); click("Надіслати показання"); waitText("Повторне подання (409)"); shot("pr12_medium_dialog")
        click("Зрозуміло"); click("Битий JSON"); waitText("Помилка формату даних"); click("Зрозуміло"); waitText("Журнал помилок (3)"); shot("pr12_medium_journal")
    }

    @Test fun pr12Advanced() {
        open(Practice.PR12, Level.ADVANCED); type("Показання, кВт·год", "13500")
        click("503 ×2"); waitText("200 OK"); shot("pr12_advanced_retry")
        click("500"); waitText("Що робити"); shot("pr12_advanced_500")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr12AdvancedWide() {
        open(Practice.PR12, Level.ADVANCED); type("Показання, кВт·год", "13500")
        click("Таймаут ×3"); waitText("зупинено"); click("401"); waitText("Увійдіть у кабінет"); shot("pr12_advanced_tablet")
    }
}
