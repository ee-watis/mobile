package ua.kpi.ecodim.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasScrollToNodeAction
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ua.kpi.ecodim.LocalContainer
import ua.kpi.ecodim.TestClock
import ua.kpi.ecodim.TestContainer
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class AppFlowTest {
    @get:Rule val compose = createComposeRule()
    private val app = TestContainer(TestClock(LocalDateTime.of(2026, 12, 23, 19, 10), tickMs = 5))

    @Before fun start() {
        compose.setContent { CompositionLocalProvider(LocalContainer provides app) { EcoDimRoot() } }
        waitFor("Навантаження комплексу")
    }

    @After fun close() = app.db.close()

    private fun waitFor(text: String) = compose.waitUntil(15_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tab(text: String) = compose.onNode(hasText(text) and isSelectable()).performClick()
    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    @Test
    fun `overview shows overload in the evening`() {
        compose.onNodeWithText("Перевищено ліміт", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Напруга").assertIsDisplayed()
    }

    @Test
    fun `resident reading is checked and sent`() {
        tab("Квартири")
        waitFor("Квартира 1")
        compose.onNodeWithText("Номер квартири").performTextInput("12")
        tap("Квартира 12")
        waitFor("Подати покази")
        tap("Подати покази")
        compose.onAllNodesWithText("Введіть показ")[0].assertIsDisplayed()
        compose.onNodeWithTag("day").performTextInput("99999")
        compose.onNodeWithTag("night").performTextInput("99999")
        tap("Подати покази")
        waitFor("Перевірте показ")
        tap("Подати")
        waitFor("Покази прийнято")
        compose.onNodeWithText("Виправити покази").assertIsDisplayed()
    }

    @Test
    fun `peak plan brings the load back under the limit`() {
        tab("Техніка")
        waitFor("Знизити пік")
        tap("Знизити пік")
        waitFor("Застосувати")
        tap("Застосувати")
        waitFor("втручання не потрібне")
        compose.onNodeWithText("Знизити пік").assertIsNotEnabled()
    }

    @Test
    fun `device can be switched off`() {
        tab("Техніка")
        waitFor("Режим роботи")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Припливна вентиляція"))
        compose.onNodeWithContentDescription("Припливна вентиляція").performClick()
        waitFor("0,0 із 12,0 кВт")
        compose.onNodeWithContentDescription("Припливна вентиляція").assertIsOff()
    }

    @Test
    fun `offline mode shows saved data with a warning`() {
        runBlocking { app.apartments.refresh() }
        compose.onNodeWithContentDescription("Налаштування").performClick()
        waitFor("Без зв'язку")
        compose.onNodeWithText("Без зв'язку").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Назад").performClick()
        waitFor("Показано останні збережені дані")
        tab("Сонце")
        waitFor("Прогноз погоди недоступний")
        compose.onNodeWithText("Генерація за добу").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `audit leads to a wasteful apartment`() {
        tab("Аудит")
        waitFor("Квартира 88")
        compose.onNodeWithText("Квартира 88").performScrollTo().performClick()
        waitFor("Споживання за рік")
        compose.onNodeWithText("Квартира 88").assertIsDisplayed()
    }
}
