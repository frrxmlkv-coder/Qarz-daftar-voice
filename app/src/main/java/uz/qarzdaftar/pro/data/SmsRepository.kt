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
    suspend fun canAutoSend(): Boolean = settings.current().smsAutoSend && sender.ready()

    /** To'g'ridan-to'g'ri yuborish va tarixga yozish. */
    suspend fun sendDirect(d: SmsDraft, body: String): Result<Int> =
        sender.send(d.phone, body).onSuccess { dao.insertLog(SmsLogEntity(customerId = d.customerId, debtId = d.debtId, type = d.type, phone = d.phone, body = body)) }

    suspend fun sentWithin(customerId: Long, type: SmsType, millis: Long): Boolean =
        dao.countAnySince(customerId, type, System.currentTimeMillis() - millis) > 0

    fun templates(): Flow<List<SmsTemplateEntity>> = dao.observeTemplates()
    fun logs(): Flow<List<SmsLogEntity>> = dao.observeLogs()

    suspend fun ensureDefaults() {
        val existing = dao.allTemplates().map { it.type }.toSet()
        defaults().filterKeys { it !in existing }.forEach { (type, body) ->
            dao.upsertTemplate(SmsTemplateEntity(type = type, body = body))
        }
    }

    suspend fun saveTemplate(t: SmsTemplateEntity, body: String) {
        dao.upsertTemplate(t.copy(body = body, updatedAt = System.currentTimeMillis()))
        audit.log(AuditLogger.SMS, t.id, "template_edit", "${t.type.label}: $body")
    }

    suspend fun resetTemplate(t: SmsTemplateEntity) = saveTemplate(t, defaults().getValue(t.type))

    /** Interfeys tili almashganda: foydalanuvchi o'zgartirmagan shablonlarni yangi tildagisiga almashtiradi. */
    suspend fun applyLanguage(russian: Boolean) {
        val from = if (russian) DEFAULTS else DEFAULTS_RU
        val to = if (russian) DEFAULTS_RU else DEFAULTS
        dao.allTemplates().forEach { t ->
            if (t.body.trim() == from[t.type]?.trim()) dao.upsertTemplate(t.copy(body = to.getValue(t.type), updatedAt = System.currentTimeMillis()))
        }
    }

    private fun defaults() = if (uz.qarzdaftar.pro.design.Lang.ru) DEFAULTS_RU else DEFAULTS

    suspend fun prepare(
        type: SmsType, customerId: Long, debtId: Long?, phone: String,
        name: String, amount: Long, remaining: Long, dueDate: Long?, shop: String,
    ): SmsDraft {
        val template = dao.template(type)?.body ?: defaults().getValue(type)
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
            SmsType.SALE_DEBT to "Assalomu alaykum, [ism]. Nasiyaga xarid: [summa] so'm. Umumiy qarzingiz: [qoldiq] so'm. To'lov muddati: [sana]. [dokon]",
        )

        val DEFAULTS_RU = mapOf(
            SmsType.DEBT_CREATED to "Здравствуйте, [ism]. Ваш долг: [summa] сум. Срок оплаты: [sana]. [dokon]",
            SmsType.DUE_SOON to "Здравствуйте, [ism]. Приближается срок оплаты долга [qoldiq] сум: [sana]. [dokon]",
            SmsType.OVERDUE to "Здравствуйте, [ism]. Срок оплаты долга [qoldiq] сум ([sana]) истёк. Пожалуйста, оплатите. [dokon]",
            SmsType.PAYMENT_RECEIVED to "Здравствуйте, [ism]. Ваш платёж [summa] сум принят. Остаток долга: [qoldiq] сум. [dokon]",
            SmsType.DEBT_CLOSED to "Здравствуйте, [ism]. Ваш долг полностью погашен. Спасибо! [dokon]",
            SmsType.SALE_DEBT to "Здравствуйте, [ism]. Покупка в долг: [summa] сум. Общий долг: [qoldiq] сум. Срок оплаты: [sana]. [dokon]",
        )

        fun render(template: String, name: String, amount: Long, remaining: Long, dueDate: Long?, shop: String): String =
            template
                .replace("[ism]", name)
                .replace("[summa]", Money.format(amount, withCurrency = false))
                .replace("[qoldiq]", Money.format(remaining, withCurrency = false))
                .replace("[sana]", dueDate?.let { Dates.formatDay(it) } ?: if (uz.qarzdaftar.pro.design.Lang.ru) "не указан" else "belgilanmagan")
                .replace("[dokon]", shop)
                .trim()
    }
}
