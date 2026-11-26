package ua.kpi.energyhousing.pr11

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.AppContainer
import ua.kpi.energyhousing.core.net.DemoClock
import ua.kpi.energyhousing.core.net.api.AuthApi
import ua.kpi.energyhousing.core.net.auth.Base64Url
import ua.kpi.energyhousing.core.net.auth.Jwt
import ua.kpi.energyhousing.core.net.auth.JwtClaims
import ua.kpi.energyhousing.core.net.auth.Role
import ua.kpi.energyhousing.core.net.dto.AdminReportDto
import ua.kpi.energyhousing.core.net.dto.ApartmentDto
import ua.kpi.energyhousing.core.net.dto.DeviceDto
import ua.kpi.energyhousing.core.net.dto.LoginRequest
import ua.kpi.energyhousing.core.net.error.AppError
import ua.kpi.energyhousing.core.net.error.ErrorMapper
import ua.kpi.energyhousing.core.net.mock.MockUsers
import ua.kpi.energyhousing.data.auth.TokenStore

// ===================== Базовий рівень =====================

data class Pr11BasicState(
    val username: String = "",
    val password: String = "",
    val token: String? = null,
    val userName: String? = null,
    val message: String? = null,
    val isError: Boolean = false,
)

/**
 * ПР11, базовий рівень: імітаційний (mocked) логін без мережі.
 * Перевіряємо, що поля не порожні і пара логін/пароль є серед тестових користувачів,
 * генеруємо тестовий токен і тримаємо його у ViewModel (переживає поворот екрана).
 */
class Pr11BasicViewModel : ViewModel() {
    private val _state = MutableStateFlow(Pr11BasicState())
    val state = _state.asStateFlow()

    fun onUsername(v: String) = _state.update { it.copy(username = v, message = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, message = null) }

    fun login() {
        val s = _state.value
        if (s.username.isBlank() || s.password.isBlank()) {
            _state.update { it.copy(message = "Заповніть логін і пароль", isError = true) }
            return
        }
        val user = MockUsers.find(s.username, s.password)
        if (user == null) {
            _state.update { it.copy(message = "Невірний логін або пароль", isError = true, token = null) }
            return
        }
        // Тестовий токен: "mock." + Base64URL(логін:роль:час) – імітує відповідь сервера
        val token = "mock." + Base64Url.encode("${user.username}:${user.role.name}:${DemoClock.nowSec()}".toByteArray())
        _state.update { it.copy(token = token, userName = user.name, message = "Успішна авторизація: ${user.name}", isError = false, password = "") }
    }

    fun logout() = _state.update { Pr11BasicState(username = it.username, message = "Ви вийшли із системи") }
}

// ===================== Середній рівень =====================

data class Pr11MediumState(
    val loading: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val apartment: ApartmentDto? = null,
    val now: Long = DemoClock.nowSec(),
)

/**
 * ПР11, середній рівень. Потік даних:
 *   UI → ViewModel.login() → AuthApi (Retrofit) → сервер видає JWT → TokenStore (DataStore);
 *   далі кожен запит Retrofit проходить через AuthInterceptor, який бере токен із DataStore
 *   і додає заголовок Authorization. ViewModel перед запитом перевіряє термін дії (exp) локально,
 *   щоб не надсилати свідомо прострочений токен і одразу попросити повторний вхід.
 */
class Pr11MediumViewModel(
    private val api: AuthApi,
    private val anonymousApi: AuthApi,
    private val store: TokenStore,
) : ViewModel() {
    /** Токен з DataStore як StateFlow: UI автоматично перемикається між формою і сесією. */
    val token: StateFlow<String?> = store.tokenFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val claims: StateFlow<JwtClaims?> = store.tokenFlow.map { it?.let(Jwt::decode) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _state = MutableStateFlow(Pr11MediumState())
    val state = _state.asStateFlow()

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) { fail("Логін і пароль не можуть бути порожніми"); return }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, message = null) }
            try {
                val r = api.login(LoginRequest(username.trim(), password))
                store.save(r.token)
                _state.value = Pr11MediumState(message = "Вхід виконано. Токен дійсний ${r.expiresIn / 60} хв")
            } catch (e: Exception) {
                fail(ErrorMapper.map(e).userMessage)
            }
        }
    }

    /** Запит до захищеного ресурсу /api/secure/my-apartment. */
    fun loadSecure() {
        viewModelScope.launch {
            val current = store.current()
            val c = current?.let(Jwt::decode)
            if (c == null) { fail("Спершу увійдіть у систему"); return@launch }
            if (c.isExpired(DemoClock.nowSec())) {
                store.clear()
                fail("Термін дії токена минув. Увійдіть повторно.")
                return@launch
            }
            _state.update { it.copy(loading = true, message = null) }
            try {
                val apt = api.myApartment()
                _state.value = Pr11MediumState(apartment = apt, message = "Захищені дані отримано (200 OK)")
            } catch (e: Exception) {
                val err = ErrorMapper.map(e)
                if (err is AppError.Unauthorized) store.clear()
                fail(err.userMessage)
            }
        }
    }

    /** Той самий ресурс, але клієнтом без AuthInterceptor – сервер має відповісти 401. */
    fun requestWithoutToken() {
        viewModelScope.launch {
            try {
                anonymousApi.myApartment()
                fail("Несподівано: сервер віддав дані без токена")
            } catch (e: Exception) {
                fail("Без токена: " + ErrorMapper.map(e).userMessage)
            }
        }
    }

    /** Імітація плину часу: +20 хв, щоб токен (15 хв) став простроченим. */
    fun timeTravel() {
        DemoClock.travel(20)
        _state.update { it.copy(now = DemoClock.nowSec(), message = "Годинник переведено на 20 хв уперед", isError = false) }
    }

    fun logout() {
        viewModelScope.launch {
            store.clear()
            DemoClock.reset()
            _state.value = Pr11MediumState(message = "Сесію завершено, токен видалено з DataStore")
        }
    }

    private fun fail(msg: String) = _state.update { it.copy(loading = false, message = msg, isError = true, apartment = null, now = DemoClock.nowSec()) }
}

