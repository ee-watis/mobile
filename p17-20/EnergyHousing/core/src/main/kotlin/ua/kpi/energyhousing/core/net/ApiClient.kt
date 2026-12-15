package ua.kpi.energyhousing.core.net

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import ua.kpi.energyhousing.core.net.auth.AuthInterceptor
import ua.kpi.energyhousing.core.net.auth.TokenProvider
import ua.kpi.energyhousing.core.net.mock.MockEcoDimServer
import java.util.concurrent.TimeUnit

/**
 * Фабрика мережевого шару: OkHttpClient → Retrofit → інтерфейси API.
 *
 * Ланцюжок перехоплювачів: [додаткові] → AuthInterceptor (якщо є токен) → сервер-заглушка.
 * Таймаут виклику обмежує загальний час запиту, щоб «зависання» сервера
 * перетворилося на SocketTimeoutException, який далі обробляє ErrorMapper.
 */
class ApiClient(
    val server: MockEcoDimServer,
    private val tokenProvider: TokenProvider? = null,
    private val extraInterceptors: List<Interceptor> = emptyList(),
    private val callTimeoutSec: Long = 10,
) {
    val gson: Gson = GsonBuilder().create()

    val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(callTimeoutSec, TimeUnit.SECONDS)
            .apply {
                extraInterceptors.forEach { addInterceptor(it) }
                tokenProvider?.let { addInterceptor(AuthInterceptor(it)) }
            }
            .addInterceptor(server) // останній: «відповідає» замість реального сервера
            .build()
    }

    val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    inline fun <reified T> create(): T = retrofit.create(T::class.java)

    companion object {
        /** Базова адреса API. Для справжнього сервера на ПК з емулятора: http://10.0.2.2:5156/ */
        const val BASE_URL = "https://api.ecodim.local/"
    }
}
