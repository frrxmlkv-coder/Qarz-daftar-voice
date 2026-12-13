package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.qarzdaftar.pro.voice.ScanParser

class ScanParserTest {
    private fun check(line: String, name: String, amount: Long) {
        val r = ScanParser.parseLine(line)!!
        assertEquals("name: $line", name, r.name)
        assertEquals("amount: $line", amount, r.amount)
        assertTrue(r.confident)
    }

    @Test fun simple() = check("Alisher 150 000", "Alisher", 150_000)
    @Test fun indexAndDash() = check("1. Alisher – 150 000", "Alisher", 150_000)
    @Test fun dotThousands() = check("Dilnoza opa 45.000 so'm", "Dilnoza Opa", 45_000)
    @Test fun words() = check("Botir 120 ming", "Botir", 120_000)
    @Test fun kSuffix() = check("Sardor 30k", "Sardor", 30_000)
    @Test fun withDate() = check("12.12 Kamola 75000", "Kamola", 75_000)
    @Test fun ocrLetters() = check("Jasur 2O0 OOO", "Jasur", 200_000)
    @Test fun suffixName() = check("Akmalga 1 250 000", "Akmal", 1_250_000)

    @Test fun lowConfidence() {
        val r = ScanParser.parseLine("Qarzlar ro'yxati")
        assertTrue(r == null || !r.confident)
        val small = ScanParser.parseLine("Ali 12")!!
        assertFalse(small.confident)
    }
}
