package uz.qarzdaftar.pro.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import uz.qarzdaftar.pro.domain.model.Role

/** Xodim. PIN faqat xesh ko'rinishida saqlanadi. Xodim o'chirilmaydi – faolsizlantiriladi (tarix saqlanadi). */
@Entity(tableName = "staff")
data class StaffEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: Role,
    val pinSalt: String,
    val pinHash: String,
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface StaffDao {
    @Query("SELECT * FROM staff ORDER BY active DESC, name COLLATE NOCASE") fun observe(): Flow<List<StaffEntity>>
    @Query("SELECT * FROM staff WHERE active = 1") suspend fun active(): List<StaffEntity>
    @Query("SELECT COUNT(*) FROM staff WHERE active = 1") fun observeActiveCount(): Flow<Int>
    @Query("SELECT * FROM staff WHERE id = :id") suspend fun get(id: Long): StaffEntity?
    @Query("SELECT * FROM staff") suspend fun all(): List<StaffEntity>
    @Insert suspend fun insert(s: StaffEntity): Long
    @Update suspend fun update(s: StaffEntity)
    @Query("DELETE FROM staff") suspend fun clear()
    @Insert suspend fun insertAll(items: List<StaffEntity>)
}
