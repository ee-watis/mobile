package ua.kpi.energyhousing.pr12

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.AppContainer
import ua.kpi.energyhousing.core.net.api.ReadingApi
import ua.kpi.energyhousing.core.net.dto.ReadingAck
import ua.kpi.energyhousing.core.net.dto.ReadingRequest
import ua.kpi.energyhousing.core.net.error.AppError
import ua.kpi.energyhousing.core.net.error.AppErrorException
import ua.kpi.energyhousing.core.net.error.ErrorEntry
import ua.kpi.energyhousing.core.net.error.ErrorLogger
import ua.kpi.energyhousing.core.net.error.ErrorMapper
import ua.kpi.energyhousing.core.net.error.FileErrorLogger
import ua.kpi.energyhousing.core.net.error.RetryPolicy
import ua.kpi.energyhousing.core.net.error.retrying
import ua.kpi.energyhousing.core.net.mock.Fault
import ua.kpi.energyhousing.core.net.mock.MockEcoDimServer
import ua.kpi.energyhousing.data.network.NetworkStatus

/** Перевірка введення: повертає запит або текст помилки. */
fun parseReading(apartment: String, value: String): Pair<ReadingRequest?, String?> {
    val apt = apartment.trim().toIntOrNull()
    val v = value.trim().replace(',', '.').toDoubleOrNull()
    return when {
        apt == null || apt !in 1..999 -> null to "Номер квартири – ціле число від 1 до 999"
        v == null || v <= 0 -> null to "Показання – додатне число, наприклад 9876,5"
        else -> ReadingRequest(apt, v) to null
    }
}

private const val OPERATION = "POST /api/readings"

// ===================== Базовий рівень =====================

data class Pr12BasicState(
    val apartment: String = "42",
    val value: String = "",
    val loading: Boolean = false,
    val result: ReadingAck? = null,
    val error: String? = null,
)

/**
 * ПР12, базовий рівень: перед запитом перевіряємо введення і наявність інтернету.
 * Якщо мережі немає – запит навіть не відправляється, а користувач бачить зрозуміле повідомлення.
 */
class Pr12BasicViewModel(private val api: ReadingApi, private val network: NetworkStatus) : ViewModel() {
    private val _state = MutableStateFlow(Pr12BasicState())
    val state = _state.asStateFlow()

    fun onApartment(v: String) = _state.update { it.copy(apartment = v, error = null) }
    fun onValue(v: String) = _state.update { it.copy(value = v, error = null) }

    fun submit() {
        val (request, inputError) = parseReading(_state.value.apartment, _state.value.value)
        if (request == null) { _state.update { it.copy(error = inputError, result = null) }; return }
        if (!network.isOnline()) { _state.update { it.copy(error = AppError.NoInternet.userMessage, result = null) }; return }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, result = null) }
            try {
                val ack = api.submit(request)
                _state.update { it.copy(loading = false, result = ack, value = "") }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = ErrorMapper.map(e).userMessage) }
            }
        }
    }
}

// ===================== Середній рівень =====================

/** Одноразові події для UI: Snackbar для тимчасових проблем, діалог – для помилок даних. */
sealed interface UiEvent {
    data class Snackbar(val message: String, val canRetry: Boolean) : UiEvent
    data class Dialog(val title: String, val message: String) : UiEvent
}

data class Pr12MediumState(
    val apartment: String = "45",
    val value: String = "",
    val loading: Boolean = false,
    val success: String? = null,
    val journal: List<ErrorEntry> = emptyList(),
)

/**
 * ПР12, середній рівень: централізована обробка помилок.
 *  1) ErrorLoggingInterceptor (OkHttp) пише в журнал КОЖНУ невдалу HTTP-відповідь і мережевий виняток;
 *  2) CoroutineExceptionHandler у ViewModel ловить усе, що «вилетіло» з корутини,
 *     перетворює через ErrorMapper і надсилає подію в UI (Snackbar або діалог).
 * Окремі методи не містять try/catch – обробка в одному місці.
 */
