package ua.kpi.ecodim.data.remote.dto

import com.google.gson.annotations.SerializedName

data class TelemetryDto(
    val timestamp: Long,
    @SerializedName("load_kw") val loadKw: Double,
    @SerializedName("solar_kw") val solarKw: Double,
    val voltage: Double,
    val frequency: Double,
    @SerializedName("power_factor") val powerFactor: Double,
)

data class SectionDto(
    val id: Int,
    val name: String,
    val floors: Int,
    @SerializedName("area_m2") val areaM2: Double,
    @SerializedName("solar_kwp") val solarKwp: Double,
    @SerializedName("heat_kwh_year") val heatKwhYear: Double,
)

data class ApartmentDto(
    val number: Int,
    @SerializedName("section_id") val sectionId: Int,
    val floor: Int,
    @SerializedName("area_m2") val areaM2: Double,
    val residents: Int,
)

data class ReadingDto(
    val apartment: Int,
    val period: String,
    @SerializedName("day_kwh") val dayKwh: Double,
    @SerializedName("night_kwh") val nightKwh: Double,
)

data class DeviceDto(
    val id: Int,
    val name: String,
    val category: String,
    @SerializedName("rated_kw") val ratedKw: Double,
    @SerializedName("is_on") val isOn: Boolean,
    val level: Int,
    val adjustable: Boolean,
    @SerializedName("min_level") val minLevel: Int,
    val priority: Int,
)

data class DeviceStateDto(@SerializedName("is_on") val isOn: Boolean, val level: Int)

data class TariffDto(val day: Double, val night: Double)

data class ErrorDto(val message: String?)

/** Відповідь Open-Meteo: паралельні масиви, де однаковий індекс означає ту саму годину. */
data class ForecastDto(val hourly: HourlyDto?)

data class HourlyDto(
    val time: List<Long>?,
    @SerializedName("temperature_2m") val temperature: List<Double?>?,
    @SerializedName("cloud_cover") val cloudCover: List<Double?>?,
    @SerializedName("shortwave_radiation") val radiation: List<Double?>?,
)
