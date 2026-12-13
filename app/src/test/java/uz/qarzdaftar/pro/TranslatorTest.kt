package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.qarzdaftar.pro.design.Translator
import java.io.File

class TranslatorTest {
    private val tsv = File("src/main/assets/i18n_ru.tsv").readText()
    private val t = Translator.parse(tsv)

    @Test fun placeholdersMatch() {
        tsv.lines().filter { it.isNotBlank() && !it.startsWith("#") }.forEach { line ->
            val (k, v) = line.split('\t').also { assertEquals("Tab xato: $line", 2, it.size) }
            if (!v.contains("{1}")) assertEquals("O'rinbosarlar soni: $line", k.split("{}").size, v.split("{}").size)
        }
    }

    @Test fun exact() {
        assertEquals("Должники", t.translate("Qarzdorlar"))
        assertEquals("  Сохранить ", t.translate("  Saqlash "))
    }

    @Test fun templates() {
        assertEquals("Сохранено долгов: 5", t.translate("5 ta qarz saqlandi"))
        assertEquals("Долг Али: 50 000 сум", t.translate("Alining qarzi 50 000 so'm"))
        assertEquals("Остаток: 1,2 млн сум", t.translate("Qoldiq: 1,2 mln so'm"))
        assertEquals("Платёж сохранён. Остаток: 300 тыс. сум", t.translate("To'lov saqlandi. Qoldiq: 300 ming so'm"))
    }

    @Test fun concatenatedFragments() {
        val s = "Zaxira fayli siz kiritgan parol bilan AES-256 orqali shifrlanadi. Faylni Telegram, Google Drive yoki fleshkaga saqlab qo'ying. " +
            "Parolni unutmang — usiz faylni ochib bo'lmaydi."
        val r = t.translate(s)
        assertTrue(r, r.startsWith("Файл копии шифруется") && r.endsWith("без него файл не открыть."))
        val q = t.translate("Joriy qoldiq: mijozlardan olinadigan 5 000 so'm, to'lanadigan 3 000 so'm")
        assertEquals("Текущий остаток: получить с клиентов 5 000 сум, к оплате 3 000 сум", q)
    }

    @Test fun multilineBullets() {
        val r = t.translate("• Kassalar va o'tkazmalar\n• Xodimlar, rollar, bir nechta do'kon")
        assertEquals("• Кассы и переводы\n• Сотрудники, роли, несколько магазинов", r)
    }

    @Test fun unknownStaysAndNamesUntouched() {
        assertEquals("Sardor Karimov", t.translate("Sardor Karimov"))
        assertEquals("Dekabr 2026", Translator.parse(tsv).translate("Dekabr 2026").replace("Декабрь", "Dekabr"))
        assertEquals("Декабрь 2026", t.translate("Dekabr 2026"))
    }
}
