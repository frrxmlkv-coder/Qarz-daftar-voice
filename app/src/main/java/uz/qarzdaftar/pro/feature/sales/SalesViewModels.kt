package uz.qarzdaftar.pro.feature.sales

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.data.CommerceRepository
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.data.ProductRow
import uz.qarzdaftar.pro.data.SaleSummary
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.domain.SaleMath
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.model.RefundMode
import uz.qarzdaftar.pro.domain.usecase.CartLine
import uz.qarzdaftar.pro.domain.usecase.CreateSaleUseCase
import uz.qarzdaftar.pro.domain.usecase.NewSale
import uz.qarzdaftar.pro.domain.usecase.ReturnSaleItemUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveCustomerUseCase
import uz.qarzdaftar.pro.voice.VoiceParser
import javax.inject.Inject

enum class PayMode(val label: String) { CASH("Naqd"), CARD("Karta"), DEBT("Nasiya"), MIXED("Aralash") }

data class Checkout(
    val discountText: String = "",
    val mode: PayMode = PayMode.CASH,
    val cashText: String = "",
    val cardText: String = "",
    val customerId: Long? = null,
    val customerName: String = "",
    val dueDate: Long? = null,
    val note: String = "",
    val attachCustomer: Boolean = false,
)

data class PayBreakdown(val subtotal: Long, val discount: Long, val total: Long, val cash: Long, val card: Long, val debt: Long, val error: String?)

