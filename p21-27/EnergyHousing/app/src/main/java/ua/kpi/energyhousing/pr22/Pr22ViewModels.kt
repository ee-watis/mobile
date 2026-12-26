package ua.kpi.energyhousing.pr22

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.kpi.energyhousing.core.files.ConsumptionRecord
import ua.kpi.energyhousing.core.files.DayTotal
import ua.kpi.energyhousing.core.files.FileTime
import ua.kpi.energyhousing.core.files.RecordAnalytics
import ua.kpi.energyhousing.core.files.RecordQuery
import ua.kpi.energyhousing.core.files.RecordRules
import ua.kpi.energyhousing.core.files.RecordSort
import ua.kpi.energyhousing.core.files.RecordStatus
import ua.kpi.energyhousing.core.files.RowError
import ua.kpi.energyhousing.core.files.SampleConsumption
import ua.kpi.energyhousing.data.files.FileContent
import ua.kpi.energyhousing.data.files.FileFormat
import ua.kpi.energyhousing.data.files.RecordFileStore

/** Повідомлення під формою. */
data class Note(val text: String, val ok: Boolean)

/** Стан екрана одного файлу (базовий і середній рівні). */
data class FileState(
    val exists: Boolean = false,
    val raw: String = "",
    val records: List<ConsumptionRecord> = emptyList(),
    val errors: List<RowError> = emptyList(),
    val sort: RecordSort = RecordSort.DATE_DESC,
    val note: Note? = null,
) {
    val sorted get() = RecordQuery(sort = sort).apply(records)
}

data class RecordForm(
    val section: String = RecordRules.sections.first(), val time: String = "", val kwh: String = "", val powerKw: String = "",
    val status: RecordStatus = RecordStatus.NORMAL, val voltage: String = "", val temperature: String = "",
)

/** Один ViewModel для CSV (базовий) і JSON (середній): формат передається параметром. */
class RecordFileViewModel(private val store: RecordFileStore, private val format: FileFormat, private val clock: () -> Long) : ViewModel() {
    private val _state = MutableStateFlow(FileState())
    val state = _state.asStateFlow()
    private val _form = MutableStateFlow(RecordForm(time = FileTime.format(clock())))
    val form = _form.asStateFlow()

    init { reload() }

    fun edit(f: (RecordForm) -> RecordForm) = _form.update(f)
    fun sort(s: RecordSort) = _state.update { it.copy(sort = s) }
    fun reload() = run(null) { store.read(format) }

    fun save() {
        val f = _form.value
        val kwh = RecordRules.number(f.kwh)
        val kw = RecordRules.number(f.powerKw)
        val time = FileTime.parse(f.time)
        fun optional(s: String) = if (s.isBlank()) null else RecordRules.number(s)
        val error = when {
            time == null -> "час має вигляд 2026-12-24 18:00"
            f.voltage.isNotBlank() && optional(f.voltage) == null -> "напруга не є числом"
            f.temperature.isNotBlank() && optional(f.temperature) == null -> "температура не є числом"
            else -> RecordRules.error(f.section, kwh, kw)
        }
        if (error != null) { _state.update { it.copy(note = Note("Не збережено: $error", false)) }; return }
        run("Запис додано у ${format.fileName}") {
            store.append(format, ConsumptionRecord(time!!, f.section, kwh!!, kw!!, f.status, optional(f.voltage), optional(f.temperature)))
                .also { _form.update { it.copy(kwh = "", powerKw = "") } }
        }
    }

    fun remove(r: ConsumptionRecord) = run("Запис видалено") { store.save(format, _state.value.records - r) }
    fun deleteFile() = run("Файл видалено") { store.delete(format) }
    fun addSample() = run("Додано демодані за 5 днів") { store.save(format, _state.value.records + SampleConsumption.generate(5, clock())) }
    /** Навчальний інструмент dev-збірки: дописує рядок, який не можна розібрати. */
    fun corrupt() = run(null) { store.appendRaw(format, if (format == FileFormat.CSV) "2026-13-45,Секція A,багато,5\n" else "}{") }

