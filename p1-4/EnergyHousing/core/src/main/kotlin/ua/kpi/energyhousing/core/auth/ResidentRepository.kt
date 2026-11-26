package ua.kpi.energyhousing.core.auth

/** Мешканець житлового комплексу. */
data class Resident(val name: String, val email: String, val apartment: Int, val password: String)

/** Результат спроби входу або реєстрації. */
sealed interface AuthResult {
    data class Success(val resident: Resident) : AuthResult
    data class Failure(val message: String) : AuthResult
}

/**
 * Просте сховище мешканців у пам'яті. У реальному застосунку тут був би
 * запит до сервера керуючої компанії; інтерфейс методів при цьому не зміниться.
 */
class ResidentRepository {
    private val residents = mutableListOf(
        Resident("Олена Коваль", "olena@ecocity.ua", 12, "Eco2026!"),
    )

    /** Вхід за e-mail або номером квартири. */
    fun login(login: String, password: String): AuthResult {
        val key = login.trim()
        val r = residents.firstOrNull {
            it.email.equals(key, ignoreCase = true) || it.apartment.toString() == key
        } ?: return AuthResult.Failure("Мешканця «$key» не знайдено")
        return if (r.password == password) AuthResult.Success(r)
        else AuthResult.Failure("Неправильний пароль")
    }

    fun register(name: String, email: String, apartment: Int, password: String): AuthResult {
        if (residents.any { it.email.equals(email.trim(), ignoreCase = true) }) {
            return AuthResult.Failure("Цей e-mail вже зареєстровано")
        }
        if (residents.any { it.apartment == apartment }) {
            return AuthResult.Failure("Квартира №$apartment вже має обліковий запис")
        }
        val r = Resident(name.trim(), email.trim(), apartment, password)
        residents += r
        return AuthResult.Success(r)
    }
}
