package uz.qarzdaftar.pro.domain.usecase

import androidx.room.withTransaction
import uz.qarzdaftar.pro.domain.Session
import uz.qarzdaftar.pro.domain.model.Perm
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.database.ReturnEntity
import uz.qarzdaftar.pro.database.SaleEntity
import uz.qarzdaftar.pro.database.SaleItemEntity
import uz.qarzdaftar.pro.database.StockMovementEntity
import uz.qarzdaftar.pro.domain.DebtCalculator
import uz.qarzdaftar.pro.domain.SaleMath
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.MovementType
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.model.RefundMode
import javax.inject.Inject

const val AUDIT_PRODUCT = "product"
const val AUDIT_SALE = "sale"

class SaveProductUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    /** initialStockMilli – faqat yangi mahsulot uchun (kirim harakati sifatida yoziladi). */
    suspend operator fun invoke(p: ProductEntity, initialStockMilli: Long, requestId: String): Result<Long> = runCatching {
        Session.require(Perm.PRODUCTS)
        val name = p.name.trim().replace(Regex("\\s+"), " ")
        if (name.isEmpty()) throw ValidationException("Mahsulot nomini kiriting")
        if (p.salePrice < 0 || p.costPrice < 0) throw ValidationException("Narx manfiy bo'lishi mumkin emas")
        if (initialStockMilli < 0 || p.minStockMilli < 0) throw ValidationException("Miqdor manfiy bo'lishi mumkin emas")
        val barcode = p.barcode.trim()
        db.withTransaction {
            if (barcode.isNotEmpty()) {
                val other = db.catalog().productByBarcode(barcode)
                if (other != null && other.id != p.id) throw ValidationException("Bu shtrix-kod «${other.name}» mahsulotiga biriktirilgan")
            }
            if (p.id == 0L) {
                val id = db.catalog().insertProduct(p.copy(name = name, barcode = barcode, stockMilli = 0, createdAt = Dates.now(), updatedAt = Dates.now()))
                if (initialStockMilli > 0) {
                    db.catalog().insertMovement(
                        StockMovementEntity(productId = id, type = MovementType.IN, qtyMilli = initialStockMilli, unitCost = p.costPrice,
                            note = "Boshlang'ich qoldiq", requestId = "$requestId-init")
                    )
                    db.catalog().updateProduct(db.catalog().product(id)!!.copy(stockMilli = initialStockMilli))
                }
                audit.log(AUDIT_PRODUCT, id, "create", "$name: narx ${Money.format(p.salePrice)}, qoldiq ${SaleMath.formatQty(initialStockMilli, p.unit)}")
                id
            } else {
                val old = db.catalog().product(p.id) ?: throw ValidationException("Mahsulot topilmadi")
                // Qoldiq faqat harakatlar orqali o'zgaradi
                db.catalog().updateProduct(p.copy(name = name, barcode = barcode, stockMilli = old.stockMilli, createdAt = old.createdAt, updatedAt = Dates.now()))
                val changes = buildList {
                    if (old.name != name) add("nom: ${old.name} → $name")
                    if (old.salePrice != p.salePrice) add("narx: ${Money.format(old.salePrice)} → ${Money.format(p.salePrice)}")
                    if (old.costPrice != p.costPrice) add("tannarx: ${Money.format(old.costPrice)} → ${Money.format(p.costPrice)}")
                    if (old.archived != p.archived) add(if (p.archived) "arxivlandi" else "arxivdan chiqarildi")
                }
                audit.log(AUDIT_PRODUCT, p.id, "edit", changes.joinToString("; ").ifEmpty { "ma'lumotlar yangilandi" })
                p.id
            }
        }
    }
}

/**
 * O'rtacha og'irlikdagi tannarx: (eskiTannarx·eskiQoldiq + yangiTannarx·kirim) / (eskiQoldiq + kirim).
 * Miqdorlar milli-birlikda bo'lgani uchun ko'paytma Long chegarasidan oshishi mumkin – BigInteger bilan hisoblanadi.
 */
