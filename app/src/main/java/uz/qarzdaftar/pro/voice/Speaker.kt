package uz.qarzdaftar.pro.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Telefondagi TTS ovozi (tanlash ro'yxati uchun). */
data class VoiceOption(val name: String, val label: String, val offline: Boolean)

data class SpeakerStatus(
    val ready: Boolean = false,
    /** Javob haqiqiy o'zbek ovozida aytiladimi. */
    val uzbek: Boolean = false,
    val engine: String = "",
    val rhvoiceInstalled: Boolean = false,
)

/**
 * Ovozli javob.
 * Google ovozida o'zbek tili yo'q, shuning uchun telefonda RHVoice (bepul, o'zbek ovozi bor) o'rnatilgan bo'lsa –
 * aynan u ishlatiladi. Bo'lmasa: boshqa o'zbek ovozi, u ham bo'lmasa rus ovozi.
 */
@Singleton
class Speaker @Inject constructor(@ApplicationContext private val context: Context) {
    @Volatile private var tts: TextToSpeech? = null
    private val _voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val voices: StateFlow<List<VoiceOption>> = _voices.asStateFlow()
    private val _status = MutableStateFlow(SpeakerStatus())
    val status: StateFlow<SpeakerStatus> = _status.asStateFlow()

    init { reinit() }

    fun isRhVoiceInstalled(): Boolean = runCatching { context.packageManager.getPackageInfo(RHVOICE, 0); true }.getOrDefault(false)

    /** Ovoz dvigatelini qayta ishga tushirish (masalan, RHVoice o'rnatilgandan keyin). */
    fun reinit() {
        runCatching { tts?.shutdown() }
        tts = null
        val rh = isRhVoiceInstalled()
        _status.value = SpeakerStatus(rhvoiceInstalled = rh)
        if (rh) start(RHVOICE) { ok -> if (!ok) start(null) {} } else start(null) {}
    }

    private fun start(engine: String?, onDone: (Boolean) -> Unit) {
        var created: TextToSpeech? = null
        val listener = TextToSpeech.OnInitListener { status ->
            val t = created
            if (status != TextToSpeech.SUCCESS || t == null) { onDone(false); return@OnInitListener }
            val uzOk = listOf(Locale("uz", "UZ"), Locale("uz")).any { ok(runCatching { t.setLanguage(it) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)) }
            if (engine != null && !uzOk) {
                // RHVoice o'rnatilgan, lekin o'zbek ovozi yuklanmagan
                runCatching { t.shutdown() }
                onDone(false)
                return@OnInitListener
            }
            val any = uzOk || ok(runCatching { t.setLanguage(Locale("ru", "RU")) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED))
            tts = t
            _status.value = _status.value.copy(ready = any, uzbek = uzOk, engine = runCatching { t.defaultEngine }.getOrDefault("") .let { engine ?: it })
            _voices.value = runCatching { t.voices.orEmpty() }.getOrDefault(emptySet())
                .filter { it.locale.language in setOf("uz", "ru") && !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
                .sortedWith(compareBy<Voice> { if (it.locale.language == "uz") 0 else 1 }.thenBy { it.isNetworkConnectionRequired }.thenBy { it.name })
                .mapIndexed { i, v -> VoiceOption(v.name, label(v, i), !v.isNetworkConnectionRequired) }
            onDone(true)
        }
        created = if (engine != null) TextToSpeech(context, listener, engine) else TextToSpeech(context, listener)
    }

    private fun ok(r: Int) = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED

    private fun label(v: Voice, i: Int): String {
        val lang = if (v.locale.language == "uz") "O'zbek" else "Rus"
        val n = v.name.lowercase()
        val gender = when {
            n.contains("female") || Regex("-x-[a-z]{2}f-").containsMatchIn(n) -> "ayol"
            n.contains("male") || Regex("-x-[a-z]{2}m-").containsMatchIn(n) -> "erkak"
            else -> v.name.substringAfterLast('-').replaceFirstChar { it.uppercaseChar() }.take(16)
        }
        val mode = if (v.isNetworkConnectionRequired) "internet" else "oflayn"
        return "$lang · $gender ${i + 1} ($mode)"
    }

    /**
     * @param voiceName tanlangan ovoz nomi (bo'sh – standart)
     * @param rate 50..200 (%), @param pitch 50..200 (%)
     */
    fun say(text: String, voiceName: String = "", rate: Int = 100, pitch: Int = 100) {
        val t = tts ?: return
        if (!_status.value.ready) return
        runCatching {
            if (voiceName.isNotBlank()) t.voices?.firstOrNull { it.name == voiceName }?.let { t.voice = it }
            t.setSpeechRate(rate.coerceIn(50, 200) / 100f)
            t.setPitch(pitch.coerceIn(50, 200) / 100f)
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "qd-${System.nanoTime()}")
        }
    }

    companion object {
        const val RHVOICE = "com.github.olga_yakovleva.rhvoice.android"
    }
}
