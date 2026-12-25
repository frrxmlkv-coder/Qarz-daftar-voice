package uz.qarzdaftar.pro.domain.model

/** Ilovadagi huquqlar. Har bir muhim amal shulardan biriga bog'langan. */
enum class Perm(val label: String) {
    SELL("savdo qilish"),
    RETURN("tovar qaytarish"),
    PAYMENT("to'lov qabul qilish"),
    NEW_DEBT("qarz yozish"),
    DEBT_EDIT("qarz va to'lovni bekor qilish, mijozni o'chirish"),
    PRODUCTS("mahsulot va ombor"),
    FINANCE("kassa va xarajatlar"),
    REPORTS("hisobot va foyda"),
    SMS("SMS yuborish"),
    SETTINGS("sozlamalar"),
    AUDIT("o'zgarishlar tarixi"),
    BACKUP("zaxira nusxa"),
    SECURITY("xavfsizlik va PIN"),
    STAFF("xodimlarni boshqarish"),
}

enum class Role(val label: String, val perms: Set<Perm>, val description: String) {
    OWNER("Egasi", Perm.entries.toSet(), "Hamma narsa"),
    MANAGER(
        "Menejer", Perm.entries.toSet() - setOf(Perm.STAFF, Perm.SECURITY, Perm.BACKUP),
        "Hamma narsa, xodimlar, xavfsizlik va zaxira nusxadan tashqari",
    ),
    CASHIER(
        "Sotuvchi", setOf(Perm.SELL, Perm.PAYMENT, Perm.NEW_DEBT),
        "Savdo, to'lov qabul qilish va nasiya yozish. Bekor qilish, qaytarish, kassa, hisobot va sozlamalar yopiq",
    ),
}
