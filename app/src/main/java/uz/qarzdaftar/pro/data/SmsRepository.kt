package uz.qarzdaftar.pro.data

import kotlinx.coroutines.flow.Flow
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.database.SmsDao
import uz.qarzdaftar.pro.database.SmsLogEntity
import uz.qarzdaftar.pro.database.SmsTemplateEntity
import uz.qarzdaftar.pro.domain.model.SmsType
import javax.inject.Inject
import javax.inject.Singleton

data class SmsDraft(
    val customerId: Long,
    val debtId: Long?,
    val type: SmsType,
    val phone: String,
    val body: String,
    /** Shu turdagi SMS oxirgi 24 soatda allaqachon yuborilganmi. */
    val alreadySentRecently: Boolean,
    /** true – SMS ilovasini ochmasdan, to'g'ridan-to'g'ri yuboriladi. */
    val autoSend: Boolean = false,
)

@Singleton
class SmsRepository @Inject constructor(
    private val dao: SmsDao,
    private val audit: AuditLogger,
    private val sender: SmsSender,
    private val settings: SettingsRepository,
) {
    /** Avtomatik yuborish yoqilgan va ruxsat berilganmi. */
    suspend fun canAutoSend(): Boolean = settings.current().smsAutoSend && sender.hasPermission()

    /** To'g'ridan-to'g'ri yuborish va tarixga yozish. */
    suspend fun sendDirect(d: SmsDraft, body: String): Result<Int> =
        sender.send(d.phone, body).onSuccess { dao.insertLog(SmsLogEntity(customerId = d.customerId, debtId = d.debtId, type = d.type, phone = d.phone, body = body)) }

    suspend fun sentWithin(customerId: Long, type: SmsType, millis: Long): Boolean =
        dao.countAnySince(customerId, type, System.currentTimeMillis() - millis) > 0

    fun templates(): Flow<List<SmsTemplateEntity>> = dao.observeTemplates()
    fun logs(): Flow<List<SmsLogEntity>> = dao.observeLogs()

    suspend fun ensureDefaults() {
        val existing = dao.allTemplates().map { it.type }.toSet()
        DEFAULTS.filterKeys { it !in existing }.forEach { (type, body) ->
            dao.upsertTemplate(SmsTemplateEntity(type = type, body = body))
        }
    }

    suspend fun saveTemplate(t: SmsTemplateEntity, body: String) {
        dao.upsertTemplate(t.copy(body = body, updatedAt = System.currentTimeMillis()))
        audit.log(AuditLogger.SMS, t.id, "template_edit", "${t.type.label}: $body")
    }

    suspend fun resetTemplate(t: SmsTemplateEntity) = saveTemplate(t, DEFAULTS.getValue(t.type))

    suspend fun prepare(
        type: SmsType, customerId: Long, debtId: Long?, phone: String,
        name: String, amount: Long, remaining: Long, dueDate: Long?, shop: String,
    ): SmsDraft {
        val template = dao.template(type)?.body ?: DEFAULTS.getValue(type)
        val body = render(template, name, amount, remaining, dueDate, shop)
        val recent = dao.countSince(customerId, debtId, type, System.currentTimeMillis() - 24 * 3600_000L) > 0
        return SmsDraft(customerId, debtId, type, phone, body, recent, canAutoSend())
    }

    suspend fun logSent(d: SmsDraft, finalBody: String) {
        dao.insertLog(SmsLogEntity(customerId = d.customerId, debtId = d.debtId, type = d.type, phone = d.phone, body = finalBody))
    }

    companion object {
        val DEFAULTS = mapOf(
            SmsType.DEBT_CREATED to "Assalomu alaykum, [ism]. Sizning [summa] so'm qarzingiz mavjud. To'lov muddati: [sana]. [dokon]",
            SmsType.DUE_SOON to "Assalomu alaykum, [ism]. [qoldiq] so'm qarzingizni to'lash muddati yaqinlashdi: [sana]. [dokon]",
            SmsType.OVERDUE to "Assalomu alaykum, [ism]. [qoldiq] so'm qarzingizning to'lov muddati ([sana]) o'tib ketdi. Iltimos, to'lab qo'ying. [dokon]",
            SmsType.PAYMENT_RECEIVED to "Assalomu alaykum, [ism]. [summa] so'm to'lovingiz qabul qilindi. Qolgan qarz: [qoldiq] so'm. [dokon]",
            SmsType.DEBT_CLOSED to "Assalomu alaykum, [ism]. Qarzingiz to'liq yopildi. Rahmat! [dokon]",
        )

        fun render(template: String, name: String, amount: Long, remaining: Long, dueDate: Long?, shop: String): String =
            template
                .replace("[ism]", name)
                .replace("[summa]", Money.format(amount, withCurrency = false))
                .replace("[qoldiq]", Money.format(remaining, withCurrency = false))
                .replace("[sana]", dueDate?.let { Dates.formatDay(it) } ?: "belgilanmagan")
                .replace("[dokon]", shop)
                .trim()
    }
}
