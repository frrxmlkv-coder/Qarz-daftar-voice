package uz.qarzdaftar.pro.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
    fun observeCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories") suspend fun allCategories(): List<CategoryEntity>
    @Query("SELECT * FROM categories WHERE name = :name LIMIT 1") suspend fun categoryByName(name: String): CategoryEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCategory(c: CategoryEntity): Long
    @Update suspend fun updateCategory(c: CategoryEntity)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategory(id: Long)

    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE")
    fun observeProducts(): Flow<List<ProductEntity>>
    @Query("SELECT * FROM products WHERE id = :id") fun observeProduct(id: Long): Flow<ProductEntity?>
    @Query("SELECT * FROM products WHERE id = :id") suspend fun product(id: Long): ProductEntity?
    @Query("SELECT * FROM products WHERE barcode = :barcode AND barcode != '' AND archived = 0 LIMIT 1")
    suspend fun productByBarcode(barcode: String): ProductEntity?
    @Query("SELECT * FROM products") suspend fun allProducts(): List<ProductEntity>
    @Insert suspend fun insertProduct(p: ProductEntity): Long
    @Update suspend fun updateProduct(p: ProductEntity)

    @Query("SELECT * FROM stock_movements WHERE productId = :productId ORDER BY createdAt DESC, id DESC LIMIT 300")
    fun observeMovements(productId: Long): Flow<List<StockMovementEntity>>
    @Query("SELECT * FROM stock_movements WHERE requestId = :requestId") suspend fun movementByRequest(requestId: String): StockMovementEntity?
    @Query("SELECT COALESCE(SUM(qtyMilli), 0) FROM stock_movements WHERE productId = :productId")
    suspend fun movementSum(productId: Long): Long
    @Query("SELECT * FROM stock_movements") suspend fun allMovements(): List<StockMovementEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertMovement(m: StockMovementEntity): Long
}

@Dao
interface SalesDao {
    @Query("SELECT * FROM sales ORDER BY createdAt DESC, id DESC")
    fun observeSales(): Flow<List<SaleEntity>>
    @Query("SELECT * FROM sale_items") fun observeAllItems(): Flow<List<SaleItemEntity>>
    @Query("SELECT * FROM returns ORDER BY createdAt DESC") fun observeReturns(): Flow<List<ReturnEntity>>

    @Query("SELECT * FROM sales WHERE id = :id") fun observeSale(id: Long): Flow<SaleEntity?>
    @Query("SELECT * FROM sale_items WHERE saleId = :saleId ORDER BY id") fun observeItems(saleId: Long): Flow<List<SaleItemEntity>>
    @Query("SELECT * FROM returns WHERE saleId = :saleId ORDER BY createdAt") fun observeSaleReturns(saleId: Long): Flow<List<ReturnEntity>>

    @Query("SELECT * FROM sales WHERE id = :id") suspend fun sale(id: Long): SaleEntity?
    @Query("SELECT * FROM sales WHERE requestId = :requestId") suspend fun saleByRequest(requestId: String): SaleEntity?
    @Query("SELECT * FROM sale_items WHERE id = :id") suspend fun item(id: Long): SaleItemEntity?
    @Query("SELECT * FROM sale_items WHERE saleId = :saleId ORDER BY id") suspend fun items(saleId: Long): List<SaleItemEntity>
    @Query("SELECT * FROM returns WHERE requestId = :requestId") suspend fun returnByRequest(requestId: String): ReturnEntity?
    @Query("SELECT COALESCE(MAX(receiptNo), 0) FROM sales") suspend fun maxReceipt(): Long

    @Query("SELECT * FROM sales") suspend fun allSales(): List<SaleEntity>
    @Query("SELECT * FROM sale_items") suspend fun allItems(): List<SaleItemEntity>
    @Query("SELECT * FROM returns") suspend fun allReturns(): List<ReturnEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSale(s: SaleEntity): Long
    @Update suspend fun updateSale(s: SaleEntity)
    @Insert suspend fun insertItem(i: SaleItemEntity): Long
    @Update suspend fun updateItem(i: SaleItemEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertReturn(r: ReturnEntity): Long
}
