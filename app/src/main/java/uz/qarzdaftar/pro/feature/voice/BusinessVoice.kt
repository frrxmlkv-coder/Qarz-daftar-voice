package uz.qarzdaftar.pro.feature.voice

import kotlinx.coroutines.flow.first
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.data.CommerceRepository
import uz.qarzdaftar.pro.data.Ledger
import uz.qarzdaftar.pro.data.ProductRow
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.database.FinanceDao
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.database.SalesDao
import uz.qarzdaftar.pro.domain.Finance
import uz.qarzdaftar.pro.domain.SaleMath
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import uz.qarzdaftar.pro.domain.model.CustomerSummary
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.usecase.AddCashEntryUseCase
import uz.qarzdaftar.pro.domain.usecase.CartLine
import uz.qarzdaftar.pro.domain.usecase.CreateSaleUseCase
import uz.qarzdaftar.pro.domain.usecase.NewSale
import uz.qarzdaftar.pro.domain.usecase.SaveCustomerUseCase
import uz.qarzdaftar.pro.domain.usecase.ValidationException
import uz.qarzdaftar.pro.navigation.Routes
import uz.qarzdaftar.pro.voice.VoiceCommand
import uz.qarzdaftar.pro.voice.VoicePay
import uz.qarzdaftar.pro.voice.VoiceParser
import javax.inject.Inject

/** Tasdiqlash oynasidagi bitta tovar qatori. */
data class DraftLine(
    val spoken: String?,
    val candidates: List<ProductEntity>,
    val product: ProductEntity?,
    /** Ro'yxatda yo'q tovar nomi (erkin savdo). */
    val freeName: String,
    val qtyText: String,
    val priceText: String,
    /** Narx gapda aytilgan bo'lsa – mahsulot tanlanganda almashtirilmaydi. */
    val spokenPrice: Boolean = false,
) {
    val unit get() = product?.unit ?: ProductUnit.DONA
    val qtyMilli get() = SaleMath.parseQty(qtyText, unit)
    val price get() = Money.parse(priceText)
    val total get() = qtyMilli?.let { q -> price?.let { SaleMath.lineTotal(it, q) } }
    val needsChoice get() = product == null && candidates.size > 1
}

/** Ovoz bilan savdo: tasdiqlash oynasidagi ma'lumotlar (bir yoki bir nechta tovar). */
data class SaleDraft(
    val command: VoiceCommand,
    val lines: List<DraftLine>,
    val mode: VoicePay,
    val customerText: String,
    val customerCandidates: List<CustomerSummary>,
    val customerId: Long?,
    val requestId: String,
) {
    /** Bitta qator bo'lsa – uning mahsuloti (qisqa yo'l). */
    val product get() = lines.singleOrNull()?.product
    val total: Long? get() = lines.map { it.total }.takeIf { l -> l.all { it != null } }?.sumOf { it!! }
}

data class ExpenseDraft(
    val command: VoiceCommand,
    val category: CashCategory,
    val account: CashAccount,
    val amountText: String,
    val date: Long,
    val requestId: String,
)

data class VoiceReply(val title: String, val lines: List<AnswerLine>, val route: String?, val routeLabel: String?, val speech: String)

