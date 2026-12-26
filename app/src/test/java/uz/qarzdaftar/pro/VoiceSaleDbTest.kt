package uz.qarzdaftar.pro

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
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
import uz.qarzdaftar.pro.data.AuditLogger
import uz.qarzdaftar.pro.data.CommerceRepository
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.ProductEntity
import uz.qarzdaftar.pro.domain.Session
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.usecase.AddCashEntryUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateDebtUseCase
import uz.qarzdaftar.pro.domain.usecase.CreateSaleUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveCustomerUseCase
import uz.qarzdaftar.pro.domain.usecase.SaveProductUseCase
import uz.qarzdaftar.pro.data.Ledger
import uz.qarzdaftar.pro.feature.voice.BusinessVoice
import uz.qarzdaftar.pro.voice.VoiceParser
import java.time.LocalDate

/** Ovozli savdo va xarajat butun zanjir bo'ylab: gap → tasdiqlash ma'lumoti → baza. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VoiceSaleDbTest {
    private lateinit var db: AppDatabase
    private lateinit var biz: BusinessVoice
    private val empty = Ledger(emptyList(), emptyList(), emptyList(), emptyMap())
    private var cola = 0L

    @Before fun setUp() = runBlocking {
        Session.reset()
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val audit = AuditLogger(db.audit())
        biz = BusinessVoice(
            CommerceRepository(db.catalog(), db.sales(), db.customers()), db.sales(), db.finance(),
            CreateSaleUseCase(db, audit, CreateDebtUseCase(db, audit)), AddCashEntryUseCase(db, audit), SaveCustomerUseCase(db, audit),
        )
        val save = SaveProductUseCase(db, audit)
        cola = save(ProductEntity(name = "Coca-Cola 1.5L", unit = ProductUnit.DONA, costPrice = 9_000, salePrice = 12_000), 10_000, "p1").getOrThrow()
        save(ProductEntity(name = "Non", unit = ProductUnit.DONA, costPrice = 3_000, salePrice = 4_000), 50_000, "p2").getOrThrow()
        Unit
    }

    @After fun tearDown() { Session.reset(); db.close() }

    private fun cmd(text: String, known: List<String> = emptyList()) = VoiceParser.parse(text, known, LocalDate.now())

    @Test fun spokenSaleReducesStockAndGoesToCash() = runBlocking {
        val (draft, hint) = biz.saleDraft(cmd("2 ta kola sotildi"), empty)
        assertNull(hint)
        assertEquals(cola, draft.product?.id)
        assertEquals(24_000L, draft.total)
        biz.confirmSale(draft, empty)
        assertEquals(8_000L, db.catalog().product(cola)!!.stockMilli)
        assertEquals(24_000L, db.finance().balance("CASH"))
        val sale = db.sales().allSales().single()
        assertEquals("voice", sale.source)
        assertEquals(6_000L, sale.total - sale.costTotal) // foyda
        // takroriy "Sotish" bosilsa ham bitta savdo
        biz.confirmSale(draft, empty)
        assertEquals(1, db.sales().allSales().size)
    }

    @Test fun spokenCreditSaleCreatesCustomerDebt() = runBlocking {
        val (draft, _) = biz.saleDraft(cmd("Jasurga nasiyaga 5 ta non sotdim"), empty)
        val d = draft.copy(customerText = "Jasur")
        biz.confirmSale(d, empty)
        val sale = db.sales().allSales().single()
        assertEquals(20_000L, sale.debtAmount)
        assertNotNull(sale.debtId)
        assertEquals("Jasur", db.customers().get(sale.customerId!!)!!.name)
        assertEquals(0L, db.finance().balance("CASH"))
    }

    @Test fun notEnoughStockIsWarnedAndRejected() = runBlocking {
        val (draft, hint) = biz.saleDraft(cmd("20 ta kola sotildi"), empty)
        assertTrue(hint!!.contains("Omborda"))
        assertTrue(runCatching { biz.confirmSale(draft, empty) }.isFailure)
        assertEquals(10_000L, db.catalog().product(cola)!!.stockMilli)
    }

    @Test fun unknownProductBecomesFreeSaleWithSpokenPrice() = runBlocking {
        val (draft, _) = biz.saleDraft(cmd("Bugun 300 ming so'mlik savdo qildim"), empty)
        assertNull(draft.product)
        biz.confirmSale(draft, empty)
        assertEquals(300_000L, db.sales().allSales().single().total)
    }

    @Test fun stockAndLowStockAnswers() = runBlocking {
        val r = biz.stock(cmd("kola qancha qoldi"))!!
        assertTrue(r.lines.single().value.startsWith("10"))
        assertNull(biz.stock(cmd("banan qancha qoldi")))
        db.catalog().updateProduct(db.catalog().product(cola)!!.copy(minStockMilli = 10_000))
        assertEquals("Coca-Cola 1.5L", biz.lowStock().lines.single().title)
    }

    @Test fun spokenExpenseIsRecorded() = runBlocking {
        val d = biz.expenseDraft(cmd("Ijara uchun 2 million xarajat"))
        assertEquals(CashCategory.RENT, d.category)
        biz.confirmExpense(d)
        assertEquals(-2_000_000L, db.finance().balance("CASH"))
        val pr = biz.profit(cmd("bugungi foyda"))
        assertEquals("Sof foyda", pr.lines.last().title)
        assertTrue(pr.lines.last().value.contains("2 000 000"))
    }

    @Test fun severalProductsSoldInOneCheck() = runBlocking {
        val (draft, hint) = biz.saleDraft(cmd("2 ta kola va 3 ta non sotildi"), empty)
        assertNull(hint)
        assertEquals(2, draft.lines.size)
        assertEquals(36_000L, draft.total) // 2×12 000 + 3×4 000
        biz.confirmSale(draft, empty)
        val sale = db.sales().allSales().single()
        assertEquals(2, db.sales().items(sale.id).size)
        assertEquals(8_000L, db.catalog().product(cola)!!.stockMilli)
        assertEquals(36_000L, db.finance().balance("CASH"))
    }
}
