package uz.qarzdaftar.pro.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Sanalar epoch-millis ko'rinishida saqlanadi; kunlik hisob-kitob mahalliy vaqt zonasida. */
object Dates {
    val zone: ZoneId get() = ZoneId.systemDefault()
    private val day = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val dayTime = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    private val months = listOf(
        "yanvar", "fevral", "mart", "aprel", "may", "iyun",
        "iyul", "avgust", "sentabr", "oktabr", "noyabr", "dekabr",
    )

    fun now(): Long = System.currentTimeMillis()
    fun toLocalDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()
    fun startOfToday(): Long = startOfDay(LocalDate.now(zone))
    fun endOfDay(date: LocalDate): Long = startOfDay(date.plusDays(1)) - 1
    fun today(): LocalDate = LocalDate.now(zone)

    fun formatDay(millis: Long): String = toLocalDate(millis).format(day)
    fun formatDayTime(millis: Long): String =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone).format(dayTime)

    /** "12-dekabr" */
    fun human(millis: Long): String {
        val d = toLocalDate(millis)
        val t = today()
        return when (d) {
            t -> "Bugun"
            t.minusDays(1) -> "Kecha"
            t.plusDays(1) -> "Ertaga"
            else -> "${d.dayOfMonth}-${months[d.monthValue - 1]}" + if (d.year != t.year) " ${d.year}" else ""
        }
    }

    fun shortWeekday(d: LocalDate): String = listOf("Du", "Se", "Ch", "Pa", "Ju", "Sh", "Ya")[d.dayOfWeek.value - 1]

    /** Bugungi kundan farq (kunlarda). Manfiy – o'tgan. */
    fun daysFromToday(millis: Long): Long =
        java.time.temporal.ChronoUnit.DAYS.between(today(), toLocalDate(millis))
}
