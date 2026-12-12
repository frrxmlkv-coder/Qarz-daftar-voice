package uz.qarzdaftar.pro.data

import org.json.JSONObject
import uz.qarzdaftar.pro.core.SecretStore
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Eskiz.uz SMS shlyuzi (https://notify.eskiz.uz/api).
 * Kirish: email + parol (kabinetdagi API kaliti) → token. Token 30 kun amal qiladi, eskirsa qayta olinadi.
 * Eslatma: Eskiz har bir SMS matni (shablon) moderatsiyadan o'tishini talab qiladi.
 */
@Singleton
class EskizClient @Inject constructor(private val secrets: SecretStore) {
    private val base = "https://notify.eskiz.uz/api"

    fun saveCredentials(email: String, password: String) {
        secrets.put(K_EMAIL, email.trim())
        if (password.isNotBlank()) secrets.put(K_PASS, password.trim())
        secrets.put(K_TOKEN, null)
    }

    fun clear() { secrets.put(K_EMAIL, null); secrets.put(K_PASS, null); secrets.put(K_TOKEN, null) }
    fun email(): String = secrets.get(K_EMAIL).orEmpty()
    fun isConfigured(): Boolean = !secrets.get(K_EMAIL).isNullOrBlank() && !secrets.get(K_PASS).isNullOrBlank()

    /** Blokirovka qiluvchi (IO oqimida chaqiring). */
    fun send(phone: String, text: String, from: String): Result<String> = runCatching {
        val number = phone.filter { it.isDigit() }.let { if (it.length == 9) "998$it" else it }
        if (number.length != 12 || !number.startsWith("998")) throw IllegalStateException("Eskiz faqat O'zbekiston raqamlariga (+998…) yuboradi")
        var token = secrets.get(K_TOKEN) ?: login()
        var (code, body) = post("$base/message/sms/send", mapOf("mobile_phone" to number, "message" to text, "from" to from.ifBlank { "4546" }), token)
        if (code == 401) {
            token = login()
            val r = post("$base/message/sms/send", mapOf("mobile_phone" to number, "message" to text, "from" to from.ifBlank { "4546" }), token)
            code = r.first; body = r.second
        }
        if (code !in 200..299) throw IllegalStateException(errorText(body, code))
        runCatching { JSONObject(body).optString("id") }.getOrDefault("")
    }

    /** Balansni tekshirish – sozlamalarni sinash uchun. */
    fun balance(): Result<String> = runCatching {
        var token = secrets.get(K_TOKEN) ?: login()
        var r = get("$base/user/get-limit", token)
        if (r.first == 401) { token = login(); r = get("$base/user/get-limit", token) }
        if (r.first !in 200..299) throw IllegalStateException(errorText(r.second, r.first))
        val data = JSONObject(r.second).optJSONObject("data")
        data?.opt("balance")?.toString() ?: r.second.take(80)
    }

    private fun login(): String {
        val email = secrets.get(K_EMAIL) ?: throw IllegalStateException("Eskiz login kiritilmagan")
        val pass = secrets.get(K_PASS) ?: throw IllegalStateException("Eskiz paroli kiritilmagan")
        val (code, body) = post("$base/auth/login", mapOf("email" to email, "password" to pass), null)
        if (code !in 200..299) throw IllegalStateException("Eskiz'ga kirib bo'lmadi: login yoki parol noto'g'ri")
        val token = JSONObject(body).optJSONObject("data")?.optString("token").orEmpty()
        if (token.isBlank()) throw IllegalStateException("Eskiz token qaytarmadi")
        secrets.put(K_TOKEN, token)
        return token
    }

    private fun errorText(body: String, code: Int): String {
        val msg = runCatching { JSONObject(body).let { it.optString("message").ifBlank { it.optString("status") } } }.getOrDefault("")
        return when {
            msg.contains("модерац", true) || msg.contains("moderat", true) -> "Bu SMS matni Eskiz'da hali moderatsiyadan o'tmagan. Shablonni Eskiz kabinetida tasdiqlating."
            msg.contains("баланс", true) || msg.contains("balance", true) -> "Eskiz balansida mablag' yetarli emas"
            msg.isNotBlank() -> "Eskiz: $msg"
            else -> "Eskiz xatosi ($code)"
        }
    }

    private fun post(url: String, form: Map<String, String>, token: String?): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.connectTimeout = 15_000; c.readTimeout = 15_000; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            c.setRequestProperty("Accept", "application/json")
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            val payload = form.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
            c.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to body
        } finally { c.disconnect() }
    }

    private fun get(url: String, token: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = 15_000
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("Authorization", "Bearer $token")
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to body
        } finally { c.disconnect() }
    }

    private companion object {
        const val K_EMAIL = "eskiz_email"
        const val K_PASS = "eskiz_pass"
        const val K_TOKEN = "eskiz_token"
    }
}
