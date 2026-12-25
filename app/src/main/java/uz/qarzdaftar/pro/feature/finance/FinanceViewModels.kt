package uz.qarzdaftar.pro.feature.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.database.CashEntryEntity
import uz.qarzdaftar.pro.database.FinanceDao
import uz.qarzdaftar.pro.database.SalesDao
import uz.qarzdaftar.pro.domain.CashFlow
import uz.qarzdaftar.pro.domain.Finance
import uz.qarzdaftar.pro.domain.ProfitLoss
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import uz.qarzdaftar.pro.domain.usecase.AddCashEntryUseCase
import uz.qarzdaftar.pro.domain.usecase.CancelCashEntryUseCase
import uz.qarzdaftar.pro.domain.usecase.CashCountUseCase
import uz.qarzdaftar.pro.domain.usecase.TransferCashUseCase
import uz.qarzdaftar.pro.feature.sales.Period
import javax.inject.Inject

/** Davr chegaralari (millis), mahalliy vaqt bo'yicha. */
fun Period.range(): LongRange {
    val today = Dates.today()
    val end = Dates.endOfDay(today)
    return when (this) {
        Period.TODAY -> Dates.startOfDay(today)..end
        Period.YESTERDAY -> Dates.startOfDay(today.minusDays(1))..Dates.endOfDay(today.minusDays(1))
        Period.WEEK -> Dates.startOfDay(today.minusDays(6))..end
        Period.MONTH -> Dates.startOfDay(today.minusDays(29))..end
        Period.ALL -> 0L..Long.MAX_VALUE
    }
}

data class FinanceState(
    val balances: Map<CashAccount, Long> = emptyMap(),
    val entries: List<CashEntryEntity> = emptyList(),
    val flow: CashFlow = CashFlow(),
    val hasAny: Boolean = true,
) {
    val total get() = balances.values.sum()
}

@HiltViewModel
class FinanceViewModel @Inject constructor(
    dao: FinanceDao,
    private val addEntry: AddCashEntryUseCase,
    private val transferUc: TransferCashUseCase,
    private val countUc: CashCountUseCase,
    private val cancelUc: CancelCashEntryUseCase,
) : ViewModel() {
    val period = MutableStateFlow(Period.TODAY)
    val account = MutableStateFlow<CashAccount?>(null)

    val state: StateFlow<FinanceState> = combine(dao.observeEntries(), period, account) { all, p, a ->
        val r = p.range()
        FinanceState(
            balances = Finance.balances(all),
            entries = all.filter { it.date in r && (a == null || it.account == a) },
            flow = Finance.cashFlow(all, r.first, r.last, a),
            hasAny = all.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FinanceState())

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private fun report(r: Result<*>, ok: String) = viewModelScope.launch {
        r.onSuccess { _events.emit(ok) }.onFailure { _events.emit(it.message ?: "Xatolik") }
    }

    fun add(account: CashAccount, dir: CashDirection, cat: CashCategory, amount: Long, date: Long, note: String, requestId: String) =
        viewModelScope.launch { report(addEntry(account, dir, cat, amount, date, note, requestId), "Saqlandi") }

    fun transfer(from: CashAccount, to: CashAccount, amount: Long, date: Long, note: String, requestId: String) =
        viewModelScope.launch { report(transferUc(from, to, amount, date, note, requestId), "O'tkazildi") }

    fun count(account: CashAccount, counted: Long, note: String, requestId: String) = viewModelScope.launch {
        countUc(account, counted, note, requestId)
            .onSuccess { d ->
                _events.emit(
                    when {
                        d == 0L -> "Farq yo'q — kassa to'g'ri"
                        d > 0 -> "Ortiqcha ${Money.format(d)} yozildi"
                        else -> "Kamomad ${Money.format(-d)} yozildi"
                    }
                )
            }
            .onFailure { _events.emit(it.message ?: "Xatolik") }
    }

    fun cancel(id: Long, reason: String) = viewModelScope.launch { report(cancelUc(id, reason), "Bekor qilindi") }
}

@HiltViewModel
class ProfitLossViewModel @Inject constructor(sales: SalesDao, finance: FinanceDao) : ViewModel() {
    val period = MutableStateFlow(Period.MONTH)
    val state: StateFlow<ProfitLoss> = combine(sales.observeSales(), sales.observeReturns(), finance.observeEntries(), period) { s, r, e, p ->
        val range = p.range()
        Finance.profitLoss(s, r, e, range.first, range.last)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfitLoss())
}

/** Bosh sahifa uchun: hisoblar qoldig'i. */
fun FinanceDao.balancesFlow() = observeEntries().map { Finance.balances(it) }
