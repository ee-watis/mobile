package ua.kpi.energyhousing.core.net.dto

import com.google.gson.annotations.SerializedName

/*
 * DTO (Data Transfer Object) – класи, у які Gson перетворює JSON-відповіді сервера.
 * Назви полів JSON задаються через @SerializedName, тому Kotlin-імена можуть відрізнятися.
 * Поля, які сервер теоретично може не надіслати, оголошені nullable: Gson створює
 * об'єкти без конструктора і не перевіряє null, тому перевірку робимо самі (див. Validation.kt).
 */

/** GET /api/complex – загальна інформація про ЖК (ПР10, базовий рівень). */
data class ComplexInfoDto(
    @SerializedName("name") val name: String?,
    @SerializedName("address") val address: String?,
    @SerializedName("sections") val sections: Int?,
    @SerializedName("apartments") val apartments: Int?,
    @SerializedName("energy_class") val energyClass: String?,
    @SerializedName("solar_kwp") val solarKwp: Double?,
    @SerializedName("updated_at") val updatedAt: String?,
)

/** GET /api/sections – секції (корпуси) комплексу. */
data class SectionDto(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String,
    @SerializedName("floors") val floors: Int,
    @SerializedName("solar_kwp") val solarKwp: Double,
)

/** Вкладений об'єкт: лічильник квартири. */
data class MeterDto(
    @SerializedName("serial") val serial: String,
    @SerializedName("type") val type: String,
    @SerializedName("last_reading") val lastReading: Double,
)

/** Елемент вкладеного масиву: споживання за місяць. */
data class MonthlyDto(
    @SerializedName("month") val month: String,
    @SerializedName("kwh") val kwh: Double,
)

/** GET /api/sections/{id}/apartments – квартира з вкладеним лічильником і масивом місяців. */
data class ApartmentDto(
    @SerializedName("number") val number: Int,
    @SerializedName("section_id") val sectionId: Int,
    @SerializedName("area_m2") val areaM2: Double,
    @SerializedName("residents") val residents: Int,
    @SerializedName("meter") val meter: MeterDto?,
    @SerializedName("monthly") val monthly: List<MonthlyDto>?,
)

/** GET /api/tariff – двозонний тариф. */
data class TariffDto(
    @SerializedName("day_rate") val dayRate: Double,
    @SerializedName("night_rate") val nightRate: Double,
    @SerializedName("night_share") val nightShare: Double,
    @SerializedName("valid_from") val validFrom: String,
)

/** GET /api/forecast?days=N – прогноз погоди для розрахунку споживання і генерації. */
data class WeatherDayDto(
    @SerializedName("date") val date: String,
    @SerializedName("temp_c") val tempC: Double,
    @SerializedName("cloud_pct") val cloudPct: Int,
)

/** /api/devices – загальнобудинкове обладнання (ПР9). */
data class DeviceDto(
    @SerializedName("id") val id: Long,
    @SerializedName("name") val name: String,
    @SerializedName("category") val category: String,
    @SerializedName("power_kw") val powerKw: Double,
    @SerializedName("hours_per_day") val hoursPerDay: Double,
    @SerializedName("section_id") val sectionId: Int,
)

/** Тіло POST/PUT /api/devices (id призначає сервер). */
data class DeviceRequest(
    @SerializedName("name") val name: String,
    @SerializedName("category") val category: String,
    @SerializedName("power_kw") val powerKw: Double,
    @SerializedName("hours_per_day") val hoursPerDay: Double,
    @SerializedName("section_id") val sectionId: Int,
)

/** POST /api/auth/login (ПР11). */
data class LoginRequest(
    @SerializedName("username") val username: String,
    @SerializedName("password") val password: String,
)

data class LoginResponse(
    @SerializedName("token") val token: String,
    @SerializedName("expires_in") val expiresIn: Long,
    @SerializedName("role") val role: String,
    @SerializedName("display_name") val displayName: String,
)

/** GET /api/secure/profile – дані поточного користувача з токена. */
data class ProfileDto(
    @SerializedName("username") val username: String,
    @SerializedName("display_name") val displayName: String,
    @SerializedName("role") val role: String,
    @SerializedName("apartment") val apartment: Int?,
)

/** GET /api/admin/report – звіт для керуючого (лише роль MANAGER). */
data class AdminReportDto(
    @SerializedName("total_kwh") val totalKwh: Double,
    @SerializedName("apartments") val apartments: Int,
    @SerializedName("avg_kwh") val avgKwh: Double,
    @SerializedName("top_consumers") val topConsumers: List<ApartmentShortDto>,
)

data class ApartmentShortDto(
    @SerializedName("number") val number: Int,
    @SerializedName("kwh") val kwh: Double,
)

/** POST /api/readings – подання показання лічильника (ПР12). */
data class ReadingRequest(
    @SerializedName("apartment") val apartment: Int,
    @SerializedName("value") val value: Double,
)

data class ReadingAck(
    @SerializedName("apartment") val apartment: Int,
    @SerializedName("previous") val previous: Double,
    @SerializedName("current") val current: Double,
    @SerializedName("consumed") val consumed: Double,
    @SerializedName("accepted_at") val acceptedAt: String,
)

/** Уніфіковане тіло помилки, яке сервер повертає з кодами 4xx/5xx. */
data class ErrorBodyDto(
    @SerializedName("error") val error: String,
    @SerializedName("message") val message: String,
)
