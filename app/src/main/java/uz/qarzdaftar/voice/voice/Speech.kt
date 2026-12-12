package uz.qarzdaftar.voice.voice

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import java.util.Locale

object SpeechIntents {
    /** Google ovozli kiritish oynasi. Mikrofon ruxsatini tizimning o'zi boshqaradi. */
    fun recognize(language: String = "uz-UZ"): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Masalan: «Alisherga 50 ming qarz yoz»")
        }

    fun results(data: Intent?): List<String> =
        data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
}

/** Javobni ovoz bilan aytadi (agar telefonda o'zbek yoki rus ovozi bo'lsa). */
class Speaker(context: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    private var ready = false

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val candidates = listOf(Locale("uz", "UZ"), Locale("uz"), Locale("ru", "RU"))
        for (loc in candidates) {
            val r = tts.setLanguage(loc)
            if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) {
                ready = true
                return
            }
        }
    }

    fun say(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "qarz-${System.nanoTime()}")
    }

    fun shutdown() = tts.shutdown()
}
