package uz.qarzdaftar.voice.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.voice.data.AppDatabase
import uz.qarzdaftar.voice.data.Customer
import uz.qarzdaftar.voice.data.CustomerWithBalance
import uz.qarzdaftar.voice.data.Transaction
import uz.qarzdaftar.voice.data.TxType
import uz.qarzdaftar.voice.util.formatSum
import uz.qarzdaftar.voice.voice.Speaker
import uz.qarzdaftar.voice.voice.VoiceIntent
import uz.qarzdaftar.voice.voice.VoiceParser

/** Ovozdan olingan, foydalanuvchi tasdiqlashi kerak bo'lgan yozuv. */
data class VoiceDraft(
    val rawText: String,
    val type: TxType,
    val name: String,
    val amountText: String,
    val existingCustomerId: Long?,
)

data class Summary(val totalDebt: Long, val debtors: Int, val customers: Int)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = AppDatabase.get(app).dao()
    private val speaker = Speaker(app)

    val query = MutableStateFlow("")

    private val allCustomers: StateFlow<List<CustomerWithBalance>> =
        dao.customersWithBalance().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val customers: StateFlow<List<CustomerWithBalance>> = combine(allCustomers, query) { list, q ->
        if (q.isBlank()) list
        else {
            val k = VoiceParser.key(q)
            list.filter { VoiceParser.key(it.name).contains(k) || it.phone.contains(q.trim()) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val summary: StateFlow<Summary> = allCustomers.map { list ->
        Summary(
            totalDebt = list.filter { it.balance > 0 }.sumOf { it.balance },
            debtors = list.count { it.balance > 0 },
            customers = list.size,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Summary(0, 0, 0))

    private val _selectedId = MutableStateFlow<Long?>(null)
    val selectedId: StateFlow<Long?> = _selectedId.asStateFlow()

    val selectedCustomer = _selectedId.flatMapLatest { id -> if (id == null) flowOf(null) else dao.customer(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val selectedTransactions = _selectedId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else dao.transactions(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val selectedBalance: StateFlow<Long> = selectedTransactions.map { txs ->
        txs.sumOf { if (it.type == TxType.DEBT) it.amount else -it.amount }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    private val _draft = MutableStateFlow<VoiceDraft?>(null)
    val draft: StateFlow<VoiceDraft?> = _draft.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    fun open(id: Long?) { _selectedId.value = id }

    // ---------------- Ovoz ----------------

    fun onVoiceResults(results: List<String>) {
        if (results.isEmpty()) {
            emit("Ovoz tanilmadi. Qaytadan urinib ko'ring.")
            return
        }
        val known = allCustomers.value
        val cmd = VoiceParser.parseBest(results, known.map { it.name }) ?: return
        val contextCustomer = known.firstOrNull { it.id == _selectedId.value }

        val name = cmd.name ?: contextCustomer?.name
        val existing = name?.let { n -> known.firstOrNull { VoiceParser.key(it.name) == VoiceParser.key(n) } }

        if (cmd.intent == VoiceIntent.QUERY) {
            if (existing == null) {
                say("Bunday mijoz topilmadi")
                emit("«${cmd.rawText}» — mijoz topilmadi")
            } else {
                val msg = if (existing.balance > 0) "${existing.name}ning qarzi ${formatSum(existing.balance)}"
                else "${existing.name}ning qarzi yo'q"
                say(msg)
                emit(msg)
                _selectedId.value = existing.id
            }
            return
        }

        _draft.value = VoiceDraft(
            rawText = cmd.rawText,
            type = if (cmd.intent == VoiceIntent.PAYMENT) TxType.PAYMENT else TxType.DEBT,
            name = name.orEmpty(),
            amountText = cmd.amount?.let { formatSum(it, withCurrency = false) }.orEmpty(),
            existingCustomerId = existing?.id,
        )
    }

    fun onVoiceUnavailable() =
        emit("Telefonda ovozli kiritish topilmadi. Google ilovasini o'rnating yoki yangilang.")

    fun updateDraft(d: VoiceDraft) {
        val existing = allCustomers.value.firstOrNull { VoiceParser.key(it.name) == VoiceParser.key(d.name) }
        _draft.value = d.copy(existingCustomerId = existing?.id)
    }

    fun dismissDraft() { _draft.value = null }

    fun confirmDraft(amount: Long) {
        val d = _draft.value ?: return
        val name = d.name.trim()
        if (name.isEmpty() || amount <= 0) return
        _draft.value = null
        viewModelScope.launch {
            val id = d.existingCustomerId
                ?: allCustomers.value.firstOrNull { VoiceParser.key(it.name) == VoiceParser.key(name) }?.id
                ?: dao.insertCustomer(Customer(name = name))
            dao.insertTransaction(Transaction(customerId = id, amount = amount, type = d.type, note = d.rawText))
            val balance = dao.balanceOf(id)
            val action = if (d.type == TxType.DEBT) "qarz yozildi" else "to'lov qabul qilindi"
            val msg = "$name: ${formatSum(amount)} $action. Qoldiq: ${formatSum(balance)}"
            emit(msg)
            say("${formatSum(amount)} $action. Jami qarz ${formatSum(balance)}")
        }
    }

    // ---------------- Qo'lda boshqaruv ----------------

    fun addCustomer(name: String, phone: String, initialDebt: Long?) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = dao.insertCustomer(Customer(name = name.trim(), phone = phone.trim()))
            if (initialDebt != null && initialDebt > 0) {
                dao.insertTransaction(Transaction(customerId = id, amount = initialDebt, type = TxType.DEBT, note = "Boshlang'ich qarz"))
            }
            emit("${name.trim()} qo'shildi")
        }
    }

    fun updateCustomer(customer: Customer) = viewModelScope.launch { dao.updateCustomer(customer) }

    fun deleteCustomer(customer: Customer) = viewModelScope.launch {
        _selectedId.value = null
        dao.deleteCustomer(customer)
        emit("${customer.name} o'chirildi")
    }

    fun addTransaction(customerId: Long, type: TxType, amount: Long, note: String) {
        if (amount <= 0) return
        viewModelScope.launch {
            dao.insertTransaction(Transaction(customerId = customerId, amount = amount, type = type, note = note.trim()))
        }
    }

    fun deleteTransaction(tx: Transaction) = viewModelScope.launch {
        dao.deleteTransaction(tx)
        _messages.emit(UiMessage("Yozuv o'chirildi", undo = { restore(tx) }))
    }

    private fun restore(tx: Transaction) = viewModelScope.launch { dao.insertTransaction(tx) }

    private fun emit(text: String) { _messages.tryEmit(UiMessage(text)) }
    private fun say(text: String) = speaker.say(text)

    override fun onCleared() {
        speaker.shutdown()
        super.onCleared()
    }
}

data class UiMessage(val text: String, val undo: (() -> Unit)? = null)
