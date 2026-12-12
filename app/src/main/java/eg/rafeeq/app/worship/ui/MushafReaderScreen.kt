package eg.rafeeq.app.worship.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.lanes.KvWorship
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.worship.AudioEngine
import eg.rafeeq.app.worship.TafsirItem
import eg.rafeeq.app.worship.AyahQueue
import eg.rafeeq.app.worship.NoAudioEngine
import eg.rafeeq.app.worship.QueuedAyah
import eg.rafeeq.app.worship.MushafIndex
import eg.rafeeq.app.worship.MushafPage
import eg.rafeeq.app.worship.WirdResumeReader
import eg.rafeeq.app.worship.WorshipData
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The page raster the reader draws. The live implementation decodes the downloaded page files;
 * until it exists nothing is on disk and the reader shows the not-downloaded state.
 */
interface MushafPageSource {
    fun page(page: Int): ImageBitmap?
}

object EmptyMushafPages : MushafPageSource {
    override fun page(page: Int): ImageBitmap? = null
}

/** The page's ayahs. The live implementation reads the cache and then the API; a null means no text for this page. */
interface MushafPageText {
    fun page(page: Int): MushafPage?
}

object NoMushafPageText : MushafPageText {
    override fun page(page: Int): MushafPage? = null
}

/** The tafsir entries for a page in an edition; empty means none loaded yet. */
interface MushafTafsir {
    fun items(page: Int, edition: String): List<TafsirItem>
}

object NoMushafTafsir : MushafTafsir {
    override fun items(page: Int, edition: String): List<TafsirItem> = emptyList()
}

/** The three reading modes, in the order the mode button cycles them (Worship.jsx:826). */
enum class ReaderMode(val key: String, val label: String) {
    DAY("day", "نهاري"), SEPIA("sepia", "ورقي"), NIGHT("night", "ليلي");

    fun next(): ReaderMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(key: String?): ReaderMode = entries.firstOrNull { it.key == key } ?: DAY
    }
}

/** Paper, ink and frame per mode - the exact colours legacy uses (Worship.jsx:892, :966).
 *
 * The reader has three modes of its own (day / sepia / night) that do not follow the app theme,
 * so its colours live here as named fields, not as app-theme roles: a role that switches on the
 * app theme would read wrong the moment the reader's night mode meets a light app theme.
 * Every colour in this file flows through one of these fields - no inline hex at a use site -
 * and the field names say what the colour is for, exactly like the app's own Palettes.kt.
 * The one hex left in the file is the tafsir sheet's dim scrim (Color(0x8C000000)), a scrim,
 * not an identity colour - the same call the shared screens make for their scrims.
 */
private data class ReaderPalette(
    val bg: Color, val ink: Color, val pageBg: Color, val frame: Color, val chrome: Color,
    /** The filled teal: active chips, the play button, the retry button, the recited-ayah wash. */
    val accent: Color,
    /** The teal as text: the same teal on paper, a light mint on the night page. */
    val accentText: Color,
    /** The surah title in the top chrome. */
    val title: Color,
    /** The tafsir sheet's title (the app's Nile on paper, light mint at night). */
    val sheetTitle: Color,
    /** Secondary text on the chrome: the back button. */
    val muted: Color,
    /** Secondary text inside sheets (slate on paper, white 60% at night). */
    val mutedSoft: Color,
    /** The not-downloaded hint (slate on paper, white 70% at night). */
    val hint: Color,
    /** Long prose inside sheets (slate-700 on paper, slate-300 at night). */
    val bodyMuted: Color,
    /** The faintest text: the tafsir source line. */
    val faint: Color,
    /** The bookmark star when set. */
    val gold: Color,
    /** The audio-error line (amber-700 on paper, amber-300 at night). */
    val warning: Color,
    /** A sheet's surface (white on paper, deep teal at night). */
    val panel: Color,
    /** A card inside a sheet (porcelain on paper, darker teal at night). */
    val panelAlt: Color
)

