package uz.qarzdaftar.pro.domain

import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.database.DebtEntity
import uz.qarzdaftar.pro.database.DebtPaymentEntity
import uz.qarzdaftar.pro.database.DebtInstallmentEntity
import uz.qarzdaftar.pro.domain.model.InstallmentState
import uz.qarzdaftar.pro.domain.model.InstallmentStatus
import uz.qarzdaftar.pro.domain.model.DebtState
import uz.qarzdaftar.pro.domain.model.DebtStatus
import uz.qarzdaftar.pro.domain.model.InterestType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Qarz hisob-kitobi (sof funksiya, test qilinadi).
 *
 * Foiz – oddiy (murakkab emas) foiz: har kuni qolgan ASOSIY qarzga hisoblanadi.
 *   Kunlik: kuniga stavka%. Oylik: oyiga stavka%, kunlarga bo'lib (30 kun = 1 oy).
 * To'lov avval yig'ilgan foizni, keyin asosiy qarzni yopadi.
 */
object DebtCalculator {
    const val DUE_SOON_DAYS = 3L

    fun compute(
        debt: DebtEntity,
        customerName: String,
        allPayments: List<DebtPaymentEntity>,
        now: Long = Dates.now(),
        toDate: (Long) -> LocalDate = Dates::toLocalDate,
        installments: List<DebtInstallmentEntity> = emptyList(),
    ): DebtState {
        val payments = allPayments.filter { !it.reversed }.sortedWith(compareBy({ it.date }, { it.id }))
        var principalRem = BigDecimal(debt.principal)
        var interestUnpaid = BigDecimal.ZERO
        var interestAccrued = BigDecimal.ZERO
        var interestPaid = BigDecimal.ZERO
        var principalPaid = BigDecimal.ZERO
        var last = toDate(debt.date)

        fun accrue(to: LocalDate) {
            if (debt.interestType == InterestType.NONE || debt.interestRateBp <= 0) return
            val days = ChronoUnit.DAYS.between(last, to)
            if (days <= 0 || principalRem.signum() <= 0) return
            var i = principalRem.multiply(BigDecimal(debt.interestRateBp)).multiply(BigDecimal(days))
                .divide(BigDecimal(10_000), 6, RoundingMode.HALF_UP)
            if (debt.interestType == InterestType.MONTHLY) i = i.divide(BigDecimal(30), 6, RoundingMode.HALF_UP)
            interestUnpaid += i
            interestAccrued += i
            last = to
        }

        for (p in payments) {
            val pd = toDate(p.date)
            if (pd.isAfter(last)) accrue(pd)
            var amount = BigDecimal(p.amount)
            val toInterest = amount.min(interestUnpaid)
            interestUnpaid -= toInterest
            interestPaid += toInterest
            amount -= toInterest
            val toPrincipal = amount.min(principalRem)
            principalRem -= toPrincipal
            principalPaid += toPrincipal
        }
        val today = toDate(now)
        if (principalRem.signum() > 0 && today.isAfter(last)) accrue(today)

        fun r(b: BigDecimal) = b.setScale(0, RoundingMode.HALF_UP).toLong()
        val interestRem = r(interestUnpaid)
        val principalRemL = r(principalRem)
        val remaining = principalRemL + interestRem
        val paidTotal = payments.sumOf { it.amount }

        // Bo'lib to'lash: to'langan summa bo'laklarga tartib bo'yicha taqsimlanadi
        var pool = paidTotal
        val inst = installments.sortedBy { it.seq }.map { i ->
            val covered = minOf(pool, i.amount).coerceAtLeast(0)
            pool -= covered
            val st = when {
                covered >= i.amount -> InstallmentStatus.PAID
                toDate(i.dueDate).isBefore(today) -> InstallmentStatus.OVERDUE
                covered > 0 -> InstallmentStatus.PARTIAL
                else -> InstallmentStatus.PENDING
            }
            InstallmentState(i.id, i.seq, i.dueDate, i.amount, covered, st)
        }
        val open = !debt.cancelled && remaining > 0
        val nextDue: Long? = when {
            !open -> null
            inst.isNotEmpty() -> inst.firstOrNull { it.status != InstallmentStatus.PAID }?.dueDate ?: debt.dueDate
            else -> debt.dueDate
        }
        val overdueAmount = inst.filter { it.status == InstallmentStatus.OVERDUE }.sumOf { it.left }

        val status = when {
            debt.cancelled -> DebtStatus.CANCELLED
            remaining <= 0 -> DebtStatus.CLOSED
            nextDue != null && toDate(nextDue).isBefore(today) -> DebtStatus.OVERDUE
            nextDue != null && ChronoUnit.DAYS.between(today, toDate(nextDue)) <= DUE_SOON_DAYS -> DebtStatus.DUE_SOON
            paidTotal > 0 -> DebtStatus.PARTIAL
            now - debt.createdAt < 24 * 3600 * 1000L -> DebtStatus.NEW
            else -> DebtStatus.ACTIVE
        }

        return DebtState(
            debt = debt,
            customerName = customerName,
            principalPaid = r(principalPaid),
            interestAccrued = r(interestAccrued),
            interestPaid = r(interestPaid),
            paidTotal = paidTotal,
            principalRemaining = principalRemL,
            interestRemaining = interestRem,
            remaining = if (debt.cancelled) 0 else remaining,
            status = status,
            payments = allPayments.sortedByDescending { it.date },
            installments = inst,
            nextDue = nextDue,
            overdueAmount = overdueAmount,
        )
    }

    /**
     * Teng bo'laklarga bo'lish: [count] ta oylik to'lov, birinchisi [firstDue] kuni.
     * Yaxlitlash qoldig'i oxirgi bo'lakka qo'shiladi (jami aynan [total] ga teng).
     */
    fun planEqual(total: Long, count: Int, firstDue: LocalDate, stepMonths: Long = 1): List<Pair<LocalDate, Long>> {
        require(count in 1..120 && total > 0)
        val base = total / count
        return (0 until count).map { i ->
            val amt = if (i == count - 1) total - base * (count - 1) else base
            firstDue.plusMonths(i * stepMonths) to amt
        }
    }

    /** Foiz stavkasini matndan: "2,5" -> 250 bp. */
    fun parseRateBp(text: String): Long? {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty()) return null
        val v = t.toBigDecimalOrNull() ?: return null
        if (v.signum() < 0 || v > BigDecimal(1000)) return null
        return v.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    fun formatRate(bp: Long): String =
        BigDecimal(bp).divide(BigDecimal(100)).stripTrailingZeros().toPlainString().replace('.', ',') + "%"
}
