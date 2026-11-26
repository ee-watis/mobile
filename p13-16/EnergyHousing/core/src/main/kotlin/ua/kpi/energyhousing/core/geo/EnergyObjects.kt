package ua.kpi.energyhousing.core.geo

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Географічна точка (широта, довгота) – аналог LatLng / GeoPoint без залежності від Android. */
data class LatLon(val lat: Double, val lon: Double)

/** Типи енергетичних об'єктів житлового комплексу. */
enum class ObjectType(val title: String, val short: String) {
    SOLAR("Сонячна станція", "СЕС"),
    WIND("Вітрогенератор", "ВЕУ"),
    HEAT_POINT("Тепловий пункт", "ІТП"),
    HEAT_PUMP("Тепловий насос", "ТН"),
    SUBSTATION("Трансформаторна підстанція", "ТП"),
    BATTERY("Накопичувач енергії", "BESS"),
    EV_CHARGER("Зарядна станція", "EV"),
    LIGHTING("Вуличне освітлення", "LED"),
}

/** Стан роботи об'єкта. */
enum class ObjectStatus(val title: String) {
    WORKING("Працює"),
    STANDBY("Резерв"),
    MAINTENANCE("Обслуговування"),
    FAULT("Аварія"),
}

/**
 * Енергетичний об'єкт ЖК «ЕкоДім».
 * @property powerKw встановлена потужність, кВт
 * @property loadPct поточне завантаження, %
 * @property updatedAt дата і час останнього оновлення телеметрії (сортується як рядок)
 */
data class EnergyObject(
    val id: Int,
    val name: String,
    val type: ObjectType,
    val status: ObjectStatus,
    val powerKw: Double,
    val loadPct: Int,
    val section: String,
    val location: LatLon,
    val description: String,
    val updatedAt: String,
) {
    /** Поточна потужність з урахуванням завантаження. */
    val currentKw: Double get() = if (status == ObjectStatus.WORKING) (powerKw * loadPct / 100.0 * 10).roundToInt() / 10.0 else 0.0
}

/**
 * Демонстраційні об'єкти комплексу. Адреса і координати вигадані (умовна ділянка в Києві),
 * дані сталі, щоб скріншоти й тести були відтворюваними.
 */
object ComplexObjects {
    /** Центр комплексу – сюди за замовчуванням дивиться мапа. */
    val center = LatLon(50.44200, 30.45000)

    val all: List<EnergyObject> = listOf(
        EnergyObject(1, "СЕС даху секції A", ObjectType.SOLAR, ObjectStatus.WORKING, 50.0, 38, "A", LatLon(50.44238, 30.44905),
            "120 панелей по 420 Вт, мережевий інвертор, віддача надлишку в мережу за «зеленим» тарифом.", "2026-11-26 09:40"),
        EnergyObject(2, "СЕС даху секції B", ObjectType.SOLAR, ObjectStatus.WORKING, 60.0, 41, "B", LatLon(50.44262, 30.45062),
            "144 панелі, гібридний інвертор з підключенням до накопичувача BESS-1.", "2026-11-26 09:42"),
        EnergyObject(3, "СЕС даху секції C", ObjectType.SOLAR, ObjectStatus.MAINTENANCE, 40.0, 0, "C", LatLon(50.44158, 30.45118),
            "96 панелей; планова заміна інвертора, станцію тимчасово відключено.", "2026-11-25 16:10"),
        EnergyObject(4, "ІТП секції A", ObjectType.HEAT_POINT, ObjectStatus.WORKING, 350.0, 64, "A", LatLon(50.44226, 30.44872),
            "Індивідуальний тепловий пункт з погодозалежним регулюванням і обліком тепла.", "2026-11-26 09:35"),
        EnergyObject(5, "ІТП секції C", ObjectType.HEAT_POINT, ObjectStatus.WORKING, 280.0, 58, "C", LatLon(50.44139, 30.45152),
            "Тепловий пункт секції C, працює в парі з тепловим насосом.", "2026-11-26 09:31"),
        EnergyObject(6, "Тепловий насос паркінгу", ObjectType.HEAT_PUMP, ObjectStatus.WORKING, 45.0, 72, "Двір", LatLon(50.44190, 30.44972),
            "Повітря–вода, COP 3,8; підігрів пандусів і вентиляції підземного паркінгу.", "2026-11-26 09:44"),
        EnergyObject(7, "Трансформаторна підстанція ТП-1", ObjectType.SUBSTATION, ObjectStatus.WORKING, 630.0, 47, "Двір", LatLon(50.44305, 30.44950),
            "10/0,4 кВ, 630 кВА; живлення всіх секцій і паркінгу, АВР на резервну лінію.", "2026-11-26 09:45"),
        EnergyObject(8, "Накопичувач BESS-1", ObjectType.BATTERY, ObjectStatus.STANDBY, 100.0, 0, "Двір", LatLon(50.44290, 30.45002),
            "LiFePO4, 200 кВт·год; згладжує пікові навантаження і живить ліфти при відключеннях.", "2026-11-26 09:20"),
        EnergyObject(9, "Зарядна станція EV-1 (паркінг)", ObjectType.EV_CHARGER, ObjectStatus.WORKING, 22.0, 90, "Двір", LatLon(50.44180, 30.44940),
            "Чотири порти Type 2 по 22 кВт для мешканців, оплата через застосунок.", "2026-11-26 09:46"),
        EnergyObject(10, "Зарядна станція EV-2 (гостьова)", ObjectType.EV_CHARGER, ObjectStatus.FAULT, 50.0, 0, "Двір", LatLon(50.44120, 30.45020),
            "Швидка станція CCS 50 кВт; несправність силового модуля, викликано сервіс.", "2026-11-26 08:05"),
        EnergyObject(11, "Освітлення скверу", ObjectType.LIGHTING, ObjectStatus.WORKING, 6.0, 100, "Двір", LatLon(50.44210, 30.45200),
            "36 LED-світильників з датчиками руху і руху сонця, керування за розкладом.", "2026-11-26 07:30"),
        EnergyObject(12, "Освітлення вул. Сонячна", ObjectType.LIGHTING, ObjectStatus.WORKING, 9.0, 100, "Двір", LatLon(50.44330, 30.44850),
            "Вуличні опори вздовж фасаду, диммування вночі до 40 %.", "2026-11-26 07:28"),
        EnergyObject(13, "Вітрогенератор на даху B", ObjectType.WIND, ObjectStatus.STANDBY, 5.0, 0, "B", LatLon(50.44270, 30.45085),
            "Вертикальна вітроустановка 5 кВт; автоматично вмикається при вітрі понад 4 м/с.", "2026-11-26 09:10"),
        EnergyObject(14, "Тепловий насос секції B", ObjectType.HEAT_PUMP, ObjectStatus.MAINTENANCE, 60.0, 0, "B", LatLon(50.44250, 30.45030),
            "Грунтовий тепловий насос; сервісна перевірка компресора.", "2026-11-24 14:00"),
    )

