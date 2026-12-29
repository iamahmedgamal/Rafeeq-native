package eg.rafeeq.app.dawn

import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import eg.rafeeq.app.i18n.DawnChrome
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.ui.theme.NightModes
import eg.rafeeq.app.ui.theme.RafeeqRadius
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.widget.applySavedLang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The Fajr alarm, the one screen a person has to satisfy before the adhan stops.
 *
 * Ahmed's spec, final on 28 Dec 2026, replaced the old design (a registered reference photo, descriptor matching and
 * a press-and-hold escape) with one ladder:
 *
 *  1. **A photo of a prayer rug or a washbasin.** Five counted attempts, a visible counter. A frame below 40/255 mean
 *     brightness is refused before it is counted and the screen says «ولّع النور»; a frame the model cannot read
 *     costs an attempt and the screen says «قرّب».
 *  2. **A maths puzzle on a number keypad** once the five are spent, with the camera still available - a photo that
 *     lands during the puzzle still verifies.
 *  3. **Three correct answers in a row** stop the alarm and the morning counts as verified; three wrong answers, or
 *     five minutes, stop it and record «مش متحقق».
 *
 * There is no press-and-hold escape and no gallery path anywhere in this file: the two ways out are the ladder's.
 * Nothing here waits on a network - the on-device model answers, and the alarm keeps ringing when it is unsure.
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
                    classifier = remember { DawnOnDeviceClassifier(applicationContext) },
                    onDone = { finish() },
                )
            }
        }
    }
}

