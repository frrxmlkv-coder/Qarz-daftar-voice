package uz.qarzdaftar.pro.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class CurrencyRate(val code: String, val name: String, val rate: BigDecimal, val diff: BigDecimal)

data class RatesState(
    val rates: List<CurrencyRate> = emptyList(),
    /** Markaziy bank kursi sanasi (masalan, "12.12.2026"). */
    val date: String = "",
    val fetchedAt: Long = 0,
    /** Foydalanuvchining o'z (bozor) kursi. Bo'sh bo'lsa – rasmiy kurs. */
    val customUsd: BigDecimal? = null,
) {
    val usd: BigDecimal? get() = customUsd ?: rates.firstOrNull { it.code == "USD" }?.rate
}

private val Context.ratesStore by preferencesDataStore(name = "rates")

/**
 * Valyuta kurslari: O'zbekiston Respublikasi Markaziy banki (cbu.uz) ochiq ma'lumotlari.
 * Internet bo'lmasa oxirgi saqlangan kurs ko'rsatiladi.
 */
@Singleton
class RatesRepository @Inject constructor(@ApplicationContext context: Context) {
    private val ds = context.ratesStore
    private val kJson = stringPreferencesKey("cbu_json")
    private val kFetched = longPreferencesKey("fetched_at")
    private val kCustom = stringPreferencesKey("custom_usd")

    private val wanted = listOf("USD", "EUR", "RUB", "KZT", "CNY")
    private val names = mapOf("USD" to "AQSh dollari", "EUR" to "Yevro", "RUB" to "Rossiya rubli", "KZT" to "Qozog'iston tengesi", "CNY" to "Xitoy yuani")

    val state: Flow<RatesState> = ds.data.map { p ->
        val (rates, date) = parse(p[kJson].orEmpty())
        RatesState(rates, date, p[kFetched] ?: 0, p[kCustom]?.toBigDecimalOrNull())
    }

    private fun parse(json: String): Pair<List<CurrencyRate>, String> = runCatching {
        if (json.isBlank()) return emptyList<CurrencyRate>() to ""
        val arr = JSONArray(json)
        var date = ""
        val list = (0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.optString("Ccy") in wanted }.map { o ->
            date = o.optString("Date")
            val nominal = o.optString("Nominal", "1").toBigDecimalOrNull() ?: BigDecimal.ONE
            val rate = (o.optString("Rate").toBigDecimalOrNull() ?: BigDecimal.ZERO).divide(nominal, 4, java.math.RoundingMode.HALF_UP)
            CurrencyRate(o.optString("Ccy"), names[o.optString("Ccy")] ?: o.optString("CcyNm_UZ"), rate, o.optString("Diff").toBigDecimalOrNull() ?: BigDecimal.ZERO)
        }.sortedBy { wanted.indexOf(it.code) }
        list to date
    }.getOrDefault(emptyList<CurrencyRate>() to "")

    /** Kurslarni yangilash. Xato bo'lsa (internet yo'q) Result.failure, eski kurs qoladi. */
    suspend fun refresh(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("https://cbu.uz/uz/arkhiv-kursov-valyut/json/").openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/json")
            try {
                if (conn.responseCode != 200) throw IllegalStateException("Server javobi: ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                if (parse(body).first.isEmpty()) throw IllegalStateException("Kurs ma'lumoti topilmadi")
                ds.edit { it[kJson] = body; it[kFetched] = System.currentTimeMillis() }
            } finally {
                conn.disconnect()
            }
            Unit
        }
    }

    suspend fun setCustomUsd(rate: BigDecimal?) = ds.edit {
        if (rate == null || rate.signum() <= 0) it.remove(kCustom) else it[kCustom] = rate.toPlainString()
    }
}
