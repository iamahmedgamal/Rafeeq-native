package eg.rafeeq.app.dawn

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.DawnChrome
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.ui.theme.NightModes
import eg.rafeeq.app.ui.theme.RafeeqRadius
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.widget.applySavedLang
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The Fajr alarm, the one screen a person has to satisfy before the adhan stops.
 *
 * The rule this screen exists for (Ahmed, 21 and 22 Dec, restated by main 28 Dec): the alarm does not stop until
 * the person proves they got up, and the proof is a photo of the same place taken with the live camera.
 *
 * Two ways out, and only two:
 *  - [DawnOutcome.MATCH] from the matcher, after three good frames held for a second;
 *  - the escape, which appears after [ESCAPE_AFTER_MS] of ringing and needs a deliberate press-and-hold. It is
 *    recorded, so a morning that ended without a photo is visible instead of silent.
 *
 * Everything else keeps the alarm ringing. That includes [DawnOutcome.EMERGENCY], which the module used to treat as
 * permission to stop: a lost camera, a refused permission or a 45-second timeout is "the check could not finish",
 * never "the person got up", and stopping there would be the easy path this feature exists to close.
 *
 * Nothing about the escape is shown before it is available - no hint, no greyed button, no countdown.
 */
class DawnAlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySavedLang(this)
        // Which attempt reached this screen: the phone that ran the alarm answers it, not the receiver's guess.
        android.util.Log.i(
            "RafeeqDawn",
            "screen opened via ${intent?.getStringExtra(DawnAlarmReceiver.EXTRA_VIA) ?: "unknown"}",
        )
        val mode = NightModes.normalise(PrefsStore(applicationContext).get("theme"))
        val lang = Strings.lang
        val store = DawnStore(this)
        val startedAtMs = System.currentTimeMillis()
        setContent {
            RafeeqTheme(mode = mode, lang = lang) {
                DawnAlarmScreen(
                    store = store,
                    startedAtMs = startedAtMs,
                    onProved = { finish() },
                    onEscaped = { finish() },
                )
            }
        }
    }

    companion object {
        /** How long the alarm rings before the escape exists. Main's number, 28 Dec: never before five minutes. */
        const val ESCAPE_AFTER_MS = 5 * 60 * 1000L
    }
}

@Composable
private fun DawnAlarmScreen(
    store: DawnStore,
    startedAtMs: Long,
    onProved: () -> Unit,
    onEscaped: () -> Unit,
) {
    val references = remember { store.references() }
    var attempt by remember { mutableIntStateOf(0) }
    // The one line under the clock. At 4am it says one thing and nothing else.
    var line by remember { mutableStateOf(DawnChrome.tr("صوّر المكان")) }
    var escapeAvailable by remember { mutableStateOf(false) }
    var proved by remember { mutableStateOf(false) }
    var escaped by remember { mutableStateOf(false) }
    var ringingSince by remember { mutableLongStateOf(startedAtMs) }

    // The escape clock runs from the moment the screen appeared, not from the last attempt: five minutes of ringing
    // is five minutes of ringing.
    LaunchedEffect(Unit) {
        delay(DawnAlarmActivity.ESCAPE_AFTER_MS)
        escapeAvailable = true
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text(
                LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm")),
                fontSize = RafeeqType.display,
                fontWeight = FontWeight.Bold,
            )
            Text(DawnChrome.tr("الفجر"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold)
            Text(line, fontSize = RafeeqType.body)
            if (references.isEmpty()) {
                // First morning: there is nothing to compare against yet, and the person is told that plainly
                // instead of being asked to match a place rafeeq has never seen.
                Text(DawnChrome.tr("أول صباح: الصورة دي هتبقى مرجع المكان"), fontSize = RafeeqType.caption)
            }

            if (proved) {
                Text(DawnChrome.tr("صباح الخير"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold)
            } else if (references.isEmpty()) {
                // First morning: no place to compare against, so this frame is what the next mornings are judged
                // by. It goes through the same quality gate, and the screen says what it becomes before it is taken.
                key(attempt) {
                    DawnCapturePreview(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        torch = true,
                        onDescriptor = { descriptor ->
                            store.register(descriptor)
                            proved = true
                            line = DawnChrome.tr("صباح الخير")
                            onProved()
                        },
                        onUnavailable = {
                            line = DawnChrome.tr("قرّب الموبايل من حاجة باينة")
                            attempt += 1
                        },
                    )
                }
            } else {
                // A new instance per attempt: the composable settles a final outcome once, so restarting the check
                // means a fresh surface rather than a reset flag inside the old one.
                key(attempt) {
                    DawnCameraPreview(
                        verification = remember(attempt) { DawnVerification(references.map { it.descriptor }, System.currentTimeMillis()) },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        torch = true,
                    ) { outcome ->
                        when (outcome) {
                            DawnOutcome.MATCH -> {
                                proved = true
                                line = DawnChrome.tr("صباح الخير")
                                onProved()
                            }
                            DawnOutcome.NO_MATCH -> line = DawnChrome.tr("ده مش المكان المسجّل")
                            DawnOutcome.UNCLEAR -> line = DawnChrome.tr("قرّب الموبايل من حاجة باينة")
                            DawnOutcome.EMERGENCY -> {
                                // Not proof, and not permission to stop: ask again, and say only what to do.
                                line = DawnChrome.tr("قرّب الموبايل من حاجة باينة")
                                attempt += 1
                            }
                        }
                    }
                }
            }

            if (escapeAvailable && !proved && !escaped) {
                EscapeButton(onLongPress = {
                    escaped = true
                    store.recordAttempt(DawnAttempt(
                        day = java.time.LocalDate.now().toString(),
                        proved = false,
                        escaped = true,
                        atMs = System.currentTimeMillis(),
                        ringingMs = System.currentTimeMillis() - ringingSince,
                    ))
                    onEscaped()
                })
            }
        }
    }
}

/**
 * Press-and-hold, and nothing else: a tap does nothing. The label says what the press is for, and it is only on
 * screen once the five minutes have passed.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EscapeButton(onLongPress: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(RafeeqRadius.card),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { armed = false },
                onLongClick = { armed = true; onLongPress() },
            ),
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(DawnChrome.tr("قفل المنبه من غير صورة"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold)
            Text(DawnChrome.tr("اضغط وافضل ضاغط"), fontSize = RafeeqType.caption)
        }
    }
}

/** One morning's end, recorded so a skipped morning is visible in the app instead of silent. */
data class DawnAttempt(
    val day: String,
    val proved: Boolean,
    val escaped: Boolean,
    val atMs: Long,
    val ringingMs: Long,
)
