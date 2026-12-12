package uz.qarzdaftar.pro.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SMS'ni to'g'ridan-to'g'ri (SMS ilovasini ochmasdan) yuborish.
 * Faqat foydalanuvchi sozlamada "Avtomatik yuborish"ni yoqib, SEND_SMS ruxsatini bergan bo'lsa ishlaydi.
 * Eslatma: Google Play'da bunday ruxsatli ilovani chiqarish uchun alohida ariza kerak; APK orqali o'rnatishda muammo yo'q.
 */
@Singleton
class SmsSender @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    /** Uzun matn bir nechta SMS'ga bo'linadi. Xato bo'lsa Result.failure. */
    fun send(phone: String, body: String): Result<Int> = runCatching {
        if (!hasPermission()) throw IllegalStateException("SMS yuborish ruxsati berilmagan")
        val number = phone.filter { it.isDigit() || it == '+' }
        if (number.length < 7) throw IllegalStateException("Telefon raqami noto'g'ri")
        @Suppress("DEPRECATION")
        val sms: SmsManager = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
        val parts = sms.divideMessage(body)
        if (parts.size == 1) sms.sendTextMessage(number, null, body, null, null)
        else sms.sendMultipartTextMessage(number, null, parts, null, null)
        parts.size
    }
}
