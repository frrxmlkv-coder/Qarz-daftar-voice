package uz.qarzdaftar.voice.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "customers")
data class Customer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

enum class TxType { DEBT, PAYMENT }

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = Customer::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("customerId")],
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    /** So'mda, doim musbat. */
    val amount: Long,
    val type: TxType,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** Mijoz + uning hozirgi qoldig'i (qarz − to'lov). */
data class CustomerWithBalance(
    val id: Long,
    val name: String,
    val phone: String,
    @ColumnInfo(name = "balance") val balance: Long,
    @ColumnInfo(name = "lastActivity") val lastActivity: Long?,
)
