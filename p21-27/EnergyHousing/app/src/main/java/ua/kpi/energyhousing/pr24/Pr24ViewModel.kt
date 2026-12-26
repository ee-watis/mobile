package ua.kpi.energyhousing.pr24

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.files.ConsumptionRecord
import ua.kpi.energyhousing.core.files.RecordQuery
import ua.kpi.energyhousing.core.files.RecordRules
import ua.kpi.energyhousing.core.files.SampleConsumption
import ua.kpi.energyhousing.core.pdf.Block
import ua.kpi.energyhousing.core.pdf.ReportBuilder
import ua.kpi.energyhousing.core.pdf.ReportRequest
import ua.kpi.energyhousing.core.pdf.ReportSection
import ua.kpi.energyhousing.data.files.FileFormat
import ua.kpi.energyhousing.data.files.RecordFileStore
import ua.kpi.energyhousing.data.pdf.ReportFile
import ua.kpi.energyhousing.data.pdf.ReportStore

data class ReportState(
    val section: String = RecordRules.sections.first(),
    val days: Int = 7,
    val fromFile: Boolean = false,
    val request: ReportRequest = ReportRequest(),
    val tariffText: String = "4,32",
    val progress: Pair<Int, Int>? = null,
    val files: List<ReportFile> = emptyList(),
    val opened: ReportFile? = null,
    val message: Pair<String, Boolean>? = null,
) { val busy get() = progress != null }

/** Спільний ViewModel ПР24; prefix розділяє файли звітів різних рівнів. */
class ReportViewModel(private val store: ReportStore, private val records: RecordFileStore, private val prefix: String, private val clock: () -> Long) : ViewModel() {
    private val _state = MutableStateFlow(ReportState(days = if (prefix == "full") 30 else 7))
    val state = _state.asStateFlow()
    private var job: Job? = null

    init { viewModelScope.launch { refresh() } }

    fun section(s: String) = _state.update { it.copy(section = s) }
    fun days(d: Int) = _state.update { it.copy(days = d) }
    fun fromFile(on: Boolean) = _state.update { it.copy(fromFile = on) }
    fun tariff(t: String) = _state.update { it.copy(tariffText = t) }
    fun edit(f: (ReportRequest) -> ReportRequest) = _state.update { it.copy(request = f(it.request)) }
    fun toggle(s: ReportSection) = edit { it.copy(sections = if (s in it.sections) it.sections - s else it.sections + s) }
    fun open(r: ReportFile?) = _state.update { it.copy(opened = r) }
    fun report(text: String) = _state.update { it.copy(message = text to false) }
    fun uri(r: ReportFile): Uri = store.shareUri(r)

    fun basic() = generate { ReportBuilder.basic(it.section, SampleConsumption.generate(it.days, clock(), listOf(it.section))) }
    fun styled() = generate { ReportBuilder.styled(data(it)) }
    fun full() = generate {
        val q = it.request.copy(tariff = RecordRules.number(it.tariffText) ?: Double.NaN)
        q.error()?.let { e -> error(e) } // дані форми перевіряємо до читання файлу
        ReportBuilder.full(q, data(it), clock())
    }

    fun cancel() { job?.cancel() }
    fun delete(r: ReportFile) = viewModelScope.launch { store.delete(r); _state.update { it.copy(opened = it.opened.takeIf { o -> o != r }) }; refresh() }

    /** Дані з файлу ПР22 за останні N днів або демонстраційний набір. */
    private suspend fun data(s: ReportState): List<ConsumptionRecord> {
        if (!s.fromFile) return SampleConsumption.generate(s.days, clock())
        val all = records.read(FileFormat.JSON).result.records
        check(all.isNotEmpty()) { "Файл consumption.json порожній. Додайте записи у ПР22." }
        val last = all.maxOf { it.time }
        return RecordQuery(from = last - s.days * 86_400_000L).apply(all)
    }

    private fun generate(build: suspend (ReportState) -> List<Block>) {
        if (_state.value.busy) return
        job = viewModelScope.launch {
            _state.update { it.copy(progress = 0 to 1, message = null) }
            val result = try {
                val r = store.create(prefix, build(_state.value)) { d, t -> _state.update { it.copy(progress = d to t) } }
                _state.update { it.copy(opened = r) }
                "Збережено ${r.name}, сторінок: ${r.pages}" to true
            } catch (e: CancellationException) {
                _state.update { it.copy(progress = null, message = "Створення скасовано" to false) }
                throw e
            } catch (e: Exception) { (e.message ?: "Не вдалося створити PDF") to false }
            refresh()
            _state.update { it.copy(progress = null, message = result) }
        }
    }

    private suspend fun refresh() { val l = store.list(prefix); _state.update { it.copy(files = l) } }
}
