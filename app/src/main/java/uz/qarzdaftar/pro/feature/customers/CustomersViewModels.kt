package uz.qarzdaftar.pro.feature.customers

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
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.data.CustomerRepository
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.data.SmsDraft
import uz.qarzdaftar.pro.data.SmsRepository
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.database.CustomerGroupEntity
import uz.qarzdaftar.pro.domain.model.CustomerSummary
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtState
import uz.qarzdaftar.pro.domain.model.SmsType
import uz.qarzdaftar.pro.domain.usecase.ArchiveCustomerUseCase
import uz.qarzdaftar.pro.domain.usecase.DeleteCustomerUseCase
import uz.qarzdaftar.pro.domain.usecase.PayCustomerDebtsUseCase
import uz.qarzdaftar.pro.domain.usecase.RestoreCustomerUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveCustomerUseCase
import uz.qarzdaftar.pro.voice.VoiceParser
import javax.inject.Inject

enum class CustomerFilter(val label: String) { ALL("Hammasi"), DEBTORS("Qarzdorlar"), I_OWE("Men qarzdorman"), OVERDUE("Muddati o'tgan") }
enum class CustomerSort(val label: String) { DEBT("Qarz bo'yicha"), NAME("Ism bo'yicha"), RECENT("Oxirgi faollik") }

data class CustomersState(
    val items: List<CustomerSummary> = emptyList(),
    val groups: List<CustomerGroupEntity> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = true,
)

@HiltViewModel
class CustomersViewModel @Inject constructor(debts: DebtRepository, customers: CustomerRepository) : ViewModel() {
    val query = MutableStateFlow("")
    val filter = MutableStateFlow(CustomerFilter.ALL)
    val sort = MutableStateFlow(CustomerSort.DEBT)
    val group = MutableStateFlow<Long?>(null)

    private val params = combine(query, filter, sort, group) { q, f, s, g -> listOf<Any?>(q, f, s, g) }

