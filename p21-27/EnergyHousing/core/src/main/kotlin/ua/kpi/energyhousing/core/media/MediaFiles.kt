package ua.kpi.energyhousing.core.media

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

enum class MediaKind(val title: String, val ext: String) {
    IMAGE("Фото", "jpg"), PDF("PDF", "pdf"), DOCX("DOCX", "docx");
}

/** Файл, прикріплений до енергетичного об'єкта. file – ім'я у внутрішньому сховищі, title – те, що бачить користувач. */
data class MediaItem(
    val file: String,
    val title: String,
    val kind: MediaKind,
    val sizeBytes: Long,
    val addedAt: Long,
    val objectId: String,
    /** Скільки важив оригінал до стиснення (для документів збігається з sizeBytes). */
    val originalBytes: Long = sizeBytes,
)

object FileTypes {
    /**
     * Тип визначається за першими байтами, а не за розширенням: перейменований .exe не пройде.
     * DOCX – це ZIP-архів, тому для нього додатково перевіряється розширення.
     */
    fun detect(head: ByteArray, name: String): MediaKind? {
        fun starts(vararg b: Int) = head.size >= b.size && b.indices.all { head[it] == b[it].toByte() }
        fun ascii(from: Int, s: String) = head.size >= from + s.length && s.indices.all { head[from + it] == s[it].code.toByte() }
        return when {
            starts(0xFF, 0xD8, 0xFF) -> MediaKind.IMAGE
            starts(0x89, 0x50, 0x4E, 0x47) -> MediaKind.IMAGE
            ascii(0, "RIFF") && ascii(8, "WEBP") -> MediaKind.IMAGE
            ascii(0, "%PDF-") -> MediaKind.PDF
            starts(0x50, 0x4B, 0x03, 0x04) && name.endsWith(".docx", ignoreCase = true) -> MediaKind.DOCX
            else -> null
        }
    }
}

/** Перевірка нової назви файлу: повертає текст помилки або null. */
object TitleRules {
    const val MAX = 60
    private val forbidden = Regex("""[\\/:*?"<>|\n]""")
    fun error(title: String, others: List<String>): String? = when {
        title.isBlank() -> "Назва не може бути порожньою"
        title.trim().length > MAX -> "Назва довша за $MAX символів"
        forbidden.containsMatchIn(title) -> "Символи \\ / : * ? \" < > | заборонені"
        others.any { it.equals(title.trim(), ignoreCase = true) } -> "Така назва вже є"
        else -> null
    }
}

enum class MediaSort(val title: String) { DATE_DESC("Нові"), DATE_ASC("Старі"), TYPE("Тип"), NAME("Назва"), SIZE("Розмір") }

data class MediaQuery(val kinds: Set<MediaKind> = emptySet(), val sort: MediaSort = MediaSort.DATE_DESC, val text: String = "") {
    fun apply(items: List<MediaItem>): List<MediaItem> = items
        .filter { (kinds.isEmpty() || it.kind in kinds) && it.title.contains(text.trim(), ignoreCase = true) }
        .sortedWith(
            when (sort) {
                MediaSort.DATE_DESC -> compareByDescending { it.addedAt }
                MediaSort.DATE_ASC -> compareBy { it.addedAt }
                MediaSort.TYPE -> compareBy<MediaItem> { it.kind }.thenByDescending { it.addedAt }
                MediaSort.NAME -> compareBy { it.title.lowercase() }
                MediaSort.SIZE -> compareByDescending { it.sizeBytes }
            },
        )
}

/** Розрахунок розмірів зображення перед декодуванням. */
object ImageScale {
    /** Степінь двійки для BitmapFactory.Options.inSampleSize: декодоване фото ще не менше за maxSide. */
    fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
        require(maxSide > 0)
        var s = 1
        while (maxOf(width, height) / (s * 2) >= maxSide) s *= 2
        return s
    }

    /** Остаточний розмір зі збереженням пропорцій; менші фото не збільшуються. */
    fun fit(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        val k = maxSide.toDouble() / maxOf(width, height)
        return if (k >= 1) width to height
        else (width * k).toInt().coerceAtLeast(1) to (height * k).toInt().coerceAtLeast(1)
    }
}

/**
 * Попередній перегляд DOCX без сторонніх бібліотек: файл – це ZIP, текст лежить у word/document.xml,
 * абзаци позначені тегом w:p, фрагменти тексту – w:t.
 */
object DocxReader {
    /** Захист від «zip-бомби»: розпаковуємо не більше цього обсягу. */
    private const val MAX_XML = 8L * 1024 * 1024

    fun paragraphs(input: InputStream, limit: Int = 200): List<String> {
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.forEach { e ->
                if (e.name == "word/document.xml") return parse(Limited(zip, MAX_XML), limit)
            }
        }
        throw IllegalArgumentException("у файлі немає word/document.xml")
    }

    private fun parse(xml: InputStream, limit: Int): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inText = false
        SAXParserFactory.newInstance().newSAXParser().parse(xml, object : DefaultHandler() {
            // У документа Word немає DTD; порожня сутність не дає парсеру читати зовнішні файли (XXE)
            override fun resolveEntity(publicId: String?, systemId: String?) = org.xml.sax.InputSource(java.io.StringReader(""))
            override fun startElement(uri: String?, local: String?, q: String, a: Attributes?) {
                when (q) { "w:t" -> inText = true; "w:tab" -> sb.append(' '); "w:br" -> sb.append('\n') }
            }
            override fun characters(ch: CharArray, start: Int, length: Int) { if (inText) sb.append(ch, start, length) }
            override fun endElement(uri: String?, local: String?, q: String) {
                if (q == "w:t") inText = false
                if (q == "w:p") { if (sb.isNotBlank() && out.size < limit) out += sb.toString().trim(); sb.clear() }
            }
        })
        return out
    }

    private class Limited(s: InputStream, private var left: Long) : FilterInputStream(s) {
        private fun spend(n: Int): Int { if (n > 0) { left -= n; require(left >= 0) { "документ завеликий для перегляду" } }; return n }
        override fun read(): Int = super.read().also { if (it >= 0) spend(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = spend(super.read(b, off, len))
        override fun close() = Unit
    }
}
