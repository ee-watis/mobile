package ua.kpi.energyhousing.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.energyhousing.core.energy.EnergyFlowModel
import ua.kpi.energyhousing.core.energy.FlowInputs
import ua.kpi.energyhousing.core.energy.LoadZone
import ua.kpi.energyhousing.core.energy.Trend
import ua.kpi.energyhousing.core.files.RecordStatus
import ua.kpi.energyhousing.core.files.SampleConsumption
import ua.kpi.energyhousing.core.media.DocxReader
import ua.kpi.energyhousing.core.media.FileTypes
import ua.kpi.energyhousing.core.media.ImageScale
import ua.kpi.energyhousing.core.media.MediaItem
import ua.kpi.energyhousing.core.media.MediaKind
import ua.kpi.energyhousing.core.media.MediaQuery
import ua.kpi.energyhousing.core.media.MediaSort
import ua.kpi.energyhousing.core.media.TitleRules
import ua.kpi.energyhousing.core.monitor.CpuScope
import ua.kpi.energyhousing.core.monitor.CpuTimes
import ua.kpi.energyhousing.core.monitor.History
import ua.kpi.energyhousing.core.monitor.Metric
import ua.kpi.energyhousing.core.monitor.ResourceLevel
import ua.kpi.energyhousing.core.monitor.ResourceSnapshot
import ua.kpi.energyhousing.core.monitor.formatBytes
import ua.kpi.energyhousing.core.pdf.Block
import ua.kpi.energyhousing.core.pdf.ReportBuilder
import ua.kpi.energyhousing.core.pdf.ReportRequest
import ua.kpi.energyhousing.core.pdf.ReportSection
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** ПР21: модель перетоків енергії. */
class EnergyFlowTest {
    @Test fun `баланс зберігає енергію за будь-яких умов`() {
        for (sun in 0..100 step 20) for (load in 0..150 step 30) for (bat in listOf(0f, 10f, 55f, 100f)) {
            val b = EnergyFlowModel.balance(FlowInputs(sun.toFloat(), 35f, load.toFloat(), bat))
            assertEquals(b.loadKw + b.batteryKw, b.solarKw + b.gridKw, 0.01f)
            assertTrue(b.autonomyPct in 0f..100f)
        }
    }

    @Test fun `повний акумулятор не заряджається, розряджений не віддає`() {
        assertEquals(0f, EnergyFlowModel.balance(FlowInputs(100f, 35f, 10f, 100f)).batteryKw, 0f)
        assertEquals(0f, EnergyFlowModel.balance(FlowInputs(0f, 35f, 80f, 10f)).batteryKw, 0f)
    }

    @Test fun `заряд лишається в межах`() {
        var i = FlowInputs(0f, 35f, 150f, 20f); repeat(100) { i = EnergyFlowModel.step(i, 1f) }
        assertEquals(10f, i.batteryPct, 0f)
        i = FlowInputs(100f, 35f, 0f, 90f); repeat(100) { i = EnergyFlowModel.step(i, 1f) }
        assertEquals(100f, i.batteryPct, 0f)
    }

    @Test fun `генерація найбільша за кута 35 градусів`() {
        assertEquals(120f, EnergyFlowModel.solarKw(100f, 35f), 0.01f)
        assertTrue(EnergyFlowModel.solarKw(100f, 80f) < 90f)
        assertEquals(0f, EnergyFlowModel.solarKw(100f, 130f), 0f)
    }

    @Test fun `зони і тренд`() {
        assertEquals(LoadZone.LOW, LoadZone.of(35f)); assertEquals(LoadZone.NORMAL, LoadZone.of(35.1f)); assertEquals(LoadZone.CRITICAL, LoadZone.of(100f))
        assertEquals(Trend.FLAT, Trend.of(10f, 10.5f)); assertEquals(Trend.UP, Trend.of(10f, 12f)); assertEquals(Trend.DOWN, Trend.of(12f, 10f))
    }
}