    val state: StateFlow<CustomersState> = combine(debts.ledger, customers.groups(), params) { l, groups, p ->
        val q = p[0] as String
        val f = p[1] as CustomerFilter
        val s = p[2] as CustomerSort
        val g = p[3] as Long?
        val active = l.customers.filter { !it.customer.archived }
        val qk = VoiceParser.looseKey(q)
        val qDigits = q.filter { it.isDigit() }
        val filtered = active.filter { c ->
            (q.isBlank() || VoiceParser.looseKey(c.customer.name).contains(qk) ||
                (qDigits.length >= 3 && (c.customer.phone.filter { it.isDigit() }.contains(qDigits) || c.customer.phone2.filter { it.isDigit() }.contains(qDigits)))) &&
                (g == null || c.customer.groupId == g) &&
                when (f) {
                    CustomerFilter.ALL -> true
                    CustomerFilter.DEBTORS -> c.receivable > 0
                    CustomerFilter.I_OWE -> c.payable > 0
                    CustomerFilter.OVERDUE -> c.overdue
                }
        }
        val sorted = when (s) {
            CustomerSort.DEBT -> filtered.sortedWith(compareByDescending<CustomerSummary> { it.receivable }.thenByDescending { it.payable })
            CustomerSort.NAME -> filtered.sortedBy { it.customer.name.lowercase() }
            CustomerSort.RECENT -> filtered.sortedByDescending { it.lastActivity ?: it.customer.createdAt }
        }
        CustomersState(sorted, groups, active.size, loading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CustomersState())
}

data class CustomerDetailState(
    val summary: CustomerSummary? = null,
    val debts: List<DebtState> = emptyList(),
    val groupName: String? = null,
    val loading: Boolean = true,
)

@HiltViewModel
class CustomerDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val debtRepo: DebtRepository,
    customers: CustomerRepository,
    private val settings: SettingsRepository,
    private val sms: SmsRepository,
    private val archive: ArchiveCustomerUseCase,
    private val delete: DeleteCustomerUseCase,
    private val pay: PayCustomerDebtsUseCase,
    audit: AuditLogger,
    commerce: uz.qarzdaftar.pro.data.CommerceRepository,
) : ViewModel() {
    val id: Long = checkNotNull(handle.get<Long>("id"))

    /** Mijozning POS xaridlari (yangisidan). */
    val purchases: StateFlow<List<uz.qarzdaftar.pro.data.SaleSummary>> = commerce.saleSummaries
        .map { list -> list.filter { it.sale.customerId == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val state: StateFlow<CustomerDetailState> = combine(debtRepo.ledger, customers.groups()) { l, groups ->
        val s = l.customers.firstOrNull { it.customer.id == id }
        CustomerDetailState(
            summary = s,
            debts = l.debts.filter { it.debt.customerId == id }.sortedWith(compareBy<DebtState> { !it.isOpen }.thenByDescending { it.debt.date }),
            groupName = s?.customer?.groupId?.let { gid -> groups.firstOrNull { it.id == gid }?.name },
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CustomerDetailState())

    val history = audit.forEntity(AuditLogger.CUSTOMER, id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()
    private val _sms = MutableStateFlow<SmsDraft?>(null)
    val smsDraft: StateFlow<SmsDraft?> = _sms
    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted

    fun setArchived(v: Boolean) = viewModelScope.launch {
        archive(id, v).onSuccess { _events.emit(if (v) "Arxivlandi" else "Arxivdan chiqarildi") }.onFailure { _events.emit(it.message ?: "Xatolik") }
    }

    fun deleteCustomer() = viewModelScope.launch {
        delete(id).onSuccess { _events.emit("Mijoz o'chirildi (Arxiv bo'limidan tiklash mumkin)"); _deleted.value = true }
            .onFailure { _events.emit(it.message ?: "Xatolik") }
    }

    /** Mijozning ochiq qarzlariga to'lov (eskisidan boshlab). */
    fun receivePayment(
        direction: DebtDirection, amount: Long, date: Long, note: String, requestId: String,
        account: uz.qarzdaftar.pro.domain.model.CashAccount = uz.qarzdaftar.pro.domain.model.CashAccount.CASH, onDone: () -> Unit,
    ) =
        viewModelScope.launch {
            pay(id, direction, amount, date, note, requestId, account = account).onSuccess {
                _events.emit("To'lov saqlandi. Qoldiq: ${uz.qarzdaftar.pro.core.Money.format(it.remainingAfter)}")
                onDone()
                val s = state.value.summary
                if (s != null && direction == DebtDirection.GIVEN) prepareSms(if (it.remainingAfter <= 0) SmsType.DEBT_CLOSED else SmsType.PAYMENT_RECEIVED, amount, auto = true)
            }.onFailure { _events.emit(it.message ?: "Xatolik") }
        }

    fun prepareSms(type: SmsType, amount: Long? = null, auto: Boolean = false) = viewModelScope.launch {
        val s = state.value.summary ?: return@launch
        val c = s.customer
        if (c.phone.isBlank()) { if (!auto) _events.emit("Mijozning telefon raqami kiritilmagan"); return@launch }
        if (auto && !c.smsEnabled) return@launch
        val open = state.value.debts.filter { it.isOpen && it.debt.direction == DebtDirection.GIVEN }
        val due = open.mapNotNull { it.nextDue }.minOrNull()
        _sms.value = sms.prepare(
            type, c.id, null, c.phone, c.name, amount ?: s.receivable, s.receivable, due, settings.current().shopName,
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

    /** Akt-sverka (PDF yoki Excel) – mijozga yuborish uchun. */
    fun exportStatement(format: uz.qarzdaftar.pro.feature.reports.ExportFormat) = viewModelScope.launch {
        runCatching {
            val l = debtRepo.ledger.first()
            uz.qarzdaftar.pro.feature.reports.ReportExporter.export(
                appContext, uz.qarzdaftar.pro.domain.Reports.statement(l, id, settings.current().shopName), format,
            )
        }.onFailure { _events.emit("Akt-sverka yaratilmadi: ${it.message}") }
    }
}

data class CustomerForm(
    val id: Long = 0,
    val name: String = "",
    val phone: String = "",
    val phone2: String = "",
    val address: String = "",
    val note: String = "",
    val groupName: String = "",
    val smsEnabled: Boolean = true,
    val archived: Boolean = false,
    val createdAt: Long = 0,
)

@HiltViewModel
class CustomerEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val customers: CustomerRepository,
    private val save: SaveCustomerUseCase,
) : ViewModel() {
    private val id: Long = handle.get<Long>("id") ?: 0L
    val form = MutableStateFlow(CustomerForm())
    val groups = customers.groups().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val error = MutableStateFlow<String?>(null)
    val saving = MutableStateFlow(false)
    val isNew get() = id == 0L

    init {
        if (id != 0L) viewModelScope.launch {
            val c = customers.get(id) ?: return@launch
            val gName = c.groupId?.let { gid -> customers.groups().first().firstOrNull { it.id == gid }?.name }.orEmpty()
            form.value = CustomerForm(c.id, c.name, c.phone, c.phone2, c.address, c.note, gName, c.smsEnabled, c.archived, c.createdAt)
        }
    }

    fun update(f: (CustomerForm) -> CustomerForm) { form.value = f(form.value); error.value = null }

    fun save(onSaved: (Long) -> Unit) {
        if (saving.value) return
        saving.value = true
        viewModelScope.launch {
            val f = form.value
            val groupId = customers.groupIdFor(f.groupName)
            save(
                CustomerEntity(
                    id = f.id, name = f.name, phone = f.phone, phone2 = f.phone2, address = f.address, note = f.note,
                    groupId = groupId, smsEnabled = f.smsEnabled, archived = f.archived,
                    createdAt = if (f.createdAt == 0L) Dates.now() else f.createdAt,
                )
            ).onSuccess { onSaved(it) }.onFailure { error.value = it.message }
            saving.value = false
        }
    }
}

@HiltViewModel
class ArchiveViewModel @Inject constructor(
    debts: DebtRepository,
    customers: CustomerRepository,
    private val archive: ArchiveCustomerUseCase,
    private val restore: RestoreCustomerUseCase,
) : ViewModel() {
    val archived = debts.ledger.map { l -> l.customers.filter { it.customer.archived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val deleted = customers.observeDeleted().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun unarchive(id: Long) = viewModelScope.launch { archive(id, false) }
    fun restoreDeleted(id: Long) = viewModelScope.launch { restore(id) }
}

/** Yangi to'lov oynasi uchun idempotentlik kaliti. */
fun freshRequest() = newRequestId()
