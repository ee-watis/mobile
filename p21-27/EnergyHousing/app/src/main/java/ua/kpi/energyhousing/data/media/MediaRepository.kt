package ua.kpi.energyhousing.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ua.kpi.energyhousing.core.media.DocxReader
import ua.kpi.energyhousing.core.media.FileTypes
import ua.kpi.energyhousing.core.media.ImageScale
import ua.kpi.energyhousing.core.media.MediaItem
import ua.kpi.energyhousing.core.media.MediaKind
import ua.kpi.energyhousing.core.media.TitleRules
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/** Результат додавання: додані файли і причини, чому решту відхилено. */
data class ImportResult(val added: Int, val rejected: List<String>)

/**
 * Фото й документи енергетичних об'єктів (ПР23).
 *
 * Файли копіюються у внутрішнє сховище: URI від системного вибору діє лише тимчасово, а оригінал
 * користувач може видалити. Дозвіл на читання пам'яті не потрібен, бо файл обирає сам користувач.
 * Опис файлів лежить поруч в index.json, самі файли мають випадкові імена.
 *
 * @param scope підтека, щоб дані різних рівнів складності не змішувалися
 */
class MediaRepository(private val context: Context, scope: String, private val clock: () -> Long) {
    private val dir = File(context.filesDir, "media/$scope")
    private val index = File(dir, "index.json")
    private val gson = Gson()
    private val lock = Mutex()
    private val _items = MutableStateFlow<List<MediaItem>>(emptyList())
    val items: StateFlow<List<MediaItem>> = _items.asStateFlow()

    /** Кеш мініатюр обмежено 1/8 пам'яті процесу, розмір рахуємо в кілобайтах. */
    private val thumbs = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    fun file(item: MediaItem) = File(dir, item.file)
    fun shareUri(item: MediaItem): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file(item))

    suspend fun load() = change { it }

    suspend fun importUris(uris: List<Uri>, objectId: String): ImportResult = withContext(Dispatchers.IO) {
        import(uris.map { uri -> displayName(uri) to { context.contentResolver.openInputStream(uri) ?: throw IOException("файл недоступний") } }, objectId)
    }

    /** Спільний шлях для вибраних файлів, знімка з камери та зразків. */
    suspend fun import(sources: List<Pair<String, () -> InputStream>>, objectId: String): ImportResult = withContext(Dispatchers.IO) {
        val added = mutableListOf<MediaItem>()
        val rejected = mutableListOf<String>()
        dir.mkdirs()
        for ((name, open) in sources) {
            val tmp = File(dir, "import.tmp")
            try {
                open().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                val head = ByteArray(16).let { b -> val n = tmp.inputStream().use { it.read(b) }; b.copyOf(n.coerceAtLeast(0)) }
                val kind = FileTypes.detect(head, name) ?: throw IOException("тип не підтримується")
                val target = File(dir, "${UUID.randomUUID()}.${kind.ext}")
                val original = tmp.length()
                if (kind == MediaKind.IMAGE) compress(tmp, target) else tmp.copyTo(target)
                added += MediaItem(target.name, title(name, _items.value + added), kind, target.length(), clock() + added.size, objectId, original)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                rejected += "$name: ${e.message ?: "не вдалося прочитати"}"
            } finally { tmp.delete() }
        }
        change { it + added }
        ImportResult(added.size, rejected)
    }

    suspend fun rename(item: MediaItem, title: String): String? {
        val error = TitleRules.error(title, _items.value.filter { it.objectId == item.objectId && it.file != item.file }.map { it.title })
        if (error == null) change { list -> list.map { if (it.file == item.file) it.copy(title = title.trim()) else it } }
        return error
    }

    suspend fun delete(item: MediaItem) {
        change { list -> list.filter { it.file != item.file } }
        withContext(Dispatchers.IO) { file(item).delete() }
        thumbs.remove(item.file)
    }

    /** Мініатюра фото або першої сторінки PDF; для DOCX мініатюри немає. */
    suspend fun thumbnail(item: MediaItem): Bitmap? = thumbs.get(item.file) ?: withContext(Dispatchers.IO) {
        runCatching {
            when (item.kind) {
                MediaKind.IMAGE -> decode(file(item), 320)
                MediaKind.PDF -> renderPdf(file(item), 0, 320)
                MediaKind.DOCX -> null
            }
        }.getOrNull()?.also { thumbs.put(item.file, it) }
    }

    suspend fun fullImage(item: MediaItem): Bitmap? = withContext(Dispatchers.IO) { runCatching { decode(file(item), MAX_SIDE) }.getOrNull() }
    suspend fun docxText(item: MediaItem): List<String> = withContext(Dispatchers.IO) { DocxReader.paragraphs(file(item).inputStream()) }

    private suspend fun change(f: (List<MediaItem>) -> List<MediaItem>) = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = if (index.exists()) gson.fromJson(index.readText(), Array<MediaItem>::class.java).orEmpty().toList() else emptyList()
            val next = f(current)
            if (next != current) { dir.mkdirs(); index.writeText(gson.toJson(next)) }
            _items.value = next
        }
    }

    private fun displayName(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment ?: "файл"

    /** Назва без розширення; якщо така вже є, додаємо номер. */
    private fun title(name: String, existing: List<MediaItem>): String {
        val base = name.substringBeforeLast('.').replace(Regex("""[\\/:*?"<>|\n]"""), " ").trim().take(TitleRules.MAX - 5).ifEmpty { "Файл" }
        val used = existing.map { it.title.lowercase() }.toSet()
        return generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base ($it)" }.first { it.lowercase() !in used }
    }

    private fun compress(src: File, dst: File) {
        val bitmap = decode(src, MAX_SIDE) ?: throw IOException("зображення пошкоджено")
        dst.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    companion object {
        const val MAX_SIDE = 1600

        /**
         * Економне декодування: спершу читаємо лише розміри (inJustDecodeBounds), потім декодуємо одразу
         * зменшене фото (inSampleSize) і доводимо до точного розміру. Поворот беремо з EXIF.
         */
        fun decode(file: File, maxSide: Int): Bitmap? {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, o)
            if (o.outWidth <= 0 || o.outHeight <= 0) return null
            val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
                inSampleSize = ImageScale.sampleSize(o.outWidth, o.outHeight, maxSide)
            }) ?: return null
            val degrees = runCatching { ExifInterface(file.path).rotationDegrees }.getOrDefault(0)
            val (w, h) = ImageScale.fit(raw.width, raw.height, maxSide)
            val m = Matrix().apply { postScale(w.toFloat() / raw.width, h.toFloat() / raw.height); postRotate(degrees.toFloat()) }
            return if (m.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        }

        /** Сторінка PDF у Bitmap через системний PdfRenderer. */
        fun renderPdf(file: File, page: Int, width: Int): Bitmap =
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { pdf ->
                    pdf.openPage(page).use { p ->
                        Bitmap.createBitmap(width, width * p.height / p.width, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(Color.WHITE) // прозорий фон PDF інакше стане чорним
                            p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }

        fun pageCount(file: File): Int =
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } }
    }
}
