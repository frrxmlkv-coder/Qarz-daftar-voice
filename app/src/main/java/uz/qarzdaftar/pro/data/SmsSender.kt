package uz.qarzdaftar.pro.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SMS'ni to'g'ridan-to'g'ri yuborish. Ikki usul:
 *  • SIM – telefon SIM-kartasidan (SEND_SMS ruxsati kerak);
 *  • ESKIZ – Eskiz.uz SMS xizmati orqali (internet va Eskiz akkaunti kerak).
 */
@Singleton
class SmsSender @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val eskiz: EskizClient,
) {
    fun hasSimPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    /** Tanlangan usul ishga tayyormi. */
    suspend fun ready(): Boolean = when (settings.current().smsProvider) {
        "ESKIZ" -> eskiz.isConfigured()
        else -> hasSimPermission()
    }

    /** Yuboradi. Natija – SMS qismlari soni. */
    suspend fun send(phone: String, body: String): Result<Int> = withContext(Dispatchers.IO) {
        val s = settings.current()
        if (s.smsProvider == "ESKIZ") {
            eskiz.send(phone, body, s.eskizFrom).map { (body.length + 69) / 70 }
        } else runCatching {
            if (!hasSimPermission()) throw IllegalStateException("SMS yuborish ruxsati berilmagan")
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
}
