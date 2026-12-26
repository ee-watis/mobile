package ua.kpi.energyhousing.data.notify

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ua.kpi.energyhousing.core.notify.AlertBook
import ua.kpi.energyhousing.core.notify.NotificationCategory
import ua.kpi.energyhousing.core.notify.NotificationRecord

/**
 * Спільний стан сповіщень застосунку (ПР18). Живе в AppContainer, тож його бачать
 * і екрани (через ViewModel), і BroadcastReceiver дій зі сповіщення, і Worker.
 * Саме через нього стан сповіщень синхронізується з інтерфейсом.
 */
class NotificationCenter {
    private val _log = MutableStateFlow<List<NotificationRecord>>(emptyList())
    /** Журнал показаних (і відфільтрованих) сповіщень, найновіші – першими. */
    val log: StateFlow<List<NotificationRecord>> = _log.asStateFlow()

    private val _enabled = MutableStateFlow(NotificationCategory.entries.toSet())
    /** Увімкнені категорії (керує користувач на середньому рівні). */
    val enabled: StateFlow<Set<NotificationCategory>> = _enabled.asStateFlow()

    private val _alertsEnabled = MutableStateFlow(true)
    /** Головний перемикач тривог (просунутий рівень, домашнє завдання). */
    val alertsEnabled: StateFlow<Boolean> = _alertsEnabled.asStateFlow()

    private val _alerts = MutableStateFlow(AlertBook())
    /** Тривоги за датчиками; змінюються і з UI, і з кнопок у сповіщенні. */
    val alerts: StateFlow<AlertBook> = _alerts.asStateFlow()

    private val _lastAction = MutableStateFlow<String?>(null)
    /** Остання дія, виконана прямо зі сповіщення (для показу в UI). */
    val lastAction: StateFlow<String?> = _lastAction.asStateFlow()

    fun record(r: NotificationRecord) = _log.update { (listOf(r) + it).take(50) }

    fun clearLog() = _log.update { emptyList() }

    fun setEnabled(c: NotificationCategory, on: Boolean) = _enabled.update { if (on) it + c else it - c }

    fun isEnabled(c: NotificationCategory) = c in _enabled.value

    fun setAlertsEnabled(on: Boolean) { _alertsEnabled.value = on }

    fun updateAlerts(f: (AlertBook) -> AlertBook) = _alerts.update(f)

    fun reportAction(text: String) { _lastAction.value = text }
}
