package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.qarzdaftar.pro.domain.SaleMath
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.usecase.CartLine

class SaleMathTest {
    @Test fun specExample() {
        // Non, 10 dona × 5 000 = 50 000; to'lov 20 000, nasiya 30 000
        val line = CartLine(1, "Non", ProductUnit.DONA, 10_000, 5_000, 3_000)
        assertEquals(50_000L, line.total)
        assertEquals(30_000L, line.total - 20_000)
    }

    @Test fun fractionalQty() {
        assertEquals(1_500L, SaleMath.parseQty("1,5", ProductUnit.KG))
        assertNull(SaleMath.parseQty("1,5", ProductUnit.DONA))
        assertEquals(36_000L, SaleMath.lineTotal(24_000, 1_500)) // 1,5 kg × 24 000
        assertEquals("1,5", SaleMath.formatQty(1_500))
        assertEquals("2", SaleMath.formatQty(2_000))
    }

    @Test fun discountShareAndRefund() {
        // 100 000 lik savdo, 10 000 chegirma; qator 60 000 → ulush 6 000
        assertEquals(6_000L, SaleMath.discountShare(60_000, 100_000, 10_000))
        // 3 donadan 1 tasi qaytarildi: (60 000 − 6 000) / 3 = 18 000
        assertEquals(18_000L, SaleMath.refundAmount(60_000, 3_000, 1_000, 100_000, 10_000))
        assertEquals(20_000L, SaleMath.refundAmount(60_000, 3_000, 1_000, 60_000, 0))
    }

    @Test fun rounding() {
        assertEquals(3_330L, SaleMath.lineTotal(10_000, 333)) // 0,333 kg
        assertEquals(1L, SaleMath.lineTotal(3, 333)) // 0,999 → 1 (yarimdan yuqoriga)
        assertEquals(0L, SaleMath.discountShare(1_000, 0, 500))
    }
}
