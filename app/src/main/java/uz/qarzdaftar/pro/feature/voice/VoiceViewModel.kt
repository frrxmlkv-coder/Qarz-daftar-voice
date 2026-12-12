package uz.qarzdaftar.pro.feature.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.data.Ledger
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.data.VoiceLogRepository
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.domain.model.CustomerSummary
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtStatus
import uz.qarzdaftar.pro.domain.usecase.CreateDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.NewDebt
import uz.qarzdaftar.pro.domain.usecase.PayCustomerDebtsUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveCustomerUseCase
import uz.qarzdaftar.pro.navigation.Routes
import uz.qarzdaftar.pro.voice.SpeechEngine
import uz.qarzdaftar.pro.voice.SpeechEvent
import uz.qarzdaftar.pro.voice.Speaker
import uz.qarzdaftar.pro.voice.VoiceCommand
import uz.qarzdaftar.pro.voice.VoiceIntent
import uz.qarzdaftar.pro.voice.VoiceParser
import javax.inject.Inject

/** Tasdiqlash oynasidagi tahrirlanadigan ma'lumotlar. */
data class VoiceDraft(
    val command: VoiceCommand,
    val intent: VoiceIntent,
    val nameText: String,
    val candidates: List<CustomerSummary>,
    val selectedCustomerId: Long?,
    val amountText: String,
    val date: Long,
    val dueDate: Long?,
    val requestId: String,
    val duplicateWarning: Boolean,
) {
    val isPayment get() = intent == VoiceIntent.PAYMENT_RECEIVED || intent == VoiceIntent.PAYMENT_MADE
    val direction get() = if (intent == VoiceIntent.DEBT_TAKEN || intent == VoiceIntent.PAYMENT_MADE) DebtDirection.TAKEN else DebtDirection.GIVEN
}

/** Ovozli savdo tasdiqlash ma'lumotlari. */
data class SaleDraft(
    val heard: String,
    val productId: Long?,
    val productName: String,
    val unit: uz.qarzdaftar.pro.domain.model.ProductUnit,
    val costPrice: Long,
    val stockMilli: Long?,
    val qtyText: String,
    val priceText: String,
    val payMode: uz.qarzdaftar.pro.feature.sales.PayMode,
    val customerName: String,
    val requestId: String,
)

data class AnswerLine(val title: String, val value: String, val route: String? = null)

sealed interface VoiceUi {
    data object Hidden : VoiceUi
    data class Listening(val partial: String = "", val level: Float = 0f) : VoiceUi
    data class Failed(val message: String, val offerSystem: Boolean) : VoiceUi
    data class Confirm(val draft: VoiceDraft, val error: String? = null, val saving: Boolean = false) : VoiceUi
    data class ConfirmSale(val draft: SaleDraft, val error: String? = null, val saving: Boolean = false) : VoiceUi
    data class Answer(val heard: String, val title: String, val lines: List<AnswerLine>, val route: String?, val routeLabel: String?) : VoiceUi
    data class Done(val message: String, val route: String?) : VoiceUi
}