class Pr12MediumViewModel(
    private val api: ReadingApi,
    private val network: NetworkStatus,
    private val server: MockEcoDimServer,
    private val journal: ErrorLogger,
) : ViewModel() {
    private val _state = MutableStateFlow(Pr12MediumState(journal = journal.entries()))
    val state = _state.asStateFlow()
    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val errorHandler = CoroutineExceptionHandler { _, throwable ->
        val error = ErrorMapper.map(throwable)
        // Помилки, що виникли ДО HTTP-рівня (перевірка мережі, парсинг), інтерцептор не бачить – логуємо тут
        if (error is AppError.NoInternet && throwable is AppErrorException || error is AppError.Parsing || error is AppError.InvalidInput) {
            journal.log(ErrorEntry(System.currentTimeMillis(), OPERATION, error.kind, error.code, error.userMessage))
        }
        _state.update { it.copy(loading = false, journal = journal.entries()) }
        val event = when {
            error.transient || error is AppError.NoInternet || error is AppError.Network || error is AppError.Server ->
                UiEvent.Snackbar(error.userMessage, canRetry = true)
            else -> UiEvent.Dialog(titleFor(error), error.userMessage)
        }
        _events.trySend(event)
    }

    fun onApartment(v: String) = _state.update { it.copy(apartment = v, success = null) }
    fun onValue(v: String) = _state.update { it.copy(value = v, success = null) }

    /** Замовляє у сервера збій для наступного запиту і одразу надсилає показання. */
    fun submitWith(fault: Fault?) {
        fault?.let { server.enqueueFault(it) }
        submit()
    }

    fun submit() {
        viewModelScope.launch(errorHandler) {
            val (request, inputError) = parseReading(_state.value.apartment, _state.value.value)
            if (request == null) throw AppErrorException(AppError.InvalidInput(inputError!!))
            if (!network.isOnline()) throw AppErrorException(AppError.NoInternet)
            _state.update { it.copy(loading = true, success = null) }
            val ack = api.submit(request)
            _state.update { it.copy(loading = false, success = "Прийнято: кв. ${ack.apartment}, спожито ${ack.consumed} кВт·год", journal = journal.entries()) }
        }
    }

    fun clearJournal() { journal.clear(); _state.update { it.copy(journal = emptyList()) } }

    private fun titleFor(e: AppError) = when (e) {
        is AppError.NotFound -> "Не знайдено (404)"
        is AppError.Conflict -> "Повторне подання (409)"
        is AppError.Validation -> "Показання відхилено (422)"
        is AppError.Parsing -> "Помилка формату даних"
        is AppError.InvalidInput -> "Перевірте введення"
        else -> "Помилка"
    }
}

// ===================== Просунутий рівень =====================

/** Рядок хронології спроб. */
data class AttemptLine(val text: String, val ok: Boolean)

data class Pr12AdvancedState(
    val apartment: String = "81",
    val value: String = "",
    val loading: Boolean = false,
    val attempts: List<AttemptLine> = emptyList(),
    val outcome: String? = null,
    val outcomeOk: Boolean = false,
    val advice: String? = null,
    val log: List<ErrorEntry> = emptyList(),
    val logPath: String = "",
    val logSize: Long = 0,
)

/**
 * ПР12, просунутий рівень:
 *  - retrying(): автоматичні повтори з експоненційною затримкою лише для тимчасових збоїв
 *    (таймаут, обрив, 429, 502/503/504); 4xx і 500 не повторюються;
 *  - для кожного HTTP-коду – власне повідомлення і порада, що робити користувачу;
 *  - кожна невдала спроба записується у файл logs/errors.log (FileErrorLogger).
 */
