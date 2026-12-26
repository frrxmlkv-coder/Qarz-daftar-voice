package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.XCell
import uz.qarzdaftar.pro.data.SaleSummary
import uz.qarzdaftar.pro.database.CashEntryEntity
import uz.qarzdaftar.pro.database.DebtEntity
import uz.qarzdaftar.pro.database.DebtPaymentEntity
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.database.ReturnEntity
import uz.qarzdaftar.pro.database.SaleEntity
import uz.qarzdaftar.pro.database.SaleItemEntity
import uz.qarzdaftar.pro.domain.BusinessReports
import uz.qarzdaftar.pro.domain.Integrity
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.RefundMode

/** Biznes hisobotlari va ma'lumot tekshiruvlari (sof mantiq). */
class BusinessReportsTest {
    private val today = Dates.today()
    private val now = Dates.now()

    // Chek 1: 2 kola × 10 000 + 1 non × 4 000 = 24 000, chegirma 4 000 → 20 000 naqd; tannarx 2×7 000 + 3 000 = 17 000
    private val s1 = SaleEntity(id = 1, receiptNo = 1, subtotal = 24_000, discount = 4_000, total = 20_000, paidCash = 20_000,
        costTotal = 17_000, requestId = "a", createdAt = now)
    private val i1 = SaleItemEntity(id = 1, saleId = 1, productId = 10, name = "Kola", qtyMilli = 2_000, price = 10_000, costPrice = 7_000,
        lineTotal = 20_000, returnedMilli = 1_000)
    private val i2 = SaleItemEntity(id = 2, saleId = 1, productId = 11, name = "Non", qtyMilli = 1_000, price = 4_000, costPrice = 3_000, lineTotal = 4_000)
    // 1 kola qaytarildi: 10 000 − chegirma ulushi (10 000×4 000/24 000 = 1 666) = 8 334
    private val r1 = ReturnEntity(id = 1, saleId = 1, saleItemId = 1, productId = 10, qtyMilli = 1_000, amount = 8_334, costAmount = 7_000,
        refundMode = RefundMode.CASH, requestId = "r", createdAt = now)
    private val sum1 = SaleSummary(s1, null, listOf(i1, i2), listOf(r1))

    @Test fun salesReportTotals() {
        val r = BusinessReports.sales(listOf(sum1), today.minusDays(6), today, "Do'kon")
        val totals = r.totals!!
        assertEquals(XCell.Num(11_666), totals[2]) // sof savdo
        assertEquals(XCell.Num(20_000), totals[3]) // naqd
        assertEquals(XCell.Num(11_666 - 10_000), totals[6]) // foyda: 11 666 − (17 000 − 7 000)
    }

    @Test fun productRankingSubtractsReturnsAndDiscount() {
        val lines = BusinessReports.productLines(listOf(sum1), today, today)
        val kola = lines.first { it.name == "Kola" }
        assertEquals(1_000L, kola.qtyMilli)
        assertEquals(8_334L, kola.revenue)
        assertEquals(7_000L, kola.cost)
        val non = lines.first { it.name == "Non" }
        assertEquals(3_333L, non.revenue) // 4 000 − 667
        assertTrue(lines.first().revenue >= lines.last().revenue)
    }

    @Test fun periodFilterExcludesOldSales() {
        val old = sum1.copy(sale = s1.copy(createdAt = Dates.startOfDay(today.minusDays(40))))
        assertEquals(0, BusinessReports.sales(listOf(old), today.minusDays(29), today, "").rows.size)
    }

    @Test fun stockReportValues() {
        val ps = listOf(
            ProductEntity(id = 1, name = "Kola", costPrice = 7_000, salePrice = 10_000, stockMilli = 5_000),
            ProductEntity(id = 2, name = "Non", costPrice = 3_000, salePrice = 4_000, stockMilli = 0),
            ProductEntity(id = 3, name = "Eski", costPrice = 1, salePrice = 1, stockMilli = 9_000, archived = true),
        )
        val r = BusinessReports.stock(ps, "")
        assertEquals(2, r.rows.size)
        assertEquals(XCell.Num(35_000), r.totals!![4])
        assertEquals(XCell.Num(50_000), r.totals!![5])
        assertEquals(XCell.Text("Tugagan"), r.rows.first { (it[1] as XCell.Text).v == "Non" }[6])
    }

    @Test fun cashReportSkipsCancelled() {
        val e = listOf(
            CashEntryEntity(id = 1, account = CashAccount.CASH, direction = CashDirection.IN, category = CashCategory.SALE, amount = 20_000, refType = "sale", requestId = "1", date = now),
            CashEntryEntity(id = 2, account = CashAccount.CASH, direction = CashDirection.OUT, category = CashCategory.RENT, amount = 5_000, refType = "manual", requestId = "2", date = now),
            CashEntryEntity(id = 3, account = CashAccount.CASH, direction = CashDirection.OUT, category = CashCategory.RENT, amount = 9_999, refType = "manual", requestId = "3", date = now, cancelled = true),
        )
        val r = BusinessReports.cash(e, today, today, "")
        assertEquals(2, r.rows.size)
        assertEquals(XCell.Num(20_000), r.totals!![3])
        assertEquals(XCell.Num(5_000), r.totals!![4])
    }

    @Test fun integrityFindsBrokenSale() {
        assertTrue(Integrity.saleTotals(listOf(s1), listOf(i1, i2)).ok)
        val broken = s1.copy(paidCash = 19_000)
        assertEquals(1, Integrity.saleTotals(listOf(broken), listOf(i1, i2)).problems.size)
        val noLines = Integrity.saleTotals(listOf(s1), emptyList())
        assertTrue(noLines.problems.single().contains("qatorlar yo'q"))
    }

    @Test fun integrityStockAndDebts() {
        val p = ProductEntity(id = 1, name = "Kola", stockMilli = 5_000)
        assertTrue(Integrity.stock(listOf(p), mapOf(1L to 5_000L)).ok)
        assertTrue(!Integrity.stock(listOf(p), mapOf(1L to 4_000L)).ok)

        val credit = s1.copy(paidCash = 0, debtAmount = 20_000, customerId = 7, debtId = 3)
        val d = DebtEntity(id = 3, customerId = 7, direction = DebtDirection.GIVEN, principal = 20_000, date = now, requestId = "d")
        assertTrue(Integrity.saleDebts(listOf(credit), listOf(d)).ok)
        assertTrue(!Integrity.saleDebts(listOf(credit.copy(debtId = null)), listOf(d)).ok)
        assertTrue(!Integrity.saleDebts(listOf(credit), listOf(d.copy(principal = 15_000))).ok)

        val pays = listOf(DebtPaymentEntity(debtId = 3, amount = 25_000, date = now, requestId = "p"))
        assertTrue(!Integrity.overpaid(listOf(d), pays).ok)
        assertTrue(Integrity.overpaid(listOf(d), pays.map { it.copy(reversed = true) }).ok)
    }

    @Test fun integritySaleCash() {
        val e = CashEntryEntity(account = CashAccount.CASH, direction = CashDirection.IN, category = CashCategory.SALE, amount = 20_000,
            refType = "sale", refId = 1, requestId = "c", date = now)
        assertTrue(Integrity.saleCash(listOf(s1), listOf(e)).ok)
        assertTrue(!Integrity.saleCash(listOf(s1), listOf(e.copy(amount = 1))).ok)
        assertEquals("Kassasiz eski savdo xato emas", 0, Integrity.saleCash(listOf(s1), emptyList()).checked)
    }
}
