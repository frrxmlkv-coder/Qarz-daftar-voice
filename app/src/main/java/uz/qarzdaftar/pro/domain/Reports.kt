package uz.qarzdaftar.pro.domain

import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.PdfColumn
import uz.qarzdaftar.pro.core.XCell
import uz.qarzdaftar.pro.data.Ledger
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtState
import uz.qarzdaftar.pro.domain.model.DebtStatus
import java.time.LocalDate
import java.time.YearMonth

/** Jadval ko'rinishidagi hisobot: PDF va Excel uchun bir xil manba. */
data class Report(
    val title: String,
    val subtitle: String,
    val columns: List<PdfColumn>,
    /** Excel uchun: son bo'lsa XCell.Num, aks holda Text. */
    val rows: List<List<XCell>>,
    val totals: List<XCell>? = null,
    val excelWidths: List<Int>,
    val footer: String? = null,
    val signatures: Boolean = false,
) {
    fun pdfRows(): List<List<String>> = rows.map { r -> r.map { it.show() } }
    fun pdfTotals(): List<String>? = totals?.map { it.show() }
    private fun XCell.show() = when (this) { is XCell.Num -> Money.format(v, false); is XCell.Text -> v }
}

enum class DebtorFilter(val label: String) { ALL("Barcha qarzdorlar"), OVERDUE("Muddati o'tganlar"), I_OWE("Men qarzdor bo'lganlar") }

object Reports {
    private fun t(s: String) = XCell.Text(s)
    private fun n(v: Long) = XCell.Num(v)

    fun debtors(l: Ledger, filter: DebtorFilter, shop: String): Report {
        val list = l.customers.filter {
            when (filter) {
                DebtorFilter.ALL -> it.receivable > 0
                DebtorFilter.OVERDUE -> it.overdue
                DebtorFilter.I_OWE -> it.payable > 0
            }
        }.sortedByDescending { if (filter == DebtorFilter.I_OWE) it.payable else it.receivable }
        val overdueByCustomer = l.debts.filter { it.status == DebtStatus.OVERDUE && it.debt.direction == DebtDirection.GIVEN }
            .groupBy { it.debt.customerId }.mapValues { (_, v) -> v.sumOf { if (it.installments.isNotEmpty()) it.overdueAmount else it.remaining } }
        val rows = list.mapIndexed { i, c ->
            listOf(
                t("${i + 1}"), t(c.customer.name), t(c.customer.phone),
                n(if (filter == DebtorFilter.I_OWE) c.payable else c.receivable),
                n(overdueByCustomer[c.customer.id] ?: 0),
                t(c.nextDue?.let { Dates.formatDay(it) } ?: "—"),
                t(c.lastActivity?.let { Dates.formatDay(it) } ?: "—"),
            )
        }
        val total = list.sumOf { if (filter == DebtorFilter.I_OWE) it.payable else it.receivable }
        return Report(
            title = filter.label,
            subtitle = "${shop.ifBlank { "Qarz Daftar Pro" }}\nSana: ${Dates.formatDayTime(Dates.now())} · ${list.size} ta mijoz · jami ${Money.format(total)}",
            columns = listOf(
                PdfColumn("№", 0.5f), PdfColumn("Mijoz", 3f), PdfColumn("Telefon", 2.2f),
                PdfColumn(if (filter == DebtorFilter.I_OWE) "Men qarzdorman" else "Qarzi", 2f, true),
                PdfColumn("Kechikkan", 1.8f, true), PdfColumn("Keyingi muddat", 1.7f), PdfColumn("Oxirgi faollik", 1.7f),
            ),
            rows = rows,
            totals = listOf(t(""), t("JAMI"), t(""), n(total), n(list.sumOf { overdueByCustomer[it.customer.id] ?: 0 }), t(""), t("")),
            excelWidths = listOf(5, 28, 18, 16, 14, 14, 14),
        )
    }

    fun allDebts(l: Ledger, from: LocalDate?, shop: String): Report {
        val list = l.debts.filter { from == null || !Dates.toLocalDate(it.debt.date).isBefore(from) }.sortedByDescending { it.debt.date }
        val rows = list.map { d ->
            listOf(
                t(Dates.formatDay(d.debt.date)), t(d.customerName),
                t(if (d.debt.direction == DebtDirection.GIVEN) "Berildi" else "Olindi"),
                n(d.debt.principal), n(d.paidTotal), n(d.remaining), t(d.status.label),
                t((d.nextDue ?: d.debt.dueDate)?.let { Dates.formatDay(it) } ?: "—"),
            )
        }
        return Report(
            title = "Qarzlar ro'yxati",
            subtitle = "${shop.ifBlank { "Qarz Daftar Pro" }}\n" + (from?.let { "${Dates.formatDay(Dates.startOfDay(it))} dan boshlab" } ?: "Butun davr") + " · ${list.size} ta qarz",
            columns = listOf(
                PdfColumn("Sana", 1.6f), PdfColumn("Mijoz", 2.6f), PdfColumn("Turi", 1.1f), PdfColumn("Summa", 1.8f, true),
                PdfColumn("To'langan", 1.8f, true), PdfColumn("Qoldiq", 1.8f, true), PdfColumn("Holat", 1.9f), PdfColumn("Muddat", 1.6f),
            ),
            rows = rows,
            totals = listOf(
                t("JAMI"), t(""), t(""), n(list.filter { !it.debt.cancelled }.sumOf { it.debt.principal }),
                n(list.sumOf { it.paidTotal }), n(list.sumOf { it.remaining }), t(""), t(""),
            ),
            excelWidths = listOf(12, 26, 9, 14, 14, 14, 18, 12),
        )
    }

