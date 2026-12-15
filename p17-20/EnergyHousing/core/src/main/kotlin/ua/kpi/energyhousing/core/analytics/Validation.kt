package ua.kpi.energyhousing.core.analytics

import ua.kpi.energyhousing.core.net.dto.ApartmentDto
import ua.kpi.energyhousing.core.net.dto.ComplexInfoDto

/** Доменна модель ЖК після перевірки DTO: усі поля гарантовано заповнені. */
data class ComplexInfo(
    val name: String,
    val address: String,
    val sections: Int,
    val apartments: Int,
    val energyClass: String,
    val solarKwp: Double,
    val updatedAt: String,
)

/**
 * Перевірка отриманих даних (ПР10, базовий рівень): сервер міг надіслати JSON
 * без потрібних полів або з неможливими значеннями. Повертає або модель, або перелік проблем.
 */
object DtoValidator {
    fun complex(dto: ComplexInfoDto?): Result<ComplexInfo> {
        if (dto == null) return Result.failure(IllegalArgumentException("порожня відповідь"))
        val problems = buildList {
            if (dto.name.isNullOrBlank()) add("немає назви")
            if (dto.address.isNullOrBlank()) add("немає адреси")
            if ((dto.sections ?: 0) <= 0) add("кількість секцій ≤ 0")
            if ((dto.apartments ?: 0) <= 0) add("кількість квартир ≤ 0")
            if (dto.energyClass.isNullOrBlank() || dto.energyClass !in listOf("A", "B", "C", "D", "E", "F", "G")) add("невідомий енергоклас")
            if ((dto.solarKwp ?: -1.0) < 0) add("від'ємна потужність СЕС")
        }
        if (problems.isNotEmpty()) return Result.failure(IllegalArgumentException(problems.joinToString(", ")))
        return Result.success(
            ComplexInfo(dto.name!!, dto.address!!, dto.sections!!, dto.apartments!!, dto.energyClass!!, dto.solarKwp!!, dto.updatedAt ?: "—")
        )
    }

    /** Квартиру без лічильника або з порожнім масивом місяців відкидаємо (не ламаючи весь список). */
    fun isValid(a: ApartmentDto): Boolean =
        a.number > 0 && a.areaM2 > 0 && a.meter != null && !a.monthly.isNullOrEmpty() && a.monthly.all { it.kwh >= 0 }
}
