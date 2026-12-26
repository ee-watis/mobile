package ua.kpi.energyhousing

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import ua.kpi.energyhousing.core.notify.AlertChange
import ua.kpi.energyhousing.core.notify.AlertStatus
import ua.kpi.energyhousing.core.notify.NotificationCategory
import ua.kpi.energyhousing.core.notify.PushParser
import ua.kpi.energyhousing.core.sensors.SensorSample
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.core.sensors.ThresholdRule
import ua.kpi.energyhousing.data.notify.EcoNotifier
import ua.kpi.energyhousing.data.notify.NotificationActionReceiver

/** Перевірка роботи з NotificationManager (ПР18) у Robolectric: канали, сповіщення, дії, push. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class Pr18NotificationTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val c = (app as EcoDimApplication).container
    private val nm = app.getSystemService(NotificationManager::class.java)

    @Before fun grant() { shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS) }

    @Test fun channelsCreatedWithImportance() {
        c.notifier.createChannels()
        assertEquals(NotificationCategory.entries.size, nm.notificationChannels.size)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel("eco_temperature").importance)
        assertEquals(NotificationManager.IMPORTANCE_LOW, nm.getNotificationChannel("eco_system").importance)
        assertNull(nm.getNotificationChannel("eco_system").sound)
    }

    @Test fun simpleNotificationHasTitleAndText() {
        val id = c.notifier.show(NotificationCategory.REMINDER, "Заголовок", "Текст")!!
        val n = shadowOf(nm).getNotification(id)
        assertEquals("Заголовок", shadowOf(n).contentTitle)
        assertEquals("Текст", shadowOf(n).contentText)
        assertEquals("eco_reminder", n.channelId)
    }

    @Test fun disabledCategoryIsNotShown() {
        c.notificationCenter.setEnabled(NotificationCategory.SYSTEM, false)
        assertNull(c.notifier.show(NotificationCategory.SYSTEM, "x", "y"))
        assertEquals(0, shadowOf(nm).size())
        assertTrue(c.notificationCenter.log.value.first().note!!.contains("вимкнено"))
    }

    @Test fun noPermissionNoNotification() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertNull(c.notifier.show(NotificationCategory.REMINDER, "x", "y"))
    }

    @Test fun interactiveAlertAndActionFromShade() {
        val rule = ThresholdRule(SensorType.VOLTAGE, 207f, 253f)
        val (book, change) = c.notificationCenter.alerts.value.onSample(SensorSample(SensorType.VOLTAGE, listOf(258f), 1), rule, 0)
        c.notificationCenter.updateAlerts { book }
        val alert = (change as AlertChange.Raised).alert
        c.notifier.showAlert(alert, onlyUpdate = false)
        val n = shadowOf(nm).getNotification(alert.id)
        assertNotNull(n)
        assertEquals(listOf("Підтвердити", "Відкласти", "Деталі"), n.actions.map { it.title.toString() })
        assertEquals(EcoNotifier.GROUP_ALERTS, n.group)
        // натискання «Відкласти» у шторці
        NotificationActionReceiver().onReceive(app, Intent(EcoNotifier.ACTION_SNOOZE).putExtra(EcoNotifier.EXTRA_ALERT_ID, alert.id))
        assertEquals(AlertStatus.SNOOZED, c.notificationCenter.alerts.value.byId(alert.id)!!.status)
        assertNull(shadowOf(nm).getNotification(alert.id))
        assertTrue(c.notificationCenter.lastAction.value!!.startsWith("Зі сповіщення"))
    }

    @Test fun pushIsShownInItsChannel() {
        val msg = PushParser.parse(c.pushServer.demo(1)).getOrThrow()
        val id = c.notifier.showPush(msg)!!
        assertEquals("eco_voltage", shadowOf(nm).getNotification(id).channelId)
    }
}
