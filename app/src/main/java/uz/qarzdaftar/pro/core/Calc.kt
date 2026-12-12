package uz.qarzdaftar.pro.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Kalkulyator ifodasini hisoblaydi: + − × ÷, qavslar, % (sondan foiz: 200000+10% = 220000).
 * Aniq hisob uchun BigDecimal ishlatiladi.
 */
object Calc {
    class CalcError(msg: String) : Exception(msg)

    fun eval(expr: String): BigDecimal {
        val s = expr.replace('×', '*').replace('÷', '/').replace('−', '-').replace(',', '.').replace(" ", "")
        if (s.isEmpty()) return BigDecimal.ZERO
        val p = Parser(s)
        val v = p.expr()
        if (p.pos != s.length) throw CalcError("Ifoda noto'g'ri")
        return v.stripTrailingZeros()
    }

    fun format(v: BigDecimal): String {
        val r = v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        val plain = r.toPlainString()
        val neg = plain.startsWith("-")
        val body = plain.removePrefix("-")
        val intPart = body.substringBefore('.')
        val frac = body.substringAfter('.', "")
        val grouped = intPart.reversed().chunked(3).joinToString(" ").reversed()
        return (if (neg) "−" else "") + grouped + if (frac.isNotEmpty()) ",$frac" else ""
    }

    private class Parser(val s: String) {
        var pos = 0
        private val mc = MathContext(20, RoundingMode.HALF_UP)

        fun expr(): BigDecimal {
            var v = term()
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val rhs = term(percentBase = v)
                v = if (op == '+') v.add(rhs) else v.subtract(rhs)
            }
            return v
        }

        fun term(percentBase: BigDecimal? = null): BigDecimal {
            var v = factor(percentBase)
            while (pos < s.length && (s[pos] == '*' || s[pos] == '/')) {
                val op = s[pos++]
                val rhs = factor(null)
                v = if (op == '*') v.multiply(rhs, mc) else {
                    if (rhs.signum() == 0) throw CalcError("Nolga bo'lib bo'lmaydi")
                    v.divide(rhs, mc)
                }
            }
            return v
        }

        fun factor(percentBase: BigDecimal?): BigDecimal {
            if (pos < s.length && s[pos] == '-') { pos++; return factor(percentBase).negate() }
            var v: BigDecimal
            if (pos < s.length && s[pos] == '(') {
                pos++
                v = expr()
                if (pos >= s.length || s[pos] != ')') throw CalcError("Qavs yopilmagan")
                pos++
            } else {
                val start = pos
                while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
                if (start == pos) throw CalcError("Ifoda noto'g'ri")
                v = s.substring(start, pos).toBigDecimalOrNull() ?: throw CalcError("Son noto'g'ri")
            }
            if (pos < s.length && s[pos] == '%') {
                pos++
                // a + b%  →  b% a dan; yolg'iz b% → b/100
                v = if (percentBase != null) percentBase.multiply(v, mc).divide(BigDecimal(100), mc) else v.divide(BigDecimal(100), mc)
            }
            return v
        }
    }
}
