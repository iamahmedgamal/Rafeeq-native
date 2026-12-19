package eg.rafeeq.app.core

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * The microphone seam the expense screen already draws a button for.
 *
 * On-device only, on purpose. Rafeeq tells the user their data stays on the phone, and a recogniser that falls
 * back to the network would break that promise silently: the audio would go to Google's servers with nothing on
 * screen saying so. So [available] is true only where the platform can recognise on the device itself
 * (API 31+, `isOnDeviceRecognitionAvailable`), [listen] builds the recogniser with
 * `createOnDeviceSpeechRecognizer`, and where that is missing the answer is null — the screen then shows its own
 * line, «تعذر التقاط الصوت — جرّب مرة تانية أو اكتب المبلغ.» Nothing here has a network path.
 *
 * No RECORD_AUDIO is declared either. SpeechRecognizer is a client of the device's recognition service; the
 * service holds the microphone and hands back text, so the app never opens the microphone itself and a
 * permission here would have no consumer — while still costing a Play data-safety answer about a mic the app
 * does not use.
 */
class AndroidVoiceInput(private val context: Context) : VoiceInput {

    override fun available(): Boolean = runCatching {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }.getOrDefault(false)

    override suspend fun listen(): String? {
        if (!available()) return null
        return withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val recognizer = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
                if (recognizer == null) { cont.resume(null); return@suspendCancellableCoroutine }
                var done = false
                fun finish(text: String?) {
                    if (done) return
                    done = true
                    runCatching { recognizer.destroy() }
                    if (cont.isActive) cont.resume(text)
                }
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onResults(results: Bundle?) {
                        finish(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
                    }
                    // No recogniser, no downloaded language, no microphone: all the same answer, and never a
                    // second attempt over the network.
                    override fun onError(error: Int) = finish(null)
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                runCatching { recognizer.startListening(intent) }.onFailure { finish(null) }
                cont.invokeOnCancellation { runCatching { recognizer.cancel() }; runCatching { recognizer.destroy() } }
            }
        }
    }

    private companion object { const val TIMEOUT_MS = 15_000L }
}
