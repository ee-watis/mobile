package ua.kpi.energyhousing.pr6

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.core.forms.FormRules

/**
 * ПР6, базовий рівень (+ домашнє завдання): форма підписки на щомісячний
 * звіт про енергоспоживання. Два поля (ім'я, e-mail), перевірка на
 * непорожність, повідомлення про помилку під кожним полем. Все в Column.
 */
@Composable
fun Pr6Basic() {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    // Помилки показуємо лише після першої спроби надіслати форму
    var submitted by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    val nameError = if (submitted) FormRules.required(name, "Ім'я") else null
    val emailError = if (submitted) FormRules.required(email, "E-mail") else null

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Щомісячний звіт про енергію", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text("Ми надсилатимемо підсумок споживання вашої квартири.", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = name, onValueChange = { name = it; done = false },
            label = { Text("Ім'я") }, placeholder = { Text("Наприклад, Олена") },
            isError = nameError != null, supportingText = nameError?.let { { Text(it) } },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = email, onValueChange = { email = it; done = false },
            label = { Text("E-mail") }, placeholder = { Text("name@ecocity.ua") },
            isError = emailError != null, supportingText = emailError?.let { { Text(it) } },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = {
            submitted = true
            done = FormRules.required(name, "") == null && FormRules.required(email, "") == null
        }, modifier = Modifier.fillMaxWidth()) { Text("Підписатися") }
        if (done) Text("Дякуємо, $name! Звіт надходитиме на $email.", color = MaterialTheme.colorScheme.primary)
    }
}
