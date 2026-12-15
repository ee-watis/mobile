package ua.kpi.energyhousing.data.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ua.kpi.energyhousing.EcoDimApplication

/**
 * Обробник кнопок інтерактивного сповіщення (ПР18, просунутий рівень).
 * Система викликає onReceive, коли користувач натискає «Підтвердити» або «Відкласти»
 * прямо в шторці – застосунок при цьому не відкривається. Receiver змінює спільний
 * NotificationCenter, тому екран застосунку (якщо відкритий) одразу показує новий стан.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as EcoDimApplication).container
        val center = container.notificationCenter
        val id = intent.getIntExtra(EcoNotifier.EXTRA_ALERT_ID, -1)
        val alert = center.alerts.value.byId(id) ?: return
        when (intent.action) {
            EcoNotifier.ACTION_ACK -> {
                center.updateAlerts { it.acknowledge(id, "кнопка у сповіщенні") }
                center.reportAction("Зі сповіщення: підтверджено «${alert.title}»")
            }
            EcoNotifier.ACTION_SNOOZE -> {
                center.updateAlerts { it.snooze(id, System.currentTimeMillis() + EcoNotifier.SNOOZE_MS, "кнопка у сповіщенні") }
                center.reportAction("Зі сповіщення: відкладено «${alert.title}» на ${EcoNotifier.SNOOZE_MS / 1000} с")
            }
            else -> return
        }
        container.notifier.cancelAlert(id)
    }
}
