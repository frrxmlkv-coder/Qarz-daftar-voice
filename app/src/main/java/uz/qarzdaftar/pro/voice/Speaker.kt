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

/**
 * Ovozli javob. Foydalanuvchi telefondagi o'zbek/rus ovozlaridan birini tanlaydi,
 * tezlik va ohangni sozlaydi. Tanlangan ovoz bo'lmasa – o'zbek, keyin rus ovozi.
 */
@Singleton
class Speaker @Inject constructor(@ApplicationContext context: Context) : TextToSpeech.OnInitListener {
    @Volatile private var ready = false
    private var tts: TextToSpeech? = null
    private val _voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val voices: StateFlow<List<VoiceOption>> = _voices.asStateFlow()

    init { tts = TextToSpeech(context, this) }

    override fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        for (loc in listOf(Locale("uz", "UZ"), Locale("uz"), Locale("ru", "RU"))) {
            val r = runCatching { t.setLanguage(loc) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) { ready = true; break }
        }
        _voices.value = runCatching { t.voices.orEmpty() }.getOrDefault(emptySet())
            .filter { it.locale.language in setOf("uz", "ru") && !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
            .sortedWith(compareBy<Voice> { if (it.locale.language == "uz") 0 else 1 }.thenBy { it.isNetworkConnectionRequired }.thenBy { it.name })
            .mapIndexed { i, v -> VoiceOption(v.name, label(v, i), !v.isNetworkConnectionRequired) }
    }

    private fun label(v: Voice, i: Int): String {
        val lang = if (v.locale.language == "uz") "O'zbek" else "Rus"
        // Google nomlarida jins belgisi: ...-x-xxf- (female) / ...-x-xxm- (male) / "female"/"male"
        val n = v.name.lowercase()
        val gender = when {
            n.contains("female") || Regex("-x-[a-z]{2}f-").containsMatchIn(n) || Regex("#female").containsMatchIn(n) -> "ayol"
            n.contains("male") || Regex("-x-[a-z]{2}m-").containsMatchIn(n) -> "erkak"
            else -> "ovoz"
        }
        val mode = if (v.isNetworkConnectionRequired) "internet" else "oflayn"
        return "$lang $gender ${i + 1} ($mode)"
    }

    /**
     * @param voiceName tanlangan ovoz nomi (bo'sh – standart)
     * @param rate 50..200 (%), @param pitch 50..200 (%)
     */
    fun say(text: String, voiceName: String = "", rate: Int = 100, pitch: Int = 100) {
        val t = tts ?: return
        if (!ready) return
        runCatching {
            if (voiceName.isNotBlank()) t.voices?.firstOrNull { it.name == voiceName }?.let { t.voice = it }
            t.setSpeechRate(rate.coerceIn(50, 200) / 100f)
            t.setPitch(pitch.coerceIn(50, 200) / 100f)
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "qd-${System.nanoTime()}")
        }
    }
}
