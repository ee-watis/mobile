package ua.kpi.ecodim.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import ua.kpi.ecodim.data.remote.dto.ErrorDto
import java.io.IOException
import java.net.SocketTimeoutException

/** Помилка, яку вже можна показати користувачеві. */
sealed class AppError(override val message: String) : Exception(message) {
    class NoConnection : AppError("Немає зв'язку з сервером")
    class Timeout : AppError("Сервер не відповів вчасно")
    class Rejected(text: String) : AppError(text)
    class Server(val code: Int) : AppError("Помилка сервера ($code), спробуйте пізніше")
    class BadData : AppError("Сервер повернув некоректні дані")
}

/** Єдине місце, де винятки мережі перетворюються на [AppError]. */
suspend fun <T> apiCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e.toAppError())
}

private fun Exception.toAppError(): Exception = when (this) {
    is AppError -> this
    is SocketTimeoutException -> AppError.Timeout()
    is HttpException -> if (code() in 400..499) AppError.Rejected(serverMessage() ?: "Запит відхилено (${code()})") else AppError.Server(code())
    is com.google.gson.stream.MalformedJsonException, is java.io.EOFException, is JsonParseException -> AppError.BadData()
    is IOException -> AppError.NoConnection()
    else -> this
}

private fun HttpException.serverMessage(): String? =
    runCatching { Gson().fromJson(response()?.errorBody()?.string(), ErrorDto::class.java)?.message }.getOrNull()

fun Throwable.userMessage(): String = (this as? AppError)?.message ?: "Щось пішло не так"
