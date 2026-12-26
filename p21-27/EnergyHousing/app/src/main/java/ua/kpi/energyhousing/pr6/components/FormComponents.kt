package ua.kpi.energyhousing.pr6.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.ui.theme.EcoGreen

/** Заголовок форми з іконкою та поясненням, навіщо її заповнювати. */
@Composable
fun FormHeader(title: String, subtitle: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Текстове поле з валідацією:
 * - helper – сіра підказка, поки помилки немає;
 * - error – червоний текст і червона рамка;
 * - showValid – зелена галочка, коли значення коректне.
 */
@Composable
fun ValidatedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    helper: String? = null,
    error: String? = null,
    showValid: Boolean = false,
    placeholder: String? = null,
    icon: ImageVector? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        leadingIcon = icon?.let { { Icon(it, null) } },
        trailingIcon = if (showValid && error == null) { { Icon(Icons.Filled.CheckCircle, "Коректно", tint = EcoGreen) } } else null,
        isError = error != null,
        supportingText = (error ?: helper)?.let { { Text(it) } },
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (isPassword) KeyboardType.Password else keyboardType),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Підказка-чекліст вимог до пароля: виконані пункти позначаються зеленим. */
@Composable
fun PasswordRequirements(requirements: List<Pair<String, Boolean>>) {
    Column(Modifier.padding(start = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        requirements.forEach { (text, ok) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (ok) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null,
                    tint = if (ok) EcoGreen else MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
                Text("  $text", style = MaterialTheme.typography.bodyMedium,
                    color = if (ok) EcoGreen else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Чекбокс згоди з текстом помилки під ним. */
@Composable
fun ConsentCheckbox(checked: Boolean, onChange: (Boolean) -> Unit, text: String, error: String?, enabled: Boolean = true) {
    Column {
        // Увесь рядок (чекбокс + текст) реагує на натискання – так зручніше на телефоні
        Row(
            Modifier.fillMaxWidth().toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp)) }
    }
}

/** Кнопка надсилання: під час обробки показує індикатор і блокується. */
@Composable
fun SubmitButton(text: String, loading: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled && !loading, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            Text("  Перевіряємо дані…")
        } else Text(text)
    }
}
