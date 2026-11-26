package ua.kpi.energyhousing.core.forms

import kotlinx.coroutines.delay
import ua.kpi.energyhousing.core.auth.AuthValidator
import ua.kpi.energyhousing.core.auth.PasswordStrength

/**
 * Правила перевірки полів форм (ПР6). Кожна функція повертає текст помилки
 * або null, якщо значення коректне. Так їх зручно використовувати і в UI,
 * і в unit-тестах.
 */
object FormRules {
    fun required(value: String, what: String): String? =
        if (value.isBlank()) "Поле «$what» не може бути порожнім" else null

    fun email(value: String): String? = when {
        value.isBlank() -> "Введіть e-mail"
        !AuthValidator.isEmail(value) -> "Формат: name@domain.ua"
        else -> null
    }

    fun password(value: String, min: Int = 8): String? = when {
        value.isEmpty() -> "Введіть пароль"
        value.length < min -> "Мінімум $min символів (зараз ${value.length})"
        else -> null
    }

    fun apartment(value: String, max: Int = AuthValidator.MAX_APARTMENT): String? {
        val n = value.trim().toIntOrNull() ?: return "Введіть номер квартири"
        return if (n !in 1..max) "Номер від 1 до $max" else null
    }

    fun area(value: String): String? {
        val a = value.replace(',', '.').trim().toDoubleOrNull() ?: return "Введіть площу числом"
        return if (a !in 15.0..300.0) "Площа від 15 до 300 м²" else null
    }

    fun residents(value: String): String? {
        val n = value.trim().toIntOrNull() ?: return "Введіть кількість"
        return if (n !in 1..10) "Від 1 до 10 мешканців" else null
    }

    /** Вимоги до складності пароля, які показуються списком-підказкою. */
    fun passwordRequirements(value: String): List<Pair<String, Boolean>> = listOf(
        "щонайменше 8 символів" to (value.length >= 8),
        "цифра" to value.any { it.isDigit() },
        "велика і мала літери" to (value.any { it.isUpperCase() } && value.any { it.isLowerCase() }),
        "спецсимвол (!@#…)" to value.any { !it.isLetterOrDigit() },
    )

    /** Пароль для реєстрації в системі обліку має бути «надійним». */
    fun strongPassword(value: String): String? =
        password(value) ?: if (AuthValidator.passwordStrength(value) != PasswordStrength.STRONG) "Пароль недостатньо надійний" else null

    fun confirm(password: String, confirm: String): String? =
        if (confirm.isEmpty()) "Повторіть пароль" else if (confirm != password) "Паролі не збігаються" else null
}

/** Дані форми реєстрації квартири в системі енергообліку. */
data class ApartmentRegistration(
    val ownerName: String,
    val email: String,
    val apartment: String,
    val area: String,
    val residents: String,
    val password: String,
    val confirm: String,
    val acceptedRules: Boolean,
)

/** Поля форми реєстрації – ключі для мапи помилок. */
enum class RegField { NAME, EMAIL, APARTMENT, AREA, RESIDENTS, PASSWORD, CONFIRM, RULES }

/**
 * Бізнес-логіка реєстрації квартири (ПР6, просунутий рівень):
 * синхронна перевірка полів + асинхронна перевірка унікальності
 * e-mail і номера квартири (імітація запиту до сервера).
 */
class RegistrationService(
    private val takenEmails: MutableSet<String> = mutableSetOf("olena@ecocity.ua", "admin@ecocity.ua"),
    private val takenApartments: MutableSet<Int> = mutableSetOf(12, 45),
    private val delayMs: Long = 1000,
) {
    /** Синхронна перевірка всіх полів. */
    fun validate(f: ApartmentRegistration): Map<RegField, String> = buildMap {
        FormRules.required(f.ownerName, "Ім'я власника")?.let { put(RegField.NAME, it) }
        FormRules.email(f.email)?.let { put(RegField.EMAIL, it) }
        FormRules.apartment(f.apartment)?.let { put(RegField.APARTMENT, it) }
        FormRules.area(f.area)?.let { put(RegField.AREA, it) }
        FormRules.residents(f.residents)?.let { put(RegField.RESIDENTS, it) }
        FormRules.strongPassword(f.password)?.let { put(RegField.PASSWORD, it) }
        FormRules.confirm(f.password, f.confirm)?.let { put(RegField.CONFIRM, it) }
        if (!f.acceptedRules) put(RegField.RULES, "Потрібна згода з правилами обліку")
    }

    /** Асинхронна перевірка унікальності та реєстрація. */
    suspend fun register(f: ApartmentRegistration): Map<RegField, String> {
        delay(delayMs)
        val errors = mutableMapOf<RegField, String>()
        if (f.email.trim().lowercase() in takenEmails) errors[RegField.EMAIL] = "Цей e-mail уже зареєстровано"
        if (f.apartment.trim().toInt() in takenApartments) errors[RegField.APARTMENT] = "Уже підключена"
        if (errors.isEmpty()) {
            takenEmails += f.email.trim().lowercase()
            takenApartments += f.apartment.trim().toInt()
        }
        return errors
    }
}
