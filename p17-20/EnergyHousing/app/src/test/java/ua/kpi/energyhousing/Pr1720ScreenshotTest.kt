package ua.kpi.energyhousing

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Looper
import java.time.Duration
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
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
import ua.kpi.energyhousing.data.notify.EcoNotifier
import ua.kpi.energyhousing.data.notify.NotificationActionReceiver
import ua.kpi.energyhousing.data.notify.NotificationWorker
import ua.kpi.energyhousing.ui.theme.EnergyHousingTheme

/**
 * Скріншот-тести ПР17–ПР20 (Robolectric + Roborazzi). У Robolectric апаратних датчиків немає,
 * тож застосунок автоматично бере детермінований імітатор SensorSimulator – показання відтворювані.
 * Потоки з delay() просуваються віртуальним годинником Compose.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class Pr1720ScreenshotTest {

    @get:Rule(order = 0)
    val rule = createComposeRule()

    @get:Rule(order = 1)
    val onFail = object : TestWatcher() {
        override fun failed(e: Throwable?, description: Description) {
            runCatching { rule.onRoot().captureRoboImage("build/fail/${description.methodName}.png") }
        }
    }

    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val container get() = (app as EcoDimApplication).container

    @Before fun setUp() {
        // WorkManager у тестовому режимі: задачі виконуються синхронно, затримку «завершуємо» вручну
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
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
    private fun clickDesc(desc: String, i: Int = 0) = rule.onAllNodesWithContentDescription(desc)[i].performClick()

    private fun waitText(text: String, substring: Boolean = true) {
        val deadline = System.currentTimeMillis() + 60_000
        while (rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isEmpty()) {
            check(System.currentTimeMillis() < deadline) { "Не дочекалися тексту: $text" }
            tick()
        }
        rule.waitForIdle()
    }

    /** 200 мс віртуального часу: годинник Compose + головний Looper Robolectric (delay() у viewModelScope). */
    private fun tick() {
        rule.mainClock.advanceTimeBy(200)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        Thread.sleep(5)
    }

    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) { tick(); left -= 200 }
        rule.waitForIdle()
    }

    private val sliders = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
    private fun setSlider(index: Int, value: Float) =
        rule.onAllNodes(sliders)[index].performSemanticsAction(SemanticsActions.SetProgress) { it(value) }

    // ---------- ПР17 ----------
    @Test fun pr17Basic() {
        open(Practice.PR17, Level.BASIC); waitText("отримано 14"); shot("pr17_basic")
        click("Надіслати хибне значення"); waitText("Показання відкинуто"); advance(4_000); shot("pr17_basic_invalid")
        click("Пауза"); waitText("на паузі")
    }

    @Test @Config(qualifiers = TALL_PHONE)
    fun pr17Medium() {
        open(Practice.PR17, Level.MEDIUM); waitText("оновлень: 12"); shot("pr17_medium")
    }

    @Test @Config(qualifiers = TALL_PHONE)
    fun pr17Advanced() {
        open(Practice.PR17, Level.ADVANCED); waitText("Рядків: 4"); advance(9_000); shot("pr17_advanced")
        click("Лише перевищення"); click("Значення ↓"); advance(400); shot("pr17_advanced_filtered")
        click("Освітленість"); click("Гіроскоп"); click("Лише перевищення"); click("Тип: Гіроскоп"); advance(3_000); shot("pr17_advanced_selected")
        click("Пауза"); waitText("Продовжити")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr17AdvancedWide() {
        open(Practice.PR17, Level.ADVANCED); click("Акселерометр"); advance(9_000); shot("pr17_advanced_tablet")
        click("Пауза"); waitText("Продовжити")
    }

    // ---------- ПР18 ----------
    @Test fun pr18Basic() {
        open(Practice.PR18, Level.BASIC); click("Показати зараз"); waitText("Надіслано сповіщень: 1"); shot("pr18_basic_now")
        click("Таймер 5 с"); advance(2_100); shot("pr18_basic_timer")
        waitText("Таймер завершено"); shot("pr18_basic_timer_done")
        val nm = shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        check(nm.allNotifications.size == 2) { "очікувалося 2 сповіщення, є ${nm.allNotifications.size}" }
    }

    @Test @Config(qualifiers = TALL_PHONE)
    fun pr18Medium() {
        open(Practice.PR18, Level.MEDIUM)
        click("Системні (тихі)") // вимикаємо категорію – її сповіщення не плануються
        click("Запланувати серію"); waitText("У черзі WorkManager: 3"); shot("pr18_medium_planned")
        // «Минає» затримка кожної задачі – WorkManager виконує NotificationWorker
        val wm = WorkManager.getInstance(app)
        val driver = WorkManagerTestInitHelper.getTestDriver(app)!!
        wm.getWorkInfosByTag(NotificationWorker.TAG).get().forEach { driver.setInitialDelayMet(it.id) }
        waitText("Журнал (3)"); advance(600); shot("pr18_medium_delivered")
        click("Тест"); click("Напруга"); waitText("Журнал (1)"); shot("pr18_medium_filtered")
    }

    @Test @Config(qualifiers = TALL_PHONE)
    fun pr18Advanced() {
        open(Practice.PR18, Level.ADVANCED); waitText("Тривоги (2 активних)"); shot("pr18_advanced_alerts")
        val nm = shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        val alertNotes = nm.allNotifications.filter { it.actions?.size == 3 }
        check(alertNotes.size == 2) { "очікувалося 2 інтерактивні сповіщення, є ${alertNotes.size}" }
        // Імітуємо натискання «Підтвердити» у шторці: система надсилає broadcast у NotificationActionReceiver
        val id = container.notificationCenter.alerts.value.active.first().id
        NotificationActionReceiver().onReceive(app, Intent(EcoNotifier.ACTION_ACK).putExtra(EcoNotifier.EXTRA_ALERT_ID, id))
        waitText("Зі сповіщення: підтверджено"); shot("pr18_advanced_from_notification")
        click("Імітувати push"); waitText("osbb-0001"); shot("pr18_advanced_push")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr18AdvancedWide() {
        open(Practice.PR18, Level.ADVANCED); waitText("Тривоги (2 активних)")
        click("Відкласти"); click("Імітувати push"); waitText("osbb-0001"); shot("pr18_advanced_tablet")
    }

    // ---------- ПР19 ----------
    @Test fun pr19Basic() {
        open(Practice.PR19, Level.BASIC); advance(1_000); shot("pr19_basic")
        click("Наживо"); waitText("нових годин: 6"); shot("pr19_basic_live")
        click("Зупинити")
    }

    @Test fun pr19Medium() {
        open(Practice.PR19, Level.MEDIUM); advance(1_000); shot("pr19_medium")
        rule.onNodeWithTag("zoneChart").performTouchInput {
            val left = 44.dp.toPx()
            click(Offset(left + (width - left) * (3.5f / 7f), height * 0.6f))
        }
        waitText("Зростання на"); shot("pr19_medium_tooltip")
        click("За спаданням"); rule.onAllNodesWithText("Світло").onFirst().performScrollTo().performClick(); waitText("Економія"); advance(800); shot("pr19_medium_sorted")
    }

    @Test fun pr19Advanced() {
        open(Practice.PR19, Level.ADVANCED); advance(1_000); shot("pr19_advanced_week")
        click("Місяць"); click("+"); click("▶"); advance(1_000); shot("pr19_advanced_month_zoom")
        click("Доба"); click("Лінія тренду"); advance(1_000); shot("pr19_advanced_day")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr19AdvancedWide() {
        open(Practice.PR19, Level.ADVANCED); click("Місяць"); advance(1_000); shot("pr19_advanced_tablet")
    }

    // ---------- ПР20 ----------
    @Test fun pr20Basic() {
        open(Practice.PR20, Level.BASIC); waitText("оновлень 20"); shot("pr20_basic")
    }

    @Test fun pr20Medium() {
        open(Practice.PR20, Level.MEDIUM); advance(3_000); shot("pr20_medium")
        click("Калібрувати"); advance(2_000); shot("pr20_medium_calibrated")
    }

    @Test @Config(qualifiers = TALL_PHONE)
    fun pr20Advanced() {
        open(Practice.PR20, Level.ADVANCED); advance(3_000); shot("pr20_advanced")
        clickDesc("Акселерометр колір", 3); clickDesc("Гіроскоп колір", 2)
        setSlider(0, 2f); setSlider(1, 12f); clickSub("Сітка"); advance(2_000); shot("pr20_advanced_custom")
    }

    @Test @Config(qualifiers = TABLET_LAND)
    fun pr20AdvancedWide() {
        open(Practice.PR20, Level.ADVANCED); advance(3_000); shot("pr20_advanced_tablet")
    }
}