@HiltViewModel
class VoiceViewModel @Inject constructor(
    private val engine: SpeechEngine,
    private val speaker: Speaker,
    private val debts: DebtRepository,
    private val settings: SettingsRepository,
    private val voiceLog: VoiceLogRepository,
    private val createDebt: CreateDebtUseCase,
    private val payDebts: PayCustomerDebtsUseCase,
    private val saveCustomer: SaveCustomerUseCase,
    private val commerce: uz.qarzdaftar.pro.data.CommerceRepository,
    private val createSale: uz.qarzdaftar.pro.domain.usecase.CreateSaleUseCase,
) : ViewModel() {
    private val productRows = commerce.products.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val saleSummaries = commerce.saleSummaries.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _ui = MutableStateFlow<VoiceUi>(VoiceUi.Hidden)
    val ui: StateFlow<VoiceUi> = _ui.asStateFlow()

    /** Ovoz tinglash so'rovi: ruxsatni tekshirish UI tomonida. */
    private val _startRequest = MutableStateFlow(0)
    val startRequest: StateFlow<Int> = _startRequest.asStateFlow()

    val history = voiceLog.recent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val ledger = debts.ledger.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Google ovoz oynasini ochish so'rovi (UI tomonida bajariladi). */
    private val _systemRequest = MutableStateFlow(0)
    val systemRequest: StateFlow<Int> = _systemRequest.asStateFlow()
    private var inAppFailed = false

    private var listenJob: Job? = null
    private val recentlyExecuted = mutableMapOf<String, Long>()

    val engineAvailable get() = engine.isAvailable
    suspend fun language() = settings.current().voiceLanguage
    suspend fun systemIntent() = engine.systemIntent(language())

    fun startListening() { _startRequest.value += 1 }

    fun beginListening() {
        listenJob?.cancel()
        viewModelScope.launch {
            if (settings.current().voiceSystemDialog) {
                _ui.value = VoiceUi.Listening(partial = "Google ovoz oynasi ochilmoqda…")
                _systemRequest.value += 1
            } else beginInApp()
        }
    }

    private fun beginInApp() {
        if (!engine.isAvailable) {
            _ui.value = VoiceUi.Failed("Telefoningizda ovoz tanish xizmati topilmadi. Google ilovasini o'rnating yoki yangilang.", offerSystem = true)
            return
        }
        _ui.value = VoiceUi.Listening()
        listenJob = viewModelScope.launch {
            engine.listen(language()).collect { e ->
                when (e) {
                    SpeechEvent.Ready -> Unit
                    is SpeechEvent.Level -> (_ui.value as? VoiceUi.Listening)?.let { _ui.value = it.copy(level = e.rms) }
                    is SpeechEvent.Partial -> (_ui.value as? VoiceUi.Listening)?.let { _ui.value = it.copy(partial = e.text) }
                    is SpeechEvent.Results -> onResults(e.candidates)
                    is SpeechEvent.Error -> {
                        _ui.value = VoiceUi.Failed(e.message, offerSystem = true)
                        if (e.useSystemDialog) { inAppFailed = true; _systemRequest.value += 1 }
                    }
                }
            }
        }
    }

    /** Google oynasidan natija keldi. Ilova ichidagi tanish ishlamagan bo'lsa – keyingi safar ham shu yo'l. */
    fun onSystemResults(list: List<String>) {
        if (list.isEmpty()) { stop(); return }
        if (inAppFailed) viewModelScope.launch { settings.setVoiceSystemDialog(true) }
        inAppFailed = false
        onResults(list)
    }

    fun systemUnavailable() {
        _ui.value = VoiceUi.Failed(
            "Telefonda Google ovoz xizmati topilmadi. Play Market'dan «Google» ilovasini o'rnating yoki yangilang. Hozircha buyruqni yozib kiritishingiz mumkin.",
            offerSystem = false,
        )
    }

    fun permissionDenied() {
        _ui.value = VoiceUi.Failed("Ovozli buyruq uchun mikrofon ruxsati kerak. Sozlamalardan ruxsat bering.", offerSystem = false)
    }

    fun stop() {
        listenJob?.cancel()
        _ui.value = VoiceUi.Hidden
    }

    /** Matnli buyruq (ovoz ishlamasa yoki sinash uchun). */
    fun submitText(text: String) {
        if (text.isNotBlank()) onResults(listOf(text))
    }

    fun onResults(candidates: List<String>) {
        listenJob?.cancel()
        viewModelScope.launch {
            val l = ledger.value ?: debts.ledger.first()
            val cmd = VoiceParser.parseBest(candidates, l.customers.map { it.customer.name }, Dates.today()) ?: return@launch
            handle(cmd, l)
        }
    }

    private suspend fun handle(cmd: VoiceCommand, l: Ledger) {
        val heard = cmd.rawText
        when (cmd.intent) {
            VoiceIntent.DEBT_GIVEN, VoiceIntent.DEBT_TAKEN, VoiceIntent.PAYMENT_RECEIVED, VoiceIntent.PAYMENT_MADE -> {
                val candidates = cmd.name?.let { n -> VoiceParser.matchCustomers(n, l.customers.filter { !it.customer.archived }) { it.customer.name } }.orEmpty()
                val key = VoiceParser.key(heard)
                val dup = recentlyExecuted[key]?.let { Dates.now() - it < 3 * 60_000 } ?: false
                val draft = VoiceDraft(
                    command = cmd,
                    intent = cmd.intent,
                    nameText = candidates.singleOrNull()?.customer?.name ?: cmd.name.orEmpty(),
                    candidates = candidates,
                    selectedCustomerId = candidates.singleOrNull()?.customer?.id,
                    amountText = cmd.amount?.let { Money.format(it, withCurrency = false) }.orEmpty(),
                    date = cmd.date?.let { Dates.startOfDay(it) + 12 * 3600_000L } ?: Dates.now(),
                    dueDate = cmd.dueDate?.let { Dates.startOfDay(it) + 12 * 3600_000L },
                    requestId = newRequestId(),
                    duplicateWarning = dup,
                )
                val missing = when {
                    draft.nameText.isBlank() -> "Kimga? Mijoz ismini tanlang yoki yozing."
                    cmd.amount == null -> "Summa aniqlanmadi. Summani kiriting."
                    candidates.size > 1 -> "Bu ismli ${candidates.size} ta mijoz bor. Keraklisini tanlang."
                    else -> null
                }
                _ui.value = VoiceUi.Confirm(draft, error = missing)
                if (missing != null) say(missing)
                voiceLog.log(heard, cmd.intent.name, "tasdiqlash kutilmoqda")
            }

            VoiceIntent.QUERY_BALANCE -> {
                val matches = cmd.name?.let { n -> VoiceParser.matchCustomers(n, l.customers) { it.customer.name } }.orEmpty()
                if (matches.isEmpty()) {
                    answer(heard, "Mijoz topilmadi", listOf(AnswerLine("«${cmd.name ?: "?"}»", "bazada yo'q")), Routes.CUSTOMERS, "Mijozlar")
                    say("Bunday mijoz topilmadi")
                } else {
                    val lines = matches.map { s ->
                        val v = buildList {
                            if (s.receivable > 0) add("sizga ${Money.format(s.receivable)}")
                            if (s.payable > 0) add("siz unga ${Money.format(s.payable)}")
                        }.joinToString(", ").ifEmpty { "qarz yo'q" }
                        AnswerLine(s.customer.name, v, Routes.customer(s.customer.id))
                    }
                    answer(heard, "Qarz qoldig'i", lines, matches.singleOrNull()?.let { Routes.customer(it.customer.id) }, "Mijozni ochish")
                    val s = matches.first()
                    say(if (s.receivable > 0) "${s.customer.name}ning qarzi ${Money.format(s.receivable)}" else "${s.customer.name}ning qarzi yo'q")
                }
            }

            VoiceIntent.TOP_DEBTORS -> {
                val n = cmd.count ?: 5
                val top = l.customers.filter { it.receivable > 0 }.sortedByDescending { it.receivable }.take(n)
                answer(
                    heard, "Eng katta $n qarzdor",
                    top.mapIndexed { i, s -> AnswerLine("${i + 1}. ${s.customer.name}", Money.format(s.receivable), Routes.customer(s.customer.id)) }
                        .ifEmpty { listOf(AnswerLine("Qarzdor mijozlar yo'q", "")) },
                    Routes.CUSTOMERS, "Barcha mijozlar",
                )
                say(if (top.isEmpty()) "Qarzdor mijozlar yo'q" else "Eng katta qarzdor ${top.first().customer.name}, ${Money.format(top.first().receivable)}")
            }

            VoiceIntent.DUE_LIST -> {
                val day = Dates.today().plusDays((cmd.dayOffset ?: 0).toLong())
                val list = l.debts.filter { it.isOpen && it.debt.dueDate != null && Dates.toLocalDate(it.debt.dueDate) == day }
                val title = when (cmd.dayOffset) { 0 -> "Bugun to'lanishi kerak"; 1 -> "Ertaga to'lanishi kerak"; else -> "${Dates.formatDay(Dates.startOfDay(day))} kuni" }
                answer(
                    heard, title,
                    list.map { AnswerLine((if (it.debt.direction == DebtDirection.TAKEN) "↩ " else "") + it.customerName, Money.format(it.remaining), Routes.debt(it.debt.id)) }
                        .ifEmpty { listOf(AnswerLine("Bu kunga to'lov yo'q", "")) },
                    Routes.CALENDAR, "Kalendarni ochish",
                )
                say(if (list.isEmpty()) "Bu kunga to'lov yo'q" else "${list.size} ta to'lov, jami ${Money.format(list.sumOf { it.remaining })}")
            }

            VoiceIntent.OVERDUE_LIST -> {
                val list = l.debts.filter { it.status == DebtStatus.OVERDUE }.sortedByDescending { it.remaining }
                answer(
                    heard, "Muddati o'tgan qarzlar",
                    list.map { AnswerLine(it.customerName, Money.format(it.remaining), Routes.debt(it.debt.id)) }
                        .ifEmpty { listOf(AnswerLine("Muddati o'tgan qarz yo'q", "")) },
                    Routes.debts("OVERDUE"), "Ro'yxatni ochish",
                )
                say(if (list.isEmpty()) "Muddati o'tgan qarz yo'q" else "${list.size} ta muddati o'tgan qarz")
            }

            VoiceIntent.SALE -> {
                val rows = productRows.value.filter { !it.product.archived }
                val match = cmd.productName?.let { n ->
                    val k = VoiceParser.looseKey(n)
                    rows.firstOrNull { VoiceParser.looseKey(it.product.name) == k }
                        ?: rows.firstOrNull { VoiceParser.looseKey(it.product.name).startsWith(k) || k.startsWith(VoiceParser.looseKey(it.product.name)) }
                }?.product
                val qty = cmd.qtyMilli ?: 1000L
                val price = cmd.unitPrice ?: match?.salePrice ?: cmd.amount
                val draft = SaleDraft(
                    heard = heard, productId = match?.id, productName = match?.name ?: cmd.productName ?: "Savdo",
                    unit = match?.unit ?: uz.qarzdaftar.pro.domain.model.ProductUnit.DONA, costPrice = match?.costPrice ?: 0,
                    stockMilli = match?.stockMilli, qtyText = uz.qarzdaftar.pro.domain.SaleMath.formatQty(qty),
                    priceText = price?.let { Money.format(it, false) }.orEmpty(),
                    payMode = uz.qarzdaftar.pro.feature.sales.PayMode.CASH, customerName = "", requestId = newRequestId(),
                )
                _ui.value = VoiceUi.ConfirmSale(draft, error = if (price == null) "Narx aniqlanmadi. Narxni kiriting." else null)
                voiceLog.log(heard, cmd.intent.name, "savdo tasdiqlash kutilmoqda")
            }

            VoiceIntent.PROFIT -> {
                val today = Dates.today()
                val todays = saleSummaries.value.filter { Dates.toLocalDate(it.sale.createdAt) == today }
                val net = todays.sumOf { it.netTotal }
                val profit = todays.sumOf { it.profit }
                val known = todays.all { it.sale.costKnown }
                answer(
                    heard, "Bugungi natija",
                    listOf(
                        AnswerLine("Cheklar soni", "${todays.size}"),
                        AnswerLine("Sof savdo", Money.format(net)),
                        AnswerLine("Foyda" + if (known) "" else " (ba'zi tannarxlar noma'lum)", Money.format(profit)),
                        AnswerLine("Shundan nasiya", Money.format(todays.sumOf { it.sale.debtAmount })),
                    ),
                    Routes.SALES, "Savdo tarixi",
                )
                say("Bugun ${todays.size} ta savdo, jami ${Money.format(net)}, foyda ${Money.format(profit)}")
            }

            VoiceIntent.EXPENSE -> {
                answer(heard, cmd.intent.label, listOf(AnswerLine("Xarajatlar bo'limi keyingi bosqichda (kassa bilan birga) qo'shiladi.", "")), null, null)
                voiceLog.log(heard, cmd.intent.name, "hali qo'llab-quvvatlanmaydi")
            }

            VoiceIntent.UNKNOWN -> {
                _ui.value = VoiceUi.Failed("«$heard» — buyruq tushunilmadi. Masalan: «Alisherga 50 ming qarz yoz».", offerSystem = false)
                voiceLog.log(heard, cmd.intent.name, "tushunilmadi")
                say("Buyruq tushunilmadi")
            }
        }
    }

    private suspend fun answer(heard: String, title: String, lines: List<AnswerLine>, route: String?, label: String?) {
        _ui.value = VoiceUi.Answer(heard, title, lines, route, label)
        voiceLog.log(heard, title, lines.joinToString("; ") { "${it.title} ${it.value}".trim() }.take(500))
    }

    fun updateDraft(transform: (VoiceDraft) -> VoiceDraft) {
        val c = _ui.value as? VoiceUi.Confirm ?: return
        _ui.value = c.copy(draft = transform(c.draft), error = null)
    }

    fun selectCustomer(id: Long?, name: String) = updateDraft { it.copy(selectedCustomerId = id, nameText = name) }

    fun confirm() {
        val c = _ui.value as? VoiceUi.Confirm ?: return
        if (c.saving) return // ikki marta bosishdan himoya
        val d = c.draft
        val amount = Money.parse(d.amountText)
        val l = ledger.value
        when {
            d.nameText.isBlank() -> { _ui.value = c.copy(error = "Mijozni tanlang"); return }
            amount == null || amount <= 0 -> { _ui.value = c.copy(error = "Summani kiriting"); return }
            d.selectedCustomerId == null && d.candidates.size > 1 -> { _ui.value = c.copy(error = "Mijozni ro'yxatdan tanlang"); return }
        }
        _ui.value = c.copy(saving = true, error = null)
        viewModelScope.launch {
            val result = runCatching {
                val customerId = d.selectedCustomerId
                    ?: l?.customers?.firstOrNull { VoiceParser.looseKey(it.customer.name) == VoiceParser.looseKey(d.nameText) }?.customer?.id
                    ?: if (d.isPayment) throw IllegalStateException("«${d.nameText}» mijozi topilmadi — to'lov uchun mavjud mijozni tanlang")
                    else saveCustomer(CustomerEntity(name = d.nameText)).getOrThrow()
                val name = l?.customers?.firstOrNull { it.customer.id == customerId }?.customer?.name ?: d.nameText
                if (d.isPayment) {
                    val r = payDebts(customerId, d.direction, amount!!, d.date, "Ovozli: ${d.command.rawText}", d.requestId, "voice").getOrThrow()
                    val msg = if (d.intent == VoiceIntent.PAYMENT_RECEIVED)
                        "$name: ${Money.format(amount)} to'lov qabul qilindi. Qoldiq: ${Money.format(r.remainingAfter)}"
                    else "$name ga ${Money.format(amount)} qaytarildi. Qolgan qarzingiz: ${Money.format(r.remainingAfter)}"
                    Triple(msg, Routes.customer(customerId), r.remainingAfter)
                } else {
                    val debtId = createDebt(
                        NewDebt(
                            customerId = customerId, direction = d.direction, principal = amount!!, date = d.date,
                            dueDate = d.dueDate, note = "Ovozli: ${d.command.rawText}", source = "voice", requestId = d.requestId,
                        )
                    ).getOrThrow()
                    val msg = if (d.direction == DebtDirection.GIVEN) "$name ga ${Money.format(amount)} qarz yozildi"
                    else "$name dan ${Money.format(amount)} qarz olindi"
                    Triple(msg, Routes.debt(debtId), 0L)
                }
            }
            result.onSuccess { (msg, route, _) ->
                recentlyExecuted[VoiceParser.key(d.command.rawText)] = Dates.now()
                voiceLog.log(d.command.rawText, d.intent.name, msg)
                _ui.value = VoiceUi.Done(msg, route)
                say(msg)
            }.onFailure { e ->
                _ui.value = c.copy(saving = false, error = e.message ?: "Xatolik")
            }
        }
    }

    fun updateSale(transform: (SaleDraft) -> SaleDraft) {
        val c = _ui.value as? VoiceUi.ConfirmSale ?: return
        _ui.value = c.copy(draft = transform(c.draft), error = null)
    }

    fun confirmSale() {
        val c = _ui.value as? VoiceUi.ConfirmSale ?: return
        if (c.saving) return
        val d = c.draft
        val qty = uz.qarzdaftar.pro.domain.SaleMath.parseQty(d.qtyText, d.unit)
        val price = Money.parse(d.priceText)
        when {
            qty == null -> { _ui.value = c.copy(error = "Miqdor noto'g'ri"); return }
            price == null || price <= 0 -> { _ui.value = c.copy(error = "Narxni kiriting"); return }
            d.payMode == uz.qarzdaftar.pro.feature.sales.PayMode.DEBT && d.customerName.isBlank() -> { _ui.value = c.copy(error = "Nasiya uchun mijoz ismini yozing"); return }
        }
        _ui.value = c.copy(saving = true)
        viewModelScope.launch {
            runCatching {
                val line = uz.qarzdaftar.pro.domain.usecase.CartLine(d.productId, d.productName, d.unit, qty!!, price!!, d.costPrice)
                val total = line.total
                val customerId = if (d.payMode == uz.qarzdaftar.pro.feature.sales.PayMode.DEBT) {
                    ledger.value?.customers?.firstOrNull { VoiceParser.looseKey(it.customer.name) == VoiceParser.looseKey(d.customerName) }?.customer?.id
                        ?: saveCustomer(CustomerEntity(name = d.customerName)).getOrThrow()
                } else null
                val id = createSale(
                    uz.qarzdaftar.pro.domain.usecase.NewSale(
                        lines = listOf(line), discount = 0, customerId = customerId,
                        paidCash = if (d.payMode == uz.qarzdaftar.pro.feature.sales.PayMode.CASH) total else 0,
                        paidCard = if (d.payMode == uz.qarzdaftar.pro.feature.sales.PayMode.CARD) total else 0,
                        debtAmount = if (d.payMode == uz.qarzdaftar.pro.feature.sales.PayMode.DEBT) total else 0,
                        dueDate = null, note = "Ovozli: ${d.heard}", source = "voice", requestId = d.requestId,
                    )
                ).getOrThrow()
                id to total
            }.onSuccess { (id, total) ->
                val msg = "Savdo saqlandi: ${d.productName}, ${Money.format(total)}"
                voiceLog.log(d.heard, VoiceIntent.SALE.name, msg)
                _ui.value = VoiceUi.Done(msg, Routes.sale(id))
                say(msg)
            }.onFailure { _ui.value = c.copy(saving = false, error = it.message ?: "Xatolik") }
        }
    }

    fun dismiss() { _ui.value = VoiceUi.Hidden }

    private suspend fun say(text: String) {
        val s = settings.current()
        if (s.voiceReply) speaker.say(text, s.ttsVoice, s.ttsRate, s.ttsPitch)
    }
}