    fun monthly(l: Ledger, months: Int, shop: String): Report {
        val now = YearMonth.now(Dates.zone)
        val list = (months - 1 downTo 0).map { now.minusMonths(it.toLong()) }
        val payments = l.payments.filter { !it.reversed && l.debtById[it.debtId]?.cancelled == false }
        fun inMonth(ms: Long, m: YearMonth) = YearMonth.from(Dates.toLocalDate(ms)) == m
        val monthNames = listOf("Yanvar", "Fevral", "Mart", "Aprel", "May", "Iyun", "Iyul", "Avgust", "Sentabr", "Oktabr", "Noyabr", "Dekabr")
        val rows = list.map { m ->
            val given = l.debts.filter { !it.debt.cancelled && it.debt.direction == DebtDirection.GIVEN && inMonth(it.debt.date, m) }.sumOf { it.debt.principal }
            val collected = payments.filter { l.debtById[it.debtId]?.direction == DebtDirection.GIVEN && inMonth(it.date, m) }.sumOf { it.amount }
            val taken = l.debts.filter { !it.debt.cancelled && it.debt.direction == DebtDirection.TAKEN && inMonth(it.debt.date, m) }.sumOf { it.debt.principal }
            val repaid = payments.filter { l.debtById[it.debtId]?.direction == DebtDirection.TAKEN && inMonth(it.date, m) }.sumOf { it.amount }
            listOf(t("${monthNames[m.monthValue - 1]} ${m.year}"), n(given), n(collected), n(given - collected), n(taken), n(repaid))
        }
        fun col(i: Int) = rows.sumOf { (it[i] as XCell.Num).v }
        return Report(
            title = "Oylik hisobot",
            subtitle = "${shop.ifBlank { "Qarz Daftar Pro" }}\nOxirgi $months oy · Sana: ${Dates.formatDay(Dates.now())}",
            columns = listOf(
                PdfColumn("Oy", 2f), PdfColumn("Berilgan qarz", 2f, true), PdfColumn("Qaytarildi", 2f, true),
                PdfColumn("Farq", 1.8f, true), PdfColumn("Olingan qarz", 2f, true), PdfColumn("Men qaytardim", 2f, true),
            ),
            rows = rows,
            totals = listOf(t("JAMI"), n(col(1)), n(col(2)), n(col(3)), n(col(4)), n(col(5))),
            excelWidths = listOf(16, 16, 16, 16, 16, 16),
            footer = "Joriy qoldiq: mijozlardan olinadigan ${Money.format(l.customers.sumOf { it.receivable })}, " +
                "to'lanadigan ${Money.format(l.customers.sumOf { it.payable })}",
        )
    }

    /** Akt-sverka: mijoz bilan barcha hisob-kitob, qoldiq bilan (musbat – mijoz qarzdor). */
    fun statement(l: Ledger, customerId: Long, shop: String): Report {
        val c = l.customers.firstOrNull { it.customer.id == customerId } ?: error("Mijoz topilmadi")
        data class Line(val date: Long, val text: String, val plus: Long, val minus: Long)
        val lines = mutableListOf<Line>()
        l.debts.filter { it.debt.customerId == customerId }.forEach { d: DebtState ->
            val given = d.debt.direction == DebtDirection.GIVEN
            val note = d.debt.note.takeIf { it.isNotBlank() && !it.startsWith("Ovozli") }?.let { " ($it)" } ?: ""
            if (!d.debt.cancelled) lines += Line(d.debt.date, (if (given) "Qarz berildi" else "Qarz olindi") + note,
                if (given) d.debt.principal else 0, if (given) 0 else d.debt.principal)
            if (d.interestAccrued > 0 && !d.debt.cancelled) lines += Line(Dates.now(), "Hisoblangan foiz", if (given) d.interestAccrued else 0, if (given) 0 else d.interestAccrued)
            d.payments.filter { !it.reversed && !d.debt.cancelled }.forEach { p ->
                lines += Line(p.date, if (given) "To'lov qabul qilindi" else "Qarz qaytarildi", if (given) 0 else p.amount, if (given) p.amount else 0)
            }
        }
        lines.sortBy { it.date }
        var bal = 0L
        val rows = lines.map { ln ->
            bal += ln.plus - ln.minus
            listOf(t(Dates.formatDay(ln.date)), t(ln.text), if (ln.plus > 0) n(ln.plus) else t(""), if (ln.minus > 0) n(ln.minus) else t(""), n(bal))
        }
        val finalText = when {
            bal > 0 -> "${c.customer.name}ning qarzi: ${Money.format(bal)}"
            bal < 0 -> "${shop.ifBlank { "Sotuvchi" }}ning ${c.customer.name} oldidagi qarzi: ${Money.format(-bal)}"
            else -> "O'zaro qarzdorlik yo'q"
        }
        return Report(
            title = "Akt-sverka (o'zaro hisob-kitob)",
            subtitle = "${shop.ifBlank { "Qarz Daftar Pro" }} — ${c.customer.name}" + (if (c.customer.phone.isNotBlank()) ", ${c.customer.phone}" else "") +
                "\nSana: ${Dates.formatDayTime(Dates.now())}",
            columns = listOf(PdfColumn("Sana", 1.5f), PdfColumn("Operatsiya", 3.6f), PdfColumn("Qarz (+)", 1.8f, true),
                PdfColumn("To'lov (−)", 1.8f, true), PdfColumn("Qoldiq", 1.9f, true)),
            rows = rows,
            totals = listOf(t("JAMI"), t(""), n(lines.sumOf { it.plus }), n(lines.sumOf { it.minus }), n(bal)),
            excelWidths = listOf(12, 36, 14, 14, 14),
            footer = "Yakuniy natija: $finalText",
            signatures = true,
        )
    }
}
