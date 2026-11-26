package ua.kpi.energyhousing

import androidx.compose.ui.test.junit4.createComposeRule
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
 * Скріншот-тести (Robolectric + Roborazzi): відмальовують екрани
 * застосунку на JVM без емулятора і зберігають PNG у build/screenshots.
 * Запуск: ./gradlew :app:recordRoborazziDebug
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class ScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private fun open(practice: Practice, level: Level) {
        rule.setContent { EnergyHousingTheme { EnergyHousingApp(practice, level) } }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private fun click(text: String) = rule.onNodeWithText(text).performClick()
    private fun type(label: String, value: String) = rule.onNodeWithText(label).performTextReplacement(value)

    // ---------- ПР1 ----------
    @Test fun pr1Basic() {
        open(Practice.PR1, Level.BASIC); shot("pr1_basic_start")
        click("Оновити дані"); click("Оновити дані"); shot("pr1_basic_updated")
    }

    @Test fun pr1Medium() {
        open(Practice.PR1, Level.MEDIUM); click("Оновити показники"); shot("pr1_medium")
    }

    @Test fun pr1Advanced() {
        open(Practice.PR1, Level.ADVANCED); shot("pr1_advanced_start")
        click("Оновити прогноз"); shot("pr1_advanced_updated")
    }

    // ---------- ПР2 ----------
    @Test fun pr2Basic() {
        open(Practice.PR2, Level.BASIC); type("Площа квартири, м²", "72"); click("Розрахувати"); shot("pr2_basic")
    }

    @Test fun pr2Medium() {
        open(Practice.PR2, Level.MEDIUM); click("Розрахувати"); shot("pr2_medium")
    }

    @Test fun pr2MediumError() {
        open(Practice.PR2, Level.MEDIUM); type("Площа, м²", "abc"); click("Розрахувати"); shot("pr2_medium_error")
    }

    @Test @Config(qualifiers = TALL_PHONE)
    fun pr2Advanced() {
        open(Practice.PR2, Level.ADVANCED); click("Розрахувати енергобаланс"); shot("pr2_advanced")
    }

    // ---------- ПР3 ----------
    @Test fun pr3Basic() {
        open(Practice.PR3, Level.BASIC); shot("pr3_basic_start")
        click("Як ми економимо?"); shot("pr3_basic_clicked")
    }

    @Test fun pr3Medium() {
        open(Practice.PR3, Level.MEDIUM); click("Ніч"); shot("pr3_medium_night")
    }

    @Test fun pr3Advanced() {
        open(Practice.PR3, Level.ADVANCED); shot("pr3_advanced_phone")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr3AdvancedWide() {
        open(Practice.PR3, Level.ADVANCED); click("Відпустка"); shot("pr3_advanced_tablet")
    }

    // ---------- ПР4 ----------
    @Test fun pr4Basic() {
        open(Practice.PR4, Level.BASIC); click("Увійти"); shot("pr4_basic_empty_error")
        type("Логін (e-mail або № квартири)", "olena@ecocity.ua"); type("Пароль", "Eco2026!")
        click("Увійти"); shot("pr4_basic_success")
    }

    @Test fun pr4Medium() {
        open(Practice.PR4, Level.MEDIUM); shot("pr4_medium_login")
        rule.onNodeWithText("Реєстрація").performClick()
        type("Ім'я", "Іван"); type("E-mail", "ivan.ecocity.ua"); type("Пароль", "Solar2026"); type("Підтвердження пароля", "Solar2025")
        click("Зареєструватися"); shot("pr4_medium_register_errors")
    }

    @Test fun pr4AdvancedLogin() {
        open(Practice.PR4, Level.ADVANCED)
        type("E-mail або № квартири", "12"); type("Пароль", "123")
        click("Увійти"); shot("pr4_advanced_login_error")
        type("Пароль", "Eco2026!")
        rule.mainClock.autoAdvance = false
        click("Увійти"); rule.mainClock.advanceTimeBy(400)
        rule.onRoot().captureRoboImage("build/screenshots/pr4_advanced_loading.png")
        rule.mainClock.advanceTimeBy(2000); rule.mainClock.autoAdvance = true
        shot("pr4_advanced_welcome")
    }

    @Test fun pr4AdvancedRegister() {
        open(Practice.PR4, Level.ADVANCED)
        click("Немає облікового запису? Зареєструватися")
        type("Ім'я та прізвище", "Дмитро Найчук"); type("E-mail", "dmytro@ecocity"); type("Кв.", "300")
        type("Пароль", "solar2026"); type("Підтвердження пароля", "solar2026")
        click("Створити обліковий запис"); shot("pr4_advanced_register_errors")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr4AdvancedWide() {
        open(Practice.PR4, Level.ADVANCED); shot("pr4_advanced_tablet")
    }
}

const val PHONE = "w400dp-h840dp-port-xhdpi"
const val TALL_PHONE = "w400dp-h1240dp-port-xhdpi"
const val TABLET_LAND = "w960dp-h600dp-land-mdpi"
