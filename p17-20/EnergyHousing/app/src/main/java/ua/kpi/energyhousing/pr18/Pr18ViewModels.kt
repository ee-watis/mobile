package ua.kpi.energyhousing.pr18

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.AppContainer
import ua.kpi.energyhousing.EcoDimApplication
import ua.kpi.energyhousing.core.notify.AlertChange
import ua.kpi.energyhousing.core.notify.NotificationCategory
import ua.kpi.energyhousing.core.notify.NotificationPlanner
import ua.kpi.energyhousing.core.notify.NotificationRecord
import ua.kpi.energyhousing.core.notify.PushParser
import ua.kpi.energyhousing.core.sensors.SensorSample
import ua.kpi.energyhousing.core.sensors.SensorType
import ua.kpi.energyhousing.core.sensors.ThresholdRule
import ua.kpi.energyhousing.data.notify.EcoNotifier
import ua.kpi.energyhousing.data.notify.NotificationWorker

/** Фабрика ViewModel ПР18: дає доступ до Application і контейнера залежностей. */
inline fun <reified VM : ViewModel> pr18Factory(crossinline create: (Application, AppContainer) -> VM): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as EcoDimApplication
        create(app, app.container)
    }
}

// ===================== Базовий рівень =====================

data class Pr18BasicState(
    val title: String = "Лічильник секції A",
    val text: String = "Нове показання: 1 284,6 кВт·год. Добове споживання в межах норми.",
    val countdown: Int? = null,
    val sent: Int = 0,
)

/**
 * ПР18, базовий рівень: сповіщення за натисканням кнопки і після завершення таймера.
 * Таймер – корутина у viewModelScope з delay(1000); після нуля викликається NotificationManager.
 */
class Pr18BasicViewModel(app: Application, private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(Pr18BasicState())
    val state = _state.asStateFlow()
    /** Останнє сповіщення – з журналу спільного NotificationCenter. */
    val last: StateFlow<NotificationRecord?> = c.notificationCenter.log.map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private var timer: Job? = null

    fun onTitle(v: String) = _state.update { it.copy(title = v) }
    fun onText(v: String) = _state.update { it.copy(text = v) }

    fun showNow() {
        val s = _state.value
        c.notifier.show(NotificationCategory.REMINDER, s.title.ifBlank { "ЕкоДім" }, s.text)
        _state.update { it.copy(sent = it.sent + 1) }
    }

    fun startTimer(seconds: Int = 5) {
        timer?.cancel()
        timer = viewModelScope.launch {
            for (left in seconds downTo 1) {
                _state.update { it.copy(countdown = left) }
                delay(1000)
            }
            _state.update { it.copy(countdown = null) }
            c.notifier.show(NotificationCategory.REMINDER, "Таймер завершено", "Минуло $seconds с: час перевірити показання лічильника тепла.")
            _state.update { it.copy(sent = it.sent + 1) }
        }
    }

    fun cancelTimer() { timer?.cancel(); _state.update { it.copy(countdown = null) } }
}

// ===================== Середній рівень =====================

/** Запланована задача WorkManager для відображення в UI. */
data class PlannedItem(val title: String, val category: NotificationCategory?, val state: WorkInfo.State)

/**
 * ПР18, середній рівень: кілька каналів (категорій) з різним пріоритетом і звуком,
 * увімкнення/вимкнення категорій, планування серії сповіщень через WorkManager
 * та фільтрація журналу за категорією.
 */
class Pr18MediumViewModel(private val app: Application, private val c: AppContainer) : ViewModel() {
    val enabled = c.notificationCenter.enabled
    private val filter = MutableStateFlow<NotificationCategory?>(null)
    val journalFilter = filter.asStateFlow()

