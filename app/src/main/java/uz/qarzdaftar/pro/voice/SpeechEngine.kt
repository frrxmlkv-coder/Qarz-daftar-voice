package uz.qarzdaftar.pro.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

sealed interface SpeechEvent {
    data object Ready : SpeechEvent
    data class Level(val rms: Float) : SpeechEvent
    data class Partial(val text: String) : SpeechEvent
    data class Results(val candidates: List<String>) : SpeechEvent
    data class Error(val message: String, val needsNetwork: Boolean = false) : SpeechEvent
}

/**
 * Nutqni matnga aylantiruvchi dvigatel. Almashtiriladigan qilib yaratilgan:
 * boshqa (masalan, Vosk yoki bulutli) dvigatelni ulash uchun shu interfeysni amalga oshiring.
 */
interface SpeechEngine {
    val isAvailable: Boolean
    /** Asosiy oqim (Main) dan chaqiring. Natija yoki xato kelgach oqim yopiladi. */
    fun listen(language: String, preferOffline: Boolean = true): Flow<SpeechEvent>
    /** Tizim oynasi orqali tanish (zaxira yo'l). */
    fun systemIntent(language: String): Intent
}

class AndroidSpeechEngine(private val context: Context) : SpeechEngine {

    override val isAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    override fun systemIntent(language: String): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Masalan: «Alisherga 50 ming qarz yoz»")
    }

    override fun listen(language: String, preferOffline: Boolean): Flow<SpeechEvent> = callbackFlow {
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { trySend(SpeechEvent.Ready) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { trySend(SpeechEvent.Level(rmsdB)) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    ?.let { if (it.isNotBlank()) trySend(SpeechEvent.Partial(it)) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onResults(results: Bundle?) {
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
                if (list.isEmpty()) trySend(SpeechEvent.Error("Hech narsa eshitilmadi. Qaytadan gapiring."))
                else trySend(SpeechEvent.Results(list))
                close()
            }
            override fun onError(error: Int) {
                trySend(errorEvent(error))
                close()
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }
        recognizer.startListening(intent)
        awaitClose {
            runCatching { recognizer.cancel() }
            runCatching { recognizer.destroy() }
        }
    }

    private fun errorEvent(code: Int): SpeechEvent.Error = when (code) {
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
            SpeechEvent.Error(
                "Bu telefonda o'zbek tili uchun internetsiz tanish paketi yo'q. Internetni yoqing yoki " +
                    "Sozlamalar → Google → Ovoz → Oflayn tanish bo'limidan til paketini yuklab oling.",
                needsNetwork = true,
            )
        SpeechRecognizer.ERROR_NO_MATCH -> SpeechEvent.Error("Gap tushunilmadi. Aniqroq va sekinroq gapiring.")
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechEvent.Error("Ovoz eshitilmadi. Mikrofonga yaqinroq gapiring.")
        SpeechRecognizer.ERROR_AUDIO -> SpeechEvent.Error("Mikrofon bilan muammo.")
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechEvent.Error("Mikrofon ruxsati berilmagan.")
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> SpeechEvent.Error("Ovoz tanish band. Bir soniyadan keyin urinib ko'ring.")
        12 /* ERROR_LANGUAGE_NOT_SUPPORTED */, 13 /* ERROR_LANGUAGE_UNAVAILABLE */ ->
            SpeechEvent.Error("Bu til telefoningizdagi ovoz tanish xizmatida mavjud emas. Sozlamalarda boshqa tilni tanlang.", needsNetwork = true)
        else -> SpeechEvent.Error("Ovozni tanishda xatolik ($code). Qaytadan urinib ko'ring.")
    }
}
