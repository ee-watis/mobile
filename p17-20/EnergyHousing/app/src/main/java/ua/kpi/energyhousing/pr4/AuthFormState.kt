package ua.kpi.energyhousing.pr4

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import ua.kpi.energyhousing.core.auth.AuthResult
import ua.kpi.energyhousing.core.auth.AuthValidator
import ua.kpi.energyhousing.core.auth.Field
import ua.kpi.energyhousing.core.auth.Resident
import ua.kpi.energyhousing.core.auth.ResidentRepository
import ua.kpi.energyhousing.core.auth.ValidationResult

/** Яку форму показуємо зараз. */
enum class AuthMode { LOGIN, REGISTER }

/**
 * Тримач стану екрана авторизації (ПР4, просунутий рівень).
 * Кожне поле – mutableStateOf, тому будь-яка зміна викликає
 * recomposition тих composable, що його читають.
 * Перевірка й робота з «сервером» делегуються модулю :core.
 *
 * @param networkDelayMs імітація затримки мережі (у тестах можна зменшити)
 */
class AuthFormState(
    private val repository: ResidentRepository = ResidentRepository(),
    private val networkDelayMs: Long = 1200,
) {
    var mode by mutableStateOf(AuthMode.LOGIN)
    var login by mutableStateOf("")
    var name by mutableStateOf("")
    var email by mutableStateOf("")
    var apartment by mutableStateOf("")
    var password by mutableStateOf("")
    var confirm by mutableStateOf("")

    var validation by mutableStateOf(ValidationResult(emptyMap()))
        private set
    var isLoading by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var isError by mutableStateOf(false)
        private set
    var resident by mutableStateOf<Resident?>(null)
        private set

    fun error(field: Field): String? = validation.errorFor(field)

    fun switchMode(newMode: AuthMode) {
        mode = newMode
        validation = ValidationResult(emptyMap())
        message = null
    }

    fun logout() {
        resident = null; password = ""; confirm = ""; message = null
    }

    /** Надсилання форми: валідація → «запит» із затримкою → результат. */
    suspend fun submit() {
        validation = if (mode == AuthMode.LOGIN) AuthValidator.validateLogin(login, password)
        else AuthValidator.validateRegistration(name, email, apartment, password, confirm)
        if (!validation.isValid) {
            isError = true; message = "Перевірте виділені поля"; return
        }
        isLoading = true; message = null
        delay(networkDelayMs) // імітуємо звернення до сервера керуючої компанії
        val result = if (mode == AuthMode.LOGIN) repository.login(login, password)
        else repository.register(name, email, apartment.trim().toInt(), password)
        isLoading = false
        when (result) {
            is AuthResult.Success -> {
                isError = false
                resident = result.resident
                message = if (mode == AuthMode.LOGIN) "Вхід виконано" else "Реєстрацію завершено"
            }
            is AuthResult.Failure -> { isError = true; message = result.message }
        }
    }
}