// ===================== Просунутий рівень =====================

/** Розділи інтерфейсу. Набір доступних розділів залежить від ролі в токені. */
enum class Section(val title: String) { PROFILE("Профіль"), APARTMENT("Моя квартира"), DEVICES("Обладнання"), REPORT("Звіт ЖК") }

/** Матриця доступу «роль → розділи». UI показує тільки дозволене, сервер перевіряє ще раз. */
fun sectionsFor(role: Role?): List<Section> = when (role) {
    Role.RESIDENT -> listOf(Section.APARTMENT, Section.PROFILE)
    Role.ENGINEER -> listOf(Section.DEVICES, Section.PROFILE)
    Role.MANAGER -> listOf(Section.REPORT, Section.DEVICES, Section.PROFILE)
    null -> emptyList()
}

data class Pr11AdvancedState(
    val restoring: Boolean = true,
    val loading: Boolean = false,
    val section: Section = Section.PROFILE,
    val apartment: ApartmentDto? = null,
    val devices: List<DeviceDto> = emptyList(),
    val report: AdminReportDto? = null,
    val message: String? = null,
    val isError: Boolean = false,
)

/**
 * ПР11, просунутий рівень: розмежування доступу за роллю.
 *  - роль береться з payload токена (Jwt.decode), тому UI адаптується без додаткового запиту;
 *  - при старті сесія відновлюється з DataStore (поки читаємо – індикатор завантаження);
 *  - 401 (немає/підроблений/прострочений токен) → вихід із сесії; 403 → повідомлення без виходу.
 */
class Pr11AdvancedViewModel(private val api: AuthApi, private val store: TokenStore) : ViewModel() {
    val claims: StateFlow<JwtClaims?> = store.tokenFlow.map { it?.let(Jwt::decode) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _state = MutableStateFlow(Pr11AdvancedState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val c = store.current()?.let(Jwt::decode)
            if (c != null && !c.isExpired(DemoClock.nowSec())) {
                _state.update { it.copy(restoring = false, message = "Сесію відновлено з DataStore") }
                open(sectionsFor(c.role).first())
            } else {
                if (c != null) store.clear()
                _state.update { it.copy(restoring = false) }
            }
        }
    }

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) { showError("Логін і пароль не можуть бути порожніми"); return }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, message = null) }
            try {
                val r = api.login(LoginRequest(username.trim(), password))
                store.save(r.token)
                _state.value = Pr11AdvancedState(restoring = false, message = "Вітаємо, ${r.displayName}!")
                open(sectionsFor(Role.parse(r.role)).first())
            } catch (e: Exception) {
                showError(ErrorMapper.map(e).userMessage)
            }
        }
    }

    /** Відкриває розділ і завантажує його дані із захищеного API. */
    fun open(section: Section) {
        _state.update { it.copy(section = section, loading = true) }
        viewModelScope.launch {
            try {
                when (section) {
                    Section.PROFILE -> api.profile().let { p -> _state.update { it.copy(loading = false, message = "Профіль: ${p.displayName}, роль ${p.role}", isError = false) } }
                    Section.APARTMENT -> api.myApartment().let { a -> _state.update { it.copy(loading = false, apartment = a) } }
                    Section.DEVICES -> api.devices().let { d -> _state.update { it.copy(loading = false, devices = d) } }
                    Section.REPORT -> api.adminReport().let { r -> _state.update { it.copy(loading = false, report = r) } }
                }
            } catch (e: Exception) {
                handle(ErrorMapper.map(e))
            }
        }
    }

    /** Перевірка 403: звичайний користувач намагається відкрити звіт керуючого напряму. */
    fun probeAdminReport() {
        viewModelScope.launch {
            try {
                api.adminReport()
                _state.update { it.copy(message = "Звіт отримано", isError = false) }
            } catch (e: Exception) {
                handle(ErrorMapper.map(e))
            }
        }
    }

    /** Атака: роль у токені змінено на MANAGER без секрету – сервер має відхилити підпис (401). */
    fun tamperToken() {
        viewModelScope.launch {
            val token = store.current() ?: return@launch
            store.save(Jwt.tamperRole(token, Role.MANAGER))
            _state.update { it.copy(message = "Роль у токені підмінено на MANAGER. Надсилаємо запит…", isError = false) }
            probeAdminReport()
        }
    }

    fun logout() {
        viewModelScope.launch {
            store.clear()
            _state.value = Pr11AdvancedState(restoring = false, message = "Ви вийшли із системи")
        }
    }

    private suspend fun handle(err: AppError) {
        if (err is AppError.Unauthorized) {
            store.clear()
            _state.value = Pr11AdvancedState(restoring = false, message = err.userMessage, isError = true)
        } else {
            _state.update { it.copy(loading = false, message = err.userMessage, isError = true) }
        }
    }

    private fun showError(msg: String) = _state.update { it.copy(loading = false, message = msg, isError = true) }
}

object Pr11Factories {
    fun basic() = viewModelFactory { initializer { Pr11BasicViewModel() } }
    fun medium(c: AppContainer) = viewModelFactory { initializer { Pr11MediumViewModel(c.authApiMedium, c.authApiAnonymous, c.tokenStoreMedium) } }
    fun advanced(c: AppContainer) = viewModelFactory { initializer { Pr11AdvancedViewModel(c.authApiAdvanced, c.tokenStoreAdvanced) } }
}
