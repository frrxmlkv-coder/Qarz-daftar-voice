package uz.qarzdaftar.pro.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionService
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
    /** useSystemDialog – ilova ichidagi tanish ishlamadi, Google oynasini ochish kerak. */
    data class Error(val message: String, val useSystemDialog: Boolean = false) : SpeechEvent
}

/**
 * Nutqni matnga aylantiruvchi dvigatel. Almashtiriladigan qilib yaratilgan:
 * boshqa (masalan, Vosk yoki bulutli) dvigatelni ulash uchun shu interfeysni amalga oshiring.
 */
interface SpeechEngine {
    val isAvailable: Boolean
    /**
     * Asosiy oqim (Main) dan chaqiring. Natija yoki xato kelgach oqim yopiladi.
     * [hints] – mijoz ismlari va kalit so'zlar: Android 13+ da tanish xizmatiga "shu so'zlar ko'p uchraydi" deb beriladi.
     */
    fun listen(language: String, hints: List<String> = emptyList()): Flow<SpeechEvent>
    /** Tizim (Google) oynasi orqali tanish – eng ishonchli zaxira yo'l. */
    fun systemIntent(language: String): Intent
}

class AndroidSpeechEngine(private val context: Context) : SpeechEngine {

    /**
     * Ba'zi telefonlarda (masalan, Samsung) standart ovoz xizmati o'zbek tilini bilmaydi.
     * Shuning uchun avval Google'ning ovoz tanish xizmatini topib, aynan unga ulanamiz.
     */
    private val googleService: ComponentName? by lazy {
        val services = runCatching {
            context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
        }.getOrDefault(emptyList())
        val preferred = listOf("com.google.android.googlequicksearchbox", "com.google.android.tts", "com.google.android.as")
        preferred.firstNotNullOfOrNull { pkg ->
            services.firstOrNull { it.serviceInfo.packageName == pkg }?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
        }
    }

    override val isAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context) || googleService != null

    override fun systemIntent(language: String): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Masalan: «Alisherga 50 ming qarz yoz»")
        // Google ilovasi bo'lsa – aynan uning oynasi ochilsin
        if (googleService?.packageName == "com.google.android.googlequicksearchbox") setPackage("com.google.android.googlequicksearchbox")
    }

    private data class Attempt(val service: ComponentName?, val language: String, val preferOffline: Boolean)

    private fun attempts(language: String): List<Attempt> {
        val short = language.substringBefore('-')
        val g = googleService
        return buildList {
            if (g != null) {
                add(Attempt(g, language, false))
                add(Attempt(g, short, false))
            }
            add(Attempt(null, language, false))
            if (g == null) add(Attempt(null, short, false))
        }.distinct()
    }

    override fun listen(language: String, hints: List<String>): Flow<SpeechEvent> = callbackFlow {
        val plan = attempts(language)
        var index = 0
        var current: SpeechRecognizer? = null

        fun destroyCurrent() {
            current?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
            current = null
        }

        fun start(a: Attempt) {
            destroyCurrent()
            val r = if (a.service != null) SpeechRecognizer.createSpeechRecognizer(context, a.service)
            else SpeechRecognizer.createSpeechRecognizer(context)
            current = r
            r.setRecognitionListener(object : RecognitionListener {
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
                    // Til yoki xizmat mos kelmasa – keyingi variant bilan avtomatik qayta urinamiz
                    if (isConfigError(error) && index < plan.lastIndex) {
                        index++
                        start(plan[index])
                        return
                    }
                    trySend(errorEvent(error))
                    close()
                }
            })
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, a.language)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, a.language)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, a.preferOffline)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                // Android 13+: mijoz ismlari va buyruq so'zlarini tanishda ustun qo'yish ("Dilnoza" "Dilnaza" bo'lib qolmasligi uchun)
                if (android.os.Build.VERSION.SDK_INT >= 33 && hints.isNotEmpty()) {
                    putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(hints.distinct().take(MAX_HINTS)))
                }
            })
        }

        start(plan[index])
        awaitClose { destroyCurrent() }
    }

    private companion object { const val MAX_HINTS = 100 }

    private fun isConfigError(code: Int) = code == 12 /* LANGUAGE_NOT_SUPPORTED */ || code == 13 /* LANGUAGE_UNAVAILABLE */ ||
        code == SpeechRecognizer.ERROR_CLIENT || code == SpeechRecognizer.ERROR_SERVER ||
        code == 10 /* TOO_MANY_REQUESTS */ || code == 11 /* SERVER_DISCONNECTED */

    private fun errorEvent(code: Int): SpeechEvent.Error = when (code) {
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            SpeechEvent.Error(
                "O'zbek tilini tanish uchun internet kerak (telefonda o'zbekcha oflayn paket yo'q). Internetni yoqib, qayta urinib ko'ring.",
            )
        SpeechRecognizer.ERROR_NO_MATCH -> SpeechEvent.Error("Gap tushunilmadi. Aniqroq va sekinroq gapiring.")
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechEvent.Error("Ovoz eshitilmadi. Mikrofonga yaqinroq gapiring.")
        SpeechRecognizer.ERROR_AUDIO -> SpeechEvent.Error("Mikrofon bilan muammo.")
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechEvent.Error("Mikrofon ruxsati berilmagan.")
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> SpeechEvent.Error("Ovoz tanish band. Bir soniyadan keyin urinib ko'ring.")
        // Barcha variantlar sinab ko'rildi – Google oynasiga o'tamiz
        else -> SpeechEvent.Error("Telefondagi ovoz xizmati bu tilni qo'llamadi. Google ovoz oynasi ochilmoqda…", useSystemDialog = true)
    }
}
