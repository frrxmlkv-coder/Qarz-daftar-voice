package uz.qarzdaftar.pro

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import uz.qarzdaftar.pro.domain.Finance
import uz.qarzdaftar.pro.domain.Integrity
import uz.qarzdaftar.pro.domain.Session
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import uz.qarzdaftar.pro.domain.model.MovementType
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.model.RefundMode
import uz.qarzdaftar.pro.domain.model.Role
import uz.qarzdaftar.pro.domain.usecase.AddCashEntryUseCase
import uz.qarzdaftar.pro.domain.usecase.AddPaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.AddStaffUseCase
import uz.qarzdaftar.pro.domain.usecase.CartLine
import uz.qarzdaftar.pro.domain.usecase.CashCountUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateSaleUseCase
import uz.qarzdaftar.pro.domain.usecase.FindStaffByPinUseCase
import uz.qarzdaftar.pro.domain.usecase.NewSale
import uz.qarzdaftar.pro.domain.usecase.ReturnSaleItemUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveProductUseCase
import uz.qarzdaftar.pro.domain.usecase.StockMoveUseCase

/**
 * Yakuniy sinov: do'konning bir ish kuni boshidan oxirigacha – barcha modullar birga.
 * Oxirida hisob-kitoblar bir-biriga mos kelishi (yaxlitlik tekshiruvi) va foyda to'g'ri chiqishi kerak.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BusinessDayTest {
    private lateinit var db: AppDatabase
    private lateinit var audit: AuditLogger

    @org.junit.Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        audit = AuditLogger(db.audit())
    }

    @After fun tearDown() { Session.reset(); db.close() }

    @Test fun fullDayStaysConsistent() = runBlocking {
        Session.reset()
        val createDebt = CreateDebtUseCase(db, audit)
        val pay = AddPaymentUseCase(db, audit)
        val sell = CreateSaleUseCase(db, audit, createDebt)
        val refund = ReturnSaleItemUseCase(db, audit, pay)

        // Ertalab (egasi): kassaga boshlang'ich pul, tovar kirimi, sotuvchi qo'shish
        AddCashEntryUseCase(db, audit)(CashAccount.CASH, CashDirection.IN, CashCategory.OPENING, 1_000_000, Dates.now(), "", "open").getOrThrow()
        val cola = SaveProductUseCase(db, audit)(ProductEntity(name = "Cola", unit = ProductUnit.DONA, costPrice = 7_000, salePrice = 10_000), 0, "p1").getOrThrow()
        val sugar = SaveProductUseCase(db, audit)(ProductEntity(name = "Shakar", unit = ProductUnit.KG, costPrice = 11_000, salePrice = 14_000), 0, "p2").getOrThrow()
        StockMoveUseCase(db, audit)(cola, MovementType.IN, 24_000, 7_000, "kirim", "in1").getOrThrow()
        StockMoveUseCase(db, audit)(sugar, MovementType.IN, 50_000, 11_000, "kirim", "in2").getOrThrow()
        AddCashEntryUseCase(db, audit)(CashAccount.CASH, CashDirection.OUT, CashCategory.GOODS, 718_000, Dates.now(), "tovar puli", "g").getOrThrow()
        AddStaffUseCase(db, audit)("Aziz", Role.CASHIER, "1234").getOrThrow()
        val aliId = db.customers().insert(CustomerEntity(name = "Ali", phone = "+998901112233"))

        // Kun davomida (sotuvchi)
        Session.set(FindStaffByPinUseCase(db)("1234")!!)
        fun line(pid: Long, name: String, unit: ProductUnit, q: Long, price: Long, cost: Long) = CartLine(pid, name, unit, q, price, cost)
        val s1 = sell(NewSale(listOf(line(cola, "Cola", ProductUnit.DONA, 3_000, 10_000, 7_000)), 0, null, 30_000, 0, 0, null, "", requestId = "s1")).getOrThrow()
        sell(NewSale(listOf(line(sugar, "Shakar", ProductUnit.KG, 2_500, 14_000, 11_000)), 0, null, 0, 35_000, 0, null, "", requestId = "s2")).getOrThrow()
        val s3 = sell(NewSale(listOf(line(cola, "Cola", ProductUnit.DONA, 2_000, 10_000, 7_000), line(sugar, "Shakar", ProductUnit.KG, 1_000, 14_000, 11_000)),
            4_000, aliId, 10_000, 0, 20_000, null, "", requestId = "s3")).getOrThrow()
        // Ali nasiyaning bir qismini to'ladi (kartaga)
        val aliDebt = db.sales().sale(s3)!!.debtId!!
        pay(aliDebt, 5_000, Dates.now(), "", "pay1", account = CashAccount.CARD).getOrThrow()

        // Kechqurun (egasi): qaytarish, xarajat, kassa sanog'i
        Session.reset()
        refund(db.sales().items(s1).first().id, 1_000, RefundMode.CASH, "", "ret1").getOrThrow()
        AddCashEntryUseCase(db, audit)(CashAccount.CASH, CashDirection.OUT, CashCategory.RENT, 15_000, Dates.now(), "", "rent").getOrThrow()
        // 1 000 000 − 718 000 + 30 000 + 10 000 − 10 000 (qaytarish) − 15 000 = 297 000
        assertEquals(297_000L, db.finance().balance("CASH"))
        // Kassa sanog'i hisobdagidek chiqdi – farq yozilmaydi
        assertEquals(0L, CashCountUseCase(db, audit)(CashAccount.CASH, 297_000, "", "cnt").getOrThrow())
        assertEquals(40_000L, db.finance().balance("CARD")) // 35 000 savdo + 5 000 to'lov

        // Ombor: cola 24 − 3 − 2 + 1 = 20; shakar 50 − 2,5 − 1 = 46,5 kg
        assertEquals(20_000L, db.catalog().product(cola)!!.stockMilli)
        assertEquals(46_500L, db.catalog().product(sugar)!!.stockMilli)

        // Alining qarzi: 20 000 − 5 000 = 15 000
        val d = db.debts().getDebt(aliDebt)!!
        assertEquals(15_000L, DebtCalculator.compute(d, "Ali", db.debts().activePayments(aliDebt)).remaining)

        // Foyda: savdo 30 000 + 35 000 + 30 000 = 95 000, qaytarish 10 000 → 85 000
        // tannarx: 21 000 + 27 500 + 25 000 − 7 000 = 66 500 → yalpi 18 500; ijara 15 000 → sof 3 500
        val pl = Finance.profitLoss(db.sales().allSales(), db.sales().allReturns(), db.finance().all(), 0, Long.MAX_VALUE)
        assertEquals(85_000L, pl.netSales)
        assertEquals(66_500L, pl.cogs)
        assertEquals(3_500L, pl.netProfit)

        // Sotuvchi nomi savdo va auditda
        assertEquals(setOf("Aziz"), db.sales().allSales().map { it.staffName }.toSet())
        assertTrue(db.audit().all().any { it.actor == "Aziz" && it.entityType == AuditLogger.PAYMENT })

        // Yaxlitlik tekshiruvi – hammasi joyida
        val products = db.catalog().allProducts()
        val sales = db.sales().allSales()
        val debts = db.debts().allDebts()
        val checks = listOf(
            Integrity.stock(products, products.associate { it.id to db.catalog().movementSum(it.id) }),
            Integrity.saleTotals(sales, db.sales().allItems()),
            Integrity.saleDebts(sales, debts),
            Integrity.overpaid(debts, db.debts().allPayments()),
            Integrity.saleCash(sales, db.finance().all()),
        )
        checks.forEach { assertTrue("${it.title}: ${it.problems}", it.ok) }
    }
}
