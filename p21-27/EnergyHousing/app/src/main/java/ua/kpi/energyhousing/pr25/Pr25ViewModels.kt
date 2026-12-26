package ua.kpi.energyhousing.pr25

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.net.error.ErrorMapper
import ua.kpi.energyhousing.core.tariff.Apartment
import ua.kpi.energyhousing.core.tariff.Bill
import ua.kpi.energyhousing.core.tariff.BillingCalculator
import ua.kpi.energyhousing.core.tariff.MeterReading
import ua.kpi.energyhousing.core.tariff.MeterRepository
import ua.kpi.energyhousing.core.tariff.MeterRules
import ua.kpi.energyhousing.core.tariff.SyncEngine
import ua.kpi.energyhousing.core.tariff.SyncState

// ===================== Базовий рівень =====================

data class BillState(val day: String = "", val night: String = "", val heating: Boolean = false, val error: String? = null, val bill: Bill? = null)

class Pr25BasicViewModel : ViewModel() {
    private val _state = MutableStateFlow(BillState())
    val state = _state.asStateFlow()
    fun edit(f: (BillState) -> BillState) = _state.update { f(it).copy(error = null, bill = null) }

    fun calculate() = _state.update { s ->
        val d = s.day.trim().toIntOrNull()
        val n = s.night.trim().toIntOrNull()
        when {
            d == null || n == null -> s.copy(error = "Введіть цілі числа для обох зон", bill = null)
            d < 0 || n < 0 || d > MeterRules.MAX_VALUE || n > MeterRules.MAX_VALUE -> s.copy(error = "Споживання має бути від 0 до ${MeterRules.MAX_VALUE}", bill = null)
            else -> s.copy(error = null, bill = BillingCalculator.bill(d, n, s.heating))
        }
    }
}

// ===================== Середній рівень =====================

data class MetersState(
    val loading: Boolean = true, val loadError: String? = null, val apartments: List<Apartment> = emptyList(),
    val input: String = "", val inputError: String? = null, val sending: Boolean = false, val sent: Pair<Apartment, Int>? = null,
)

/** Залежить лише від інтерфейсу MeterRepository, тому UI-тест підставляє замість сервера фейк. */
class Pr25MediumViewModel(private val repo: MeterRepository) : ViewModel() {
    private val _state = MutableStateFlow(MetersState())
    val state = _state.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, loadError = null) }
        try {
            val l = repo.apartments()
            _state.update { it.copy(loading = false, apartments = l) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _state.update { it.copy(loading = false, loadError = ErrorMapper.map(e).userMessage) }
        }
    }

    fun start() = _state.update { it.copy(input = "", inputError = null, sent = null) }
    fun type(t: String) = _state.update { it.copy(input = t, inputError = null) }

    fun submit(a: Apartment) {
        if (_state.value.sending) return // подвійне натискання не надсилає показання двічі
        val text = _state.value.input
        MeterRules.error(a.previous, text)?.let { e -> _state.update { it.copy(inputError = e) }; return }
        val value = text.trim().toInt()
        viewModelScope.launch {
            _state.update { it.copy(sending = true) }
            try {
                repo.send(MeterReading(a.number, value))
                _state.update { s -> s.copy(sending = false, sent = a to value, apartments = s.apartments.map { if (it.number == a.number) it.copy(previous = value) else it }) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.update { it.copy(sending = false, inputError = ErrorMapper.map(e).userMessage) }
            }
        }
    }
}

// ===================== Просунутий рівень =====================

data class QueueState(val queue: List<MeterReading> = emptyList(), val sync: SyncState = SyncState.Idle, val sent: Set<Int> = emptySet(), val error: String? = null)

/** Черга показань: невдалі записи лишаються в черзі, і їх можна надіслати повторно. */
class Pr25AdvancedViewModel(private val repo: MeterRepository, private val engine: SyncEngine = SyncEngine(repo, retryable = { ErrorMapper.map(it).transient })) : ViewModel() {
    private val _state = MutableStateFlow(QueueState())
    val state = _state.asStateFlow()

    fun fill() = viewModelScope.launch {
        try {
            val l = repo.apartments().map { MeterReading(it.number, it.previous + 120 + it.number) }
            _state.update { s -> s.copy(queue = l.filter { it.apartment !in s.sent }, sync = SyncState.Idle, error = null) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { _state.update { it.copy(error = ErrorMapper.map(e).userMessage) } }
    }

    fun sync() {
        if (_state.value.sync is SyncState.Sending || _state.value.queue.isEmpty()) return
        viewModelScope.launch {
            engine.sync(_state.value.queue).collect { st ->
                _state.update { s ->
                    if (st is SyncState.Finished) s.copy(sync = st, queue = st.failed, sent = s.sent + st.sent.map { it.apartment }) else s.copy(sync = st)
                }
            }
        }
    }
}
