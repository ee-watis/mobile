package ua.kpi.energyhousing.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.energyhousing.core.files.ConsumptionRecord
import ua.kpi.energyhousing.core.files.CsvCodec
import ua.kpi.energyhousing.core.files.FileTime
import ua.kpi.energyhousing.core.files.JsonCodec
import ua.kpi.energyhousing.core.files.RecordAnalytics
import ua.kpi.energyhousing.core.files.RecordQuery
import ua.kpi.energyhousing.core.files.RecordSort
import ua.kpi.energyhousing.core.files.RecordStatus
import ua.kpi.energyhousing.core.files.SampleConsumption

/** ПР22: формати CSV і JSON, фільтрація та сортування. */
class RecordFilesTest {
    private fun t(s: String) = FileTime.parse(s)!!
    private val a = ConsumptionRecord(t("2026-12-20 08:00"), "Секція A", 120.5, 9.1)
    private val b = ConsumptionRecord(t("2026-12-21 10:30"), "Паркінг, рівень \"-1\"", 40.0, 22.0, RecordStatus.WARNING)

    @Test fun `CSV зберігає коми і лапки в тексті`() {
        val text = CsvCodec.encode(listOf(a, b))
        assertTrue(text.contains("\"Паркінг, рівень \"\"-1\"\"\""))
        val r = CsvCodec.decode(text)
        assertEquals(listOf(a, b), r.records); assertTrue(r.errors.isEmpty())
    }

    @Test fun `CSV з Excel - BOM і перенесення CRLF`() =
        assertEquals(listOf(a), CsvCodec.decode("\uFEFF" + CsvCodec.encode(listOf(a)).replace("\n", "\r\n")).records)

    @Test fun `перенесення рядка всередині лапок не розриває запис`() {
        val r = a.copy(section = "Секція\nA")
        assertEquals(listOf(r), CsvCodec.decode(CsvCodec.encode(listOf(r))).records)
    }

    @Test fun `пошкоджені рядки CSV не заважають прочитати решту`() {
        val text = CsvCodec.encode(listOf(a)) + "2026-02-31 10:00,A,1,1,NORMAL\n2026-12-20 08:00,A,багато,1,NORMAL\nкоротко,1\n2026-12-20 08:00,A,1,1,OK\n2026-12-20 08:00,A,-1,1,NORMAL\n"
        val r = CsvCodec.decode(text)
        assertEquals(1, r.records.size)
        assertEquals(listOf(3, 4, 5, 6, 7), r.errors.map { it.line })
        assertEquals(listOf("неправильна дата", "споживання не є числом", "очікувалося 5 колонок, є 2", "невідомий статус", "споживання поза межами 0–5000 кВт·год"), r.errors.map { it.reason })
    }

    @Test fun `CSV без заголовка і порожній файл`() {
        assertEquals(1, CsvCodec.decode("1,2,3\n").errors.size)
        assertEquals(0, CsvCodec.decode("").errors.size)
    }

    @Test fun `JSON зберігає вкладену структуру і додаткові параметри`() {
        val rec = a.copy(voltage = 231.4, temperature = 20.5)
        val text = JsonCodec.encode(listOf(rec, b))
        assertTrue(text.contains("\"params\"") && text.contains("\"voltage\": 231.4"))
        assertEquals(setOf(rec, b), JsonCodec.decode(text).records.toSet())
    }

    @Test fun `помилки JSON - синтаксис, версія, пропущені поля`() {
        assertEquals("файл не є коректним JSON", JsonCodec.decode("}{").errors.single().reason)
        assertEquals("файл не є коректним JSON", JsonCodec.decode("[1,2]").errors.single().reason)
        assertEquals("непідтримувана версія формату", JsonCodec.decode("{\"version\":9}").errors.single().reason)
        val r = JsonCodec.decode("""{"version":1,"sections":[{"section":"A","readings":[{"time":"2026-12-20 08:00","status":"NORMAL"},{"time":"2026-12-20 08:00","status":"NORMAL","kwh":1,"powerKw":2}]}]}""")
        assertEquals(1, r.records.size); assertEquals("споживання не є числом", r.errors.single().reason)
        assertTrue(JsonCodec.decode("  ").errors.isEmpty())
    }

    @Test fun `фільтр періоду включає межі`() {
        val q = RecordQuery(from = a.time, to = b.time)
        assertEquals(2, q.apply(listOf(a, b)).size)
        assertEquals(listOf(b), q.copy(from = a.time + 1).apply(listOf(a, b)))
        assertEquals(listOf(a), RecordQuery(sections = setOf("Секція A")).apply(listOf(a, b)))
    }

    @Test fun сортування() {
        assertEquals(listOf(b, a), RecordQuery().apply(listOf(a, b)))
        assertEquals(listOf(a, b), RecordQuery(sort = RecordSort.KWH_DESC).apply(listOf(b, a)))
        assertEquals(listOf(b, a), RecordQuery(sort = RecordSort.POWER_DESC).apply(listOf(a, b)))
        assertEquals(listOf(a, b), RecordQuery(sort = RecordSort.DATE_ASC).apply(listOf(b, a)))
    }

    @Test fun `підсумки за добу - також під час переходу на літній час`() {
        val data = SampleConsumption.generate(10, t("2026-04-02 12:00")) // 29 березня доба має 23 години
        val days = RecordAnalytics.byDay(data)
        assertEquals(10, days.size)
        assertEquals("24.03.2026", FileTime.date(days.first().day)); assertEquals("02.04.2026", FileTime.date(days.last().day))
        assertEquals(data.sumOf { it.kwh }, RecordAnalytics.bySection(data).sumOf { it.second }, 1e-6)
    }

    @Test fun `дата перевіряється строго`() = listOf("2026-02-31 10:00", "2026-1-1 10:00", "24.12.2026", "", "2026-12-24 18:00x").forEach { assertNull(it, FileTime.parse(it)) }
}