    /** Журнал, відфільтрований за обраною категорією (combine двох StateFlow). */
    val journal: StateFlow<List<NotificationRecord>> = c.notificationCenter.log.combine(filter) { log, f ->
        if (f == null) log else log.filter { it.category == f }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Стан запланованих задач – WorkManager сам повідомляє про зміни через Flow. */
    val planned: StateFlow<List<PlannedItem>> = WorkManager.getInstance(app).getWorkInfosByTagFlow(NotificationWorker.TAG)
        .map { infos ->
            infos.map { w ->
                val cat = w.tags.firstOrNull { it.startsWith("cat:") }?.removePrefix("cat:")?.let { NotificationCategory.valueOf(it) }
                PlannedItem(NotificationPlanner.demoSeries().firstOrNull { it.category == cat }?.title ?: "Сповіщення", cat, w.state)
            }.sortedBy { it.category?.ordinal ?: 99 }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setEnabled(cat: NotificationCategory, on: Boolean) = c.notificationCenter.setEnabled(cat, on)

    fun setFilter(cat: NotificationCategory?) { filter.value = cat }

    /** Планує демонстраційну серію: лише увімкнені категорії (фільтрація перед плануванням). */
    fun scheduleSeries(): Int {
        NotificationWorker.cancelAll(app)
        val list = NotificationPlanner.filter(NotificationPlanner.demoSeries(), enabled.value)
        list.forEach { NotificationWorker.schedule(app, it) }
        return list.size
    }

    /** Миттєве сповіщення обраної категорії – щоб почути звук/пріоритет каналу. */
    fun testCategory(cat: NotificationCategory) {
        val p = NotificationPlanner.demoSeries().firstOrNull { it.category == cat }
        c.notifier.show(cat, p?.title ?: "Перевірка каналу «${cat.title}»", p?.text ?: cat.description, note = "тест каналу")
    }

    fun cancelAll() = NotificationWorker.cancelAll(app)
    fun clearJournal() = c.notificationCenter.clearLog()
}

// ===================== Просунутий рівень =====================

data class Pr18AdvancedState(
    val latest: Map<SensorType, SensorSample> = emptyMap(),
    val pushJson: String? = null,
    val pushCount: Int = 0,
    val pushError: String? = null,
)

/**
 * ПР18, просунутий рівень + домашнє завдання: інтерактивні сповіщення-тривоги за даними датчиків.
 * ViewModel слухає датчики ВРП (температура, напруга, струм) і світла; кожне показання проходить
 * через AlertBook. Коли значення виходить за поріг – з'являється інтерактивне сповіщення з кнопками;
 * поки тривога активна – сповіщення оновлюється актуальним значенням; повернення в норму – сповіщення зникає.
 * Дії з UI та зі шторки змінюють той самий NotificationCenter, тому стан завжди синхронний.
 */
class Pr18AdvancedViewModel(app: Application, private val c: AppContainer) : ViewModel() {
    private val center = c.notificationCenter
    val alerts = center.alerts
    val alertsEnabled = center.alertsEnabled
    val lastAction = center.lastAction
    private val _state = MutableStateFlow(Pr18AdvancedState())
    val state = _state.asStateFlow()

    val monitored = listOf(SensorType.TEMPERATURE, SensorType.VOLTAGE, SensorType.CURRENT, SensorType.LIGHT)
    val rules: Map<SensorType, ThresholdRule> = ThresholdRule.defaults().filterKeys { it != SensorType.LIGHT }

    init {
        viewModelScope.launch {
            merge(*monitored.map { c.phoneSensors.stream(it, 700) }.toTypedArray()).collect(::onSample)
        }
    }

    private fun onSample(s: SensorSample) {
        _state.update { it.copy(latest = it.latest + (s.type to s)) }
        if (!center.alertsEnabled.value) return
        val (book, change) = center.alerts.value.onSample(s, rules[s.type], System.currentTimeMillis())
        center.updateAlerts { book }
        when (change) {
            is AlertChange.Raised -> c.notifier.showAlert(change.alert, onlyUpdate = false)
            is AlertChange.Updated -> if (change.alert.status == ua.kpi.energyhousing.core.notify.AlertStatus.ACTIVE) c.notifier.showAlert(change.alert, onlyUpdate = true)
            is AlertChange.Resolved -> c.notifier.cancelAlert(change.alert.id)
            AlertChange.None -> Unit
        }
    }

    fun acknowledge(id: Int) {
        center.updateAlerts { it.acknowledge(id, "кнопка в застосунку") }
        c.notifier.cancelAlert(id)
        center.reportAction("У застосунку: тривогу #$id підтверджено, сповіщення прибрано")
    }

    fun snooze(id: Int) {
        center.updateAlerts { it.snooze(id, System.currentTimeMillis() + EcoNotifier.SNOOZE_MS, "кнопка в застосунку") }
        c.notifier.cancelAlert(id)
        center.reportAction("У застосунку: тривогу #$id відкладено на ${EcoNotifier.SNOOZE_MS / 1000} с")
    }

    fun setAlertsEnabled(on: Boolean) {
        center.setAlertsEnabled(on)
        if (!on) {
            center.alerts.value.active.forEach { c.notifier.cancelAlert(it.id) }
            center.reportAction("Сповіщення про тривоги вимкнено")
        } else {
            center.reportAction("Сповіщення про тривоги увімкнено")
        }
    }

    /**
     * Імітація push: «сервер» формує JSON як у FCM, застосунок розбирає його (PushParser)
     * і показує локальне сповіщення у відповідному каналі – так само робить FirebaseMessagingService.
     */
    fun simulatePush() {
        val n = _state.value.pushCount
        val json = c.pushServer.demo(n)
        PushParser.parse(json)
            .onSuccess { msg ->
                c.notifier.showPush(msg)
                _state.update { it.copy(pushJson = json, pushCount = n + 1, pushError = null) }
            }
            .onFailure { e -> _state.update { it.copy(pushJson = json, pushError = e.message) } }
    }
}
