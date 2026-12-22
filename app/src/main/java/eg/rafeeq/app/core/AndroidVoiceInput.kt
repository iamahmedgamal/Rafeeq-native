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
 * RECORD_AUDIO is declared, and it has to be: the Android reference for android.speech.SpeechRecognizer says the
 * application must hold it to use the class, and the on-device recogniser is that class. Without it every tap ended
 * in ERROR_INSUFFICIENT_PERMISSIONS and the screen said «تعذر التقاط الصوت» — a button that was always going to
 * fail (found from the code, 22 Dec). It is requested at the tap, never at launch, and the answer is kept: a
 * refusal says so, a device with no recogniser says so, and neither is dressed up as a failed recording.
 */
class AndroidVoiceInput(
    private val context: Context,
    /** Asked at the tap, never at launch: a permission prompt on open is a prompt nobody asked for. */
    private val askPermission: suspend () -> Boolean = { false },
    private val hasPermission: () -> Boolean = {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    },
) : VoiceInput {

    /**
     * API 31+ is the floor: below it there is no on-device recogniser to call. The button is drawn from here, and a
     * device whose recogniser is missing still gets an answer — the screen says so in words instead of the button
     * disappearing without explanation (main, 22 Dec: «لو الجهاز مالوش تعرّف على الجهاز، الرسالة تقول كده صريح»).
     */
    override fun available(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private fun onDeviceReady(): Boolean = runCatching {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }.getOrDefault(false)

    override suspend fun listenOutcome(): VoiceOutcome {
        if (!available()) return VoiceOutcome.Unavailable
        if (!hasPermission() && !runCatching { askPermission() }.getOrDefault(false)) return VoiceOutcome.Denied
        if (!onDeviceReady()) return VoiceOutcome.Unavailable
        return when (val heard = listenRecognised()) {
            null -> VoiceOutcome.Failed
            else -> VoiceOutcome.Heard(heard)
        }
    }

    override suspend fun listen(): String? =
        (listenOutcome() as? VoiceOutcome.Heard)?.text

    /** One recognition attempt. Null means the recogniser produced nothing — the caller keeps the reason. */
    private suspend fun listenRecognised(): String? {
        if (!available() || !onDeviceReady()) return null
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