    fun byId(id: Int) = all.first { it.id == id }
}

/** Геометричні функції для роботи з координатами. */
object Geo {
    private const val EARTH_RADIUS_M = 6_371_000.0

    /** Відстань між двома точками за формулою гаверсинусів, метри. */
    fun distanceM(a: LatLon, b: LatLon): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Азимут від точки a до b у градусах (0 – північ, 90 – схід). */
    fun bearingDeg(a: LatLon, b: LatLon): Double {
        val y = sin(Math.toRadians(b.lon - a.lon)) * cos(Math.toRadians(b.lat))
        val x = cos(Math.toRadians(a.lat)) * sin(Math.toRadians(b.lat)) - sin(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * cos(Math.toRadians(b.lon - a.lon))
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** Назва напрямку для азимута: «пн», «пн-сх» ... */
    fun direction(bearing: Double): String = listOf("пн", "пн-сх", "сх", "пд-сх", "пд", "пд-зх", "зх", "пн-зх")[((bearing + 22.5) / 45).toInt() % 8]

    fun formatDistance(m: Double): String = if (m < 1000) "${m.roundToInt()} м" else "${(m / 100).roundToInt() / 10.0} км"
}

/**
 * Схема території для мапи: контури секцій, паркінгу і скверу та проїзди.
 * Малюється поверх тайлів OpenStreetMap, а без інтернету слугує власною «підкладкою».
 */
object SitePlan {
    data class Area(val name: String, val points: List<LatLon>, val kind: Kind)
    enum class Kind { BUILDING, PARKING, GREEN }

    private fun rect(lat: Double, lon: Double, dLat: Double, dLon: Double) = listOf(
        LatLon(lat - dLat, lon - dLon), LatLon(lat - dLat, lon + dLon), LatLon(lat + dLat, lon + dLon), LatLon(lat + dLat, lon - dLon),
    )

    val areas = listOf(
        Area("Секція A", rect(50.44232, 30.44890, 0.00016, 0.00045), Kind.BUILDING),
        Area("Секція B", rect(50.44258, 30.45055, 0.00016, 0.00045), Kind.BUILDING),
        Area("Секція C", rect(50.44150, 30.45130, 0.00020, 0.00030), Kind.BUILDING),
        Area("Паркінг", rect(50.44180, 30.44960, 0.00022, 0.00040), Kind.PARKING),
        Area("Сквер", rect(50.44205, 30.45205, 0.00030, 0.00028), Kind.GREEN),
    )

    /** Вулиці та проїзди (ламані). */
    val roads = listOf(
        listOf(LatLon(50.44335, 30.44700), LatLon(50.44335, 30.45300)),          // вул. Сонячна
        listOf(LatLon(50.44100, 30.44700), LatLon(50.44100, 30.45300)),          // вул. Енергетиків
        listOf(LatLon(50.44100, 30.44800), LatLon(50.44335, 30.44800)),          // проїзд західний
        listOf(LatLon(50.44100, 30.45000), LatLon(50.44205, 30.45000), LatLon(50.44205, 30.45130)),
    )
}
