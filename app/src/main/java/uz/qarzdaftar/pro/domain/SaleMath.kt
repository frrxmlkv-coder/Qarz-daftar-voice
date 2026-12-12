package uz.qarzdaftar.pro.domain

import uz.qarzdaftar.pro.domain.model.ProductUnit
import java.math.BigDecimal
import java.math.RoundingMode

/** Savdo hisob-kitobi (sof funksiyalar, test qilinadi). Miqdor – milli birlikda (1 dona = 1000). */
object SaleMath {
    const val MILLI = 1000L

    /** narx × miqdor, so'mgacha yaxlitlab. */
    fun lineTotal(price: Long, qtyMilli: Long): Long =
        BigDecimal(price).multiply(BigDecimal(qtyMilli)).divide(BigDecimal(MILLI), 0, RoundingMode.HALF_UP).toLong()

    /** Chegirmaning shu qatorga to'g'ri keladigan ulushi. */
    fun discountShare(lineTotal: Long, subtotal: Long, discount: Long): Long =
        if (subtotal <= 0 || discount <= 0) 0
        else BigDecimal(discount).multiply(BigDecimal(lineTotal)).divide(BigDecimal(subtotal), 0, RoundingMode.HALF_UP).toLong()

    /** Qaytarilgan miqdor uchun mijozga qaytariladigan summa (chegirma hisobga olinadi). */
    fun refundAmount(lineTotal: Long, itemQtyMilli: Long, returnQtyMilli: Long, subtotal: Long, discount: Long): Long {
        if (itemQtyMilli <= 0) return 0
        val net = lineTotal - discountShare(lineTotal, subtotal, discount)
        return BigDecimal(net).multiply(BigDecimal(returnQtyMilli)).divide(BigDecimal(itemQtyMilli), 0, RoundingMode.HALF_UP).toLong()
    }

    /** Matndan miqdor: "1,5" -> 1500. Butun birlikda kasr bo'lsa null. */
    fun parseQty(text: String, unit: ProductUnit): Long? {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty()) return null
        val v = t.toBigDecimalOrNull() ?: return null
        if (v.signum() <= 0) return null
        val milli = v.multiply(BigDecimal(MILLI)).setScale(0, RoundingMode.HALF_UP).toLong()
        if (!unit.fractional && milli % MILLI != 0L) return null
        return milli
    }

    /** 1500 -> "1,5"; 2000 -> "2" */
    fun formatQty(milli: Long): String =
        BigDecimal(milli).divide(BigDecimal(MILLI)).stripTrailingZeros().toPlainString().replace('.', ',')

    fun formatQty(milli: Long, unit: ProductUnit): String = "${formatQty(milli)} ${unit.label}"
}
