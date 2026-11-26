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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.kpi.energyhousing.ui.theme.EnergyHousingTheme

/**
 * Скріншот-тести ПР5–ПР8 (Robolectric + Roborazzi). Кожен тест відтворює
 * сценарій користувача і зберігає знімки в build/screenshots.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class Pr58ScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private fun open(practice: Practice, level: Level) {
        rule.setContent { EnergyHousingTheme { EnergyHousingApp(practice, level) } }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private fun click(text: String) = rule.onAllNodesWithText(text).onFirst().performClick()
    private fun type(label: String, value: String) = rule.onNodeWithText(label).performTextReplacement(value)
    private fun waitText(text: String, substring: Boolean = false) =
        rule.waitUntil(10_000) { rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }

    // ---------- ПР5 ----------
    @Test fun pr5Basic() {
        open(Practice.PR5, Level.BASIC); shot("pr5_basic_menu")
        click("Про комплекс"); shot("pr5_basic_about")
    }

    @Test fun pr5Medium() {
        open(Practice.PR5, Level.MEDIUM); click("Кв. 42"); shot("pr5_medium_apartment")
        click("Подати показання для кв. 42"); type("Показання, кВт·год", "312.5"); shot("pr5_medium_form")
        click("Надіслати"); shot("pr5_medium_menu_result")
    }

    @Test fun pr5Advanced() {
        open(Practice.PR5, Level.ADVANCED); shot("pr5_advanced_login")
        type("E-mail або № квартири", "12"); type("Пароль", "Eco2026!"); click("Увійти")
        rule.mainClock.advanceTimeBy(1500); waitText("Вітаємо, Олена Коваль!"); shot("pr5_advanced_menu")
        click("Налаштування"); waitText("Еко-режим"); rule.onAllNodesWithText("Сповіщення").onFirst().performClick()
        shot("pr5_advanced_settings")
        click("Квартири"); waitText("Квартира №1"); rule.onAllNodesWithText("Деталі").onFirst().performClick(); waitText("Разом за 6 міс."); shot("pr5_advanced_details")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr5AdvancedWide() {
        open(Practice.PR5, Level.ADVANCED)
        type("E-mail або № квартири", "12"); type("Пароль", "Eco2026!"); click("Увійти")
        rule.mainClock.advanceTimeBy(1500); waitText("Вітаємо, Олена Коваль!"); shot("pr5_advanced_tablet")
    }

    // ---------- ПР6 ----------
    @Test fun pr6Basic() {
        open(Practice.PR6, Level.BASIC); type("Ім'я", "Олена"); click("Підписатися"); shot("pr6_basic_error")
        type("E-mail", "olena@ecocity.ua"); click("Підписатися"); shot("pr6_basic_ok")
    }

    @Test fun pr6Medium() {
        open(Practice.PR6, Level.MEDIUM)
        type("E-mail", "ivan.ecocity"); type("Пароль", "solar"); type("Квартира", "77"); type("Площа, м²", "8")
        shot("pr6_medium_errors")
        type("E-mail", "ivan@ecocity.ua"); type("Пароль", "solar2026"); type("Площа, м²", "62,5")
        click("Зареєструвати"); shot("pr6_medium_ok")
    }

    @Test fun pr6Advanced() {
        open(Practice.PR6, Level.ADVANCED)
        type("Ім'я власника", "Іван Петренко"); type("E-mail", "olena@ecocity.ua"); type("Кв.", "12"); type("Площа, м²", "62,5"); type("Меш.", "3")
        type("Пароль", "solar2026"); click("Зареєструвати квартиру"); shot("pr6_advanced_sync_errors")
        type("Пароль", "Solar#2026"); type("Підтвердження пароля", "Solar#2026"); click("Погоджуюсь з правилами обліку енергії")
        rule.mainClock.autoAdvance = false
        click("Зареєструвати квартиру"); rule.mainClock.advanceTimeBy(300); rule.onRoot().captureRoboImage("build/screenshots/pr6_advanced_loading.png")
        rule.mainClock.advanceTimeBy(1500); rule.mainClock.autoAdvance = true; shot("pr6_advanced_unique_errors")
        type("E-mail", "ivan@ecocity.ua"); type("Кв.", "77"); click("Зареєструвати квартиру")
        rule.mainClock.advanceTimeBy(1500); waitText("підключено", substring = true); shot("pr6_advanced_ok")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr6AdvancedWide() {
        open(Practice.PR6, Level.ADVANCED); type("Пароль", "Solar20"); shot("pr6_advanced_tablet")
    }

    // ---------- ПР7 ----------
    @Test fun pr7Basic() {
        open(Practice.PR7, Level.BASIC); type("Спожито за місяць, кВт·год", "286"); shot("pr7_basic_input")
        click("Зберегти і переглянути рахунок"); shot("pr7_basic_result")
    }

    @Test fun pr7Medium() {
        open(Practice.PR7, Level.MEDIUM); shot("pr7_medium_c")
        click("A"); shot("pr7_medium_a")
        type("Мешканців", "0"); shot("pr7_medium_error")
    }

    @Test fun pr7Advanced() {
        rule.mainClock.autoAdvance = false
        open(Practice.PR7, Level.ADVANCED); rule.mainClock.advanceTimeBy(300)
        rule.onRoot().captureRoboImage("build/screenshots/pr7_advanced_loading.png")
        rule.mainClock.advanceTimeBy(2000); rule.mainClock.autoAdvance = true; waitText("Навантаження секцій"); shot("pr7_advanced_success")
        rule.onAllNodesWithContentDescription("Імітувати збій").onFirst().performClick()
        rule.onAllNodesWithContentDescription("Оновити").onFirst().performClick()
        rule.mainClock.advanceTimeBy(2000); waitText("Немає зв'язку з диспетчерською ЖК"); shot("pr7_advanced_error")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr7AdvancedWide() {
        open(Practice.PR7, Level.ADVANCED); rule.mainClock.advanceTimeBy(2000); waitText("Навантаження секцій"); shot("pr7_advanced_tablet")
    }

    // ---------- ПР8 ----------
    @Test fun pr8Basic() {
        open(Practice.PR8, Level.BASIC)
        listOf("15230", "15872.5", "16410").forEachIndexed { i, v -> type("Показання, кВт·год", v); click("Зберегти"); waitText("Збережено в Room: ${i + 1}") }
        shot("pr8_basic_list")
        type("Показання, кВт·год", "-5"); click("Зберегти"); shot("pr8_basic_error")
    }

    @Test fun pr8Medium() {
        open(Practice.PR8, Level.MEDIUM); rule.mainClock.advanceTimeBy(1500)
        waitText("джерело: мережа", substring = true); waitText("Кв. 1 · 2026-10"); shot("pr8_medium_list")
        type("Кв.", "42"); type("кВт·год", "301.7"); click("Додати"); waitText("Показання додано")
        type("Пошук: № квартири або місяць", "42"); waitText("Кв. 42 · 2026-11"); shot("pr8_medium_search_added")
        rule.onAllNodesWithContentDescription("Редагувати").onFirst().performClick(); type("кВт·год", "295"); click("Оновити"); waitText("Показання оновлено")
        rule.onAllNodesWithContentDescription("Видалити")[1].performClick(); waitText("Видалено", substring = true); shot("pr8_medium_updated_deleted")
        rule.onAllNodesWithContentDescription("Імітувати офлайн").onFirst().performClick(); rule.mainClock.advanceTimeBy(1500)
        waitText("кеш, мережа недоступна", substring = true); shot("pr8_medium_offline")
    }

    @Test fun pr8Advanced() {
        open(Practice.PR8, Level.ADVANCED); rule.mainClock.advanceTimeBy(1500); waitText("Кв. ", substring = true); shot("pr8_advanced_total")
        click("B"); click("На м² ↑"); rule.waitForIdle(); waitText("Кв. 41", substring = true); shot("pr8_advanced_filter_sort")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr8AdvancedWide() {
        open(Practice.PR8, Level.ADVANCED); rule.mainClock.advanceTimeBy(1500); waitText("Кв. ", substring = true); click("На м² ↓"); rule.waitForIdle(); shot("pr8_advanced_tablet")
    }
}
