package uz.qarzdaftar.pro.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.InterestType
import uz.qarzdaftar.pro.domain.model.SmsType

@Entity(tableName = "customer_groups", indices = [Index(value = ["name"], unique = true)])
data class CustomerGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "customers",
    foreignKeys = [ForeignKey(CustomerGroupEntity::class, ["id"], ["groupId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("groupId"), Index("phone"), Index("name")],
)
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val phone2: String = "",
    val address: String = "",
    val note: String = "",
    val groupId: Long? = null,
    val smsEnabled: Boolean = true,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "debts",
    foreignKeys = [ForeignKey(CustomerEntity::class, ["id"], ["customerId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("customerId"), Index("dueDate"), Index(value = ["requestId"], unique = true)],
)
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val direction: DebtDirection,
    /** Asosiy qarz, so'm. */
    val principal: Long,
    /** Qarz berilgan/olingan sana (millis). */
    val date: Long,
    val dueDate: Long? = null,
    val note: String = "",
    val interestType: InterestType = InterestType.NONE,
    /** Foiz stavkasi bazis punktlarda: 1% = 100. */
    val interestRateBp: Long = 0,
    val cancelled: Boolean = false,
    val cancelReason: String = "",
    val source: String = "manual",
    val requestId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "debt_payments",
    foreignKeys = [ForeignKey(DebtEntity::class, ["id"], ["debtId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("debtId"), Index("date"), Index(value = ["requestId"], unique = true)],
)
data class DebtPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    val amount: Long,
    val date: Long,
    val note: String = "",
    /** To'lov o'chirilmaydi – bekor qilinadi (audit uchun). */
    val reversed: Boolean = false,
    val reverseReason: String = "",
    val source: String = "manual",
    val requestId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "sms_templates", indices = [Index(value = ["type"], unique = true)])
data class SmsTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: SmsType,
    val body: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "sms_logs",
    foreignKeys = [ForeignKey(CustomerEntity::class, ["id"], ["customerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("customerId"), Index("createdAt")],
)
data class SmsLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val debtId: Long? = null,
    val type: SmsType,
    val phone: String,
    val body: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "audit_logs", indices = [Index("entityType", "entityId"), Index("createdAt")])
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String,
    val entityId: Long,
    val action: String,
    val details: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** Kim bajardi (xodim ismi; egasi uchun bo'sh). */
    @androidx.room.ColumnInfo(defaultValue = "") val actor: String = "",
)

@Entity(tableName = "voice_commands", indices = [Index("createdAt")])
data class VoiceCommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val intent: String,
    val result: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Bo'lib to'lash jadvali: qarzning har bir rejalashtirilgan bo'lagi. */
@Entity(
    tableName = "debt_installments",
    foreignKeys = [ForeignKey(DebtEntity::class, ["id"], ["debtId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("debtId"), Index("dueDate")],
)
data class DebtInstallmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    /** 1, 2, 3 … */
    val seq: Int,
    val dueDate: Long,
    val amount: Long,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Mijoz yoki qarzga biriktirilgan rasm/hujjat (fayl ilova ichki xotirasida). */
@Entity(tableName = "attachments", indices = [Index("ownerType", "ownerId")])
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "customer" yoki "debt" */
    val ownerType: String,
    val ownerId: Long,
    val fileName: String,
    val mime: String = "image/jpeg",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)
