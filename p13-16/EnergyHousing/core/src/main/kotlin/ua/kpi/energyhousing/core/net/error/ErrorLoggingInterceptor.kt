package ua.kpi.energyhousing.core.net.error

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Централізоване перехоплення помилок на рівні HTTP (ПР12, середній рівень).
 * Кожен запит з кодом ≥ 400 або з мережевим винятком потрапляє в журнал ще до того,
 * як дійде до ViewModel, тож жоден збій не «загубиться», навіть якщо екран його не показав.
 */
class ErrorLoggingInterceptor(
    private val logger: () -> ErrorLogger,
    private val clock: () -> Long = System::currentTimeMillis,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val operation = "${request.method} ${request.url.encodedPath}"
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            val error = ErrorMapper.map(e)
            logger().log(ErrorEntry(clock(), operation, error.kind, null, e.message ?: e.javaClass.simpleName))
            throw e
        }
        if (!response.isSuccessful) {
            // peekBody читає копію тіла, не «з'їдаючи» його для Retrofit
            val error = ErrorMapper.fromHttp(response.code, response.peekBody(4096).string())
            logger().log(ErrorEntry(clock(), operation, error.kind, response.code, error.userMessage))
        }
        return response
    }
}
