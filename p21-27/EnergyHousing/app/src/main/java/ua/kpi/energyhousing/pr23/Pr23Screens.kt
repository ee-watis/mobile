package ua.kpi.energyhousing.pr23

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ua.kpi.energyhousing.core.files.FileTime
import ua.kpi.energyhousing.core.geo.ComplexObjects
import ua.kpi.energyhousing.core.media.MediaItem
import ua.kpi.energyhousing.core.media.MediaKind
import ua.kpi.energyhousing.core.media.MediaSort
import ua.kpi.energyhousing.core.monitor.formatBytes
import ua.kpi.energyhousing.ui.common.BannerKind
import ua.kpi.energyhousing.ui.common.ChipFlow
import ua.kpi.energyhousing.ui.common.Field
import ua.kpi.energyhousing.ui.common.Hint
import ua.kpi.energyhousing.ui.common.ScreenHeader
import ua.kpi.energyhousing.ui.common.StatusBanner
import ua.kpi.energyhousing.ui.common.openFile
import ua.kpi.energyhousing.ui.common.shareFile
import ua.kpi.energyhousing.ui.common.vmFactory
import ua.kpi.energyhousing.ui.viz.PdfPages
import java.io.File

const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
private fun MediaKind.mime() = when (this) { MediaKind.IMAGE -> "image/jpeg"; MediaKind.PDF -> "application/pdf"; MediaKind.DOCX -> DOCX_MIME }
private fun MediaKind.icon(): ImageVector = when (this) { MediaKind.IMAGE -> Icons.Filled.Image; MediaKind.PDF -> Icons.Filled.PictureAsPdf; MediaKind.DOCX -> Icons.Filled.Description }

private fun sizeText(i: MediaItem) =
    if (i.originalBytes > i.sizeBytes) "${formatBytes(i.originalBytes)} → ${formatBytes(i.sizeBytes)}" else formatBytes(i.sizeBytes)

@Composable
private fun Thumb(item: MediaItem, vm: MediaViewModel, modifier: Modifier) {
    val bmp by produceState<Bitmap?>(null, item.file) { value = vm.thumb(item) }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), item.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(item.kind.icon(), item.title, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Плитка галереї: мініатюра, назва, тип і розмір. */
@Composable
private fun Tile(item: MediaItem, vm: MediaViewModel, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Thumb(item, vm, Modifier.fillMaxWidth().aspectRatio(1.25f))
        Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Hint("${item.kind.title} · ${sizeText(item)}")
    }
}

@Composable
private fun ListRow(item: MediaItem, vm: MediaViewModel, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Thumb(item, vm, Modifier.size(56.dp)); Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Hint("${item.kind.title} · ${FileTime.format(item.addedAt)} · ${formatBytes(item.sizeBytes)}")
        }
    }
}

/** Вікно перегляду: фото, сторінки PDF або текст DOCX. */
@Composable
private fun Viewer(item: MediaItem, vm: MediaViewModel, editable: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var renaming by remember { mutableStateOf(false) }
    Dialog(onClose) {
        Surface(shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                Hint("${item.kind.title} · ${FileTime.format(item.addedAt)} · ${sizeText(item)}")
                // Висота стала, щоб вікно не стрибало, коли документ дочитається
                Box(Modifier.fillMaxWidth().height(if (item.kind == MediaKind.PDF) 480.dp else 320.dp), contentAlignment = Alignment.Center) {
                    when (item.kind) {
                        MediaKind.IMAGE -> {
                            val b by produceState<Bitmap?>(null, item.file) { value = vm.full(item) }
                            b?.let { Image(it.asImageBitmap(), "Фото: ${item.title}", Modifier.fillMaxWidth(), contentScale = ContentScale.Fit) } ?: CircularProgressIndicator()
                        }
                        MediaKind.PDF -> PdfPages(vm.file(item), maxHeight = 420.dp)
                        MediaKind.DOCX -> {
                            val text by produceState<Result<List<String>>?>(null, item.file) { value = runCatching { vm.docx(item) } }
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                text?.onSuccess { ps -> ps.forEachIndexed { i, p -> Text(p, fontWeight = if (i == 0) FontWeight.Bold else null) } }
                                    ?.onFailure { StatusBanner("Не вдалося прочитати DOCX: ${it.message}", BannerKind.ERROR) }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (editable) {
                        IconButton({ renaming = true }) { Icon(Icons.Filled.Edit, "Перейменувати") }
                        IconButton({ ctx.shareFile(vm.shareUri(item), item.kind.mime()) }) { Icon(Icons.Filled.Share, "Надіслати") }
                    }
                    IconButton({ if (!ctx.openFile(vm.shareUri(item), item.kind.mime())) { vm.report("Немає застосунку для ${item.kind.title}"); onClose() } }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Відкрити в іншому застосунку") }
                    IconButton({ vm.delete(item); onClose() }) { Icon(Icons.Filled.Delete, "Видалити") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClose) { Text("Закрити") }
                }
            }
        }
    }
    if (renaming) RenameDialog(item, vm) { renaming = false }
}

@Composable
private fun RenameDialog(item: MediaItem, vm: MediaViewModel, onClose: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(item.title) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onClose, title = { Text("Нова назва") },
        text = { Field("Назва файлу", title, { title = it; error = null }, error = error) },
        confirmButton = { TextButton({ vm.rename(item, title) { e -> if (e == null) onClose() else error = e } }) { Text("Зберегти") } },
        dismissButton = { TextButton(onClose) { Text("Скасувати") } })
}

private fun LazyGridScope.wide(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

/** Спільний каркас: панель керування вгорі, нижче сітка або список; лінива сітка створює лише видимі плитки. */
@Composable
private fun MediaScreen(vm: MediaViewModel, editable: Boolean, asList: Boolean, header: @Composable () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val msg by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    // Елемент шукаємо в актуальному списку, щоб після перейменування вікно показало нову назву
    s.visible.find { it.file == opened }?.let { Viewer(it, vm, editable) { opened = null } }
    BoxWithConstraints {
        val columns = if (asList) 1 else (maxWidth / 170.dp).toInt().coerceIn(2, 5)
        LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxSize().padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            wide { Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { header() } }
            if (busy) wide { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Text("  Копіюю і стискаю…") } }
            else msg?.let { (t, ok) -> wide { StatusBanner(t, if (ok) BannerKind.OK else BannerKind.WARN) } }
            if (s.visible.isEmpty() && !busy) wide { Hint(if (s.total == 0) "Файлів ще немає" else "За цими умовами нічого не знайдено") }
            items(s.visible, key = { it.file }) { i -> if (asList) ListRow(i, vm) { opened = i.file } else Tile(i, vm) { opened = i.file } }
        }
    }
}

