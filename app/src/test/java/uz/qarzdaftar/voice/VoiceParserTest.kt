package uz.qarzdaftar.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.qarzdaftar.voice.voice.VoiceIntent
import uz.qarzdaftar.voice.voice.VoiceParser

class VoiceParserTest {

    private fun check(text: String, intent: VoiceIntent, name: String?, amount: Long?, known: List<String> = emptyList()) {
        val c = VoiceParser.parse(text, known)
        assertEquals("intent: $text", intent, c.intent)
        assertEquals("name: $text", name, c.name)
        assertEquals("amount: $text", amount, c.amount)
    }

    @Test fun debtSimple() = check("Alisherga 50 ming so'm qarz yoz", VoiceIntent.DEBT, "Alisher", 50_000)
    @Test fun debtDigitsGrouped() = check("Alisherga 50 000 so'm qarz", VoiceIntent.DEBT, "Alisher", 50_000)
    @Test fun debtWords() = check("Dilnoza opa bir yarim million oldi", VoiceIntent.DEBT, "Dilnoza Opa", 1_500_000)
    @Test fun debtCompound() = check("Botir ikki yuz ellik ming nasiyaga oldi", VoiceIntent.DEBT, "Botir", 250_000)
    @Test fun debtMillionAndThousands() = check("Jasur 1 million 200 ming qarz", VoiceIntent.DEBT, "Jasur", 1_200_000)
    @Test fun debtGave() = check("Kamolaga 30 ming berdim", VoiceIntent.DEBT, "Kamola", 30_000)
    @Test fun debtTens() = check("Sardorga o'n besh ming qarz", VoiceIntent.DEBT, "Sardor", 15_000)
    @Test fun paymentPaid() = check("Alisher 20 ming to'ladi", VoiceIntent.PAYMENT, "Alisher", 20_000)
    @Test fun paymentReceived() = check("Sardordan yuz ming oldim", VoiceIntent.PAYMENT, "Sardor", 100_000)
    @Test fun paymentReturned() = check("Alisher qarzidan 40 ming qaytardi", VoiceIntent.PAYMENT, "Alisher", 40_000)
    @Test fun paymentGaveBack() = check("Botir aka 100 ming berdi", VoiceIntent.PAYMENT, "Botir Aka", 100_000)
    @Test fun query() = check("Alisherning qarzi qancha", VoiceIntent.QUERY, "Alisher", null)
    @Test fun cyrillic() = check("Алишерга 50 минг қарз ёз", VoiceIntent.DEBT, "Alisher", 50_000)
    @Test fun apostropheVariants() = check("Alisher 20 ming toʻladi", VoiceIntent.PAYMENT, "Alisher", 20_000)

    @Test fun knownCustomerWithSuffix() =
        check("Abdullayev Akmalga 70 ming qarz", VoiceIntent.DEBT, "Abdullayev Akmal", 70_000, listOf("Ali", "Abdullayev Akmal"))

    @Test fun knownCustomerMatched() {
        val c = VoiceParser.parse("Alisherdan 10 ming oldim", listOf("Alisher", "Botir"))
        assertEquals("Alisher", c.name)
        assertTrue(c.matchedExisting)
    }

    @Test fun parseBestPrefersComplete() {
        val c = VoiceParser.parseBest(listOf("Alisher qarz", "Alisher 50 ming qarz"))!!
        assertEquals(50_000L, c.amount)
    }
}
