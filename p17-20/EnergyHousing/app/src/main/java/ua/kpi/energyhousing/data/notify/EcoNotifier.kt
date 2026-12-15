package ua.kpi.energyhousing.data.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ua.kpi.energyhousing.MainActivity
import ua.kpi.energyhousing.R
import ua.kpi.energyhousing.core.notify.Alert
import ua.kpi.energyhousing.core.notify.Importance
import ua.kpi.energyhousing.core.notify.NotificationCategory
import ua.kpi.energyhousing.core.notify.NotificationRecord
import ua.kpi.energyhousing.core.notify.PushMessage

/**
 * Обгортка над NotificationManager (ПР18).
 *
 * Основні кроки показу локального сповіщення:
 * 1) створити канал (NotificationChannel) – на Android 8+ без каналу сповіщення не показується;
 *    канал задає важливість (пріоритет), звук і вібрацію, а користувач може вимкнути його в налаштуваннях;
 * 2) зібрати сповіщення через NotificationCompat.Builder: іконка, заголовок, текст, пріоритет, дії;
 * 3) показати його NotificationManagerCompat.notify(id, notification). Повторний notify з тим самим id
 *    оновлює вже показане сповіщення (так у ньому відображаються актуальні дані датчика).
 * На Android 13+ потрібен дозвіл POST_NOTIFICATIONS – його запитує екран.
 */
class EcoNotifier(private val context: Context, private val center: NotificationCenter) {
    private val manager = NotificationManagerCompat.from(context)
    private var nextId = 1

    init { createChannels() }

    /** Створює канали для всіх категорій (повторне створення безпечне – Android його ігнорує). */
    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        NotificationCategory.entries.forEach { c ->
            val importance = when (c.importance) {
                Importance.LOW -> NotificationManager.IMPORTANCE_LOW
                Importance.DEFAULT -> NotificationManager.IMPORTANCE_DEFAULT
                Importance.HIGH -> NotificationManager.IMPORTANCE_HIGH
            }
            val channel = NotificationChannel(c.channelId, c.title, importance).apply {
                description = c.description
                if (c.sound) {
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build(),
                    )
                    enableVibration(c.importance == Importance.HIGH)
                } else {
                    setSound(null, null)
                }
            }
            nm.createNotificationChannel(channel)
        }
    }

    /** Чи може застосунок показувати сповіщення (дозвіл + не вимкнено в системі). */
    fun canPost(): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && manager.areNotificationsEnabled()
    }

    /** Intent, що відкриває застосунок при натисканні на сповіщення. */
    private fun openAppIntent(requestCode: Int, alertId: Int? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            alertId?.let { putExtra(EXTRA_ALERT_ID, it) }
        }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun builder(category: NotificationCategory, title: String, text: String) =
        NotificationCompat.Builder(context, category.channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(
                when (category.importance) { // пріоритет для Android 7.1 і нижче (на 8+ діє важливість каналу)
                    Importance.LOW -> NotificationCompat.PRIORITY_LOW
                    Importance.DEFAULT -> NotificationCompat.PRIORITY_DEFAULT
                    Importance.HIGH -> NotificationCompat.PRIORITY_HIGH
                },
            )
            .setCategory(if (category == NotificationCategory.REMINDER) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)

    /**
     * Просте сповіщення (базовий і середній рівні). Якщо категорію вимкнено або немає дозволу –
     * сповіщення не показується, але потрапляє в журнал із поясненням.
     * @return id показаного сповіщення або null
     */
    fun show(category: NotificationCategory, title: String, text: String, note: String? = null): Int? {
        val id = nextId++
        val reason = when {
            !center.isEnabled(category) -> "категорію вимкнено"
            !canPost() -> "немає дозволу POST_NOTIFICATIONS"
            else -> null
        }
        if (reason == null) {
            val n = builder(category, title, text).setContentIntent(openAppIntent(id)).build()
            @Suppress("MissingPermission") // дозвіл перевірено в canPost()
            manager.notify(id, n)
        }
        center.record(NotificationRecord(id, category, title, text, System.currentTimeMillis(), delivered = reason == null, note = reason ?: note))
        return if (reason == null) id else null
    }

    /** Push-повідомлення, отримане «з сервера» (аналог FirebaseMessagingService.onMessageReceived). */
    fun showPush(msg: PushMessage): Int? = show(msg.category, msg.title, msg.body, note = "push ${msg.messageId}")

    /**
     * Інтерактивне сповіщення-тривога (просунутий рівень): кнопки «Підтвердити», «Відкласти» і «Деталі».
     * Кнопки надсилають broadcast у NotificationActionReceiver – дія виконується без відкриття застосунку.
     * Усі тривоги об'єднано в групу, тож кілька сповіщень одночасно показуються згорнуто з підсумком.
     */
    fun showAlert(alert: Alert, onlyUpdate: Boolean) {
        val category = NotificationCategory.forSensor(alert.type)
        if (!canPost() || !center.alertsEnabled.value) return
        val text = "Поточне значення ${"%.1f".format(alert.value)} ${alert.type.unit} (${alert.thresholdText}). ${alert.type.description}."
        val n = builder(category, "⚠ ${alert.title}", text)
            .setContentIntent(openAppIntent(alert.id, alert.id))
            .setGroup(GROUP_ALERTS)
            .setOnlyAlertOnce(true) // оновлення значення не повторює звук
            .setOngoing(false)
            .addAction(0, "Підтвердити", actionIntent(ACTION_ACK, alert.id))
            .addAction(0, "Відкласти", actionIntent(ACTION_SNOOZE, alert.id))
            .addAction(0, "Деталі", openAppIntent(alert.id + 50_000, alert.id))
            .build()
        @Suppress("MissingPermission")
        manager.notify(alert.id, n)
        if (!onlyUpdate) {
            center.record(NotificationRecord(alert.id, category, alert.title, text, System.currentTimeMillis(), note = "інтерактивне"))
        }
        showGroupSummary()
    }

    private fun showGroupSummary() {
        val active = center.alerts.value.active
        if (active.isEmpty()) { manager.cancel(SUMMARY_ID); return }
        val style = NotificationCompat.InboxStyle().setSummaryText("ЕкоДім · тривоги")
        active.forEach { style.addLine(it.title) }
        val summary = NotificationCompat.Builder(context, NotificationCategory.VOLTAGE.channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Активних тривог: ${active.size}")
            .setStyle(style)
            .setGroup(GROUP_ALERTS)
            .setGroupSummary(true)
            .setOnlyAlertOnce(true)
            .build()
        @Suppress("MissingPermission")
        if (canPost()) manager.notify(SUMMARY_ID, summary)
    }

    /** Прибирає сповіщення тривоги (після підтвердження з UI або нормалізації значення). */
    fun cancelAlert(id: Int) {
        manager.cancel(id)
        showGroupSummary()
    }

    fun cancelAll() = manager.cancelAll()

    private fun actionIntent(action: String, alertId: Int): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_ALERT_ID, alertId)
        }
        return PendingIntent.getBroadcast(context, alertId * 10 + action.length, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val ACTION_ACK = "ua.kpi.energyhousing.action.ACK"
        const val ACTION_SNOOZE = "ua.kpi.energyhousing.action.SNOOZE"
        const val EXTRA_ALERT_ID = "alert_id"
        const val GROUP_ALERTS = "ua.kpi.energyhousing.ALERTS"
        const val SUMMARY_ID = 999
        /** Час відкладення тривоги. Для демонстрації – 30 с (у реальній системі – 10–30 хв). */
        const val SNOOZE_MS = 30_000L
    }
}
