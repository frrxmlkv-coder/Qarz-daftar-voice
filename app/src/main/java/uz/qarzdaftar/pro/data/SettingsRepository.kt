package uz.qarzdaftar.pro.data

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode(val label: String) { SYSTEM("Tizim bo'yicha"), LIGHT("Yorug'"), DARK("Qorong'i") }

data class AppSettings(
    val onboarded: Boolean = false,
    val shopName: String = "",
    val ownerName: String = "",
    val pinEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val autoLockMinutes: Int = 1,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val voiceReply: Boolean = true,
    val voiceLanguage: String = "uz-UZ",
    val remindersEnabled: Boolean = true,
    val lastBackupAt: Long = 0,
    val dashboardHidden: Set<String> = emptySet(),
    val secureScreen: Boolean = true,
    val voiceSystemDialog: Boolean = false,
    val ttsVoice: String = "",
    val ttsRate: Int = 100,
    val ttsPitch: Int = 105,
    val smsAutoSend: Boolean = false,
    val smsDailyReminders: Boolean = false,
    /** SIM – telefon SIM-kartasi; ESKIZ – Eskiz.uz SMS xizmati. */
    val smsProvider: String = "SIM",
    val eskizFrom: String = "4546",
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {
    private val ds = context.dataStore

    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val shop = stringPreferencesKey("shop")
        val owner = stringPreferencesKey("owner")
        val pinHash = stringPreferencesKey("pin_hash")
        val pinSalt = stringPreferencesKey("pin_salt")
        val bio = booleanPreferencesKey("biometric")
        val autoLock = intPreferencesKey("auto_lock")
        val theme = stringPreferencesKey("theme")
        val voiceReply = booleanPreferencesKey("voice_reply")
        val voiceLang = stringPreferencesKey("voice_lang")
        val reminders = booleanPreferencesKey("reminders")
        val lastBackup = longPreferencesKey("last_backup")
        val pinFails = intPreferencesKey("pin_fails")
        val lockUntil = longPreferencesKey("lock_until")
        val secure = booleanPreferencesKey("secure_screen")
        val voiceSystem = booleanPreferencesKey("voice_system_dialog")
        val ttsVoice = stringPreferencesKey("tts_voice")
        val smsAuto = booleanPreferencesKey("sms_auto")
        val smsDaily = booleanPreferencesKey("sms_daily")
        val smsProvider = stringPreferencesKey("sms_provider")
        val eskizFrom = stringPreferencesKey("eskiz_from")
        val ttsRate = intPreferencesKey("tts_rate")
        val ttsPitch = intPreferencesKey("tts_pitch")
        val dashHidden = androidx.datastore.preferences.core.stringSetPreferencesKey("dash_hidden")
    }

    val settings: Flow<AppSettings> = ds.data.map { p ->
        AppSettings(
            onboarded = p[K.onboarded] ?: false,
            shopName = p[K.shop] ?: "",
            ownerName = p[K.owner] ?: "",
            pinEnabled = p[K.pinHash] != null,
            biometricEnabled = p[K.bio] ?: false,
            autoLockMinutes = p[K.autoLock] ?: 1,
            theme = runCatching { ThemeMode.valueOf(p[K.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            voiceReply = p[K.voiceReply] ?: true,
            voiceLanguage = p[K.voiceLang] ?: "uz-UZ",
            remindersEnabled = p[K.reminders] ?: true,
            lastBackupAt = p[K.lastBackup] ?: 0,
            dashboardHidden = p[K.dashHidden] ?: emptySet(),
            secureScreen = p[K.secure] ?: true,
            voiceSystemDialog = p[K.voiceSystem] ?: false,
            ttsVoice = p[K.ttsVoice] ?: "",
            ttsRate = p[K.ttsRate] ?: 100,
            ttsPitch = p[K.ttsPitch] ?: 105,
            smsAutoSend = p[K.smsAuto] ?: false,
            smsDailyReminders = p[K.smsDaily] ?: false,
            smsProvider = p[K.smsProvider] ?: "SIM",
            eskizFrom = p[K.eskizFrom] ?: "4546",
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun completeOnboarding(shop: String, owner: String) = ds.edit {
        it[K.shop] = shop.trim(); it[K.owner] = owner.trim(); it[K.onboarded] = true
    }
    suspend fun setProfile(shop: String, owner: String) = ds.edit { it[K.shop] = shop.trim(); it[K.owner] = owner.trim() }
    suspend fun setTheme(t: ThemeMode) = ds.edit { it[K.theme] = t.name }
    suspend fun setVoiceReply(v: Boolean) = ds.edit { it[K.voiceReply] = v }
    suspend fun setVoiceLanguage(v: String) = ds.edit { it[K.voiceLang] = v }
    suspend fun setReminders(v: Boolean) = ds.edit { it[K.reminders] = v }
    suspend fun setBiometric(v: Boolean) = ds.edit { it[K.bio] = v }
    suspend fun setAutoLock(min: Int) = ds.edit { it[K.autoLock] = min }
    suspend fun setSmsAuto(v: Boolean) = ds.edit { it[K.smsAuto] = v; if (!v) it[K.smsDaily] = false }
    suspend fun setSmsProvider(v: String) = ds.edit { it[K.smsProvider] = v }
    suspend fun setEskizFrom(v: String) = ds.edit { it[K.eskizFrom] = v.trim().ifBlank { "4546" } }
    suspend fun setSmsDaily(v: Boolean) = ds.edit { it[K.smsDaily] = v }
    suspend fun setTts(voice: String, rate: Int, pitch: Int) = ds.edit { it[K.ttsVoice] = voice; it[K.ttsRate] = rate; it[K.ttsPitch] = pitch }
    suspend fun setVoiceSystemDialog(v: Boolean) = ds.edit { it[K.voiceSystem] = v }
    suspend fun setSecureScreen(v: Boolean) = ds.edit { it[K.secure] = v }
    suspend fun setDashboardHidden(v: Set<String>) = ds.edit { it[K.dashHidden] = v }
    suspend fun setLastBackup(t: Long) = ds.edit { it[K.lastBackup] = t }

    // ---------- PIN ----------
    suspend fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        ds.edit {
            it[K.pinSalt] = b64(salt)
            it[K.pinHash] = b64(hash(pin, salt))
            it[K.pinFails] = 0
        }
    }

    suspend fun removePin() = ds.edit {
        it.remove(K.pinHash); it.remove(K.pinSalt); it[K.bio] = false
    }

    /** Juda ko'p noto'g'ri urinishdan keyin vaqtincha bloklanadi. */
    suspend fun lockedUntil(): Long = ds.data.first()[K.lockUntil] ?: 0L

    /** Egasining PIN-iga tengmi – urinishlar hisobiga kirmaydi (xodim PIN-ini tekshirish uchun). */
    suspend fun matchesOwnerPin(pin: String): Boolean {
        val p = ds.data.first()
        val salt = p[K.pinSalt]?.let { unb64(it) } ?: return false
        val expected = p[K.pinHash]?.let { unb64(it) } ?: return false
        return MessageDigest.isEqual(hash(pin, salt), expected)
    }

    suspend fun verifyPin(pin: String): Boolean {
        val p = ds.data.first()
        val salt = p[K.pinSalt]?.let { unb64(it) } ?: return true
        val expected = p[K.pinHash]?.let { unb64(it) } ?: return true
        val ok = MessageDigest.isEqual(hash(pin, salt), expected)
        ds.edit {
            if (ok) { it[K.pinFails] = 0; it[K.lockUntil] = 0L }
            else {
                val fails = (it[K.pinFails] ?: 0) + 1
                it[K.pinFails] = fails
                if (fails >= 5) it[K.lockUntil] = System.currentTimeMillis() + 30_000L * (fails - 4)
            }
        }
        return ok
    }

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
