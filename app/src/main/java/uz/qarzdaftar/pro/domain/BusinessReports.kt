package uz.qarzdaftar.pro.domain

import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.PdfColumn
import uz.qarzdaftar.pro.core.XCell
import uz.qarzdaftar.pro.data.SaleSummary
import uz.qarzdaftar.pro.database.CashEntryEntity
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.database.ReturnEntity
import uz.qarzdaftar.pro.database.SaleEntity
import uz.qarzdaftar.pro.domain.model.CashDirection
import java.time.LocalDate

/** Biznes hisobotlari (savdo, tovarlar, foyda-zarar, ombor, kassa) – PDF va Excel uchun. Android'ga bog'liq emas. */
object BusinessReports {
    private fun t(s: String) = XCell.Text(s)
    private fun n(v: Long) = XCell.Num(v)
    private fun head(shop: String, from: LocalDate, to: LocalDate) =
        "${shop.ifBlank { "Qarz Daftar Pro" }}\n${Dates.formatDay(Dates.startOfDay(from))} — ${Dates.formatDay(Dates.startOfDay(to))}"

    private fun inRange(ms: Long, from: LocalDate, to: LocalDate) = ms in Dates.startOfDay(from)..Dates.endOfDay(to)

    /** Kunlar bo'yicha savdo: cheklar, sof savdo, to'lov turlari, foyda. */
    fun sales(all: List<SaleSummary>, from: LocalDate, to: LocalDate, shop: String): Report {
        val list = all.filter { inRange(it.sale.createdAt, from, to) }
        val byDay = list.groupBy { Dates.toLocalDate(it.sale.createdAt) }.toSortedMap()
        val rows = byDay.map { (d, l) ->
            listOf(
                t(Dates.formatDay(Dates.startOfDay(d))), t(l.size.toString()), n(l.sumOf { it.netTotal }),
                n(l.sumOf { it.sale.paidCash }), n(l.sumOf { it.sale.paidCard }), n(l.sumOf { it.sale.debtAmount }), n(l.sumOf { it.profit }),
            )
        }
        val costKnown = list.all { it.sale.costKnown }
        return Report(
            title = "Savdo hisoboti",
            subtitle = head(shop, from, to) + " · ${list.size} ta chek",
            columns = listOf(
                PdfColumn("Sana", 1.6f), PdfColumn("Chek", 0.8f, true), PdfColumn("Sof savdo", 2f, true), PdfColumn("Naqd", 1.8f, true),
                PdfColumn("Karta", 1.8f, true), PdfColumn("Nasiya", 1.8f, true), PdfColumn("Foyda", 1.8f, true),
            ),
            rows = rows,
            totals = listOf(
                t("JAMI"), t(list.size.toString()), n(list.sumOf { it.netTotal }), n(list.sumOf { it.sale.paidCash }),
                n(list.sumOf { it.sale.paidCard }), n(list.sumOf { it.sale.debtAmount }), n(list.sumOf { it.profit }),
            ),
            excelWidths = listOf(14, 8, 16, 16, 16, 16, 16),
            footer = if (costKnown) null else "Ba'zi tovarlar tannarxi kiritilmagan – foyda taxminiy.",
        )
    }

    data class ProductLine(val name: String, val unit: String, val qtyMilli: Long, val revenue: Long, val cost: Long) {
        val profit get() = revenue - cost
    }

    /** Tovarlar reytingi: sotilgan miqdor, tushum, tannarx, foyda (qaytarishlar ayirilgan, chegirma ulushi hisobga olingan). */
    fun productLines(all: List<SaleSummary>, from: LocalDate, to: LocalDate): List<ProductLine> {
        val acc = linkedMapOf<String, ProductLine>()
        all.filter { inRange(it.sale.createdAt, from, to) }.forEach { s ->
            s.items.forEach { i ->
                val keep = i.qtyMilli - i.returnedMilli
                if (keep <= 0) return@forEach
                val line = SaleMath.refundAmount(i.lineTotal, i.qtyMilli, keep, s.sale.subtotal, s.sale.discount)
                val cost = SaleMath.lineTotal(i.costPrice, keep)
                val key = (i.productId?.toString() ?: "free") + ":" + i.name
                val old = acc[key]
                acc[key] = if (old == null) ProductLine(i.name, i.unit.label, keep, line, cost)
                else old.copy(qtyMilli = old.qtyMilli + keep, revenue = old.revenue + line, cost = old.cost + cost)
            }
        }
        return acc.values.sortedByDescending { it.revenue }
    }

