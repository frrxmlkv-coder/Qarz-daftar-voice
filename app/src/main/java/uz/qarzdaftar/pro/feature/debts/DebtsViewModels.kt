package uz.qarzdaftar.pro.feature.debts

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
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.data.CustomerRepository
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.data.SmsDraft
import uz.qarzdaftar.pro.data.SmsRepository
import uz.qarzdaftar.pro.database.AuditLogEntity
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.domain.DebtCalculator
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtState
import uz.qarzdaftar.pro.domain.model.DebtStatus
import uz.qarzdaftar.pro.domain.model.InterestType
import uz.qarzdaftar.pro.domain.model.SmsType
import uz.qarzdaftar.pro.domain.usecase.AddPaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.CancelDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.NewDebt
import uz.qarzdaftar.pro.domain.usecase.ReversePaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveCustomerUseCase
import uz.qarzdaftar.pro.domain.usecase.UpdateDebtTermsUseCase
import uz.qarzdaftar.pro.voice.VoiceParser
import javax.inject.Inject

enum class StatusFilter(val label: String, val statuses: Set<DebtStatus>) {
    OPEN("Ochiq", setOf(DebtStatus.NEW, DebtStatus.ACTIVE, DebtStatus.PARTIAL, DebtStatus.DUE_SOON, DebtStatus.OVERDUE)),
    OVERDUE("Muddati o'tgan", setOf(DebtStatus.OVERDUE)),
    DUE_SOON("Muddati yaqin", setOf(DebtStatus.DUE_SOON)),
    PARTIAL("Qisman to'langan", setOf(DebtStatus.PARTIAL)),
    CLOSED("Yopilgan", setOf(DebtStatus.CLOSED)),
    CANCELLED("Bekor qilingan", setOf(DebtStatus.CANCELLED)),
    ALL("Hammasi", DebtStatus.entries.toSet()),
}

data class DebtsState(val items: List<DebtState> = emptyList(), val totalRemaining: Long = 0, val loading: Boolean = true)

@HiltViewModel
class DebtsViewModel @Inject constructor(handle: SavedStateHandle, debts: DebtRepository) : ViewModel() {
    private val initial = handle.get<String>("filter").orEmpty()
    val direction = MutableStateFlow(if (initial == "TAKEN") DebtDirection.TAKEN else DebtDirection.GIVEN)
    val status = MutableStateFlow(if (initial == "OVERDUE") StatusFilter.OVERDUE else StatusFilter.OPEN)
    val query = MutableStateFlow("")

