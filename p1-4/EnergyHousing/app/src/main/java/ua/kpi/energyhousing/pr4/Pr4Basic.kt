package ua.kpi.energyhousing.pr4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.core.auth.AuthValidator

/**
 * ПР4, базовий рівень: заголовок, поля логіну та пароля і одна кнопка.
 * Перевірка лише на непорожність. Уся розмітка – одна Column.
 */
@Composable
fun Pr4Basic() {
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Вхід для мешканців ЖК «ЕкоДім»", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        OutlinedTextField(
            value = login, onValueChange = { login = it },
            label = { Text("Логін (e-mail або № квартири)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Пароль") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = {
            val r = AuthValidator.validateNotEmpty(login, password)
            isError = !r.isValid
            message = if (r.isValid) "Вітаємо, $login! Вхід виконано." else r.errors.values.joinToString(". ")
        }, modifier = Modifier.fillMaxWidth()) { Text("Увійти") }
        message?.let { Text(it, color = if (isError) MaterialTheme.colorScheme.error else Color(0xFF2E7D32)) }
    }
}
