package uz.qarzdaftar.pro.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.AuditLogEntity
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.database.CustomerGroupEntity
import uz.qarzdaftar.pro.database.DebtEntity
import uz.qarzdaftar.pro.database.DebtPaymentEntity
import uz.qarzdaftar.pro.database.SmsLogEntity
import uz.qarzdaftar.pro.database.SmsTemplateEntity
import uz.qarzdaftar.pro.database.VoiceCommandEntity
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.InterestType
import uz.qarzdaftar.pro.domain.model.SmsType
import uz.qarzdaftar.pro.domain.usecase.ValidationException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class BackupInfo(val customers: Int, val debts: Int, val payments: Int)

/**
 * Zaxira nusxasi: barcha jadvallar JSON ko'rinishida, parol bilan AES-256-GCM orqali shifrlanadi.
 * Fayl formati: "QDPRO1" + salt(16) + iv(12) + shifrlangan ma'lumot.
 */
@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val audit: AuditLogger,
) {
    private val magic = "QDPRO1".toByteArray()

    suspend fun export(uri: Uri, password: String): Result<BackupInfo> = withContext(Dispatchers.IO) {
        runCatching {
            if (password.length < 4) throw ValidationException("Parol kamida 4 belgidan iborat bo'lsin")
            val root = JSONObject()
            root.put("version", 1)
            root.put("createdAt", System.currentTimeMillis())
            val groups = db.customers().allGroups()
            val customers = db.customers().all()
            val debts = db.debts().allDebts()
            val payments = db.debts().allPayments()
            root.put("groups", JSONArray(groups.map { JSONObject().put("id", it.id).put("name", it.name).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt) }))
            root.put("customers", JSONArray(customers.map { c ->
                JSONObject().put("id", c.id).put("name", c.name).put("phone", c.phone).put("phone2", c.phone2)
                    .put("address", c.address).put("note", c.note).put("groupId", c.groupId ?: JSONObject.NULL)
                    .put("smsEnabled", c.smsEnabled).put("archived", c.archived).put("createdAt", c.createdAt)
                    .put("updatedAt", c.updatedAt).put("deletedAt", c.deletedAt ?: JSONObject.NULL)
            }))
            root.put("debts", JSONArray(debts.map { d ->
                JSONObject().put("id", d.id).put("customerId", d.customerId).put("direction", d.direction.name)
                    .put("principal", d.principal).put("date", d.date).put("dueDate", d.dueDate ?: JSONObject.NULL)
                    .put("note", d.note).put("interestType", d.interestType.name).put("interestRateBp", d.interestRateBp)
                    .put("cancelled", d.cancelled).put("cancelReason", d.cancelReason).put("source", d.source)
                    .put("requestId", d.requestId).put("createdAt", d.createdAt).put("updatedAt", d.updatedAt)
            }))
            root.put("payments", JSONArray(payments.map { p ->
                JSONObject().put("id", p.id).put("debtId", p.debtId).put("amount", p.amount).put("date", p.date)
                    .put("note", p.note).put("reversed", p.reversed).put("reverseReason", p.reverseReason)
                    .put("source", p.source).put("requestId", p.requestId).put("createdAt", p.createdAt).put("updatedAt", p.updatedAt)
            }))
            root.put("templates", JSONArray(db.sms().allTemplates().map { t ->
                JSONObject().put("id", t.id).put("type", t.type.name).put("body", t.body).put("createdAt", t.createdAt).put("updatedAt", t.updatedAt)
            }))
            root.put("smsLogs", JSONArray(db.sms().allLogs().map { l ->
                JSONObject().put("id", l.id).put("customerId", l.customerId).put("debtId", l.debtId ?: JSONObject.NULL)
                    .put("type", l.type.name).put("phone", l.phone).put("body", l.body).put("createdAt", l.createdAt)
            }))
            root.put("audit", JSONArray(db.audit().all().map { a ->
                JSONObject().put("id", a.id).put("entityType", a.entityType).put("entityId", a.entityId)
                    .put("action", a.action).put("details", a.details).put("createdAt", a.createdAt)
            }))
            root.put("voice", JSONArray(db.voice().all().map { v ->
                JSONObject().put("id", v.id).put("text", v.text).put("intent", v.intent).put("result", v.result).put("createdAt", v.createdAt)
            }))

            val encrypted = encrypt(root.toString().toByteArray(Charsets.UTF_8), password)
            context.contentResolver.openOutputStream(uri, "w")?.use { it.write(encrypted) }
                ?: throw ValidationException("Faylga yozib bo'lmadi")
            audit.log(AuditLogger.SETTINGS, 0, "backup", "Zaxira: ${customers.size} mijoz, ${debts.size} qarz, ${payments.size} to'lov")
            BackupInfo(customers.size, debts.size, payments.size)
        }
    }

    suspend fun restore(uri: Uri, password: String): Result<BackupInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw ValidationException("Faylni o'qib bo'lmadi")
            if (bytes.size < magic.size + 28 || !bytes.copyOfRange(0, magic.size).contentEquals(magic))
                throw ValidationException("Bu Qarz Daftar Pro zaxira fayli emas")
            val json = try {
                String(decrypt(bytes, password), Charsets.UTF_8)
            } catch (e: Exception) {
                throw ValidationException("Parol noto'g'ri yoki fayl buzilgan")
            }
            val root = JSONObject(json)
            fun JSONObject.optLongOrNull(k: String): Long? = if (isNull(k)) null else getLong(k)
            fun arr(k: String): List<JSONObject> = root.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()

            val groups = arr("groups").map { CustomerGroupEntity(it.getLong("id"), it.getString("name"), it.getLong("createdAt"), it.getLong("updatedAt")) }
            val customers = arr("customers").map {
                CustomerEntity(
                    id = it.getLong("id"), name = it.getString("name"), phone = it.optString("phone"), phone2 = it.optString("phone2"),
                    address = it.optString("address"), note = it.optString("note"), groupId = it.optLongOrNull("groupId"),
                    smsEnabled = it.optBoolean("smsEnabled", true), archived = it.optBoolean("archived"),
                    createdAt = it.getLong("createdAt"), updatedAt = it.getLong("updatedAt"), deletedAt = it.optLongOrNull("deletedAt"),
                )
            }
            val debts = arr("debts").map {
                DebtEntity(
                    id = it.getLong("id"), customerId = it.getLong("customerId"), direction = DebtDirection.valueOf(it.getString("direction")),
                    principal = it.getLong("principal"), date = it.getLong("date"), dueDate = it.optLongOrNull("dueDate"),
                    note = it.optString("note"), interestType = InterestType.valueOf(it.optString("interestType", "NONE")),
                    interestRateBp = it.optLong("interestRateBp"), cancelled = it.optBoolean("cancelled"),
                    cancelReason = it.optString("cancelReason"), source = it.optString("source", "manual"),
                    requestId = it.getString("requestId"), createdAt = it.getLong("createdAt"), updatedAt = it.getLong("updatedAt"),
                )
            }
            val payments = arr("payments").map {
                DebtPaymentEntity(
                    id = it.getLong("id"), debtId = it.getLong("debtId"), amount = it.getLong("amount"), date = it.getLong("date"),
                    note = it.optString("note"), reversed = it.optBoolean("reversed"), reverseReason = it.optString("reverseReason"),
                    source = it.optString("source", "manual"), requestId = it.getString("requestId"),
                    createdAt = it.getLong("createdAt"), updatedAt = it.getLong("updatedAt"),
                )
            }
            val templates = arr("templates").map {
                SmsTemplateEntity(it.getLong("id"), SmsType.valueOf(it.getString("type")), it.getString("body"), it.getLong("createdAt"), it.getLong("updatedAt"))
            }
            val logs = arr("smsLogs").map {
                SmsLogEntity(it.getLong("id"), it.getLong("customerId"), it.optLongOrNull("debtId"), SmsType.valueOf(it.getString("type")),
                    it.optString("phone"), it.optString("body"), it.getLong("createdAt"))
            }
            val auditRows = arr("audit").map {
                AuditLogEntity(it.getLong("id"), it.getString("entityType"), it.getLong("entityId"), it.getString("action"), it.optString("details"), it.getLong("createdAt"))
            }
            val voice = arr("voice").map {
                VoiceCommandEntity(it.getLong("id"), it.getString("text"), it.optString("intent"), it.optString("result"), it.getLong("createdAt"))
            }

            val r = db.restore()
            db.withTransaction {
                r.clearSmsLogs(); r.clearPayments(); r.clearDebts(); r.clearCustomers(); r.clearGroups()
                r.clearTemplates(); r.clearAudit(); r.clearVoice()
                r.groups(groups); r.customers(customers); r.debts(debts); r.payments(payments)
                r.templates(templates); r.smsLogs(logs); r.audit(auditRows); r.voice(voice)
            }
            audit.log(AuditLogger.SETTINGS, 0, "restore", "Zaxiradan tiklandi: ${customers.size} mijoz, ${debts.size} qarz")
            BackupInfo(customers.size, debts.size, payments.size)
        }
    }

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    private fun encrypt(data: ByteArray, password: String): ByteArray {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        return magic + salt + iv + c.doFinal(data)
    }

    private fun decrypt(blob: ByteArray, password: String): ByteArray {
        var o = magic.size
        val salt = blob.copyOfRange(o, o + 16); o += 16
        val iv = blob.copyOfRange(o, o + 12); o += 12
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        return c.doFinal(blob.copyOfRange(o, blob.size))
    }
}
