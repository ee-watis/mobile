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
/** Окремий клас: реальна гілка GPS (LocationManager) з імітованою позицією Robolectric. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = PHONE)
class Pr16GpsTest {
    @get:Rule val rule = createComposeRule()

    private fun waitText(text: String) {
        val deadline = System.currentTimeMillis() + 20_000
        while (rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isEmpty()) {
            check(System.currentTimeMillis() < deadline) { "Не дочекалися тексту: $text" }
            rule.mainClock.advanceTimeBy(200)
            Thread.sleep(20)
        }
        rule.waitForIdle()
    }

    /** Дозвіл надано, а LocationManager віддає імітовану GPS-позицію – перевіряємо реальну гілку коду. */
    @Test fun pr16BasicGps() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        shadowOf(lm).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        val fix = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 50.44212; longitude = 30.44995; accuracy = 12f; time = System.currentTimeMillis(); elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
        }
        shadowOf(lm).setLastKnownLocation(LocationManager.GPS_PROVIDER, fix)   // «остання відома позиція»
        rule.setContent { EnergyHousingTheme { EnergyHousingApp(Practice.PR16, Level.BASIC) } }; waitText("GPS / мережа")
        shadowOf(lm).simulateLocation(fix)
        waitText("±12 м"); rule.mainClock.advanceTimeBy(500); rule.waitForIdle(); rule.onRoot().captureRoboImage("build/screenshots/pr16_basic_gps.png")
    }

}
