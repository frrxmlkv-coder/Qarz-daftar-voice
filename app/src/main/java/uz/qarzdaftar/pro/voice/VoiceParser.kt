package uz.qarzdaftar.pro.voice

import java.time.LocalDate
import kotlin.math.roundToLong
import uz.qarzdaftar.pro.domain.model.CashCategory as CC

enum class VoiceIntent(val label: String) {
    DEBT_GIVEN("Qarz berish"),
    DEBT_TAKEN("Qarz olish"),
    PAYMENT_RECEIVED("To'lov qabul qilish"),
    PAYMENT_MADE("Qarzni qaytarish"),
    QUERY_BALANCE("Qarzni so'rash"),
    TOP_DEBTORS("Eng katta qarzdorlar"),
    DUE_LIST("To'lov muddatlari"),
    OVERDUE_LIST("Muddati o'tganlar"),
    EXPENSE("Xarajat"),
    SALE("Savdo"),
    PROFIT("Foyda"),
    SALES_REPORT("Savdo hisoboti"),
    STOCK_QUERY("Ombor qoldig'i"),
    LOW_STOCK("Kam qolgan tovarlar"),
    UNKNOWN("Tushunilmadi"),
}

data class VoiceCommand(
    val intent: VoiceIntent,
    val name: String?,
    val amount: Long?,
    /** Operatsiya sanasi (bugun/kecha). null – bugun. */
    val date: LocalDate?,
    /** Qarz qaytarish muddati ("ertaga", "10 kunga", "bir oyga"). */
    val dueDate: LocalDate?,
    /** Ro'yxat buyruqlari uchun: nechta mijoz. */
    val count: Int?,
    /** DUE_LIST uchun: bugundan necha kun keyin (0 – bugun, 1 – ertaga). */
    val dayOffset: Int?,
    val rawText: String,
    /** SALE uchun: miqdor (milli), mahsulot nomi, bir birlik narxi. */
    val qtyMilli: Long? = null,
    val productName: String? = null,
    val unitPrice: Long? = null,
    /** SALE uchun: "nasiyaga", "kartaga" deyilgan bo'lsa. null – naqd. */
    val payMode: VoicePay? = null,
    /** EXPENSE uchun: aytilgan so'zdan aniqlangan tur. */
    val expenseCategory: uz.qarzdaftar.pro.domain.model.CashCategory? = null,
    /** Hisobot buyruqlari uchun: necha kunlik (1 – bir kun, 7 – hafta, 30 – oy). */
    val periodDays: Int? = null,
    /** SALE: bir buyruqda bir nechta tovar ("2 ta kola va 3 ta non"). Bitta bo'lsa – bo'sh. */
    val items: List<SpokenItem> = emptyList(),
) {
    val isMoneyOperation get() = intent in setOf(VoiceIntent.DEBT_GIVEN, VoiceIntent.DEBT_TAKEN, VoiceIntent.PAYMENT_RECEIVED, VoiceIntent.PAYMENT_MADE)
}

enum class VoicePay { CASH, CARD, DEBT }

/** Savdo buyrug'idagi bitta tovar: miqdor (milli), nom, dona narxi. */
data class SpokenItem(val qtyMilli: Long?, val product: String?, val unitPrice: Long?)

/**
 * O'zbekcha (lotin/kirill) va asosiy ruscha ovozli buyruqlar tahlilchisi.
 * Android'ga bog'liq emas – to'liq unit test qilinadi.
 */
object VoiceParser {

    // ================= Normallashtirish =================

