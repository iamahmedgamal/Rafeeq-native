package eg.rafeeq.app.worship.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.lanes.KvWorship
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.worship.WorshipData
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType

/** Playback. The live implementation owns the audio session and the media notification; until it exists nothing plays. */
interface ListenPlayer {
    val playing: Boolean
    /** [onError] is called with one of the [ListenCopy] lines when the stream does not start or drops. */
    fun play(url: String, title: String, onError: (String) -> Unit = {})
    fun stop()
}

/** Worship.jsx error copy for the surah player (1502-1527) and the radio (216, 441, 782, 1112), verbatim. */
object ListenCopy {
    const val SURAH_NO_INTERNET = "تعذر تشغيل التلاوة. تأكد من الإنترنت."
    const val SURAH_PLAY_FAILED = "تعذر تشغيل التلاوة. تأكد من الإنترنت وجرّب مرة تانية."
    const val SURAH_CHECK_CONNECTION = "تعذر تشغيل التلاوة. تحقق من اتصالك."
    const val RADIO_TIMEOUT = "البث أخد وقت طويل في الاتصال. جرّب تبديل السيرفر أو حاول تاني."
    const val RADIO_STOPPED_OR_FAILED = "البث وقف أو تعذر تشغيله. اتأكد من الاتصال وحاول تاني."
    const val RADIO_STOPPED = "توقف البث. جرّب سيرفر تاني."
    const val RADIO_UNAVAILABLE = "تعذر تشغيل البث حالياً — تأكد من الاتصال بالإنترنت وجرّب بعد شوية."
}

object SilentPlayer : ListenPlayer {
    override val playing = false
    override fun play(url: String, title: String, onError: (String) -> Unit) {}
    override fun stop() {}
}

/**
 * The listen tab's player, over the same [eg.rafeeq.app.worship.AudioEngine] the mushaf reader already drives.
 *
 * Until this existed the tab was rendered with [SilentPlayer], whose play() is an empty body: pressing «تشغيل» did
 * nothing at all - no sound, no error, no change of icon - and nothing in the app said why. A screen that pretends to
 * play is worse than one that says it cannot.
 */
class AudioEngineListenPlayer(private val audio: eg.rafeeq.app.worship.AudioEngine) : ListenPlayer {
    private companion object { const val OWNER = "listen" }
    private val state = androidx.compose.runtime.mutableStateOf(false)
    override val playing: Boolean get() = state.value

    override fun play(url: String, title: String, onError: (String) -> Unit) {
        // One failure, one message: an engine that refuses synchronously both calls onError and returns false, and
        // reporting from both places told the person the same thing twice.
        var reported = false
        val started = audio.playOwned(
            urls = listOf(url),
            owner = OWNER,
            onEnded = { state.value = false },
            onError = { message ->
                state.value = false
                if (!reported) {
                    reported = true
                    onError(message.ifBlank { ListenCopy.SURAH_PLAY_FAILED })
                }
            },
        )
        state.value = started
        // A player that refuses to start must say so; silence is what made this look like a working button.
        if (!started && !reported) onError(ListenCopy.SURAH_PLAY_FAILED)
    }

    override fun stop() {
        // Only this tab's stream: the reader may be playing and must not be silenced from here.
        audio.stopOwned(OWNER)
        state.value = false
    }
}

/**
 * Worship.jsx:1517-1518: previous wraps from the first surah to the last and next wraps from the last to the
 * first. The port clamped at both ends, which leaves the buttons doing nothing at 1 and at 114.
 */
fun stepSurah(current: Int, delta: Int): Int {
    val next = current + delta
    return when {
        next < 1 -> 114
        next > 114 -> 1
        else -> next
    }
}

/**
 * Worship.jsx:1516: "{number}. {name}". Only the number is isolated, so in an RTL paragraph it sits at the
 * right and the name follows to its left, which is the legacy order. Isolating the whole string as one LTR run
 * put the number at the left and read as "الفاتحة 1".
 */
