package uz.qarzdaftar.pro.core

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import uz.qarzdaftar.pro.data.SaleSummary
import uz.qarzdaftar.pro.domain.SaleMath
import java.io.File

/** Savdo chekini PDF (80 mm lenta kengligida) qilib yaratadi va ulashish oynasini ochadi. */
object ReceiptPdf {
    private const val W = 226 // ~80 mm, nuqtalarda
    private const val M = 12f

    fun create(context: Context, s: SaleSummary, shopName: String): File {
        val lines = s.items.size * 2 + s.returns.size + 22
        val height = (lines * 14 + 80).coerceAtLeast(300)
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(W, height, 1).create())
        val c = page.canvas
        val normal = Paint().apply { textSize = 9f; isAntiAlias = true }
        val bold = Paint(normal).apply { typeface = Typeface.DEFAULT_BOLD }
        val title = Paint(bold).apply { textSize = 12f; textAlign = Paint.Align.CENTER }
        val right = Paint(normal).apply { textAlign = Paint.Align.RIGHT }
        val rightBold = Paint(bold).apply { textAlign = Paint.Align.RIGHT }
        val center = Paint(normal).apply { textAlign = Paint.Align.CENTER }
        var y = 22f
        fun line(l: String, r: String = "", p: Paint = normal, rp: Paint = right) {
            c.drawText(l, M, y, p); if (r.isNotEmpty()) c.drawText(r, W - M, y, rp); y += 13f
        }
        fun sep() { c.drawLine(M, y - 6, W - M, y - 6, normal); y += 4f }

        c.drawText(shopName.ifBlank { "Qarz Daftar Pro" }, W / 2f, y, title); y += 16f
        c.drawText("Chek №${s.sale.receiptNo}", W / 2f, y, center); y += 12f
        c.drawText(Dates.formatDayTime(s.sale.createdAt), W / 2f, y, center); y += 14f
        sep()
        s.items.forEach { i ->
            line(i.name.take(34), p = bold)
            line("  ${SaleMath.formatQty(i.qtyMilli)} ${i.unit.label} × ${Money.format(i.price, false)}", Money.format(i.lineTotal, false))
        }
        sep()
        if (s.sale.discount > 0) {
            line("Jami", Money.format(s.sale.subtotal, false))
            line("Chegirma", "−" + Money.format(s.sale.discount, false))
        }
        line("TO'LOV", Money.format(s.sale.total), bold, rightBold)
        if (s.sale.paidCash > 0) line("Naqd", Money.format(s.sale.paidCash, false))
        if (s.sale.paidCard > 0) line("Karta", Money.format(s.sale.paidCard, false))
        if (s.sale.debtAmount > 0) line("Nasiya", Money.format(s.sale.debtAmount, false))
        s.customerName?.let { line("Mijoz: $it") }
        if (s.sale.staffName.isNotBlank()) line("Sotuvchi: ${s.sale.staffName}")
        if (s.returns.isNotEmpty()) {
            sep()
            s.returns.forEach { r -> line("Qaytarildi ${SaleMath.formatQty(r.qtyMilli)}", "−" + Money.format(r.amount, false)) }
            line("Sof summa", Money.format(s.netTotal), bold, rightBold)
        }
        y += 8f
        c.drawText("Xaridingiz uchun rahmat!", W / 2f, y, center)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "chek-${s.sale.receiptNo}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Chekni ulashish").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
