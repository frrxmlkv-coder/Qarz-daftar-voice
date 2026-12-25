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
import uz.qarzdaftar.pro.database.DebtEntity
import uz.qarzdaftar.pro.database.DebtPaymentEntity
import uz.qarzdaftar.pro.domain.DebtCalculator
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.InterestType
import javax.inject.Inject

/** Foydalanuvchiga ko'rsatiladigan xato. */
class ValidationException(message: String) : Exception(message)

data class NewDebt(
    val customerId: Long,
    val direction: DebtDirection,
    val principal: Long,
    val date: Long,
    val dueDate: Long?,
    val note: String,
    val interestType: InterestType = InterestType.NONE,
    val interestRateBp: Long = 0,
    val source: String = "manual",
    val requestId: String,
    /** Bo'lib to'lash jadvali: (muddat millis, summa). Bo'sh – oddiy qarz. */
    val installments: List<Pair<Long, Long>> = emptyList(),
)

class CreateDebtUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(n: NewDebt): Result<Long> = runCatching {
        Session.require(Perm.NEW_DEBT)
        if (n.principal <= 0) throw ValidationException("Summa noldan katta bo'lishi kerak")
        if (n.principal > 1_000_000_000_000L) throw ValidationException("Summa juda katta")
        if (n.date > Dates.endOfDay(Dates.today())) throw ValidationException("Qarz sanasi kelajakda bo'lishi mumkin emas")
        if (n.dueDate != null && Dates.toLocalDate(n.dueDate).isBefore(Dates.toLocalDate(n.date)))
            throw ValidationException("Qaytarish muddati qarz sanasidan oldin bo'lishi mumkin emas")
        if (n.interestType != InterestType.NONE && n.interestRateBp <= 0)
            throw ValidationException("Foiz stavkasini kiriting")
        if (n.installments.isNotEmpty()) {
            if (n.installments.sumOf { it.second } != n.principal) throw ValidationException("Bo'laklar yig'indisi qarz summasiga teng emas")
            if (n.installments.any { it.second <= 0 }) throw ValidationException("Har bir bo'lak summasi musbat bo'lishi kerak")
            if (n.installments.any { Dates.toLocalDate(it.first).isBefore(Dates.toLocalDate(n.date)) })
                throw ValidationException("Bo'lak muddati qarz sanasidan oldin bo'lishi mumkin emas")
        }
        val finalDue = n.installments.maxOfOrNull { it.first } ?: n.dueDate
        db.withTransaction {
            db.debts().debtByRequest(n.requestId)?.let { return@withTransaction it.id } // takroriy bosish
            db.customers().get(n.customerId) ?: throw ValidationException("Mijoz topilmadi")
            val id = db.debts().insertDebt(
                DebtEntity(
                    customerId = n.customerId, direction = n.direction, principal = n.principal,
                    date = n.date, dueDate = finalDue, note = n.note.trim(),
                    interestType = if (n.interestRateBp > 0) n.interestType else InterestType.NONE,
                    interestRateBp = if (n.interestType == InterestType.NONE) 0 else n.interestRateBp,
                    source = n.source, requestId = n.requestId,
                )
            )
            if (id <= 0) return@withTransaction db.debts().debtByRequest(n.requestId)!!.id
            if (n.installments.isNotEmpty()) {
                db.extras().insertInstallments(n.installments.sortedBy { it.first }.mapIndexed { i, (due, amt) ->
                    uz.qarzdaftar.pro.database.DebtInstallmentEntity(debtId = id, seq = i + 1, dueDate = due, amount = amt)
                })
            }
            audit.log(
                AuditLogger.DEBT, id, "create",
                "${n.direction.label}: ${Money.format(n.principal)}, sana ${Dates.formatDay(n.date)}" +
                    (finalDue?.let { ", muddat ${Dates.formatDay(it)}" } ?: "") +
                    (if (n.installments.isNotEmpty()) ", ${n.installments.size} bo'lakka bo'lingan" else "") + ", manba: ${n.source}",
            )
            id
        }
    }
}

