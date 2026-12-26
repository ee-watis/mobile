package ua.kpi.ecodim.data.remote

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object Network {
    const val COMPLEX_URL = "https://api.ecodim.local/"
    const val WEATHER_URL = "https://api.open-meteo.com/"

    fun retrofit(baseUrl: String, vararg interceptors: Interceptor): Retrofit {
        val client = OkHttpClient.Builder()
            .callTimeout(10, TimeUnit.SECONDS)
            .apply { interceptors.forEach(::addInterceptor) }
            .build()
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
}
