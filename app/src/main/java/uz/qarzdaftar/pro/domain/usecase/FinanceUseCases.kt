package uz.qarzdaftar.pro.domain.usecase

import androidx.room.withTransaction
import uz.qarzdaftar.pro.domain.Session
import uz.qarzdaftar.pro.domain.model.Perm
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.CashEntryEntity
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import javax.inject.Inject

/**
 * Kassaga yozish. Savdo, qaytarish va qarz to'lovlari o'z tranzaksiyasi ichida shu orqali yozadi –
 * biri yozilmasa, ikkinchisi ham yozilmaydi.
 */
class CashLedger(private val db: AppDatabase) {
    suspend fun post(
        account: CashAccount, direction: CashDirection, category: CashCategory, amount: Long,
        refType: String, refId: Long?, note: String, requestId: String, date: Long = Dates.now(),
    ): Long {
        if (amount <= 0) return 0
        db.finance().byRequest(requestId)?.let { return it.id }
        return db.finance().insert(
            CashEntryEntity(account = account, direction = direction, category = category, amount = amount, refType = refType,
                refId = refId, note = note.trim(), requestId = requestId, date = date)
        )
    }

    /** Manba bekor qilinganda (masalan to'lov) – unga tegishli kassa yozuvlari ham bekor bo'ladi. */
    suspend fun cancelByRef(refType: String, refId: Long, reason: String) {
        db.finance().activeByRef(refType, refId).forEach {
            db.finance().update(it.copy(cancelled = true, cancelReason = reason.trim(), updatedAt = Dates.now()))
        }
    }

    companion object {
        const val REF_SALE = "sale"
        const val REF_RETURN = "return"
        const val REF_PAYMENT = "payment"
        const val REF_MANUAL = "manual"
        const val REF_TRANSFER = "transfer"
        const val REF_COUNT = "count"
        val MANUAL_REFS = setOf(REF_MANUAL, REF_TRANSFER, REF_COUNT)
    }
}

/** Qo'lda kirim yoki xarajat. */
class AddCashEntryUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(
        account: CashAccount, direction: CashDirection, category: CashCategory, amount: Long, date: Long, note: String, requestId: String,
    ): Result<Long> = runCatching {
        Session.require(Perm.FINANCE)
        if (amount <= 0) throw ValidationException("Summa noldan katta bo'lishi kerak")
        if (date > Dates.endOfDay(Dates.today())) throw ValidationException("Sana kelajakda bo'lishi mumkin emas")
        val allowed = if (direction == CashDirection.IN) category.manualIn else category.manualOut
        if (!allowed) throw ValidationException("Bu turni qo'lda tanlab bo'lmaydi")
        db.withTransaction {
            db.finance().byRequest(requestId)?.let { return@withTransaction it.id }
            val id = CashLedger(db).post(account, direction, category, amount, CashLedger.REF_MANUAL, null, note, requestId, date)
            audit.log(AuditLogger.CASH, id, if (direction == CashDirection.IN) "income" else "expense",
                "${account.label}: ${if (direction == CashDirection.IN) "+" else "−"}${Money.format(amount)} — ${category.label}" +
                    (if (note.isNotBlank()) " ($note)" else ""))
            id
        }
    }
}

/** Bir hisobdan boshqasiga o'tkazma (masalan naqdni kartaga topshirish). Foyda-zararga ta'sir qilmaydi. */
class TransferCashUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(from: CashAccount, to: CashAccount, amount: Long, date: Long, note: String, requestId: String): Result<Unit> = runCatching {
        Session.require(Perm.FINANCE)
        if (from == to) throw ValidationException("Hisoblar har xil bo'lishi kerak")
        if (amount <= 0) throw ValidationException("Summa noldan katta bo'lishi kerak")
        if (date > Dates.endOfDay(Dates.today())) throw ValidationException("Sana kelajakda bo'lishi mumkin emas")
        db.withTransaction {
            if (db.finance().byRequest("$requestId-out") != null) return@withTransaction
            val l = CashLedger(db)
            val text = note.ifBlank { "${from.label} → ${to.label}" }
            val outId = l.post(from, CashDirection.OUT, CashCategory.TRANSFER, amount, CashLedger.REF_TRANSFER, null, text, "$requestId-out", date)
            l.post(to, CashDirection.IN, CashCategory.TRANSFER, amount, CashLedger.REF_TRANSFER, outId, text, "$requestId-in", date)
            audit.log(AuditLogger.CASH, outId, "transfer", "${from.label} → ${to.label}: ${Money.format(amount)}")
        }
    }
}

/**
 * Kassa sanog'i: sanalgan pulni kiritasiz, ilova hisobdagi qoldiq bilan farqini yozadi.
 * Natija – yozilgan farq (+ ortiqcha, − kamomad, 0 – farq yo'q).
 */
class CashCountUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(account: CashAccount, counted: Long, note: String, requestId: String): Result<Long> = runCatching {
        Session.require(Perm.FINANCE)
        if (counted < 0) throw ValidationException("Summa manfiy bo'lishi mumkin emas")
        db.withTransaction {
            db.finance().byRequest(requestId)?.let { return@withTransaction it.signed }
            val balance = db.finance().balance(account.name)
            val diff = counted - balance
            if (diff == 0L) {
                audit.log(AuditLogger.CASH, 0, "count", "${account.label}: sanoq ${Money.format(counted)}, farq yo'q")
                return@withTransaction 0L
            }
            val dir = if (diff > 0) CashDirection.IN else CashDirection.OUT
            val id = CashLedger(db).post(account, dir, CashCategory.ADJUSTMENT, kotlin.math.abs(diff), CashLedger.REF_COUNT, null,
                note.ifBlank { "Sanoq: ${Money.format(counted)}, hisobda ${Money.format(balance)}" }, requestId)
            audit.log(AuditLogger.CASH, id, "count",
                "${account.label}: hisobda ${Money.format(balance)}, sanoq ${Money.format(counted)} — ${if (diff > 0) "ortiqcha" else "kamomad"} ${Money.format(kotlin.math.abs(diff))}")
            diff
        }
    }
}

/** Qo'lda kiritilgan yozuvni bekor qilish. Savdo va to'lov yozuvlari o'z manbasidan bekor qilinadi. */
class CancelCashEntryUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(id: Long, reason: String): Result<Unit> = runCatching {
        Session.require(Perm.FINANCE)
        if (reason.isBlank()) throw ValidationException("Sababini yozing")
        db.withTransaction {
            val e = db.finance().entry(id) ?: throw ValidationException("Yozuv topilmadi")
            if (e.cancelled) return@withTransaction
            if (e.refType !in CashLedger.MANUAL_REFS)
                throw ValidationException("Bu yozuv savdo yoki to'lovdan avtomatik yozilgan — o'sha joyda bekor qiling")
            val group = if (e.refType == CashLedger.REF_TRANSFER) {
                val base = e.requestId.removeSuffix("-out").removeSuffix("-in")
                listOfNotNull(db.finance().byRequest("$base-out"), db.finance().byRequest("$base-in"))
            } else listOf(e)
            group.forEach { db.finance().update(it.copy(cancelled = true, cancelReason = reason.trim(), updatedAt = Dates.now())) }
            audit.log(AuditLogger.CASH, e.id, "cancel", "${e.category.label} ${Money.format(e.amount)} bekor qilindi. Sabab: $reason")
        }
    }
}
