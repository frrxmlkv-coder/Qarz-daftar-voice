package uz.qarzdaftar.pro.data

import uz.qarzdaftar.pro.database.AuditDao
import uz.qarzdaftar.pro.database.AuditLogEntity
import javax.inject.Inject
import javax.inject.Singleton

/** Barcha o'zgarishlar audit jurnaliga yoziladi. Yozuvlar o'chirilmaydi. */
@Singleton
class AuditLogger @Inject constructor(private val dao: AuditDao) {
    suspend fun log(entityType: String, entityId: Long, action: String, details: String) =
        dao.insert(AuditLogEntity(entityType = entityType, entityId = entityId, action = action, details = details, actor = uz.qarzdaftar.pro.domain.Session.actorName))

    fun recent() = dao.observeRecent(300)
    /** Audit ekrani uchun: oxirgi 5000 yozuv. */
    fun all() = dao.observeRecent(5000)
    fun forEntity(type: String, id: Long) = dao.observeFor(type, id)

    companion object {
        const val CUSTOMER = "customer"
        const val DEBT = "debt"
        const val PAYMENT = "payment"
        const val SMS = "sms"
        const val SETTINGS = "settings"
        const val CASH = "cash"
        const val STAFF = "staff"
    }
}