data class PaymentResult(val paymentId: Long, val remainingAfter: Long, val closed: Boolean)

class AddPaymentUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(
        debtId: Long, amount: Long, date: Long, note: String, requestId: String, source: String = "manual",
        account: CashAccount = CashAccount.CASH,
    ): Result<PaymentResult> = runCatching {
        Session.require(if (source == "return") Perm.RETURN else Perm.PAYMENT)
        if (amount <= 0) throw ValidationException("To'lov summasi noldan katta bo'lishi kerak")
        if (date > Dates.endOfDay(Dates.today())) throw ValidationException("To'lov sanasi kelajakda bo'lishi mumkin emas")
        db.withTransaction {
            val debt = db.debts().getDebt(debtId) ?: throw ValidationException("Qarz topilmadi")
            val existing = db.debts().paymentByRequest(requestId)
            if (existing != null) {
                val st = DebtCalculator.compute(debt, "", db.debts().activePayments(debtId))
                return@withTransaction PaymentResult(existing.id, st.remaining, st.remaining <= 0)
            }
            if (debt.cancelled) throw ValidationException("Bekor qilingan qarzga to'lov qabul qilinmaydi")
            if (Dates.toLocalDate(date).isBefore(Dates.toLocalDate(debt.date)))
                throw ValidationException("To'lov sanasi qarz sanasidan oldin bo'lishi mumkin emas")
            val before = DebtCalculator.compute(debt, "", db.debts().activePayments(debtId))
            if (before.remaining <= 0) throw ValidationException("Bu qarz allaqachon yopilgan")
            if (amount > before.remaining)
                throw ValidationException("To'lov qoldiqdan (${Money.format(before.remaining)}) ko'p bo'lishi mumkin emas")
            val id = db.debts().insertPayment(
                DebtPaymentEntity(debtId = debtId, amount = amount, date = date, note = note.trim(), source = source, requestId = requestId)
            )
            // Pul kassaga tushadi (qarz berganlarga) yoki kassadan chiqadi (o'zim qaytarganda).
            // Tovar qaytarish hisobiga yopilgan qism pul emas – kassaga yozilmaydi.
            if (source != "return") {
                CashLedger(db).post(
                    account, if (debt.direction == DebtDirection.GIVEN) CashDirection.IN else CashDirection.OUT, CashCategory.DEBT_PAYMENT,
                    amount, CashLedger.REF_PAYMENT, id, note.ifBlank { "Qarz #$debtId to'lovi" }, "$requestId-cash", date,
                )
            }
            val after = DebtCalculator.compute(debt, "", db.debts().activePayments(debtId))
            audit.log(
                AuditLogger.PAYMENT, id, "create",
                "Qarz #$debtId: ${Money.format(amount)} to'landi. Qoldiq ${Money.format(before.remaining)} → ${Money.format(after.remaining)}",
            )
            if (after.remaining <= 0) audit.log(AuditLogger.DEBT, debtId, "closed", "Qarz to'liq yopildi")
            PaymentResult(id, after.remaining, after.remaining <= 0)
        }
    }
}

class ReversePaymentUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(paymentId: Long, reason: String): Result<Unit> = runCatching {
        Session.require(Perm.DEBT_EDIT)
        if (reason.isBlank()) throw ValidationException("Sababini yozing")
        db.withTransaction {
            val p = db.debts().getPayment(paymentId) ?: throw ValidationException("To'lov topilmadi")
            if (p.reversed) return@withTransaction
            db.debts().updatePayment(p.copy(reversed = true, reverseReason = reason.trim(), updatedAt = Dates.now()))
            CashLedger(db).cancelByRef(CashLedger.REF_PAYMENT, p.id, reason)
            audit.log(AuditLogger.PAYMENT, p.id, "reverse", "${Money.format(p.amount)} to'lov bekor qilindi. Sabab: $reason")
        }
    }
}

class CancelDebtUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(debtId: Long, reason: String): Result<Unit> = runCatching {
        Session.require(Perm.DEBT_EDIT)
        if (reason.isBlank()) throw ValidationException("Sababini yozing")
        db.withTransaction {
            val d = db.debts().getDebt(debtId) ?: throw ValidationException("Qarz topilmadi")
            if (d.cancelled) return@withTransaction
            db.debts().updateDebt(d.copy(cancelled = true, cancelReason = reason.trim(), updatedAt = Dates.now()))
            audit.log(AuditLogger.DEBT, d.id, "cancel", "${Money.format(d.principal)} qarz bekor qilindi. Sabab: $reason")
        }
    }
}

class UpdateDebtTermsUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(debtId: Long, dueDate: Long?, note: String): Result<Unit> = runCatching {
        Session.require(Perm.DEBT_EDIT)
        db.withTransaction {
            val d = db.debts().getDebt(debtId) ?: throw ValidationException("Qarz topilmadi")
            if (dueDate != null && Dates.toLocalDate(dueDate).isBefore(Dates.toLocalDate(d.date)))
                throw ValidationException("Muddat qarz sanasidan oldin bo'lishi mumkin emas")
            db.debts().updateDebt(d.copy(dueDate = dueDate, note = note.trim(), updatedAt = Dates.now()))
            audit.log(
                AuditLogger.DEBT, d.id, "edit",
                "Muddat: ${d.dueDate?.let(Dates::formatDay) ?: "—"} → ${dueDate?.let(Dates::formatDay) ?: "—"}; izoh: «${d.note}» → «${note.trim()}»",
            )
        }
    }
}

data class CustomerPaymentResult(val allocated: List<Pair<Long, Long>>, val remainingAfter: Long)

/**
 * Mijozning bir nechta ochiq qarziga to'lov: eng eski (yoki muddati o'tgan) qarzdan boshlab taqsimlanadi.
 * Barchasi bitta tranzaksiyada.
 */
class PayCustomerDebtsUseCase @Inject constructor(
    private val db: AppDatabase,
    private val addPayment: AddPaymentUseCase,
) {
    suspend operator fun invoke(
        customerId: Long, direction: DebtDirection, amount: Long, date: Long, note: String, requestId: String, source: String = "manual",
        account: CashAccount = CashAccount.CASH,
    ): Result<CustomerPaymentResult> = runCatching {
        if (amount <= 0) throw ValidationException("To'lov summasi noldan katta bo'lishi kerak")
        db.withTransaction {
            val open = db.debts().allDebts()
                .filter { it.customerId == customerId && it.direction == direction && !it.cancelled }
                .map { it to DebtCalculator.compute(it, "", db.debts().activePayments(it.id)) }
                .filter { it.second.remaining > 0 }
                .sortedWith(compareBy({ it.first.dueDate ?: Long.MAX_VALUE }, { it.first.date }))
            val total = open.sumOf { it.second.remaining }
            // Takroriy so'rov: allaqachon bajarilgan bo'lsa qayta yozmaymiz
            if (db.debts().paymentByRequest("$requestId-0") != null) {
                return@withTransaction CustomerPaymentResult(emptyList(), total)
            }
            if (open.isEmpty()) throw ValidationException("Bu mijozda ochiq qarz yo'q")
            if (amount > total) throw ValidationException("To'lov umumiy qoldiqdan (${Money.format(total)}) ko'p")
            var left = amount
            val allocated = mutableListOf<Pair<Long, Long>>()
            open.forEachIndexed { i, (debt, st) ->
                if (left <= 0) return@forEachIndexed
                val part = minOf(left, st.remaining)
                addPayment(debt.id, part, date, note, "$requestId-$i", source, account).getOrThrow()
                allocated += debt.id to part
                left -= part
            }
            CustomerPaymentResult(allocated, total - amount)
        }
    }
}
