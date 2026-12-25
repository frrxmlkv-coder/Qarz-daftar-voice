package uz.qarzdaftar.pro

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.domain.DebtCalculator
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.model.RefundMode
import uz.qarzdaftar.pro.domain.usecase.AddPaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.CartLine
import uz.qarzdaftar.pro.domain.usecase.CreateDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateSaleUseCase
import uz.qarzdaftar.pro.domain.usecase.NewSale
import uz.qarzdaftar.pro.domain.usecase.ReturnSaleItemUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveProductUseCase
import uz.qarzdaftar.pro.domain.usecase.ValidationException

/**
 * POS savdo mantiqi haqiqiy Room bazasida: ombor kamayishi, to'lov turlari, nasiya qarzga yozilishi,
 * xato bo'lsa hammasi bekor qilinishi (tranzaksiya), takrordan himoya va tovar qaytarish.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SaleDbTest {
    private lateinit var db: AppDatabase
    private lateinit var sell: CreateSaleUseCase
    private lateinit var refund: ReturnSaleItemUseCase
    private lateinit var saveProduct: SaveProductUseCase
    private var customerId = 0L
    private var sugar = 0L // 10 kg, 12 000 so'm/kg, tannarx 10 000
    private var cola = 0L  // 20 dona, 8 000 so'm, tannarx 6 000

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val audit = AuditLogger(db.audit())
        val createDebt = CreateDebtUseCase(db, audit)
        sell = CreateSaleUseCase(db, audit, createDebt)
        refund = ReturnSaleItemUseCase(db, audit, AddPaymentUseCase(db, audit))
        saveProduct = SaveProductUseCase(db, audit)
        customerId = db.customers().insert(CustomerEntity(name = "Sardor", phone = "+998901234567"))
        sugar = saveProduct(ProductEntity(name = "Shakar", unit = ProductUnit.KG, costPrice = 10_000, salePrice = 12_000), 10_000, "s").getOrThrow()
        cola = saveProduct(ProductEntity(name = "Cola", unit = ProductUnit.DONA, costPrice = 6_000, salePrice = 8_000), 20_000, "c").getOrThrow()
    }

    @After fun tearDown() = db.close()

    private fun line(pid: Long, qtyMilli: Long): CartLine = runBlocking {
        val p = db.catalog().product(pid)!!
        CartLine(pid, p.name, p.unit, qtyMilli, p.salePrice, p.costPrice)
    }

    private fun sale(
        vararg lines: CartLine, discount: Long = 0, cash: Long? = null, card: Long = 0, debt: Long = 0,
        customer: Long? = null, due: Long? = null, rid: String = "sale-${System.nanoTime()}",
    ): NewSale {
        val total = lines.sumOf { it.total } - discount
        return NewSale(lines.toList(), discount, customer, cash ?: (total - card - debt), card, debt, due, "", requestId = rid)
    }

    private suspend fun stock(pid: Long) = db.catalog().product(pid)!!.stockMilli
    private suspend fun assertStockConsistent(pid: Long) = assertEquals(stock(pid), db.catalog().movementSum(pid))
    private fun <T> Result<T>.errorMessage(): String = (exceptionOrNull() as? ValidationException)?.message ?: "Xato yo'q: $this"

    @Test fun cashSaleReducesStock() = runBlocking {
        // 2,5 kg shakar (30 000) + 3 cola (24 000) = 54 000
        val id = sell(sale(line(sugar, 2_500), line(cola, 3_000))).getOrThrow()
        val s = db.sales().sale(id)!!
        assertEquals(54_000L, s.total)
        assertEquals(54_000L, s.paidCash)
        assertEquals(7_500L, stock(sugar))
        assertEquals(17_000L, stock(cola))
        assertEquals(2, db.sales().items(id).size)
        // Tannarx: 2,5 × 10 000 + 3 × 6 000 = 43 000 → foyda 11 000
        assertEquals(43_000L, s.costTotal)
        assertStockConsistent(sugar); assertStockConsistent(cola)
    }

    @Test fun mixedPaymentWithDebtCreatesCustomerDebt() = runBlocking {
        // 5 cola = 40 000: naqd 10 000, karta 10 000, nasiya 20 000
        val id = sell(sale(line(cola, 5_000), cash = 10_000, card = 10_000, debt = 20_000, customer = customerId)).getOrThrow()
        val s = db.sales().sale(id)!!
        val debtId = s.debtId
        assertNotNull(debtId)
        val debt = db.debts().getDebt(debtId!!)!!
        assertEquals(20_000L, debt.principal)
        assertEquals(customerId, debt.customerId)
        assertTrue(debt.note, debt.note.contains("chek №${s.receiptNo}"))
    }

    @Test fun debtWithoutCustomerIsRejected() = runBlocking {
        val r = sell(sale(line(cola, 1_000), debt = 8_000, cash = 0))
        assertTrue(r.errorMessage(), r.errorMessage().contains("mijozni"))
    }

    @Test fun paymentsMustMatchTotal() = runBlocking {
        val r = sell(sale(line(cola, 1_000), cash = 5_000))
        assertTrue(r.errorMessage(), r.errorMessage().contains("teng emas"))
        assertEquals(20_000L, stock(cola))
        assertEquals(0, db.sales().allSales().size)
    }

    @Test fun insufficientStockWritesNothing() = runBlocking {
        val r = sell(sale(line(cola, 2_000), line(sugar, 11_000)))
        assertTrue(r.errorMessage(), r.errorMessage().contains("yetarli emas"))
        assertEquals(20_000L, stock(cola))
        assertEquals(0, db.sales().allSales().size)
        assertEquals(2, db.catalog().allMovements().size) // faqat boshlang'ich qoldiqlar
    }

    @Test fun sameProductInTwoLinesIsSummedForStockCheck() = runBlocking {
        val r = sell(sale(line(sugar, 6_000), line(sugar, 5_000)))
        assertTrue(r.errorMessage(), r.errorMessage().contains("yetarli emas"))
    }

    @Test fun failedDebtRollsBackWholeSale() = runBlocking {
        // Qaytarish muddati o'tmishda – qarz yaratilmaydi, demak savdo ham, ombor harakati ham yozilmasligi kerak
        val pastDue = Dates.startOfDay(Dates.today().minusDays(5))
        val r = sell(sale(line(cola, 1_000), cash = 0, debt = 8_000, customer = customerId, due = pastDue))
        assertTrue(r.isFailure)
        assertEquals(0, db.sales().allSales().size)
        assertEquals(20_000L, stock(cola))
        assertEquals(0, db.debts().allDebts().size)
        assertStockConsistent(cola)
    }

    @Test fun duplicateSaleRequestIsRecordedOnce() = runBlocking {
        val a = sell(sale(line(cola, 2_000), rid = "same-sale")).getOrThrow()
        val b = sell(sale(line(cola, 2_000), rid = "same-sale")).getOrThrow()
        assertEquals(a, b)
        assertEquals(18_000L, stock(cola))
        assertEquals(1, db.sales().allSales().size)
    }

    @Test fun discountAndSequentialReceipts() = runBlocking {
        val a = sell(sale(line(cola, 2_000), discount = 1_000)).getOrThrow()
        val b = sell(sale(line(cola, 1_000))).getOrThrow()
        assertEquals(15_000L, db.sales().sale(a)!!.total)
        assertEquals(db.sales().sale(a)!!.receiptNo + 1, db.sales().sale(b)!!.receiptNo)
        assertTrue(sell(sale(line(cola, 1_000), discount = 9_000)).isFailure) // chegirma jamidan katta
    }

    @Test fun cashReturnPutsGoodsBack() = runBlocking {
        val id = sell(sale(line(cola, 4_000))).getOrThrow()
        val item = db.sales().items(id).single()
        val amount = refund(item.id, 1_000, RefundMode.CASH, "", "ret1").getOrThrow()
        assertEquals(8_000L, amount)
        assertEquals(17_000L, stock(cola))
        assertEquals(1_000L, db.sales().item(item.id)!!.returnedMilli)
        assertStockConsistent(cola)
        // Sotilganidan ko'p qaytarib bo'lmaydi
        val over = refund(item.id, 4_000, RefundMode.CASH, "", "ret2")
        assertTrue(over.errorMessage(), over.errorMessage().contains("Ko'pi bilan"))
    }

    @Test fun returnWithDiscountRefundsProportionally() = runBlocking {
        // 4 cola = 32 000, chegirma 4 000 → bitta cola qaytsa 8 000 − 1 000 = 7 000
        val id = sell(sale(line(cola, 4_000), discount = 4_000)).getOrThrow()
        val item = db.sales().items(id).single()
        assertEquals(7_000L, refund(item.id, 1_000, RefundMode.CASH, "", "ret-d").getOrThrow())
    }

    @Test fun debtReturnReducesCustomerDebt() = runBlocking {
        val id = sell(sale(line(cola, 3_000), cash = 0, debt = 24_000, customer = customerId)).getOrThrow()
        val item = db.sales().items(id).single()
        refund(item.id, 1_000, RefundMode.DEBT, "", "ret-debt").getOrThrow()
        val debtId = db.sales().sale(id)!!.debtId!!
        val remaining = DebtCalculator.compute(db.debts().getDebt(debtId)!!, "", db.debts().activePayments(debtId)).remaining
        assertEquals(16_000L, remaining)
    }

    @Test fun duplicateReturnRequestIsIgnored() = runBlocking {
        val id = sell(sale(line(cola, 4_000))).getOrThrow()
        val item = db.sales().items(id).single()
        refund(item.id, 1_000, RefundMode.CASH, "", "same-ret").getOrThrow()
        refund(item.id, 1_000, RefundMode.CASH, "", "same-ret").getOrThrow()
        assertEquals(17_000L, stock(cola))
        assertEquals(1, db.sales().allReturns().size)
    }

    @Test fun saleAndReturnAreAudited() = runBlocking {
        val id = sell(sale(line(cola, 2_000))).getOrThrow()
        refund(db.sales().items(id).single().id, 1_000, RefundMode.CASH, "", "aud").getOrThrow()
        val actions = db.audit().all().filter { it.entityType == "sale" }.map { it.action }
        assertTrue(actions.toString(), "create" in actions && "return" in actions)
    }
}