    private val cyr = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'ғ' to "g'", 'д' to "d", 'е' to "e", 'ё' to "yo",
        'ж' to "j", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'қ' to "q", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'ў' to "o'", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "x", 'ҳ' to "h", 'ц' to "s", 'ч' to "ch", 'ш' to "sh", 'щ' to "sh", 'ъ' to "'", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya", 'ы' to "i",
    )

    fun normalize(input: String): String {
        val sb = StringBuilder()
        for (ch in input.lowercase()) sb.append(cyr[ch] ?: ch.toString())
        var s = sb.toString().replace(Regex("[ʻʼ‘’`´′]"), "'")
        val groups = Regex("(\\d)[ .,\\u00A0](?=\\d{3}(\\D|$))")
        while (groups.containsMatchIn(s)) s = groups.replace(s, "$1")
        // Qo'shib yozilgan sonlar: "beshyuz" -> "besh yuz", "ikkiyuzming" -> "ikki yuz ming", "ellikming" -> "ellik ming"
        s = joinedNumbers.replace(s) { m -> m.groupValues[1] + " " + m.groupValues[2] }
        s = joinedNumbers.replace(s) { m -> m.groupValues[1] + " " + m.groupValues[2] }
        return s.replace(Regex("(\\d),(\\d)"), "$1.$2")
            .replace(Regex("(\\d)-(?=[a-z])"), "$1 ")          // 15-dekabr -> 15 dekabr
            .replace(Regex("(\\d)([a-z'])"), "$1 $2")          // 50ming -> 50 ming
            .replace(Regex("[,!?;:\"«»()\\-–—]"), " ")
            .replace(Regex("\\.(?!\\d)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private val joinedNumbers = Regex(
        "\\b(bir|ikki|uch|to'?rt|besh|olti|yetti|sakkiz|to'?qqiz|o'?n|yigirma|o'?ttiz|qirq|ellik|oltmish|yetmish|sakson|to'?qson|yuz)" +
            "(yuz|ming|million|milliard)"
    )

    /** Solishtirish kaliti: apostroflarsiz. */
    fun key(s: String): String = normalize(s).replace("'", "")

    /** Yumshoq kalit: "Aliyev"/"Алиев", "Xasan"/"Hasan" bir xil chiqadi. */
    fun looseKey(s: String): String = key(s).replace("iy", "i").replace("ye", "e").replace('x', 'h').replace("ts", "s")

    // ================= Sonlar =================

    private sealed interface NumTok {
        data class Value(val v: Double) : NumTok
        data object Hundred : NumTok
        data class Mult(val v: Long) : NumTok
        data object Half : NumTok
    }

    private val units = mapOf(
        // o'zbekcha
        "nol" to 0, "bir" to 1, "ikki" to 2, "uch" to 3, "tort" to 4, "besh" to 5, "olti" to 6, "yetti" to 7,
        "etti" to 7, "sakkiz" to 8, "toqqiz" to 9, "on" to 10, "yigirma" to 20, "ottiz" to 30, "qirq" to 40,
        "ellik" to 50, "oltmish" to 60, "yetmish" to 70, "sakson" to 80, "toqson" to 90, "bitta" to 1,
        // ruscha (transliteratsiyada)
        "odin" to 1, "odna" to 1, "dva" to 2, "dve" to 2, "tri" to 3, "chetire" to 4, "pyat" to 5, "shest" to 6,
        "sem" to 7, "vosem" to 8, "devyat" to 9, "desyat" to 10, "dvadsat" to 20, "tridsat" to 30, "sorok" to 40,
        "pyatdesyat" to 50, "shestdesyat" to 60, "semdesyat" to 70, "vosemdesyat" to 80, "devyanosto" to 90,
        "sto" to 100, "dvesti" to 200, "trista" to 300, "chetiresta" to 400, "pyatsot" to 500, "shestsot" to 600,
        "semsot" to 700, "vosemsot" to 800, "devyatsot" to 900,
    )
    private val multipliers = mapOf(
        "ming" to 1_000L, "k" to 1_000L, "tisyach" to 1_000L, "tisyachi" to 1_000L, "tisyacha" to 1_000L, "tisyachu" to 1_000L,
        "million" to 1_000_000L, "milion" to 1_000_000L, "mln" to 1_000_000L, "millon" to 1_000_000L,
        "milliona" to 1_000_000L, "millionov" to 1_000_000L,
        "milliard" to 1_000_000_000L, "mlrd" to 1_000_000_000L,
    )
    private val numSuffixes = listOf("tasini", "gacha", "tasi", "lab", "lik", "dan", "ta", "ga", "ni", "i")

    private fun numTokOf(raw: String): NumTok? {
        raw.toDoubleOrNull()?.let { return NumTok.Value(it) }
        val t = raw.replace("'", "")
        fun lookup(w: String): NumTok? = when {
            w == "yuz" -> NumTok.Hundred
            w == "yarim" || w == "polovina" -> NumTok.Half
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

    private fun isNum(t: String) = numTokOf(t) != null

    /** Son ketidan kelsa, bu son summa emas (muddat, dona, sana). */
    private fun isNonMoneyUnit(t: String?): Boolean {
        if (t == null) return false
        val k = t.replace("'", "")
        return k == "ta" || k.startsWith("kg") || k.startsWith("kilo") || k.startsWith("litr") || k.startsWith("metr") ||
            k.startsWith("quti") || k.startsWith("paket") || k.startsWith("blok") ||
            k.startsWith("kun") || k.startsWith("hafta") || k == "oy" || k.startsWith("oyg") || k.startsWith("oyd") ||
            k.startsWith("oyl") || k.startsWith("dona") || k.startsWith("yil") || k.startsWith("mijoz") ||
            k.startsWith("den") || k.startsWith("nedel") || k.startsWith("mesyas") || monthIndex(k) != null
    }

    data class Span(val value: Long, val start: Int, val end: Int)

    /** Barcha sonli bo'laklar. */
    internal fun numberSpans(tokens: List<String>): List<Span> {
        val out = mutableListOf<Span>()
        var i = 0
        while (i < tokens.size) {
            val k = tokens[i].replace("'", "")
            val loneOn = k == "on" && !(i + 1 < tokens.size && isNum(tokens[i + 1]))
            val loneBir = (k == "bir" || k == "odin") && !(i + 1 < tokens.size && isNum(tokens[i + 1])) &&
                !(i + 1 < tokens.size && isNonMoneyUnit(tokens[i + 1]))
            if (isNum(tokens[i]) && !loneOn && !loneBir) {
                var total = 0.0
                var current = 0.0
                var lastMult = 0L
                val start = i
                while (i < tokens.size) {
                    val nt = numTokOf(tokens[i]) ?: break
                    when (nt) {
                        is NumTok.Value -> current += nt.v
                        NumTok.Half -> current += 0.5
                        NumTok.Hundred -> current = (if (current == 0.0) 1.0 else current) * 100
                        is NumTok.Mult -> {
                            total += (if (current == 0.0) 1.0 else current) * nt.v
                            current = 0.0
                            lastMult = nt.v
                        }
                    }
                    i++
                }
                // So'zlashuvda "bir million besh yuz" = 1 500 000 ("ming" tushib qoladi).
                if (lastMult >= 1_000_000L && current > 0 && current < 1000) current *= 1000
                val v = (total + current).roundToLong()
                if (v > 0) out += Span(v, start, i)
            } else i++
        }
        return out
    }

    internal fun findAmount(tokens: List<String>): Span? =
        numberSpans(tokens).firstOrNull { !isNonMoneyUnit(tokens.getOrNull(it.end)) }

    // ================= Sanalar =================

    private val monthNames = listOf(
        listOf("yanvar", "yanvarya", "yanvarya"), listOf("fevral", "fevralya"), listOf("mart", "marta"),
        listOf("aprel", "aprelya"), listOf("may", "maya"), listOf("iyun", "iyunya", "iyuni"), listOf("iyul", "iyulya"),
        listOf("avgust", "avgusta"), listOf("sentabr", "sentyabr", "sentyabrya"), listOf("oktabr", "oktyabr", "oktyabrya"),
        listOf("noyabr", "noyabrya"), listOf("dekabr", "dekabrya"),
    )

    private fun monthIndex(k: String): Int? {
        for ((i, names) in monthNames.withIndex()) {
            for (n in names) {
                if (k == n || (k.startsWith(n) && k.length - n.length <= 5 && n.length >= 4)) return i + 1
            }
        }
        return null
    }

    internal data class DateInfo(val date: LocalDate?, val due: LocalDate?, val dayOffset: Int?, val usedTokens: Set<Int>)

    internal fun parseDates(tokens: List<String>, today: LocalDate): DateInfo {
        var date: LocalDate? = null
        var due: LocalDate? = null
        var offset: Int? = null
        val used = mutableSetOf<Int>()
        val keys = tokens.map { it.replace("'", "") }
        val spans = numberSpans(tokens)

        for ((i, k) in keys.withIndex()) {
            when {
                k == "kecha" || k == "kechagi" || k == "kechadagi" || k == "vchera" || k == "vcherashn" -> { date = today.minusDays(1); used += i; offset = offset ?: -1 }
                k.startsWith("bugun") || k == "segodnya" -> { offset = offset ?: 0; used += i }
                k.startsWith("ertaga") || k.startsWith("ertang") || k == "zavtra" -> { due = today.plusDays(1); offset = 1; used += i }
                k.startsWith("indinga") || k == "poslezavtra" -> { due = today.plusDays(2); offset = 2; used += i }
            }
        }
        // "10 kunga", "2 haftaga", "bir oyga", "15 dekabrgacha"
        for (s in spans) {
            val next = keys.getOrNull(s.end) ?: continue
            val n = s.value
            val d: LocalDate? = when {
                next.startsWith("kun") || next.startsWith("den") || next.startsWith("dnya") -> today.plusDays(n)
                next.startsWith("hafta") || next.startsWith("nedel") -> today.plusWeeks(n)
                next == "oy" || next.startsWith("oyg") || next.startsWith("oyd") || next.startsWith("mesyas") -> today.plusMonths(n)
                monthIndex(next) != null && n in 1..31 -> {
                    val m = monthIndex(next)!!
                    var cand = runCatching { LocalDate.of(today.year, m, n.toInt()) }.getOrNull()
                    if (cand != null && cand.isBefore(today.minusDays(1))) cand = cand.plusYears(1)
                    cand
                }
                else -> null
            }
            if (d != null) { due = d; for (j in s.start..s.end) used += j }
        }
        // "bir haftaga" / "haftaga" (sonsiz)
        if (due == null) {
            for ((i, k) in keys.withIndex()) {
                val d = when {
                    k == "haftaga" || k == "haftadan" -> today.plusWeeks(1)
                    k == "oyga" || k == "oydan" -> today.plusMonths(1)
                    k == "oxirigacha" && keys.getOrNull(i - 1) == "oy" -> today.withDayOfMonth(today.lengthOfMonth())
                    else -> null
                }
                if (d != null) { due = d; used += i }
            }
        }
        return DateInfo(date, due, offset, used)
    }

    // ================= Niyat =================

    private fun List<String>.anyK(pred: (String) -> Boolean) = any { pred(it.replace("'", "")) }

    private val expenseTriggers = listOf("ijara", "arend", "maosh", "zarplat", "ishhaqi", "svet", "elektr", "kommunal", "soliq", "nalog", "benzin", "taksi")

    internal fun detectIntent(tokens: List<String>, hasAmount: Boolean): VoiceIntent {
        val t = tokens

        // Biznes buyruqlari: xarajat, foyda, savdo, ombor
        if (t.anyK { it.startsWith("foyda") || it.startsWith("pribil") || it.startsWith("zarar") }) return VoiceIntent.PROFIT
        if (t.anyK { it.startsWith("xarajat") || it.startsWith("harajat") || it.startsWith("rasxod") })
            return if (hasAmount) VoiceIntent.EXPENSE else VoiceIntent.PROFIT
        val saleVerb = t.anyK { it.startsWith("sotil") || it.startsWith("sotdi") || it.startsWith("sotib berdim") || it.startsWith("prodal") || it.startsWith("prodaj") }
        if (saleVerb) return VoiceIntent.SALE
        if (t.anyK { it.startsWith("savdo") || it.startsWith("tushum") || it.startsWith("vyruchk") })
            return if (hasAmount && t.anyK { it.startsWith("qildim") || it.startsWith("boldi") || it == "yoz" || it.startsWith("savdoga") }) VoiceIntent.SALE
            else if (hasAmount && !t.anyK { it == "qancha" || it == "necha" || it.startsWith("hisob") || it.startsWith("korsat") }) VoiceIntent.SALE
            else VoiceIntent.SALES_REPORT
        // "Ijaraga 2 million to'ladim", "svet uchun 120 ming berdim" – "xarajat" so'zisiz ham xarajat
        if (hasAmount && !t.anyK { it.startsWith("qarz") || it.startsWith("dolg") || it.startsWith("nasiya") } &&
            t.anyK { k -> expenseTriggers.any { k.startsWith(it) } || k == "gaz" || k == "gazga" || k == "suvga" })
            return VoiceIntent.EXPENSE
        val debtWords = t.anyK { it.startsWith("qarz") || it.startsWith("dolg") || it.startsWith("nasiya") || it.startsWith("tola") }
        if (!debtWords) {
            val lowWords = t.anyK { it.startsWith("tugadi") || it.startsWith("tugagan") || it.startsWith("tugayap") || it.startsWith("zakonch") || it.startsWith("zakanch") } ||
                (t.anyK { it == "kam" } && t.anyK { it.startsWith("qol") || it.startsWith("tovar") || it.startsWith("mahsulot") })
            if (lowWords) return VoiceIntent.LOW_STOCK
            if (t.anyK { it == "qoldi" || it.startsWith("qolgan") || it.startsWith("ombor") || it.startsWith("ostat") || it.startsWith("ostal") || it == "zapas" })
                return VoiceIntent.STOCK_QUERY
        }

        val show = t.anyK { it.startsWith("korsat") || it.startsWith("royxat") || it.startsWith("pokaj") || it == "kimlar" || it.startsWith("kerak") }
        if (!hasAmount) {
            if (t.anyK { it == "eng" || it == "samie" || it == "samiy" } && t.anyK { it.startsWith("qarzdor") || it.startsWith("kop") || it.startsWith("dolj") })
                return VoiceIntent.TOP_DEBTORS
            if (t.anyK { it.startsWith("muddati") || it.startsWith("prosroch") } && t.anyK { it.startsWith("otgan") || it.startsWith("prosroch") })
                return VoiceIntent.OVERDUE_LIST
            if (show && t.anyK { it.startsWith("tolash") || it.startsWith("tolayd") || it.startsWith("muddat") || it.startsWith("oplat") })
                return VoiceIntent.DUE_LIST
            if (t.anyK { it == "qancha" || it == "necha" || it == "skolko" || it == "balans" || it == "qoldiq" || it == "qoldigi" })
                return VoiceIntent.QUERY_BALANCE
        }

        val hasQarzim = t.anyK { it.startsWith("qarzim") || it.startsWith("qarzlarim") }
        val hasHisDebt = t.anyK { it == "qarzini" || it == "qarzidan" || it == "pulini" || it == "qarzi" }
        val hasQarz = t.anyK { it.startsWith("qarz") || it.startsWith("dolg") || it.startsWith("nasiya") }

        // Men qaytardim -> PAYMENT_MADE
        if (t.anyK { it == "toladim" || it == "tuladim" || it == "qaytardim" || it == "uzdim" || it == "uzib berdim" })
            return VoiceIntent.PAYMENT_MADE
        if (t.anyK { it == "berdim" } && hasQarzim) return VoiceIntent.PAYMENT_MADE

        // Mijoz to'ladi -> PAYMENT_RECEIVED
        if (t.anyK {
                it.startsWith("toladi") || it.startsWith("tolab") || it.startsWith("tolov") || it.startsWith("qaytardi") ||
                    it == "tuladi" || it == "tulab" || it == "tulov" || it == "tulovi" ||
                    it.startsWith("qaytarib") || it == "uzdi" || it == "uzib" || it == "berdi" || it == "berib" || it == "berdilar" ||
                    it == "keltirdi" || it == "kiritdi" || it == "tushdi" ||
                    it.startsWith("zaplatil") || it.startsWith("vernul") || it.startsWith("oplatil") || it.startsWith("otdal") || it.startsWith("pogasil")
            }) return VoiceIntent.PAYMENT_RECEIVED

        if (t.anyK { it == "oldim" || it == "vzyal" || it == "zanyal" || it == "vzyala" || it == "zanyala" }) {
            return when {
                hasHisDebt -> VoiceIntent.PAYMENT_RECEIVED
                hasQarz || t.anyK { it == "zanyal" || it == "zanyala" } -> VoiceIntent.DEBT_TAKEN
                else -> VoiceIntent.PAYMENT_RECEIVED
            }
        }

        if (hasAmount) return VoiceIntent.DEBT_GIVEN
        if (t.anyK { it == "qancha" || it == "skolko" }) return VoiceIntent.QUERY_BALANCE
        return VoiceIntent.UNKNOWN
    }

    // ================= Ism =================

    private val stopWords = setOf(
        "som", "sum", "somlik", "somga", "somni", "pul", "puli", "pulini", "pulni", "qarz", "qarzi", "qarzini", "qarzidan",
        "qarzga", "qarzim", "qarzimni", "qarzdor", "qarzdorlar", "nasiya", "nasiyaga", "yoz", "yozib", "yozing", "yozgin",
        "qoy", "qoying", "menga", "men", "bugun", "bugungi", "kecha", "kechagi", "ertaga", "indinga", "iltimos", "endi", "yana", "hozir",
        "qancha", "necha", "bor", "bormi", "edi", "ekan", "dan", "ga", "va", "ham", "uchun", "mijoz", "mijozga", "mijozni",
        "mijozlarni", "mijozi", "qoldiq", "qoldigi", "balans", "korsat", "korsating", "uning", "ning", "eng", "kop", "kerak",
        "muddati", "muddat", "muddatga", "haftaga", "oyga", "kunga", "oy", "kun", "hafta", "oxirigacha", "gacha",
        // ruscha
        "dolg", "dolga", "v", "ya", "u", "mne", "segodnya", "vchera", "zavtra", "sumov", "summ", "rubley", "skolko",
        "zapishi", "zapisat", "na", "do",
    )

    private fun isStopOrVerb(t: String): Boolean {
        val k = t.replace("'", "")
        if (k in stopWords) return true
        val verbPrefixes = listOf(
            "tola", "tuladi", "tulab", "tulov", "qaytar", "qarz", "karz", "nasiya", "korsat", "yozib", "qosh", "xarajat", "savdo", "sotil", "foyda",
            "zaplatil", "vernul", "oplatil", "otdal", "pogasil", "dolg", "pokaj", "muddat",
        )
        if (verbPrefixes.any { k.startsWith(it) }) return true
        return k in setOf(
            "oldi", "oldim", "olib", "olgan", "berdi", "berdim", "berib", "berdilar", "uzdi", "uzdim", "uzib",
            "keldi", "ketdi", "keltirdi", "kiritdi", "tushdi", "qoldi", "vzyal", "vzyala", "zanyal", "zanyala", "dal", "dala",
            "qildim", "qildi", "qilindi", "boldi", "sotdim", "sotdi", "sotildi", "hisobla", "hisoblab",
        ) || monthIndex(k) != null
    }

    private fun stripCase(word: String): String {
        val w = word
        for (suf in listOf("ning", "dan", "lar", "ga", "ni")) {
            if (w.endsWith(suf) && w.length - suf.length >= 3) return w.dropLast(suf.length)
        }
        if (w.endsWith("ka") && w.length >= 5 && w[w.length - 3] == 'k') return w.dropLast(2)
        if (w.endsWith("qa") && w.length >= 5 && w[w.length - 3] == 'q') return w.dropLast(2)
        // ruscha jo'nalish: Алиеву -> Aliev, Иванову -> Ivanov
        if ((w.endsWith("vu") || w.endsWith("nu")) && w.length >= 5) return w.dropLast(1)
        return w
    }

    private fun titleCase(s: String) = s.split(" ").filter { it.isNotBlank() }
        .joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }

    /** Matndagi mavjud mijoz ismini qidiradi (qo'shimchalar bilan ham: "Alisherga" -> "Alisher"). */
    internal fun findKnownName(tokens: List<String>, knownNames: List<String>): String? {
        val keys = tokens.map { looseKey(it) }
        val ordered = knownNames.sortedByDescending { looseKey(it).split(" ").size * 100 + it.length }
        // 1) Aniq yoki qo'shimchali moslik
        ordered.firstOrNull { name ->
            val words = looseKey(name).split(" ").filter { it.isNotBlank() }
            if (words.isEmpty()) return@firstOrNull false
            (0..keys.size - words.size).any { start ->
                words.indices.all { j ->
                    val t = keys[start + j]
                    val w = words[j]
                    t == w || (t.startsWith(w) && t.length - w.length <= 4 && w.length >= 3)
                }
            }
        }?.let { return it }
        // 2) Nutq tanishdagi kichik xato ("Dilnaza" -> "Dilnoza"). Faqat bitta mijoz yaqin bo'lsa tanlanadi,
        //    aks holda taxmin qilinmaydi.
        val stems = keys.map { stripCase(it) }
        var best = Int.MAX_VALUE
        val bestNames = mutableSetOf<String>()
        for (name in knownNames) {
            val first = looseKey(name).split(" ").firstOrNull { it.length >= 4 } ?: continue
            for (stem in stems) {
                if (stem.length < 4 || isStopOrVerb(stem) || isNum(stem)) continue
                val d = editDistance(stem, first)
                if (d <= fuzzyLimit(first)) {
                    if (d < best) { best = d; bestNames.clear() }
                    if (d == best) bestNames += name
                }
            }
        }
        return bestNames.singleOrNull()
    }

    /** Ruxsat etilgan xato soni: qisqa ismlarda 1 ta, uzunlarida 2 ta harf. */
    private fun fuzzyLimit(word: String) = if (word.length >= 8) 2 else 1

    /** Levenshtein masofasi. */
    internal fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > 2) return 99
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    internal fun extractName(tokens: List<String>, excluded: Set<Int>): String? {
        val run = mutableListOf<String>()
        for ((idx, t) in tokens.withIndex()) {
            val ok = idx !in excluded && !isNum(t) && !isStopOrVerb(t) && t.any { it.isLetter() }
            if (ok) {
                run += t
                if (run.size == 3) break
            } else if (run.isNotEmpty()) break
        }
        if (run.isEmpty()) return null
        run[run.size - 1] = stripCase(run.last())
        return titleCase(run.joinToString(" "))
    }

    // ================= Asosiy =================

    fun parse(text: String, knownNames: List<String> = emptyList(), today: LocalDate = LocalDate.now()): VoiceCommand {
        val tokens = normalize(text).split(" ").filter { it.isNotBlank() }
        val dates = parseDates(tokens, today)
        val amountSpan = numberSpans(tokens).firstOrNull { s ->
            !isNonMoneyUnit(tokens.getOrNull(s.end)) && (s.start until s.end).none { it in dates.usedTokens }
        }
        val intent = detectIntent(tokens, amountSpan != null)

        val excluded = buildSet {
            amountSpan?.let { addAll(it.start until it.end) }
            addAll(dates.usedTokens)
        }
        val needsName = intent in setOf(
            VoiceIntent.DEBT_GIVEN, VoiceIntent.DEBT_TAKEN, VoiceIntent.PAYMENT_RECEIVED,
            VoiceIntent.PAYMENT_MADE, VoiceIntent.QUERY_BALANCE,
        )
        val name = if (needsName) findKnownName(tokens, knownNames) ?: extractName(tokens, excluded) else null

        if (intent == VoiceIntent.STOCK_QUERY || intent == VoiceIntent.LOW_STOCK) {
            return VoiceCommand(intent, null, null, null, null, null, null, text.trim(),
                productName = if (intent == VoiceIntent.STOCK_QUERY) stockProduct(tokens) else null)
        }
        if (intent == VoiceIntent.SALES_REPORT || intent == VoiceIntent.PROFIT) {
            return VoiceCommand(intent, null, null, dates.date, null, null, null, text.trim(), periodDays = periodDays(tokens))
        }
        if (intent == VoiceIntent.EXPENSE) {
            return VoiceCommand(intent, null, amountSpan?.value, dates.date, null, null, null, text.trim(), expenseCategory = expenseCategory(tokens))
        }

        if (intent == VoiceIntent.SALE) {
            val keys = tokens.map { it.replace("'", "") }
            val payMode = when {
                keys.any { it.startsWith("nasiya") || it == "qarzga" || it == "qarzaga" || it == "dolg" } -> VoicePay.DEBT
                keys.any { it.startsWith("karta") || it.startsWith("plastik") || it.startsWith("terminal") || it.startsWith("perechisl") } -> VoicePay.CARD
                else -> null
            }
            val buyer = findKnownName(tokens, knownNames)
            val buyerKey = buyer?.let { looseKey(it).split(" ").first() }
            val skipBuyer: (String) -> Boolean = { tok -> buyerKey != null && looseKey(tok).startsWith(buyerKey) }
            val sale = parseSale(tokens, skipBuyer)
            // "2 ta kola va 3 ta non", "1 kilo shakar hamda 2 litr sut" – bir nechta tovar
            val items = saleSegments(tokens).map { parseSale(it, skipBuyer) }.filter { it.product != null }
                .takeIf { it.size >= 2 }?.map { SpokenItem(it.qtyMilli, it.product, it.unitPrice) }.orEmpty()
            val amount = amountSpan?.value
            val unitPrice = sale.unitPrice ?: if (amount != null && sale.qtyMilli != null && sale.qtyMilli > 0) amount * 1000 / sale.qtyMilli else null
            val total = when {
                sale.unitPrice != null && sale.qtyMilli != null -> sale.unitPrice * sale.qtyMilli / 1000
                else -> amount
            }
            return VoiceCommand(
                intent = intent, amount = total, date = dates.date, dueDate = null, count = null, dayOffset = null,
                rawText = text.trim(), qtyMilli = sale.qtyMilli, productName = sale.product, unitPrice = unitPrice,
                payMode = payMode, name = buyer, items = items,
            )
        }

        val count = if (intent == VoiceIntent.TOP_DEBTORS) numberSpans(tokens).firstOrNull()?.value?.toInt()?.coerceIn(1, 100) else null
        val debtIntent = intent == VoiceIntent.DEBT_GIVEN || intent == VoiceIntent.DEBT_TAKEN

        return VoiceCommand(
            intent = intent,
            name = name,
            amount = if (intent == VoiceIntent.TOP_DEBTORS || intent == VoiceIntent.DUE_LIST) null else amountSpan?.value,
            date = dates.date,
            dueDate = if (debtIntent) dates.due else null,
            count = count,
            dayOffset = if (intent == VoiceIntent.DUE_LIST) (dates.dayOffset ?: 0) else null,
            rawText = text.trim(),
        )
    }

    private val qtyUnits = listOf("dona", "ta", "kg", "kilo", "kilogramm", "litr", "metr", "quti", "paket", "blok")
    private val priceMarkers = setOf("bittasi", "donasi", "kilosi", "kilogrammi", "litri", "metri", "qutisi", "paketi", "narxi", "har", "dan", "danasi")

    private val productWords = setOf("non", "un", "yog", "shakar")
    private fun saleWordOk(t: String) = !isNum(t) && t.any { it.isLetter() } &&
        (!isStopOrVerb(t) || t.replace("'", "") in productWords) && t.replace("'", "") !in priceMarkers && !isNonMoneyUnit(t)

    internal data class SaleInfo(val qtyMilli: Long?, val product: String?, val unitPrice: Long?)

    /** "10 dona non sotildi, bittasi 5 ming so'm" -> (10 000, "Non", 5 000) */
    internal fun parseSale(tokens: List<String>, skip: (String) -> Boolean = { false }): SaleInfo {
        val keys = tokens.map { it.replace("'", "") }
        val spans = numberSpans(tokens)
        var qty: Long? = null
        var product: String? = null
        var qtySpan: Span? = null
        for (sp in spans) {
            val next = keys.getOrNull(sp.end) ?: continue
            if (qtyUnits.any { next == it || next.startsWith(it) && next.length - it.length <= 3 }) {
                qty = sp.value * 1000; qtySpan = sp
                val cand = tokens.getOrNull(sp.end + 1)
                if (cand != null && saleWordOk(cand) && !skip(cand) && !payWord(cand)) product = cand
                break
            }
        }
        val qs = qtySpan
        if (product == null) {
            product = tokens.withIndex().firstOrNull { (i, t) ->
                (qs == null || i !in qs.start..qs.end) && saleWordOk(t) && !skip(t) && !payWord(t)
            }?.value
        }
        var unitPrice: Long? = null
        val markerIdx = keys.indexOfFirst { it in priceMarkers && it != "dan" }
        if (markerIdx >= 0) unitPrice = spans.firstOrNull { it.start > markerIdx && it != qtySpan }?.value
        if (unitPrice == null) {
            // "5 mingdan" – narx
            val withDan = spans.firstOrNull { sp -> sp != qtySpan && keys.getOrNull(sp.end - 1)?.endsWith("dan") == true }
            unitPrice = withDan?.value
        }
        val cleaned = product?.let { p ->
            var w = p
            for (suf in listOf("ni", "dan", "ga")) if (w.endsWith(suf) && w.length - suf.length >= 3) { w = w.dropLast(suf.length); break }
            w.replaceFirstChar { it.uppercaseChar() }
        }
        return SaleInfo(qty, cleaned, unitPrice)
    }

    private val connectors = setOf("va", "hamda", "yana", "и", "i", "плюс", "plyus")

    /** Savdo gapini bog'lovchilar bo'yicha bo'laklarga ajratadi; har bo'lakda son bo'lishi kerak. */
    internal fun saleSegments(tokens: List<String>): List<List<String>> {
        val parts = mutableListOf(mutableListOf<String>())
        tokens.forEach { t -> if (t.replace("'", "") in connectors) parts += mutableListOf<String>() else parts.last() += t }
        val withNumbers = parts.filter { it.isNotEmpty() && numberSpans(it).isNotEmpty() }
        return if (withNumbers.size >= 2 && withNumbers.size == parts.count { it.isNotEmpty() }) withNumbers else emptyList()
    }

    private fun payWord(t: String): Boolean {
        val k = t.replace("'", "")
        return k.startsWith("nasiya") || k.startsWith("karta") || k.startsWith("plastik") || k.startsWith("naqd") || k == "qarzga" ||
            k.startsWith("terminal") || k == "bugun" || k == "kecha"
    }

    private val stockNoise = setOf(
        "qancha", "necha", "nechta", "bor", "bormi", "qoldi", "qolgan", "qolganini", "qolgani", "omborda", "ombor", "omborimizda", "skladda",
        "yana", "hali", "ta", "dona", "kg", "kilo", "litr", "skolko", "ostalos", "ostatok", "ostalsya", "ostalas", "zapas", "na", "sklade", "u", "nas",
        "mahsulot", "tovar", "dan", "ning", "bizda", "menda",
    )

    /** "Kola qancha qoldi" -> "Kola"; "omborda shakar necha kilo bor" -> "Shakar". */
    internal fun stockProduct(tokens: List<String>): String? {
        val words = tokens.filter { t ->
            val k = t.replace("'", "")
            !isNum(t) && t.any { it.isLetter() } && k !in stockNoise && !k.startsWith("ombor") && !k.startsWith("qold") && !k.startsWith("ostat")
        }.map { w ->
            var x = w
            for (suf in listOf("dan", "ning", "ni", "lar")) if (x.endsWith(suf) && x.length - suf.length >= 3) { x = x.dropLast(suf.length); break }
            x
        }
        return words.take(3).joinToString(" ").ifBlank { null }?.let { titleCase(it) }
    }

    /** Hisobot davri: "hafta" – 7 kun, "oy" – 30 kun, aks holda bir kun. */
    internal fun periodDays(tokens: List<String>): Int {
        val k = tokens.map { it.replace("'", "") }
        return when {
            k.any { it.startsWith("hafta") || it.startsWith("nedel") } -> 7
            k.any { it == "oy" || it == "oylik" || it == "oyda" || it == "oydagi" || it.startsWith("mesya") } -> 30
            else -> 1
        }
    }

    /** Xarajat turi aytilgan so'zdan. */
    internal fun expenseCategory(tokens: List<String>): uz.qarzdaftar.pro.domain.model.CashCategory {
        val k = tokens.map { it.replace("'", "") }
        fun has(vararg p: String) = k.any { w -> p.any { w.startsWith(it) } }
        return when {
            has("ijara", "arend") -> CC.RENT
            has("maosh", "oylik", "zarplat", "ishhaqi") || (has("ish") && has("haqi")) -> CC.SALARY
            has("svet", "gaz", "suv", "kommunal", "elektr", "tok") -> CC.UTILITIES
            has("benzin", "transport", "taksi", "yolkira", "dostavk", "yetkaz") -> CC.TRANSPORT
            has("soliq", "nalog") -> CC.TAX
            has("tovar", "mol", "zakup", "xarid") -> CC.GOODS
            else -> CC.OTHER_EXPENSE
        }
    }

    /** Bir nechta tanib olish variantidan eng to'liqini tanlaydi. */
    fun parseBest(candidates: List<String>, knownNames: List<String> = emptyList(), today: LocalDate = LocalDate.now()): VoiceCommand? {
        if (candidates.isEmpty()) return null
        val known = knownNames.map { looseKey(it) }.toSet()
        return candidates.map { parse(it, knownNames, today) }.maxByOrNull { c ->
            (if (c.intent != VoiceIntent.UNKNOWN) 3 else 0) +
                (if (c.name != null) 2 else 0) + (if (c.amount != null) 2 else 0) +
                (if (c.name != null && looseKey(c.name) in known) 3 else 0)
        }
    }

    /** Aytilgan ismga mos mijozlar (bir xil ismlilar bo'lsa – bir nechta). Aniq topilmasa – yaqin yozilganlar. */
    fun <T> matchCustomers(spoken: String, items: List<T>, nameOf: (T) -> String): List<T> {
        val k = looseKey(spoken)
        if (k.isBlank()) return emptyList()
        val exact = items.filter { looseKey(nameOf(it)) == k }
        val partial = items.filter {
            val n = looseKey(nameOf(it))
            n != k && (n.startsWith("$k ") || n.split(" ").contains(k) || k.split(" ").all { w -> n.split(" ").contains(w) })
        }
        if (exact.isNotEmpty() || partial.isNotEmpty()) return exact + partial
        // Nutq tanish xatosi: har bir aytilgan so'z mijoz ismidagi biror so'zga juda yaqin bo'lsa
        val spokenWords = k.split(" ").filter { it.length >= 4 }
        if (spokenWords.isEmpty()) return emptyList()
        return items.filter { item ->
            val words = looseKey(nameOf(item)).split(" ")
            spokenWords.all { sw -> words.any { w -> w.length >= 4 && editDistance(sw, w) <= fuzzyLimit(w) } }
        }
    }
}