    fun products(all: List<SaleSummary>, from: LocalDate, to: LocalDate, shop: String): Report {
        val lines = productLines(all, from, to)
        return Report(
            title = "Tovarlar reytingi",
            subtitle = head(shop, from, to) + " · ${lines.size} ta tovar",
            columns = listOf(
                PdfColumn("№", 0.5f), PdfColumn("Tovar", 3f), PdfColumn("Sotildi", 1.6f, true),
                PdfColumn("Tushum", 2f, true), PdfColumn("Tannarx", 2f, true), PdfColumn("Foyda", 1.8f, true),
            ),
            rows = lines.mapIndexed { i, l ->
                listOf(t("${i + 1}"), t(l.name), t("${SaleMath.formatQty(l.qtyMilli)} ${l.unit}"), n(l.revenue), n(l.cost), n(l.profit))
            },
            totals = listOf(t(""), t("JAMI"), t(""), n(lines.sumOf { it.revenue }), n(lines.sumOf { it.cost }), n(lines.sumOf { it.profit })),
            excelWidths = listOf(5, 30, 14, 16, 16, 16),
        )
    }

    fun profitLoss(sales: List<SaleEntity>, returns: List<ReturnEntity>, cash: List<CashEntryEntity>, from: LocalDate, to: LocalDate, shop: String): Report {
        val pl = Finance.profitLoss(sales, returns, cash, Dates.startOfDay(from), Dates.endOfDay(to))
        val rows = buildList {
            add(listOf(t("Savdo"), n(pl.sales)))
            add(listOf(t("Qaytarilgan"), n(-pl.returns)))
            add(listOf(t("Tovar tannarxi"), n(-pl.cogs)))
            add(listOf(t("Yalpi foyda"), n(pl.grossProfit)))
            if (pl.otherIncome != 0L) add(listOf(t("Boshqa daromad"), n(pl.otherIncome)))
            if (pl.cashDifference != 0L) add(listOf(t("Kassa farqi"), n(pl.cashDifference)))
            pl.expenses.entries.sortedByDescending { it.value }.forEach { (c, v) -> add(listOf(t(c.label), n(-v))) }
        }
        return Report(
            title = "Foyda va zarar",
            subtitle = head(shop, from, to) + " · ${pl.checks} ta chek",
            columns = listOf(PdfColumn("Ko'rsatkich", 4f), PdfColumn("Summa", 2.5f, true)),
            rows = rows,
            totals = listOf(t("SOF FOYDA"), n(pl.netProfit)),
            excelWidths = listOf(32, 18),
            footer = "Tovar xaridi, o'tkazmalar va egasi olgan pul foydaga kirmaydi." +
                if (pl.costKnown) "" else " Ba'zi tovarlar tannarxi kiritilmagan – foyda taxminiy.",
        )
    }

