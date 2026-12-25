package uz.qarzdaftar.pro.domain.usecase

import androidx.room.withTransaction
import uz.qarzdaftar.pro.domain.Session
import uz.qarzdaftar.pro.domain.model.Perm
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.domain.DebtCalculator
import javax.inject.Inject

object Phone {
    /** Raqamni tozalaydi: "90 123-45-67" -> "+998901234567". Bo'sh bo'lsa bo'sh qaytaradi. */
    fun normalize(raw: String): String {
        val d = raw.filter { it.isDigit() }
        return when {
            d.isEmpty() -> ""
            d.length == 9 -> "+998$d"
            d.length == 12 && d.startsWith("998") -> "+$d"
            raw.trim().startsWith("+") -> "+$d"
            else -> d
        }
    }

    fun isValid(normalized: String) = normalized.isEmpty() || normalized.filter { it.isDigit() }.length in 7..15
}

class SaveCustomerUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(c: CustomerEntity): Result<Long> = runCatching {
        val name = c.name.trim().replace(Regex("\\s+"), " ")
        if (name.isEmpty()) throw ValidationException("Ismni kiriting")
        val phone = Phone.normalize(c.phone)
        val phone2 = Phone.normalize(c.phone2)
        if (!Phone.isValid(phone) || !Phone.isValid(phone2)) throw ValidationException("Telefon raqami noto'g'ri")
        val clean = c.copy(name = name, phone = phone, phone2 = phone2, address = c.address.trim(), note = c.note.trim())
        db.withTransaction {
            if (c.id == 0L) {
                val id = db.customers().insert(clean.copy(createdAt = Dates.now(), updatedAt = Dates.now()))
                audit.log(AuditLogger.CUSTOMER, id, "create", "$name ${phone}".trim())
                id
            } else {
                val old = db.customers().get(c.id) ?: throw ValidationException("Mijoz topilmadi")
                db.customers().update(clean.copy(createdAt = old.createdAt, updatedAt = Dates.now()))
                val changes = buildList {
                    if (old.name != name) add("ism: ${old.name} → $name")
                    if (old.phone != phone) add("tel: ${old.phone} → $phone")
                    if (old.address != clean.address) add("manzil o'zgardi")
                    if (old.groupId != clean.groupId) add("guruh o'zgardi")
                    if (old.smsEnabled != clean.smsEnabled) add("SMS: ${if (clean.smsEnabled) "yoqildi" else "o'chirildi"}")
                }
                audit.log(AuditLogger.CUSTOMER, c.id, "edit", changes.joinToString("; ").ifEmpty { "o'zgarishsiz" })
                c.id
            }
        }
    }
}

class ArchiveCustomerUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(id: Long, archived: Boolean): Result<Unit> = runCatching {
        Session.require(Perm.DEBT_EDIT)
        val c = db.customers().get(id) ?: throw ValidationException("Mijoz topilmadi")
        db.customers().update(c.copy(archived = archived, updatedAt = Dates.now()))
        audit.log(AuditLogger.CUSTOMER, id, if (archived) "archive" else "unarchive", c.name)
    }
}

/** Mijozni o'chirish – faqat ochiq qarzi bo'lmasa. Yozuv bazada qoladi (deletedAt), tiklash mumkin. */
class DeleteCustomerUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(id: Long): Result<Unit> = runCatching {
        Session.require(Perm.DEBT_EDIT)
        db.withTransaction {
            val c = db.customers().get(id) ?: throw ValidationException("Mijoz topilmadi")
            val open = db.debts().allDebts().filter { it.customerId == id }.any { d ->
                DebtCalculator.compute(d, c.name, db.debts().activePayments(d.id)).isOpen
            }
            if (open) throw ValidationException("Mijozda ochiq qarz bor. Avval qarzlarni yoping yoki arxivlang")
            db.customers().update(c.copy(deletedAt = Dates.now(), updatedAt = Dates.now()))
            audit.log(AuditLogger.CUSTOMER, id, "delete", c.name)
        }
    }
}

class RestoreCustomerUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(id: Long): Result<Unit> = runCatching {
        val c = db.customers().get(id) ?: throw ValidationException("Mijoz topilmadi")
        db.customers().update(c.copy(deletedAt = null, updatedAt = Dates.now()))
        audit.log(AuditLogger.CUSTOMER, id, "restore", c.name)
    }
}
