package uz.qarzdaftar.voice.voice

import kotlin.math.roundToLong

enum class VoiceIntent { DEBT, PAYMENT, QUERY, UNKNOWN }

data class VoiceCommand(
    val intent: VoiceIntent,
    /** Topilgan ism (mavjud mijoz bo'lsa – aynan uning ismi). */
    val name: String?,
    val amount: Long?,
    val rawText: String,
    /** true – ism bazadagi mijozga mos keldi. */
    val matchedExisting: Boolean = false,
)

/**
 * O'zbekcha ovozli buyruqlarni tahlil qiladi. Android'ga bog'liq emas – unit test qilinadi.
 *
 * Misollar:
 *  "Alisherga 50 ming so'm qarz yoz"            -> DEBT,    Alisher, 50 000
 *  "Dilnoza opa bir yarim million oldi"         -> DEBT,    Dilnoza Opa, 1 500 000
 *  "Alisher 20 ming to'ladi"                    -> PAYMENT, Alisher, 20 000
 *  "Sardordan yuz ming oldim"                   -> PAYMENT, Sardor, 100 000
 *  "Alisherning qarzi qancha"                   -> QUERY,   Alisher
 */
object VoiceParser {

    // ---------------- Normallashtirish ----------------

    private val cyr = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'ғ' to "g'", 'д' to "d", 'е' to "e", 'ё' to "yo",
        'ж' to "j", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'қ' to "q", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'ў' to "o'", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "x", 'ҳ' to "h", 'ц' to "s", 'ч' to "ch", 'ш' to "sh", 'ъ' to "'", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya", 'ы' to "i",
    )

    fun normalize(input: String): String {
        val lower = input.lowercase()
        val sb = StringBuilder()
        for (ch in lower) sb.append(cyr[ch] ?: ch.toString())
        var s = sb.toString()
            .replace(Regex("[ʻʼ‘’`´′]"), "'")
        // "1 250 000" / "1.250.000" -> "1250000"
        val groups = Regex("(\\d)[ .,\\u00A0](?=\\d{3}(\\D|$))")
        while (groups.containsMatchIn(s)) s = groups.replace(s, "$1")
        s = s.replace(Regex("(\\d),(\\d)"), "$1.$2")          // 1,5 -> 1.5
            .replace(Regex("(\\d)([a-z'])"), "$1 $2")          // 50ming -> 50 ming
            .replace(Regex("[,!?;:\"«»()\\-–—]"), " ")
            .replace(Regex("\\.(?!\\d)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return s
    }

    /** Solishtirish uchun kalit: apostroflarsiz. */
    fun key(s: String): String = normalize(s).replace("'", "")

    // ---------------- Sonlar ----------------

    private sealed interface NumTok {
        data class Value(val v: Double) : NumTok
        data object Hundred : NumTok
        data class Mult(val v: Long) : NumTok
        data object Half : NumTok
    }

    private val units = mapOf(
        "nol" to 0, "bir" to 1, "ikki" to 2, "uch" to 3, "tort" to 4, "besh" to 5, "olti" to 6,
        "yetti" to 7, "etti" to 7, "sakkiz" to 8, "toqqiz" to 9, "on" to 10, "yigirma" to 20,
        "ottiz" to 30, "qirq" to 40, "ellik" to 50, "oltmish" to 60, "yetmish" to 70,
        "sakson" to 80, "toqson" to 90,
    )
    private val multipliers = mapOf(
        "ming" to 1_000L, "k" to 1_000L, "tysyach" to 1_000L,
        "million" to 1_000_000L, "milion" to 1_000_000L, "mln" to 1_000_000L, "millon" to 1_000_000L,
        "milliard" to 1_000_000_000L, "mlrd" to 1_000_000_000L,
    )
    private val numSuffixes = listOf("tasini", "gacha", "tasi", "lab", "lik", "dan", "ta", "ga", "ni", "i")

    private fun numTokOf(raw: String): NumTok? {
        raw.toDoubleOrNull()?.let { return NumTok.Value(it) }
        val t = raw.replace("'", "")
        fun lookup(w: String): NumTok? = when {
            w == "yuz" -> NumTok.Hundred
            w == "yarim" -> NumTok.Half
            units.containsKey(w) -> NumTok.Value(units.getValue(w).toDouble())
            multipliers.containsKey(w) -> NumTok.Mult(multipliers.getValue(w))
            else -> null
        }
        lookup(t)?.let { return it }
        for (suf in numSuffixes) {
            if (t.length > suf.length + 1 && t.endsWith(suf)) lookup(t.dropLast(suf.length))?.let { return it }
        }
        return null
    }

    private fun isNumberToken(t: String) = numTokOf(t) != null

    /** Birinchi uzluksiz sonni topadi. Natija: (summa, boshlanish, tugash-eksklyuziv). */
    internal fun findAmount(tokens: List<String>): Triple<Long, Int, Int>? {
        var i = 0
        while (i < tokens.size) {
            if (isNumberToken(tokens[i]) && !(tokens[i].replace("'", "") == "on" && !nextIsNumber(tokens, i))) {
                var total = 0.0
                var current = 0.0
                var any = false
                val start = i
                while (i < tokens.size) {
                    val nt = numTokOf(tokens[i]) ?: break
                    any = true
                    when (nt) {
                        is NumTok.Value -> current += nt.v
                        NumTok.Half -> current += 0.5
                        NumTok.Hundred -> current = (if (current == 0.0) 1.0 else current) * 100
                        is NumTok.Mult -> {
                            total += (if (current == 0.0) 1.0 else current) * nt.v
                            current = 0.0
                        }
                    }
                    i++
                }
                val value = (total + current).roundToLong()
                if (any && value > 0) return Triple(value, start, i)
            } else {
                i++
            }
        }
        return null
    }

    // "on" (10) ham o'zbekcha so'z bo'lishi mumkin; yolg'iz "on" ni son deb hisoblamaymiz,
    // faqat orqasidan "ming", "besh" kabi son kelsa.
    private fun nextIsNumber(tokens: List<String>, i: Int) =
        i + 1 < tokens.size && isNumberToken(tokens[i + 1])

    // ---------------- Niyat (intent) ----------------

    private fun has(tokens: List<String>, pred: (String) -> Boolean) = tokens.any { pred(it.replace("'", "")) }

    internal fun detectIntent(tokens: List<String>, hasAmount: Boolean): VoiceIntent {
        val payment = has(tokens) {
            it.startsWith("tola") || it.startsWith("tolov") || it.startsWith("qaytar") ||
                it.startsWith("uzdi") || it.startsWith("uzib") || it == "uzdim" ||
                it == "berdi" || it == "berib" || it == "berdilar" || it == "oldim" || it == "keltirdi" ||
                it == "kiritdi" || it == "tushdi"
        }
        if (payment) return VoiceIntent.PAYMENT

        val query = has(tokens) {
            it == "qancha" || it == "necha" || it.startsWith("korsat") || it == "balans" ||
                it == "qoldiq" || it == "qoldigi" || it == "qoldi" || it == "bormi"
        }
        if (query && !hasAmount) return VoiceIntent.QUERY

        val debt = has(tokens) {
            it.startsWith("qarz") || it.startsWith("nasiya") || it == "oldi" || it == "olib" ||
                it == "berdim" || it.startsWith("yoz") || it.startsWith("qosh") || it == "ketdi" || it == "olgan"
        }
        return when {
            debt && hasAmount -> VoiceIntent.DEBT
            hasAmount -> VoiceIntent.DEBT
            query -> VoiceIntent.QUERY
            else -> VoiceIntent.UNKNOWN
        }
    }

    // ---------------- Ism ----------------

    private val stopWords = setOf(
        "som", "sum", "somlik", "somga", "somni", "pul", "puli", "pulini", "pulni", "qarz", "qarzi", "qarzini",
        "qarzga", "qarzim", "qarzdor", "nasiya", "nasiyaga", "yoz", "yozib", "yozing", "yozgin", "qoy", "qoying",
        "menga", "bugun", "kecha", "iltimos", "endi", "yana", "hozir", "qancha", "necha", "bor", "bormi",
        "edi", "ekan", "dan", "ga", "va", "ham", "uchun", "mijoz", "mijozga", "mijozi", "qoldiq", "qoldigi", "balans",
        "korsat", "korsating", "uning", "ning", "tovar", "mahsulot", "non", "un", "yog", "shakar",
    )

    private fun isStopOrVerb(t: String): Boolean {
        val k = t.replace("'", "")
        if (k in stopWords) return true
        if (k.startsWith("tola") || k.startsWith("qaytar") || k.startsWith("qarz") || k.startsWith("nasiya")) return true
        if (k.startsWith("korsat") || k.startsWith("yozib") || k.startsWith("qosh")) return true
        return k in setOf(
            "oldi", "oldim", "olib", "olgan", "berdi", "berdim", "berib", "berdilar", "uzdi", "uzdim", "uzib",
            "keldi", "ketdi", "keltirdi", "kiritdi", "tushdi", "qoldi",
        )
    }

    private fun stripCase(word: String): String {
        val w = word
        for (suf in listOf("ning", "dan", "lar", "ga", "ni")) {
            if (w.endsWith(suf) && w.length - suf.length >= 3) return w.dropLast(suf.length)
        }
        if (w.endsWith("ka") && w.length >= 5 && w[w.length - 3] == 'k') return w.dropLast(2)
        if (w.endsWith("qa") && w.length >= 5 && w[w.length - 3] == 'q') return w.dropLast(2)
        return w
    }

    private fun titleCase(s: String) = s.split(" ").filter { it.isNotBlank() }
        .joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }

    /** Matndagi mavjud mijoz ismini qidiradi (qo'shimchalar bilan ham: "Alisherga" -> "Alisher"). */
    internal fun findKnownName(tokens: List<String>, knownNames: List<String>): String? {
        val keys = tokens.map { it.replace("'", "") }
        return knownNames
            .sortedByDescending { key(it).split(" ").size * 100 + it.length }
            .firstOrNull { name ->
                val words = key(name).split(" ").filter { it.isNotBlank() }
                if (words.isEmpty()) return@firstOrNull false
                (0..keys.size - words.size).any { start ->
                    words.indices.all { j ->
                        val t = keys[start + j]
                        val w = words[j]
                        t == w || (t.startsWith(w) && t.length - w.length <= 4 && w.length >= 3)
                    }
                }
            }
    }

    internal fun extractName(tokens: List<String>, amountRange: IntRange?): String? {
        val run = mutableListOf<String>()
        for ((idx, t) in tokens.withIndex()) {
            val isName = (amountRange == null || idx !in amountRange) && !isNumberToken(t) && !isStopOrVerb(t) &&
                t.any { it.isLetter() }
            if (isName) {
                run += t
                if (run.size == 3) break
            } else if (run.isNotEmpty()) break
        }
        if (run.isEmpty()) return null
        val last = stripCase(run.last())
        run[run.size - 1] = last
        return titleCase(run.joinToString(" "))
    }

    // ---------------- Asosiy ----------------

    fun parse(text: String, knownNames: List<String> = emptyList()): VoiceCommand {
        val norm = normalize(text)
        val tokens = norm.split(" ").filter { it.isNotBlank() }
        val amountHit = findAmount(tokens)
        val amount = amountHit?.first
        val range = amountHit?.let { it.second until it.third }
        val intent = detectIntent(tokens, amount != null)

        val known = findKnownName(tokens, knownNames)
        val name = known ?: extractName(tokens, range)
        return VoiceCommand(intent, name, amount, text, matchedExisting = known != null)
    }

    /** Bir nechta tanib olish variantidan eng to'liqini tanlaydi. */
    fun parseBest(candidates: List<String>, knownNames: List<String> = emptyList()): VoiceCommand? {
        if (candidates.isEmpty()) return null
        val parsed = candidates.map { parse(it, knownNames) }
        return parsed.maxByOrNull { c ->
            (if (c.name != null) 2 else 0) + (if (c.amount != null) 2 else 0) +
                (if (c.matchedExisting) 3 else 0) + (if (c.intent != VoiceIntent.UNKNOWN) 1 else 0)
        }
    }
}
