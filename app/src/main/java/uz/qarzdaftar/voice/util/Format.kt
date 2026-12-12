package uz.qarzdaftar.voice.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 1250000 -> "1 250 000 so'm" */
fun formatSum(amount: Long, withCurrency: Boolean = true): String {
    val digits = kotlin.math.abs(amount).toString().reversed().chunked(3).joinToString(" ").reversed()
    val sign = if (amount < 0) "−" else ""
    return if (withCurrency) "$sign$digits so'm" else "$sign$digits"
}

private val dateFmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
fun formatDate(millis: Long): String = dateFmt.format(Date(millis))

/** Kiritilgan matndan faqat raqamlarni oladi: "1 250 000" -> 1250000 */
fun parseAmountInput(text: String): Long? = text.filter { it.isDigit() }.take(15).toLongOrNull()