/** ПР23: типи файлів, назви, розміри, DOCX. */
class MediaTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun docx(entry: String, xml: String) = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { it.putNextEntry(ZipEntry(entry)); it.write(xml.toByteArray()); it.closeEntry() } }.toByteArray().inputStream()

    @Test fun `тип визначається за вмістом, а не за розширенням`() {
        assertEquals(MediaKind.IMAGE, FileTypes.detect(bytes(0xFF, 0xD8, 0xFF, 0xE0), "без розширення"))
        assertEquals(MediaKind.IMAGE, FileTypes.detect(bytes(0x89, 0x50, 0x4E, 0x47), "a.png"))
        assertEquals(MediaKind.IMAGE, FileTypes.detect("RIFF0000WEBP".toByteArray(), "a"))
        assertEquals(MediaKind.PDF, FileTypes.detect("%PDF-1.7".toByteArray(), "a.jpg"))
        assertEquals(MediaKind.DOCX, FileTypes.detect(bytes(0x50, 0x4B, 3, 4), "Акт.DOCX"))
        assertNull(FileTypes.detect(bytes(0x50, 0x4B, 3, 4), "архів.zip"))
        assertNull(FileTypes.detect("MZ".toByteArray(), "фото.jpg"))
        assertNull(FileTypes.detect(ByteArray(0), "порожній.pdf"))
    }

    @Test fun `перейменування`() {
        assertNull(TitleRules.error("Панель 1", listOf("Панель 2")))
        assertNotNull(TitleRules.error("  ", emptyList())); assertNotNull(TitleRules.error("a/b", emptyList()))
        assertNotNull(TitleRules.error("x".repeat(61), emptyList())); assertEquals("Така назва вже є", TitleRules.error("панель 2 ", listOf("Панель 2")))
    }

    @Test fun `зменшення зображення`() {
        assertEquals(2, ImageScale.sampleSize(4000, 3000, 1600)); assertEquals(1, ImageScale.sampleSize(1600, 900, 1600)); assertEquals(8, ImageScale.sampleSize(4000, 3000, 320))
        assertEquals(1600 to 1200, ImageScale.fit(4000, 3000, 1600)); assertEquals(100 to 50, ImageScale.fit(100, 50, 1600)); assertEquals(1600 to 1, ImageScale.fit(100_000, 10, 1600))
    }

    @Test fun `текст DOCX збирається з фрагментів абзацу`() {
        val xml = """<w:document xmlns:w="x"><w:p><w:r><w:t>Акт </w:t></w:r><w:r><w:t>огляду &amp; ремонту</w:t></w:r></w:p><w:p/><w:p><w:r><w:t>Друге</w:t></w:r></w:p></w:document>"""
        assertEquals(listOf("Акт огляду & ремонту", "Друге"), DocxReader.paragraphs(docx("word/document.xml", xml)))
        assertThrows(IllegalArgumentException::class.java) { DocxReader.paragraphs(docx("other.xml", "<a/>")) }
    }

    @Test fun `DOCX не може підвантажити локальний файл через сутність`() {
        val xml = """<!DOCTYPE d [<!ENTITY x SYSTEM "file:///etc/hostname">]><w:document xmlns:w="x"><w:p><w:r><w:t>A&x;B</w:t></w:r></w:p></w:document>"""
        assertEquals(listOf("AB"), DocxReader.paragraphs(docx("word/document.xml", xml)))
    }

    @Test fun `фільтр і сортування файлів`() {
        val i = MediaItem("1", "Щит", MediaKind.IMAGE, 10, 1, "1"); val p = MediaItem("2", "Акт", MediaKind.PDF, 99, 2, "1"); val all = listOf(i, p)
        assertEquals(listOf(p, i), MediaQuery().apply(all)); assertEquals(listOf(i), MediaQuery(setOf(MediaKind.IMAGE)).apply(all)); assertEquals(listOf(p), MediaQuery(text = "акт").apply(all))
        assertEquals(listOf(p, i), MediaQuery(sort = MediaSort.NAME).apply(all)); assertEquals(listOf(i, p), MediaQuery(sort = MediaSort.TYPE).apply(all)); assertEquals(listOf(p, i), MediaQuery(sort = MediaSort.SIZE).apply(all))
    }
}

/** ПР24: зміст звіту. */
class ReportTest {
    private val data = SampleConsumption.generate(30, 1_798_000_000_000L)
    private val request = ReportRequest(author = "Найчук Д.")