fun surahLabel(number: Int, name: String): String = ltr(number.toString()) + ". " + name

/** Worship.jsx:1509-1510, verbatim. */
const val LISTEN_TITLE = "استماع للقرآن بدون فتح المصحف"
const val LISTEN_HELP = "اختر القارئ والسورة، وتنتقل للسورة التالية تلقائياً."

/** 4. الاستماع: surah player + Cairo Quran radio (Worship.jsx:1442-1477, 622-780). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ListenScreen(services: AppServices, player: ListenPlayer = SilentPlayer, startError: String = "", startRadioError: String = "") {
    val kv = remember { KvWorship(services.store) }
    val p = LocalRafeeq.current
    var reciter by remember { mutableStateOf(kv.get("rafeeq_listen_reciter") ?: WorshipData.RECITERS.first().id) }
    var surah by remember { mutableStateOf(kv.get("rafeeq_listen_surah")?.toIntOrNull() ?: 1) }
    var playing by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf(startError) }
    var radioLoading by rememberSaveable { mutableStateOf(false) }
    var radioPlaying by rememberSaveable { mutableStateOf(false) }
    var radioServer by rememberSaveable { mutableStateOf(0) }
    var radioError by remember { mutableStateOf(startRadioError) }
    var surahMenu by rememberSaveable { mutableStateOf(false) }
    var reciterMenu by rememberSaveable { mutableStateOf(false) }
    // Nothing stopped playback when this screen went away: leaving the tab, or closing the app's reader, left the
    // recitation or the live stream running with no control on screen anywhere.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { player.stop() } }

    fun surahUrl(reciterId: String, surahNumber: Int): String {
        val base = WorshipData.RECITER_URLS[reciterId] ?: WorshipData.AUDIO_CDN
        return "$base/${surahNumber.toString().padStart(3, '0')}.mp3"
    }

    fun playSurah(next: Int, reciterId: String = reciter) {
        val target = if (next in 1..114) next else stepSurah(surah, if (next < 1) -1 else 1)
        surah = target
        kv.set("rafeeq_listen_surah", target.toString())
        error = ""
        playing = true
        val name = WorshipData.SURAHS.getOrNull(target - 1)?.name ?: ""
        player.play(surahUrl(reciterId, target), name) { msg -> error = msg; playing = false }
    }

    Column(Modifier.fillMaxWidth()) {
    Spacer(Modifier.height(RafeeqSpacing.xs))
    RfCard {
        Text(LISTEN_TITLE, fontSize = RafeeqType.title, fontWeight = FontWeight.ExtraBold, color = p.onCardText)
        MutedText(LISTEN_HELP)
        Spacer(Modifier.height(RafeeqSpacing.sm))
        // Worship.jsx:1514 - the reciter is a <select>, the same control as the surah picker below it. Changing
        // it while a surah plays restarts that surah with the new reciter, as legacy's go(sura, rec) does.
        ExposedDropdownMenuBox(expanded = reciterMenu, onExpandedChange = { reciterMenu = it }) {
            OutlinedTextField(
                value = WorshipData.RECITERS.firstOrNull { it.id == reciter }?.name ?: "",
                onValueChange = {},
                readOnly = true,
                label = { Text("القارئ", fontSize = RafeeqType.caption) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = reciterMenu) },
                modifier = Modifier.fillMaxWidth().menuAnchor()
            )
            ExposedDropdownMenu(expanded = reciterMenu, onDismissRequest = { reciterMenu = false }) {
                WorshipData.RECITERS.forEach { rec ->
                    DropdownMenuItem(
                        text = { Text(rec.name, fontSize = RafeeqType.body) },
                        onClick = {
                            reciterMenu = false
                            reciter = rec.id
                            kv.set("rafeeq_listen_reciter", rec.id)
                            if (playing) playSurah(surah, rec.id)
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(RafeeqSpacing.sm))
        val current = WorshipData.SURAHS.getOrNull(surah - 1)
        ExposedDropdownMenuBox(expanded = surahMenu, onExpandedChange = { surahMenu = it }) {
            OutlinedTextField(
                value = surahLabel(surah, current?.name ?: ""),
                onValueChange = {},
                readOnly = true,
                label = { Text("السورة", fontSize = RafeeqType.caption) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = surahMenu) },
                modifier = Modifier.fillMaxWidth().menuAnchor()
            )
            ExposedDropdownMenu(expanded = surahMenu, onDismissRequest = { surahMenu = false }) {
                WorshipData.SURAHS.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(surahLabel(s.number, s.name), fontSize = RafeeqType.body) },
                        onClick = {
                            surahMenu = false
                            if (playing) playSurah(s.number) else {
                                surah = s.number
                                kv.set("rafeeq_listen_surah", s.number.toString())
                            }
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(RafeeqSpacing.sm))
        // Worship.jsx:1521-1525 - three small buttons in one row. At 320dp the card is about 256dp wide,
        // so the buttons share it by weight and drop the default 24dp side padding; at the default padding
        // «التالية» was squeezed into a column and broke into pieces.
        val tight = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            RfButtonSecondary("السابقة", onClick = { playSurah(stepSurah(surah, -1)) }, modifier = Modifier.weight(1f), contentPadding = tight)
            RfButton(if (playing) "إيقاف" else "تشغيل", onClick = {
                if (playing) { playing = false; player.stop() } else playSurah(surah)
            }, modifier = Modifier.weight(1.2f), contentPadding = tight)
            RfButtonSecondary("التالية", onClick = { playSurah(stepSurah(surah, 1)) }, modifier = Modifier.weight(1f), contentPadding = tight)
        }
        if (error.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(error, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = p.failure)
        }
    }

    Spacer(Modifier.height(10.dp))
    // Worship.jsx:1442-1460 - a centred card: the radio tile, the title, the sentence about lock-screen
    // controls, then the play button whose own label carries the loading state, then the server switch.
    RfCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (LocalIsDark.current) p.brand.copy(alpha = 0.2f) else p.mintWash),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.lucide_radio), null, Modifier.size(28.dp), tint = p.brandText)
            }
            Spacer(Modifier.height(10.dp))
            Text("إذاعة القرآن الكريم من القاهرة", fontSize = RafeeqType.title, fontWeight = FontWeight.ExtraBold, color = p.onCardText)
            Spacer(Modifier.height(RafeeqSpacing.xs))
            MutedText("بث صوتي مباشر مع دعم أزرار التحكم من شاشة القفل وإشعارات النظام.")
            Spacer(Modifier.height(14.dp))
            RfButton(
                if (radioLoading) "جاري التشغيل… قد ياخد لحظات · اضغط للإلغاء"
                else if (radioPlaying) "إيقاف مؤقت" else "تشغيل البث المباشر",
                onClick = {
                    if (radioPlaying) {
                        radioPlaying = false
                        player.stop()
                    } else {
                        radioLoading = true
                        radioError = ""
                        radioServer = 0
                        radioPlaying = true
                        player.play(WorshipData.RADIO_FALLBACKS[0], "إذاعة القرآن الكريم من القاهرة") { msg -> radioError = msg; radioPlaying = false; radioLoading = false }
                        radioLoading = false
                    }
                }
            )
            Spacer(Modifier.height(RafeeqSpacing.sm))
            RfButtonSecondary("تبديل السيرفر", onClick = {
                radioServer = (radioServer + 1) % WorshipData.RADIO_FALLBACKS.size
                if (radioPlaying) player.play(WorshipData.RADIO_FALLBACKS[radioServer], "إذاعة القرآن الكريم من القاهرة") { msg -> radioError = msg; radioPlaying = false; radioLoading = false }
            })
            if (radioError.isNotEmpty() && !radioPlaying && !radioLoading) {
                Spacer(Modifier.height(RafeeqSpacing.sm))
                Text(radioError, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = p.failure)
            }
        }
    }
    }
}

