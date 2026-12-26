package uz.qarzdaftar.pro

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Android (ICU) regex JVM'dan qattiqroq: ekranlanmagan "}" (miqdor {n} dan tashqari) telefonda
 * PatternSyntaxException bilan ilovani yiqitadi, JVM testlarida esa o'tib ketadi.
 * Shuning uchun manba kodidagi barcha Regex("...") satrlari shu yerda tekshiriladi.
 */
class RegexPortabilityTest {
    @Test fun noUnescapedClosingBraceInRegexLiterals() {
        val literal = Regex("""Regex\("((?:[^"\\]|\\.)*)"\)""")
        val quantifier = Regex("""\{\d+(,\d*)?}""")
        val property = Regex("""\u0001[pP]\{\w+}""")
        val bad = mutableListOf<String>()
        File("src/main/java").walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            f.readLines().forEachIndexed { n, line ->
                literal.findAll(line).forEach { m ->
                    val pattern = m.groupValues[1]
                    // Kotlin satridagi "\\" -> regex'dagi "\" ; miqdorlarni olib tashlaymiz
                    val cleaned = property.replace(quantifier.replace(pattern.replace("\\\\", "\u0001"), ""), "")
                    val unescaped = Regex("""(?<!\u0001)}""").containsMatchIn(cleaned)
                    if (unescaped && !pattern.contains("$")) bad += "${f.name}:${n + 1}: $pattern"
                }
            }
        }
        assertTrue("Ekranlanmagan '}' (Android'da yiqiladi):\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
