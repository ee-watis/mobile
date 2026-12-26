package ua.kpi.energyhousing.data.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import ua.kpi.energyhousing.core.charts.niceStep
import ua.kpi.energyhousing.core.pdf.Block
import java.io.OutputStream
import kotlin.math.ceil

/**
 * Малює блоки звіту на сторінках A4 (595 × 842 пт, 1 пт = 1/72 дюйма).
 *
 * Робота у два етапи: layout() розкладає блоки по сторінках і запам'ятовує команди малювання,
 * тож на момент друку вже відома загальна кількість сторінок для підпису «Сторінка 2 з 5».
 * Довга таблиця сама переходить на наступну сторінку і повторює шапку.
 */
class PdfReportWriter(private val footer: String) {
    private class Page { val ops = mutableListOf<(Canvas) -> Unit>() }

    private val pages = mutableListOf(Page())
    private var y = TOP

    private fun paint(size: Float, color: Int = INK, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private fun stroke(c: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; strokeWidth = w; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private fun draw(op: (Canvas) -> Unit) { pages.last().ops += op }
    private fun newPage() { pages += Page(); y = TOP }
    private fun need(h: Float) { if (y + h > BOTTOM && y > TOP) newPage() }

    /** @param onPage викликається після кожної сторінки: тут оновлюється прогрес і перевіряється скасування */
    fun write(blocks: List<Block>, out: OutputStream, onPage: (done: Int, total: Int) -> Unit = { _, _ -> }): Int {
        layout(blocks)
        val doc = PdfDocument()
        try {
            pages.indices.forEach { i ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, i + 1).create())
                drawPage(page.canvas, i)
                doc.finishPage(page)
                onPage(i + 1, pages.size)
            }
            doc.writeTo(out)
        } finally { doc.close() }
        return pages.size
    }

    fun layout(blocks: List<Block>): Int { blocks.forEach(::place); return pages.size }

    /** Одна сторінка на довільному Canvas: той самий код малює і PDF, і Bitmap. */
    fun drawPage(c: Canvas, i: Int) {
        pages[i].ops.forEach { it(c) }
        c.drawLine(LEFT, HEIGHT - 42f, RIGHT, HEIGHT - 42f, stroke(GRID, .7f))
        c.drawText(footer, LEFT, HEIGHT - 28f, paint(8.5f, MUTED))
        val n = "Сторінка ${i + 1} з ${pages.size}"
        val p = paint(8.5f, MUTED)
        c.drawText(n, RIGHT - p.measureText(n), HEIGHT - 28f, p)
    }

