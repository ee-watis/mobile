package ua.kpi.energyhousing.pr4.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.core.auth.PasswordStrength
import ua.kpi.energyhousing.ui.theme.EcoGreen
import ua.kpi.energyhousing.ui.theme.ErrorRed
import ua.kpi.energyhousing.ui.theme.SolarYellow

/**
 * Заголовок екрана авторизації: логотип «еко», назва і підзаголовок.
 */
@Composable
fun AuthHeader(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.Eco, null, tint = EcoGreen, modifier = Modifier.size(48.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Текстове поле з іконкою і повідомленням про помилку під ним.
 *
 * @param error текст помилки або null, якщо поле коректне
 */
@Composable
fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Поле пароля з кнопкою «показати/сховати» та (за бажанням)
 * індикатором надійності пароля.
 */
@Composable
fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Пароль",
    error: String? = null,
    strength: PasswordStrength? = null,
    enabled: Boolean = true,
) {
    var visible by remember { mutableStateOf(false) }
    Column {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            leadingIcon = { Icon(Icons.Filled.Lock, null) },
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Показати пароль")
                }
            },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        if (strength != null && value.isNotEmpty()) PasswordStrengthBar(strength)
    }
}

/** Смужка надійності пароля (колір і довжина залежать від рівня). */
@Composable
private fun PasswordStrengthBar(strength: PasswordStrength) {
    val (progress, color) = when (strength) {
        PasswordStrength.WEAK -> 0.33f to ErrorRed
        PasswordStrength.MEDIUM -> 0.66f to SolarYellow
        PasswordStrength.STRONG -> 1f to EcoGreen
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
        LinearProgressIndicator(progress = { progress }, color = color, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text("Пароль ${strength.label}", style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/**
 * Головна кнопка форми. Під час обробки показує індикатор
 * завантаження і стає неактивною, щоб уникнути повторних натискань.
 */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, loading: Boolean = false, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled && !loading, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("Перевірка…")
        } else {
            Text(text)
        }
    }
}

/** Повідомлення про результат дії: зелене – успіх, червоне – помилка. */
@Composable
fun MessageBanner(message: String?, isError: Boolean) {
    AnimatedVisibility(visible = message != null) {
        val bg = if (isError) Color(0xFFFFEBEE) else Color(0xFFE8F5E9)
        val fg = if (isError) ErrorRed else EcoGreen
        Row(
            Modifier.fillMaxWidth().background(bg, RoundedCornerShape(10.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle, null, tint = fg)
            Text(message.orEmpty(), color = fg, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
