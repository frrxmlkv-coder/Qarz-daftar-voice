package uz.qarzdaftar.pro.voice

/** Rasmdan o'qilgan bitta qator: ism va summa. */
data class ScanRow(val raw: String, val name: String, val amount: Long?, val confident: Boolean)

/**
 * Qo'lda yozilgan qarz ro'yxati qatorlarini tahlil qiladi:
 *   "1. Alisher – 150 000"  "Dilnoza opa 45.000 so'm"  "Botir 120 ming (12.12)"  "Sardor 30k"
 */
object ScanParser {
    private val leadingIndex = Regex("^\\s*\\d{1,3}\\s*[.)\\-:]\\s+")
    private val datePattern = Regex("\\b\\d{1,2}[./-]\\d{1,2}(?:[./-]\\d{2,4})?\\b")

    /** OCR xatolari: raqamlar orasidagi O→0, l/I→1. */
    internal fun fixDigits(line: String): String {
        val toks = line.split(" ")
        var prevNumeric = false
        return toks.joinToString(" ") { tok ->
            val digitish = tok.isNotEmpty() && tok.all { it.isDigit() || it in "oOlI.,'" }
            val fixed = if (digitish && (tok.any { it.isDigit() } || (prevNumeric && tok.all { it in "oO" }))) {
                tok.map { when (it) { 'o', 'O' -> '0'; 'l', 'I' -> '1'; else -> it } }.joinToString("")
            } else tok
            if (tok.isNotEmpty()) prevNumeric = fixed.any { it.isDigit() } && fixed.all { it.isDigit() || it in ".,'" }
            fixed
        }
    }

    fun parseLine(line: String): ScanRow? {
        var s = fixDigits(line.trim())
        s = s.replace(leadingIndex, "")
        // Sana: "12.12" yoki "12.12.2026" – summa emas. Faqat qatorda boshqa son bo'lsa olib tashlaymiz.
        val withoutDates = s.replace(datePattern, " ")
        if (Regex("\\d").containsMatchIn(withoutDates)) s = withoutDates
        val tokens = VoiceParser.normalize(s).split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        val spans = VoiceParser.numberSpans(tokens)
        val amountSpan = spans.maxByOrNull { it.value }
        val excluded = amountSpan?.let { (it.start until it.end).toSet() }.orEmpty()
        val name = VoiceParser.extractName(tokens, excluded)
        if (name == null && amountSpan == null) return null
        val amount = amountSpan?.value
        val confident = name != null && amount != null && amount >= 500 && name.length >= 2
        return ScanRow(line.trim(), name.orEmpty(), amount, confident)
    }

    fun parse(lines: List<String>): List<ScanRow> = lines.mapNotNull { parseLine(it) }
        .filter { it.name.isNotBlank() || (it.amount ?: 0) >= 500 }
}
