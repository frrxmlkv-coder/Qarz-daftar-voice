package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.qarzdaftar.pro.voice.VoiceIntent
import uz.qarzdaftar.pro.voice.VoiceParser
import java.time.LocalDate

class VoiceParserTest {
    private val today = LocalDate.of(2026, 12, 12)

    private fun p(text: String, known: List<String> = emptyList()) = VoiceParser.parse(text, known, today)

    private fun check(text: String, intent: VoiceIntent, name: String?, amount: Long?, known: List<String> = emptyList()) {
        val c = p(text, known)
        assertEquals("intent: $text", intent, c.intent)
        assertEquals("name: $text", name, c.name)
        assertEquals("amount: $text", amount, c.amount)
    }

    // ----- Texnik topshiriqdagi misollar -----
    @Test fun spec1() = check("Aliyev Aliga 500 ming so'm qarz yoz.", VoiceIntent.DEBT_GIVEN, "Aliyev Ali", 500_000)
    @Test fun spec2() = check("Valiyevdan 200 ming so'm qarz oldim.", VoiceIntent.DEBT_TAKEN, "Valiyev", 200_000)
    @Test fun spec3() = check("Akmal bugun 100 ming so'm to'ladi.", VoiceIntent.PAYMENT_RECEIVED, "Akmal", 100_000)
    @Test fun spec4() = assertEquals(VoiceIntent.EXPENSE, p("Bugungi xarajatga 50 ming so'm yoz.").intent)
    @Test fun spec5() = assertEquals(VoiceIntent.SALE, p("Bugun 2 million so'mlik savdo qildim.").intent)
    @Test fun spec6() = assertEquals(VoiceIntent.SALE, p("10 dona non sotildi, bittasi 5 ming so'm.").intent)
    @Test fun spec7() = check("Aliyevning qancha qarzi qoldi?", VoiceIntent.QUERY_BALANCE, "Aliyev", null)
    @Test fun spec8() {
        val c = p("Eng ko'p qarzdor beshta mijozni ko'rsat.")
        assertEquals(VoiceIntent.TOP_DEBTORS, c.intent)
        assertEquals(5, c.count)
    }
    @Test fun spec9() {
        val c = p("Ertaga to'lashi kerak bo'lganlarni ko'rsat.")
        assertEquals(VoiceIntent.DUE_LIST, c.intent)
        assertEquals(1, c.dayOffset)
    }
    @Test fun spec10() = assertEquals(VoiceIntent.PROFIT, p("Bugungi foydamni hisobla.").intent)

    @Test fun saleItemsWithUnitPrice() {
        val c = p("10 dona non sotildi, bittasi 5 ming so'm.")
        assertEquals(VoiceIntent.SALE, c.intent)
        assertEquals(10_000L, c.qtyMilli)
        assertEquals("Non", c.productName)
        assertEquals(5_000L, c.unitPrice)
        assertEquals(50_000L, c.amount)
    }
    @Test fun saleTotalOnly() {
        val c = p("Bugun 2 million so'mlik savdo qildim")
        assertEquals(VoiceIntent.SALE, c.intent)
        assertEquals(2_000_000L, c.amount)
        assertNull(c.qtyMilli)
    }
    @Test fun saleKgWithTotal() {
        val c = p("2 kg go'sht 100 mingga sotdim")
        assertEquals(VoiceIntent.SALE, c.intent)
        assertEquals(2_000L, c.qtyMilli)
        assertEquals("Go'sht", c.productName)
        assertEquals(50_000L, c.unitPrice)
        assertEquals(100_000L, c.amount)
    }

