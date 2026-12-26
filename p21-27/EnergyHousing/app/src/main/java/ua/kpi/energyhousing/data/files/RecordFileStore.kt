package ua.kpi.energyhousing.data.files

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ua.kpi.energyhousing.core.files.ConsumptionRecord
import ua.kpi.energyhousing.core.files.CsvCodec
import ua.kpi.energyhousing.core.files.JsonCodec
import ua.kpi.energyhousing.core.files.ParseResult
import java.io.File

enum class FileFormat(val title: String, val fileName: String, val mime: String) {
    CSV("CSV", "consumption.csv", "text/csv"),
    JSON("JSON", "consumption.json", "application/json");

    fun encode(r: List<ConsumptionRecord>): String = if (this == CSV) CsvCodec.encode(r) else JsonCodec.encode(r)
    fun decode(text: String): ParseResult = if (this == CSV) CsvCodec.decode(text) else JsonCodec.decode(text)
}

/** Вміст файлу разом із рядками, які не вдалося прочитати. raw = null, якщо файлу немає. */
data class FileContent(val raw: String?, val result: ParseResult)

/**
 * Файли показань у внутрішньому сховищі (filesDir/data) – інші застосунки їх не бачать, дозволи не потрібні.
 * Усі операції йдуть у Dispatchers.IO, а Mutex не дає двом корутинам писати в один файл одночасно.
 */
class RecordFileStore(private val dir: File, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val lock = Mutex()
    fun file(f: FileFormat) = File(dir, f.fileName)

    suspend fun read(f: FileFormat): FileContent = locked { load(f) }

    /** Дописує запис. CSV просто доповнюється рядком, а JSON – це одне дерево, тож його треба переписати повністю. */
    suspend fun append(f: FileFormat, r: ConsumptionRecord): FileContent = locked {
        val target = file(f)
        if (f == FileFormat.CSV && target.length() > 0) target.appendText(CsvCodec.row(r) + "\n")
        else {
            val old = load(f)
            // Пошкоджений JSON не перезаписуємо: інакше старі дані зникли б назавжди
            check(old.result.errors.isEmpty()) { "Файл пошкоджено (${old.result.errors.first().reason}). Видаліть його або відновіть." }
            write(f, f.encode(old.result.records + r))
        }
        load(f)
    }

    suspend fun save(f: FileFormat, records: List<ConsumptionRecord>): FileContent = locked { write(f, f.encode(records)); load(f) }

    suspend fun appendRaw(f: FileFormat, text: String): FileContent = locked { dir.mkdirs(); file(f).appendText(text); load(f) }

    suspend fun delete(f: FileFormat): FileContent = locked { file(f).delete(); load(f) }

    private suspend fun <T> locked(block: () -> T): T = withContext(io) { lock.withLock { block() } }

    private fun load(f: FileFormat): FileContent {
        val src = file(f)
        if (!src.exists()) return FileContent(null, ParseResult(emptyList(), emptyList()))
        val text = src.readText()
        return FileContent(text, f.decode(text))
    }

    /** Спершу тимчасовий файл, потім перейменування: збій посеред запису не зіпсує старі дані. */
    private fun write(f: FileFormat, text: String) {
        dir.mkdirs()
        val tmp = File(dir, f.fileName + ".tmp")
        tmp.writeText(text)
        check(tmp.renameTo(file(f))) { "Не вдалося зберегти ${f.fileName}" }
    }
}