@HiltViewModel
class PosViewModel @Inject constructor(
    commerce: CommerceRepository,
    debts: DebtRepository,
    private val repo: CommerceRepository,
    private val createSale: CreateSaleUseCase,
    private val saveCustomer: SaveCustomerUseCase,
) : ViewModel() {
    val query = MutableStateFlow("")
    val cart = MutableStateFlow<List<CartLine>>(emptyList())
    val checkout = MutableStateFlow(Checkout())
    val saving = MutableStateFlow(false)
    private var requestId = newRequestId()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()
    private val _done = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val done = _done.asSharedFlow()

    val products: StateFlow<List<ProductRow>> = combine(commerce.products, query) { list, q ->
        val k = VoiceParser.looseKey(q)
        list.filter { !it.product.archived && (q.isBlank() || VoiceParser.looseKey(it.product.name).contains(k) || it.product.barcode == q.trim()) }
            .sortedBy { it.product.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customers = debts.ledger.map { l -> l.customers.filter { !it.customer.archived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val breakdown: StateFlow<PayBreakdown> = combine(cart, checkout) { c, co -> compute(c, co) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PayBreakdown(0, 0, 0, 0, 0, 0, null))

    private fun compute(lines: List<CartLine>, co: Checkout): PayBreakdown {
        val subtotal = lines.sumOf { it.total }
        val discount = (Money.parse(co.discountText) ?: 0L)
        if (discount > subtotal) return PayBreakdown(subtotal, discount, 0, 0, 0, 0, "Chegirma jami summadan katta")
        val total = subtotal - discount
        return when (co.mode) {
            PayMode.CASH -> PayBreakdown(subtotal, discount, total, total, 0, 0, null)
            PayMode.CARD -> PayBreakdown(subtotal, discount, total, 0, total, 0, null)
            PayMode.DEBT -> PayBreakdown(subtotal, discount, total, 0, 0, total, null)
            PayMode.MIXED -> {
                val cash = Money.parse(co.cashText) ?: 0L
                val card = Money.parse(co.cardText) ?: 0L
                if (cash + card > total) PayBreakdown(subtotal, discount, total, cash, card, 0, "Naqd va karta jami summadan ko'p")
                else PayBreakdown(subtotal, discount, total, cash, card, total - cash - card, null)
            }
        }
    }

    fun add(p: ProductEntity, qtyMilli: Long = SaleMath.MILLI) {
        val list = cart.value.toMutableList()
        val i = list.indexOfFirst { it.productId == p.id && it.price == p.salePrice }
        if (i >= 0) list[i] = list[i].copy(qtyMilli = list[i].qtyMilli + qtyMilli)
        else list += CartLine(p.id, p.name, p.unit, qtyMilli, p.salePrice, p.costPrice)
        cart.value = list
    }

    fun addFree(name: String, price: Long, qtyMilli: Long) {
        if (name.isBlank() || price <= 0 || qtyMilli <= 0) return
        cart.value = cart.value + CartLine(null, name.trim(), ProductUnit.DONA, qtyMilli, price, 0)
    }

    fun setQty(index: Int, qtyMilli: Long) {
        val list = cart.value.toMutableList()
        if (index !in list.indices) return
        if (qtyMilli <= 0) list.removeAt(index) else list[index] = list[index].copy(qtyMilli = qtyMilli)
        cart.value = list
    }

    fun step(index: Int, delta: Int) {
        val l = cart.value.getOrNull(index) ?: return
        val step = if (l.unit.fractional) 100L else SaleMath.MILLI
        setQty(index, l.qtyMilli + delta * step)
    }

    fun setPrice(index: Int, price: Long) {
        val list = cart.value.toMutableList()
        if (index !in list.indices || price < 0) return
        list[index] = list[index].copy(price = price)
        cart.value = list
    }

    fun remove(index: Int) = setQty(index, 0)
    fun clear() { cart.value = emptyList(); checkout.value = Checkout(); requestId = newRequestId() }
    fun updateCheckout(f: (Checkout) -> Checkout) { checkout.value = f(checkout.value) }

    fun onBarcode(code: String, onUnknown: (String) -> Unit) = viewModelScope.launch {
        val p = repo.productByBarcode(code)
        if (p != null) { add(p); _events.emit("${p.name} qo'shildi") } else onUnknown(code)
    }

    fun submit() {
        if (saving.value) return
        val b = breakdown.value
        val co = checkout.value
        if (cart.value.isEmpty()) { _events.tryEmit("Savatcha bo'sh"); return }
        if (b.error != null) { _events.tryEmit(b.error); return }
        if (b.debt > 0 && co.customerName.isBlank()) { _events.tryEmit("Nasiya uchun mijozni tanlang"); return }
        saving.value = true
        viewModelScope.launch {
            runCatching {
                val customerId = when {
                    co.customerId != null -> co.customerId
                    co.customerName.isNotBlank() -> customers.value.firstOrNull { VoiceParser.looseKey(it.customer.name) == VoiceParser.looseKey(co.customerName) }?.customer?.id
                        ?: saveCustomer(CustomerEntity(name = co.customerName)).getOrThrow()
                    else -> null
                }
                createSale(
                    NewSale(
                        lines = cart.value, discount = b.discount, customerId = customerId, paidCash = b.cash, paidCard = b.card,
                        debtAmount = b.debt, dueDate = co.dueDate, note = co.note, requestId = requestId,
                    )
                ).getOrThrow()
            }.onSuccess { id -> clear(); _done.emit(id) }
                .onFailure { _events.emit(it.message ?: "Xatolik") }
            saving.value = false
        }
    }
}

enum class Period(val label: String) { TODAY("Bugun"), YESTERDAY("Kecha"), WEEK("7 kun"), MONTH("30 kun"), ALL("Hammasi") }

data class SalesStats(
    val count: Int = 0, val net: Long = 0, val profit: Long = 0, val profitKnown: Boolean = true,
    val cash: Long = 0, val card: Long = 0, val debt: Long = 0, val returns: Long = 0,
)

@HiltViewModel
class SalesHistoryViewModel @Inject constructor(commerce: CommerceRepository) : ViewModel() {
    val period = MutableStateFlow(Period.TODAY)
    private val filtered = combine(commerce.saleSummaries, period) { list, p ->
        val today = Dates.today()
        list.filter { s ->
            val d = Dates.toLocalDate(s.sale.createdAt)
            when (p) {
                Period.TODAY -> d == today
                Period.YESTERDAY -> d == today.minusDays(1)
                Period.WEEK -> !d.isBefore(today.minusDays(6))
                Period.MONTH -> !d.isBefore(today.minusDays(29))
                Period.ALL -> true
            }
        }
    }
    val sales: StateFlow<List<SaleSummary>> = filtered.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val stats: StateFlow<SalesStats> = filtered.map { stats(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SalesStats())

    companion object {
        fun stats(list: List<SaleSummary>) = SalesStats(
            count = list.size,
            net = list.sumOf { it.netTotal },
            profit = list.sumOf { it.profit },
            profitKnown = list.all { it.sale.costKnown },
            cash = list.sumOf { it.sale.paidCash },
            card = list.sumOf { it.sale.paidCard },
            debt = list.sumOf { it.sale.debtAmount },
            returns = list.sumOf { it.returnedAmount },
        )
    }
}

@HiltViewModel
class SaleDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    commerce: CommerceRepository,
    private val settings: SettingsRepository,
    private val returnItem: ReturnSaleItemUseCase,
    private val sms: uz.qarzdaftar.pro.data.SmsRepository,
    private val debts: uz.qarzdaftar.pro.data.DebtRepository,
    private val customers: uz.qarzdaftar.pro.data.CustomerRepository,
) : ViewModel() {
    val id: Long = checkNotNull(handle.get<Long>("id"))
    val justCreated: Boolean = handle.get<Boolean>("new") ?: false
    private val _sms = MutableStateFlow<uz.qarzdaftar.pro.data.SmsDraft?>(null)
    val smsDraft: StateFlow<uz.qarzdaftar.pro.data.SmsDraft?> = _sms
    private var autoOffered = false

    /**
     * Nasiya savdo haqida SMS: xarid summasi, mijozning umumiy qarzi va muddat.
     * [auto] – yangi savdodan keyin: telefon bo'lmasa yoki mijoz SMSni o'chirgan bo'lsa jim o'tadi.
     */
    fun prepareSms(auto: Boolean = false) = viewModelScope.launch {
        if (auto) { if (autoOffered) return@launch; autoOffered = true }
        val s = summary.value ?: summary.first { it != null }!!
        val cid = s.sale.customerId ?: run { if (!auto) _events.emit("Bu savdoda mijoz yo'q"); return@launch }
        val c = customers.get(cid) ?: return@launch
        if (c.phone.isBlank()) { if (!auto) _events.emit("Mijozning telefon raqami kiritilmagan"); return@launch }
        if (auto && (!c.smsEnabled || s.sale.debtAmount <= 0)) return@launch
        val l = debts.ledger.first()
        val receivable = l.customers.firstOrNull { it.customer.id == cid }?.receivable ?: 0
        val due = s.sale.debtId?.let { did -> l.debts.firstOrNull { it.debt.id == did } }?.let { it.nextDue ?: it.debt.dueDate }
        _sms.value = sms.prepare(
            uz.qarzdaftar.pro.domain.model.SmsType.SALE_DEBT, cid, s.sale.debtId, c.phone, c.name,
            if (s.sale.debtAmount > 0) s.sale.debtAmount else s.netTotal, receivable, due, settings.current().shopName,
        )
    }

    fun smsSent(body: String) = viewModelScope.launch { _sms.value?.let { sms.logSent(it, body) }; _sms.value = null }
    fun smsSendDirect(body: String) = viewModelScope.launch {
        val d = _sms.value ?: return@launch
        _sms.value = null
        sms.sendDirect(d, body)
            .onSuccess { parts -> _events.emit("SMS yuborildi" + if (parts > 1) " ($parts qism)" else "") }
            .onFailure { _events.emit("SMS yuborilmadi: ${it.message}") }
    }
    fun dismissSms() { _sms.value = null }
    val summary: StateFlow<SaleSummary?> = commerce.saleSummaries.map { l -> l.firstOrNull { it.sale.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val shopName = settings.settings.map { it.shopName }.stateIn(viewModelScope, SharingStarted.Eagerly, "")
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun doReturn(itemId: Long, qtyMilli: Long, mode: RefundMode, note: String, requestId: String) = viewModelScope.launch {
        returnItem(itemId, qtyMilli, mode, note, requestId)
            .onSuccess { _events.emit("Qaytarildi: ${Money.format(it)} — ${mode.label}") }
            .onFailure { _events.emit(it.message ?: "Xatolik") }
    }
}