private fun palette(mode: ReaderMode) = when (mode) {
    ReaderMode.DAY -> ReaderPalette(
        bg = Color(0xFFFFFDF7), ink = Color(0xFF1A1A1A), pageBg = Color(0xFFFFFDF9), frame = Color(0xFFFFE9B8), chrome = Color(0xFFFFFFFF),
        accent = Color(0xFF0E7C66), accentText = Color(0xFF0E7C66), title = Color(0xFF123B33), sheetTitle = Color(0xFF123F46),
        muted = Color(0xFF334155), mutedSoft = Color(0xFF64748B), hint = Color(0xFF64748B), bodyMuted = Color(0xFF334155),
        faint = Color(0xFF94A3B8), gold = Color(0xFF8A6A22), warning = Color(0xFFB45309),
        panel = Color.White, panelAlt = Color(0xFFF4F7F6)
    )
    ReaderMode.SEPIA -> ReaderPalette(
        bg = Color(0xFFF5E9D3), ink = Color(0xFF2B1E12), pageBg = Color(0xFFFBF3E4), frame = Color(0x80B98A45), chrome = Color(0xFFF5E9D3),
        accent = Color(0xFF0E7C66), accentText = Color(0xFF0E7C66), title = Color(0xFF123B33), sheetTitle = Color(0xFF123F46),
        muted = Color(0xFF334155), mutedSoft = Color(0xFF64748B), hint = Color(0xFF64748B), bodyMuted = Color(0xFF334155),
        faint = Color(0xFF94A3B8), gold = Color(0xFF8A6A22), warning = Color(0xFFB45309),
        panel = Color.White, panelAlt = Color(0xFFF4F7F6)
    )
    ReaderMode.NIGHT -> ReaderPalette(
        bg = Color(0xFF091A1D), ink = Color(0xFFE8F0EE), pageBg = Color(0xFF0D2226), frame = Color(0x1AFFFFFF), chrome = Color(0xFF091A1D),
        accent = Color(0xFF0E7C66), accentText = Color(0xFF9BE8C9), title = Color(0xFF9BE8C9), sheetTitle = Color(0xFF9BE8C9),
        muted = Color.White, mutedSoft = Color(0x99FFFFFF), hint = Color(0xB3FFFFFF), bodyMuted = Color(0xFFCBD5E1),
        faint = Color(0x80FFFFFF), gold = Color(0xFF8A6A22), warning = Color(0xFFFCD34D),
        panel = Color(0xFF0F292D), panelAlt = Color(0xFF132226)
    )
}

/**
 * The reader page itself (Worship.jsx:890-1035): the top chrome, the page, swipe to turn, tap to hide the
 * chrome, the ayah sheet, per-ayah recitation and the tafsir sheet. The page comes from the three seams -
 * raster, text, tafsir - and a page that is on neither the device nor the network says so and offers
 * «إعادة المحاولة» rather than drawing an empty sheet.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
/** Who claims playback in the shared engine: the reader, so the listen tab can tell its stream from this one. */
const val MUSHAF_OWNER = "mushaf"

