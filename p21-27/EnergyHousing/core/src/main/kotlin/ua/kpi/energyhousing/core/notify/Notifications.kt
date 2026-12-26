package ua.kpi.energyhousing.core.notify

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import ua.kpi.energyhousing.core.sensors.SensorSample
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.core.sensors.ThresholdRule
import ua.kpi.energyhousing.core.sensors.ThresholdStatus

/** Важливість каналу (відповідає NotificationManager.IMPORTANCE_*). */
enum class Importance(val title: String) { LOW("низька, без звуку"), DEFAULT("звичайна"), HIGH("висока, спливає") }

/**
 * ПР18: категорії сповіщень. Кожна категорія – окремий канал (Notification Channel)
 * зі своїм пріоритетом і звуком; користувач може вимкнути будь-яку з них.
 */
enum class NotificationCategory(
    val channelId: String,
    val title: String,
    val description: String,
    val importance: Importance,
    val sound: Boolean,
) {
    TEMPERATURE("eco_temperature", "Повідомлення про температуру", "Перегрів щитової, ІТП, температура в квартирах", Importance.HIGH, true),
    VOLTAGE("eco_voltage", "Напруга і струм мережі", "Вихід напруги за межі 207–253 В, перевантаження вводу", Importance.HIGH, true),
    REMINDER("eco_reminder", "Нагадування про подію", "Передача показань, огляд обладнання, збори ОСББ", Importance.DEFAULT, true),
    SYSTEM("eco_system", "Системні (тихі)", "Синхронізація даних, звіти, оновлення застосунку", Importance.LOW, false),
    PUSH("eco_push", "Push від ОСББ", "Повідомлення, що надходять із сервера керуючої компанії", Importance.DEFAULT, true);

    companion object {
        /** Категорія для події датчика. */
        fun forSensor(type: SensorType): NotificationCategory = when (type) {
            SensorType.TEMPERATURE -> TEMPERATURE
            SensorType.VOLTAGE, SensorType.CURRENT -> VOLTAGE
            else -> SYSTEM
        }
    }
}

/** Запис журналу сповіщень (те, що застосунок показав користувачу). */
data class NotificationRecord(
    val id: Int,
    val category: NotificationCategory,
    val title: String,
    val text: String,
    val timeMs: Long,
    val delivered: Boolean = true,
    val note: String? = null,
)

/** Заплановане сповіщення (середній рівень ПР18). */
data class PlannedNotification(
    val category: NotificationCategory,
    val delaySec: Long,
    val title: String,
    val text: String,
)

object NotificationPlanner {
    /** Демонстраційна серія для житлового комплексу: кілька сповіщень різних категорій. */
    fun demoSeries(): List<PlannedNotification> = listOf(
        PlannedNotification(NotificationCategory.TEMPERATURE, 5, "Щитова секції A: 46 °C", "Температура перевищила 45 °C. Перевірте вентиляцію щитової."),
        PlannedNotification(NotificationCategory.VOLTAGE, 10, "Напруга вводу 256 В", "Напруга вища за 253 В. Можливе спрацювання реле захисту."),
        PlannedNotification(NotificationCategory.REMINDER, 15, "Передайте показання до 20-го", "Нагадування: показання лічильників тепла і води за грудень."),
        PlannedNotification(NotificationCategory.SYSTEM, 20, "Дані синхронізовано", "Добовий звіт енергоспоживання сформовано."),
    )

    /** Лишає тільки сповіщення увімкнених категорій. */
    fun filter(planned: List<PlannedNotification>, enabled: Set<NotificationCategory>) = planned.filter { it.category in enabled }
}

// ===================== Просунутий рівень: центр тривог =====================

enum class AlertStatus(val title: String) {
    ACTIVE("активна"),
    ACKNOWLEDGED("підтверджено"),
    SNOOZED("відкладено"),
    RESOLVED("значення в нормі"),
}

/** Тривога за датчиком. Одна тривога на тип датчика; оновлюється при нових показаннях. */
data class Alert(
    val id: Int,
    val type: SensorType,
    val value: Float,
    val status: AlertStatus,
    val thresholdText: String,
    val raisedAtMs: Long,
    val snoozedUntilMs: Long? = null,
    val acknowledgedVia: String? = null,
) {
    val title: String get() = "${type.title}: ${"%.1f".format(value)} ${type.unit}"
}

/** Що змінилося після обробки показання – UI/сповіщення реагують на це. */
sealed interface AlertChange {
    data class Raised(val alert: Alert) : AlertChange
    data class Updated(val alert: Alert) : AlertChange
    data class Resolved(val alert: Alert) : AlertChange
    data object None : AlertChange
}

/**
 * Чиста (без Android) модель центру тривог. Вміє:
 *  – підняти тривогу при виході значення за поріг;
 *  – оновлювати значення активної тривоги (у сповіщенні видно актуальні дані датчика);
 *  – не «спамити»: підтверджена тривога не піднімається знову, поки значення не повернеться в норму;
 *  – відкласти тривогу на час snooze (після нього вона знову стає активною);
 *  – закрити тривогу, коли значення повернулося в норму.
 * Стан незмінний (immutable): кожна операція повертає новий AlertBook.
 */
data class AlertBook(val alerts: Map<SensorType, Alert> = emptyMap(), val nextId: Int = 1000) {