@Composable
private fun media(level: String): MediaViewModel =
    viewModel(key = "pr23-$level", factory = vmFactory { MediaViewModel(it.media(level)) { it.clock() } })

// ===================== Базовий рівень =====================

/** ПР23, базовий рівень: вибір фото, стиснення, галерея. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Pr23Basic() {
    val vm = media("basic")
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10), vm::add)
    MediaScreen(vm, editable = false, asList = false) {
        ScreenHeader("Фото об'єктів", "Знімки зменшуються до 1600 px перед збереженням")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ pick.launch(PickVisualMediaRequest(ImageOnly)) }) { Text("Обрати фото") }
            OutlinedButton({ vm.addSamples(false) }) { Text("Додати зразки") }
        }
    }
}

// ===================== Середній рівень =====================

@Composable
private fun Filters(vm: MediaViewModel, s: MediaState) {
    ChipFlow(MediaKind.entries, { it in s.query.kinds }, { it.title }, vm::toggleKind)
    ChipFlow(MediaSort.entries, { it == s.query.sort }, { it.title }, vm::sort)
}

/** ПР23, середній рівень: фото разом із PDF і DOCX, перегляд, фільтр і сортування. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Pr23Medium() {
    val vm = media("medium")
    val s by vm.state.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), vm::add)
    MediaScreen(vm, editable = false, asList = false) {
        ScreenHeader("Фото і документи", "Тип визначається за вмістом файлу, а не за назвою")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ pick.launch(arrayOf("image/*", "application/pdf", DOCX_MIME)) }) { Text("Додати файли") }
            OutlinedButton({ vm.addSamples(true) }) { Text("Додати зразки") }
        }
        Filters(vm, s)
    }
}

// ===================== Просунутий рівень =====================

/** ПР23, просунутий рівень: файли вибраного об'єкта, камера, перейменування, список або галерея. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Pr23Advanced() {
    val vm = media("advanced")
    val s by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var asList by rememberSaveable { mutableStateOf(false) }
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), vm::add)
    // Камера записує повнорозмірний знімок у тимчасовий файл, доступний їй через FileProvider
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        shot?.let { path -> if (ok) vm.add("Знімок ${FileTime.format(System.currentTimeMillis()).replace(':', '-')}.jpg") { File(path).inputStream() } }
    }
    MediaScreen(vm, editable = true, asList = asList) {
        ScreenHeader("Файли об'єкта", "${s.target.name} · файлів: ${s.total}")
        ChipFlow(ComplexObjects.all.take(6), { it.id == s.target.id }, { o -> o.name + (s.counts[o.id]?.let { " ($it)" } ?: "") }, vm::choose)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                val f = File(ctx.cacheDir, "camera").apply { mkdirs() }.let { File(it, "shot.jpg") }
                shot = f.path
                val uri: Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                runCatching { camera.launch(uri) }.onFailure { vm.report("На пристрої немає камери") }
            }) { Text("Зняти") }
            Button({ pick.launch(arrayOf("image/*", "application/pdf", DOCX_MIME)) }) { Text("Додати файли") }
            OutlinedButton({ vm.addSamples(true) }) { Text("Зразки") }
            OutlinedButton({ asList = !asList }) { Text(if (asList) "Галерея" else "Список") }
        }
        Field("Пошук за назвою", s.query.text, vm::search, Modifier.fillMaxWidth())
        Filters(vm, s)
    }
}