fun MushafReaderScreen(
    services: AppServices,
    startPage: Int,
    pages: MushafPageSource = EmptyMushafPages,
    text: MushafPageText = NoMushafPageText,
    audio: AudioEngine = NoAudioEngine,
    tafsir: MushafTafsir = NoMushafTafsir,
    /** Fetches the page (raster and text); the reader re-reads it when this returns. Empty for the previews. */
    ensurePage: suspend (Int) -> Unit = {},
    /** Fetches one page's tafsir in an edition when the sheet opens. */
    ensureTafsir: suspend (Int, String) -> Unit = { _, _ -> },
    /**
     * Turn the page when its last ayah ends and keep playing (Worship.jsx:519-528). Legacy has no
     * switch for this - it always advances in page mode - so the port's switch defaults to on.
     */
    autoAdvance: Boolean = true,
    /** Opens the tafsir sheet immediately. For the render test, which cannot press the button. */
    openTafsirOnStart: Boolean = false,
    /** Starts with the strip playing the first ayah. For the render test, which cannot press play. */
    startPlaying: Boolean = false,
    onClose: () -> Unit
) {
    // The page player had no teardown at all: closing the reader kept the recitation going with nothing on screen
    // to pause or stop it.
    // Leaving the reader stops the reader's stream, not whatever else is playing: the listen tab shares this engine.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { audio.stopOwned(MUSHAF_OWNER) } }
    val kv = remember { KvWorship(services.store) }
    val now = services.clock()
    var page by rememberSaveable { mutableStateOf(startPage.coerceIn(1, MushafIndex.TOTAL_PAGES)) }
    var mode by remember { mutableStateOf(ReaderMode.of(kv.get(MODE_KEY))) }
    var controls by rememberSaveable { mutableStateOf(true) }
    var bookmarks by remember { mutableStateOf(WirdResumeReader.readBookmarks(kv)) }
    var retry by rememberSaveable { mutableStateOf(0) }
    // «آيات الصفحة» shows the text instead of the sheet (Worship.jsx:931). Only offered when the page has text.
    var textMode by rememberSaveable { mutableStateOf(false) }
    val pal = palette(mode)

    fun turn(delta: Int) {
        val next = (page + delta).coerceIn(1, MushafIndex.TOTAL_PAGES)
        if (next == page) return
        page = next
        val surahNum = MushafIndex.surahForPage(next)
        WirdResumeReader.markWirdRead(kv, next, surahNum, WorshipData.SURAHS.getOrNull(surahNum - 1)?.name, now)
    }

    val surahNum = MushafIndex.surahForPage(page)
    val surahName = WorshipData.SURAHS.getOrNull(surahNum - 1)?.name ?: ""
    val juz = MushafIndex.juzForPage(page)
    val isBookmarked = bookmarks.contains(page)
    // The page is read from the device first; when it is not there the reader asks for it and reads again, so
    // a page opened from a bookmark fetches itself instead of sitting on an empty sheet (Worship.jsx:972).
    var epoch by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(page, retry) {
        ensurePage(page)
        epoch += 1
    }
    val image = remember(page, retry, epoch) { pages.page(page) }
    val pageText = remember(page, retry, epoch) { text.page(page) }
    // With no sheet on disk the text is the page, exactly as legacy falls back (Worship.jsx:972); the
    // toggle only exists when there is a sheet to go back to.
    val showText = MushafReaderView.showsText(pageText != null, image != null, textMode)
    var reciter by rememberSaveable { mutableStateOf(kv.get("rafeeq_reciter") ?: WorshipData.RECITERS.first().id) }
    // Worship.jsx:172 - "page" recites ayah by ayah, "surah" plays the whole surah of the current page.
    var playMode by rememberSaveable { mutableStateOf(kv.get("rafeeq_quran_play_mode") ?: "page") }
    var reciterMenu by rememberSaveable { mutableStateOf(false) }
    val queue = remember(page, reciter, pageText) { AyahQueue.of(pageText, reciter) }
    var playing by rememberSaveable { mutableStateOf(startPlaying) }
    // Set when the reciter changes mid-recitation: the queue is rebuilt for the new reciter first, then the
    // effect below restarts from the same ayah. Without it the pill showed the new name while the old voice played.
    var restartOnReciter by rememberSaveable { mutableStateOf(false) }
    var currentIdx by rememberSaveable { mutableStateOf(0) }
    var audioErr by rememberSaveable { mutableStateOf("") }
    // Set when the last ayah of a page ends: turn the page and start its first ayah (Worship.jsx:519-528).
    var pendingAuto by rememberSaveable { mutableStateOf(false) }
    var tafsirOpen by rememberSaveable { mutableStateOf(openTafsirOnStart) }
    var edition by rememberSaveable { mutableStateOf(kv.get("rafeeq_tafsir_ed") ?: WorshipData.TAFSIR_EDITIONS.first().id) }
    LaunchedEffect(page, edition, tafsirOpen) {
        if (tafsirOpen) {
            ensureTafsir(page, edition)
            epoch += 1
        }
    }
    val tafsirItems = remember(page, edition, tafsirOpen, epoch) { if (tafsirOpen) tafsir.items(page, edition) else emptyList() }

    /** The whole surah of this page, from the reciter chosen right now. */
    fun playSurahMode() {
        val base = WorshipData.RECITER_URLS[reciter]
        val url = if (base != null) "$base/${surahNum.toString().padStart(3, '0')}.mp3" else "${WorshipData.AUDIO_CDN}/$surahNum.mp3"
        val ok = audio.playOwned(listOf(url), MUSHAF_OWNER, onEnded = { playing = false }, onError = { audioErr = it; playing = false })
        playing = ok
        audioErr = if (ok) "" else AyahQueue.PLAY_FAILED
    }

    // One ayah at a time; when it ends the next one starts, and the last one on the page stops (the
    // page does not turn itself, which is what legacy's autoAdvance does and is a separate switch).
    fun playAt(idx: Int) {
        val a = queue.getOrNull(idx) ?: return
        currentIdx = idx
        // What the Home card resumes from (Worship.jsx:361-370): the page, the ayah and the reciter.
        WirdResumeReader.saveAudioResume(
            kv, eg.rafeeq.app.worship.AudioResume(page, a.n, a.surah, a.surahName, "page", reciter), now
        )
        val ok = audio.playOwned(
            a.urls,
            MUSHAF_OWNER,
            onEnded = {
                when (val end = AyahQueue.afterEnded(queue, idx, page, autoAdvance)) {
                    is AyahQueue.AyahEnd.Play -> playAt(end.idx)
                    // The page turns itself when the last ayah ends, and the new page's first ayah
                    // starts as soon as its text is there.
                    AyahQueue.AyahEnd.TurnPage -> {
                        turn(1)
                        pendingAuto = true
                    }
                    AyahQueue.AyahEnd.Stop -> playing = false
                }
            },
            onError = {
                audioErr = it
                playing = false
            }
        )
        if (ok) {
            playing = true
            audioErr = ""
        } else {
            playing = false
            audioErr = AyahQueue.PLAY_FAILED
        }
    }

    // The page turned itself: the new page's first ayah starts as soon as its queue is there, and
    // only while still playing, exactly legacy's effect (Worship.jsx:387-394).
    LaunchedEffect(queue, pendingAuto, playing) {
        if (pendingAuto && playing && queue.isNotEmpty()) {
            pendingAuto = false
            playAt(0)
        }
    }
    // The listen tab restarts on a reciter change (go(surah, rec)); the reader restarted nothing, so the old
    // reciter kept reciting under the new reciter's name. Keyed on the queue so the new URLs are already built.
    LaunchedEffect(restartOnReciter, queue) {
        if (!restartOnReciter) return@LaunchedEffect
        if (playMode == "page") {
            restartOnReciter = false
            if (queue.isNotEmpty()) playAt(currentIdx.coerceIn(0, queue.size - 1))
        } else {
            restartOnReciter = false
            playSurahMode()
        }
    }

    Box(Modifier.fillMaxSize().semantics { contentDescription = "قارئ المصحف" }.background(pal.bg)) {
        // The page area: a tap hides or shows the chrome, a horizontal drag turns the page
        // (Worship.jsx:948-957 - dx > 45 goes forward).
        Box(
            Modifier.fillMaxSize().pointerInput(page) {
                detectTapGestures { controls = !controls }
            }.pointerInput(page) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = { if (dx > 45f) turn(-1) else if (dx < -45f) turn(1) },
                    onHorizontalDrag = { _, delta -> dx += delta }
                )
            }
        ) {
            if (showText && pageText != null) {
                // A long press on a verse starts its recitation through the same player as the
                // strip (Worship.jsx:896-902); legacy also flips playMode to page, which the port
                // always is.
                AyahSheet(pageText, pal, page, playing, currentIdx, night = mode == ReaderMode.NIGHT, onAyahLongPress = { playAt(it) })
            } else if (image != null) {
                Box(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = if (controls) 56.dp else 8.dp)
                        .clip(RoundedCornerShape(16.dp)).border(1.dp, pal.frame, RoundedCornerShape(16.dp))
                        .background(pal.pageBg).padding(6.dp)
                ) {
                    val hapticImg = LocalHapticFeedback.current
                    Image(
                        bitmap = image,
                        contentDescription = "صفحة ${ltr("$page")} من مصحف المدينة",
                        contentScale = ContentScale.Fit,
                        // Legacy holds 460ms on the page image to replay the active ayah
                        // (Worship.jsx:970-973), so it only exists when the page has text. Watching
                        // on the Initial pass consumes nothing: taps still toggle the chrome and
                        // drags still turn the page.
                        modifier = Modifier.fillMaxSize().pointerInput(queue.isNotEmpty()) {
                            if (queue.isEmpty()) return@pointerInput
                            awaitEachGesture {
                                awaitFirstDown(pass = PointerEventPass.Initial)
                                val canceled: Boolean? = withTimeoutOrNull(460) {
                                    var cancel = false
                                    while (!cancel) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        when (event.type) {
                                            PointerEventType.Release -> cancel = true
                                            PointerEventType.Move -> cancel = true
                                            else -> {}
                                        }
                                    }
                                    true
                                }
                                if (canceled == null) {
                                    hapticImg.performHapticFeedback(HapticFeedbackType.LongPress)
                                    playAt(currentIdx)
                                }
                            }
                        }
                    )
                }
            } else if (MushafReaderView.showsNotDownloaded(pageText != null, image != null)) {
                NotDownloaded(pal) { retry += 1 }
            }
        }

        if (controls) {
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().background(pal.chrome.copy(alpha = 0.94f))
                    .border(1.dp, pal.frame).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "رجوع",
                    fontSize = RafeeqType.caption,
                    fontWeight = FontWeight.Bold,
                    color = pal.muted,
                    modifier = Modifier.clickable { onClose() }.padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Text(
                    "$surahName · ص ${ltr("$page")} · ج ${ltr("$juz")}",
                    fontSize = RafeeqType.caption,
                    fontWeight = FontWeight.ExtraBold,
                    color = pal.title,
                    textAlign = TextAlign.Center,
                    // Surah name, page and juz in the width left between two buttons: at 12sp that needs a
                    // second line rather than a lost character at 320dp.
                    maxLines = 2,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                Text(
                    "التفسير",
                    fontSize = RafeeqType.caption,
                    fontWeight = FontWeight.ExtraBold,
                    color = pal.accentText,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .border(1.dp, pal.accentText.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .clickable { tafsirOpen = true }.padding(horizontal = 8.dp, vertical = 3.dp)
                )
                Spacer(Modifier.width(6.dp))
                if (pageText != null && image != null) {
                    Text(
                        if (textMode) "صورة المصحف" else "آيات الصفحة",
                        fontSize = RafeeqType.caption,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (textMode) Color.White else pal.ink,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .background(if (textMode) pal.accent else Color.Transparent)
                            .border(1.dp, if (textMode) pal.accent else pal.frame, RoundedCornerShape(8.dp))
                            .clickable { textMode = !textMode }.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    mode.label,
                    fontSize = RafeeqType.caption,
                    fontWeight = FontWeight.Bold,
                    color = pal.ink,
                    modifier = Modifier.semantics { contentDescription = "وضع القراءة"; role = androidx.compose.ui.semantics.Role.Button }
                        .clip(RoundedCornerShape(8.dp)).border(1.dp, pal.frame, RoundedCornerShape(8.dp))
                        .clickable {
                            val next = mode.next()
                            mode = next
                            kv.set(MODE_KEY, next.key)
                        }.padding(horizontal = 8.dp, vertical = 3.dp)
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    painterResource(R.drawable.lucide_star),
                    contentDescription = "علامة مرجعية",
                    tint = if (isBookmarked) pal.gold else pal.ink,
                    modifier = Modifier.semantics { role = androidx.compose.ui.semantics.Role.Button }
                        .clip(RoundedCornerShape(8.dp)).border(1.dp, pal.frame, RoundedCornerShape(8.dp))
                        .clickable { bookmarks = WirdResumeReader.toggleBookmark(kv, page) }
                        .padding(horizontal = 7.dp, vertical = 1.dp).size(20.dp)
                )
            }
        }

        // The recitation strip (Worship.jsx:1044-1096): the ayah picker and play mode, previous / reciter /
        // next, and the one big play button.
        if (controls) {
            fun togglePlay() {
                if (playing) { audio.pause(); playing = false; return }
                if (playMode == "page" && queue.isNotEmpty()) playAt(currentIdx.coerceIn(0, queue.size - 1)) else playSurahMode()
            }
            @Composable
            fun Pill(label: String, modifier: Modifier = Modifier, wrap: Boolean = false, active: Boolean = false, onClick: () -> Unit) {
                Text(
                    label, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
                    color = if (active) Color.White else pal.ink, maxLines = if (wrap) 2 else 1, textAlign = TextAlign.Center,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = modifier.clip(RoundedCornerShape(8.dp))
                        .background(if (active) pal.accent else Color.Transparent)
                        .border(1.dp, if (active) pal.accent else pal.frame, RoundedCornerShape(8.dp))
                        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(pal.chrome.copy(alpha = 0.94f))
                    .border(1.dp, pal.frame).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (queue.isNotEmpty()) {
                    // Worship.jsx:1031-1047 - «تلاوة آية:» and one ﴿n﴾ chip per ayah, scrolling sideways.
                    // Main 10:38 - the select is gone, so the label carries the surah name it used to name.
                    val surahNow = (queue.getOrNull(currentIdx) ?: queue[0]).surahName
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("تلاوة آية: $surahNow", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.ink)
                        Spacer(Modifier.width(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                            items(queue.size, key = { queue[it].n }) { i ->
                                val a = queue[i]
                                val on = playing && playMode == "page" && i == currentIdx
                                Text(
                                    "﴿${ltr("${a.n}")}﴾",
                                    fontSize = RafeeqType.caption,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (on) Color.White else pal.ink,
                                    modifier = Modifier.clip(RoundedCornerShape(50))
                                        .background(if (on) pal.accent else Color.Transparent)
                                        .border(1.dp, if (on) pal.accent else pal.frame, RoundedCornerShape(50))
                                        .clickable { playMode = "page"; playAt(i) }
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // The chips above pick the ayah, so the sentence only shows while nothing plays.
                        if (!playing) {
                            Text(
                                "اختر آية من الصفحة للاستماع المباشر:",
                                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.accentText, maxLines = 2,
                                modifier = Modifier.weight(1f)
                            )
                        } else Spacer(Modifier.weight(1f))
                        // Main 10:38 - two labelled modes instead of one button that renamed itself.
                        Pill("تلاوة الصفحة", active = playMode == "page") {
                            playMode = "page"
                            kv.set("rafeeq_quran_play_mode", playMode)
                        }
                        // The label said «تلاوة آية» and the tap plays the whole surah's mp3 (playSurahMode). The
                        // ayah-by-ayah play is «تلاوة الصفحة» beside it and the chips above; this one names the surah.
                        Pill("تلاوة السورة", active = playMode != "page") {
                            playMode = "surah"
                            kv.set("rafeeq_quran_play_mode", playMode)
                        }
                    }
                }
                // The reciter has the row to itself so the name is never cut (the listen tab does the same).
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Pill(WorshipData.RECITERS.firstOrNull { it.id == reciter }?.name ?: "", Modifier.fillMaxWidth(), wrap = true) { reciterMenu = true }
                    androidx.compose.material3.DropdownMenu(expanded = reciterMenu, onDismissRequest = { reciterMenu = false }) {
                        WorshipData.RECITERS.forEach { r ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(r.name, fontSize = RafeeqType.body) },
                                onClick = {
                                    reciterMenu = false
                                    reciter = r.id
                                    kv.set("rafeeq_reciter", r.id)
                                    if (playing) restartOnReciter = true
                                }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Pill("السابقة", Modifier.weight(1f).alpha(if (page <= 1) 0.4f else 1f)) { turn(-1) }
                    Pill("التالية", Modifier.weight(1f).alpha(if (page >= MushafIndex.TOTAL_PAGES) 0.4f else 1f)) { turn(1) }
                }
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(pal.accent)
                        .clickable { togglePlay() }.padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (playing) "إيقاف التلاوة" else "استماع للتلاوة", fontSize = RafeeqType.body, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
                if (audioErr.isNotEmpty()) {
                    Text(audioErr, fontSize = RafeeqType.caption, color = pal.warning)
                }
            }
        }

        // The tafsir sheet (Worship.jsx:833-885): edition chips, then each ayah with its verse and its
        // commentary, then the source. Legacy opens it from the reader's top bar.
        if (tafsirOpen) {
            Box(
                Modifier.fillMaxSize().background(Color(0x8C000000)).clickable { tafsirOpen = false },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    Modifier.fillMaxWidth().fillMaxHeight(0.8f)
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .background(pal.panel)
                        .clickable(enabled = false) {}
                        .padding(14.dp)
                ) {
                    Text(
                        "تفسير آيات صفحة ${ltr("$page")} ($surahName)",
                        fontSize = RafeeqType.body,
                        fontWeight = FontWeight.ExtraBold,
                        color = pal.sheetTitle
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "اضغط على أي آية للاستماع لتلاوتها مباشرة بصوت القارئ المختار",
                        fontSize = RafeeqType.caption,
                        color = pal.mutedSoft
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WorshipData.TAFSIR_EDITIONS.forEach { ed ->
                            Text(
                                ed.name,
                                fontSize = RafeeqType.caption,
                                fontWeight = FontWeight.Bold,
                                color = if (edition == ed.id) Color.White else pal.ink,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                    .background(if (edition == ed.id) pal.accent else Color.Transparent)
                                    .border(1.dp, pal.frame, RoundedCornerShape(10.dp))
                                    .clickable {
                                        edition = ed.id
                                        kv.set("rafeeq_tafsir_ed", ed.id)
                                    }.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (tafsirItems.isEmpty()) {
                        Text(
                            "تعذر جلب التفسير حالياً — تأكد من الاتصال بالإنترنت لمرة واحدة ليتم حفظه تلقائياً.",
                            fontSize = RafeeqType.caption,
                            color = pal.mutedSoft
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            items(tafsirItems, key = { "${it.sura}:${it.n}" }) { item ->
                                Column(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                        .background(pal.panelAlt)
                                        .padding(10.dp)
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "${item.surahName} · آية ${ltr("${item.n}")}",
                                            fontSize = RafeeqType.caption,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = pal.accentText
                                        )
                                        Text(
                                            "استمع للآية",
                                            fontSize = RafeeqType.caption,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(pal.accent)
                                                .clickable {
                                                    val idx = queue.indexOfFirst { it.n == item.n && it.surah == item.sura }
                                                    if (idx >= 0) playAt(idx)
                                                }.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    if (item.uthmani.isNotEmpty()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(item.uthmani, fontSize = RafeeqType.title, lineHeight = 30.sp, color = pal.ink)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        item.tafsir,
                                        fontSize = RafeeqType.caption,
                                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                        color = pal.bodyMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val MODE_KEY = "rafeeq_mushaf_mode"

/**
 * The page's ayahs as one text run plus each ayah's character range in it, so a long press can be
 * mapped back to its ayah. Legacy gives every ayah its own span (Worship.jsx:1000-1015); this
 * Compose version has no inline content in a text run, so the port keeps one run - byte-identical
 * to the plain joined string - and maps offsets instead.
 */
internal fun ayahSheetText(page: MushafPage): Pair<String, List<IntRange>> {
    val sb = StringBuilder()
    val ranges = ArrayList<IntRange>(page.ayahs.size)
    page.ayahs.forEachIndexed { i, a ->
        if (i > 0) sb.append(' ')
        val start = sb.length
        sb.append(a.text).append(" ﴿").append(ltr("${a.n}")).append("﴾")
        ranges.add(start until sb.length)
    }
    return sb.toString() to ranges
}

/** The ayah whose range holds [offset], or null when the press lands between ayahs. */
internal fun ayahAt(ranges: List<IntRange>, offset: Int): Int? =
    ranges.indexOfFirst { offset in it }.takeIf { it >= 0 }

/**
 * The page as text (Worship.jsx:993-1015): a header naming the surah with the long-press hint and
 * the page number, then the ayahs run together with the ayah number in a ring after each one. The
 * reader draws this when the sheet is not on disk or when «آيات الصفحة» is on. A long press on an
 * ayah starts its recitation (Worship.jsx:896-902), and the ayah being recited is highlighted
 * (Worship.jsx:1010).
 */
@Composable
private fun AyahSheet(
    page1: MushafPage,
    pal: ReaderPalette,
    page: Int,
    playing: Boolean,
    currentIdx: Int,
    night: Boolean,
    onAyahLongPress: (Int) -> Unit
) {
    val (body, ranges) = remember(page1) { ayahSheetText(page1) }
    // Legacy paints the recited ayah bg-brand/20 text-brand font-bold, in every mode. Brand ink on the
    // brand wash measures day 3.83, sepia 3.56, night 2.63 against the page, and this is the one screen
    // people read long passages on, so all three modes keep the green wash as their character and take
    // the palette ink: day 12.99, sepia 11.23, night 10.4 to 1.
    val annotated = remember(body, playing, currentIdx, night) {
        buildAnnotatedString {
            append(body)
            if (playing && currentIdx in ranges.indices) {
                addStyle(
                    SpanStyle(
                        background = pal.accent.copy(alpha = if (night) 0.30f else 0.2f),
                        color = pal.ink,
                        fontWeight = FontWeight.Bold
                    ),
                    ranges[currentIdx].first, ranges[currentIdx].last + 1
                )
            }
        }
    }
    val haptic = LocalHapticFeedback.current
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    Box(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 56.dp), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .border(2.dp, pal.frame, RoundedCornerShape(16.dp)).background(pal.pageBg)
                .padding(14.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, pal.frame, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${page1.surahName} (اضغط مطولاً على أي آية لتشغيل تلاوتها)",
                    fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.ink
                )
                Text("ص ${ltr("$page")}", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.ink)
            }
            Spacer(Modifier.height(10.dp))
            // Legacy draws each ayah number in a small ring after the verse, as inline content. This
            // Compose version has no inline content in a text run, so the port uses the mushaf's own
            // ayah marker around the number instead. Reported, not hidden.
            Text(
                annotated,
                fontSize = RafeeqType.heading,
                lineHeight = 40.sp,
                color = pal.ink,
                onTextLayout = { layoutResult = it },
                modifier = Modifier.pointerInput(ranges) {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                        // Legacy startLongPressAyah (Worship.jsx:896-907): a 460ms timer from
                        // touch-down, canceled by touch-up or a move. Watching on the Initial pass
                        // consumes nothing, so a tap still toggles the chrome and a drag still
                        // turns the page.
                        val canceled: Boolean? = withTimeoutOrNull(460) {
                            var cancel = false
                            while (!cancel) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                when (event.type) {
                                    PointerEventType.Release -> cancel = true
                                    PointerEventType.Move -> {
                                        val pos = event.changes.first().position
                                        val dx = pos.x - down.position.x
                                        val dy = pos.y - down.position.y
                                        val slop = viewConfiguration.touchSlop
                                        if (dx * dx + dy * dy > slop * slop) cancel = true
                                    }
                                    else -> {}
                                }
                            }
                            true
                        }
                        if (canceled == null) {
                            val idx = layoutResult?.getOffsetForPosition(down.position)
                                ?.let { ayahAt(ranges, it) }
                            if (idx != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onAyahLongPress(idx)
                            }
                        }
                    }
                }
            )
        }
    }
}

/** What the reader says when the page is not on the device (Worship.jsx:1013-1021). */
@Composable
private fun NotDownloaded(pal: ReaderPalette, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, pal.frame, RoundedCornerShape(16.dp))
                .background(pal.pageBg).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("تعذر تحميل الصفحة بدون إنترنت", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = pal.ink, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                "تأكد من الاتصال بالإنترنت أو نزّل الصفحات من قائمة المصحف.",
                fontSize = RafeeqType.caption,
                color = pal.hint,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "إعادة المحاولة",
                fontSize = RafeeqType.caption,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(pal.accent)
                    .clickable { onRetry() }.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}