    fun onSample(sample: SensorSample, rule: ThresholdRule?, nowMs: Long): Pair<AlertBook, AlertChange> {
        if (rule == null) return this to AlertChange.None
        val status = rule.status(sample.value)
        val existing = alerts[sample.type]
        val limit = when (status) {
            ThresholdStatus.HIGH -> "поріг ${rule.max} ${sample.type.unit}"
            ThresholdStatus.LOW -> "мінімум ${rule.min} ${sample.type.unit}"
            ThresholdStatus.NORMAL -> existing?.thresholdText ?: ""
        }
        if (status == ThresholdStatus.NORMAL) {
            if (existing == null || existing.status == AlertStatus.RESOLVED) return this to AlertChange.None
            val resolved = existing.copy(value = sample.value, status = AlertStatus.RESOLVED, snoozedUntilMs = null)
            return copy(alerts = alerts + (sample.type to resolved)) to AlertChange.Resolved(resolved)
        }
        // Значення поза нормою
        return when {
            existing == null || existing.status == AlertStatus.RESOLVED -> {
                val a = Alert(nextId, sample.type, sample.value, AlertStatus.ACTIVE, limit, nowMs)
                copy(alerts = alerts + (sample.type to a), nextId = nextId + 1) to AlertChange.Raised(a)
            }
            existing.status == AlertStatus.SNOOZED && existing.snoozedUntilMs != null && nowMs >= existing.snoozedUntilMs -> {
                val a = existing.copy(value = sample.value, status = AlertStatus.ACTIVE, snoozedUntilMs = null, thresholdText = limit)
                copy(alerts = alerts + (sample.type to a)) to AlertChange.Raised(a)
            }
            else -> {
                val a = existing.copy(value = sample.value, thresholdText = limit)
                copy(alerts = alerts + (sample.type to a)) to AlertChange.Updated(a)
            }
        }
    }

    fun acknowledge(id: Int, via: String): AlertBook = mapById(id) { it.copy(status = AlertStatus.ACKNOWLEDGED, acknowledgedVia = via, snoozedUntilMs = null) }

    fun snooze(id: Int, untilMs: Long, via: String): AlertBook = mapById(id) { it.copy(status = AlertStatus.SNOOZED, snoozedUntilMs = untilMs, acknowledgedVia = via) }

    fun byId(id: Int): Alert? = alerts.values.firstOrNull { it.id == id }

    val active: List<Alert> get() = alerts.values.filter { it.status == AlertStatus.ACTIVE }.sortedBy { it.raisedAtMs }

    private fun mapById(id: Int, f: (Alert) -> Alert): AlertBook {
        val entry = alerts.entries.firstOrNull { it.value.id == id } ?: return this
        return copy(alerts = alerts + (entry.key to f(entry.value)))
    }
}

// ===================== Push-повідомлення =====================

/** Розібране push-повідомлення. */
data class PushMessage(
    val messageId: String,
    val title: String,
    val body: String,
    val category: NotificationCategory,
    val data: Map<String, String>,
)

/**
 * Імітація сервера push-повідомлень (аналог Firebase Cloud Messaging).
 * Формує JSON у форматі FCM HTTP v1 (message → notification + data).
 * Справжній FCM надсилає такий самий JSON, а застосунок отримує його в
 * FirebaseMessagingService.onMessageReceived().
 */
class MockPushServer(private val gson: Gson = Gson()) {
    private var counter = 0

    fun compose(title: String, body: String, category: NotificationCategory, data: Map<String, String> = emptyMap()): String {
        counter++
        val json = JsonObject().apply {
            add("message", JsonObject().apply {
                addProperty("token", "demo-device-token")
                add("notification", JsonObject().apply {
                    addProperty("title", title)
                    addProperty("body", body)
                })
                add("data", JsonObject().apply {
                    addProperty("message_id", "osbb-%04d".format(counter))
                    addProperty("category", category.name)
                    data.forEach { (k, v) -> addProperty(k, v) }
                })
                add("android", JsonObject().apply {
                    addProperty("priority", if (category.importance == Importance.HIGH) "HIGH" else "NORMAL")
                    add("notification", JsonObject().apply { addProperty("channel_id", category.channelId) })
                })
            })
        }
        return gson.toJson(json)
    }

    /** Демонстраційні повідомлення ОСББ. */
    fun demo(index: Int): String = when (index % 3) {
        0 -> compose("Планове відключення гарячої води", "18.12 з 9:00 до 15:00 – промивка теплообмінника ІТП секції B.", NotificationCategory.PUSH, mapOf("section" to "B"))
        1 -> compose("Пікове навантаження мережі", "З 18:00 до 21:00 діє пиковий тариф. Відкладіть прання і зарядку EV.", NotificationCategory.VOLTAGE, mapOf("tariff" to "peak"))
        else -> compose("Збори ОСББ у четвер", "Питання: модернізація СЕС на даху секції C. Початок о 19:00.", NotificationCategory.REMINDER)
    }
}

/** Розбір JSON push-повідомлення з перевіркою обов'язкових полів. */
object PushParser {
    fun parse(json: String): Result<PushMessage> = runCatching {
        val root = JsonParser.parseString(json).asJsonObject
        val msg = root.getAsJsonObject("message") ?: error("немає поля message")
        val n = msg.getAsJsonObject("notification") ?: error("немає поля notification")
        val title = n.get("title")?.asString?.takeIf { it.isNotBlank() } ?: error("порожній title")
        val body = n.get("body")?.asString ?: ""
        val data = msg.getAsJsonObject("data")?.entrySet()?.associate { it.key to it.value.asString } ?: emptyMap()
        val category = data["category"]?.let { c -> NotificationCategory.entries.firstOrNull { it.name == c } } ?: NotificationCategory.PUSH
        PushMessage(data["message_id"] ?: "unknown", title, body, category, data)
    }
}
