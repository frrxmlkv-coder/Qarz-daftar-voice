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
import uz.qarzdaftar.pro.domain.DebtCalculator
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.usecase.AddPaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.CancelDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.NewDebt
import uz.qarzdaftar.pro.domain.usecase.ReversePaymentUseCase
import uz.qarzdaftar.pro.domain.usecase.ValidationException

/**
 * Qarz va to'lov mantiqi haqiqiy Room bazasi ustida (xotirada): tranzaksiya, takrordan himoya,
 * ortiqcha to'lov bloki, teskari yozuv (reversal) va audit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DebtUseCasesDbTest {
    private lateinit var db: AppDatabase
    private lateinit var create: CreateDebtUseCase
    private lateinit var pay: AddPaymentUseCase
    private lateinit var reverse: ReversePaymentUseCase
    private lateinit var cancel: CancelDebtUseCase
    private var customerId = 0L

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val audit = AuditLogger(db.audit())
        create = CreateDebtUseCase(db, audit)
        pay = AddPaymentUseCase(db, audit)
        reverse = ReversePaymentUseCase(db, audit)
        cancel = CancelDebtUseCase(db, audit)
        customerId = db.customers().insert(CustomerEntity(name = "Sardor", phone = "+998901234567"))
    }

    @After fun tearDown() = db.close()

    private fun debt(amount: Long, rid: String = "d-$amount-${System.nanoTime()}") = NewDebt(
        customerId = customerId, direction = DebtDirection.GIVEN, principal = amount,
        date = Dates.now(), dueDate = null, note = "", requestId = rid,
    )

    private suspend fun remaining(debtId: Long): Long =
        DebtCalculator.compute(db.debts().getDebt(debtId)!!, "", db.debts().activePayments(debtId)).remaining

    private fun <T> Result<T>.errorMessage(): String = (exceptionOrNull() as? ValidationException)?.message ?: "Xato yo'q: $this"

    @Test fun partialPaymentsReduceRemaining() = runBlocking {
        val id = create(debt(1_000_000)).getOrThrow()
        pay(id, 200_000, Dates.now(), "", "p1").getOrThrow()
        val r = pay(id, 300_000, Dates.now(), "", "p2").getOrThrow()
        assertEquals(500_000L, r.remainingAfter)
        assertEquals(500_000L, remaining(id))
    }

    @Test fun duplicateDebtRequestCreatesOneDebt() = runBlocking {
        val a = create(debt(50_000, rid = "same")).getOrThrow()
        val b = create(debt(50_000, rid = "same")).getOrThrow()
        assertEquals(a, b)
        assertEquals(1, db.debts().allDebts().size)
    }

    @Test fun duplicatePaymentRequestIsIdempotent() = runBlocking {
        val id = create(debt(100_000)).getOrThrow()
        val first = pay(id, 40_000, Dates.now(), "", "same-pay").getOrThrow()
        val second = pay(id, 40_000, Dates.now(), "", "same-pay").getOrThrow()
        assertEquals(first.paymentId, second.paymentId)
        assertEquals(60_000L, remaining(id))
    }

    @Test fun overpaymentIsRejected() = runBlocking {
        val id = create(debt(100_000)).getOrThrow()
        val r = pay(id, 150_000, Dates.now(), "", "over")
        assertTrue(r.errorMessage(), r.errorMessage().contains("ko'p"))
        assertEquals(100_000L, remaining(id))
    }

    @Test fun fullPaymentClosesDebtAndBlocksMore() = runBlocking {
        val id = create(debt(100_000)).getOrThrow()
        assertTrue(pay(id, 100_000, Dates.now(), "", "full").getOrThrow().closed)
        val again = pay(id, 1, Dates.now(), "", "after")
        assertTrue(again.errorMessage(), again.errorMessage().contains("yopilgan"))
    }

    @Test fun reversalRestoresRemainingAndIsAudited() = runBlocking {
        val id = create(debt(100_000)).getOrThrow()
        val p = pay(id, 70_000, Dates.now(), "", "rev").getOrThrow()
        reverse(p.paymentId, "Xato yozilgan").getOrThrow()
        assertEquals(100_000L, remaining(id))
        val actions = db.audit().all().map { it.action }
        assertTrue(actions.toString(), "reverse" in actions)
        // Teskari yozuv izsiz o'chirmaydi: to'lov bazada qoladi, faqat "reversed"
        assertTrue(db.debts().getPayment(p.paymentId)!!.reversed)
    }

    @Test fun cancelledDebtAcceptsNoPayments() = runBlocking {
        val id = create(debt(100_000)).getOrThrow()
        cancel(id, "Xato").getOrThrow()
        val r = pay(id, 10_000, Dates.now(), "", "c")
        assertTrue(r.errorMessage(), r.errorMessage().contains("Bekor"))
    }

    @Test fun invalidInputsAreRejected() = runBlocking {
        assertTrue(create(debt(0)).isFailure)
        assertTrue(create(debt(1_000_000_000_001L)).isFailure)
        val future = debt(1000).copy(date = Dates.endOfDay(Dates.today().plusDays(1)))
        assertTrue(create(future).isFailure)
        val unknown = debt(1000).copy(customerId = 9999)
        assertTrue(create(unknown).errorMessage().contains("Mijoz"))
    }

    @Test fun everyFinancialChangeIsAudited() = runBlocking {
        val id = create(debt(100_000)).getOrThrow()
        pay(id, 100_000, Dates.now(), "", "a1").getOrThrow()
        val actions = db.audit().all().map { "${it.entityType}:${it.action}" }
        assertTrue(actions.toString(), actions.any { it.endsWith(":create") })
        assertTrue(actions.toString(), actions.any { it.endsWith(":closed") })
    }
}
