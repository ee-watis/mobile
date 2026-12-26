package ua.kpi.energyhousing.pr10

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import ua.kpi.energyhousing.AppContainer
import ua.kpi.energyhousing.core.analytics.ApartmentSummary
import ua.kpi.energyhousing.core.analytics.ComplexInfo
import ua.kpi.energyhousing.core.analytics.DtoValidator
import ua.kpi.energyhousing.core.net.api.ComplexApi
import ua.kpi.energyhousing.core.net.dto.ComplexInfoDto
import ua.kpi.energyhousing.core.net.error.ErrorMapper
import ua.kpi.energyhousing.core.net.mock.Fault
import ua.kpi.energyhousing.core.net.mock.MockEcoDimServer
import ua.kpi.energyhousing.data.housing.DashboardData
import ua.kpi.energyhousing.data.housing.HousingRestRepository
import ua.kpi.energyhousing.data.housing.HousingSnapshot
import ua.kpi.energyhousing.data.housing.OfflineHousingRepository

// ===================== Базовий рівень =====================

/** Стан екрана базового рівня. */
sealed interface ComplexState {
    data object Idle : ComplexState
    data object Loading : ComplexState
    data class Success(val info: ComplexInfo, val httpCode: Int) : ComplexState
    data class Error(val message: String) : ComplexState
}

/**
 * ПР10, базовий рівень: один GET /api/complex. Запит виконується через Call.enqueue():
 * Retrofit сам переносить роботу у фоновий потік, а результат повертає в колбеки
 * onResponse (сервер відповів, але код може бути 4xx/5xx) або onFailure (мережа/парсинг).
 * Стан передається в UI через LiveData.
 */
class Pr10BasicViewModel(private val api: ComplexApi, private val server: MockEcoDimServer) : ViewModel() {
    private val _state = MutableLiveData<ComplexState>(ComplexState.Idle)
    val state: LiveData<ComplexState> = _state

    fun load() {
        _state.value = ComplexState.Loading
        api.complexCall().enqueue(object : Callback<ComplexInfoDto> {
            override fun onResponse(call: Call<ComplexInfoDto>, response: Response<ComplexInfoDto>) {
                if (!response.isSuccessful) {
                    _state.postValue(ComplexState.Error(ErrorMapper.fromHttp(response.code(), response.errorBody()?.string()).userMessage))
                    return
                }
                // Перевірка отриманих даних: JSON міг прийти без обов'язкових полів
                DtoValidator.complex(response.body()).fold(
                    onSuccess = { _state.postValue(ComplexState.Success(it, response.code())) },
                    onFailure = { _state.postValue(ComplexState.Error("Некоректні дані від сервера: ${it.message}")) },
                )
            }

            override fun onFailure(call: Call<ComplexInfoDto>, t: Throwable) {
                _state.postValue(ComplexState.Error(ErrorMapper.map(t).userMessage))
            }
        })
    }

    /** Наступний запит завершиться заданим збоєм (для перевірки обробки помилок). */
    fun simulate(fault: Fault) {
        server.enqueueFault(fault)
        load()
    }
}

// ===================== Середній рівень =====================

enum class ApartmentSort(val title: String) { NUMBER("№"), CONSUMPTION("Спожито ↓"), PER_M2("На м² ↓"), AREA("Площа ↓") }

data class Pr10MediumState(
    val snapshot: HousingSnapshot? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val requests: Int = 0,
)

/**
 * ПР10, середній рівень: три ендпоінти (секції, квартири з вкладеними об'єктами, тариф)
 * об'єднуються в одному StateFlow. Фільтр і сортування виконуються локально через combine,
 * тому не породжують нових запитів – це видно з лічильника запитів до сервера.
 */
class Pr10MediumViewModel(private val repo: HousingRestRepository, private val server: MockEcoDimServer) : ViewModel() {
    private val _state = MutableStateFlow(Pr10MediumState())
    val state = _state.asStateFlow()
    private val _section = MutableStateFlow<Int?>(null)
    val section = _section.asStateFlow()
    private val _sort = MutableStateFlow(ApartmentSort.NUMBER)
    val sort = _sort.asStateFlow()

    val visible: StateFlow<List<ApartmentSummary>> = combine(_state, _section, _sort) { s, sec, sort ->
        val list = s.snapshot?.apartments.orEmpty().filter { sec == null || it.sectionId == sec }
        when (sort) {
            ApartmentSort.NUMBER -> list.sortedBy { it.number }
            ApartmentSort.CONSUMPTION -> list.sortedByDescending { it.totalKwh }
            ApartmentSort.PER_M2 -> list.sortedByDescending { it.kwhPerM2Year }
            ApartmentSort.AREA -> list.sortedByDescending { it.areaM2 }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init { load(false) }

    fun setSection(id: Int?) { _section.value = id }
    fun setSort(s: ApartmentSort) { _sort.value = s }

    fun load(force: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            _state.value = try {
                Pr10MediumState(repo.load(force), requests = server.requestCount)
            } catch (e: Exception) {
                _state.value.copy(loading = false, error = ErrorMapper.map(e).userMessage, requests = server.requestCount)
            }
        }
    }
}

// ===================== Просунутий рівень =====================

sealed interface DashboardState {
    data object Loading : DashboardState
    data class Success(val data: DashboardData) : DashboardState
    data class Error(val message: String) : DashboardState
}

/**
 * ПР10, просунутий рівень: ViewModel лише керує станом і журналом повторних спроб,
 * а вся робота з Retrofit/Gson/Room – в OfflineHousingRepository.
 */
class Pr10AdvancedViewModel(private val repo: OfflineHousingRepository, private val server: MockEcoDimServer) : ViewModel() {
    private val _state = MutableStateFlow<DashboardState>(DashboardState.Loading)
    val state = _state.asStateFlow()
    private val _retries = MutableStateFlow<List<String>>(emptyList())
    val retries = _retries.asStateFlow()

    init {
        repo.onRetry = { msg -> _retries.update { (it + msg).takeLast(4) } }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = DashboardState.Loading
            _state.value = try {
                DashboardState.Success(repo.load())
            } catch (e: Exception) {
                DashboardState.Error(ErrorMapper.map(e).userMessage)
            }
        }
    }

    /** Сервер двічі відповість 503 – Repository має впоратися повторними спробами. */
    fun simulateUnstable() {
        _retries.value = emptyList()
        server.enqueueFault(Fault.Http(503), times = 2)
        refresh()
    }
}

object Pr10Factories {
    fun basic(c: AppContainer) = viewModelFactory { initializer { Pr10BasicViewModel(c.complexApi, c.server) } }
    fun medium(c: AppContainer) = viewModelFactory { initializer { Pr10MediumViewModel(c.housingRestRepository, c.server) } }
    fun advanced(c: AppContainer) = viewModelFactory { initializer { Pr10AdvancedViewModel(c.offlineHousingRepository, c.server) } }
}
