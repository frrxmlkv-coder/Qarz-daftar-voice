package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.qarzdaftar.pro.voice.VoiceIntent
import uz.qarzdaftar.pro.voice.VoiceParser
import java.time.LocalDate

/** Google uz-UZ nutq tanish xizmati amalda qaytaradigan matn variantlari. */
class AsrRobustnessTest {
    private val today = LocalDate.of(2026, 12, 12)
    private val known = listOf("Alisher Karimov", "Dilnoza", "Sardor", "Akmal Toshev", "Shahnoza")

    private fun check(text: String, intent: VoiceIntent, amount: Long?, name: String? = null, k: List<String> = known) {
        val c = VoiceParser.parse(text, k, today)
        assertEquals("intent: $text", intent, c.intent)
        assertEquals("amount: $text", amount, c.amount)
        if (name != null) {
            val m = VoiceParser.matchCustomers(c.name ?: "", k) { it }
            assertEquals("name: $text -> ${c.name}", name, m.firstOrNull())
        }
    }

    @Test fun splitSuffix() = check("Alisher ga 50 ming so'm qarz yoz", VoiceIntent.DEBT_GIVEN, 50_000, "Alisher Karimov")
    @Test fun dottedThousands() = check("Sardorga 150.000 so'm qarz", VoiceIntent.DEBT_GIVEN, 150_000, "Sardor")
    @Test fun joinedHundreds() = check("Sardorga beshyuz ming qarz yoz", VoiceIntent.DEBT_GIVEN, 500_000, "Sardor")
    @Test fun joinedHundreds2() = check("Dilnozaga ikkiyuz ellik ming qarz", VoiceIntent.DEBT_GIVEN, 250_000, "Dilnoza")
    @Test fun digitHundredWord() = check("Sardorga 5 yuz ming qarz", VoiceIntent.DEBT_GIVEN, 500_000, "Sardor")
    @Test fun millionColloquial() = check("Sardorga bir million besh yuz qarz yoz", VoiceIntent.DEBT_GIVEN, 1_500_000, "Sardor")
    @Test fun millionColloquialDigits() = check("Sardorga 2 million 300 qarz", VoiceIntent.DEBT_GIVEN, 2_300_000, "Sardor")
    @Test fun halfMillion() = check("Sardorga yarim million qarz", VoiceIntent.DEBT_GIVEN, 500_000, "Sardor")
    @Test fun karzWithK() = check("Sardorga 50 ming karz yoz", VoiceIntent.DEBT_GIVEN, 50_000, "Sardor")
    @Test fun tulahdiNoApostrophe() = check("Sardor 50 ming toladi", VoiceIntent.PAYMENT_RECEIVED, 50_000, "Sardor")
    @Test fun tuladi() = check("Sardor 50 ming tuladi", VoiceIntent.PAYMENT_RECEIVED, 50_000, "Sardor")
    @Test fun misheardName1() = check("Shaxnozaga 40 ming qarz", VoiceIntent.DEBT_GIVEN, 40_000, "Shahnoza")
    @Test fun misheardName2() = check("Dilnazaga 40 ming qarz", VoiceIntent.DEBT_GIVEN, 40_000, "Dilnoza")
    @Test fun misheardName3() = check("Sardorgа 40 ming qarz", VoiceIntent.DEBT_GIVEN, 40_000, "Sardor")
    @Test fun russianAsrForUz() = check("Сардорга 50 минг карз", VoiceIntent.DEBT_GIVEN, 50_000, "Sardor")
    @Test fun capitalSom() = check("SARDORGA 50 MING SO'M QARZ", VoiceIntent.DEBT_GIVEN, 50_000, "Sardor")
    @Test fun somAfterNumberGlued() = check("Sardorga 50000so'm qarz", VoiceIntent.DEBT_GIVEN, 50_000, "Sardor")
    @Test fun qarzBerdim() = check("Sardorga 50 ming so'm qarz berdim", VoiceIntent.DEBT_GIVEN, 50_000, "Sardor")
    @Test fun nbsp() = check("Sardorga 1\u00A0200\u00A0000 so'm qarz", VoiceIntent.DEBT_GIVEN, 1_200_000, "Sardor")
    @Test fun ellikMingTa() = check("Sardor ellik minglik to'ladi", VoiceIntent.PAYMENT_RECEIVED, 50_000, "Sardor")
    @Test fun twoNamesKnownFirst() = check("Akmalga 30 ming qarz", VoiceIntent.DEBT_GIVEN, 30_000, "Akmal Toshev")
    @Test fun balanceSplit() = check("Sardor ning qarzi qancha", VoiceIntent.QUERY_BALANCE, null, "Sardor")

    // ----- Himoya: yangi qoidalar boshqa holatlarni buzmasligi va taxmin qilmasligi -----
    @Test fun millionWithMingUnchanged() = check("Sardorga 1 million 500 ming qarz", VoiceIntent.DEBT_GIVEN, 1_500_000, "Sardor")
    @Test fun thousandsLiteral() = check("Sardorga 50 ming 500 qarz", VoiceIntent.DEBT_GIVEN, 50_500, "Sardor")
    @Test fun plainHundreds() = check("Sardorga besh yuz ming qarz", VoiceIntent.DEBT_GIVEN, 500_000, "Sardor")
    @Test fun ambiguousFuzzyIsNotGuessed() {
        val k = listOf("Dilnoza", "Dilnura")
        val c = VoiceParser.parse("Dilnuzaga 40 ming qarz", k, today)
        assertEquals(40_000L, c.amount)
        // Ikkala mijoz ham 1 harf farq qiladi – ilova o'zi tanlamaydi, ro'yxat ko'rsatiladi
        assertEquals(2, VoiceParser.matchCustomers(c.name ?: "", k) { it }.size)
    }
    @Test fun farNameNotMatched() {
        val c = VoiceParser.parse("Botirga 40 ming qarz", known, today)
        assertEquals(0, VoiceParser.matchCustomers(c.name ?: "", known) { it }.size)
    }
    @Test fun editDistanceBasics() {
        assertEquals(0, VoiceParser.editDistance("sardor", "sardor"))
        assertEquals(1, VoiceParser.editDistance("dilnaza", "dilnoza"))
        assertEquals(2, VoiceParser.editDistance("abc", "cba"))
    }
}