internal fun weightedCost(oldCost: Long, oldQtyMilli: Long, newCost: Long, newQtyMilli: Long): Long {
    val b = java.math.BigInteger::valueOf
    val total = b(oldCost).multiply(b(oldQtyMilli)).add(b(newCost).multiply(b(newQtyMilli)))
    return total.divide(b(oldQtyMilli + newQtyMilli)).toLong()
}

/** Ombor harakati: kirim, chiqim yoki inventarizatsiya (haqiqiy qoldiqni kiritish). */
class StockMoveUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(
        productId: Long, type: MovementType, qtyMilli: Long, unitCost: Long, note: String, requestId: String,
    ): Result<Long> = runCatching {
        Session.require(Perm.PRODUCTS)
        if (type !in setOf(MovementType.IN, MovementType.OUT, MovementType.ADJUST)) throw ValidationException("Noto'g'ri harakat turi")
        if (qtyMilli < 0 || (type != MovementType.ADJUST && qtyMilli == 0L)) throw ValidationException("Miqdorni kiriting")
        db.withTransaction {
            db.catalog().movementByRequest(requestId)?.let { return@withTransaction it.id }
            val p = db.catalog().product(productId) ?: throw ValidationException("Mahsulot topilmadi")
            val delta = when (type) {
                MovementType.IN -> qtyMilli
                MovementType.OUT -> {
                    if (qtyMilli > p.stockMilli) throw ValidationException("Omborda faqat ${SaleMath.formatQty(p.stockMilli, p.unit)} bor")
                    -qtyMilli
                }
                else -> qtyMilli - p.stockMilli // inventarizatsiya: haqiqiy qoldiq
            }
            if (delta == 0L && type == MovementType.ADJUST) {
                audit.log(AUDIT_PRODUCT, p.id, "inventory", "Inventarizatsiya: farq yo'q (${SaleMath.formatQty(p.stockMilli, p.unit)})")
                return@withTransaction 0L
            }
            val id = db.catalog().insertMovement(
                StockMovementEntity(productId = productId, type = type, qtyMilli = delta, unitCost = unitCost, note = note.trim(), requestId = requestId)
            )
            // Kirimda tannarx o'rtacha og'irlik bilan yangilanadi
            val newCost = if (type == MovementType.IN && unitCost > 0) {
                val oldQty = p.stockMilli.coerceAtLeast(0)
                if (oldQty == 0L || p.costPrice == 0L) unitCost
                else weightedCost(p.costPrice, oldQty, unitCost, qtyMilli)
            } else p.costPrice
            db.catalog().updateProduct(p.copy(stockMilli = p.stockMilli + delta, costPrice = newCost, updatedAt = Dates.now()))
            audit.log(
                AUDIT_PRODUCT, p.id, type.name.lowercase(),
                "${type.label}: ${p.name} ${if (delta >= 0) "+" else ""}${SaleMath.formatQty(delta)} ${p.unit.label}. " +
                    "Qoldiq ${SaleMath.formatQty(p.stockMilli)} → ${SaleMath.formatQty(p.stockMilli + delta)}" + (if (note.isNotBlank()) ". $note" else ""),
            )
            id
        }
    }
}

data class CartLine(
    val productId: Long?,
    val name: String,
    val unit: ProductUnit,
    val qtyMilli: Long,
    val price: Long,
    val costPrice: Long,
) {
    val total get() = SaleMath.lineTotal(price, qtyMilli)
}

data class NewSale(
    val lines: List<CartLine>,
    val discount: Long,
    val customerId: Long?,
    val paidCash: Long,
    val paidCard: Long,
    val debtAmount: Long,
    val dueDate: Long?,
    val note: String,
    val source: String = "manual",
    val requestId: String,
)

/**
 * Savdo – bitta tranzaksiyada: savdo va qatorlar yoziladi, ombor kamayadi,
 * nasiya qismi mijoz qarziga qo'shiladi, audit yoziladi.
 */
