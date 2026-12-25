package uz.qarzdaftar.pro.feature.products

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.core.newRequestId
import uz.qarzdaftar.pro.data.CommerceRepository
import uz.qarzdaftar.pro.data.ProductRow
import uz.qarzdaftar.pro.database.CategoryEntity
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.domain.SaleMath
import uz.qarzdaftar.pro.domain.model.MovementType
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.usecase.SaveProductUseCase
import uz.qarzdaftar.pro.domain.usecase.StockMoveUseCase
import uz.qarzdaftar.pro.voice.VoiceParser
import javax.inject.Inject

enum class ProductFilter(val label: String) { ALL("Hammasi"), LOW("Kam qolgan"), OUT("Tugagan"), EXPIRING("Muddati yaqin"), ARCHIVED("Arxiv") }

@HiltViewModel
class ProductsViewModel @Inject constructor(private val repo: CommerceRepository) : ViewModel() {
    val query = MutableStateFlow("")
    val filter = MutableStateFlow(ProductFilter.ALL)
    val category = MutableStateFlow<Long?>(null)
    val categories = repo.categories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val items: StateFlow<List<ProductRow>> = combine(repo.products, query, filter, category) { list, q, f, c ->
        val k = VoiceParser.looseKey(q)
        list.filter { r ->
            val p = r.product
            (q.isBlank() || VoiceParser.looseKey(p.name).contains(k) || p.barcode == q.trim()) &&
                (c == null || p.categoryId == c) &&
                when (f) {
                    ProductFilter.ALL -> !p.archived
                    ProductFilter.LOW -> !p.archived && r.lowStock
                    ProductFilter.OUT -> !p.archived && p.stockMilli <= 0
                    ProductFilter.EXPIRING -> !p.archived && p.expiryDate != null && Dates.daysFromToday(p.expiryDate) <= 30
                    ProductFilter.ARCHIVED -> p.archived
                }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun findByBarcode(code: String, onFound: (Long) -> Unit, onMissing: (String) -> Unit) = viewModelScope.launch {
        repo.productByBarcode(code)?.let { onFound(it.id) } ?: onMissing(code)
    }
}

data class ProductForm(
    val id: Long = 0,
    val name: String = "",
    val barcode: String = "",
    val categoryName: String = "",
    val unit: ProductUnit = ProductUnit.DONA,
    val salePrice: String = "",
    val costPrice: String = "",
    val initialStock: String = "",
    val minStock: String = "",
    val supplier: String = "",
    val note: String = "",
    val expiryDate: Long? = null,
    val archived: Boolean = false,
    val stockMilli: Long = 0,
    val createdAt: Long = 0,
)

@HiltViewModel
class ProductEditViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: CommerceRepository,
    private val save: SaveProductUseCase,
) : ViewModel() {
    private val id: Long = handle.get<Long>("id") ?: 0L
    val isNew get() = id == 0L
    private val requestId = newRequestId()
    val form = MutableStateFlow(ProductForm(barcode = handle.get<String>("barcode").orEmpty()))
    val categories = repo.categories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val error = MutableStateFlow<String?>(null)
    val saving = MutableStateFlow(false)

    init {
        if (id != 0L) viewModelScope.launch {
            val p = repo.getProduct(id) ?: return@launch
            val cat = p.categoryId?.let { cid -> repo.categories().first().firstOrNull { it.id == cid }?.name }.orEmpty()
            form.value = ProductForm(
                id = p.id, name = p.name, barcode = p.barcode, categoryName = cat, unit = p.unit,
                salePrice = if (p.salePrice > 0) Money.format(p.salePrice, false) else "",
                costPrice = if (p.costPrice > 0) Money.format(p.costPrice, false) else "",
                minStock = if (p.minStockMilli > 0) SaleMath.formatQty(p.minStockMilli) else "",
                supplier = p.supplier, note = p.note, expiryDate = p.expiryDate, archived = p.archived,
                stockMilli = p.stockMilli, createdAt = p.createdAt,
            )
        }
    }

    fun update(f: (ProductForm) -> ProductForm) { form.value = f(form.value); error.value = null }

    fun save(onSaved: (Long) -> Unit) {
        if (saving.value) return
        val f = form.value
        val initial = if (f.initialStock.isBlank()) 0L else SaleMath.parseQty(f.initialStock, f.unit)
        val min = if (f.minStock.isBlank()) 0L else SaleMath.parseQty(f.minStock, f.unit)
        when {
            f.name.isBlank() -> { error.value = "Nomini kiriting"; return }
            initial == null -> { error.value = "Boshlang'ich qoldiq noto'g'ri" + if (!f.unit.fractional) " (butun son)" else ""; return }
            min == null -> { error.value = "Minimal qoldiq noto'g'ri"; return }
        }
        saving.value = true
        viewModelScope.launch {
            val catId = repo.categoryIdFor(f.categoryName)
            save(
                ProductEntity(
                    id = f.id, name = f.name, barcode = f.barcode, categoryId = catId, unit = f.unit,
                    costPrice = Money.parse(f.costPrice) ?: 0, salePrice = Money.parse(f.salePrice) ?: 0,
                    stockMilli = f.stockMilli, minStockMilli = min!!, supplier = f.supplier.trim(), note = f.note.trim(),
                    expiryDate = f.expiryDate, archived = f.archived, createdAt = if (f.createdAt == 0L) Dates.now() else f.createdAt,
                ),
                if (isNew) initial!! else 0L, requestId,
            ).onSuccess(onSaved).onFailure { error.value = it.message }
            saving.value = false
        }
    }
}

@HiltViewModel
class ProductDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: CommerceRepository,
    private val move: StockMoveUseCase,
) : ViewModel() {
    val id: Long = checkNotNull(handle.get<Long>("id"))
    val product = repo.product(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val movements = repo.movements(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun stock(type: MovementType, qtyMilli: Long, unitCost: Long, note: String, requestId: String) = viewModelScope.launch {
        move(id, type, qtyMilli, unitCost, note, requestId)
            .onSuccess { _events.emit(if (type == MovementType.ADJUST && it == 0L) "Farq yo'q – qoldiq to'g'ri" else "${type.label} saqlandi") }
            .onFailure { _events.emit(it.message ?: "Xatolik") }
    }

    fun verify() = viewModelScope.launch {
        val (stored, computed) = repo.verifyStock(id)
        _events.emit(
            if (stored == computed) "✓ Qoldiq harakatlar tarixiga mos: ${SaleMath.formatQty(stored)}"
            else "⚠ Mos emas: saqlangan ${SaleMath.formatQty(stored)}, tarix bo'yicha ${SaleMath.formatQty(computed)}. Inventarizatsiya qiling."
        )
    }
}

data class InventoryState(
    val products: Int = 0,
    val costValue: Long = 0,
    val retailValue: Long = 0,
    val low: List<ProductRow> = emptyList(),
    val out: List<ProductRow> = emptyList(),
    val expiring: List<ProductRow> = emptyList(),
    val unknownCost: Int = 0,
)

@HiltViewModel
class InventoryViewModel @Inject constructor(private val repo: CommerceRepository) : ViewModel() {
    val state: StateFlow<InventoryState> = repo.products.map { list ->
        val active = list.filter { !it.product.archived }
        InventoryState(
            products = active.size,
            costValue = active.sumOf { it.stockValue },
            retailValue = active.sumOf { SaleMath.lineTotal(it.product.salePrice, it.product.stockMilli.coerceAtLeast(0)) },
            low = active.filter { it.lowStock && it.product.stockMilli > 0 },
            out = active.filter { it.product.stockMilli <= 0 },
            expiring = active.filter { it.product.expiryDate != null && Dates.daysFromToday(it.product.expiryDate) <= 30 }
                .sortedBy { it.product.expiryDate },
            unknownCost = active.count { it.product.costPrice == 0L && it.product.stockMilli > 0 },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InventoryState())

    val categories = repo.categories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun rename(c: CategoryEntity, name: String) = viewModelScope.launch { if (name.isNotBlank()) repo.renameCategory(c, name) }
    fun delete(c: CategoryEntity) = viewModelScope.launch { repo.deleteCategory(c.id) }
}