    private fun run(done: String?, block: suspend () -> FileContent) = viewModelScope.launch {
        try {
            val c = block()
            _state.update { FileState(c.raw != null, c.raw.orEmpty(), c.result.records, c.result.errors, it.sort, done?.let { d -> Note(d, true) }) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _state.update { it.copy(note = Note(e.message ?: "Помилка роботи з файлом", false)) }
        }
    }
}

// ===================== Просунутий рівень =====================

enum class Period(val title: String, val days: Int?) { WEEK("7 днів", 7), TWO_WEEKS("14 днів", 14), MONTH("30 днів", 30), ALL("Усі", null), CUSTOM("Обрати…", null) }

data class Filters(
    val format: FileFormat = FileFormat.JSON, val period: Period = Period.MONTH, val from: Long? = null, val to: Long? = null,
    val sections: Set<String> = emptySet(), val sort: RecordSort = RecordSort.DATE_DESC,
)

data class AnalyticsState(
    val filters: Filters = Filters(), val total: Int = 0, val errors: Int = 0, val records: List<ConsumptionRecord> = emptyList(),
    val days: List<DayTotal> = emptyList(), val bySection: List<Pair<String, Double>> = emptyList(), val loading: Boolean = true,
)

/** Файл читається один раз, а фільтри лише перераховують стан через combine: графік і список завжди узгоджені. */
class Pr22AdvancedViewModel(private val store: RecordFileStore, private val clock: () -> Long) : ViewModel() {
    private val content = MutableStateFlow<Pair<FileFormat, FileContent>?>(null)
    private val filters = MutableStateFlow(Filters())
    private val _note = MutableStateFlow<Note?>(null)
    val note = _note.asStateFlow()

    val state = combine(content, filters) { c, f ->
        if (c == null || c.first != f.format) return@combine AnalyticsState(f)
        val all = c.second.result.records
        val from = when (f.period) {
            Period.CUSTOM -> f.from
            // Відлік від останнього запису, а не від сьогодні: старий файл не дасть порожнього графіка
            else -> f.period.days?.let { d -> all.maxOfOrNull { it.time }?.let { FileTime.startOfDay(it - (d - 1) * FileTime.DAY_MS) } }
        }
        val picked = RecordQuery(from, if (f.period == Period.CUSTOM) f.to else null, f.sections, f.sort).apply(all)
        AnalyticsState(f, all.size, c.second.result.errors.size, picked, RecordAnalytics.byDay(picked), RecordAnalytics.bySection(picked), false)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AnalyticsState())

    init { load() }

    fun setFormat(f: FileFormat) { filters.update { it.copy(format = f) }; load() }
    fun setPeriod(p: Period) = filters.update { it.copy(period = p) }
    fun setRange(from: Long, to: Long) = filters.update { it.copy(period = Period.CUSTOM, from = FileTime.startOfDay(from), to = FileTime.startOfDay(to) + FileTime.DAY_MS - 1) }
    fun toggleSection(s: String) = filters.update { it.copy(sections = if (s in it.sections) it.sections - s else it.sections + s) }
    fun setSort(s: RecordSort) = filters.update { it.copy(sort = s) }

    private fun load() = update(null) { store.read(it) }
    fun addDemo() = update("Створено демодані за 30 днів") { store.save(it, SampleConsumption.generate(30, clock())) }

    /** Імпорт: файл користувача перевіряється тим самим кодеком, і лише коректні записи потрапляють у сховище. */
    fun import(read: () -> String) = update(null) { f ->
        val r = f.decode(withContext(Dispatchers.IO) { read() })
        check(r.records.isNotEmpty()) { "У файлі немає коректних записів ${f.title}" }
        store.save(f, r.records).also { _note.value = Note("Імпортовано ${r.records.size}, пропущено ${r.errors.size}", r.errors.isEmpty()) }
    }

    /** Експортуються лише відфільтровані записи – те, що користувач бачить на екрані. */
    fun export(write: (String) -> Unit) = viewModelScope.launch {
        val s = state.value
        _note.value = try {
            withContext(Dispatchers.IO) { write(s.filters.format.encode(s.records)) }
            Note("Експортовано записів: ${s.records.size}", true)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Note("Не вдалося експортувати: ${e.message}", false) }
    }

    private fun update(done: String?, block: suspend (FileFormat) -> FileContent) = viewModelScope.launch {
        val f = filters.value.format
        try {
            content.value = f to block(f)
            if (done != null) _note.value = Note(done, true)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { _note.value = Note(e.message ?: "Помилка файлу", false) }
    }
}