    /** Ombor: qoldiq, tannarx va sotuv narxidagi qiymat, holati. */
    fun stock(products: List<ProductEntity>, shop: String): Report {
        val list = products.filter { !it.archived }.sortedBy { it.name.lowercase() }
        fun status(p: ProductEntity) = when {
            p.stockMilli <= 0 -> "Tugagan"
            p.minStockMilli > 0 && p.stockMilli <= p.minStockMilli -> "Kam"
            else -> "Bor"
        }
        val rows = list.mapIndexed { i, p ->
            val q = p.stockMilli.coerceAtLeast(0)
            listOf(
                t("${i + 1}"), t(p.name), t(SaleMath.formatQty(p.stockMilli, p.unit)), n(p.costPrice),
                n(SaleMath.lineTotal(p.costPrice, q)), n(SaleMath.lineTotal(p.salePrice, q)), t(status(p)),
            )
        }
        val cost = list.sumOf { SaleMath.lineTotal(it.costPrice, it.stockMilli.coerceAtLeast(0)) }
        val retail = list.sumOf { SaleMath.lineTotal(it.salePrice, it.stockMilli.coerceAtLeast(0)) }
        return Report(
            title = "Ombor qoldig'i",
            subtitle = "${shop.ifBlank { "Qarz Daftar Pro" }}\nSana: ${Dates.formatDayTime(Dates.now())} · ${list.size} ta tovar",
            columns = listOf(
                PdfColumn("№", 0.5f), PdfColumn("Tovar", 3f), PdfColumn("Qoldiq", 1.6f, true), PdfColumn("Tannarx", 1.6f, true),
                PdfColumn("Qiymati (tannarx)", 2f, true), PdfColumn("Qiymati (sotuv)", 2f, true), PdfColumn("Holat", 1.1f),
            ),
            rows = rows,
            totals = listOf(t(""), t("JAMI"), t(""), t(""), n(cost), n(retail), t("")),
            excelWidths = listOf(5, 30, 14, 14, 18, 18, 10),
            footer = "Kutilayotgan ustama: ${Money.format(retail - cost)}",
        )
    }

    /** Kassa harakatlari (bekor qilinganlar ko'rsatilmaydi). */
    fun cash(entries: List<CashEntryEntity>, from: LocalDate, to: LocalDate, shop: String): Report {
        val list = entries.filter { !it.cancelled && inRange(it.date, from, to) }.sortedBy { it.date }
        val rows = list.map { e ->
            listOf(
                t(Dates.formatDayTime(e.date)), t(e.account.label), t(e.category.label),
                n(if (e.direction == CashDirection.IN) e.amount else 0), n(if (e.direction == CashDirection.OUT) e.amount else 0), t(e.note),
            )
        }
        val inSum = list.filter { it.direction == CashDirection.IN }.sumOf { it.amount }
        val outSum = list.filter { it.direction == CashDirection.OUT }.sumOf { it.amount }
        return Report(
            title = "Kassa harakati",
            subtitle = head(shop, from, to) + " · ${list.size} ta yozuv",
            columns = listOf(
                PdfColumn("Sana", 2f), PdfColumn("Hisob", 1.6f), PdfColumn("Turi", 2f), PdfColumn("Kirim", 1.8f, true),
                PdfColumn("Chiqim", 1.8f, true), PdfColumn("Izoh", 2.5f),
            ),
            rows = rows,
            totals = listOf(t("JAMI"), t(""), t(""), n(inSum), n(outSum), t("")),
            excelWidths = listOf(18, 14, 18, 16, 16, 30),
            footer = "Farq (kirim − chiqim): ${Money.format(inSum - outSum)}. O'tkazmalar ikkala hisobda ko'rinadi.",
        )
    }

    /** Audit jurnali (filtrlangan) – kim, qachon, nima qildi. */
    fun audit(rows: List<uz.qarzdaftar.pro.database.AuditLogEntity>, label: (String) -> String, shop: String, filter: String): Report = Report(
        title = "Audit jurnali",
        subtitle = "${shop.ifBlank { "Qarz Daftar Pro" }}\nSana: ${Dates.formatDayTime(Dates.now())} · ${rows.size} ta yozuv" + if (filter.isNotBlank()) " · $filter" else "",
        columns = listOf(PdfColumn("Vaqt", 1.8f), PdfColumn("Kim", 1.3f), PdfColumn("Bo'lim", 1.2f), PdfColumn("Amal", 1f), PdfColumn("Tafsilot", 5f)),
        rows = rows.map { a -> listOf(t(Dates.formatDayTime(a.createdAt)), t(a.actor.ifBlank { "Egasi" }), t("${label(a.entityType)} #${a.entityId}"), t(a.action), t(a.details)) },
        excelWidths = listOf(18, 14, 16, 12, 70),
    )
}
