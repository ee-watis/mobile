package ua.kpi.energyhousing.core.net.error

import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.delay
import retrofit2.HttpException
import ua.kpi.energyhousing.core.net.dto.ErrorBodyDto
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Єдина модель помилки застосунку (ПР12). Будь-який виняток мережевого шару
 * перетворюється на один з цих типів, і далі UI працює лише з ними.
 *
 * @property userMessage текст, зрозумілий мешканцю (без стеку і технічних деталей)
 * @property transient тимчасова помилка: має сенс повторити запит автоматично
 */
sealed class AppError(val userMessage: String, val transient: Boolean, val code: Int? = null) {
    data object NoInternet : AppError("Немає підключення до інтернету. Перевірте Wi-Fi або мобільні дані.", transient = false)
    data object Timeout : AppError("Сервер не відповів вчасно. Спробуємо ще раз.", transient = true)
    data class Network(val detail: String) : AppError("Зв'язок із сервером перервано.", transient = true)
    data class BadRequest(val detail: String) : AppError("Некоректний запит: $detail", false, 400)
    data class Unauthorized(val detail: String) : AppError("Потрібно увійти знову: $detail", false, 401)
    data class Forbidden(val detail: String) : AppError("Недостатньо прав: $detail", false, 403)
    data class NotFound(val detail: String) : AppError("Не знайдено: $detail", false, 404)
    data class Conflict(val detail: String) : AppError("Конфлікт даних: $detail", false, 409)
    data class Validation(val detail: String) : AppError("Дані не прийнято: $detail", false, 422)
    data object TooManyRequests : AppError("Забагато запитів. Зачекайте кілька секунд.", true, 429)
    data class Server(val httpCode: Int, val detail: String) :
        AppError("Помилка сервера ($httpCode): $detail", transient = httpCode in TRANSIENT_HTTP, code = httpCode)
    data class Parsing(val detail: String) : AppError("Сервер повернув некоректні дані.", transient = false)
    data class InvalidInput(val detail: String) : AppError(detail, transient = false)
    data class Unknown(val detail: String) : AppError("Невідома помилка: $detail", transient = false)

    /** Коротка назва типу для журналу. */
    val kind: String get() = this::class.simpleName ?: "Error"

    companion object {
        /** Коди, які зазвичай означають тимчасовий стан сервера. */
        val TRANSIENT_HTTP = setOf(502, 503, 504)
    }
}

/**
 * Централізований перетворювач винятків у AppError. Усі ViewModel викликають
 * лише його, тому правила «який код що означає» описані в одному місці.
 */
object ErrorMapper {
    private val gson = Gson()

    fun map(t: Throwable): AppError = when (t) {
        is AppErrorException -> t.error
        is UnknownHostException, is ConnectException -> AppError.NoInternet
        is SocketTimeoutException -> AppError.Timeout
        is HttpException -> fromHttp(t.code(), t.response()?.errorBody()?.string())
        is JsonParseException, is IllegalStateException -> AppError.Parsing(t.message ?: t.javaClass.simpleName)
        is java.io.EOFException -> AppError.Parsing("JSON обірвано")
        is com.google.gson.stream.MalformedJsonException -> AppError.Parsing(t.message ?: "MalformedJson")
        is IOException -> AppError.Network(t.message ?: "IOException")
        else -> AppError.Unknown(t.message ?: t.javaClass.simpleName)
    }

    /** Розбирає тіло помилки {"error": ..., "message": ...} і обирає тип за HTTP-кодом. */
    fun fromHttp(code: Int, body: String?): AppError {
        val msg = runCatching { gson.fromJson(body, ErrorBodyDto::class.java)?.message }.getOrNull() ?: "HTTP $code"
        return when (code) {
            400 -> AppError.BadRequest(msg)
            401 -> AppError.Unauthorized(msg)
            403 -> AppError.Forbidden(msg)
            404 -> AppError.NotFound(msg)
            409 -> AppError.Conflict(msg)
            422 -> AppError.Validation(msg)
            429 -> AppError.TooManyRequests
            in 500..599 -> AppError.Server(code, msg)
            else -> AppError.Unknown("HTTP $code: $msg")
        }
    }
}

/** Виняток-обгортка, щоб передати вже готовий AppError крізь корутини. */
class AppErrorException(val error: AppError) : Exception(error.userMessage)