    @Test fun `вибрані розділи починаються з нової сторінки`() {
        val blocks = ReportBuilder.full(request.copy(sections = setOf(ReportSection.TABLE, ReportSection.SUMMARY)), data, 0)
        assertEquals(2, blocks.count { it == Block.PageBreak })
        assertEquals(listOf("Зміст", "1. Підсумок", "2. Таблиця показань"), blocks.filterIsInstance<Block.Heading>().map { it.text })
        assertEquals(data.size, blocks.filterIsInstance<Block.Table>().single().rows.size)
    }

    @Test fun `форма перевіряється`() {
        assertNull(request.error()); assertNotNull(request.copy(author = " ").error()); assertNotNull(request.copy(tariff = 0.0).error())
        assertNotNull(request.copy(tariff = Double.NaN).error()); assertNotNull(request.copy(sections = emptySet()).error())
        assertThrows(IllegalArgumentException::class.java) { ReportBuilder.full(request.copy(title = ""), data, 0) }
        assertThrows(IllegalArgumentException::class.java) { ReportBuilder.basic("A", emptyList()) }
    }

    @Test fun `аварійні рядки позначено, поради відповідають даним`() {
        val t = ReportBuilder.styled(data).filterIsInstance<Block.Table>().single()
        assertEquals(data.count { it.status == RecordStatus.FAULT }, t.alert.size); assertTrue(t.alert.all { t.rows[it].last() == "аварія" })
        assertTrue(ReportBuilder.advice(data, 4.32).any { it.contains("ІТП") })
        val calm = listOf("A", "B", "C", "D", "E").map { data.first().copy(section = it, voltage = 230.0, status = RecordStatus.NORMAL) }
        assertEquals(listOf("Показники в нормі, додаткових дій не потрібно."), ReportBuilder.advice(calm, 4.32))
    }
}

/** ПР26: розрахунок показників. */
class MonitorTest {
    private fun snap(cpu: Float) = ResourceSnapshot(0, cpu, CpuScope.SYSTEM, 4, 3, 4, 50, false, 30f, storageUsed = 1, storageTotal = 2)

    @Test fun `CPU рахується за різницею лічильників`() {
        val a = CpuTimes.parse("cpu  100 0 100 700 100 0 0 0 0 0")!!; val b = CpuTimes.parse("cpu  150 0 150 750 150 0 0 0 0 0")!!
        assertEquals(50f, CpuTimes.usage(a, b), 0.01f); assertEquals(0f, CpuTimes.usage(a, a), 0f)
        assertNull(CpuTimes.parse("cpu0 1 2 3 4")); assertNull(CpuTimes.parse("cpu a b c d")); assertNull(CpuTimes.parse(""))
    }

    @Test fun `рівні - для батареї небезпечне мале значення`() {
        assertEquals(ResourceLevel.OK, Metric.CPU.level(59.9f)); assertEquals(ResourceLevel.WARN, Metric.CPU.level(60f)); assertEquals(ResourceLevel.CRITICAL, Metric.CPU.level(85f))
        assertEquals(ResourceLevel.OK, Metric.BATTERY.level(31f)); assertEquals(ResourceLevel.WARN, Metric.BATTERY.level(30f)); assertEquals(ResourceLevel.CRITICAL, Metric.BATTERY.level(15f))
    }

    @Test fun `історія обмежена`() {
        var h = History(3); (1..5).forEach { h += snap(it.toFloat()) }
        assertEquals(listOf(3f, 4f, 5f), h.series(Metric.CPU)); assertEquals(75f, h.series(Metric.RAM).last(), 0f)
    }

    @Test fun `мережа і розміри`() {
        assertEquals(0f, Metric.networkPct(1024), 0f); assertEquals(100f, Metric.networkPct(10L * 1024 * 1024 * 2), 0f); assertEquals(50f, Metric.networkPct(100 * 1024), 0.1f)
        assertEquals("512 Б", formatBytes(512)); assertEquals("1,5 КБ", formatBytes(1536)); assertEquals("200 МБ", formatBytes(200L shl 20))
        assertFalse(formatBytes(3L shl 40).contains("ГБ"))
    }
}
