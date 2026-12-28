package eg.rafeeq.app.voiceprobe

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * A throwaway probe, not a feature: does this phone recognise Arabic speech ON THE DEVICE?
 *
 * Main's question (28 Dec 2026) before any voice input is built: `createOnDeviceSpeechRecognizer` returns an object
 * whether or not the language is there, so a voice field could ship and answer «مش متاح» for almost everyone. The
 * platform publishes no static list, and ACTION_GET_LANGUAGE_DETAILS has returned nothing since Android 13, so the
 * only answer is a measurement on a device.
 *
 * Everything it finds goes to logcat under the tag `RafeeqVoiceProbe`, one fact per line, and to the screen so a
 * screenshot carries the same text. It is deleted with its branch once main has the answer.
 */
class VoiceProbeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lines = mutableStateListOf<String>()
        setContent {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
                    Text("RafeeqVoiceProbe", modifier = Modifier.padding(bottom = 12.dp))
                    for (line in lines) Text(line, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
        }
        Thread { probe(lines) }.start()
    }

    private fun probe(lines: SnapshotStateList<String>) {
        fun say(line: String) {
            Log.i(TAG, line)
            runOnUiThread { lines.add(line) }
        }

        say("sdk=${Build.VERSION.SDK_INT} device=${Build.MANUFACTURER} ${Build.MODEL}")

        // Which recognition service this phone actually has: a device with no Google app answers every other
        // question differently, and knowing that first stops us blaming the language.
        val services = packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
        say("services=${services.size}")
        for (info in services) {
            val pkg = info.serviceInfo.packageName
            val version = runCatching {
                packageManager.getPackageInfo(pkg, 0).let { "${it.versionName} (${it.longVersionCode})" }
            }.getOrNull() ?: "unknown"
            say("service=$pkg version=$version")
        }

        say("isRecognitionAvailable=${runCatching { SpeechRecognizer.isRecognitionAvailable(this) }.getOrElse { "threw $it" }}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            say("isOnDeviceRecognitionAvailable=" +
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(this) }.getOrElse { "threw $it" })

            // Both tags: ar-EG and plain ar are not always the same answer, and main asked for the two separately.
            for (tag in listOf("ar-EG", "ar")) {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                }
                val recognizer = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(this) }.getOrNull()
                if (recognizer == null) {
                    say("onDevice[$tag]=could not create a recognizer")
                    continue
                }
                val latch = CountDownLatch(1)
                var answer = "no callback within 8s"
                runCatching {
                    // An explicit callback, not a lambda: the interface has two methods, and the error one is the
                    // answer main asked for in words - «error 14» is not an answer.
                    recognizer.checkRecognitionSupport(
                        intent,
                        Executors.newSingleThreadExecutor(),
                        object : android.speech.RecognitionSupportCallback {
                            override fun onSupportResult(recognitionSupport: android.speech.RecognitionSupport) {
                                val installed = recognitionSupport.installedOnDeviceLanguages.joinToString(",")
                                val pending = recognitionSupport.pendingOnDeviceLanguages.joinToString(",")
                                // The API carries two lists, not three: what is installed on the device and what is
                                // waiting to be. A third was assumed and the compiler said no.
                                answer = "SUPPORTED installed=[$installed] pending=[$pending]"
                                latch.countDown()
                            }

                            override fun onError(error: Int) {
                                // The callback carries a code and no message, so the line says exactly that rather
                                // than inventing text for it.
                                answer = "ERROR code=$error (RecognitionSupportCallback carries no message)"
                                latch.countDown()
                            }
                        },
                    )
                }.onFailure { answer = "checkRecognitionSupport threw $it"; latch.countDown() }
                latch.await(8, TimeUnit.SECONDS)
                say("onDevice[$tag]=$answer")
                runCatching { recognizer.destroy() }
            }
        } else {
            say("on-device API needs Android 13 (this phone is ${Build.VERSION.SDK_INT})")
        }
        say("done")
    }

    private companion object {
        const val TAG = "RafeeqVoiceProbe"
    }
}
