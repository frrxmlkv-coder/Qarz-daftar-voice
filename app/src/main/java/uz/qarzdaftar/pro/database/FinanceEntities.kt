package uz.qarzdaftar.pro.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection

/**
 * Kassa harakati. Summa doim musbat, yo'nalish [direction] da.
 * Yozuv o'chirilmaydi – bekor qilinadi ([cancelled]), hisob-kitobga kirmaydi.
 * [refType]/[refId] – manba: sale, return, payment, manual, transfer, count.
 */
@Entity(
    tableName = "cash_entries",
    indices = [Index("account"), Index("date"), Index(value = ["refType", "refId"]), Index(value = ["requestId"], unique = true)],
)
data class CashEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val account: CashAccount,
    val direction: CashDirection,
    val category: CashCategory,
    val amount: Long,
    val refType: String,
    val refId: Long? = null,
    val note: String = "",
    val cancelled: Boolean = false,
    val cancelReason: String = "",
    val requestId: String,
    /** Amal sanasi (millis). */
    val date: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val signed get() = if (direction == CashDirection.IN) amount else -amount
}

@Dao
interface FinanceDao {
    @Query("SELECT * FROM cash_entries ORDER BY date DESC, id DESC")
    fun observeEntries(): Flow<List<CashEntryEntity>>
    @Query("SELECT * FROM cash_entries WHERE id = :id") suspend fun entry(id: Long): CashEntryEntity?
    @Query("SELECT * FROM cash_entries WHERE requestId = :requestId") suspend fun byRequest(requestId: String): CashEntryEntity?
    @Query("SELECT * FROM cash_entries WHERE refType = :refType AND refId = :refId AND cancelled = 0")
    suspend fun activeByRef(refType: String, refId: Long): List<CashEntryEntity>
    @Query("SELECT COALESCE(SUM(CASE WHEN direction = 'IN' THEN amount ELSE -amount END), 0) FROM cash_entries WHERE account = :account AND cancelled = 0")
    suspend fun balance(account: String): Long
    @Query("SELECT * FROM cash_entries") suspend fun all(): List<CashEntryEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(e: CashEntryEntity): Long
    @Update suspend fun update(e: CashEntryEntity)
    @Query("DELETE FROM cash_entries") suspend fun clear()
    @Insert suspend fun insertAll(items: List<CashEntryEntity>)
}
