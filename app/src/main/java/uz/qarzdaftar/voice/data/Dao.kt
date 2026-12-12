package uz.qarzdaftar.voice.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface QarzDao {

    @Query(
        """
        SELECT c.id, c.name, c.phone,
               COALESCE(SUM(CASE WHEN t.type = 'DEBT' THEN t.amount ELSE -t.amount END), 0) AS balance,
               MAX(t.createdAt) AS lastActivity
        FROM customers c
        LEFT JOIN transactions t ON t.customerId = c.id
        GROUP BY c.id
        ORDER BY balance DESC, c.name COLLATE NOCASE ASC
        """
    )
    fun customersWithBalance(): Flow<List<CustomerWithBalance>>

    @Query("SELECT * FROM customers ORDER BY name COLLATE NOCASE")
    suspend fun allCustomers(): List<Customer>

    @Query("SELECT * FROM customers WHERE id = :id")
    fun customer(id: Long): Flow<Customer?>

    @Query("SELECT * FROM transactions WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun transactions(customerId: Long): Flow<List<Transaction>>

    @Query(
        """SELECT COALESCE(SUM(CASE WHEN type = 'DEBT' THEN amount ELSE -amount END), 0)
           FROM transactions WHERE customerId = :customerId"""
    )
    suspend fun balanceOf(customerId: Long): Long

    @Insert suspend fun insertCustomer(customer: Customer): Long
    @Update suspend fun updateCustomer(customer: Customer)
    @Delete suspend fun deleteCustomer(customer: Customer)

    @Insert suspend fun insertTransaction(tx: Transaction): Long
    @Delete suspend fun deleteTransaction(tx: Transaction)
}
