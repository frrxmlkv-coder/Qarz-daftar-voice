package uz.qarzdaftar.pro

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.domain.model.MovementType
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.usecase.SaveProductUseCase
import uz.qarzdaftar.pro.domain.usecase.StockMoveUseCase
import uz.qarzdaftar.pro.domain.usecase.ValidationException
import uz.qarzdaftar.pro.domain.usecase.weightedCost

/**
 * Mahsulot va ombor mantiqi haqiqiy Room bazasida: boshlang'ich qoldiq, kirim, chiqim, inventarizatsiya,
 * takrordan himoya, o'rtacha tannarx va "qoldiq = harakatlar yig'indisi" qoidasi.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProductStockDbTest {
    private lateinit var db: AppDatabase
    private lateinit var save: SaveProductUseCase
    private lateinit var move: StockMoveUseCase

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val audit = AuditLogger(db.audit())
        save = SaveProductUseCase(db, audit)
        move = StockMoveUseCase(db, audit)
    }

    @After fun tearDown() = db.close()

    private suspend fun newProduct(
        name: String = "Un", stock: Long = 10_000, cost: Long = 9_000, price: Long = 10_000,
        unit: ProductUnit = ProductUnit.KG, barcode: String = "",
    ): Long = save(
        ProductEntity(name = name, unit = unit, costPrice = cost, salePrice = price, barcode = barcode),
        stock, "p-$name-${System.nanoTime()}",
    ).getOrThrow()

    private suspend fun stock(id: Long) = db.catalog().product(id)!!.stockMilli

    /** Asosiy qoida: saqlangan qoldiq har doim harakatlar yig'indisiga teng. */
    private suspend fun assertConsistent(id: Long) = assertEquals(stock(id), db.catalog().movementSum(id))

    private fun <T> Result<T>.errorMessage(): String = (exceptionOrNull() as? ValidationException)?.message ?: "Xato yo'q: $this"

    @Test fun initialStockIsRecordedAsMovement() = runBlocking {
        val id = newProduct(stock = 25_500) // 25,5 kg
        assertEquals(25_500L, stock(id))
        assertEquals(1, db.catalog().allMovements().size)
        assertConsistent(id)
    }

    @Test fun inOutAndAdjust() = runBlocking {
        val id = newProduct(stock = 10_000)
        move(id, MovementType.IN, 5_000, 9_000, "", "in1").getOrThrow()
        move(id, MovementType.OUT, 3_000, 0, "buzilgan", "out1").getOrThrow()
        assertEquals(12_000L, stock(id))
        // Inventarizatsiya: haqiqatda 11,2 kg bor
        move(id, MovementType.ADJUST, 11_200, 0, "sanash", "adj1").getOrThrow()
        assertEquals(11_200L, stock(id))
        assertConsistent(id)
    }

    @Test fun cannotTakeOutMoreThanInStock() = runBlocking {
        val id = newProduct(stock = 2_000)
        val r = move(id, MovementType.OUT, 3_000, 0, "", "too-much")
        assertTrue(r.errorMessage(), r.errorMessage().contains("Omborda faqat"))
        assertEquals(2_000L, stock(id))
    }

    @Test fun duplicateMovementRequestIsIgnored() = runBlocking {
        val id = newProduct(stock = 0)
        move(id, MovementType.IN, 1_000, 0, "", "same").getOrThrow()
        move(id, MovementType.IN, 1_000, 0, "", "same").getOrThrow()
        assertEquals(1_000L, stock(id))
        assertConsistent(id)
    }

    @Test fun weightedAverageCostOnPurchase() = runBlocking {
        // 10 dona × 9 000 + 10 dona × 11 000 → o'rtacha 10 000
        val id = newProduct(stock = 10_000, cost = 9_000, unit = ProductUnit.DONA)
        move(id, MovementType.IN, 10_000, 11_000, "", "buy").getOrThrow()
        assertEquals(10_000L, db.catalog().product(id)!!.costPrice)
    }

    @Test fun weightedCostDoesNotOverflow() {
        // 1 mlrd so'mlik mahsulot, 10 mln dona (milli: 10^10) – oddiy Long ko'paytmada oshib ketardi
        assertEquals(1_000_000_000L, weightedCost(1_000_000_000L, 10_000_000_000L, 1_000_000_000L, 10_000_000_000L))
    }

    @Test fun barcodeMustBeUnique() = runBlocking {
        newProduct(name = "Shakar", barcode = "4780000000017")
        val r = save(ProductEntity(name = "Boshqa", barcode = "4780000000017"), 0, "dup-barcode")
        assertTrue(r.errorMessage(), r.errorMessage().contains("shtrix-kod"))
    }

    @Test fun editingProductDoesNotChangeStock() = runBlocking {
        val id = newProduct(stock = 7_000)
        val p = db.catalog().product(id)!!
        // Formadan noto'g'ri qoldiq kelsa ham, qoldiq faqat harakatlar orqali o'zgaradi
        save(p.copy(name = "Un (oliy nav)", salePrice = 12_000, stockMilli = 999_999), 0, "edit").getOrThrow()
        val after = db.catalog().product(id)!!
        assertEquals("Un (oliy nav)", after.name)
        assertEquals(7_000L, after.stockMilli)
        assertConsistent(id)
    }

    @Test fun invalidInputsRejected() = runBlocking {
        assertTrue(save(ProductEntity(name = "  "), 0, "x1").isFailure)
        assertTrue(save(ProductEntity(name = "A", salePrice = -1), 0, "x2").isFailure)
        val id = newProduct()
        assertTrue(move(id, MovementType.IN, 0, 0, "", "zero").isFailure)
        assertTrue(move(id, MovementType.SALE, 1_000, 0, "", "wrong-type").isFailure)
    }

    @Test fun stockChangesAreAudited() = runBlocking {
        val id = newProduct(stock = 1_000)
        move(id, MovementType.IN, 1_000, 0, "", "a-in").getOrThrow()
        val actions = db.audit().all().filter { it.entityId == id }.map { it.action }
        assertTrue(actions.toString(), "create" in actions && "in" in actions)
    }
}
