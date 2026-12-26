package ua.kpi.energyhousing

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.kpi.energyhousing.core.tariff.MeterReading
import ua.kpi.energyhousing.ui.theme.EnergyHousingTheme

/** ПР25, середній рівень: сценарії користувача на трьох екранах. Сервер замінено на FakeMeterRepository. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class Pr25UiTest {
    @get:Rule val rule = createComposeRule()
    private val repo = FakeMeterRepository()

    @Before fun setUp() { ApplicationProvider.getApplicationContext<EcoDimApplication>().container.meterRepository = repo }

    private fun open(p: Practice, l: Level) = rule.setContent { EnergyHousingTheme { EnergyHousingApp(p, l) } }
    private fun type(label: String, v: String) = rule.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(v)
    private fun click(t: String) = rule.onNodeWithText(t).performScrollTo().performClick()

    @Test fun `рахунок показує суму, а помилка введення ховає попередній результат`() {
        open(Practice.PR25, Level.BASIC)
        type("День, кВт·год", "100"); type("Ніч, кВт·год", "50"); click("Розрахувати")
        rule.onNodeWithTag("amount").assertTextEquals("540,00 грн")
        type("Ніч, кВт·год", "п'ять"); rule.onNodeWithTag("amount").assertDoesNotExist()
        click("Розрахувати"); rule.onNodeWithText("Введіть цілі числа для обох зон").assertIsDisplayed()
    }

    @Test fun `показання проходить шлях список - введення - квитанція - список`() {
        open(Practice.PR25, Level.MEDIUM)
        click("Квартира 12"); type("Нове показання", "8000"); click("Надіслати")
        rule.onNodeWithText("Менше за попереднє (8240)").assertIsDisplayed(); assertTrue(repo.sent.isEmpty())
        type("Нове показання", "8400"); click("Надіслати")
        rule.onNodeWithText("Показання прийнято").assertIsDisplayed()
        rule.onNodeWithTag("used").assertTextEquals("160 кВт·год")
        assertEquals(listOf(MeterReading(12, 8_400)), repo.sent)
        click("До списку"); rule.onNodeWithText("8400 кВт·год").assertIsDisplayed()
    }

    @Test fun `після збою список завантажується кнопкою Повторити`() {
        repo.offline = true
        open(Practice.PR25, Level.MEDIUM)
        rule.onNodeWithText("Повторити").assertIsDisplayed()
        repo.offline = false; click("Повторити")
        rule.onNodeWithText("Квартира 42").assertIsDisplayed()
    }

    @Test fun `черга лишається після збою і надсилається повторно`() {
        open(Practice.PR25, Level.ADVANCED)
        rule.onNodeWithText("Надіслати всі").assertIsNotEnabled()
        click("Зібрати показання"); rule.onNodeWithText("Надіслати всі").assertIsEnabled()
        repo.offline = true; click("Надіслати всі"); await("не надіслано: 2")
        repo.offline = false; click("Надіслати всі"); await("Прийнято: 2, не надіслано: 0")
        assertEquals(listOf(12, 42), repo.sent.map { it.apartment })
    }

    /** Паузи між спробами йдуть через delay(), тож просуваємо і годинник Compose, і головний Looper. */
    private fun await(text: String) {
        repeat(100) {
            if (rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()) return
            rule.mainClock.advanceTimeBy(100)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
        }
        throw AssertionError("Не дочекалися: $text")
    }
}
