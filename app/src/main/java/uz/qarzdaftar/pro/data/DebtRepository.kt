package uz.qarzdaftar.pro.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import uz.qarzdaftar.pro.core.Dates
import uz.qarzdaftar.pro.database.CustomerDao
import uz.qarzdaftar.pro.database.DebtDao
import uz.qarzdaftar.pro.database.DebtEntity
import uz.qarzdaftar.pro.database.DebtPaymentEntity
import uz.qarzdaftar.pro.domain.DebtCalculator
import uz.qarzdaftar.pro.domain.model.CustomerSummary
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtState
import uz.qarzdaftar.pro.domain.model.DebtStatus
import javax.inject.Inject
import javax.inject.Singleton

data class Ledger(
    val debts: List<DebtState>,
    val customers: List<CustomerSummary>,
    val payments: List<DebtPaymentEntity>,
    val debtById: Map<Long, DebtEntity>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class DebtRepository @Inject constructor(
    private val debtDao: DebtDao,
    private val customerDao: CustomerDao,
    private val extras: uz.qarzdaftar.pro.database.ExtrasDao,
) {
    /** Butun daftar: barcha qarzlar holati va mijozlar yig'indisi – bitta oqimda. */
    val ledger: Flow<Ledger> = combine(
        customerDao.observeEverything(), debtDao.observeDebts(), debtDao.observePayments(), extras.observeInstallments(),
    ) { customers, debts, payments, installments ->
        val instByDebt = installments.groupBy { it.debtId }
        val now = Dates.now()
        val names = customers.associate { it.id to it.name }
        val byDebt = payments.groupBy { it.debtId }
        val states = debts.map { d ->
            DebtCalculator.compute(d, names[d.customerId] ?: "—", byDebt[d.id].orEmpty(), now, installments = instByDebt[d.id].orEmpty())
        }
        val byCustomer = states.groupBy { it.debt.customerId }
        val summaries = customers.filter { it.deletedAt == null }.sortedBy { it.name.lowercase() }.map { c ->
            val list = byCustomer[c.id].orEmpty().filter { it.status != DebtStatus.CANCELLED }
            CustomerSummary(
                customer = c,
                receivable = list.filter { it.debt.direction == DebtDirection.GIVEN }.sumOf { it.remaining },
                payable = list.filter { it.debt.direction == DebtDirection.TAKEN }.sumOf { it.remaining },
                totalGiven = list.filter { it.debt.direction == DebtDirection.GIVEN }.sumOf { it.debt.principal },
                totalPaid = list.filter { it.debt.direction == DebtDirection.GIVEN }.sumOf { it.paidTotal },
                openDebts = list.count { it.isOpen },
                overdue = list.any { it.status == DebtStatus.OVERDUE },
                nextDue = list.filter { it.isOpen }.mapNotNull { it.nextDue }.minOrNull(),
                lastActivity = list.maxOfOrNull { it.lastActivity },
            )
        }
        Ledger(states, summaries, payments, debts.associateBy { it.id })
    }

    suspend fun getDebt(id: Long) = debtDao.getDebt(id)
    suspend fun activePayments(debtId: Long) = debtDao.activePayments(debtId)
    suspend fun getPayment(id: Long) = debtDao.getPayment(id)
}
