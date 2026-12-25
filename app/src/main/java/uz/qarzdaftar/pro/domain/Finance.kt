package uz.qarzdaftar.pro.domain

import uz.qarzdaftar.pro.database.CashEntryEntity
import uz.qarzdaftar.pro.database.ReturnEntity
import uz.qarzdaftar.pro.database.SaleEntity
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection

/** Foyda-zarar (davr uchun). Barcha summalar so'mda. */
data class ProfitLoss(
    /** Savdo jami (nasiya qismi bilan, chegirmadan keyin). */
    val sales: Long = 0,
    val returns: Long = 0,
    /** Sotilgan tovar tannarxi (qaytarishlar ayirilgan). */
    val cogs: Long = 0,
    val otherIncome: Long = 0,
    /** Kassa sanog'i farqi: + ortiqcha, − kamomad. */
    val cashDifference: Long = 0,
    val expenses: Map<CashCategory, Long> = emptyMap(),
    val costKnown: Boolean = true,
    val checks: Int = 0,
) {
    val netSales get() = sales - returns
    val grossProfit get() = netSales - cogs
    val expensesTotal get() = expenses.values.sum()
    val netProfit get() = grossProfit + otherIncome + cashDifference - expensesTotal
}

/** Pul oqimi (davr uchun): kassaga kirgan va chiqqan pul, turlari bo'yicha. */
data class CashFlow(
    val inflow: Map<CashCategory, Long> = emptyMap(),
    val outflow: Map<CashCategory, Long> = emptyMap(),
) {
    val totalIn get() = inflow.values.sum()
    val totalOut get() = outflow.values.sum()
}

object Finance {
    /** Hisoblar qoldig'i (bekor qilinganlar hisobga olinmaydi). */
    fun balances(entries: List<CashEntryEntity>): Map<CashAccount, Long> =
        CashAccount.entries.associateWith { a -> entries.filter { it.account == a && !it.cancelled }.sumOf { it.signed } }

    fun profitLoss(sales: List<SaleEntity>, returns: List<ReturnEntity>, entries: List<CashEntryEntity>, from: Long, to: Long): ProfitLoss {
        val s = sales.filter { it.createdAt in from..to }
        val r = returns.filter { it.createdAt in from..to }
        val e = entries.filter { !it.cancelled && it.date in from..to && it.category.pnl }
        return ProfitLoss(
            sales = s.sumOf { it.total },
            returns = r.sumOf { it.amount },
            cogs = s.sumOf { it.costTotal } - r.sumOf { it.costAmount },
            otherIncome = e.filter { it.category == CashCategory.OTHER_INCOME }.sumOf { it.signed },
            cashDifference = e.filter { it.category == CashCategory.ADJUSTMENT }.sumOf { it.signed },
            expenses = e.filter { it.direction == CashDirection.OUT && it.category != CashCategory.ADJUSTMENT }
                .groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amount } },
            costKnown = s.all { it.costKnown },
            checks = s.size,
        )
    }

    /** O'tkazmalar (bir hisobdan boshqasiga) pul oqimiga kirmaydi. */
    fun cashFlow(entries: List<CashEntryEntity>, from: Long, to: Long, account: CashAccount? = null): CashFlow {
        val e = entries.filter { !it.cancelled && it.date in from..to && it.category != CashCategory.TRANSFER && (account == null || it.account == account) }
        fun group(d: CashDirection) = e.filter { it.direction == d }.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amount } }
        return CashFlow(group(CashDirection.IN), group(CashDirection.OUT))
    }
}
