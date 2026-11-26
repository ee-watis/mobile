package ua.kpi.energyhousing.core.net.auth

import okhttp3.Interceptor
import okhttp3.Response

/** Джерело поточного токена (DataStore, ViewModel або тест). */
fun interface TokenProvider {
    fun token(): String?
}

/**
 * Interceptor OkHttp (ПР11, середній рівень): автоматично додає заголовок
 * "Authorization: Bearer <token>" до кожного запиту, крім входу.
 * Завдяки цьому інтерфейс AuthApi не містить параметрів токена взагалі.
 */
class AuthInterceptor(private val provider: TokenProvider) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val token = provider.token()
        if (token.isNullOrBlank() || request.url.encodedPath.endsWith("/auth/login")) {
            return chain.proceed(request)
        }
        return chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())
    }
}
