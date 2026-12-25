package uz.qarzdaftar.pro

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import uz.qarzdaftar.pro.domain.Session
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.model.RefundMode
import uz.qarzdaftar.pro.domain.model.Role
import uz.qarzdaftar.pro.domain.usecase.AddCashEntryUseCase
import uz.qarzdaftar.pro.domain.usecase.AddPaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.AddStaffUseCase
import uz.qarzdaftar.pro.domain.usecase.CancelDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.CartLine
import uz.qarzdaftar.pro.domain.usecase.CreateDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateSaleUseCase
import uz.qarzdaftar.pro.domain.usecase.FindStaffByPinUseCase
import uz.qarzdaftar.pro.domain.usecase.NewDebt
import uz.qarzdaftar.pro.domain.usecase.NewSale
import uz.qarzdaftar.pro.domain.usecase.ReturnSaleItemUseCase
import uz.qarzdaftar.pro.domain.usecase.ReversePaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveProductUseCase
import uz.qarzdaftar.pro.domain.usecase.UpdateStaffUseCase

/** Xodimlar: PIN bilan kirish, rollar bo'yicha ruxsatlar amallarning o'zida tekshirilishi, "kim bajardi" yozilishi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StaffDbTest {
    private lateinit var db: AppDatabase
    private lateinit var audit: AuditLogger
    private lateinit var addStaff: AddStaffUseCase
    private lateinit var updateStaff: UpdateStaffUseCase
    private lateinit var findByPin: FindStaffByPinUseCase
    private lateinit var createDebt: CreateDebtUseCase
    private lateinit var pay: AddPaymentUseCase
    private lateinit var sell: CreateSaleUseCase
    private var customerId = 0L
    private var cola = 0L

    @Before fun setUp() = runBlocking {
        Session.reset()
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        audit = AuditLogger(db.audit())
        addStaff = AddStaffUseCase(db, audit)
        updateStaff = UpdateStaffUseCase(db, audit)
        findByPin = FindStaffByPinUseCase(db)
        createDebt = CreateDebtUseCase(db, audit)
        pay = AddPaymentUseCase(db, audit)
        sell = CreateSaleUseCase(db, audit, createDebt)
        customerId = db.customers().insert(CustomerEntity(name = "Sardor", phone = "+998901234567"))
        cola = SaveProductUseCase(db, audit)(
            ProductEntity(name = "Cola", unit = ProductUnit.DONA, costPrice = 6_000, salePrice = 8_000), 20_000, "c",
        ).getOrThrow()
    }

    @After fun tearDown() { Session.reset(); db.close() }

    private suspend fun loginAs(pin: String) = Session.set(findByPin(pin)!!)
    private fun sale(cash: Long, debt: Long = 0) = runBlocking {
        val p = db.catalog().product(cola)!!
        NewSale(listOf(CartLine(cola, p.name, p.unit, 1_000, p.salePrice, p.costPrice)), 0, if (debt > 0) customerId else null,
            cash, 0, debt, null, "", requestId = "s-${System.nanoTime()}")
    }
    private suspend fun newDebt() = createDebt(NewDebt(customerId, DebtDirection.GIVEN, 100_000, Dates.now(), null, "", requestId = "d-${System.nanoTime()}")).getOrThrow()

    @Test fun loginByPinFindsOnlyActiveStaff() = runBlocking {
        val id = addStaff("Aziz", Role.CASHIER, "1234").getOrThrow()
        assertEquals("Aziz", findByPin("1234")!!.name)
        assertNull(findByPin("9999"))
        updateStaff(id, "Aziz", Role.CASHIER, false, null).getOrThrow()
        assertNull("Faolsizlantirilgan xodim kira olmaydi", findByPin("1234"))
        // PIN ochiq saqlanmaydi
        assertTrue(db.staff().all().none { it.pinHash.contains("1234") || it.pinSalt.contains("1234") })
    }

    @Test fun staffValidation() = runBlocking {
        addStaff("Aziz", Role.CASHIER, "1234").getOrThrow()
        assertTrue("Bir xil PIN", addStaff("Bobur", Role.CASHIER, "1234").isFailure)
        assertTrue("Bir xil ism", addStaff("aziz", Role.MANAGER, "5678").isFailure)
        assertTrue("3 raqam", addStaff("Bobur", Role.CASHIER, "123").isFailure)
        assertTrue("Ikkinchi egasi", addStaff("Bobur", Role.OWNER, "5678").isFailure)
        assertTrue("Bo'sh ism", addStaff(" ", Role.CASHIER, "5678").isFailure)
    }

    @Test fun reactivationNeedsNewPin() = runBlocking {
        val id = addStaff("Aziz", Role.CASHIER, "1234").getOrThrow()
        updateStaff(id, "Aziz", Role.CASHIER, false, null).getOrThrow()
        assertTrue(updateStaff(id, "Aziz", Role.CASHIER, true, null).isFailure)
        updateStaff(id, "Aziz", Role.CASHIER, true, "4321").getOrThrow()
        assertNotNull(findByPin("4321"))
        assertNull(findByPin("1234"))
    }

    @Test fun cashierCanSellAndTakePayments() = runBlocking {
        val debtId = newDebt()
        addStaff("Aziz", Role.CASHIER, "1234").getOrThrow()
        loginAs("1234")
        val saleId = sell(sale(cash = 8_000)).getOrThrow()
        sell(sale(cash = 0, debt = 8_000)).getOrThrow() // nasiya ham mumkin
        pay(debtId, 10_000, Dates.now(), "", "p1").getOrThrow()
        assertEquals("Aziz", db.sales().sale(saleId)!!.staffName)
        val myLogs = db.audit().all().filter { it.actor == "Aziz" }
        assertTrue(myLogs.any { it.entityType == "sale" } && myLogs.any { it.entityType == AuditLogger.PAYMENT })
    }

    @Test fun cashierIsBlockedFromSensitiveActions() = runBlocking {
        val debtId = newDebt()
        val pid = pay(debtId, 10_000, Dates.now(), "", "p0").getOrThrow().paymentId
        val saleId = sell(sale(cash = 8_000)).getOrThrow()
        val item = db.sales().items(saleId).first()
        addStaff("Aziz", Role.CASHIER, "1234").getOrThrow()
        loginAs("1234")

        assertTrue(CancelDebtUseCase(db, audit)(debtId, "xato").isFailure)
        assertTrue(ReversePaymentUseCase(db, audit)(pid, "xato").isFailure)
        assertTrue(ReturnSaleItemUseCase(db, audit, pay)(item.id, 1_000, RefundMode.CASH, "", "r").isFailure)
        assertTrue(AddCashEntryUseCase(db, audit)(CashAccount.CASH, CashDirection.OUT, CashCategory.RENT, 1_000, Dates.now(), "", "e").isFailure)
        assertTrue(SaveProductUseCase(db, audit)(db.catalog().product(cola)!!.copy(salePrice = 1), 0, "x").isFailure)
        assertTrue(addStaff("Bobur", Role.MANAGER, "5678").isFailure)

        // Hech narsa o'zgarmadi
        assertTrue(db.debts().getPayment(pid)!!.reversed.not())
        assertEquals(8_000L, db.catalog().product(cola)!!.salePrice)
        assertEquals(0L, db.sales().item(item.id)!!.returnedMilli)
    }

    @Test fun managerCanReturnButNotManageStaff() = runBlocking {
        val saleId = sell(sale(cash = 8_000)).getOrThrow()
        addStaff("Dilshod", Role.MANAGER, "2468").getOrThrow()
        loginAs("2468")
        ReturnSaleItemUseCase(db, audit, pay)(db.sales().items(saleId).first().id, 1_000, RefundMode.CASH, "", "r").getOrThrow()
        assertTrue(addStaff("Bobur", Role.CASHIER, "5678").isFailure)
        assertTrue(db.audit().all().any { it.action == "return" && it.actor == "Dilshod" })
    }
}
