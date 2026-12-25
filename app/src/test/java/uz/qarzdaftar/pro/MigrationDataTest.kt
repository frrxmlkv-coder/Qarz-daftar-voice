package uz.qarzdaftar.pro

import android.app.Application
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.domain.DebtCalculator

/**
 * Haqiqiy migratsiya testi: eski versiyadagi bazaga foydalanuvchi ma'lumoti yoziladi, keyin ilovadagi
 * migratsiyalar ishga tushiriladi va (1) sxema Room kutganiga aynan mos kelishi, (2) mijoz, qarz va to'lovlar
 * yo'qolmagani tekshiriladi. Har bir yangi baza versiyasida shu yerga test qo'shiladi.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MigrationDataTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private val allMigrations = arrayOf(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)

    private fun seedVersion1() {
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                """INSERT INTO customers (id, name, phone, phone2, address, note, groupId, smsEnabled, archived, createdAt, updatedAt, deletedAt)
                   VALUES (1, 'Sardor', '+998901234567', '', 'Kitob', 'eski mijoz', NULL, 1, 0, 1000, 1000, NULL)"""
            )
            execSQL(
                """INSERT INTO debts (id, customerId, direction, principal, date, dueDate, note, interestType, interestRateBp,
                   cancelled, cancelReason, source, requestId, createdAt, updatedAt)
                   VALUES (10, 1, 'GIVEN', 1000000, 1000, NULL, 'un', 'NONE', 0, 0, '', 'manual', 'req-debt', 1000, 1000)"""
            )
            execSQL(
                """INSERT INTO debt_payments (id, debtId, amount, date, note, reversed, reverseReason, source, requestId, createdAt, updatedAt)
                   VALUES (100, 10, 200000, 2000, '', 0, '', 'manual', 'req-pay-1', 2000, 2000)"""
            )
            execSQL(
                """INSERT INTO debt_payments (id, debtId, amount, date, note, reversed, reverseReason, source, requestId, createdAt, updatedAt)
                   VALUES (101, 10, 300000, 3000, '', 1, 'xato', 'manual', 'req-pay-2', 3000, 3000)"""
            )
            close()
        }
    }

    @Test fun migrate1To2_schemaValid() {
        seedVersion1()
        helper.runMigrationsAndValidate(dbName, 2, true, AppDatabase.MIGRATION_1_2).close()
    }

    @Test fun migrate2To3_schemaValid() {
        helper.createDatabase(dbName, 2).close()
        helper.runMigrationsAndValidate(dbName, 3, true, AppDatabase.MIGRATION_2_3).close()
    }

    @Test fun migrate3To4_schemaValid() {
        helper.createDatabase(dbName, 3).close()
        helper.runMigrationsAndValidate(dbName, 4, true, AppDatabase.MIGRATION_3_4).close()
    }

    @Test fun migrate4To5_schemaValid() {
        helper.createDatabase(dbName, 4).close()
        helper.runMigrationsAndValidate(dbName, 5, true, AppDatabase.MIGRATION_4_5).close()
    }

    /** Eng muhim holat: eng eski versiyadan eng yangisiga, ma'lumot yo'qolmasdan. */
    @Test fun migrateAll_keepsUserData() = runBlocking {
        seedVersion1()
        helper.runMigrationsAndValidate(dbName, 5, true, *allMigrations).close()

        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, dbName)
            .addMigrations(*allMigrations)
            .allowMainThreadQueries()
            .build()
        try {
            val customer = db.customers().get(1)!!
            assertEquals("Sardor", customer.name)
            assertEquals("+998901234567", customer.phone)
            val debt = db.debts().getDebt(10)!!
            assertEquals(1_000_000L, debt.principal)
            assertEquals("req-debt", debt.requestId)
            assertEquals(2, db.debts().allPayments().size)
            // Bekor qilingan to'lov hisobga olinmaydi: 1 000 000 − 200 000 = 800 000
            val remaining = DebtCalculator.compute(debt, customer.name, db.debts().activePayments(10)).remaining
            assertEquals(800_000L, remaining)
            // Yangi kassa jadvali bo'sh va ishlaydi
            assertEquals(0L, db.finance().balance("CASH"))
            // Xodimlar jadvali bo'sh, eski audit yozuvlari egasiniki (actor bo'sh)
            assertEquals(0, db.staff().all().size)
            assertTrue(db.audit().all().all { it.actor.isEmpty() })
        } finally {
            db.close()
        }
    }
}
