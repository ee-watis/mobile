package ua.kpi.energyhousing.pr4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.pr4.components.AuthTextField
import ua.kpi.energyhousing.pr4.components.MessageBanner
import ua.kpi.energyhousing.pr4.components.PasswordField

/**
 * ПР4, середній рівень: дві форми (вхід і реєстрація) з перемиканням,
 * додаткові поля, групування Row/Column, стан кнопок і помилки через State.
 */
@Composable
fun Pr4Medium(startWithRegistration: Boolean = false) {
    var isLogin by remember { mutableStateOf(!startWithRegistration) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Row з двома кнопками для переходу між формами
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val switchTo: (Boolean) -> Unit = { isLogin = it; message = null }
            if (isLogin) {
                Button(onClick = {}, Modifier.weight(1f)) { Text("Вхід") }
                OutlinedButton(onClick = { switchTo(false) }, Modifier.weight(1f)) { Text("Реєстрація") }
            } else {
                OutlinedButton(onClick = { switchTo(true) }, Modifier.weight(1f)) { Text("Вхід") }
                Button(onClick = {}, Modifier.weight(1f)) { Text("Реєстрація") }
            }
        }
        Text(if (isLogin) "Вхід до кабінету мешканця" else "Реєстрація нового мешканця", style = MaterialTheme.typography.titleLarge)

        if (isLogin) {
            MediumLoginForm(onResult = { m, e -> message = m; isError = e })
            TextButton(onClick = { isLogin = false; message = null }) { Text("Ще немає облікового запису? Зареєструватися") }
        } else {
            MediumRegistrationForm(onResult = { m, e -> message = m; isError = e })
            TextButton(onClick = { isLogin = true; message = null }) { Text("Вже зареєстровані? Увійти") }
        }
        MessageBanner(message, isError)
    }
}

@Composable
private fun MediumLoginForm(onResult: (String, Boolean) -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AuthTextField(email, { email = it }, "E-mail", Icons.Filled.Email, keyboardType = KeyboardType.Email)
    PasswordField(password, { password = it })
    // Кнопка активна лише коли обидва поля заповнені
    Button(
        onClick = { onResult("Вхід виконано: $email", false) },
        enabled = email.isNotBlank() && password.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Увійти") }
}

@Composable
private fun MediumRegistrationForm(onResult: (String, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    // Помилка показується тільки після першої спроби
    var submitted by remember { mutableStateOf(false) }
    val mismatch = submitted && confirm != password

    AuthTextField(name, { name = it }, "Ім'я", Icons.Filled.Person, error = if (submitted && name.isBlank()) "Вкажіть ім'я" else null)
    AuthTextField(email, { email = it }, "E-mail", Icons.Filled.Email, keyboardType = KeyboardType.Email,
        error = if (submitted && !email.contains('@')) "Некоректний e-mail" else null)
    PasswordField(password, { password = it }, error = if (submitted && password.isBlank()) "Введіть пароль" else null)
    PasswordField(confirm, { confirm = it }, label = "Підтвердження пароля", error = if (mismatch) "Паролі не збігаються" else null)
    Button(onClick = {
        submitted = true
        val ok = name.isNotBlank() && email.contains('@') && password.isNotBlank() && confirm == password
        if (ok) onResult("Обліковий запис для $name створено", false)
        else onResult("Виправте помилки у формі", true)
    }, modifier = Modifier.fillMaxWidth()) { Text("Зареєструватися") }
}
