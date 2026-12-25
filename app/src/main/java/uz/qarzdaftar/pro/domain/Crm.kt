package uz.qarzdaftar.pro.domain

/** Mijoz bo'yicha savdo ko'rsatkichlari (CRM). */
data class CustomerStats(
    val customerId: Long,
    val name: String,
    /** Qaytarishlardan keyingi sof xarid summasi (davr ichida). */
    val purchases: Long,
    val checks: Int,
    /** Oxirgi xarid (butun tarix bo'yicha). */
    val lastPurchase: Long?,
    val receivable: Long,
) {
    val avgCheck get() = if (checks == 0) 0 else purchases / checks
}

/** Savdo yozuvi: mijoz, sana, sof summa. */
data class SaleFact(val customerId: Long?, val at: Long, val net: Long)

object Crm {
    /**
     * Har bir mijoz uchun ko'rsatkichlar. [from] – davr boshi (xaridlar summasi shu davr uchun),
     * oxirgi xarid sanasi esa butun tarixdan olinadi – "uzoq kelmagan"larni topish uchun.
     */
    fun stats(sales: List<SaleFact>, customers: List<Triple<Long, String, Long>>, from: Long): List<CustomerStats> {
        val byCustomer = sales.filter { it.customerId != null }.groupBy { it.customerId!! }
        return customers.map { (id, name, receivable) ->
            val all = byCustomer[id].orEmpty()
            val period = all.filter { it.at >= from }
            CustomerStats(id, name, period.sumOf { it.net }, period.size, all.maxOfOrNull { it.at }, receivable)
        }
    }

    /** Oldin xarid qilgan, lekin [days] kundan beri kelmagan mijozlar – eng uzoq kelmaganidan. */
    fun lapsed(stats: List<CustomerStats>, now: Long, days: Int): List<CustomerStats> {
        val limit = now - days * 86_400_000L
        return stats.filter { it.lastPurchase != null && it.lastPurchase < limit }.sortedBy { it.lastPurchase }
    }

    fun top(stats: List<CustomerStats>): List<CustomerStats> = stats.filter { it.checks > 0 }.sortedByDescending { it.purchases }
}
