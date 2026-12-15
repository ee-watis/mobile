package ua.kpi.energyhousing.pr6

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.core.forms.FormRules
import ua.kpi.energyhousing.pr6.components.ValidatedField

/**
 * ПР6, середній рівень: e-mail, пароль, квартира і площа. Перевірка
 * формату e-mail і довжини пароля, helper text під полями, перевірка «на льоту»
 * після того, як користувач почав редагувати поле (стан touched).
 */
@Composable
fun Pr6Medium() {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var apartment by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    // Множина полів, які користувач уже редагував
    var touched by remember { mutableStateOf(setOf<String>()) }
    var result by remember { mutableStateOf<String?>(null) }

    fun err(key: String, rule: () -> String?) = if (key in touched) rule() else null
    val emailErr = err("email") { FormRules.email(email) }
    val passErr = err("pass") { FormRules.password(password) }
    val aptErr = err("apt") { FormRules.apartment(apartment) }
    val areaErr = err("area") { FormRules.area(area) }
    val allValid = listOf(FormRules.email(email), FormRules.password(password), FormRules.apartment(apartment), FormRules.area(area)).all { it == null }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Реєстрація в системі енергообліку", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        ValidatedField(email, { email = it; touched += "email" }, "E-mail", helper = "На нього прийдуть рахунки", error = emailErr,
            showValid = "email" in touched, keyboardType = KeyboardType.Email)
        ValidatedField(password, { password = it; touched += "pass" }, "Пароль", helper = "Мінімум 8 символів", error = passErr,
            showValid = "pass" in touched, isPassword = true)
        // Row: два короткі числові поля поруч
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ValidatedField(apartment, { apartment = it; touched += "apt" }, "Квартира", Modifier.weight(1f), helper = "1–240", error = aptErr,
                showValid = "apt" in touched, keyboardType = KeyboardType.Number)
            ValidatedField(area, { area = it; touched += "area" }, "Площа, м²", Modifier.weight(1f), helper = "15–300", error = areaErr,
                showValid = "area" in touched, keyboardType = KeyboardType.Decimal)
        }
        Button(onClick = { result = "Квартиру №$apartment зареєстровано на $email" }, enabled = allValid, modifier = Modifier.fillMaxWidth()) {
            Text("Зареєструвати")
        }
        if (!allValid) Text("Кнопка стане активною, коли всі поля будуть коректні", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        result?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium) }
    }
}
