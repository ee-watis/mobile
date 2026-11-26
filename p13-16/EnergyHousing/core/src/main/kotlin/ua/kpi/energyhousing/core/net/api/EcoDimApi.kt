package ua.kpi.energyhousing.core.net.api

import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import ua.kpi.energyhousing.core.net.dto.AdminReportDto
import ua.kpi.energyhousing.core.net.dto.ApartmentDto
import ua.kpi.energyhousing.core.net.dto.ComplexInfoDto
import ua.kpi.energyhousing.core.net.dto.DeviceDto
import ua.kpi.energyhousing.core.net.dto.DeviceRequest
import ua.kpi.energyhousing.core.net.dto.LoginRequest
import ua.kpi.energyhousing.core.net.dto.LoginResponse
import ua.kpi.energyhousing.core.net.dto.ProfileDto
import ua.kpi.energyhousing.core.net.dto.ReadingAck
import ua.kpi.energyhousing.core.net.dto.ReadingRequest
import ua.kpi.energyhousing.core.net.dto.SectionDto
import ua.kpi.energyhousing.core.net.dto.TariffDto
import ua.kpi.energyhousing.core.net.dto.WeatherDayDto

/*
 * Інтерфейси Retrofit: кожен метод описує один HTTP-запит анотаціями (@GET, @POST ...).
 * Реалізацію генерує Retrofit під час виконання (Retrofit.create), а Gson перетворює JSON у DTO.
 */

/** ПР10, базовий рівень: один ендпоінт. Повертає Call, щоб показати enqueue() з колбеками. */
interface ComplexApi {
    @GET("api/complex")
    fun complexCall(): Call<ComplexInfoDto>

    @GET("api/complex")
    suspend fun complex(): ComplexInfoDto
}

/** ПР10, середній і просунутий рівні: кілька ресурсів житлового комплексу. */
interface HousingApi {
    @GET("api/sections")
    suspend fun sections(): List<SectionDto>

    @GET("api/sections/{id}/apartments")
    suspend fun apartments(@Path("id") sectionId: Int): List<ApartmentDto>

    @GET("api/tariff")
    suspend fun tariff(): TariffDto

    @GET("api/forecast")
    suspend fun forecast(@Query("days") days: Int): List<WeatherDayDto>
}

/** ПР9: віддалене джерело даних обладнання (CRUD + пошук). */
interface DeviceApi {
    @GET("api/devices")
    suspend fun devices(@Query("q") query: String? = null): List<DeviceDto>

    @POST("api/devices")
    suspend fun create(@Body body: DeviceRequest): DeviceDto

    @PUT("api/devices/{id}")
    suspend fun update(@Path("id") id: Long, @Body body: DeviceRequest): DeviceDto

    @DELETE("api/devices/{id}")
    suspend fun delete(@Path("id") id: Long): Response<Unit>
}

/** ПР11: вхід і захищені ресурси. Токен у заголовок додає AuthInterceptor, а не кожен метод. */
interface AuthApi {
    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): LoginResponse

    @GET("api/secure/profile")
    suspend fun profile(): ProfileDto

    @GET("api/secure/my-apartment")
    suspend fun myApartment(): ApartmentDto

    @GET("api/secure/devices")
    suspend fun devices(): List<DeviceDto>

    @GET("api/admin/report")
    suspend fun adminReport(): AdminReportDto
}

/** ПР12: подання показань; Response<T> дає доступ до HTTP-коду без винятку. */
interface ReadingApi {
    @POST("api/readings")
    suspend fun submit(@Body body: ReadingRequest): ReadingAck
}