    // ----- Qo'shimcha -----
    @Test fun words() = check("Dilnoza opa bir yarim million oldi", VoiceIntent.DEBT_GIVEN, "Dilnoza Opa", 1_500_000)
    @Test fun compound() = check("Botir ikki yuz ellik ming nasiyaga oldi", VoiceIntent.DEBT_GIVEN, "Botir", 250_000)
    @Test fun millionThousands() = check("Jasur 1 million 200 ming qarz", VoiceIntent.DEBT_GIVEN, "Jasur", 1_200_000)
    @Test fun gaveDebt() = check("Kamolaga 30 ming berdim", VoiceIntent.DEBT_GIVEN, "Kamola", 30_000)
    @Test fun paidBackByMe() = check("Valiyevga 100 ming qarzimni qaytardim", VoiceIntent.PAYMENT_MADE, "Valiyev", 100_000)
    @Test fun receivedFrom() = check("Sardordan yuz ming oldim", VoiceIntent.PAYMENT_RECEIVED, "Sardor", 100_000)
    @Test fun receivedHisDebt() = check("Sardordan qarzini 50 ming oldim", VoiceIntent.PAYMENT_RECEIVED, "Sardor", 50_000)
    @Test fun gaveBack() = check("Botir aka 100 ming berdi", VoiceIntent.PAYMENT_RECEIVED, "Botir Aka", 100_000)
    @Test fun cyrillicUz() = check("Алишерга 50 минг қарз ёз", VoiceIntent.DEBT_GIVEN, "Alisher", 50_000)
    @Test fun russianDebt() = check("Алиеву 300 тысяч в долг", VoiceIntent.DEBT_GIVEN, "Aliev", 300_000)
    @Test fun russianPaid() = check("Иван заплатил двести пятьдесят тысяч", VoiceIntent.PAYMENT_RECEIVED, "Ivan", 250_000)
    @Test fun groupedDigits() = check("Alisherga 1 250 000 so'm qarz", VoiceIntent.DEBT_GIVEN, "Alisher", 1_250_000)
    @Test fun tens() = check("Sardorga o'n besh ming qarz", VoiceIntent.DEBT_GIVEN, "Sardor", 15_000)

    @Test fun dueInDays() {
        val c = p("Sardorga 1 million qarz, 10 kunga")
        assertEquals(1_000_000L, c.amount)
        assertEquals(today.plusDays(10), c.dueDate)
    }
    @Test fun dueDateMonthName() {
        val c = p("Alisherga 200 ming qarz 25 dekabrgacha")
        assertEquals(200_000L, c.amount)
        assertEquals(LocalDate.of(2026, 12, 25), c.dueDate)
    }
    @Test fun dueBeforeAmount() {
        val c = p("Alisherga 2 haftaga 300 ming qarz")
        assertEquals(300_000L, c.amount)
        assertEquals(today.plusWeeks(2), c.dueDate)
    }
    @Test fun yesterday() = assertEquals(today.minusDays(1), p("Kecha Akmal 50 ming to'ladi").date)
    @Test fun overdueList() = assertEquals(VoiceIntent.OVERDUE_LIST, p("Muddati o'tgan qarzlarni ko'rsat").intent)

    @Test fun knownCustomerSuffix() =
        check("Abdullayev Akmalga 70 ming qarz", VoiceIntent.DEBT_GIVEN, "Abdullayev Akmal", 70_000, listOf("Ali", "Abdullayev Akmal"))

    @Test fun knownCustomerLooseSpelling() =
        check("Алиеву 100 тысяч в долг", VoiceIntent.DEBT_GIVEN, "Aliyev", 100_000, listOf("Aliyev"))

    @Test fun sameNameCandidates() {
        data class C(val name: String)
        val list = listOf(C("Akmal Karimov"), C("Akmal Toshev"), C("Botir"))
        val m = VoiceParser.matchCustomers("Akmal", list) { it.name }
        assertEquals(2, m.size)
        assertEquals(1, VoiceParser.matchCustomers("Akmal Karimov", list) { it.name }.size)
    }

    @Test fun unknown() {
        val c = p("salom qalaysan")
        assertEquals(VoiceIntent.UNKNOWN, c.intent)
        assertNull(c.amount)
    }

    @Test fun parseBestPrefersComplete() {
        val c = VoiceParser.parseBest(listOf("Alisher qarz", "Alisher 50 ming qarz"), today = today)!!
        assertEquals(50_000L, c.amount)
        assertTrue(c.isMoneyOperation)
    }
}
