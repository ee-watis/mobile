package ua.kpi.energyhousing.pr4

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.R
import ua.kpi.energyhousing.core.auth.AuthValidator
import ua.kpi.energyhousing.core.auth.Field
import ua.kpi.energyhousing.core.auth.Resident
import ua.kpi.energyhousing.pr4.components.AuthHeader
import ua.kpi.energyhousing.pr4.components.AuthTextField
import ua.kpi.energyhousing.pr4.components.MessageBanner
import ua.kpi.energyhousing.pr4.components.PasswordField
import ua.kpi.energyhousing.pr4.components.PrimaryButton

/**
 * ПР4, просунутий рівень (+ домашнє завдання): екран входу/реєстрації
 * мешканця, розділений на окремі composable (заголовок, поля, кнопки,
 * повідомлення). Валідація – AuthValidator, «сервер» – ResidentRepository,
 * стан завантаження – AuthFormState.isLoading. Layout адаптивний.
 */
@Composable
fun Pr4Advanced(state: AuthFormState = remember { AuthFormState() }) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        if (wide) {
            // Планшет/альбомна орієнтація: ліворуч бренд-панель, праворуч форма
            Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BrandPanel(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { AuthContent(state) }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // widthIn обмежує ширину форми на великих телефонах
                Column(Modifier.widthIn(max = 480.dp)) { AuthContent(state) }
            }
        }
    }
}

/** Ліва панель на широких екранах: зображення комплексу. */
@Composable
private fun BrandPanel(modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.ic_eco_building), null, Modifier.fillMaxWidth().height(200.dp))
            Text("ЖК «ЕкоДім»", style = MaterialTheme.typography.headlineSmall)
            Text("Особистий кабінет: лічильники, рахунки, економія енергії", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Вміст: або форма, або привітання після успішного входу. */
@Composable
private fun AuthContent(state: AuthFormState) {
    val scope = rememberCoroutineScope()
    val resident = state.resident
    AnimatedContent(targetState = resident, label = "auth") { r ->
        if (r != null) {
            WelcomeCard(r, onLogout = state::logout)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AuthHeader(
                    title = if (state.mode == AuthMode.LOGIN) "Вхід" else "Реєстрація",
                    subtitle = "Кабінет мешканця ЖК «ЕкоДім»",
                )
                AuthModeTabs(state.mode, state::switchMode, enabled = !state.isLoading)
                if (state.mode == AuthMode.LOGIN) LoginFields(state) else RegistrationFields(state)
                MessageBanner(state.message, state.isError)
                PrimaryButton(
                    text = if (state.mode == AuthMode.LOGIN) "Увійти" else "Створити обліковий запис",
                    loading = state.isLoading,
                    onClick = { scope.launch { state.submit() } },
                )
                AuthHint(state)
            }
        }
    }
}

/** Вкладки для перемикання між входом і реєстрацією. */
@Composable
private fun AuthModeTabs(mode: AuthMode, onChange: (AuthMode) -> Unit, enabled: Boolean) {
    TabRow(selectedTabIndex = mode.ordinal) {
        Tab(selected = mode == AuthMode.LOGIN, onClick = { onChange(AuthMode.LOGIN) }, enabled = enabled, text = { Text("Вхід") })
        Tab(selected = mode == AuthMode.REGISTER, onClick = { onChange(AuthMode.REGISTER) }, enabled = enabled, text = { Text("Реєстрація") })
    }
}

/** Поля форми входу. */
@Composable
private fun LoginFields(state: AuthFormState) {
    AuthTextField(state.login, { state.login = it }, "E-mail або № квартири", Icons.Filled.Person,
        error = state.error(Field.LOGIN), enabled = !state.isLoading)
    PasswordField(state.password, { state.password = it }, error = state.error(Field.PASSWORD), enabled = !state.isLoading)
}

/** Поля форми реєстрації: ім'я, e-mail, квартира, пароль і підтвердження. */
@Composable
private fun RegistrationFields(state: AuthFormState) {
    AuthTextField(state.name, { state.name = it }, "Ім'я та прізвище", Icons.Filled.Person, error = state.error(Field.NAME), enabled = !state.isLoading)
    // Row: e-mail і номер квартири в одному рядку
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AuthTextField(state.email, { state.email = it }, "E-mail", Icons.Filled.Email, Modifier.weight(1.6f),
            error = state.error(Field.EMAIL), keyboardType = KeyboardType.Email, enabled = !state.isLoading)
        AuthTextField(state.apartment, { state.apartment = it }, "Кв.", Icons.Filled.Apartment, Modifier.weight(1f),
            error = state.error(Field.APARTMENT), keyboardType = KeyboardType.Number, enabled = !state.isLoading)
    }
    PasswordField(state.password, { state.password = it }, error = state.error(Field.PASSWORD),
        strength = AuthValidator.passwordStrength(state.password), enabled = !state.isLoading)
    PasswordField(state.confirm, { state.confirm = it }, label = "Підтвердження пароля", error = state.error(Field.CONFIRM), enabled = !state.isLoading)
}

/** Підказка під кнопкою: перехід між формами та тестовий обліковий запис. */
@Composable
private fun AuthHint(state: AuthFormState) {
    if (state.mode == AuthMode.LOGIN) {
        Text("Тестовий мешканець: кв. 12, пароль Eco2026!", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { state.switchMode(AuthMode.REGISTER) }) { Text("Немає облікового запису? Зареєструватися") }
    } else {
        TextButton(onClick = { state.switchMode(AuthMode.LOGIN) }) { Text("Вже маєте обліковий запис? Увійти") }
    }
}

/** Картка привітання після входу. */
@Composable
private fun WelcomeCard(r: Resident, onLogout: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AuthHeader("Вітаємо, ${r.name}!", "Квартира №${r.apartment} · ${r.email}")
            Text("Ваша квартира цього місяця спожила на 18 % менше енергії, ніж у середньому по комплексу.", style = MaterialTheme.typography.bodyLarge)
            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Вийти") }
        }
    }
}
