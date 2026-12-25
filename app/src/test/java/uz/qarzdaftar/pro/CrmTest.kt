package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.qarzdaftar.pro.domain.Crm
import uz.qarzdaftar.pro.domain.SaleFact

class CrmTest {
    private val day = 86_400_000L
    private val now = 100 * day
    private val customers = listOf(Triple(1L, "Ali", 0L), Triple(2L, "Vali", 50_000L), Triple(3L, "Soli", 0L))
    private val sales = listOf(
        SaleFact(1, now - 1 * day, 30_000), SaleFact(1, now - 2 * day, 10_000), // Ali: 2 chek, 40 000
        SaleFact(2, now - 5 * day, 100_000),                                   // Vali: 1 chek
        SaleFact(3, now - 60 * day, 70_000),                                   // Soli: davrdan tashqarida
        SaleFact(null, now - 1 * day, 5_000),                                  // mijozsiz
    )

    @Test fun statsCountOnlyPeriodButKeepLastPurchase() {
        val st = Crm.stats(sales, customers, now - 30 * day).associateBy { it.customerId }
        assertEquals(40_000L, st.getValue(1).purchases)
        assertEquals(2, st.getValue(1).checks)
        assertEquals(20_000L, st.getValue(1).avgCheck)
        assertEquals(0, st.getValue(3).checks)
        assertEquals(now - 60 * day, st.getValue(3).lastPurchase)
        assertEquals(50_000L, st.getValue(2).receivable)
    }

    @Test fun topAndLapsed() {
        val st = Crm.stats(sales, customers, now - 30 * day)
        assertEquals(listOf(2L, 1L), Crm.top(st).map { it.customerId })
        assertEquals(listOf(3L), Crm.lapsed(st, now, 30).map { it.customerId })
    }
}
