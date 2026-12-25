package uz.qarzdaftar.pro.domain.usecase

import androidx.room.withTransaction
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.PinHasher
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.StaffEntity
import uz.qarzdaftar.pro.domain.Actor
import uz.qarzdaftar.pro.domain.Session
import uz.qarzdaftar.pro.domain.model.Perm
import uz.qarzdaftar.pro.domain.model.Role
import javax.inject.Inject

private fun validPin(pin: String) {
    if (pin.length != 4 || !pin.all { it.isDigit() }) throw ValidationException("PIN 4 ta raqamdan iborat bo'lishi kerak")
}

/** PIN boshqa faol xodimnikiga teng bo'lmasin (aks holda kim kirgani noma'lum bo'ladi). */
private suspend fun ensurePinUnique(db: AppDatabase, pin: String, exceptId: Long) {
    if (db.staff().active().any { it.id != exceptId && PinHasher.verify(pin, it.pinSalt, it.pinHash) })
        throw ValidationException("Bu PIN boshqa xodimda bor — boshqasini tanlang")
}

/** Yangi xodim qo'shish. Egasining PIN-iga tengligini interfeys tekshiradi (egasining PIN-i bazada emas). */
class AddStaffUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    suspend operator fun invoke(name: String, role: Role, pin: String): Result<Long> = runCatching {
        Session.require(Perm.STAFF)
        val n = name.trim()
        if (n.isEmpty()) throw ValidationException("Ismni yozing")
        if (role == Role.OWNER) throw ValidationException("Egasi faqat bitta bo'ladi")
        validPin(pin)
        db.withTransaction {
            if (db.staff().active().any { it.name.equals(n, ignoreCase = true) }) throw ValidationException("Bu ismli xodim bor")
            ensurePinUnique(db, pin, 0)
            val h = PinHasher.hash(pin)
            val id = db.staff().insert(StaffEntity(name = n, role = role, pinSalt = h.salt, pinHash = h.hash))
            audit.log(AuditLogger.STAFF, id, "create", "Xodim qo'shildi: $n (${role.label})")
            id
        }
    }
}

class UpdateStaffUseCase @Inject constructor(private val db: AppDatabase, private val audit: AuditLogger) {
    /** Ism, rol, faollik va (ixtiyoriy) yangi PIN. */
    suspend operator fun invoke(id: Long, name: String, role: Role, active: Boolean, newPin: String?): Result<Unit> = runCatching {
        Session.require(Perm.STAFF)
        val n = name.trim()
        if (n.isEmpty()) throw ValidationException("Ismni yozing")
        if (role == Role.OWNER) throw ValidationException("Egasi faqat bitta bo'ladi")
        db.withTransaction {
            val s = db.staff().get(id) ?: throw ValidationException("Xodim topilmadi")
            var upd = s.copy(name = n, role = role, active = active, updatedAt = Dates.now())
            if (!newPin.isNullOrEmpty()) {
                validPin(newPin)
                ensurePinUnique(db, newPin, id)
                val h = PinHasher.hash(newPin)
                upd = upd.copy(pinSalt = h.salt, pinHash = h.hash)
            }
            if (active && !s.active && newPin.isNullOrEmpty())
                throw ValidationException("Qayta faollashtirish uchun yangi PIN kiriting")
            db.staff().update(upd)
            val changes = buildList {
                if (s.name != n) add("ism: ${s.name} → $n")
                if (s.role != role) add("rol: ${s.role.label} → ${role.label}")
                if (s.active != active) add(if (active) "faollashtirildi" else "faolsizlantirildi")
                if (!newPin.isNullOrEmpty()) add("PIN almashtirildi")
            }
            audit.log(AuditLogger.STAFF, id, "edit", "$n: " + changes.joinToString("; ").ifEmpty { "o'zgarish yo'q" })
        }
    }
}

/** PIN bo'yicha faol xodimni topadi (kirish ekranida). Topilmasa – null. */
class FindStaffByPinUseCase @Inject constructor(private val db: AppDatabase) {
    suspend operator fun invoke(pin: String): Actor? =
        db.staff().active().firstOrNull { PinHasher.verify(pin, it.pinSalt, it.pinHash) }?.let { Actor(it.id, it.name, it.role) }
}
