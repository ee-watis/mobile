package ua.kpi.energyhousing.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import ua.kpi.energyhousing.core.files.RecordRules
import ua.kpi.energyhousing.core.files.SampleConsumption
import ua.kpi.energyhousing.core.pdf.ReportBuilder
import ua.kpi.energyhousing.data.pdf.PdfReportWriter
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Зразки файлів, щоб перевірити екрани на емуляторі з порожньою галереєю.
 * Це намальовані ілюстрації, а не справжні фото; далі вони проходять той самий шлях, що й файли користувача.
 */
object SampleMedia {
    fun photos(): List<Pair<String, () -> InputStream>> = listOf(
        "Зразок СЕС на даху.jpg" to { picture(2400, 1800, ::solarRoof) },
        "Зразок ТП-1.jpg" to { picture(1800, 2400, ::substation) },
        "Зразок зарядна станція.jpg" to { picture(2400, 1600, ::charger) },
    )

    fun documents(clock: () -> Long): List<Pair<String, () -> InputStream>> = listOf(
        "Зразок паспорт об'єкта.pdf" to { pdf(clock()) },
        "Зразок акт огляду.docx" to { docx(listOf("Акт огляду обладнання", "Об'єкт: СЕС даху секції A, 120 панелей, 50 кВт.",
            "Кріплення панелей затягнуто, пошкоджень скла не виявлено.", "Опір ізоляції кабелів постійного струму в нормі.",
            "Рекомендовано очистити панелі від пилу до початку весняного сезону.")) },
    )

    private fun pdf(now: Long): InputStream = ByteArrayOutputStream().also {
        val data = SampleConsumption.generate(7, now, listOf(RecordRules.sections.first()))
        PdfReportWriter("ЕкоДім · зразок документа").write(ReportBuilder.basic(RecordRules.sections.first(), data), it)
    }.toByteArray().inputStream()

    /** Мінімальний коректний DOCX: три обов'язкові частини в ZIP-архіві. */
    private fun docx(paragraphs: List<String>): InputStream = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            fun part(name: String, xml: String) { zip.putNextEntry(ZipEntry(name)); zip.write(("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + xml).toByteArray()); zip.closeEntry() }
            part("[Content_Types].xml", """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""")
            part("_rels/.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            part("word/document.xml", """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""" +
                paragraphs.joinToString("") { "<w:p><w:r><w:t>$it</w:t></w:r></w:p>" } + "</w:body></w:document>")
        }
    }.toByteArray().inputStream()

    private fun picture(w: Int, h: Int, draw: (Canvas, Float, Float) -> Unit): InputStream {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        draw(Canvas(b), w.toFloat(), h.toFloat())
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 95, it); b.recycle() }.toByteArray().inputStream()
    }

    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private fun line(c: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; strokeWidth = w; style = Paint.Style.STROKE }
    private fun sky(c: Canvas, w: Float, h: Float, top: Int, bottom: Int) =
        c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, 0f, h * .7f, top, bottom, Shader.TileMode.CLAMP) })

    private fun solarRoof(c: Canvas, w: Float, h: Float) {
        sky(c, w, h, Color.rgb(79, 164, 222), Color.rgb(222, 240, 250))
        c.drawCircle(w * .84f, h * .17f, h * .085f, fill(Color.rgb(255, 214, 79)))
        c.drawRect(0f, h * .62f, w, h, fill(Color.rgb(176, 164, 150)))
        for (row in 0..1) for (i in 0..3) {
            val x = w * (.05f + i * .235f); val y = h * (.42f + row * .27f); val pw = w * .2f; val ph = h * .2f; val sk = w * .03f
            val p = Path().apply { moveTo(x + sk, y); lineTo(x + pw + sk, y); lineTo(x + pw, y + ph); lineTo(x, y + ph); close() }
            c.drawPath(p, fill(Color.rgb(25, 55, 109)))
            for (k in 1..3) c.drawLine(x + sk + pw * k / 4, y, x + pw * k / 4, y + ph, line(Color.rgb(110, 150, 205), 5f))
            for (k in 1..2) c.drawLine(x + sk * (1 - k / 3f), y + ph * k / 3, x + sk * (1 - k / 3f) + pw, y + ph * k / 3, line(Color.rgb(110, 150, 205), 5f))
            c.drawPath(p, line(Color.rgb(220, 226, 232), 9f))
        }
    }

    private fun substation(c: Canvas, w: Float, h: Float) {
        sky(c, w, h, Color.rgb(150, 178, 196), Color.rgb(235, 239, 240))
        c.drawRect(0f, h * .78f, w, h, fill(Color.rgb(122, 145, 98)))
        c.drawRect(w * .14f, h * .36f, w * .86f, h * .82f, fill(Color.rgb(214, 205, 186)))
        c.drawRect(w * .1f, h * .32f, w * .9f, h * .38f, fill(Color.rgb(110, 98, 90)))
        for (i in 0..1) {
            val x = w * (.22f + i * .31f)
            c.drawRect(x, h * .47f, x + w * .25f, h * .82f, fill(Color.rgb(84, 110, 122)))
            for (k in 0..5) c.drawLine(x + w * .04f, h * (.51f + k * .018f), x + w * .21f, h * (.51f + k * .018f), line(Color.rgb(55, 71, 79), 9f))
            val cx = x + w * .125f; val cy = h * .69f; val s = w * .055f
            c.drawPath(Path().apply { moveTo(cx, cy - s); lineTo(cx + s, cy + s * .8f); lineTo(cx - s, cy + s * .8f); close() }, fill(Color.rgb(255, 202, 40)))
            c.drawPath(Path().apply { moveTo(cx + s * .15f, cy - s * .45f); lineTo(cx - s * .25f, cy + s * .25f); lineTo(cx, cy + s * .25f); lineTo(cx - s * .1f, cy + s * .7f); lineTo(cx + s * .3f, cy); lineTo(cx + s * .05f, cy); close() }, fill(Color.BLACK))
        }
    }

    private fun charger(c: Canvas, w: Float, h: Float) {
        c.drawColor(Color.rgb(200, 205, 208))
        c.drawRect(0f, h * .7f, w, h, fill(Color.rgb(97, 105, 110)))
        for (i in 0..2) {
            val x = w * (.12f + i * .3f)
            c.drawRoundRect(x, h * .24f, x + w * .15f, h * .8f, 40f, 40f, fill(Color.rgb(46, 125, 50)))
            c.drawRoundRect(x + w * .02f, h * .3f, x + w * .13f, h * .44f, 18f, 18f, fill(Color.rgb(225, 245, 254)))
            c.drawPath(Path().apply { moveTo(x + w * .15f, h * .5f); cubicTo(x + w * .24f, h * .5f, x + w * .22f, h * .78f, x + w * .17f, h * .74f) }, line(Color.rgb(33, 33, 33), 20f))
            c.drawLine(x - w * .05f, h, x, h * .82f, line(Color.WHITE, 14f))
        }
    }
}
