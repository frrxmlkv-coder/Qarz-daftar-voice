package uz.qarzdaftar.pro.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import uz.qarzdaftar.pro.domain.model.MovementType
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.model.RefundMode

// Miqdorlar "milli" birlikda saqlanadi: 1 dona = 1000, 1,5 kg = 1500. Pul – so'mda (Long).

@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "products",
    foreignKeys = [ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("categoryId"), Index("barcode"), Index("name")],
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val barcode: String = "",
    val categoryId: Long? = null,
    val unit: ProductUnit = ProductUnit.DONA,
    /** Bir birlik tannarxi, so'm (0 – noma'lum). */
    val costPrice: Long = 0,
    /** Bir birlik sotuv narxi, so'm. */
    val salePrice: Long = 0,
    val stockMilli: Long = 0,
    val minStockMilli: Long = 0,
    val supplier: String = "",
    val note: String = "",
    val expiryDate: Long? = null,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stock_movements",
    foreignKeys = [ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("productId"), Index("saleId"), Index("createdAt"), Index(value = ["requestId"], unique = true)],
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val type: MovementType,
    /** Ishorali: kirim musbat, chiqim manfiy. */
    val qtyMilli: Long,
    val unitCost: Long = 0,
    val saleId: Long? = null,
    val note: String = "",
    val requestId: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "sales",
    foreignKeys = [ForeignKey(CustomerEntity::class, ["id"], ["customerId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("customerId"), Index("createdAt"), Index(value = ["receiptNo"], unique = true), Index(value = ["requestId"], unique = true)],
)
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val receiptNo: Long,
    val customerId: Long? = null,
    /** Chegirmagacha jami. */
    val subtotal: Long,
    val discount: Long = 0,
    /** To'lanishi kerak: subtotal − discount. */
    val total: Long,
    val paidCash: Long = 0,
    val paidCard: Long = 0,
    /** Nasiyaga yozilgan qism. */
    val debtAmount: Long = 0,
    val debtId: Long? = null,
    val costTotal: Long = 0,
    /** Barcha qatorlar tannarxi ma'lum bo'lsa true. */
    val costKnown: Boolean = true,
    val note: String = "",
    val source: String = "manual",
    val requestId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Sotgan xodim (egasi bo'lsa bo'sh). */
    @androidx.room.ColumnInfo(defaultValue = "") val staffName: String = "",
)

@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(SaleEntity::class, ["id"], ["saleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("saleId"), Index("productId")],
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val productId: Long? = null,
    val name: String,
    val unit: ProductUnit = ProductUnit.DONA,
    val qtyMilli: Long,
    val price: Long,
    val costPrice: Long = 0,
    val lineTotal: Long,
    val returnedMilli: Long = 0,
)

@Entity(
    tableName = "returns",
    foreignKeys = [
        ForeignKey(SaleEntity::class, ["id"], ["saleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(SaleItemEntity::class, ["id"], ["saleItemId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("saleId"), Index("saleItemId"), Index("createdAt"), Index(value = ["requestId"], unique = true)],
)
data class ReturnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val saleItemId: Long,
    val productId: Long? = null,
    val qtyMilli: Long,
    /** Mijozga qaytariladigan summa. */
    val amount: Long,
    /** Qaytgan tovar tannarxi (foyda hisobi uchun). */
    val costAmount: Long = 0,
    val refundMode: RefundMode,
    val note: String = "",
    val requestId: String,
    val createdAt: Long = System.currentTimeMillis(),
)
