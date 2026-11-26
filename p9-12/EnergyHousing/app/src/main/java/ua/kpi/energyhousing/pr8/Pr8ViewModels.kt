package ua.kpi.energyhousing.pr8

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.AppContainer
import ua.kpi.energyhousing.data.db.EnergyParameter
import ua.kpi.energyhousing.data.db.ReadingEntity
import ua.kpi.energyhousing.data.repository.ApartmentStats
import ua.kpi.energyhousing.data.repository.EnergyParameterRepository
import ua.kpi.energyhousing.data.repository.HousingRepository
import ua.kpi.energyhousing.data.repository.ReadingRepository
import ua.kpi.energyhousing.data.repository.SectionSummary
import ua.kpi.energyhousing.data.repository.StatsSort
import ua.kpi.energyhousing.data.repository.TariffInfo
import ua.kpi.energyhousing.data.repository.TariffRepository

// ---------------- Базовий рівень ----------------

/** ViewModel базового рівня: список із Room як StateFlow і додавання нового значення. */
class Pr8BasicViewModel(private val repo: EnergyParameterRepository) : ViewModel() {
    val items: StateFlow<List<EnergyParameter>> =
        repo.parameters.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Повертає true, якщо значення прийнято (тоді UI очищає поле). */
    fun add(text: String): Boolean {
        val v = text.replace(',', '.').toDoubleOrNull()
        if (v == null || v < 0) { _error.value = "Введіть невід'ємне число"; return false }
        _error.value = null
        viewModelScope.launch { repo.add(v) }
        return true
    }
}

// ---------------- Середній рівень ----------------

/** Форма редагування показання (null у editing – новий запис). */
data class ReadingForm(val editing: ReadingEntity? = null, val apartment: String = "", val month: String = "2026-11", val kwh: String = "")

/**
 * ViewModel середнього рівня: пошук (flatMapLatest по тексту запиту),
 * додавання/оновлення/видалення, тариф з двох джерел (мережа + кеш Room).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Pr8MediumViewModel(private val readings: ReadingRepository, private val tariffs: TariffRepository, seed: suspend () -> Unit) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Кожна зміна запиту перемикає підписку на новий Flow з DAO. */
    val items: StateFlow<List<ReadingEntity>> = _query.flatMapLatest { readings.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _form = MutableStateFlow(ReadingForm())
    val form: StateFlow<ReadingForm> = _form.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _tariff = MutableStateFlow<TariffInfo?>(null)
    val tariff: StateFlow<TariffInfo?> = _tariff.asStateFlow()

    init {
        viewModelScope.launch { seed(); _tariff.value = tariffs.current() }
    }

    fun setQuery(q: String) { _query.value = q }
    fun updateForm(f: ReadingForm) { _form.value = f }
    fun edit(r: ReadingEntity) { _form.value = ReadingForm(r, r.apartment.toString(), r.month, r.kwh.toString()); _message.value = null }
    fun cancelEdit() { _form.value = ReadingForm() }

    fun refreshTariff(offline: Boolean) = viewModelScope.launch {
        tariffs.remote.failNext = offline
        _tariff.value = tariffs.current(forceRefresh = true)
    }

    fun save() = viewModelScope.launch {
        val f = _form.value
        val apt = f.apartment.toIntOrNull(); val kwh = f.kwh.replace(',', '.').toDoubleOrNull()
        val err = if (apt == null || kwh == null) "Заповніть квартиру і показання числами" else readings.save(f.editing, apt, f.month.trim(), kwh)
        _message.value = err ?: if (f.editing == null) "Показання додано" else "Показання оновлено"
        if (err == null) _form.value = ReadingForm()
    }

    fun delete(r: ReadingEntity) = viewModelScope.launch { readings.delete(r); _message.value = "Видалено: кв. ${r.apartment}, ${r.month}" }
}

// ---------------- Просунутий рівень ----------------

/** Стан екрана аналітики. */
data class AnalyticsState(
    val loading: Boolean = true,
    val error: String? = null,
    val sectionFilter: Int? = null,
    val sort: StatsSort = StatsSort.TOTAL,
    val tariff: TariffInfo? = null,
    val sections: List<SectionSummary> = emptyList(),
    val apartments: List<ApartmentStats> = emptyList(),
    val summary: List<SectionSummary> = emptyList(),
)

/**
 * ViewModel просунутого рівня: комбінує фільтр, сортування і тариф,
 * підписується на агрегатний запит Room і перераховує зведення.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Pr8AdvancedViewModel(private val repo: HousingRepository) : ViewModel() {
    private val filter = MutableStateFlow<Int?>(null)
    private val sort = MutableStateFlow(StatsSort.TOTAL)
    private val tariff = MutableStateFlow<TariffInfo?>(null)
    private val error = MutableStateFlow<String?>(null)

    val state: StateFlow<AnalyticsState> = combine(filter, sort, tariff) { f, s, t -> Triple(f, s, t) }
        .flatMapLatest { (f, s, t) ->
            if (t == null) kotlinx.coroutines.flow.flowOf(AnalyticsState(loading = true, sectionFilter = f, sort = s))
            else combine(repo.stats(f, s, t.value), repo.sections(), error) { list, sections, err ->
                AnalyticsState(false, err, f, s, t, sections, list, repo.summarize(list))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsState())

    init { load() }

    /** Асинхронне завантаження з обробкою помилок. */
    fun load() = viewModelScope.launch {
        try {
            repo.ensureSeeded()
            tariff.value = repo.tariff()
            error.value = null
        } catch (e: Exception) {
            error.value = "Помилка бази даних: ${e.message}"
        }
    }

    fun setFilter(id: Int?) { filter.value = id }
    fun setSort(s: StatsSort) { sort.value = s }
}

/** Фабрики ViewModel, які беруть репозиторії з AppContainer. */
object Pr8Factories {
    fun basic(c: AppContainer) = viewModelFactory { initializer { Pr8BasicViewModel(c.parameterRepository) } }
    fun medium(c: AppContainer) = viewModelFactory { initializer { Pr8MediumViewModel(c.readingRepository, c.tariffRepository) { c.housingRepository.ensureSeeded() } } }
    fun advanced(c: AppContainer) = viewModelFactory { initializer { Pr8AdvancedViewModel(c.housingRepository) } }
}