class Pr12AdvancedViewModel(
    private val api: ReadingApi,
    private val network: NetworkStatus,
    private val server: MockEcoDimServer,
    private val fileLog: FileErrorLogger,
    private val policy: RetryPolicy = RetryPolicy(maxAttempts = 3, initialDelayMs = 500),
) : ViewModel() {
    private val _state = MutableStateFlow(Pr12AdvancedState().withLog())
    val state = _state.asStateFlow()

    fun onApartment(v: String) = _state.update { it.copy(apartment = v) }
    fun onValue(v: String) = _state.update { it.copy(value = v) }

    fun submitWith(fault: Fault?, times: Int = 1) {
        fault?.let { server.enqueueFault(it, times) }
        submit()
    }

    fun submit() {
        val (request, inputError) = parseReading(_state.value.apartment, _state.value.value)
        if (request == null) { finish(AppError.InvalidInput(inputError!!), 1); return }
        if (!network.isOnline()) { finish(AppError.NoInternet, 1); return }
        _state.update { it.copy(loading = true, attempts = emptyList(), outcome = null, advice = null) }
        viewModelScope.launch {
            var lastAttempt = 1
            try {
                val ack = retrying(policy, onRetry = { attempt, error, wait ->
                    log(error, attempt)
                    _state.update { it.copy(attempts = it.attempts + AttemptLine("Спроба $attempt: ${describe(error)} → повтор через ${wait} мс", false)) }
                }) { attempt ->
                    lastAttempt = attempt
                    api.submit(request)
                }
                _state.update {
                    it.copy(loading = false, attempts = it.attempts + AttemptLine("Спроба $lastAttempt: 200 OK", true),
                        outcome = "Показання прийнято: спожито ${ack.consumed} кВт·год", outcomeOk = true).withLog()
                }
            } catch (e: Exception) {
                finish(ErrorMapper.map(e), lastAttempt)
            }
        }
    }

    private fun finish(error: AppError, attempt: Int) {
        log(error, attempt)
        _state.update {
            it.copy(loading = false, attempts = it.attempts + AttemptLine("Спроба $attempt: ${describe(error)} — зупинено", false),
                outcome = error.userMessage, outcomeOk = false, advice = adviceFor(error)).withLog()
        }
    }

    fun clearLog() { fileLog.clear(); _state.update { it.withLog() } }

    private fun log(error: AppError, attempt: Int) =
        fileLog.log(ErrorEntry(System.currentTimeMillis(), OPERATION, error.kind, error.code, error.userMessage, attempt))

    private fun Pr12AdvancedState.withLog() = copy(log = fileLog.entries().take(8), logPath = fileLog.path, logSize = fileLog.sizeBytes)

    private fun describe(e: AppError) = when (e) {
        is AppError.Timeout -> "таймаут"
        is AppError.Network -> "обрив з'єднання"
        is AppError.NoInternet -> "немає мережі"
        is AppError.Parsing -> "некоректний JSON"
        is AppError.InvalidInput -> "помилка введення"
        else -> e.code?.let { "HTTP $it" } ?: e.kind
    }

    /** Різні поради залежно від типу помилки / HTTP-коду. */
    private fun adviceFor(e: AppError) = when (e) {
        is AppError.NoInternet -> "Увімкніть Wi-Fi або мобільні дані й повторіть."
        is AppError.Timeout, is AppError.Network -> "Зв'язок нестабільний: спробуйте пізніше."
        is AppError.BadRequest, is AppError.InvalidInput -> "Виправте введені дані."
        is AppError.Unauthorized -> "Увійдіть у кабінет повторно."
        is AppError.Forbidden -> "Зверніться до керуючого ОСББ."
        is AppError.NotFound -> "Перевірте номер квартири."
        is AppError.Conflict -> "Показання за цей місяць уже є, повторно подавати не потрібно."
        is AppError.Validation -> "Звірте цифри на лічильнику: нове значення має бути більшим."
        is AppError.TooManyRequests -> "Зачекайте хвилину перед наступною спробою."
        is AppError.Server -> if (e.transient) "Сервер перевантажений, повтори не допомогли – спробуйте за 5 хв." else "Помилку записано в журнал, її передано розробникам."
        is AppError.Parsing -> "Оновіть застосунок; помилку записано в журнал."
        is AppError.Unknown -> "Спробуйте ще раз."
    }
}

object Pr12Factories {
    fun basic(c: AppContainer) = viewModelFactory { initializer { Pr12BasicViewModel(c.readingApi, c.network) } }
    fun medium(c: AppContainer) = viewModelFactory { initializer { Pr12MediumViewModel(c.readingApi, c.network, c.server, c.errorJournal) } }
    fun advanced(c: AppContainer) = viewModelFactory { initializer { Pr12AdvancedViewModel(c.readingApi, c.network, c.server, c.fileErrorLogger) } }
}
