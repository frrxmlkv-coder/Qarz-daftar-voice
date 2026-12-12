package uz.qarzdaftar.pro.domain.model

/** O'lchov birligi. fractional – kasr miqdorga ruxsat (kg, litr). */
enum class ProductUnit(val label: String, val fractional: Boolean) {
    DONA("dona", false),
    KG("kg", true),
    LITR("litr", true),
    METR("metr", true),
    QUTI("quti", false),
    PAKET("paket", false),
    BLOK("blok", false),
}

enum class MovementType(val label: String) {
    IN("Kirim"),
    OUT("Chiqim"),
    SALE("Sotuv"),
    RETURN("Qaytarish"),
    ADJUST("Inventarizatsiya"),
}

enum class RefundMode(val label: String) {
    CASH("Naqd qaytarildi"),
    DEBT("Qarzdan ayirildi"),
}
