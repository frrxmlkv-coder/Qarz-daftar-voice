package uz.qarzdaftar.pro.domain

import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.database.CashEntryEntity
import uz.qarzdaftar.pro.database.DebtEntity
import uz.qarzdaftar.pro.database.DebtPaymentEntity
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.database.SaleEntity
import uz.qarzdaftar.pro.database.SaleItemEntity
import uz.qarzdaftar.pro.domain.model.CashAccount

/** Bitta tekshiruv natijasi. [problems] bo'sh – hammasi joyida. */
data class CheckResult(val title: String, val checked: Int, val problems: List<String>) {
    val ok get() = problems.isEmpty()
}

/**
 * Ma'lumotlar yaxlitligini tekshirish: hisob-kitoblar bir-biriga mos kelishi kerak.
 * Hech narsani o'zgartirmaydi – faqat topadi va ko'rsatadi.
 */
object Integrity {
    private const val MAX = 20

    /** Ombordagi qoldiq kirim-chiqim harakatlari yig'indisiga teng bo'lishi kerak. */
    fun stock(products: List<ProductEntity>, movementSums: Map<Long, Long>): CheckResult {
        val bad = products.filter { (movementSums[it.id] ?: 0L) != it.stockMilli }.map { p ->
            "${p.name}: qoldiq ${SaleMath.formatQty(p.stockMilli, p.unit)}, harakatlar bo'yicha ${SaleMath.formatQty(movementSums[p.id] ?: 0L, p.unit)}"
        }
        return CheckResult("Ombor qoldig'i va harakatlar", products.size, bad.take(MAX))
    }

    /** Chek ichidagi hisob: qatorlar yig'indisi, chegirma, to'lovlar. */
    fun saleTotals(sales: List<SaleEntity>, items: List<SaleItemEntity>): CheckResult {
        val byId = items.groupBy { it.saleId }
        val bad = sales.mapNotNull { s ->
            val lines = byId[s.id].orEmpty()
            when {
                lines.isEmpty() -> "Chek №${s.receiptNo}: qatorlar yo'q"
                lines.any { it.lineTotal != SaleMath.lineTotal(it.price, it.qtyMilli) } -> "Chek №${s.receiptNo}: qator summasi narx × miqdorga teng emas"
                lines.sumOf { it.lineTotal } != s.subtotal -> "Chek №${s.receiptNo}: qatorlar yig'indisi ${Money.format(lines.sumOf { it.lineTotal })}, chekda ${Money.format(s.subtotal)}"
                s.subtotal - s.discount != s.total -> "Chek №${s.receiptNo}: jami chegirmaga mos emas"
                s.paidCash + s.paidCard + s.debtAmount != s.total -> "Chek №${s.receiptNo}: to'lovlar jami summaga teng emas"
                lines.any { it.returnedMilli > it.qtyMilli || it.returnedMilli < 0 } -> "Chek №${s.receiptNo}: sotilgandan ko'p qaytarilgan"
                else -> null
            }
        }
        return CheckResult("Cheklar hisob-kitobi", sales.size, bad.take(MAX))
    }

    /** Nasiya savdo – mijoz qarziga yozilgan bo'lishi kerak (summasi bilan). */
    fun saleDebts(sales: List<SaleEntity>, debts: List<DebtEntity>): CheckResult {
        val byId = debts.associateBy { it.id }
        val credit = sales.filter { it.debtAmount > 0 }
        val bad = credit.mapNotNull { s ->
            val d = s.debtId?.let(byId::get)
            when {
                d == null -> "Chek №${s.receiptNo}: nasiya ${Money.format(s.debtAmount)} qarzga yozilmagan"
                d.principal != s.debtAmount -> "Chek №${s.receiptNo}: nasiya ${Money.format(s.debtAmount)}, qarzda ${Money.format(d.principal)}"
                d.customerId != s.customerId -> "Chek №${s.receiptNo}: qarz boshqa mijozga yozilgan"
                else -> null
            }
        }
        return CheckResult("Nasiya savdolar va qarzlar", credit.size, bad.take(MAX))
    }

    /** To'lovlar qarzdan oshib ketmagan bo'lishi kerak (foizsiz qarzlar uchun). */
    fun overpaid(debts: List<DebtEntity>, payments: List<DebtPaymentEntity>): CheckResult {
        val byDebt = payments.filter { !it.reversed }.groupBy { it.debtId }
        val plain = debts.filter { !it.cancelled && it.interestType == uz.qarzdaftar.pro.domain.model.InterestType.NONE }
        val bad = plain.mapNotNull { d ->
            val paid = byDebt[d.id].orEmpty().sumOf { it.amount }
            if (paid > d.principal) "Qarz #${d.id}: ${Money.format(d.principal)}, to'langan ${Money.format(paid)}" else null
        }
        return CheckResult("Qarz to'lovlari", plain.size, bad.take(MAX))
    }

    /**
     * Kassa yozuvi bor savdolarda – summasi chekdagi naqd/karta qismiga teng bo'lishi kerak.
     * Kassa yuritilishidan oldingi savdolar (yozuvi yo'q) xato hisoblanmaydi.
     */
    fun saleCash(sales: List<SaleEntity>, cash: List<CashEntryEntity>): CheckResult {
        val bySale = cash.filter { it.refType == "sale" && !it.cancelled && it.refId != null }.groupBy { it.refId!! }
        val withCash = sales.filter { it.id in bySale }
        val bad = withCash.mapNotNull { s ->
            val e = bySale.getValue(s.id)
            val c = e.filter { it.account == CashAccount.CASH }.sumOf { it.amount }
            val k = e.filter { it.account == CashAccount.CARD }.sumOf { it.amount }
            if (c != s.paidCash || k != s.paidCard) "Chek №${s.receiptNo}: kassada naqd ${Money.format(c)}/karta ${Money.format(k)}, chekda ${Money.format(s.paidCash)}/${Money.format(s.paidCard)}" else null
        }
        return CheckResult("Savdo va kassa", withCash.size, bad.take(MAX))
    }
}
