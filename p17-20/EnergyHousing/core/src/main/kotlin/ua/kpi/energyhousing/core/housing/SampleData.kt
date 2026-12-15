package ua.kpi.energyhousing.core.housing

import kotlin.math.roundToInt
import kotlin.random.Random

/** Секція (корпус) житлового комплексу. */
data class SectionInfo(val id: Int, val name: String, val floors: Int, val solarKwp: Double)

/** Квартира комплексу з базовими параметрами. */
data class ApartmentInfo(
    val number: Int,
    val sectionId: Int,
    val areaM2: Double,
    val residents: Int,
)

/** Місячне показання лічильника квартири. */
data class ReadingInfo(val apartment: Int, val month: String, val kwh: Double)

/**
 * Демонстраційні дані ЖК «ЕкоДім». Генеруються детерміновано (фіксований seed),
 * щоб застосунок і тести завжди показували однакові значення.
 */
object SampleData {
    val sections = listOf(
        SectionInfo(1, "Секція A", 9, 50.0),
        SectionInfo(2, "Секція B", 12, 60.0),
        SectionInfo(3, "Секція C", 9, 40.0),
    )

    val months = listOf("2026-05", "2026-06", "2026-07", "2026-08", "2026-09", "2026-10")

    /** По 6 квартир у кожній секції: 1..6 (A), 41..46 (B), 81..86 (C). */
    val apartments: List<ApartmentInfo> by lazy {
        val rnd = Random(11)
        sections.flatMap { s ->
            val first = (s.id - 1) * 40 + 1
            (first until first + 6).map { n ->
                ApartmentInfo(
                    number = n,
                    sectionId = s.id,
                    areaM2 = listOf(38.0, 45.5, 54.0, 62.5, 71.0, 84.0)[rnd.nextInt(6)],
                    residents = rnd.nextInt(1, 5),
                )
            }
        }
    }

    /** Показання за 6 місяців для кожної квартири. */
    val readings: List<ReadingInfo> by lazy {
        val rnd = Random(2026)
        apartments.flatMap { a ->
            months.mapIndexed { i, m ->
                // Влітку менше (сонце, без опалення), восени більше
                val seasonal = listOf(1.0, 0.9, 0.95, 0.95, 1.05, 1.25)[i]
                val base = 90 + a.areaM2 * 1.6 + a.residents * 35
                ReadingInfo(a.number, m, ((base * seasonal + rnd.nextInt(-20, 21)) * 10).roundToInt() / 10.0)
            }
        }
    }

    fun section(id: Int) = sections.first { it.id == id }
}
