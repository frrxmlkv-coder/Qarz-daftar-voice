package uz.qarzdaftar.pro.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.data.Ledger
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.design.BarPoint
import uz.qarzdaftar.pro.domain.model.CustomerSummary
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtState
import uz.qarzdaftar.pro.domain.model.DebtStatus
import javax.inject.Inject

enum class DashCard(val label: String) {
    RECEIVABLE("Mijozlardan olinadigan qarz"),
    PAYABLE("Boshqalarga to'lanadigan qarz"),
    OVERDUE("Muddati o'tgan qarzlar"),
    TODAY("Bugungi tushum va to'lovlar"),
    DUE_SOON("Yaqinlashayotgan to'lovlar"),
    WEEK_CHART("Kunlik qaytarilgan qarz (7 kun)"),
    MONTH_CHART("Qarzlar dinamikasi (6 oy)"),
    TOP("Eng katta qarzdorlar"),
    SALES("Bugungi savdo va foyda"),
    STOCK("Ombor qiymati"),
    CASH("Kassadagi pul"),
}

data class DashboardState(
    val loading: Boolean = true,
    /** Ombordagi tovarlar tannarxdagi qiymati. */
    val stockValue: Long = 0,
    /** Kam qolgan yoki tugagan mahsulotlar soni. */
    val lowStock: Int = 0,
    val productCount: Int = 0,
    val todaySales: Long = 0,
    val todayProfit: Long = 0,
    val todayChecks: Int = 0,
    val cashBalance: Long = 0,
    val cardBalance: Long = 0,
    val hasCash: Boolean = false,
    /** Oxirgi zaxira nusxadan beri kunlar; null – hech qachon olinmagan. */
    val backupAgeDays: Long? = null,
    val shopName: String = "",
    val receivable: Long = 0,
    val payable: Long = 0,
    val receivableCount: Int = 0,
    val payableCount: Int = 0,
    val overdueSum: Long = 0,
    val overdueCount: Int = 0,
    val todayCollected: Long = 0,
    val todayPaidOut: Long = 0,
    val todayGiven: Long = 0,
    val dueSoon: List<DebtState> = emptyList(),
    val week: List<BarPoint> = emptyList(),
    val monthGiven: List<BarPoint> = emptyList(),
    val monthCollected: List<BarPoint> = emptyList(),
    val top: List<CustomerSummary> = emptyList(),
    val hidden: Set<String> = emptySet(),

    val isEmpty: Boolean = true,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    debts: DebtRepository,
    private val settings: SettingsRepository,
    commerce: uz.qarzdaftar.pro.data.CommerceRepository,
    finance: uz.qarzdaftar.pro.database.FinanceDao,
) : ViewModel() {

    val state: StateFlow<DashboardState> = combine(debts.ledger, settings.settings, commerce.products, commerce.saleSummaries, finance.observeEntries()) { l, s, products, sales, cash ->
        val balances = uz.qarzdaftar.pro.domain.Finance.balances(cash)
        val active = products.filter { !it.product.archived }
        val today = Dates.today()
        val todays = sales.filter { Dates.toLocalDate(it.sale.createdAt) == today }
        build(l).copy(
            shopName = s.shopName, hidden = s.dashboardHidden, loading = false,
            stockValue = active.sumOf { it.stockValue }, productCount = active.size,
            lowStock = active.count { it.lowStock || it.product.stockMilli <= 0 },
            todaySales = todays.sumOf { it.netTotal }, todayProfit = todays.sumOf { it.profit }, todayChecks = todays.size,
            cashBalance = balances[uz.qarzdaftar.pro.domain.model.CashAccount.CASH] ?: 0,
            cardBalance = balances[uz.qarzdaftar.pro.domain.model.CashAccount.CARD] ?: 0,
            hasCash = cash.isNotEmpty(),
            backupAgeDays = s.lastBackupAt.takeIf { it > 0 }?.let { (Dates.now() - it) / 86_400_000L },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardState())

    fun setHidden(hidden: Set<String>) = viewModelScope.launch { settings.setDashboardHidden(hidden) }

    private fun build(l: Ledger): DashboardState {
        val today = Dates.today()
        val open = l.debts.filter { it.isOpen }
        val given = open.filter { it.debt.direction == DebtDirection.GIVEN }
        val taken = open.filter { it.debt.direction == DebtDirection.TAKEN }
        val overdue = open.filter { it.status == DebtStatus.OVERDUE && it.debt.direction == DebtDirection.GIVEN }

        val activePayments = l.payments.filter { !it.reversed && l.debtById[it.debtId]?.cancelled == false }
        fun dirOf(debtId: Long) = l.debtById[debtId]?.direction
        val todayPays = activePayments.filter { Dates.toLocalDate(it.date) == today }

        val week = (6 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            BarPoint(
                Dates.shortWeekday(d),
                activePayments.filter { dirOf(it.debtId) == DebtDirection.GIVEN && Dates.toLocalDate(it.date) == d }.sumOf { it.amount },
            )
        }
        val months = (5 downTo 0).map { today.withDayOfMonth(1).minusMonths(it.toLong()) }
        val monthNames = listOf("Yan", "Fev", "Mar", "Apr", "May", "Iyn", "Iyl", "Avg", "Sen", "Okt", "Noy", "Dek")
        val validDebts = l.debts.filter { !it.debt.cancelled && it.debt.direction == DebtDirection.GIVEN }
        val monthGiven = months.map { m ->
            BarPoint(monthNames[m.monthValue - 1], validDebts.filter {
                val d = Dates.toLocalDate(it.debt.date); d.year == m.year && d.month == m.month
            }.sumOf { it.debt.principal })
        }
        val monthCollected = months.map { m ->
            BarPoint(monthNames[m.monthValue - 1], activePayments.filter {
                val d = Dates.toLocalDate(it.date); dirOf(it.debtId) == DebtDirection.GIVEN && d.year == m.year && d.month == m.month
            }.sumOf { it.amount })
        }

        return DashboardState(
            receivable = given.sumOf { it.remaining },
            payable = taken.sumOf { it.remaining },
            receivableCount = given.map { it.debt.customerId }.distinct().size,
            payableCount = taken.map { it.debt.customerId }.distinct().size,
            overdueSum = overdue.sumOf { it.remaining },
            overdueCount = overdue.size,
            todayCollected = todayPays.filter { dirOf(it.debtId) == DebtDirection.GIVEN }.sumOf { it.amount },
            todayPaidOut = todayPays.filter { dirOf(it.debtId) == DebtDirection.TAKEN }.sumOf { it.amount },
            todayGiven = l.debts.filter { !it.debt.cancelled && it.debt.direction == DebtDirection.GIVEN && Dates.toLocalDate(it.debt.date) == today }
                .sumOf { it.debt.principal },
            dueSoon = open.filter { it.nextDue != null && Dates.daysFromToday(it.nextDue) in 0..7 }
                .sortedBy { it.nextDue }.take(6),
            week = week,
            monthGiven = monthGiven,
            monthCollected = monthCollected,
            top = l.customers.filter { it.receivable > 0 }.sortedByDescending { it.receivable }.take(5),
            isEmpty = l.debts.isEmpty(),
        )
    }
}
