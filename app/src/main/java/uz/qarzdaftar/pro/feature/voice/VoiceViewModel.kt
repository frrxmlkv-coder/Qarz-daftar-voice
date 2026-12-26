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
import uz.qarzdaftar.pro.domain.Session
import uz.qarzdaftar.pro.domain.model.Perm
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

data class AnswerLine(val title: String, val value: String, val route: String? = null)

sealed interface VoiceUi {
    data object Hidden : VoiceUi
    data class Listening(val partial: String = "", val level: Float = 0f) : VoiceUi
    data class Failed(val message: String, val offerSystem: Boolean) : VoiceUi
    data class Confirm(val draft: VoiceDraft, val error: String? = null, val saving: Boolean = false) : VoiceUi
    data class ConfirmSale(val draft: SaleDraft, val error: String? = null, val saving: Boolean = false) : VoiceUi
    data class ConfirmExpense(val draft: ExpenseDraft, val error: String? = null, val saving: Boolean = false) : VoiceUi
    data class Answer(val heard: String, val title: String, val lines: List<AnswerLine>, val route: String?, val routeLabel: String?) : VoiceUi
    data class Done(val message: String, val route: String?) : VoiceUi
}

private val HINT_WORDS = listOf(
    "qarz", "qarz yoz", "to'ladi", "qaytardi", "berdi", "oldim", "ming", "million", "so'm", "yarim", "nasiya",
    "qancha qarzi", "eng ko'p qarzdor", "muddati o'tgan", "ertaga", "kunga", "haftaga", "oyga",
    "sotildi", "dona", "kilo", "nasiyaga", "kartaga", "qancha qoldi", "omborda", "tugadi", "bugungi savdo", "foyda", "xarajat", "ijara", "maosh",
)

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
    private val biz: BusinessVoice,
    private val commerce: uz.qarzdaftar.pro.data.CommerceRepository,
) : ViewModel() {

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
            engine.listen(language(), recognitionHints()).collect { e ->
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

    /** Tanish xizmatiga beriladigan so'zlar: faol mijozlar ismlari (avval qarzdorlar) va asosiy buyruq so'zlari. */
    private suspend fun recognitionHints(): List<String> {
        val l = ledger.value ?: runCatching { debts.ledger.first() }.getOrNull()
        val names = l?.customers.orEmpty()
            .filter { !it.customer.archived }
            .map { it.customer.name }
            .flatMap { full -> listOf(full) + full.split(" ").filter { it.length >= 3 } }
        val products = runCatching { commerce.products.first().hintNames() }.getOrDefault(emptyList())
        return (names.take(50) + products.take(30) + HINT_WORDS).distinct()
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
                val list = l.debts.filter { it.isOpen && it.nextDue != null && Dates.toLocalDate(it.nextDue) == day }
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
                if (!denied(heard, Perm.SELL)) {
                    val (draft, hint) = biz.saleDraft(cmd, l)
                    _ui.value = VoiceUi.ConfirmSale(draft, hint)
                    if (hint != null) say(hint)
                    voiceLog.log(heard, cmd.intent.name, "tasdiqlash kutilmoqda")
                }
            }

            VoiceIntent.EXPENSE -> {
                if (!denied(heard, Perm.FINANCE)) {
                    val d = biz.expenseDraft(cmd)
                    val hint = if (cmd.amount == null) "Summani kiriting" else null
                    _ui.value = VoiceUi.ConfirmExpense(d, hint)
                    voiceLog.log(heard, cmd.intent.name, "tasdiqlash kutilmoqda")
                }
            }

            VoiceIntent.STOCK_QUERY -> {
                if (!denied(heard, Perm.SELL)) {
                    val r = biz.stock(cmd)
                    when {
                        r != null -> reply(heard, r)
                        // Mahsulot topilmasa – balki mijoz qarzi so'ralgandir ("Akmalning qancha qoldi")
                        cmd.productName != null && VoiceParser.matchCustomers(cmd.productName, l.customers) { it.customer.name }.isNotEmpty() ->
                            handle(cmd.copy(intent = VoiceIntent.QUERY_BALANCE, name = cmd.productName), l)
                        else -> {
                            answer(heard, "Mahsulot topilmadi", listOf(AnswerLine("«${cmd.productName ?: "?"}»", "ro'yxatda yo'q")), Routes.PRODUCTS, "Mahsulotlar")
                            say("Bunday mahsulot topilmadi")
                        }
                    }
                }
            }

            VoiceIntent.LOW_STOCK -> if (!denied(heard, Perm.SELL)) reply(heard, biz.lowStock())
            VoiceIntent.SALES_REPORT -> if (!denied(heard, Perm.REPORTS)) reply(heard, biz.salesReport(cmd))
            VoiceIntent.PROFIT -> if (!denied(heard, Perm.REPORTS)) reply(heard, biz.profit(cmd))

            VoiceIntent.UNKNOWN -> {
                _ui.value = VoiceUi.Failed("«$heard» — buyruq tushunilmadi. Masalan: «Alisherga 50 ming qarz yoz», «2 ta kola sotildi», «kola qancha qoldi», «bugungi savdo qancha».", offerSystem = false)
                voiceLog.log(heard, cmd.intent.name, "tushunilmadi")
                say("Buyruq tushunilmadi")
            }
        }
    }

    /** Ruxsat bo'lmasa tushuntiradi va true qaytaradi. */
    private suspend fun denied(heard: String, perm: Perm): Boolean {
        if (Session.can(perm)) return false
        _ui.value = VoiceUi.Failed("«$heard» — ruxsat yo'q: ${perm.label}. Egasi yoki menejer bajaradi.", offerSystem = false)
        voiceLog.log(heard, "DENIED", perm.name)
        return true
    }

    private suspend fun reply(heard: String, r: VoiceReply) {
        answer(heard, r.title, r.lines, r.route, r.routeLabel)
        say(r.speech)
    }

    fun updateSale(transform: (SaleDraft) -> SaleDraft) {
        val c = _ui.value as? VoiceUi.ConfirmSale ?: return
        _ui.value = c.copy(draft = transform(c.draft), error = null)
    }

    /** Bitta tovar qatorini o'zgartirish. */
    fun updateLine(index: Int, transform: (DraftLine) -> DraftLine) = updateSale { d ->
        d.copy(lines = d.lines.mapIndexed { i, l -> if (i == index) transform(l) else l })
    }

    fun removeLine(index: Int) = updateSale { d -> if (d.lines.size > 1) d.copy(lines = d.lines.filterIndexed { i, _ -> i != index }) else d }

    fun updateExpense(transform: (ExpenseDraft) -> ExpenseDraft) {
        val c = _ui.value as? VoiceUi.ConfirmExpense ?: return
        _ui.value = c.copy(draft = transform(c.draft), error = null)
    }

    fun confirmSale() {
        val c = _ui.value as? VoiceUi.ConfirmSale ?: return
        if (c.saving) return
        if (c.draft.lines.any { it.needsChoice }) { _ui.value = c.copy(error = "Mahsulotni tanlang"); return }
        _ui.value = c.copy(saving = true, error = null)
        viewModelScope.launch {
            runCatching { biz.confirmSale(c.draft, ledger.value) }
                .onSuccess { (msg, route) -> finish(c.draft.command, msg, route) }
                .onFailure { _ui.value = c.copy(saving = false, error = it.message ?: "Xatolik") }
        }
    }

    fun confirmExpense() {
        val c = _ui.value as? VoiceUi.ConfirmExpense ?: return
        if (c.saving) return
        _ui.value = c.copy(saving = true, error = null)
        viewModelScope.launch {
            runCatching { biz.confirmExpense(c.draft) }
                .onSuccess { (msg, route) -> finish(c.draft.command, msg, route) }
                .onFailure { _ui.value = c.copy(saving = false, error = it.message ?: "Xatolik") }
        }
    }

    private suspend fun finish(cmd: VoiceCommand, msg: String, route: String) {
        recentlyExecuted[VoiceParser.key(cmd.rawText)] = Dates.now()
        voiceLog.log(cmd.rawText, cmd.intent.name, msg)
        _ui.value = VoiceUi.Done(msg, route)
        say(msg)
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

    fun dismiss() { _ui.value = VoiceUi.Hidden }

    private suspend fun say(text: String) {
        val s = settings.current()
        if (s.voiceReply) speaker.say(text, s.ttsVoice, s.ttsRate, s.ttsPitch)
    }
}
