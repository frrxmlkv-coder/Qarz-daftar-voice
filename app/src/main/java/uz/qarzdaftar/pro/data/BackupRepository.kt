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
import uz.qarzdaftar.pro.domain.model.MovementType
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.model.RefundMode
import uz.qarzdaftar.pro.database.CategoryEntity
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.database.StockMovementEntity
import uz.qarzdaftar.pro.database.SaleEntity
import uz.qarzdaftar.pro.database.SaleItemEntity
import uz.qarzdaftar.pro.database.ReturnEntity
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
            uz.qarzdaftar.pro.domain.Session.require(uz.qarzdaftar.pro.domain.model.Perm.BACKUP)
            if (password.length < 4) throw ValidationException("Parol kamida 4 belgidan iborat bo'lsin")
            val root = JSONObject()
            root.put("version", 2)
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
                    .put("action", a.action).put("details", a.details).put("createdAt", a.createdAt).put("actor", a.actor)
            }))
            root.put("voice", JSONArray(db.voice().all().map { v ->
                JSONObject().put("id", v.id).put("text", v.text).put("intent", v.intent).put("result", v.result).put("createdAt", v.createdAt)
            }))

            root.put("installments", JSONArray(db.extras().allInstallments().map { i ->
                JSONObject().put("id", i.id).put("debtId", i.debtId).put("seq", i.seq).put("dueDate", i.dueDate).put("amount", i.amount).put("createdAt", i.createdAt)
            }))
            root.put("attachments", JSONArray(db.extras().allAttachments().map { a ->
                JSONObject().put("id", a.id).put("ownerType", a.ownerType).put("ownerId", a.ownerId).put("fileName", a.fileName)
                    .put("mime", a.mime).put("note", a.note).put("createdAt", a.createdAt)
            }))
            root.put("categories", JSONArray(db.catalog().allCategories().map { c ->
                JSONObject().put("id", c.id).put("name", c.name).put("createdAt", c.createdAt).put("updatedAt", c.updatedAt)
            }))
            root.put("products", JSONArray(db.catalog().allProducts().map { p ->
                JSONObject().put("id", p.id).put("name", p.name).put("barcode", p.barcode).put("categoryId", p.categoryId ?: JSONObject.NULL)
                    .put("unit", p.unit.name).put("costPrice", p.costPrice).put("salePrice", p.salePrice).put("stockMilli", p.stockMilli)
                    .put("minStockMilli", p.minStockMilli).put("supplier", p.supplier).put("note", p.note)
                    .put("expiryDate", p.expiryDate ?: JSONObject.NULL).put("archived", p.archived)
                    .put("createdAt", p.createdAt).put("updatedAt", p.updatedAt)
            }))
            root.put("movements", JSONArray(db.catalog().allMovements().map { m ->
                JSONObject().put("id", m.id).put("productId", m.productId).put("type", m.type.name).put("qtyMilli", m.qtyMilli)
                    .put("unitCost", m.unitCost).put("saleId", m.saleId ?: JSONObject.NULL).put("note", m.note)
                    .put("requestId", m.requestId).put("createdAt", m.createdAt)
            }))
            root.put("sales", JSONArray(db.sales().allSales().map { x ->
                JSONObject().put("id", x.id).put("receiptNo", x.receiptNo).put("customerId", x.customerId ?: JSONObject.NULL)
                    .put("subtotal", x.subtotal).put("discount", x.discount).put("total", x.total).put("paidCash", x.paidCash)
                    .put("paidCard", x.paidCard).put("debtAmount", x.debtAmount).put("debtId", x.debtId ?: JSONObject.NULL)
                    .put("costTotal", x.costTotal).put("costKnown", x.costKnown).put("note", x.note).put("source", x.source)
                    .put("requestId", x.requestId).put("createdAt", x.createdAt).put("updatedAt", x.updatedAt).put("staffName", x.staffName)
            }))
            root.put("saleItems", JSONArray(db.sales().allItems().map { i ->
                JSONObject().put("id", i.id).put("saleId", i.saleId).put("productId", i.productId ?: JSONObject.NULL).put("name", i.name)
                    .put("unit", i.unit.name).put("qtyMilli", i.qtyMilli).put("price", i.price).put("costPrice", i.costPrice)
                    .put("lineTotal", i.lineTotal).put("returnedMilli", i.returnedMilli)
            }))
            root.put("returns", JSONArray(db.sales().allReturns().map { r ->
                JSONObject().put("id", r.id).put("saleId", r.saleId).put("saleItemId", r.saleItemId).put("productId", r.productId ?: JSONObject.NULL)
                    .put("qtyMilli", r.qtyMilli).put("amount", r.amount).put("costAmount", r.costAmount).put("refundMode", r.refundMode.name)
                    .put("note", r.note).put("requestId", r.requestId).put("createdAt", r.createdAt)
            }))
            root.put("staff", JSONArray(db.staff().all().map { st ->
                JSONObject().put("id", st.id).put("name", st.name).put("role", st.role.name).put("pinSalt", st.pinSalt)
                    .put("pinHash", st.pinHash).put("active", st.active).put("createdAt", st.createdAt).put("updatedAt", st.updatedAt)
            }))
            root.put("cashEntries", JSONArray(db.finance().all().map { c ->
                JSONObject().put("id", c.id).put("account", c.account.name).put("direction", c.direction.name).put("category", c.category.name)
                    .put("amount", c.amount).put("refType", c.refType).put("refId", c.refId ?: JSONObject.NULL).put("note", c.note)
                    .put("cancelled", c.cancelled).put("cancelReason", c.cancelReason).put("requestId", c.requestId)
                    .put("date", c.date).put("createdAt", c.createdAt).put("updatedAt", c.updatedAt)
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
            uz.qarzdaftar.pro.domain.Session.require(uz.qarzdaftar.pro.domain.model.Perm.BACKUP)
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
                AuditLogEntity(it.getLong("id"), it.getString("entityType"), it.getLong("entityId"), it.getString("action"), it.optString("details"), it.getLong("createdAt"), it.optString("actor"))
            }
            val voice = arr("voice").map {
                VoiceCommandEntity(it.getLong("id"), it.getString("text"), it.optString("intent"), it.optString("result"), it.getLong("createdAt"))
            }

            val categories = arr("categories").map { CategoryEntity(it.getLong("id"), it.getString("name"), it.getLong("createdAt"), it.getLong("updatedAt")) }
            val products = arr("products").map {
                ProductEntity(
                    id = it.getLong("id"), name = it.getString("name"), barcode = it.optString("barcode"), categoryId = it.optLongOrNull("categoryId"),
                    unit = ProductUnit.valueOf(it.optString("unit", "DONA")), costPrice = it.optLong("costPrice"), salePrice = it.optLong("salePrice"),
                    stockMilli = it.optLong("stockMilli"), minStockMilli = it.optLong("minStockMilli"), supplier = it.optString("supplier"),
                    note = it.optString("note"), expiryDate = it.optLongOrNull("expiryDate"), archived = it.optBoolean("archived"),
                    createdAt = it.getLong("createdAt"), updatedAt = it.getLong("updatedAt"),
                )
            }
            val movements = arr("movements").map {
                StockMovementEntity(it.getLong("id"), it.getLong("productId"), MovementType.valueOf(it.getString("type")), it.getLong("qtyMilli"),
                    it.optLong("unitCost"), it.optLongOrNull("saleId"), it.optString("note"), it.getString("requestId"), it.getLong("createdAt"))
            }
            val sales = arr("sales").map {
                SaleEntity(
                    id = it.getLong("id"), receiptNo = it.getLong("receiptNo"), customerId = it.optLongOrNull("customerId"),
                    subtotal = it.getLong("subtotal"), discount = it.optLong("discount"), total = it.getLong("total"),
                    paidCash = it.optLong("paidCash"), paidCard = it.optLong("paidCard"), debtAmount = it.optLong("debtAmount"),
                    debtId = it.optLongOrNull("debtId"), costTotal = it.optLong("costTotal"), costKnown = it.optBoolean("costKnown", true),
                    note = it.optString("note"), source = it.optString("source", "manual"), requestId = it.getString("requestId"),
                    createdAt = it.getLong("createdAt"), updatedAt = it.getLong("updatedAt"), staffName = it.optString("staffName"),
                )
            }
            val saleItems = arr("saleItems").map {
                SaleItemEntity(it.getLong("id"), it.getLong("saleId"), it.optLongOrNull("productId"), it.getString("name"),
                    ProductUnit.valueOf(it.optString("unit", "DONA")), it.getLong("qtyMilli"), it.getLong("price"), it.optLong("costPrice"),
                    it.getLong("lineTotal"), it.optLong("returnedMilli"))
            }
            val returns = arr("returns").map {
                ReturnEntity(it.getLong("id"), it.getLong("saleId"), it.getLong("saleItemId"), it.optLongOrNull("productId"), it.getLong("qtyMilli"),
                    it.getLong("amount"), it.optLong("costAmount"), RefundMode.valueOf(it.getString("refundMode")), it.optString("note"),
                    it.getString("requestId"), it.getLong("createdAt"))
            }

            val installments = arr("installments").map {
                uz.qarzdaftar.pro.database.DebtInstallmentEntity(it.getLong("id"), it.getLong("debtId"), it.getInt("seq"), it.getLong("dueDate"), it.getLong("amount"), it.getLong("createdAt"))
            }
            // Fayllar zaxiraga kirmaydi – faqat shu qurilmada mavjudlari tiklanadi
            val filesDir = java.io.File(context.filesDir, "attachments")
            val attachments = arr("attachments").map {
                uz.qarzdaftar.pro.database.AttachmentEntity(it.getLong("id"), it.getString("ownerType"), it.getLong("ownerId"), it.getString("fileName"),
                    it.optString("mime", "image/jpeg"), it.optString("note"), it.getLong("createdAt"))
            }.filter { java.io.File(filesDir, it.fileName).exists() }

            val cashEntries = arr("cashEntries").map {
                uz.qarzdaftar.pro.database.CashEntryEntity(
                    id = it.getLong("id"),
                    account = uz.qarzdaftar.pro.domain.model.CashAccount.valueOf(it.getString("account")),
                    direction = uz.qarzdaftar.pro.domain.model.CashDirection.valueOf(it.getString("direction")),
                    category = uz.qarzdaftar.pro.domain.model.CashCategory.valueOf(it.getString("category")),
                    amount = it.getLong("amount"), refType = it.getString("refType"), refId = it.optLongOrNull("refId"),
                    note = it.optString("note"), cancelled = it.optBoolean("cancelled"), cancelReason = it.optString("cancelReason"),
                    requestId = it.getString("requestId"), date = it.getLong("date"), createdAt = it.getLong("createdAt"),
                    updatedAt = it.optLong("updatedAt", it.getLong("createdAt")),
                )
            }

            val staff = arr("staff").map {
                uz.qarzdaftar.pro.database.StaffEntity(it.getLong("id"), it.getString("name"), uz.qarzdaftar.pro.domain.model.Role.valueOf(it.getString("role")),
                    it.getString("pinSalt"), it.getString("pinHash"), it.optBoolean("active", true), it.getLong("createdAt"), it.optLong("updatedAt", it.getLong("createdAt")))
            }

            val r = db.restore()
            db.withTransaction {
                db.finance().clear(); db.staff().clear()
                db.extras().clearInstallments(); db.extras().clearAttachments()
                r.clearReturns(); r.clearSaleItems(); r.clearMovements(); r.clearSales(); r.clearProducts(); r.clearCategories()
                r.clearSmsLogs(); r.clearPayments(); r.clearDebts(); r.clearCustomers(); r.clearGroups()
                r.clearTemplates(); r.clearAudit(); r.clearVoice()
                r.groups(groups); r.customers(customers); r.debts(debts); r.payments(payments)
                r.templates(templates); r.smsLogs(logs); r.audit(auditRows); r.voice(voice)
                r.categories(categories); r.products(products); r.movements(movements)
                r.sales(sales); r.saleItems(saleItems); r.returns(returns)
                db.extras().insertInstallments(installments); db.extras().insertAttachments(attachments)
                db.finance().insertAll(cashEntries); db.staff().insertAll(staff)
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
