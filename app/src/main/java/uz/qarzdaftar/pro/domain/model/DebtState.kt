package uz.qarzdaftar.pro.domain.model

import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.database.DebtEntity
import uz.qarzdaftar.pro.database.DebtPaymentEntity

/** Qarzning hisoblangan holati. Hammasi so'mda. */
data class DebtState(
    val debt: DebtEntity,
    val customerName: String,
    val principalPaid: Long,
    val interestAccrued: Long,
    val interestPaid: Long,
    val paidTotal: Long,
    val principalRemaining: Long,
    val interestRemaining: Long,
    val remaining: Long,
    val status: DebtStatus,
    val payments: List<DebtPaymentEntity>,
) {
    val isOpen get() = status != DebtStatus.CLOSED && status != DebtStatus.CANCELLED
    val lastActivity: Long get() = maxOf(debt.date, payments.maxOfOrNull { it.date } ?: 0L)
}

/** Mijoz va uning qarzlar bo'yicha yig'indisi. */
data class CustomerSummary(
    val customer: CustomerEntity,
    /** Mijoz menga qarzdor (GIVEN qoldiqlari). */
    val receivable: Long,
    /** Men mijozga qarzdorman (TAKEN qoldiqlari). */
    val payable: Long,
    val totalGiven: Long,
    val totalPaid: Long,
    val openDebts: Int,
    val overdue: Boolean,
    val nextDue: Long?,
    val lastActivity: Long?,
) {
    val net get() = receivable - payable
}
