package ua.kpi.ecodim.data.remote

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import ua.kpi.ecodim.data.remote.dto.ApartmentDto
import ua.kpi.ecodim.data.remote.dto.DeviceDto
import ua.kpi.ecodim.data.remote.dto.DeviceStateDto
import ua.kpi.ecodim.data.remote.dto.ForecastDto
import ua.kpi.ecodim.data.remote.dto.ReadingDto
import ua.kpi.ecodim.data.remote.dto.SectionDto
import ua.kpi.ecodim.data.remote.dto.TariffDto
import ua.kpi.ecodim.data.remote.dto.TelemetryDto
import ua.kpi.ecodim.domain.KYIV

/** API диспетчерської житлового комплексу. */
interface ComplexApi {
    @GET("api/telemetry")
    suspend fun telemetry(): TelemetryDto

    @GET("api/telemetry/history")
    suspend fun history(@Query("hours") hours: Int): List<TelemetryDto>

    @GET("api/sections")
    suspend fun sections(): List<SectionDto>

    @GET("api/apartments")
    suspend fun apartments(): List<ApartmentDto>

    @GET("api/readings")
    suspend fun readings(): List<ReadingDto>

    @POST("api/readings")
    suspend fun submitReading(@Body reading: ReadingDto): ReadingDto

    @GET("api/devices")
    suspend fun devices(): List<DeviceDto>

    @PATCH("api/devices/{id}")
    suspend fun setDevice(@Path("id") id: Int, @Body state: DeviceStateDto): DeviceDto

    @GET("api/tariff")
    suspend fun tariff(): TariffDto
}

/** Відкритий сервіс прогнозу погоди Open-Meteo, ключ не потрібен. */
interface WeatherApi {
    @GET("v1/forecast")
    suspend fun forecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = "temperature_2m,cloud_cover,shortwave_radiation",
        @Query("timeformat") timeFormat: String = "unixtime",
        @Query("timezone") timezone: String = KYIV.id,
        @Query("forecast_days") days: Int = 3,
    ): ForecastDto
}
