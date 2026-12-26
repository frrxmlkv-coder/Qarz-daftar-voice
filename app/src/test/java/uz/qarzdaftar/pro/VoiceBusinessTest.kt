package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.voice.VoiceIntent
import uz.qarzdaftar.pro.voice.VoiceParser
import uz.qarzdaftar.pro.voice.VoicePay
import java.time.LocalDate

/** Savdo, ombor, hisobot va xarajat bo'yicha ovozli buyruqlar. */
class VoiceBusinessTest {
    private val today = LocalDate.of(2026, 12, 26)
    private val known = listOf("Alisher", "Akmal Karimov", "Dilnoza")
    private fun p(text: String) = VoiceParser.parse(text, known, today)

    @Test fun simpleSale() {
        val c = p("2 ta kola sotildi")
        assertEquals(VoiceIntent.SALE, c.intent)
        assertEquals(2_000L, c.qtyMilli)
        assertEquals("Kola", c.productName)
        assertNull(c.payMode)
    }

    @Test fun saleOnCreditToKnownCustomer() {
        val c = p("Alisherga nasiyaga 3 ta non sotdim")
        assertEquals(VoiceIntent.SALE, c.intent)
        assertEquals(VoicePay.DEBT, c.payMode)
        assertEquals("Alisher", c.name)
        assertEquals("Non", c.productName)
        assertEquals(3_000L, c.qtyMilli)
    }

    @Test fun saleByCardWithPrice() {
        val c = p("1 kilo shakar kartaga sotildi 14 ming")
        assertEquals(VoiceIntent.SALE, c.intent)
        assertEquals(VoicePay.CARD, c.payMode)
        assertEquals("Shakar", c.productName)
        assertEquals(14_000L, c.amount)
    }

    @Test fun lumpSaleStillWorks() {
        val c = p("Bugun 2 million so'mlik savdo qildim")
        assertEquals(VoiceIntent.SALE, c.intent)
        assertEquals(2_000_000L, c.amount)
    }

    @Test fun stockQuery() {
        val c = p("Kola qancha qoldi?")
        assertEquals(VoiceIntent.STOCK_QUERY, c.intent)
        assertEquals("Kola", c.productName)
        assertEquals("Shakar", p("omborda shakar necha kilo bor").productName)
        assertEquals(VoiceIntent.STOCK_QUERY, p("сколько осталось колы").intent)
    }

    @Test fun debtQuestionsAreNotStock() {
        assertEquals(VoiceIntent.QUERY_BALANCE, p("Aliyevning qancha qarzi qoldi?").intent)
        assertEquals(VoiceIntent.QUERY_BALANCE, p("Alisherning qarzi qancha").intent)
    }

    @Test fun lowStock() {
        assertEquals(VoiceIntent.LOW_STOCK, p("Qaysi tovarlar kam qoldi").intent)
        assertEquals(VoiceIntent.LOW_STOCK, p("nimalar tugadi").intent)
    }

    @Test fun reports() {
        val s = p("Bugungi savdo qancha?")
        assertEquals(VoiceIntent.SALES_REPORT, s.intent)
        assertEquals(1, s.periodDays)
        assertEquals(7, p("Shu haftalik savdoni ko'rsat").periodDays)
        val y = p("Kechagi savdo qancha bo'ldi")
        assertEquals(VoiceIntent.SALES_REPORT, y.intent)
        assertEquals(today.minusDays(1), y.date)
        assertEquals(VoiceIntent.PROFIT, p("Bugungi foydamni hisobla").intent)
        assertEquals(30, p("bu oydagi foyda qancha").periodDays)
        assertEquals(VoiceIntent.PROFIT, p("xarajatlar qancha").intent)
    }

    @Test fun expenses() {
        val r = p("Ijara uchun 2 million xarajat yoz")
        assertEquals(VoiceIntent.EXPENSE, r.intent)
        assertEquals(2_000_000L, r.amount)
        assertEquals(CashCategory.RENT, r.expenseCategory)
        assertEquals(CashCategory.SALARY, p("Maosh 500 ming xarajat").expenseCategory)
        assertEquals(CashCategory.UTILITIES, p("svet uchun 120 ming xarajat").expenseCategory)
        assertEquals(CashCategory.TRANSPORT, p("benzinga 80 ming xarajat").expenseCategory)
        assertEquals(CashCategory.OTHER_EXPENSE, p("Bugungi xarajatga 50 ming so'm yoz").expenseCategory)
    }

    @Test fun debtCommandsUnchanged() {
        assertEquals(VoiceIntent.DEBT_GIVEN, p("Alisherga 50 ming qarz yoz").intent)
        assertEquals(VoiceIntent.PAYMENT_RECEIVED, p("Akmal 100 ming to'ladi").intent)
        assertEquals(VoiceIntent.DEBT_GIVEN, p("Botir ikki yuz ellik ming nasiyaga oldi").intent)
    }

    @Test fun productMatchingTolerantToMishearing() {
        data class P(val name: String)
        val items = listOf(P("Coca-Cola 1.5L"), P("Non"), P("Shakar oq"), P("Pepsi"))
        assertEquals(listOf("Coca-Cola 1.5L"), VoiceParser.matchCustomers("Kola", items) { it.name }.map { it.name })
        assertEquals(listOf("Shakar oq"), VoiceParser.matchCustomers("Shakar", items) { it.name }.map { it.name })
        assertEquals(listOf("Non"), VoiceParser.matchCustomers("Non", items) { it.name }.map { it.name })
    }

    @Test fun severalProductsInOneCommand() {
        val c = p("2 ta kola va 3 ta non sotildi")
        assertEquals(VoiceIntent.SALE, c.intent)
        assertEquals(listOf("Kola" to 2_000L, "Non" to 3_000L), c.items.map { it.product to it.qtyMilli })
        val r = p("Alisherga nasiyaga 1 kilo shakar hamda 2 litr sut sotdim")
        assertEquals(VoicePay.DEBT, r.payMode)
        assertEquals("Alisher", r.name)
        assertEquals(listOf("Shakar", "Sut"), r.items.map { it.product })
        // Bitta tovar – items bo'sh, eski maydonlar ishlaydi
        assertEquals(emptyList<Any>(), p("2 ta kola sotildi").items)
    }

    @Test fun expenseWithoutTheWordExpense() {
        val c = p("Ijaraga 2 million to'ladim")
        assertEquals(VoiceIntent.EXPENSE, c.intent)
        assertEquals(CashCategory.RENT, c.expenseCategory)
        assertEquals(2_000_000L, c.amount)
        assertEquals(CashCategory.UTILITIES, p("svet uchun 120 ming berdim").expenseCategory)
        assertEquals(VoiceIntent.EXPENSE, p("benzinga 80 ming").intent)
        // Qarz so'zi bo'lsa – qarz
        assertEquals(VoiceIntent.DEBT_GIVEN, p("Alisherga ijara uchun 500 ming qarz berdim").intent)
        // Odamga pul berish – qarz, xarajat emas
        assertEquals(VoiceIntent.DEBT_GIVEN, p("Kamolaga 30 ming berdim").intent)
    }
}