    val state: StateFlow<DebtsState> = combine(debts.ledger, direction, status, query) { l, dir, st, q ->
        val k = VoiceParser.looseKey(q)
        val list = l.debts.filter {
            it.debt.direction == dir && it.status in st.statuses && (q.isBlank() || VoiceParser.looseKey(it.customerName).contains(k))
        }.sortedWith(
            compareBy<DebtState> { if (it.status == DebtStatus.OVERDUE) 0 else 1 }
                .thenBy { it.nextDue ?: Long.MAX_VALUE }.thenByDescending { it.debt.date }
        )
        DebtsState(list, list.sumOf { it.remaining }, loading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DebtsState())
}

data class NewDebtForm(
    val customerId: Long? = null,
    val customerName: String = "",
    val direction: DebtDirection = DebtDirection.GIVEN,
    val amountText: String = "",
    val date: Long = Dates.now(),
    val dueDate: Long? = null,
    val note: String = "",
    val interestType: InterestType = InterestType.NONE,
    val rateText: String = "",
    /** Bo'lib to'lash */
    val split: Boolean = false,
    val splitCount: String = "3",
    val firstDue: Long? = null,
) {
    /** Bo'laklar rejasi (muddat, summa) yoki null. */
    fun plan(): List<Pair<Long, Long>>? {
        if (!split) return null
        val amount = Money.parse(amountText) ?: return null
        val n = splitCount.toIntOrNull()?.takeIf { it in 2..60 } ?: return null
        val first = Dates.toLocalDate(firstDue ?: (Dates.startOfDay(Dates.toLocalDate(date).plusMonths(1)) + 12 * 3600_000L))
        return DebtCalculator.planEqual(amount, n, first).map { (d, a) -> Dates.startOfDay(d) + 12 * 3600_000L to a }
    }
}

@HiltViewModel
class NewDebtViewModel @Inject constructor(
    handle: SavedStateHandle,
    debts: DebtRepository,
    private val customers: CustomerRepository,
    private val createDebt: CreateDebtUseCase,
    private val saveCustomer: SaveCustomerUseCase,
) : ViewModel() {
    private val requestId = newRequestId()
    val form = MutableStateFlow(
        NewDebtForm(
            direction = if (handle.get<String>("direction") == "TAKEN") DebtDirection.TAKEN else DebtDirection.GIVEN,
            amountText = (handle.get<Long>("amount") ?: 0L).let { if (it > 0) Money.format(it, false) else "" },
        )
    )
    val customerList = debts.ledger.map { l -> l.customers.filter { !it.customer.archived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val error = MutableStateFlow<String?>(null)
    val saving = MutableStateFlow(false)

    init {
        val cid = handle.get<Long>("customerId") ?: 0L
        if (cid > 0) viewModelScope.launch {
            customers.get(cid)?.let { c -> form.value = form.value.copy(customerId = c.id, customerName = c.name) }
        }
    }

    fun update(f: (NewDebtForm) -> NewDebtForm) { form.value = f(form.value); error.value = null }

    fun save(onSaved: (Long) -> Unit) {
        if (saving.value) return
        val f = form.value
        val amount = Money.parse(f.amountText)
        val rate = if (f.interestType == InterestType.NONE) 0L else DebtCalculator.parseRateBp(f.rateText)
        when {
            f.customerName.isBlank() -> { error.value = "Mijozni tanlang yoki ismini yozing"; return }
            amount == null || amount <= 0 -> { error.value = "Summani kiriting"; return }
            rate == null -> { error.value = "Foiz stavkasi noto'g'ri"; return }
            f.split && f.plan() == null -> { error.value = "Bo'laklar soni 2 dan 60 gacha bo'lsin"; return }
        }
        saving.value = true
        viewModelScope.launch {
            runCatching {
                val customerId = f.customerId
                    ?: customerList.value.firstOrNull { VoiceParser.looseKey(it.customer.name) == VoiceParser.looseKey(f.customerName) }?.customer?.id
                    ?: saveCustomer(CustomerEntity(name = f.customerName)).getOrThrow()
                createDebt(
                    NewDebt(
                        customerId = customerId, direction = f.direction, principal = amount!!, date = f.date, dueDate = f.dueDate,
                        note = f.note, interestType = f.interestType, interestRateBp = rate!!, requestId = requestId,
                        installments = f.plan().orEmpty(),
                    )
                ).getOrThrow()
            }.onSuccess(onSaved).onFailure { error.value = it.message }
            saving.value = false
        }
    }
}

@HiltViewModel
class DebtDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    debts: DebtRepository,
    audit: AuditLogger,
    private val customers: CustomerRepository,
    private val settings: SettingsRepository,
    private val sms: SmsRepository,
    private val addPayment: AddPaymentUseCase,
    private val reverse: ReversePaymentUseCase,
    private val cancel: CancelDebtUseCase,
    private val updateTerms: UpdateDebtTermsUseCase,
) : ViewModel() {
    val id: Long = checkNotNull(handle.get<Long>("id"))
    val justCreated: Boolean = handle.get<Boolean>("new") ?: false

    val state: StateFlow<DebtState?> = debts.ledger.map { l -> l.debts.firstOrNull { it.debt.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val history: StateFlow<List<AuditLogEntity>> = combine(
        audit.forEntity(AuditLogger.DEBT, id), audit.recent(),
    ) { own, recent ->
        // to'lovlar alohida yozuvda – ularni ham shu qarz tarixiga qo'shamiz
        val payIds = state.value?.payments?.map { it.id }?.toSet().orEmpty()
        (own + recent.filter { it.entityType == AuditLogger.PAYMENT && it.entityId in payIds }).distinctBy { it.id }.sortedByDescending { it.createdAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()
    private val _sms = MutableStateFlow<SmsDraft?>(null)
    val smsDraft: StateFlow<SmsDraft?> = _sms

    fun pay(amount: Long, date: Long, note: String, requestId: String, account: uz.qarzdaftar.pro.domain.model.CashAccount = uz.qarzdaftar.pro.domain.model.CashAccount.CASH) = viewModelScope.launch {
        addPayment(id, amount, date, note, requestId, account = account).onSuccess { r ->
            _events.emit(if (r.closed) "Qarz to'liq yopildi" else "To'lov saqlandi. Qoldiq: ${Money.format(r.remainingAfter)}")
            val st = state.value
            if (st != null && st.debt.direction == DebtDirection.GIVEN) {
                prepareSms(if (r.closed) SmsType.DEBT_CLOSED else SmsType.PAYMENT_RECEIVED, amount, r.remainingAfter, auto = true)
            }
        }.onFailure { _events.emit(it.message ?: "Xatolik") }
    }

    fun reversePayment(paymentId: Long, reason: String) = viewModelScope.launch {
        reverse(paymentId, reason).onSuccess { _events.emit("To'lov bekor qilindi") }.onFailure { _events.emit(it.message ?: "Xatolik") }
    }

    fun cancelDebt(reason: String) = viewModelScope.launch {
        cancel(id, reason).onSuccess { _events.emit("Qarz bekor qilindi") }.onFailure { _events.emit(it.message ?: "Xatolik") }
    }

    fun editTerms(due: Long?, note: String) = viewModelScope.launch {
        updateTerms(id, due, note).onSuccess { _events.emit("Saqlandi") }.onFailure { _events.emit(it.message ?: "Xatolik") }
    }

    fun prepareSms(type: SmsType, amount: Long? = null, remaining: Long? = null, auto: Boolean = false) = viewModelScope.launch {
        val st = state.value ?: state.first { it != null }!!
        val c = customers.get(st.debt.customerId) ?: return@launch
        if (c.phone.isBlank()) { if (!auto) _events.emit("Mijozning telefon raqami kiritilmagan"); return@launch }
        if (auto && !c.smsEnabled) return@launch
        _sms.value = sms.prepare(
            type, c.id, st.debt.id, c.phone, c.name, amount ?: st.debt.principal, remaining ?: st.remaining,
            st.nextDue ?: st.debt.dueDate, settings.current().shopName,
        )
    }

    fun smsSent(body: String) = viewModelScope.launch {
        _sms.value?.let { sms.logSent(it, body) }
        _sms.value = null
    }

    fun smsSendDirect(body: String) = viewModelScope.launch {
        val d = _sms.value ?: return@launch
        _sms.value = null
        sms.sendDirect(d, body)
            .onSuccess { parts -> _events.emit("SMS yuborildi" + if (parts > 1) " ($parts qism)" else "") }
            .onFailure { _events.emit("SMS yuborilmadi: ${it.message}") }
    }

    fun dismissSms() { _sms.value = null }
}
