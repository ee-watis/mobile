package ua.kpi.energyhousing.core.auth

/** Результат перевірки форми: порожня мапа помилок означає, що все гаразд. */
data class ValidationResult(val errors: Map<Field, String>) {
    val isValid: Boolean get() = errors.isEmpty()
    fun errorFor(field: Field): String? = errors[field]
}

/** Поля форм входу та реєстрації мешканця. */
enum class Field { LOGIN, PASSWORD, NAME, EMAIL, APARTMENT, CONFIRM }

/** Рівень надійності пароля для індикатора під полем. */
enum class PasswordStrength(val label: String) { WEAK("слабкий"), MEDIUM("середній"), STRONG("надійний") }

/**
 * Бізнес-логіка перевірки введених даних (ПР4). Не залежить від UI,
 * тому її можна покрити звичайними unit-тестами.
 */
object AuthValidator {
    private val emailRegex = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    const val MIN_PASSWORD = 8
    const val MAX_APARTMENT = 240

    /** Базова перевірка: поля не порожні. */
    fun validateNotEmpty(login: String, password: String): ValidationResult {
        val e = mutableMapOf<Field, String>()
        if (login.isBlank()) e[Field.LOGIN] = "Введіть логін"
        if (password.isBlank()) e[Field.PASSWORD] = "Введіть пароль"
        return ValidationResult(e)
    }

    fun isEmail(value: String) = emailRegex.matches(value.trim())

    fun passwordStrength(password: String): PasswordStrength {
        var score = 0
        if (password.length >= MIN_PASSWORD) score++
        if (password.any { it.isDigit() }) score++
        if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
        if (password.any { !it.isLetterOrDigit() }) score++
        return when {
            score >= 4 -> PasswordStrength.STRONG
            score >= 2 -> PasswordStrength.MEDIUM
            else -> PasswordStrength.WEAK
        }
    }

    /** Повна перевірка форми входу. Логін – e-mail або номер квартири. */
    fun validateLogin(login: String, password: String): ValidationResult {
        val e = validateNotEmpty(login, password).errors.toMutableMap()
        if (Field.PASSWORD !in e && password.length < MIN_PASSWORD) {
            e[Field.PASSWORD] = "Пароль має містити щонайменше $MIN_PASSWORD символів"
        }
        return ValidationResult(e)
    }

    /** Повна перевірка форми реєстрації мешканця комплексу. */
    fun validateRegistration(
        name: String,
        email: String,
        apartment: String,
        password: String,
        confirm: String,
    ): ValidationResult {
        val e = mutableMapOf<Field, String>()
        if (name.trim().length < 2) e[Field.NAME] = "Вкажіть ім'я (мінімум 2 літери)"
        if (!isEmail(email)) e[Field.EMAIL] = "Некоректна адреса e-mail"
        val apt = apartment.trim().toIntOrNull()
        if (apt == null || apt !in 1..MAX_APARTMENT) e[Field.APARTMENT] = "Номер квартири від 1 до $MAX_APARTMENT"
        if (password.length < MIN_PASSWORD) {
            e[Field.PASSWORD] = "Пароль має містити щонайменше $MIN_PASSWORD символів"
        } else if (passwordStrength(password) == PasswordStrength.WEAK) {
            e[Field.PASSWORD] = "Додайте цифри або великі літери"
        }
        if (confirm != password) e[Field.CONFIRM] = "Паролі не збігаються"
        return ValidationResult(e)
    }
}
