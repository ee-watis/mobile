package ua.kpi.ecodim.ui.apartments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.ecodim.data.remote.userMessage
import ua.kpi.ecodim.data.repository.ApartmentRepository
import ua.kpi.ecodim.data.repository.SubmitResult
import ua.kpi.ecodim.domain.Apartment
import ua.kpi.ecodim.domain.AppClock
import ua.kpi.ecodim.domain.Bill
import ua.kpi.ecodim.domain.Billing
import ua.kpi.ecodim.domain.MeterReading
import ua.kpi.ecodim.domain.MonthUsage
import ua.kpi.ecodim.domain.ReadingCheck
import ua.kpi.ecodim.domain.ReadingValidator
import ua.kpi.ecodim.domain.Tariff
import ua.kpi.ecodim.domain.now
import java.time.YearMonth

data class ReadingForm(
    val day: String = "",
    val night: String = "",
    val dayError: String? = null,
    val nightError: String? = null,
    val confirm: ReadingCheck.Suspicious? = null,
    val sending: Boolean = false,
    val message: String? = null,
)

data class ApartmentState(
    val apartment: Apartment? = null,
    val period: YearMonth,
    val previous: MeterReading? = null,
    val current: MeterReading? = null,
    val history: List<MonthUsage> = emptyList(),
    val bill: Bill? = null,
    val form: ReadingForm = ReadingForm(),
) {
    val average: Double get() = history.map { it.total }.ifEmpty { listOf(0.0) }.average()
}

class ApartmentViewModel(private val number: Int, private val repository: ApartmentRepository, clock: AppClock) : ViewModel() {
    private val period = YearMonth.from(clock.now())
    private val form = MutableStateFlow(ReadingForm())
    private val tariff = MutableStateFlow<Tariff?>(null)

    val state: StateFlow<ApartmentState> = combine(
        repository.apartments.map { l -> l.firstOrNull { it.number == number } }, repository.readings(number), tariff, form,
    ) { apartment, readings, tariff, form ->
        val history = Billing.usage(readings).takeLast(12)
        ApartmentState(
            apartment = apartment,
            period = period,
            previous = readings.lastOrNull { it.period < period },
            current = readings.firstOrNull { it.period == period },
            history = history,
            bill = history.lastOrNull()?.let { u -> tariff?.let { Billing.bill(u, it) } },
            form = form,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), ApartmentState(period = period))

    init { viewModelScope.launch { tariff.value = repository.tariff() } }

    fun edit(day: String? = null, night: String? = null) = form.update {
        it.copy(day = day ?: it.day, night = night ?: it.night,
            dayError = if (day != null) null else it.dayError, nightError = if (night != null) null else it.nightError, message = null)
    }

    fun submit() {
        val s = state.value
        if (s.form.sending) return
        val archive = s.history.filter { it.period < period }.map { it.total }
        val check = ReadingValidator.check(s.form.day, s.form.night, number, period, s.previous, if (archive.isEmpty()) 0.0 else archive.average())
        when (check) {
            is ReadingCheck.Invalid -> form.update { it.copy(dayError = check.dayError, nightError = check.nightError) }
            is ReadingCheck.Suspicious -> form.update { it.copy(confirm = check) }
            is ReadingCheck.Ok -> send(check.reading)
        }
    }

    fun confirm() { state.value.form.confirm?.let { send(it.reading) } }
    fun dismiss() = form.update { it.copy(confirm = null) }

    private fun send(reading: MeterReading) {
        form.update { it.copy(confirm = null, sending = true) }
        viewModelScope.launch {
            val result = repository.submit(reading)
            form.update { old ->
                result.fold(
                    onSuccess = { ReadingForm(message = if (it == SubmitResult.SENT) "Покази прийнято" else "Немає зв'язку. Покази збережено, вони підуть на сервер під час наступного оновлення.") },
                    onFailure = { old.copy(sending = false, message = it.userMessage()) },
                )
            }
        }
    }
}
