package uz.qarzdaftar.pro.core

/** Pul summalari doim Long (so'm, butun birlik). Floating-point ishlatilmaydi. */
object Money {
    fun format(amount: Long, withCurrency: Boolean = true): String {
        val digits = kotlin.math.abs(amount).toString().reversed().chunked(3).joinToString(" ").reversed()
        val sign = if (amount < 0) "−" else ""
        return if (withCurrency) "$sign$digits so'm" else "$sign$digits"
    }

    /** "1 250 000" -> 1250000. Bo'sh yoki noto'g'ri bo'lsa null. */
    fun parse(text: String): Long? {
        val d = text.filter { it.isDigit() }
        if (d.isEmpty() || d.length > 15) return null
        return d.toLongOrNull()
    }

    /** Qisqa ko'rinish: 1 250 000 -> "1,25 mln" */
    fun short(amount: Long): String {
        val a = kotlin.math.abs(amount)
        val sign = if (amount < 0) "−" else ""
        return when {
            a >= 1_000_000_000 -> sign + trim(a / 1_000_000_000.0) + " mlrd"
            a >= 1_000_000 -> sign + trim(a / 1_000_000.0) + " mln"
            a >= 1_000 -> sign + trim(a / 1_000.0) + " ming"
            else -> sign + a
        }
    }

    private fun trim(v: Double): String {
        val s = String.format(java.util.Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
        return s.replace('.', ',')
    }
}
