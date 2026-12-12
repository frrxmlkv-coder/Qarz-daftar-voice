package uz.qarzdaftar.pro.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Ovozli javob. Telefonda o'zbek ovozi bo'lmasa rus ovozi, u ham bo'lmasa jim turadi. */
@Singleton
class Speaker @Inject constructor(@ApplicationContext context: Context) : TextToSpeech.OnInitListener {
    private var ready = false
    private val tts: TextToSpeech = TextToSpeech(context, this)

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        for (loc in listOf(Locale("uz", "UZ"), Locale("uz"), Locale("ru", "RU"))) {
            val r = runCatching { tts.setLanguage(loc) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) { ready = true; return }
        }
    }

    fun say(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "qd-${System.nanoTime()}")
    }
}
