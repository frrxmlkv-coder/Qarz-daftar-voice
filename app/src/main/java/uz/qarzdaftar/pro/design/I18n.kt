package uz.qarzdaftar.pro.design

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.LocalTextStyle

/**
 * Interfeys tili (o'zbek / rus).
 *
 * Ilova matnlari kodda o'zbekcha yozilgan; rus tili tanlansa [tr] ularni assets/i18n_ru.tsv lug'ati orqali
 * tarjima qiladi. Ilova bo'ylab barcha [Text] chaqiruvlari shu orqali o'tadi, shuning uchun alohida
 * resurs fayllari kerak emas. Tarjima topilmasa asl matn ko'rsatiladi.
 */
object Lang {
    private const val PREFS = "ui"
    private const val KEY = "lang"

    var ru by mutableStateOf(false)
        private set

    @Volatile private var dict: Translator? = null
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        ru = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "uz") == "ru"
    }

    fun set(russian: Boolean) {
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(KEY, if (russian) "ru" else "uz")?.apply()
        ru = russian
    }

    internal fun translator(): Translator? {
        dict?.let { return it }
        val ctx = appContext ?: return null
        return synchronized(this) {
            dict ?: Translator.parse(ctx.assets.open("i18n_ru.tsv").bufferedReader().use { it.readText() }).also { dict = it }
        }
    }
}

/** Matnni joriy interfeys tiliga o'giradi (o'zbek tilida o'zgarishsiz qaytaradi). */
fun tr(s: String): String = if (!Lang.ru || s.isBlank()) s else Lang.translator()?.translate(s) ?: s

/** Lug'at bo'yicha tarjimon. Android'ga bog'liq emas — unit-testlarda ham ishlatiladi. */
class Translator private constructor(
    private val exact: Map<String, String>,
    private val templates: List<Pair<Regex, String>>,
    private val fragments: List<Pair<Regex, String>>,
) {
    private val cache = HashMap<String, String>()

    fun translate(s: String): String = synchronized(cache) {
        cache[s] ?: compute(s).also { if (cache.size > 3000) cache.clear(); cache[s] = it }
    }

    private fun compute(s: String): String {
        val core = s.trim()
        if (core.isEmpty()) return s
        val lead = s.substring(0, s.indexOf(core[0]))
        val trail = s.substring(lead.length + core.length)
        exact[core]?.let { return lead + it + trail }
        for ((re, out) in templates) {
            val m = re.matchEntire(core) ?: continue
            return lead + fill(out, m.groupValues.drop(1).map { translate(it) }) + trail
        }
        var r = s
        for ((re, out) in fragments) {
            if (!re.containsMatchIn(r)) continue
            r = re.replace(r) { m -> fill(out, m.groupValues.drop(1).map { translate(it) }) }
        }
        return r
    }

    companion object {
        private const val L = "[\\p{L}\\p{N}'ʻʼ‘’]"

        fun parse(tsv: String): Translator {
            val exact = HashMap<String, String>()
            val templates = mutableListOf<Pair<String, String>>()
            val fragments = mutableListOf<Pair<String, String>>()
            tsv.lineSequence().forEach { line ->
                if (line.isBlank() || line.startsWith("#")) return@forEach
                val tab = line.indexOf('\t'); if (tab <= 0) return@forEach
                var key = unescape(line.substring(0, tab)).trim()
                val value = unescape(line.substring(tab + 1)).trim()
                val word = key.startsWith("~")
                if (word) key = key.substring(1)
                when {
                    word -> fragments += key to value
                    "{}" in key -> {
                        templates += key to value
                        if (literalWords(key) >= 2 || key.replace("{}", "").trim().length >= 10) fragments += key to value
                    }
                    else -> {
                        exact[key] = value
                        if (literalWords(key) >= 2) fragments += key to value
                    }
                }
            }
            // Uzunroq kalitlar avval (aniqroq moslik)
            fun List<Pair<String, String>>.longestFirst() = sortedByDescending { it.first.replace("{}", "").length }
            return Translator(
                exact,
                templates.longestFirst().map { (k, v) -> Regex(pattern(k, "(.+?)", "(.+)")) to v },
                fragments.longestFirst().map { (k, v) -> Regex("(?<!$L)" + pattern(k, "([^\\n]+?)", "([^\\n]+)") + "(?!$L)") to v },
            )
        }

        private fun literalWords(k: String) = k.replace("{}", " ").split(' ', '\n').count { it.any(Char::isLetter) }

        /** "{}" o'rniga guruh; oxirgi guruh ochko'z (aks holda bitta belgini olardi). */
        private fun pattern(key: String, lazy: String, greedy: String): String {
            val parts = key.split("{}").map { if (it.isEmpty()) "" else Regex.escape(it) }
            return buildString {
                parts.forEachIndexed { i, p ->
                    if (i > 0) append(if (i == parts.lastIndex && p.isEmpty()) greedy else lazy)
                    append(p)
                }
            }
        }

        private fun unescape(s: String) = s.replace("\\n", "\n").replace("\\t", "\t")

        private fun fill(template: String, args: List<String>): String {
            var i = 0
            // Android (ICU) regex'da yopuvchi qavs ham ekranlanishi shart – JVM'da ishlaydi, telefonda yiqiladi
            val numbered = Regex("\\{(\\d)\\}")
            return if (numbered.containsMatchIn(template)) numbered.replace(template) { args.getOrElse(it.groupValues[1].toInt() - 1) { "" } }
            else Regex("\\{\\}").replace(template) { Regex.escapeReplacement(args.getOrElse(i++) { "" }) }
        }
    }
}

/** material3 Text o'rnida: matnni interfeys tiliga o'girib ko'rsatadi. */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    @Suppress("UNUSED_VARIABLE") val lang = Lang.ru // til o'zgarsa qayta chizish uchun
    androidx.compose.material3.Text(
        tr(text), modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
        textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style,
    )
}
