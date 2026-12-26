package ua.kpi.energyhousing.ui.viz

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.kpi.energyhousing.data.media.MediaRepository
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.StatusBanner
import java.io.File

/** Перегляд PDF у застосунку: у пам'яті лише одна сторінка, решта малюється за потреби. */
@Composable
fun PdfPages(file: File, modifier: Modifier = Modifier, maxHeight: Dp = 460.dp) {
    var page by remember(file) { mutableIntStateOf(0) }
    var count by remember(file) { mutableIntStateOf(0) }
    var bitmap by remember(file) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(file) { mutableStateOf(false) }
    LaunchedEffect(file, page) {
        withContext(Dispatchers.IO) { runCatching { MediaRepository.pageCount(file) to MediaRepository.renderPdf(file, page, 900) } }
            .onSuccess { (n, b) -> count = n; bitmap = b }.onFailure { failed = true }
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (failed) StatusBanner("Не вдалося відкрити PDF: файл пошкоджено", BannerKind.ERROR)
        bitmap?.let {
            Image(it.asImageBitmap(), "Сторінка ${page + 1} PDF", Modifier.heightIn(max = maxHeight).border(1.dp, MaterialTheme.colorScheme.outlineVariant), contentScale = ContentScale.Fit)
        }
        if (count > 1) Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ page-- }, enabled = page > 0) { Text("Назад") }
            Text("${page + 1} з $count")
            TextButton({ page++ }, enabled = page < count - 1) { Text("Далі") }
        }
    }
}
