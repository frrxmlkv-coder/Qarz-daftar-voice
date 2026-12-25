package uz.qarzdaftar.pro.domain.model

/** Pul qayerda turadi. */
enum class CashAccount(val label: String) {
    CASH("Naqd kassa"),
    CARD("Karta / bank"),
}

enum class CashDirection { IN, OUT }

/**
 * Kassa yozuvi turi.
 * [manualIn]/[manualOut] – foydalanuvchi qo'lda tanlay oladimi.
 * [pnl] – foyda-zarar hisobotiga kiradimi (daromad yoki xarajat sifatida).
 * Tovar xaridi foyda-zararga kirmaydi: sotilganda tannarx sifatida hisoblanadi (ikki marta hisoblanmasin).
 */
enum class CashCategory(val label: String, val manualIn: Boolean = false, val manualOut: Boolean = false, val pnl: Boolean = false) {
    SALE("Savdo"),
    DEBT_PAYMENT("Qarz to'lovi"),
    REFUND("Tovar qaytarish"),
    OTHER_INCOME("Boshqa daromad", manualIn = true, pnl = true),
    OPENING("Boshlang'ich qoldiq", manualIn = true),
    CAPITAL("Sarmoya qo'shildi", manualIn = true),
    GOODS("Tovar xaridi", manualOut = true),
    RENT("Ijara", manualOut = true, pnl = true),
    SALARY("Maosh", manualOut = true, pnl = true),
    UTILITIES("Kommunal", manualOut = true, pnl = true),
    TRANSPORT("Transport", manualOut = true, pnl = true),
    TAX("Soliq", manualOut = true, pnl = true),
    OTHER_EXPENSE("Boshqa xarajat", manualOut = true, pnl = true),
    OWNER_DRAW("Egasi oldi", manualOut = true),
    TRANSFER("O'tkazma"),
    ADJUSTMENT("Kassa sanog'i farqi", pnl = true),
}