    private fun text(s: String, p: TextPaint, x: Float = LEFT, width: Float = RIGHT - LEFT): Float {
        val l = StaticLayout.Builder.obtain(s, 0, s.length, p, width.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
        need(l.height.toFloat())
        val top = y
        draw { c -> c.save(); c.translate(x, top); l.draw(c); c.restore() }
        y += l.height
        return l.height.toFloat()
    }

    private fun place(b: Block) {
        when (b) {
            is Block.Title -> {
                val start = y
                draw { it.drawRoundRect(RectF(LEFT, start, LEFT + 5, start + 48), 2f, 2f, fill(GREEN)) }
                text(b.text, paint(21f, GREEN, true), LEFT + 16, RIGHT - LEFT - 16)
                text(b.subtitle, paint(11f, MUTED), LEFT + 16, RIGHT - LEFT - 16)
                y = maxOf(y, start + 48) + 14
            }
            is Block.Heading -> { y += 6; need(60f); text(b.text, paint(14.5f, GREEN, true)); y += 6 }
            is Block.Text -> { text(b.text, paint(11f)); y += 8 }
            is Block.Facts -> facts(b)
            is Block.Table -> table(b)
            is Block.Bars -> chart(b.caption) { c, r -> bars(c, r, b.points) }
            is Block.Line -> chart(b.caption) { c, r -> line(c, r, b.points) }
            is Block.Pie -> chart(b.caption, 170f) { c, r -> pie(c, r, b.parts) }
            Block.PageBreak -> if (y > TOP) newPage()
        }
    }

    private fun facts(b: Block.Facts) {
        b.items.forEach { (k, v) ->
            need(22f)
            val top = y
            draw { c ->
                c.drawText(k, LEFT, top + 14, paint(11f, MUTED))
                val p = paint(11f, INK, true)
                c.drawText(v, RIGHT - p.measureText(v), top + 14, p)
                c.drawLine(LEFT, top + 21, RIGHT, top + 21, stroke(GRID, .6f))
            }
            y += 22
        }
        y += 10
    }

    private fun table(b: Block.Table) {
        val unit = (RIGHT - LEFT) / b.weights.sum()
        val xs = b.weights.runningFold(LEFT) { x, w -> x + w * unit }
        val h = 19f
        fun row(cells: List<String>, head: Boolean, bg: Int?) {
            val top = y
            draw { c ->
                if (bg != null) c.drawRect(LEFT, top, RIGHT, top + h, fill(bg))
                val p = paint(9.5f, if (head) Color.WHITE else INK, head)
                cells.forEachIndexed { i, s ->
                    val room = xs[i + 1] - xs[i] - 10
                    var t = s
                    while (t.length > 1 && p.measureText(t) > room) t = t.dropLast(2) + "…"
                    // числові колонки вирівнюються праворуч, щоб розряди стояли один під одним
                    val x = if (!head && s.firstOrNull()?.isDigit() == true && i > 0) xs[i + 1] - 8 - p.measureText(t) else xs[i] + 6
                    c.drawText(t, x, top + 13, p)
                }
                c.drawLine(LEFT, top + h, RIGHT, top + h, stroke(GRID, .5f))
            }
            y += h
        }
        need(h * 3)
        row(b.head, true, GREEN)
        b.rows.forEachIndexed { i, r ->
            if (y + h > BOTTOM) { newPage(); row(b.head, true, GREEN) }
            row(r, false, when { i in b.alert -> Color.rgb(253, 224, 224); i % 2 == 1 -> Color.rgb(244, 249, 243); else -> null })
        }
        y += 12
    }

    private fun chart(caption: String, height: Float = 160f, body: (Canvas, RectF) -> Unit) {
        need(height + 34)
        text(caption, paint(11f, INK, true)); y += 6
        val r = RectF(LEFT, y, RIGHT, y + height)
        draw { body(it, r) }
        y += height + 16
    }

    /** Сітка з «гарним» кроком; повертає функцію перерахунку значення в координату. */
    private fun axis(c: Canvas, r: RectF, max: Double): (Double) -> Float {
        val step = niceStep(max.coerceAtLeast(1.0), 4)
        val top = ceil(max.coerceAtLeast(1.0) / step) * step
        val base = r.bottom - 16
        val y = { v: Double -> (base - v / top * (base - r.top - 6)).toFloat() }
        var v = 0.0
        while (v <= top + step / 100) {
            c.drawLine(r.left + 40, y(v), r.right, y(v), stroke(GRID, .6f))
            val p = paint(8f, MUTED); val s = "%.0f".format(v)
            c.drawText(s, r.left + 34 - p.measureText(s), y(v) + 3, p)
            v += step
        }
        return y
    }

    private fun bars(c: Canvas, r: RectF, pts: List<Pair<String, Double>>) {
        val y = axis(c, r, pts.maxOf { it.second })
        val slot = (r.width() - 40) / pts.size
        pts.forEachIndexed { i, (name, v) ->
            val x = r.left + 40 + slot * i + slot * .22f
            c.drawRoundRect(RectF(x, y(v), x + slot * .56f, r.bottom - 16), 3f, 3f, fill(SERIES[i % SERIES.size]))
            val p = paint(8.5f)
            val value = "%.0f".format(v)
            c.drawText(value, x + slot * .28f - p.measureText(value) / 2, y(v) - 3, p)
            c.drawText(name, x + slot * .28f - p.measureText(name) / 2, r.bottom - 4, p)
        }
    }

    private fun line(c: Canvas, r: RectF, pts: List<Pair<String, Double>>) {
        val y = axis(c, r, pts.maxOf { it.second })
        val w = r.width() - 60
        fun x(i: Int) = r.left + 50 + if (pts.size == 1) w / 2 else w * i / (pts.size - 1)
        val path = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(x(i), y(p.second)) else lineTo(x(i), y(p.second)) } }
        val area = Path(path).apply { lineTo(x(pts.lastIndex), r.bottom - 16); lineTo(x(0), r.bottom - 16); close() }
        c.drawPath(area, fill(Color.argb(38, 2, 119, 189)))
        c.drawPath(path, stroke(BLUE, 2f))
        val every = (pts.size / 8).coerceAtLeast(1)
        pts.forEachIndexed { i, (name, v) ->
            c.drawCircle(x(i), y(v), 2.2f, fill(BLUE))
            if (i % every == 0) { val p = paint(8f, MUTED); c.drawText(name, x(i) - p.measureText(name) / 2, r.bottom - 4, p) }
        }
    }

    private fun pie(c: Canvas, r: RectF, parts: List<Pair<String, Double>>) {
        val total = parts.sumOf { it.second }.takeIf { it > 0 } ?: return
        val d = r.height() - 10
        val box = RectF(r.left + 20, r.top, r.left + 20 + d, r.top + d)
        var from = -90f
        parts.forEachIndexed { i, (name, v) ->
            val sweep = (v / total * 360).toFloat()
            c.drawArc(box, from, sweep, true, fill(SERIES[i % SERIES.size]))
            c.drawArc(box, from, sweep, true, stroke(Color.WHITE, 1.5f))
            from += sweep
            val ly = r.top + 22 + i * 22
            c.drawRoundRect(RectF(box.right + 40, ly - 9, box.right + 51, ly + 2), 2f, 2f, fill(SERIES[i % SERIES.size]))
            c.drawText("$name – ${"%.1f".format(v / total * 100)} %", box.right + 60, ly, paint(10.5f))
        }
    }

    private companion object {
        const val WIDTH = 595
        const val HEIGHT = 842
        const val LEFT = 42f
        const val RIGHT = 553f
        const val TOP = 44f
        const val BOTTOM = 790f
        val INK = Color.rgb(33, 33, 33)
        val MUTED = Color.rgb(97, 97, 97)
        val GRID = Color.rgb(214, 220, 214)
        val GREEN = Color.rgb(46, 125, 50)
        val BLUE = Color.rgb(2, 119, 189)
        val SERIES = intArrayOf(GREEN, BLUE, Color.rgb(239, 108, 0), Color.rgb(106, 27, 154), Color.rgb(84, 110, 122))
    }
}
