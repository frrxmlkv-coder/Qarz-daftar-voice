package uz.qarzdaftar.pro.domain.model

/** GIVEN – men qarz berdim (mijoz menga qarzdor). TAKEN – men qarz oldim (men qarzdorman). */
enum class DebtDirection(val label: String) {
    GIVEN("Men berdim"),
    TAKEN("Men oldim"),
}

enum class InterestType(val label: String) {
    NONE("Foizsiz"),
    DAILY("Kunlik foiz"),
    MONTHLY("Oylik foiz"),
}

enum class DebtStatus(val label: String) {
    NEW("Yangi"),
    ACTIVE("Faol"),
    PARTIAL("Qisman to'langan"),
    DUE_SOON("Muddati yaqin"),
    OVERDUE("Muddati o'tgan"),
    CLOSED("Yopilgan"),
    CANCELLED("Bekor qilingan"),
}

enum class SmsType(val label: String) {
    DEBT_CREATED("Qarz berilganda"),
    DUE_SOON("Muddat yaqinlashganda"),
    OVERDUE("Muddat o'tganda"),
    PAYMENT_RECEIVED("To'lovdan keyin"),
    DEBT_CLOSED("Qarz yopilganda"),
    SALE_DEBT("Nasiya savdodan keyin"),
}
