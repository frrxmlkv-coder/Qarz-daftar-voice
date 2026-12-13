package uz.qarzdaftar.pro.domain.model

import uz.qarzdaftar.pro.database.CustomerEntity
import uz.qarzdaftar.pro.database.DebtEntity
import uz.qarzdaftar.pro.database.DebtPaymentEntity

enum class InstallmentStatus(val label: String) { PAID("To'langan"), PARTIAL("Qisman"), PENDING("Kutilmoqda"), OVERDUE("Kechikkan") }

data class InstallmentState(val id: Long, val seq: Int, val dueDate: Long, val amount: Long, val paid: Long, val status: InstallmentStatus) {
    val left get() = amount - paid
}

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
    val installments: List<InstallmentState> = emptyList(),
    /** Eng yaqin to'lanmagan muddat: bo'lib to'lashda – keyingi bo'lak, aks holda qarz muddati. */
    val nextDue: Long? = null,
    /** Kechikkan bo'laklar bo'yicha to'lanmagan summa. */
    val overdueAmount: Long = 0,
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