@Composable
private fun DawnAlarmScreen(
    store: DawnStore,
    startedAtMs: Long,
    classifier: DawnClassifier,
    onDone: () -> Unit,
) {
    val ladder = remember { DawnLadder() }
    var line by remember { mutableStateOf(DawnChrome.tr("صوّر سجادة الصلاة أو الحوض")) }
    var shotRequest by remember { mutableIntStateOf(0) }
    // The first press of the morning used to be spent on «الكاميرا مش متاحة» while the preview was already drawing
    // (main, 29 Dec 2026). A press with no camera yet is kept and fired the moment the camera binds, and the screen
    // says it is getting ready instead of refusing.
    var cameraBound by remember { mutableStateOf(false) }
    var queuedShot by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Bitmap?>(null) }
    // The judge effect is keyed on this, not on `pending`: keying it on the bitmap and then setting `pending = null`
    // inside cancelled the effect the moment it started, so the verdict never reached the ladder and «بيصوّر…» stayed
    // on screen for the rest of the morning (run #1422: judge 422ms, then nothing - main, 28 Dec 2026).
    var shotSeq by remember { mutableIntStateOf(0) }
    var torch by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<DawnPuzzle.Problem?>(null) }
    var typed by remember { mutableStateOf("") }
    var remainingMs by remember { mutableLongStateOf(DawnLadder.PUZZLE_WINDOW_MS) }
    var via by remember { mutableStateOf(DawnAttempt.VIA_PHOTO) }
    var recorded by remember { mutableStateOf(false) }
    // Every tap answers on the spot: the shutter says it is taking the photo, and the counter counts the attempt the
    // moment it is spent. A person who presses and sees nothing presses again, and five silent presses at 5am is a
    // phone that reads as dead (main, 28 Dec 2026).
    var ready by remember { mutableStateOf(false) }
    var tapAtMs by remember { mutableLongStateOf(0L) }
    // DawnLadder is a plain object, so nothing it changes recomposes this screen: on the harness the counter sat at
    // «محاولة 0 من 5» through five attempts and the line never moved after a verdict. These two mirrors are what the
    // UI reads, and they are refreshed after every call into the ladder.
    var attemptsShown by remember { mutableIntStateOf(ladder.attempts) }
    var phaseShown by remember { mutableStateOf(ladder.phase) }
    fun syncLadder() {
        attemptsShown = ladder.attempts
        phaseShown = ladder.phase
    }

    // The model is loaded when the screen opens, not inside the first shot: on the harness the first judge paid 582ms
    // and the second 240ms, and the load is the difference (main, 28 Dec 2026). Until it is loaded the shutter is not
    // a button that does nothing - it is disabled and says what it is doing.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            runCatching { classifier.warmUp() }
                .onFailure { android.util.Log.i("RafeeqDawn", "model load failed: ${it.javaClass.simpleName}") }
        }
        ready = true
        android.util.Log.i("RafeeqDawn", "ready for a shot")
    }

    // No press may hang in silence: a capture that never comes back is a message and a live button again, not a
    // screen that stays the same for the rest of the morning (main, 28 Dec 2026).
    LaunchedEffect(tapAtMs) {
        if (tapAtMs <= 0L) return@LaunchedEffect
        delay(SHOT_TIMEOUT_MS)
        if (busy) {
            android.util.Log.i("RafeeqDawn", "capture timeout ${SHOT_TIMEOUT_MS}ms")
            busy = false
            line = DawnChrome.tr("مش قادر أشغّل الكاميرا — جرّب تاني")
        }
    }

    // A queued press that never fires must not hold the shutter: after eight seconds the person gets the button
    // back with words, not a screen that stays «بنجهّز الكاميرا…» for the rest of the morning.
    LaunchedEffect(queuedShot) {
        if (!queuedShot) return@LaunchedEffect
        delay(8_000)
        if (queuedShot && !cameraBound) {
            queuedShot = false
            busy = false
            android.util.Log.i("RafeeqDawn", "queued tap abandoned: the camera never bound")
            line = DawnChrome.tr("مش قادر أشغّل الكاميرا — جرّب تاني")
        }
    }

    // A press that arrived before the camera was bound fires here, the moment it binds.
    LaunchedEffect(cameraBound, queuedShot) {
        if (!cameraBound || !queuedShot) return@LaunchedEffect
        queuedShot = false
        tapAtMs = SystemClock.elapsedRealtime()
        android.util.Log.i("RafeeqDawn", "queued tap fired attempt=${attemptsShown + 1}")
        line = DawnChrome.tr("بيصوّر…")
        busy = true
        shotRequest++
    }

    // The classification runs off the main thread: two forward passes plus two bitmap scalings are 60-150ms, and the
    // shutter has to feel like a shutter even at 4am.
    LaunchedEffect(shotSeq) {
        val frame = pending ?: return@LaunchedEffect
        pending = null
        val shotAt = tapAtMs
        val brightness = withContext(Dispatchers.Default) { classifier.brightness(frame) }
        if (brightness < DawnLadder.BRIGHTNESS_FLOOR) {
            // Not an attempt: the light gate comes first, exactly as the ladder says.
            frame.recycle()
            ladder.onPhoto(brightness, confident = false)
            line = DawnChrome.tr("ولّع النور")
            syncLadder()
            busy = false
            return@LaunchedEffect
        }
        // One line per attempt, measured from the press rather than from the judge: the judge's own number was 582ms
        // while the person waited a minute and a half, and only the press-to-verdict number can tell those apart
        // (main, 28 Dec 2026).
        val verdict = withContext(Dispatchers.Default) { runCatching { classifier.judge(frame) }.getOrNull() }
        frame.recycle()
        android.util.Log.i(
            "RafeeqDawn",
            "capture->judge ${SystemClock.elapsedRealtime() - shotAt}ms attempt=${attemptsShown + 1} verdict=${verdict ?: "failed"}",
        )
        val confident = verdict is DawnVerdict.Confident
        when (ladder.onPhoto(brightness, confident)) {
            DawnLadder.PhotoResult.TooDark -> line = DawnChrome.tr("ولّع النور")
            // The verdict is said out loud (main, 28 Dec 2026): an unclear frame is the normal case on a phone that is
            // not sure, and silence there reads as a dead button.
            is DawnLadder.PhotoResult.Rejected -> line = if (confident) {
                DawnChrome.tr("ده مش المكان المسجّل")
            } else {
                DawnChrome.tr("مش واضحة، جرّب تاني")
            }
            DawnLadder.PhotoResult.Puzzle -> {
                problem = DawnPuzzle.next()
                line = DawnChrome.tr("خمس محاولات خلصت — حل المسألة")
            }
            DawnLadder.PhotoResult.Verified -> {
                via = DawnAttempt.VIA_PHOTO
                line = DawnChrome.tr("صباح الخير")
            }
            DawnLadder.PhotoResult.Ignored -> Unit
        }
        syncLadder()
        busy = false
        android.util.Log.i(
            "RafeeqDawn",
            "attempt done attempts=${ladder.attempts} phase=${ladder.phase} busy=false line=${line}",
        )
    }

    // The puzzle's five minutes. Only the puzzle reads the clock, and the tick stops with the phase.
    LaunchedEffect(phaseShown) {
        while (phaseShown == DawnLadder.Phase.PUZZLE) {
            if (ladder.onTick()) {
                line = DawnChrome.tr("مش متحقق")
                syncLadder()
                break
            }
            remainingMs = ladder.puzzleRemainingMs
            delay(1_000)
        }
    }

    // One write per morning, then the screen closes itself. The write happens before the close so a morning that
    // ended is never lost to a phone that was put down.
    LaunchedEffect(phaseShown) {
        if (recorded) return@LaunchedEffect
        when (phaseShown) {
            DawnLadder.Phase.VERIFIED -> {
                recorded = true
                store.recordAttempt(attempt(proved = true, via = via, startedAtMs = startedAtMs))
                delay(1_400)
                onDone()
            }
            DawnLadder.Phase.NOT_VERIFIED -> {
                recorded = true
                store.recordAttempt(attempt(proved = false, via = DawnAttempt.VIA_NONE, startedAtMs = startedAtMs))
                delay(1_400)
                onDone()
            }
            else -> Unit
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm")),
                fontSize = RafeeqType.display,
                fontWeight = FontWeight.Bold,
            )
            Text(DawnChrome.tr("الفجر"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold)
            Text(
                line,
                fontSize = RafeeqType.body,
                textAlign = TextAlign.Center,
                color = if (phaseShown == DawnLadder.Phase.NOT_VERIFIED) {
                    androidx.compose.material3.MaterialTheme.colorScheme.error
                } else {
                    androidx.compose.material3.MaterialTheme.colorScheme.onSurface
                },
            )
            if (phaseShown == DawnLadder.Phase.PHOTO) {
                // The attempt is counted at the press, so the counter answers the press: `busy` adds the one being
                // judged now, and a frame the light gate refuses settles back to the ladder's own count with «ولّع
                // النور» as the reason.
                val shownAttempts = if (busy) (attemptsShown + 1).coerceAtMost(DawnLadder.PHOTO_ATTEMPTS) else attemptsShown
                Text(
                    DawnChrome.tr("محاولة {used} من {total}", mapOf("used" to shownAttempts, "total" to DawnLadder.PHOTO_ATTEMPTS)),
                    fontSize = RafeeqType.caption,
                )
            }

            // The camera stays composed through the puzzle: the spec keeps it available, and a photo that lands
            // still verifies.
            DawnPhotoSurface(
                shotRequest = shotRequest,
                torch = torch,
                // The puzzle needs its whole keypad on screen. A camera holding the free space would push
                // «تأكيد» off a 320dp screen at 2x text, so on the puzzle the camera keeps a fixed band and
                // the puzzle takes the room it needs (main, 28 Dec 2026).
                modifier = Modifier.fillMaxWidth().then(
                    if (phaseShown == DawnLadder.Phase.PUZZLE) Modifier.height(120.dp) else Modifier.weight(1f),
                ),
                // The screen cannot promise a photo until this says the camera is bound. Without this line a press
                // that arrives early is queued and never fires, which is what run 52420187349 showed: the counter sat
                // at 1 of 5 with «بنجهّز الكاميرا…» for the rest of the morning (main, 29 Dec 2026).
                onBound = { cameraBound = it },
                onFrame = { bitmap ->
                    if (bitmap == null) {
                        // A press that produced no frame is still a press: it says so instead of doing nothing.
                        android.util.Log.i("RafeeqDawn", "shot->frame none after ${SystemClock.elapsedRealtime() - tapAtMs}ms")
                        line = DawnChrome.tr("الكاميرا مش متاحة — المنبه لسه رنّان")
                        busy = false
                    } else {
                        android.util.Log.i("RafeeqDawn", "shot->frame ${SystemClock.elapsedRealtime() - tapAtMs}ms")
                        pending = bitmap
                        shotSeq++
                    }
                },
                onUnavailable = {
                    line = DawnChrome.tr("الكاميرا مش متاحة — المنبه لسه رنّان")
                    busy = false
                },
            )

            val currentProblem = problem
            if (phaseShown == DawnLadder.Phase.PUZZLE && currentProblem != null) {
                PuzzlePanel(
                    problem = currentProblem,
                    typed = typed,
                    remainingMs = remainingMs,
                    wrongLeft = ladder.wrongLeft,
                    onDigit = { d -> if (typed.length < 4) typed += d },
                    onClear = { typed = "" },
                    onSubmit = {
                        val p = currentProblem
                        if (DawnPuzzle.accepts(p, typed)) {
                            val answered = ladder.onAnswer(true)
                            syncLadder()
                            when (answered) {
                                DawnLadder.AnswerResult.Verified -> line = DawnChrome.tr("صباح الخير")
                                else -> {
                                    problem = DawnPuzzle.next()
                                    typed = ""
                                    line = DawnChrome.tr("صح — كمان {n}", mapOf("n" to (DawnLadder.PUZZLE_CORRECT_RUN - ladder.correctRun)))
                                }
                            }
                        } else {
                            val answered = ladder.onAnswer(false)
                            syncLadder()
                            when (answered) {
                                DawnLadder.AnswerResult.NotVerified -> line = DawnChrome.tr("مش متحقق")
                                else -> {
                                    problem = DawnPuzzle.next()
                                    typed = ""
                                    line = DawnChrome.tr("غلط — فاضل {n}", mapOf("n" to ladder.wrongLeft))
                                }
                            }
                        }
                    },
                )
            }

            if (phaseShown == DawnLadder.Phase.PHOTO) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShutterButton(
                        enabled = ready && !busy,
                        busy = busy,
                        label = when {
                            !ready -> DawnChrome.tr("بنجهّز التحقق…")
                            busy -> DawnChrome.tr("بيصوّر…")
                            else -> DawnChrome.tr("صوّر")
                        },
                        onClick = {
                            if (!ready || busy) return@ShutterButton
                            // The press answers on the spot and says so in the log: a screen that looks live and does
                            // nothing is the defect this line exists to make impossible to miss (main, 28 Dec 2026).
                            android.util.Log.i("RafeeqDawn", "tap received attempt=${attemptsShown + 1} ready=$ready bound=$cameraBound")
                            if (!cameraBound) {
                                // Kept, not refused (main, 29 Dec 2026). The camera takes a moment to bind, the person
                                // has already pressed, and «الكاميرا مش متاحة» under a live preview is a lie. The
                                // effect above fires this the moment the camera binds.
                                queuedShot = true
                                busy = true
                                line = DawnChrome.tr("بنجهّز الكاميرا…")
                                return@ShutterButton
                            }
                            tapAtMs = SystemClock.elapsedRealtime()
                            line = DawnChrome.tr("بيصوّر…")
                            busy = true
                            shotRequest++
                        },
                        modifier = Modifier.weight(1f),
                    )
                    TorchButton(torch = torch, onClick = { torch = !torch })
                }
            }
        }
    }
}

