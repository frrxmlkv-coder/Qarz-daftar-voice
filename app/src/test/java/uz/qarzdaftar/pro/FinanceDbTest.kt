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
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.domain.Finance
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashAccount.CARD
import uz.qarzdaftar.pro.domain.model.CashAccount.CASH
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.model.RefundMode
import uz.qarzdaftar.pro.domain.usecase.AddCashEntryUseCase
import uz.qarzdaftar.pro.domain.usecase.AddPaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.CancelCashEntryUseCase
import uz.qarzdaftar.pro.domain.usecase.CartLine
import uz.qarzdaftar.pro.domain.usecase.CashCountUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateSaleUseCase
import uz.qarzdaftar.pro.domain.usecase.NewDebt
import uz.qarzdaftar.pro.domain.usecase.NewSale
import uz.qarzdaftar.pro.domain.usecase.ReturnSaleItemUseCase
import uz.qarzdaftar.pro.domain.usecase.ReversePaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveProductUseCase
import uz.qarzdaftar.pro.domain.usecase.TransferCashUseCase

/** Kassa va moliya: savdo/qaytarish/to'lovlar kassaga avtomatik yozilishi, qo'lda yozuvlar, sanoq, foyda-zarar. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FinanceDbTest {
    private lateinit var db: AppDatabase
    private lateinit var sell: CreateSaleUseCase
    private lateinit var refund: ReturnSaleItemUseCase
    private lateinit var createDebt: CreateDebtUseCase
    private lateinit var pay: AddPaymentUseCase
    private lateinit var reverse: ReversePaymentUseCase
    private lateinit var addEntry: AddCashEntryUseCase
    private lateinit var transfer: TransferCashUseCase
    private lateinit var count: CashCountUseCase
    private lateinit var cancel: CancelCashEntryUseCase
    private var customerId = 0L
    private var cola = 0L // 20 dona, 8 000 so'm, tannarx 6 000

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val audit = AuditLogger(db.audit())
        createDebt = CreateDebtUseCase(db, audit)
        pay = AddPaymentUseCase(db, audit)
        sell = CreateSaleUseCase(db, audit, createDebt)
        refund = ReturnSaleItemUseCase(db, audit, pay)
        reverse = ReversePaymentUseCase(db, audit)
        addEntry = AddCashEntryUseCase(db, audit)
        transfer = TransferCashUseCase(db, audit)
        count = CashCountUseCase(db, audit)
        cancel = CancelCashEntryUseCase(db, audit)
        customerId = db.customers().insert(CustomerEntity(name = "Sardor", phone = "+998901234567"))
        cola = SaveProductUseCase(db, audit)(
            ProductEntity(name = "Cola", unit = ProductUnit.DONA, costPrice = 6_000, salePrice = 8_000), 20_000, "c",
        ).getOrThrow()
    }

    @After fun tearDown() = db.close()

    private suspend fun balance(a: CashAccount) = db.finance().balance(a.name)
    private suspend fun entries() = db.finance().all()

    private fun sale(qty: Int, cash: Long, card: Long = 0, debt: Long = 0, rid: String = "s-${System.nanoTime()}") = runBlocking {
        val p = db.catalog().product(cola)!!
        NewSale(listOf(CartLine(cola, p.name, p.unit, qty * 1000L, p.salePrice, p.costPrice)), 0,
            if (debt > 0) customerId else null, cash, card, debt, null, "", requestId = rid)
    }

    private suspend fun newDebt(dir: DebtDirection, amount: Long) = createDebt(
        NewDebt(customerId, dir, amount, Dates.now(), null, "", requestId = "d-${System.nanoTime()}"),
    ).getOrThrow()

    @Test fun saleCashAndCardGoToAccounts_debtPartDoesNot() = runBlocking {
        // 5 cola = 40 000: naqd 15 000, karta 10 000, nasiya 15 000
        sell(sale(5, cash = 15_000, card = 10_000, debt = 15_000)).getOrThrow()
        assertEquals(15_000L, balance(CASH))
        assertEquals(10_000L, balance(CARD))
        assertTrue(entries().all { it.category == CashCategory.SALE })
    }

    @Test fun failedSaleWritesNoCash() = runBlocking {
        val r = sell(sale(50, cash = 400_000)) // omborda 20 ta
        assertTrue(r.isFailure)
        assertEquals(0, entries().size)
    }

    @Test fun cashRefundLeavesCash_debtRefundDoesNot() = runBlocking {
        val cashSale = sell(sale(2, cash = 16_000)).getOrThrow()
        val item = db.sales().items(cashSale).first()
        refund(item.id, 1_000, RefundMode.CASH, "", "r1").getOrThrow()
        assertEquals(8_000L, balance(CASH))

        val debtSale = sell(sale(2, cash = 0, debt = 16_000)).getOrThrow()
        val item2 = db.sales().items(debtSale).first()
        refund(item2.id, 1_000, RefundMode.DEBT, "", "r2").getOrThrow()
        assertEquals("Nasiyadan ayirish pul emas – kassaga yozilmaydi", 8_000L, balance(CASH))
        assertEquals(0, entries().count { it.category == CashCategory.DEBT_PAYMENT })
    }

    @Test fun debtPaymentsMoveMoneyByDirection() = runBlocking {
        val given = newDebt(DebtDirection.GIVEN, 100_000)
        val taken = newDebt(DebtDirection.TAKEN, 50_000)
        pay(given, 30_000, Dates.now(), "", "p1", account = CARD).getOrThrow()
        pay(taken, 20_000, Dates.now(), "", "p2").getOrThrow()
        assertEquals(30_000L, balance(CARD))
        assertEquals(-20_000L, balance(CASH))
    }

    @Test fun duplicatePaymentWritesCashOnce() = runBlocking {
        val d = newDebt(DebtDirection.GIVEN, 100_000)
        pay(d, 10_000, Dates.now(), "", "same").getOrThrow()
        pay(d, 10_000, Dates.now(), "", "same").getOrThrow()
        assertEquals(1, entries().size)
        assertEquals(10_000L, balance(CASH))
    }

    @Test fun reversedPaymentCancelsCashEntry() = runBlocking {
        val d = newDebt(DebtDirection.GIVEN, 100_000)
        val pid = pay(d, 40_000, Dates.now(), "", "p").getOrThrow().paymentId
        reverse(pid, "xato").getOrThrow()
        assertEquals(0L, balance(CASH))
        assertTrue(entries().single().cancelled)
    }

    @Test fun manualEntriesAreValidated() = runBlocking {
        addEntry(CASH, CashDirection.OUT, CashCategory.RENT, 5_000, Dates.now(), "may", "e1").getOrThrow()
        assertEquals(-5_000L, balance(CASH))
        assertTrue(addEntry(CASH, CashDirection.IN, CashCategory.SALE, 5_000, Dates.now(), "", "e2").isFailure)
        assertTrue(addEntry(CASH, CashDirection.IN, CashCategory.RENT, 5_000, Dates.now(), "", "e3").isFailure)
        assertTrue(addEntry(CASH, CashDirection.OUT, CashCategory.RENT, 0, Dates.now(), "", "e4").isFailure)
        assertTrue(addEntry(CASH, CashDirection.OUT, CashCategory.RENT, 1, Dates.now() + 3 * 86_400_000L, "", "e5").isFailure)
        addEntry(CASH, CashDirection.OUT, CashCategory.RENT, 5_000, Dates.now(), "may", "e1").getOrThrow() // takror
        assertEquals(1, entries().size)
    }

    @Test fun transferMovesMoneyAndCancelsBothLegs() = runBlocking {
        addEntry(CASH, CashDirection.IN, CashCategory.OPENING, 100_000, Dates.now(), "", "o").getOrThrow()
        transfer(CASH, CARD, 60_000, Dates.now(), "", "t").getOrThrow()
        transfer(CASH, CARD, 60_000, Dates.now(), "", "t").getOrThrow() // takror
        assertEquals(40_000L, balance(CASH))
        assertEquals(60_000L, balance(CARD))
        assertTrue(transfer(CASH, CASH, 1, Dates.now(), "", "t2").isFailure)

        val leg = entries().first { it.category == CashCategory.TRANSFER && it.direction == CashDirection.IN }
        cancel(leg.id, "xato").getOrThrow()
        assertEquals(100_000L, balance(CASH))
        assertEquals(0L, balance(CARD))
    }

    @Test fun cashCountRecordsDifference() = runBlocking {
        sell(sale(5, cash = 40_000)).getOrThrow()
        assertEquals(0L, count(CASH, 40_000, "", "c0").getOrThrow())
        assertEquals(1, entries().size)
        assertEquals(-3_000L, count(CASH, 37_000, "", "c1").getOrThrow())
        assertEquals(37_000L, balance(CASH))
        val adj = entries().single { it.category == CashCategory.ADJUSTMENT }
        assertEquals(CashDirection.OUT, adj.direction)
        assertEquals(3_000L, adj.amount)
    }

    @Test fun automaticEntriesCannotBeCancelledManually() = runBlocking {
        sell(sale(1, cash = 8_000)).getOrThrow()
        val e = entries().single()
        assertTrue(cancel(e.id, "sabab").isFailure)
        assertTrue(cancel(e.id, " ").isFailure)
        assertEquals(8_000L, balance(CASH))
    }

    @Test fun profitLossCountsOnlyRealExpenses() = runBlocking {
        // savdo 5 × 8 000 = 40 000, tannarx 30 000 → yalpi foyda 10 000
        addEntry(CASH, CashDirection.IN, CashCategory.OPENING, 200_000, Dates.now(), "", "open").getOrThrow()
        sell(sale(5, cash = 40_000)).getOrThrow()
        addEntry(CASH, CashDirection.OUT, CashCategory.RENT, 4_000, Dates.now(), "", "rent").getOrThrow()
        addEntry(CASH, CashDirection.OUT, CashCategory.GOODS, 100_000, Dates.now(), "", "goods").getOrThrow()
        addEntry(CASH, CashDirection.OUT, CashCategory.OWNER_DRAW, 7_000, Dates.now(), "", "owner").getOrThrow()
        addEntry(CASH, CashDirection.IN, CashCategory.OTHER_INCOME, 500, Dates.now(), "", "inc").getOrThrow()
        val cancelled = addEntry(CASH, CashDirection.OUT, CashCategory.SALARY, 9_000, Dates.now(), "", "sal").getOrThrow()
        cancel(cancelled, "xato").getOrThrow()
        count(CASH, balance(CASH) - 1_000, "", "cnt").getOrThrow() // kamomad 1 000

        val pl = Finance.profitLoss(db.sales().allSales(), db.sales().allReturns(), entries(), 0, Long.MAX_VALUE)
        assertEquals(40_000L, pl.netSales)
        assertEquals(30_000L, pl.cogs)
        assertEquals(10_000L, pl.grossProfit)
        assertEquals(mapOf(CashCategory.RENT to 4_000L), pl.expenses)
        assertEquals(-1_000L, pl.cashDifference)
        // 10 000 + 500 − 1 000 − 4 000 = 5 500 (tovar xaridi, egasi olgan pul, bekor qilingan maosh kirmaydi)
        assertEquals(5_500L, pl.netProfit)

        val flow = Finance.cashFlow(entries(), 0, Long.MAX_VALUE)
        assertEquals(240_500L, flow.totalIn) // boshlang'ich qoldiq + savdo + boshqa daromad
        assertEquals(112_000L, flow.totalOut) // 4 000 + 100 000 + 7 000 + 1 000
    }

    @Test fun profitLossSubtractsReturns() = runBlocking {
        val id = sell(sale(5, cash = 40_000)).getOrThrow()
        refund(db.sales().items(id).first().id, 2_000, RefundMode.CASH, "", "r").getOrThrow()
        val pl = Finance.profitLoss(db.sales().allSales(), db.sales().allReturns(), entries(), 0, Long.MAX_VALUE)
        assertEquals(24_000L, pl.netSales)
        assertEquals(18_000L, pl.cogs)
        assertEquals(6_000L, pl.netProfit)
        assertEquals(24_000L, balance(CASH))
    }
}
