package ua.kpi.energyhousing.pr3

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.kpi.energyhousing.R

/**
 * ПР3, базовий рівень: заголовок, зображення з ресурсів і одна
 * кнопка, яка змінює текст при натисканні.
 */
@Composable
fun Pr3Basic() {
    var showTip by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.complex_name), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        // Image + painterResource: векторне зображення з res/drawable
        Image(
            painter = painterResource(R.drawable.ic_eco_building),
            contentDescription = stringResource(R.string.building_image_desc),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)),
        )
        Text(
            text = if (showTip) "Сонячні панелі на дахах покривають до 35 % потреб будинку в електроенергії."
            else "Натисніть кнопку, щоб дізнатися, як комплекс економить енергію.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(onClick = { showTip = !showTip }) {
            Text(if (showTip) "Сховати" else "Як ми економимо?")
        }
    }
}