/** The shutter. One press, one frame, and nothing happens twice while a frame is being judged. */
@Composable
private fun ShutterButton(enabled: Boolean, label: String, busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val primary = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val onPrimary = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary
    Surface(
        shape = RoundedCornerShape(RafeeqRadius.card),
        // A disabled shutter has to look disabled (main, 28 Dec 2026): the same colour and size read as a live button
        // that ignores the press, which is the defect this whole screen is being fixed for.
        color = if (enabled) primary else primary.copy(alpha = 0.45f),
        modifier = modifier
            .height(56.dp)
            .then(if (enabled) Modifier.clickableNoRipple(onClick) else Modifier),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (busy) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.width(16.dp).height(16.dp),
                        strokeWidth = 2.dp,
                        color = onPrimary,
                    )
                }
                Text(
                    label,
                    fontSize = RafeeqType.body,
                    fontWeight = FontWeight.Bold,
                    color = onPrimary,
                )
            }
        }
    }
}

@Composable
private fun TorchButton(torch: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(RafeeqRadius.card),
        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.height(56.dp).width(96.dp).clickableNoRipple(onClick),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (torch) DawnChrome.tr("الفلاش شغال") else DawnChrome.tr("الفلاش مقفول"),
                fontSize = RafeeqType.caption,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * The puzzle: the problem, what has been typed, and a number keypad.
 *
 * Numbers only, never multiple choice (Ahmed: a choice gets tapped in your sleep), and the remaining time and
 * remaining mistakes are both visible so the ladder never surprises anyone.
 */
@Composable
private fun PuzzlePanel(
    problem: DawnPuzzle.Problem,
    typed: String,
    remainingMs: Long,
    wrongLeft: Int,
    onDigit: (String) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(RafeeqRadius.card),
        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "${problem.left} ${problem.op} ${problem.right} = ?",
                fontSize = RafeeqType.title,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(textDirection = TextDirection.Ltr),
            )
            Text(
                typed.ifEmpty { "—" },
                fontSize = RafeeqType.title,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(textDirection = TextDirection.Ltr),
            )
            Text(
                DawnChrome.tr(
                    "فاضل {m}:{s} · {w} غلط مسموح",
                    mapOf(
                        "m" to (remainingMs / 60_000),
                        "s" to ((remainingMs / 1000) % 60).toString().padStart(2, '0'),
                        "w" to wrongLeft,
                    ),
                ),
                fontSize = RafeeqType.caption,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            // A number pad is LTR in every language, and Android's own puts 1 at the top-left whatever the
            // app speaks. Under the app's RTL direction the rows read 3·2·1 and the hand goes to the wrong key
            // at 4am, so the keypad alone is pinned to LTR: 1-2-3 / 4-5-6 / 7-8-9 / مسح-0-تأكيد
            // (main, 28 Dec 2026).
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
                for (row in rows) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (digit in row) KeypadKey(digit, Modifier.weight(1f)) { onDigit(digit) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeypadKey(DawnChrome.tr("مسح"), Modifier.weight(1f), onClear)
                    KeypadKey("0", Modifier.weight(1f)) { onDigit("0") }
                    KeypadKey(DawnChrome.tr("تأكيد"), Modifier.weight(1f), onSubmit)
                }
            }
        }
    }
}