class CreateSaleUseCase @Inject constructor(
    private val db: AppDatabase,
    private val audit: AuditLogger,
    private val createDebt: CreateDebtUseCase,
) {
    suspend operator fun invoke(s: NewSale): Result<Long> = runCatching {
        Session.require(Perm.SELL)
        if (s.lines.isEmpty()) throw ValidationException("Savatcha bo'sh")
        if (s.lines.any { it.qtyMilli <= 0 }) throw ValidationException("Miqdor noldan katta bo'lishi kerak")
        if (s.lines.any { it.price < 0 }) throw ValidationException("Narx manfiy bo'lishi mumkin emas")
        val subtotal = s.lines.sumOf { it.total }
        if (s.discount < 0 || s.discount > subtotal) throw ValidationException("Chegirma noto'g'ri")
        val total = subtotal - s.discount
        if (s.paidCash < 0 || s.paidCard < 0 || s.debtAmount < 0) throw ValidationException("To'lov summalari manfiy bo'lishi mumkin emas")
        if (s.paidCash + s.paidCard + s.debtAmount != total)
            throw ValidationException("To'lovlar yig'indisi (${Money.format(s.paidCash + s.paidCard + s.debtAmount)}) jami summaga (${Money.format(total)}) teng emas")
        if (s.debtAmount > 0 && s.customerId == null) throw ValidationException("Nasiya uchun mijozni tanlang")

        db.withTransaction {
            db.sales().saleByRequest(s.requestId)?.let { return@withTransaction it.id }
            // Ombor qoldig'ini tekshirish (bir mahsulot bir necha qatorda bo'lsa – jamlab)
            val need = s.lines.filter { it.productId != null }.groupBy { it.productId!! }.mapValues { (_, l) -> l.sumOf { it.qtyMilli } }
            val products = need.keys.associateWith { db.catalog().product(it) ?: throw ValidationException("Mahsulot topilmadi") }
            need.forEach { (pid, q) ->
                val p = products.getValue(pid)
                if (q > p.stockMilli) throw ValidationException("«${p.name}» omborda yetarli emas: bor ${SaleMath.formatQty(p.stockMilli, p.unit)}")
            }
            val costKnown = s.lines.all { it.costPrice > 0 || it.price == 0L }
            val costTotal = s.lines.sumOf { SaleMath.lineTotal(it.costPrice, it.qtyMilli) }
            val receipt = db.sales().maxReceipt() + 1
            val saleId = db.sales().insertSale(
                SaleEntity(
                    receiptNo = receipt, customerId = s.customerId, subtotal = subtotal, discount = s.discount, total = total,
                    paidCash = s.paidCash, paidCard = s.paidCard, debtAmount = s.debtAmount, costTotal = costTotal, costKnown = costKnown,
                    note = s.note.trim(), source = s.source, requestId = s.requestId, staffName = Session.actorName,
                )
            )
            s.lines.forEachIndexed { i, l ->
                db.sales().insertItem(
                    SaleItemEntity(saleId = saleId, productId = l.productId, name = l.name, unit = l.unit, qtyMilli = l.qtyMilli,
                        price = l.price, costPrice = l.costPrice, lineTotal = l.total)
                )
                if (l.productId != null) {
                    db.catalog().insertMovement(
                        StockMovementEntity(productId = l.productId, type = MovementType.SALE, qtyMilli = -l.qtyMilli, unitCost = l.costPrice,
                            saleId = saleId, note = "Chek №$receipt", requestId = "${s.requestId}-m$i")
                    )
                    val p = db.catalog().product(l.productId)!!
                    db.catalog().updateProduct(p.copy(stockMilli = p.stockMilli - l.qtyMilli, updatedAt = Dates.now()))
                }
            }
            if (s.debtAmount > 0) {
                val debtId = createDebt(
                    NewDebt(
                        customerId = s.customerId!!, direction = DebtDirection.GIVEN, principal = s.debtAmount, date = Dates.now(),
                        dueDate = s.dueDate, note = "Nasiya savdo, chek №$receipt", source = "sale", requestId = "${s.requestId}-debt",
                    )
                ).getOrThrow()
                db.sales().updateSale(db.sales().sale(saleId)!!.copy(debtId = debtId))
            }
            val cash = CashLedger(db)
            cash.post(CashAccount.CASH, CashDirection.IN, CashCategory.SALE, s.paidCash, CashLedger.REF_SALE, saleId, "Chek №$receipt", "${s.requestId}-cash")
            cash.post(CashAccount.CARD, CashDirection.IN, CashCategory.SALE, s.paidCard, CashLedger.REF_SALE, saleId, "Chek №$receipt", "${s.requestId}-card")
            audit.log(
                AUDIT_SALE, saleId, "create",
                "Chek №$receipt: ${Money.format(total)} (naqd ${Money.format(s.paidCash)}, karta ${Money.format(s.paidCard)}, nasiya ${Money.format(s.debtAmount)})" +
                    (if (s.discount > 0) ", chegirma ${Money.format(s.discount)}" else ""),
            )
            saleId
        }
    }
}

