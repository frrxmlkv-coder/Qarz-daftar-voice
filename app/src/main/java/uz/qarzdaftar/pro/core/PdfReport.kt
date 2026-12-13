package uz.qarzdaftar.pro.core

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File

/** Hisobot ustuni: weight – kenglik ulushi, right – o'ngga tekislash (summalar). */
data class PdfColumn(val title: String, val weight: Float, val right: Boolean = false)

/**
 * A4 formatidagi jadvalli PDF hisobot. Ko'p sahifali, har sahifada sarlavha qatori va sahifa raqami.
 */
object PdfReport {
    private const val W = 595
    private const val H = 842
    private const val M = 36f
    private const val ROW = 18f

    fun write(
        file: File, title: String, subtitle: String, columns: List<PdfColumn>, rows: List<List<String>>,
        totals: List<String>? = null, footerNote: String? = null, signatures: Boolean = false,
    ) {
        val doc = PdfDocument()
        val text = Paint().apply { textSize = 9f; isAntiAlias = true; color = Color.rgb(30, 30, 30) }
        val bold = Paint(text).apply { typeface = Typeface.DEFAULT_BOLD }
        val head = Paint(bold).apply { color = Color.WHITE }
        val titleP = Paint(bold).apply { textSize = 16f; color = Color.rgb(11, 37, 69) }
        val sub = Paint(text).apply { textSize = 10f; color = Color.rgb(90, 101, 115) }
        val fillHead = Paint().apply { color = Color.rgb(11, 37, 69) }
        val fillAlt = Paint().apply { color = Color.rgb(243, 246, 250) }
        val line = Paint().apply { color = Color.rgb(210, 216, 224); strokeWidth = 0.6f }

        val usable = W - 2 * M
        val sumW = columns.sumOf { it.weight.toDouble() }.toFloat()
        val widths = columns.map { usable * it.weight / sumW }
        val xs = widths.runningFold(M) { acc, w -> acc + w }

        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun fit(s: String, p: Paint, w: Float): String {
            if (p.measureText(s) <= w - 6) return s
            var t = s
            while (t.isNotEmpty() && p.measureText("$t…") > w - 6) t = t.dropLast(1)
            return "$t…"
        }
        fun drawRow(cells: List<String>, p: Paint, fill: Paint?) {
            val c = page!!.canvas
            if (fill != null) c.drawRect(M, y - ROW + 5, W - M, y + 5, fill)
            cells.forEachIndexed { i, v ->
                val col = columns[i]
                val s = fit(v, p, widths[i])
                if (col.right) c.drawText(s, xs[i] + widths[i] - 3, y, Paint(p).apply { textAlign = Paint.Align.RIGHT })
                else c.drawText(s, xs[i] + 3, y, p)
            }
            c.drawLine(M, y + 5, W - M, y + 5, line)
            y += ROW
        }
        fun finish() {
            page?.let { pg ->
                pg.canvas.drawText(uz.qarzdaftar.pro.design.tr("$pageNo-sahifa · Qarz Daftar Pro · ${Dates.formatDayTime(Dates.now())}"), M, H - 18f, sub)
                doc.finishPage(pg)
            }
        }
        fun newPage() {
            finish()
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M + 10
            if (pageNo == 1) {
                page!!.canvas.drawText(title, M, y, titleP); y += 18
                subtitle.split("\n").forEach { page!!.canvas.drawText(it, M, y, sub); y += 14 }
                y += 8
            }
            y += ROW - 4
            drawRow(columns.map { it.title }, head, fillHead)
        }

        newPage()
        rows.forEachIndexed { i, r ->
            if (y > H - M - 40) newPage()
            drawRow(r, text, if (i % 2 == 1) fillAlt else null)
        }
        if (totals != null) {
            if (y > H - M - 40) newPage()
            drawRow(totals, bold, Paint().apply { color = Color.rgb(214, 227, 247) })
        }
        if (footerNote != null || signatures) {
            if (y > H - M - 120) newPage()
            y += 16
            footerNote?.split("\n")?.forEach { page!!.canvas.drawText(it, M, y, text); y += 13 }
            if (signatures) {
                y += 30
                val c = page!!.canvas
                c.drawLine(M, y, M + 200, y, line); c.drawLine(W - M - 200, y, W - M, y, line)
                y += 12
                c.drawText(uz.qarzdaftar.pro.design.tr("Sotuvchi (imzo)"), M, y, sub); c.drawText(uz.qarzdaftar.pro.design.tr("Mijoz (imzo)"), W - M - 200, y, sub)
            }
        }
        finish()
        file.parentFile?.mkdirs()
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
    }
}
