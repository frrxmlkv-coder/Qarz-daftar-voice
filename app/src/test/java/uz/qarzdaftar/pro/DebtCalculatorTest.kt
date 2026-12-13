package uz.qarzdaftar.pro

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.qarzdaftar.pro.database.DebtEntity
import uz.qarzdaftar.pro.database.DebtPaymentEntity
import uz.qarzdaftar.pro.domain.DebtCalculator
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtStatus
import uz.qarzdaftar.pro.domain.model.InterestType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class DebtCalculatorTest {
    private fun ms(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 12 * 3600_000L
    private val toDate: (Long) -> LocalDate = { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
    private val start = LocalDate.of(2026, 1, 1)

    private fun debt(principal: Long, due: LocalDate? = null, type: InterestType = InterestType.NONE, bp: Long = 0, cancelled: Boolean = false) =
        DebtEntity(
            id = 1, customerId = 1, direction = DebtDirection.GIVEN, principal = principal, date = ms(start),
            dueDate = due?.let(::ms), interestType = type, interestRateBp = bp, cancelled = cancelled,
            requestId = "r", createdAt = ms(start),
        )

    private fun pay(id: Long, amount: Long, d: LocalDate, reversed: Boolean = false) =
        DebtPaymentEntity(id = id, debtId = 1, amount = amount, date = ms(d), reversed = reversed, requestId = "p$id")

    private fun calc(d: DebtEntity, p: List<DebtPaymentEntity>, now: LocalDate) = DebtCalculator.compute(d, "X", p, ms(now), toDate)

    @Test fun partialPaymentSpecExample() {
        val s = calc(debt(1_000_000), listOf(pay(1, 400_000, start.plusDays(3))), start.plusDays(5))
        assertEquals(600_000L, s.remaining)
        assertEquals(400_000L, s.paidTotal)
        assertEquals(DebtStatus.PARTIAL, s.status)
    }

    @Test fun fullPaymentCloses() {
        val s = calc(debt(500_000), listOf(pay(1, 200_000, start.plusDays(1)), pay(2, 300_000, start.plusDays(2))), start.plusDays(10))
        assertEquals(0L, s.remaining)
        assertEquals(DebtStatus.CLOSED, s.status)
    }

    @Test fun reversedPaymentIgnored() {
        val s = calc(debt(500_000), listOf(pay(1, 500_000, start.plusDays(1), reversed = true)), start.plusDays(2))
        assertEquals(500_000L, s.remaining)
    }

    @Test fun overdue() {
        val s = calc(debt(100_000, due = start.plusDays(5)), emptyList(), start.plusDays(6))
        assertEquals(DebtStatus.OVERDUE, s.status)
    }

    @Test fun dueSoon() {
        val s = calc(debt(100_000, due = start.plusDays(5)), emptyList(), start.plusDays(3))
        assertEquals(DebtStatus.DUE_SOON, s.status)
    }

    @Test fun cancelled() {
        val s = calc(debt(100_000, cancelled = true), emptyList(), start.plusDays(3))
        assertEquals(DebtStatus.CANCELLED, s.status)
        assertEquals(0L, s.remaining)
    }

    @Test fun interestFreeHasNoInterest() {
        val s = calc(debt(1_000_000), emptyList(), start.plusDays(365))
        assertEquals(0L, s.interestAccrued)
        assertEquals(1_000_000L, s.remaining)
    }

    @Test fun monthlySimpleInterest() {
        // 1 000 000 so'm, oyiga 3% → 30 kunda 30 000 so'm
        val s = calc(debt(1_000_000, type = InterestType.MONTHLY, bp = 300), emptyList(), start.plusDays(30))
        assertEquals(30_000L, s.interestAccrued)
        assertEquals(1_030_000L, s.remaining)
    }

    @Test fun dailyInterestPaymentGoesToInterestFirst() {
        // 100 000, kuniga 1% → 10 kunda 10 000 foiz. 30 000 to'lov: 10 000 foiz + 20 000 asosiy.
        val s = calc(debt(100_000, type = InterestType.DAILY, bp = 100), listOf(pay(1, 30_000, start.plusDays(10))), start.plusDays(10))
        assertEquals(10_000L, s.interestPaid)
        assertEquals(20_000L, s.principalPaid)
        assertEquals(80_000L, s.remaining)
    }

    @Test fun interestAccruesOnRemainingPrincipal() {
        // 100 000, kuniga 1%: 10 kun → 10 000 foiz; 60 000 to'lov (10 000 foiz + 50 000 asosiy);
        // keyingi 10 kun qolgan 50 000 ga → 5 000 foiz. Qoldiq 55 000.
        val s = calc(debt(100_000, type = InterestType.DAILY, bp = 100), listOf(pay(1, 60_000, start.plusDays(10))), start.plusDays(20))
        assertEquals(15_000L, s.interestAccrued)
        assertEquals(55_000L, s.remaining)
    }

    private fun inst(seq: Int, due: LocalDate, amount: Long) =
        uz.qarzdaftar.pro.database.DebtInstallmentEntity(id = seq.toLong(), debtId = 1, seq = seq, dueDate = ms(due), amount = amount)

    private val schedule get() = listOf(
        inst(1, start.plusMonths(1), 400_000), inst(2, start.plusMonths(2), 300_000), inst(3, start.plusMonths(3), 300_000),
    )

    @Test fun installmentsPaidInOrder() {
        val s = DebtCalculator.compute(debt(1_000_000), "X", listOf(pay(1, 500_000, start.plusDays(20))), ms(start.plusDays(25)), toDate, schedule)
        assertEquals(uz.qarzdaftar.pro.domain.model.InstallmentStatus.PAID, s.installments[0].status)
        assertEquals(uz.qarzdaftar.pro.domain.model.InstallmentStatus.PARTIAL, s.installments[1].status)
        assertEquals(100_000L, s.installments[1].paid)
        assertEquals(ms(start.plusMonths(2)), s.nextDue)
        assertEquals(DebtStatus.PARTIAL, s.status)
    }

    @Test fun overdueInstallmentMakesDebtOverdue() {
        // Birinchi bo'lak muddati o'tdi, to'lov yo'q – qarz muddati (oxirgi bo'lak) hali uzoq bo'lsa ham "muddati o'tgan"
        val s = DebtCalculator.compute(debt(1_000_000, due = start.plusMonths(3)), "X", emptyList(), ms(start.plusMonths(1).plusDays(2)), toDate, schedule)
        assertEquals(DebtStatus.OVERDUE, s.status)
        assertEquals(400_000L, s.overdueAmount)
    }

    @Test fun planEqualSumsExactly() {
        val p = DebtCalculator.planEqual(1_000_000, 3, start)
        assertEquals(3, p.size)
        assertEquals(1_000_000L, p.sumOf { it.second })
        assertEquals(333_333L, p[0].second)
        assertEquals(333_334L, p[2].second)
        assertEquals(start.plusMonths(2), p[2].first)
    }

    @Test fun rateParsing() {
        assertEquals(250L, DebtCalculator.parseRateBp("2,5"))
        assertEquals(300L, DebtCalculator.parseRateBp("3"))
        assertEquals("2,5%", DebtCalculator.formatRate(250))
    }
}