/**
 * Mahsulotni qaytarish: tovar omborga qaytadi, pul naqd qaytariladi yoki nasiya qarzidan ayiriladi.
 */
class ReturnSaleItemUseCase @Inject constructor(
    private val db: AppDatabase,
    private val audit: AuditLogger,
    private val addPayment: AddPaymentUseCase,
) {
    suspend operator fun invoke(saleItemId: Long, qtyMilli: Long, mode: RefundMode, note: String, requestId: String): Result<Long> = runCatching {
        Session.require(Perm.RETURN)
        if (qtyMilli <= 0) throw ValidationException("Qaytariladigan miqdorni kiriting")
        db.withTransaction {
            db.sales().returnByRequest(requestId)?.let { return@withTransaction it.amount }
            val item = db.sales().item(saleItemId) ?: throw ValidationException("Savdo qatori topilmadi")
            val sale = db.sales().sale(item.saleId) ?: throw ValidationException("Savdo topilmadi")
            val left = item.qtyMilli - item.returnedMilli
            if (qtyMilli > left) throw ValidationException("Ko'pi bilan ${SaleMath.formatQty(left, item.unit)} qaytarish mumkin")
            val amount = SaleMath.refundAmount(item.lineTotal, item.qtyMilli, qtyMilli, sale.subtotal, sale.discount)
            val cost = SaleMath.lineTotal(item.costPrice, qtyMilli)

            if (mode == RefundMode.DEBT) {
                val debtId = sale.debtId ?: throw ValidationException("Bu savdoda nasiya yo'q — naqd qaytaring")
                val debt = db.debts().getDebt(debtId) ?: throw ValidationException("Nasiya qarzi topilmadi")
                val remaining = DebtCalculator.compute(debt, "", db.debts().activePayments(debtId)).remaining
                if (amount > remaining) throw ValidationException("Nasiya qoldig'i (${Money.format(remaining)}) qaytariladigan summadan kam — naqd qaytaring")
                addPayment(debtId, amount, Dates.now(), "Tovar qaytarildi (chek №${sale.receiptNo})", "$requestId-pay", "return").getOrThrow()
            }
            val rid = db.sales().insertReturn(
                ReturnEntity(saleId = sale.id, saleItemId = item.id, productId = item.productId, qtyMilli = qtyMilli, amount = amount,
                    costAmount = cost, refundMode = mode, note = note.trim(), requestId = requestId)
            )
            if (mode == RefundMode.CASH) {
                CashLedger(db).post(CashAccount.CASH, CashDirection.OUT, CashCategory.REFUND, amount, CashLedger.REF_RETURN, rid,
                    "Qaytarish, chek №${sale.receiptNo}: ${item.name}", "$requestId-cash")
            }
            db.sales().updateItem(item.copy(returnedMilli = item.returnedMilli + qtyMilli))
            if (item.productId != null) {
                db.catalog().product(item.productId)?.let { p ->
                    db.catalog().insertMovement(
                        StockMovementEntity(productId = p.id, type = MovementType.RETURN, qtyMilli = qtyMilli, unitCost = item.costPrice,
                            saleId = sale.id, note = "Qaytarish, chek №${sale.receiptNo}", requestId = "$requestId-m")
                    )
                    db.catalog().updateProduct(p.copy(stockMilli = p.stockMilli + qtyMilli, updatedAt = Dates.now()))
                }
            }
            audit.log(AUDIT_SALE, sale.id, "return",
                "Chek №${sale.receiptNo}: ${item.name} ${SaleMath.formatQty(qtyMilli, item.unit)} qaytarildi, ${Money.format(amount)} — ${mode.label}")
            rid
            amount
        }
    }
}
