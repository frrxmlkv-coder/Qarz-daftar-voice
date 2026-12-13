package uz.qarzdaftar.pro.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import uz.qarzdaftar.pro.domain.model.SmsType

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<CustomerEntity>>

    /** O'chirilganlar ham (qarz tarixidagi ismlar uchun). */
    @Query("SELECT * FROM customers")
    fun observeEverything(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id")
    fun observe(id: Long): Flow<CustomerEntity?>

    @Query("SELECT * FROM customers WHERE id = :id")
    suspend fun get(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers")
    suspend fun all(): List<CustomerEntity>

    @Insert suspend fun insert(c: CustomerEntity): Long
    @Update suspend fun update(c: CustomerEntity)

    @Query("SELECT * FROM customer_groups ORDER BY name COLLATE NOCASE")
    fun observeGroups(): Flow<List<CustomerGroupEntity>>

    @Query("SELECT * FROM customer_groups")
    suspend fun allGroups(): List<CustomerGroupEntity>

    @Query("SELECT * FROM customer_groups WHERE name = :name LIMIT 1")
    suspend fun groupByName(name: String): CustomerGroupEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertGroup(g: CustomerGroupEntity): Long
    @Query("DELETE FROM customer_groups WHERE id = :id") suspend fun deleteGroup(id: Long)
}

@Dao
interface DebtDao {
    @Query("SELECT * FROM debts ORDER BY date DESC, id DESC")
    fun observeDebts(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debt_payments ORDER BY date DESC, id DESC")
    fun observePayments(): Flow<List<DebtPaymentEntity>>

    @Query("SELECT * FROM debts WHERE id = :id")
    suspend fun getDebt(id: Long): DebtEntity?

    @Query("SELECT * FROM debts WHERE requestId = :requestId")
    suspend fun debtByRequest(requestId: String): DebtEntity?

    @Query("SELECT * FROM debt_payments WHERE debtId = :debtId AND reversed = 0 ORDER BY date, id")
    suspend fun activePayments(debtId: Long): List<DebtPaymentEntity>

    @Query("SELECT * FROM debt_payments WHERE id = :id")
    suspend fun getPayment(id: Long): DebtPaymentEntity?

    @Query("SELECT * FROM debt_payments WHERE requestId = :requestId")
    suspend fun paymentByRequest(requestId: String): DebtPaymentEntity?

    @Query("SELECT * FROM debts") suspend fun allDebts(): List<DebtEntity>
    @Query("SELECT * FROM debt_payments") suspend fun allPayments(): List<DebtPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDebt(d: DebtEntity): Long
    @Update suspend fun updateDebt(d: DebtEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertPayment(p: DebtPaymentEntity): Long
    @Update suspend fun updatePayment(p: DebtPaymentEntity)
}

@Dao
interface SmsDao {
    @Query("SELECT * FROM sms_templates ORDER BY id")
    fun observeTemplates(): Flow<List<SmsTemplateEntity>>

    @Query("SELECT * FROM sms_templates WHERE type = :type LIMIT 1")
    suspend fun template(type: SmsType): SmsTemplateEntity?

    @Query("SELECT * FROM sms_templates") suspend fun allTemplates(): List<SmsTemplateEntity>

    @Upsert suspend fun upsertTemplate(t: SmsTemplateEntity)

    @Insert suspend fun insertLog(l: SmsLogEntity): Long

    @Query("SELECT * FROM sms_logs ORDER BY createdAt DESC LIMIT 500")
    fun observeLogs(): Flow<List<SmsLogEntity>>

    @Query("SELECT * FROM sms_logs") suspend fun allLogs(): List<SmsLogEntity>

    @Query(
        """SELECT COUNT(*) FROM sms_logs WHERE customerId = :customerId AND type = :type
           AND ((:debtId IS NULL AND debtId IS NULL) OR debtId = :debtId) AND createdAt >= :since"""
    )
    suspend fun countSince(customerId: Long, debtId: Long?, type: SmsType, since: Long): Int

    @Query("SELECT COUNT(*) FROM sms_logs WHERE customerId = :customerId AND type = :type AND createdAt >= :since")
    suspend fun countAnySince(customerId: Long, type: SmsType, since: Long): Int

    @Query("SELECT COUNT(*) FROM sms_logs WHERE createdAt >= :since")
    suspend fun countAllSince(since: Long): Int
}

@Dao
interface AuditDao {
    @Insert suspend fun insert(a: AuditLogEntity)

    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE entityType = :type AND entityId = :id ORDER BY createdAt DESC")
    fun observeFor(type: String, id: Long): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs") suspend fun all(): List<AuditLogEntity>
}

@Dao
interface VoiceDao {
    @Insert suspend fun insert(v: VoiceCommandEntity)

    @Query("SELECT * FROM voice_commands ORDER BY createdAt DESC LIMIT 100")
    fun observeRecent(): Flow<List<VoiceCommandEntity>>

    @Query("SELECT * FROM voice_commands") suspend fun all(): List<VoiceCommandEntity>
}

/** Zaxiradan tiklash uchun: barcha jadvallarni tozalash va qayta yozish. */
@Dao
interface RestoreDao {
    @Query("DELETE FROM sms_logs") suspend fun clearSmsLogs()
    @Query("DELETE FROM debt_payments") suspend fun clearPayments()
    @Query("DELETE FROM debts") suspend fun clearDebts()
    @Query("DELETE FROM customers") suspend fun clearCustomers()
    @Query("DELETE FROM customer_groups") suspend fun clearGroups()
    @Query("DELETE FROM sms_templates") suspend fun clearTemplates()
    @Query("DELETE FROM audit_logs") suspend fun clearAudit()
    @Query("DELETE FROM voice_commands") suspend fun clearVoice()
    @Query("DELETE FROM returns") suspend fun clearReturns()
    @Query("DELETE FROM sale_items") suspend fun clearSaleItems()
    @Query("DELETE FROM sales") suspend fun clearSales()
    @Query("DELETE FROM stock_movements") suspend fun clearMovements()
    @Query("DELETE FROM products") suspend fun clearProducts()
    @Query("DELETE FROM categories") suspend fun clearCategories()

    @Insert suspend fun groups(items: List<CustomerGroupEntity>)
    @Insert suspend fun customers(items: List<CustomerEntity>)
    @Insert suspend fun debts(items: List<DebtEntity>)
    @Insert suspend fun payments(items: List<DebtPaymentEntity>)
    @Insert suspend fun templates(items: List<SmsTemplateEntity>)
    @Insert suspend fun smsLogs(items: List<SmsLogEntity>)
    @Insert suspend fun audit(items: List<AuditLogEntity>)
    @Insert suspend fun voice(items: List<VoiceCommandEntity>)
    @Insert suspend fun categories(items: List<CategoryEntity>)
    @Insert suspend fun products(items: List<ProductEntity>)
    @Insert suspend fun movements(items: List<StockMovementEntity>)
    @Insert suspend fun sales(items: List<SaleEntity>)
    @Insert suspend fun saleItems(items: List<SaleItemEntity>)
    @Insert suspend fun returns(items: List<ReturnEntity>)
}

@Dao
interface ExtrasDao {
    @Query("SELECT * FROM debt_installments ORDER BY debtId, seq")
    fun observeInstallments(): Flow<List<DebtInstallmentEntity>>
    @Query("SELECT * FROM debt_installments WHERE debtId = :debtId ORDER BY seq") suspend fun installments(debtId: Long): List<DebtInstallmentEntity>
    @Query("SELECT * FROM debt_installments") suspend fun allInstallments(): List<DebtInstallmentEntity>
    @Insert suspend fun insertInstallments(items: List<DebtInstallmentEntity>)
    @Query("DELETE FROM debt_installments WHERE debtId = :debtId") suspend fun deleteInstallments(debtId: Long)

    @Query("SELECT * FROM attachments WHERE ownerType = :type AND ownerId = :id ORDER BY createdAt DESC")
    fun observeAttachments(type: String, id: Long): Flow<List<AttachmentEntity>>
    @Query("SELECT * FROM attachments WHERE id = :id") suspend fun attachment(id: Long): AttachmentEntity?
    @Query("SELECT * FROM attachments") suspend fun allAttachments(): List<AttachmentEntity>
    @Insert suspend fun insertAttachment(a: AttachmentEntity): Long
    @Query("DELETE FROM attachments WHERE id = :id") suspend fun deleteAttachment(id: Long)

    @Query("DELETE FROM debt_installments") suspend fun clearInstallments()
    @Query("DELETE FROM attachments") suspend fun clearAttachments()
    @Insert suspend fun insertAttachments(items: List<AttachmentEntity>)
}
