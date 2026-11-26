package ua.kpi.energyhousing.pr6

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AppRegistration
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.forms.ApartmentRegistration
import ua.kpi.energyhousing.core.forms.FormRules
import ua.kpi.energyhousing.core.forms.RegField
import ua.kpi.energyhousing.core.forms.RegistrationService
import ua.kpi.energyhousing.pr4.components.MessageBanner
import ua.kpi.energyhousing.pr6.components.ConsentCheckbox
import ua.kpi.energyhousing.pr6.components.FormHeader
import ua.kpi.energyhousing.pr6.components.PasswordRequirements
import ua.kpi.energyhousing.pr6.components.SubmitButton
import ua.kpi.energyhousing.pr6.components.ValidatedField

/**
 * Стан форми реєстрації квартири: значення полів, помилки, завантаження.
 * Перевірку виконує RegistrationService з модуля :core.
 */
class RegistrationFormState(private val service: RegistrationService) {
    var form by mutableStateOf(ApartmentRegistration("", "", "", "", "", "", "", false))
    var errors by mutableStateOf<Map<RegField, String>>(emptyMap())
        private set
    var loading by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var success by mutableStateOf(false)
        private set

    /** Оновлення поля прибирає його помилку, щоб користувач бачив реакцію одразу. */
    fun update(field: RegField, transform: (ApartmentRegistration) -> ApartmentRegistration) {
        form = transform(form); errors = errors - field; message = null
    }

    /** Двоетапна перевірка: синхронні правила, потім асинхронна унікальність. */
    suspend fun submit() {
        errors = service.validate(form)
        if (errors.isNotEmpty()) { success = false; message = "Виправте ${errors.size} пол${if (errors.size == 1) "е" else "ів"}"; return }
        loading = true
        errors = service.register(form)
        loading = false
        success = errors.isEmpty()
        message = if (success) "Квартиру №${form.apartment} підключено до енергообліку. Лист надіслано на ${form.email}" else "Дані вже використовуються"
    }
}

/**
 * ПР6, просунутий рівень: форма розділена на composable-компоненти
 * (FormHeader, ValidatedField, PasswordRequirements, ConsentCheckbox,
 * SubmitButton, MessageBanner), комплексна перевірка з бізнес-логікою
 * (надійність пароля, унікальність e-mail і квартири), стан завантаження
 * та адаптивний layout у дві колонки на широких екранах.
 */
@Composable
fun Pr6Advanced(state: RegistrationFormState = remember { RegistrationFormState(RegistrationService()) }) {
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FormHeader("Підключення квартири", "Реєстрація в системі енергообліку ЖК «ЕкоДім»", Icons.Filled.AppRegistration)
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f)) { OwnerSection(state) }
                    Column(Modifier.weight(1f)) { SecuritySection(state) }
                }
            } else {
                OwnerSection(state)
                SecuritySection(state)
            }
            ConsentCheckbox(state.form.acceptedRules, { v -> state.update(RegField.RULES) { it.copy(acceptedRules = v) } },
                "Погоджуюсь з правилами обліку енергії", state.errors[RegField.RULES], enabled = !state.loading)
            MessageBanner(state.message, isError = !state.success)
            SubmitButton("Зареєструвати квартиру", state.loading, onClick = { scope.launch { state.submit() } })
        }
    }
}

/** Блок даних власника та квартири. */
@Composable
private fun OwnerSection(state: RegistrationFormState) {
    val f = state.form; val e = state.errors; val on = !state.loading
    ValidatedField(f.ownerName, { v -> state.update(RegField.NAME) { it.copy(ownerName = v) } }, "Ім'я власника", icon = Icons.Filled.Person,
        error = e[RegField.NAME], enabled = on)
    ValidatedField(f.email, { v -> state.update(RegField.EMAIL) { it.copy(email = v) } }, "E-mail", icon = Icons.Filled.Email,
        helper = "Перевіримо, що він ще не зареєстрований", error = e[RegField.EMAIL], keyboardType = KeyboardType.Email, enabled = on)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValidatedField(f.apartment, { v -> state.update(RegField.APARTMENT) { it.copy(apartment = v) } }, "Кв.", Modifier.weight(1f),
            error = e[RegField.APARTMENT], keyboardType = KeyboardType.Number, enabled = on)
        ValidatedField(f.area, { v -> state.update(RegField.AREA) { it.copy(area = v) } }, "Площа, м²", Modifier.weight(1.2f),
            error = e[RegField.AREA], keyboardType = KeyboardType.Decimal, enabled = on)
        ValidatedField(f.residents, { v -> state.update(RegField.RESIDENTS) { it.copy(residents = v) } }, "Меш.", Modifier.weight(0.9f),
            error = e[RegField.RESIDENTS], keyboardType = KeyboardType.Number, enabled = on)
    }
}

/** Блок пароля з чеклістом вимог, який оновлюється під час введення. */
@Composable
private fun SecuritySection(state: RegistrationFormState) {
    val f = state.form; val e = state.errors; val on = !state.loading
    ValidatedField(f.password, { v -> state.update(RegField.PASSWORD) { it.copy(password = v) } }, "Пароль", isPassword = true,
        error = e[RegField.PASSWORD], enabled = on)
    PasswordRequirements(FormRules.passwordRequirements(f.password))
    ValidatedField(f.confirm, { v -> state.update(RegField.CONFIRM) { it.copy(confirm = v) } }, "Підтвердження пароля", isPassword = true,
        error = e[RegField.CONFIRM], showValid = f.confirm.isNotEmpty() && f.confirm == f.password, enabled = on)
}