/** Ovozli yordamchining biznes qismi: savdo, ombor, hisobot, xarajat. */
class BusinessVoice @Inject constructor(
    private val commerce: CommerceRepository,
    private val sales: SalesDao,
    private val finance: FinanceDao,
    private val createSale: CreateSaleUseCase,
    private val addCash: AddCashEntryUseCase,
    private val saveCustomer: SaveCustomerUseCase,
) {
    suspend fun activeProducts(): List<ProductEntity> = commerce.products.first().map { it.product }.filter { !it.archived }

    fun matchProducts(spoken: String?, products: List<ProductEntity>): List<ProductEntity> =
        spoken?.let { VoiceParser.matchCustomers(it, products) { p -> p.name } }.orEmpty()

    // ---------- Savdo ----------

    private fun line(spoken: String?, qtyMilli: Long?, unitPrice: Long?, amount: Long?, products: List<ProductEntity>): DraftLine {
        val cands = matchProducts(spoken, products)
        val product = cands.singleOrNull()
        val price = unitPrice ?: product?.salePrice ?: if (qtyMilli == null) amount else null
        val qty = qtyMilli ?: when {
            product != null && amount != null && product.salePrice > 0 && unitPrice == null ->
                (amount * 1000 / product.salePrice).takeIf { it > 0 && amount * 1000 % product.salePrice == 0L }
            else -> null
        } ?: 1000
        return DraftLine(
            spoken = spoken, candidates = cands, product = product,
            freeName = if (product == null && cands.isEmpty()) spoken.orEmpty() else "",
            qtyText = SaleMath.formatQty(qty), priceText = price?.let { Money.format(it, false) }.orEmpty(),
            spokenPrice = unitPrice != null,
        )
    }

    suspend fun saleDraft(cmd: VoiceCommand, ledger: Ledger): Pair<SaleDraft, String?> {
        val products = activeProducts()
        val lines = if (cmd.items.size >= 2) cmd.items.map { line(it.product, it.qtyMilli, it.unitPrice, null, products) }
        else listOf(line(cmd.productName, cmd.qtyMilli, cmd.unitPrice, cmd.amount, products))
        val buyers = if (cmd.name != null) VoiceParser.matchCustomers(cmd.name, ledger.customers.filter { !it.customer.archived }) { it.customer.name } else emptyList()
        val draft = SaleDraft(
            command = cmd, lines = lines,
            mode = cmd.payMode ?: VoicePay.CASH,
            customerText = buyers.singleOrNull()?.customer?.name ?: cmd.name.orEmpty(),
            customerCandidates = buyers, customerId = buyers.singleOrNull()?.customer?.id, requestId = newRequestId(),
        )
        // Bir mahsulot bir necha qatorda bo'lsa – ombor jami bo'yicha tekshiriladi
        val short = lines.filter { it.product != null }.groupBy { it.product!!.id }.entries.firstOrNull { (_, l) ->
            l.sumOf { it.qtyMilli ?: 0 } > l.first().product!!.stockMilli
        }?.value?.first()?.product
        val hint = when {
            lines.any { it.needsChoice } -> "Qaysi mahsulot? Ro'yxatdan tanlang."
            lines.size == 1 && lines[0].product == null && cmd.productName != null && lines[0].price == null ->
                "«${cmd.productName}» mahsulotlar ro'yxatida yo'q. Narxini kiriting yoki ro'yxatdan tanlang."
            lines.size == 1 && lines[0].product == null && cmd.productName == null && lines[0].price == null -> "Nima sotilganini va narxini ayting yoki kiriting."
            lines.any { it.product == null && it.price == null } -> "Ba'zi tovarlar ro'yxatda yo'q — narxini kiriting."
            short != null -> "Omborda faqat ${SaleMath.formatQty(short.stockMilli, short.unit)} ${short.name} bor."
            draft.mode == VoicePay.DEBT && draft.customerId == null && buyers.size > 1 -> "Qaysi mijozga nasiya? Ro'yxatdan tanlang."
            draft.mode == VoicePay.DEBT && draft.customerText.isBlank() -> "Nasiya uchun mijozni kiriting."
            else -> null
        }
        return draft to hint
    }

    /** Savdoni saqlaydi. Natija: (xabar, ochiladigan sahifa). */
    suspend fun confirmSale(d: SaleDraft, ledger: Ledger?): Pair<String, String> {
        if (d.lines.isEmpty()) throw ValidationException("Tovar yo'q")
        if (d.lines.any { it.needsChoice }) throw ValidationException("Mahsulotni tanlang")
        val cart = d.lines.map { l ->
            val qty = l.qtyMilli ?: throw ValidationException("Miqdorni kiriting")
            val price = l.price ?: throw ValidationException("Narxni kiriting")
            if (qty <= 0) throw ValidationException("Miqdor noldan katta bo'lishi kerak")
            CartLine(l.product?.id, l.product?.name ?: l.freeName.trim().ifBlank { "Savdo" }, l.unit, qty, price, l.product?.costPrice ?: 0)
        }
        val total = cart.sumOf { SaleMath.lineTotal(it.price, it.qtyMilli) }
        if (total <= 0) throw ValidationException("Summa noldan katta bo'lishi kerak")
        val customerId = when {
            d.customerId != null -> d.customerId
            d.customerText.isNotBlank() -> ledger?.customers?.firstOrNull { VoiceParser.looseKey(it.customer.name) == VoiceParser.looseKey(d.customerText) }?.customer?.id
                ?: if (d.mode == VoicePay.DEBT) saveCustomer(CustomerEntity(name = d.customerText.trim())).getOrThrow() else null
            else -> null
        }
        if (d.mode == VoicePay.DEBT && customerId == null) throw ValidationException("Nasiya uchun mijozni kiriting")
        val id = createSale(
            NewSale(
                lines = cart, discount = 0, customerId = customerId,
                paidCash = if (d.mode == VoicePay.CASH) total else 0,
                paidCard = if (d.mode == VoicePay.CARD) total else 0,
                debtAmount = if (d.mode == VoicePay.DEBT) total else 0,
                dueDate = null, note = "Ovozli: ${d.command.rawText}", source = "voice", requestId = d.requestId,
            )
        ).getOrThrow()
        val how = when (d.mode) { VoicePay.CASH -> "naqd"; VoicePay.CARD -> "karta"; VoicePay.DEBT -> "nasiya" }
        val what = if (cart.size == 1) "${cart[0].name} ${SaleMath.formatQty(cart[0].qtyMilli, cart[0].unit)}" else "${cart.size} ta tovar"
        val left = d.lines.singleOrNull()?.product?.let { commerce.getProduct(it.id) }?.let { " Qoldiq: ${SaleMath.formatQty(it.stockMilli, it.unit)}." }.orEmpty()
        return "Sotildi: $what — ${Money.format(total)} ($how).$left" to Routes.saleCreated(id)
    }

    // ---------- Xarajat ----------

    fun expenseDraft(cmd: VoiceCommand) = ExpenseDraft(
        command = cmd, category = cmd.expenseCategory ?: CashCategory.OTHER_EXPENSE, account = CashAccount.CASH,
        amountText = cmd.amount?.let { Money.format(it, false) }.orEmpty(),
        date = cmd.date?.let { Dates.startOfDay(it) + 12 * 3600_000L } ?: Dates.now(), requestId = newRequestId(),
    )

    suspend fun confirmExpense(d: ExpenseDraft): Pair<String, String> {
        val amount = Money.parse(d.amountText) ?: throw ValidationException("Summani kiriting")
        addCash(d.account, CashDirection.OUT, d.category, amount, d.date, "Ovozli: ${d.command.rawText}", d.requestId).getOrThrow()
        return "Xarajat yozildi: ${d.category.label} — ${Money.format(amount)} (${d.account.label})" to Routes.FINANCE
    }

    // ---------- Ombor ----------

    suspend fun stock(cmd: VoiceCommand): VoiceReply? {
        val list = matchProducts(cmd.productName, activeProducts())
        if (list.isEmpty()) return null
        val lines = list.take(8).map { p ->
            val low = p.stockMilli <= 0 || (p.minStockMilli > 0 && p.stockMilli <= p.minStockMilli)
            AnswerLine(p.name, SaleMath.formatQty(p.stockMilli, p.unit) + if (low) " ⚠" else "", Routes.product(p.id))
        }
        val first = list.first()
        val speech = if (first.stockMilli <= 0) "${first.name} tugagan" else "${first.name} ${SaleMath.formatQty(first.stockMilli, first.unit)} qoldi"
        return VoiceReply("Ombor qoldig'i", lines, list.singleOrNull()?.let { Routes.product(it.id) } ?: Routes.INVENTORY, "Omborni ochish", speech)
    }

    suspend fun lowStock(): VoiceReply {
        val low = commerce.products.first().filter { !it.product.archived && (it.lowStock || it.product.stockMilli <= 0) }
            .sortedBy { it.product.stockMilli }
        val lines = low.take(15).map { r ->
            AnswerLine(r.product.name, if (r.product.stockMilli <= 0) "tugagan" else SaleMath.formatQty(r.product.stockMilli, r.product.unit), Routes.product(r.product.id))
        }.ifEmpty { listOf(AnswerLine("Hammasi yetarli", "")) }
        val speech = when {
            low.isEmpty() -> "Kam qolgan tovar yo'q"
            else -> "${low.size} ta tovar kam qoldi: " + low.take(3).joinToString(", ") { it.product.name }
        }
        return VoiceReply("Kam qolgan tovarlar", lines, Routes.INVENTORY, "Omborni ochish", speech)
    }

    // ---------- Hisobot ----------

    private fun range(cmd: VoiceCommand): Pair<LongRange, String> {
        cmd.date?.let { d -> return (Dates.startOfDay(d)..Dates.endOfDay(d)) to (if (d == Dates.today()) "Bugun" else Dates.formatDay(Dates.startOfDay(d))) }
        val days = cmd.periodDays ?: 1
        val today = Dates.today()
        val label = when (days) { 1 -> "Bugun"; 7 -> "7 kun"; else -> "$days kun" }
        return (Dates.startOfDay(today.minusDays((days - 1).toLong()))..Dates.endOfDay(today)) to label
    }

    suspend fun salesReport(cmd: VoiceCommand): VoiceReply {
        val (r, label) = range(cmd)
        val list = commerce.saleSummaries.first().filter { it.sale.createdAt in r }
        val net = list.sumOf { it.netTotal }
        val profit = list.sumOf { it.profit }
        val lines = listOf(
            AnswerLine("Sof savdo", Money.format(net)),
            AnswerLine("Cheklar", list.size.toString()),
            AnswerLine("Naqd", Money.format(list.sumOf { it.sale.paidCash })),
            AnswerLine("Karta", Money.format(list.sumOf { it.sale.paidCard })),
            AnswerLine("Nasiya", Money.format(list.sumOf { it.sale.debtAmount })),
            AnswerLine("Foyda" + if (list.all { it.sale.costKnown }) "" else " (taxminiy)", Money.format(profit)),
        )
        return VoiceReply("$label: savdo", lines, Routes.SALES, "Savdo tarixi",
            if (list.isEmpty()) "Bu davrda savdo yo'q" else "Savdo ${Money.format(net)}, ${list.size} ta chek, foyda ${Money.format(profit)}")
    }

    suspend fun profit(cmd: VoiceCommand): VoiceReply {
        val (r, label) = range(cmd)
        val pl = Finance.profitLoss(sales.observeSales().first(), sales.observeReturns().first(), finance.observeEntries().first(), r.first, r.last)
        val lines = buildList {
            add(AnswerLine("Savdo (qaytarishsiz)", Money.format(pl.netSales)))
            add(AnswerLine("Tovar tannarxi", "−" + Money.format(pl.cogs)))
            add(AnswerLine("Yalpi foyda", Money.format(pl.grossProfit)))
            pl.expenses.entries.sortedByDescending { it.value }.forEach { (c, v) -> add(AnswerLine(c.label, "−" + Money.format(v))) }
            if (pl.otherIncome != 0L) add(AnswerLine("Boshqa daromad", Money.format(pl.otherIncome)))
            if (pl.cashDifference != 0L) add(AnswerLine("Kassa farqi", Money.format(pl.cashDifference)))
            add(AnswerLine("Sof foyda", Money.format(pl.netProfit)))
        }
        return VoiceReply("$label: foyda", lines, Routes.PNL, "Foyda-zarar", "Sof foyda ${Money.format(pl.netProfit)}")
    }
}

/** Tanish uchun ishora so'zlar: faol mahsulot nomlari. */
fun List<ProductRow>.hintNames(): List<String> = filter { !it.product.archived }.map { it.product.name }
