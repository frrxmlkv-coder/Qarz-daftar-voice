package uz.qarzdaftar.pro.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import uz.qarzdaftar.pro.database.CatalogDao
import uz.qarzdaftar.pro.database.CategoryEntity
import uz.qarzdaftar.pro.database.CustomerDao
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.database.ReturnEntity
import uz.qarzdaftar.pro.database.SaleEntity
import uz.qarzdaftar.pro.database.SaleItemEntity
import uz.qarzdaftar.pro.database.SalesDao
import uz.qarzdaftar.pro.database.StockMovementEntity
import uz.qarzdaftar.pro.domain.SaleMath
import javax.inject.Inject
import javax.inject.Singleton

data class ProductRow(val product: ProductEntity, val categoryName: String?) {
    val lowStock get() = product.minStockMilli > 0 && product.stockMilli <= product.minStockMilli
    val stockValue get() = SaleMath.lineTotal(product.costPrice, product.stockMilli.coerceAtLeast(0))
}

data class SaleSummary(
    val sale: SaleEntity,
    val customerName: String?,
    val items: List<SaleItemEntity>,
    val returns: List<ReturnEntity>,
) {
    val returnedAmount get() = returns.sumOf { it.amount }
    val returnedCost get() = returns.sumOf { it.costAmount }
    /** Qaytarishlardan keyingi sof savdo. */
    val netTotal get() = sale.total - returnedAmount
    /** Foyda (tannarx ma'lum bo'lsa): sof savdo − sotilgan tovar tannarxi. */
    val profit get() = netTotal - (sale.costTotal - returnedCost)
    val itemsCount get() = items.size
}

@Singleton
class CommerceRepository @Inject constructor(
    private val catalog: CatalogDao,
    private val sales: SalesDao,
    private val customers: CustomerDao,
) {
    fun categories(): Flow<List<CategoryEntity>> = catalog.observeCategories()

    val products: Flow<List<ProductRow>> = combine(catalog.observeProducts(), catalog.observeCategories()) { ps, cs ->
        val names = cs.associate { it.id to it.name }
        ps.map { ProductRow(it, it.categoryId?.let(names::get)) }
    }

    fun product(id: Long): Flow<ProductEntity?> = catalog.observeProduct(id)
    fun movements(productId: Long): Flow<List<StockMovementEntity>> = catalog.observeMovements(productId)
    suspend fun productByBarcode(code: String) = catalog.productByBarcode(code.trim())
    suspend fun getProduct(id: Long) = catalog.product(id)

    /** Ombor qoldig'ini tarixiy harakatlar bo'yicha tekshirish: (saqlangan, hisoblangan). */
    suspend fun verifyStock(productId: Long): Pair<Long, Long> {
        val p = catalog.product(productId) ?: return 0L to 0L
        return p.stockMilli to catalog.movementSum(productId)
    }

    suspend fun categoryIdFor(name: String): Long? {
        val n = name.trim()
        if (n.isEmpty()) return null
        catalog.categoryByName(n)?.let { return it.id }
        val id = catalog.insertCategory(CategoryEntity(name = n))
        return if (id > 0) id else catalog.categoryByName(n)?.id
    }
    suspend fun renameCategory(c: CategoryEntity, name: String) = catalog.updateCategory(c.copy(name = name.trim(), updatedAt = System.currentTimeMillis()))
    suspend fun deleteCategory(id: Long) = catalog.deleteCategory(id)

    val saleSummaries: Flow<List<SaleSummary>> = combine(
        sales.observeSales(), sales.observeAllItems(), sales.observeReturns(), customers.observeEverything(),
    ) { ss, items, rets, cs ->
        val names = cs.associate { it.id to it.name }
        val byItems = items.groupBy { it.saleId }
        val byRet = rets.groupBy { it.saleId }
        ss.map { SaleSummary(it, it.customerId?.let(names::get), byItems[it.id].orEmpty(), byRet[it.id].orEmpty()) }
    }

    fun sale(id: Long) = sales.observeSale(id)
    fun saleItems(id: Long) = sales.observeItems(id)
    fun saleReturns(id: Long) = sales.observeSaleReturns(id)
}