@Composable
private fun KeypadKey(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = eg.rafeeq.app.ui.theme.LocalRafeeq.current
    val dark = eg.rafeeq.app.ui.theme.LocalIsDark.current
    val shape = RoundedCornerShape(RafeeqRadius.card)
    Surface(
        shape = shape,
        // A key has to look like a key. `colorScheme.surface` in dark was the same colour as the screen behind it, so
        // the digits floated with nothing to press, and AMOLED would be worse (main, 29 Dec 2026). The card colour
        // and a hairline are what every other tappable surface in the app uses.
        color = p.card,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (dark) p.nightLine else p.line),
        // A minimum, not a height: at 2x text a fixed 52dp key clipped its own label (main, 28 Dec 2026).
        modifier = modifier.heightIn(min = 52.dp).clickableNoRipple(onClick),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(label, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * A tap with no ripple: the screen is a 4am surface, and a ripple on a keypad reads as a loading state.
 *
 * No ripple is not no answer (main, 29 Dec 2026). Without one the key was completely silent: the only
 * thing that moved was the digit in the field, which is the result, not the acknowledgement, so a press
 * that did not register looked exactly like one that did. The key now sinks to 96% and back on the press
 * itself - one frame, no ripple, nothing that reads as loading.
 */
@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by androidx.compose.animation.core.animateFloatAsState(
        targetValue = DawnPress.scale(pressed),
        animationSpec = androidx.compose.animation.core.tween(durationMillis = DawnPress.ANIM_MS),
        label = "dawn-key-press",
    )
    return this
        .graphicsLayer { scaleX = press; scaleY = press }
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

/** How long a press waits for a frame before the screen says so instead of staying silent. */
private const val SHOT_TIMEOUT_MS = 10_000L

private fun attempt(proved: Boolean, via: String, startedAtMs: Long): DawnAttempt =
    DawnAttempt(
        day = LocalDate.now().toString(),
        proved = proved,
        via = via,
        atMs = System.currentTimeMillis(),
        ringingMs = System.currentTimeMillis() - startedAtMs,
    )
