package ua.kpi.energyhousing.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import ua.kpi.energyhousing.core.pdf.Block
import ua.kpi.energyhousing.data.media.MediaRepository
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.coroutineContext

data class ReportFile(val file: File, val pages: Int) { val name: String get() = file.name }

/** Папка filesDir/reports: генерація у фоновому потоці, список, перегляд сторінок, видалення. */
class ReportStore(private val context: Context, private val clock: () -> Long) {
    private val dir = File(context.filesDir, "reports")

    suspend fun create(prefix: String, blocks: List<Block>, onPage: (Int, Int) -> Unit = { _, _ -> }): ReportFile = withContext(Dispatchers.Default) {
        dir.mkdirs()
        val ctx = coroutineContext
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(clock())
        val target = generateSequence(1) { it + 1 }.map { File(dir, if (it == 1) "$prefix-$stamp.pdf" else "$prefix-$stamp-$it.pdf") }.first { !it.exists() }
        try {
            val pages = target.outputStream().buffered().use { out ->
                PdfReportWriter("ЕкоДім · звіт сформовано автоматично").write(blocks, out) { d, t -> ctx.ensureActive(); onPage(d, t) }
            }
            ReportFile(target, pages)
        } catch (e: Throwable) {
            target.delete() // недописаний файл після помилки або скасування не лишаємо
            throw e
        }
    }

    suspend fun list(prefix: String): List<ReportFile> = withContext(Dispatchers.IO) {
        dir.listFiles { f -> f.name.startsWith("$prefix-") && f.extension == "pdf" }.orEmpty()
            .sortedByDescending { it.name }.mapNotNull { f -> runCatching { ReportFile(f, MediaRepository.pageCount(f)) }.getOrNull() }
    }

    suspend fun page(r: ReportFile, index: Int, width: Int = 900): Bitmap = withContext(Dispatchers.IO) { MediaRepository.renderPdf(r.file, index, width) }
    suspend fun delete(r: ReportFile) = withContext(Dispatchers.IO) { r.file.delete(); Unit }
    fun shareUri(r: ReportFile): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", r.file)
}