/** Результат мережевої операції без винятків: або дані, або помилка. */
sealed class NetResult<out T> {
    data class Success<T>(val data: T) : NetResult<T>()
    data class Failure(val error: AppError) : NetResult<Nothing>()
}

/** Виконує блок і загортає результат/помилку в NetResult через ErrorMapper. */
suspend fun <T> safeCall(block: suspend () -> T): NetResult<T> = try {
    NetResult.Success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Throwable) {
    NetResult.Failure(ErrorMapper.map(e))
}

/** Параметри повторних спроб з експоненційною затримкою: 500 мс, 1 с, 2 с ... */
data class RetryPolicy(
    val maxAttempts: Int = 3,
    val initialDelayMs: Long = 500,
    val factor: Double = 2.0,
    val maxDelayMs: Long = 4_000,
) {
    fun delayFor(attempt: Int): Long =
        (initialDelayMs * Math.pow(factor, (attempt - 1).toDouble())).toLong().coerceAtMost(maxDelayMs)
}

/**
 * Retry-логіка (ПР10/ПР12, просунутий рівень): повторює запит лише для тимчасових
 * помилок (таймаут, обрив, 429, 502–504). Постійні помилки (400, 401, 404 ...) повторювати
 * немає сенсу – вони повертаються одразу.
 *
 * @param onRetry викликається перед кожною повторною спробою (для журналу і UI)
 */
suspend fun <T> retrying(
    policy: RetryPolicy = RetryPolicy(),
    onRetry: suspend (attempt: Int, error: AppError, delayMs: Long) -> Unit = { _, _, _ -> },
    block: suspend (attempt: Int) -> T,
): T {
    var attempt = 1
    while (true) {
        try {
            return block(attempt)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            val error = ErrorMapper.map(e)
            if (!error.transient || attempt >= policy.maxAttempts) throw AppErrorException(error)
            val wait = policy.delayFor(attempt)
            onRetry(attempt, error, wait)
            delay(wait)
            attempt++
        }
    }
}

/** Один запис журналу помилок. */
data class ErrorEntry(
    val timeMs: Long,
    val operation: String,
    val kind: String,
    val code: Int?,
    val message: String,
    val attempt: Int = 1,
) {
    fun format(): String {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(timeMs))
        val c = code?.let { " HTTP $it" } ?: ""
        return "$time [$kind$c] $operation (спроба $attempt): $message"
    }
}

/** Журнал помилок. Реалізації: у пам'яті (+ Logcat у застосунку) і у файлі. */
interface ErrorLogger {
    fun log(entry: ErrorEntry)
    fun entries(): List<ErrorEntry>
    fun clear()
}

/** Журнал у пам'яті з обмеженням розміру (найновіші записи першими). */
class InMemoryErrorLogger(private val limit: Int = 50) : ErrorLogger {
    private val items = CopyOnWriteArrayList<ErrorEntry>()
    override fun log(entry: ErrorEntry) {
        items.add(0, entry)
        while (items.size > limit) items.removeAt(items.lastIndex)
    }
    override fun entries(): List<ErrorEntry> = items.toList()
    override fun clear() = items.clear()
}

/**
 * Журнал у текстовому файлі (просунутий рівень ПР12): кожна помилка – окремий рядок
 * у форматі TSV. Файл переживає перезапуск застосунку і його можна надіслати для аналізу.
 */
class FileErrorLogger(private val file: File) : ErrorLogger {
    @Synchronized
    override fun log(entry: ErrorEntry) {
        file.parentFile?.mkdirs()
        file.appendText(listOf(entry.timeMs, entry.operation, entry.kind, entry.code ?: "", entry.attempt, entry.message.replace('\t', ' ').replace('\n', ' ')).joinToString("\t") + "\n")
    }

    @Synchronized
    override fun entries(): List<ErrorEntry> {
        if (!file.exists()) return emptyList()
        return file.readLines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 6) null else ErrorEntry(p[0].toLong(), p[1], p[2], p[3].toIntOrNull(), p[5], p[4].toInt())
        }.asReversed()
    }

    @Synchronized
    override fun clear() { file.delete() }

    val path: String get() = file.absolutePath
    val sizeBytes: Long get() = if (file.exists()) file.length() else 0
}
