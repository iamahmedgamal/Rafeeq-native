@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.mushaf


import eg.rafeeq.app.ui.fusion.FusionTokens
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.Animatable
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import android.util.LruCache
import eg.rafeeq.app.ui.kit.RafeeqMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * Opaque reader colours per mode (the legacy reader palette). The reader
 * is mounted as an overlay ABOVE the worship tab, so it must paint its
 * own background and set its own content colour: without them the tab
 * underneath (resume card, surah list) showed through every transparent
 * area — letterbox, ayah rows, control strip — and its text sat inside
 * the page's text («النصوص داخلة في بعض», Ahmed on Al-Fatiha / «كمّل من
 * هنا»). Night is the default mode, so the chrome ink is light there.
 */
internal data class ReaderColors(
    val bg: Color, val ink: Color, val accentText: Color,
    /**
     * The star when the page is marked. Per mode, measured (Claude's review, item 14): the app's brass #C9A227 on the
     * day paper #FFFDF7 is 2.38:1 - a gold that is beautiful at night and nearly invisible on paper. The paper modes
     * take a deeper gold that clears AA on their own ground, and night keeps the brass as it was, where it is 7.18:1.
     */
    val brass: Color = Color(0xFFC9A227)
)

/** How far the reader magnifies: 4x is enough to read a footnote-sized tashkeel without losing the page. */
private const val MAX_ZOOM = 4f

/** The independent reader mode owns its control colors, even if the app theme differs. */
@Composable
private fun ReaderColors.primaryButtonColors() = ButtonDefaults.buttonColors(
    containerColor = accentText,
    contentColor = if (eg.rafeeq.app.ui.theme.contrastRatio(accentText, Color.White) >= 4.5f) Color.White else Color(0xFF091D20),
)

internal fun readerColors(mode: MushafSettings.ReaderMode): ReaderColors = when (mode) {
    // Star #7A5C0C: 6.14:1 on the day paper (brass #C9A227 was 2.38:1). Accent #0E7C66 is 5.04:1 here, unchanged.
    MushafSettings.ReaderMode.DAY ->
        ReaderColors(Color(0xFFFFFDF7), Color(0xFF1A1A1A), Color(0xFF0E7C66), Color(0xFF7A5C0C))
    // Sepia needed both: the same deeper star (5.20:1 on #F5E9D3) and a darker accent - #0E7C66 was 4.27:1 on this
    // ground, under AA, and #0B6B58 is 5.36:1 (Claude's review, item 14).
    MushafSettings.ReaderMode.SEPIA ->
        ReaderColors(Color(0xFFF5E9D3), Color(0xFF2B1E12), Color(0xFF0B6B58), Color(0xFF7A5C0C))
    MushafSettings.ReaderMode.NIGHT ->
        // #091D20 = the app dark surface and the night page ground after
        // MushafSettings' floor lift (Ahmed, 2026-12-17) — never pure black.
        // Night keeps the app's brass: #C9A227 is 7.18:1 on this ground, and the gold is the point of it there.
        ReaderColors(Color(0xFF091D20), Color(0xFFE8F0EE), Color(0xFF9BE8C9), Color(0xFFC9A227))
}

/**
 * Compose reader screen for the Mushaf.
 *
 * ARTIST'S-EYE NOTES (Ahmed, 2026-12-09 19:40 EET — world-class standard,
 * zero mistakes, tidy and organised; the app may be handed to someone or
 * entered in a competition):
 *  - ONE page, ONE job. The screen shows the page, a slim top bar (surah ·
 *    page · juz), and one control strip. Nothing else competes with the
 *    text. No source line, no attribution, no footer clutter — the Sources
 *    rule puts all of that in the Profile «مصادر المعلومات» tab only.
 *  - The page is never stretched or cropped: ContentScale.Fit, the page
 *    keeps its printed margins and frame (a PNG page is shown exactly as
 *    printed; an SVG page is rendered by the app's SVG renderer —
 *    [SvgPageImage], which draws the parsed paths on a Canvas — never a
 *    WebView, 100% native bar).
 *  - Controls are large enough to hit without looking, labels are full
 *    words, and the play/stop state is one button whose label always says
 *    what pressing it will DO ("إيقاف التلاوة" while playing, "استماع
 *    للتلاوة" while idle) — never a bare icon the user must decode.
 *  - Brightness is a labelled slider, 50–100 step 5, with the % shown.
 *    It dims/restores the page inside the chosen mode; it never changes
 *    the mode by itself. The SVG path honours it through the same
 *    page colour matrix as the PNG path (see [SvgPageImage]).
 *  - The ayah list under the page is the no-DB path: every ayah is a row,
 *    and the playing ayah is visibly marked. When the ayahinfo DB exists,
 *    the page image itself gains gestures (see below); the list stays as
 *    the precise, accessible alternative. (The page DOES draw the boxes
 *    now: [MushafReader.highlightsForPage] feeds the selection overlay,
 *    and the ayah being recited joins it on feat/mushaf-ayah-highlight.
 *    The line that said no overlay existed was true until 29 Dec 2026 and
 *    was still here after it stopped being true.)
 *  - Tafsir lives in a bottom sheet, ported from Worship.jsx: one card
 *    per ayah (surah · آية n, Uthmani text, tafsir text, "استمع للآية"),
 *    edition switcher (الميسر / الجلالين), prev/next-page buttons.
 *    No source line in the sheet — sources live only in the Profile
 *    «مصادر المعلومات» tab, which already lists both tafsir editions.
 *
 * GESTURES — copied from the Quran reference app (Quran-3650 v3.6.5,
 * com.quran.labs.androidquran; verified in the APK bytecode AND the
 * public v3.6.5 source, quran/quran_android tag v3.6.5, 2026-12-10):
 *  - The Quran app's page layout (QuranImagePageLayout.PageGestureDetector)
 *    reports SINGLE_TAP / LONG_PRESS / DOUBLE_TAP, and
 *    AyahTrackerPresenter.handleTouchEvent dispatches them:
 *      DOUBLE_TAP -> clear the ayah selection, nothing else.
 *      LONG_PRESS -> select the ayah under the finger; if a selection
 *        already exists, EXTEND it to a range (anchor = selection start,
 *        hit = new end).
 *      SINGLE_TAP with a selection -> MOVE the selection to the tapped
 *        ayah (a miss does nothing, the selection stays).
 *      SINGLE_TAP during an active recitation session (no selection) ->
 *        SEEK the recitation to the tapped ayah.
 *      SINGLE_TAP otherwise -> toggle the toolbars (top bar + bottom
 *        audio bar show/hide).
 *    Long-press does NOT play directly, and tap does NOT show tafsir —
 *    the long-press SELECTS and shows the AyahToolBar menu (ayah_menu.xml:
 *    bookmark, tag, share/copy, translation/tafsir, play from here,
 *    recite from here); "Play from Here" is one menu action. The app's
 *    own help text says the same: "press and hold on any ayah to get a
 *    menu where you can choose to bookmark, tag, share or copy that ayah
 *    to the clipboard, see the translation, or listen to its recitation."
 *  - This screen copies that mapping, adapted to what the native reader
 *    has:
 *      Tap on the PNG page image: selection active -> move it to the hit
 *        (miss = no-op); else playing -> seek to the hit (miss = no-op);
 *        else -> toggle the chrome (top bar + ayah list + control strip
 *        hide/show; the page grows to fill the screen). A tap in the
 *        letterbox margin still toggles the chrome — in the Quran app
 *        the whole screen is the page, so any tap toggles.
 *        (2026-12-21: the handler sits on the whole page AREA, not on
 *        the image — Ahmed, «لما ادوس في اي حتة في الشاشة يظهر الزراير
 *        او يخفيها». Page 1 is top-aligned, so before this the empty
 *        lower half of the screen had no tap handler at all.)
 *      Long-press on the PNG page image: hit -> select that ayah, or
 *        extend the existing selection to a range (anchor = current
 *        selection start, hit = new end); miss = no-op. The selection
 *        shows an actions row (استمع من هنا / تفسير / مشاركة / نسخ /
 *        إلغاء التحديد) — the Quran app's menu actions the native app
 *        can actually do. Bookmark/Tag are NOT faked: the native Mushaf
 *        module has no bookmark/tag store, so those two menu items are
 *        omitted, not stubbed. "Recite from here" is likewise omitted
 *        (the Quran app itself hides it unless recitation mode is on).
 *      Double-tap on the PNG page image: clear the selection.
 *      Long-press on an ayah row in the list: select that ayah (the list
 *        has no page coordinates, so no range extension from rows — a
 *        second long-press on another row re-anchors the selection).
 *        Tap on a row still opens the tafsir sheet at that ayah — the
 *        native equivalent of the menu's Translation/Tafseer action.
 *      The selection is cleared on a page turn (keyed on state.page).
 *  - Dragging (added 2026-12-19, reworked 2026-12-21): the page follows the finger, and the turn
 *    is decided on release from the distance travelled as a share of the screen width
 *    ([pageTurnFor]), not a fixed dp. The incoming page slides in from the edge the drag was
 *    heading for. The decode that used to run on the composition thread now runs off it and is
 *    cached ([rememberPageBitmap]), and the page on screen stays there while the next one
 *    decodes — that stall plus the spinner was the «تعليق» Ahmed felt while swiping.
 *    Differences from the Quran app, honestly noted: the native reader
 *    auto-fetches the ayahinfo DB from the archive, so there is no
 *    "download required files" dialog when the coordinates are missing —
 *    without the DB the hit-test returns null and the list + explicit
 *    play button stay the path. The selected ayah(s) are marked in the
 *    list (◆) and, when the ayahinfo boxes are available, on the page
 *    itself — the same [MushafReader.highlightsForPage] boxes the tap
 *    hit-test reads, drawn inside the page's own graphicsLayer so a pinch
 *    moves them with the paper.
 *  - SVG path: still no page-image gesture (PNG only) — the ink-box
 *    frame is computed inside SvgPageImage and never exposed, and the
 *    SVG viewBox-to-PNG-pixel alignment with the ayahinfo DB is
 *    unverified. SVG users keep the ayah list (long-press a row to
 *    select, then the actions row).
 *  - No-autoplay is unchanged: opening the reader never starts sound;
 *    sound starts only from the actions row («استمع من هنا»), the
 *    tafsir sheet («استمع للآية»), the control strip buttons, or a
 *    tap-to-seek while already playing.
 */
/**
 * Keeps a magnified page over its own paper: at [zoom] the bitmap is wider and taller than the visible area by
 * `(zoom - 1) * size`, so half of that is how far the page may move on each axis before an edge shows through.
 * A zero-sized area (before the first layout) clamps to nothing rather than to a guess.
 */
private fun clampZoomPan(offset: Offset, zoom: Float, area: IntSize): Offset {
    if (area.width <= 0 || area.height <= 0) return Offset.Zero
    val maxX = (zoom - 1f) * area.width / 2f
    val maxY = (zoom - 1f) * area.height / 2f
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MushafReaderScreen(
    reader: MushafReader,
    settings: MushafSettings,
    state: MushafReader.ReaderState,
    modifier: Modifier = Modifier,
    /** Null until the host wires a [MushafTafsirRepository]; the tafsir button hides then. */
    tafsir: MushafTafsirRepository? = null,
    /** Visible way out («رجوع» in the top bar); Back alone left users stranded in the overlay. */
    onClose: (() -> Unit)? = null,
    /** Explicit retry for the ayah-coordinate DB when it is not on disk yet (offline first open). */
    onRetryAyahinfo: (() -> Unit)? = null,
    /**
     * How much of the ayah-coordinate DB has arrived, 0..1, or null when nothing is downloading (main, 25 Dec).
     * The DB is ~2.2 MB fetched in the background after the page opens; this is the line that says so, instead of
     * a sentence with no number and a toast at the end.
     */
    ayahinfoProgress: Float? = null
) {

    // Read once for the page-turn direction: an Arabic book turns the other way from an English one.
    val rtlLayout = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val context = LocalContext.current
    // The reader shows an incomplete pack's own progress; the flow is the section's, so both read one truth.
    val packState by eg.rafeeq.app.mushaf.MushafPackDownloader.state.collectAsState()
    // A press that cannot start sound says why (Claude's review, item 3): playAyahAt now returns whether it
    // started, and a silent no-op on a live button is the same defect as the silent «استماع» it came from.
    // The recitation that could not continue into the next page says so once (Claude's review, item 11): the
    // autoplay path ends in silence, and the press-to-play paths already report at the press.
    var seenPlayFailure by remember { mutableStateOf(0) }
    LaunchedEffect(state.playFailureToken) {
        if (state.playFailureToken != seenPlayFailure) {
            seenPlayFailure = state.playFailureToken
            Toast.makeText(
                context,
                WorshipChrome.tr("التلاوة وقفت — مفيش صوت للصفحة اللي بعدها عند القارئ اللي مختاره."),
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    val sayIfNoSound: (Boolean) -> Unit = { started ->
        if (!started) Toast.makeText(
            context,
            WorshipChrome.tr("مش قادرين نشغّل التلاوة — القارئ اللي مختاره مالوش ملفات صوت للآية دي، أو مفيش نت."),
            Toast.LENGTH_LONG,
        ).show()
    }
    var brightness by remember(state.page) {
        mutableStateOf(settings.brightness.toFloat())
    }
    // Bookmarks (2026-12-15): the native reader had no bookmark store, so the action was missing
    // from the UI entirely. It now writes the same key the mushaf home reads
    // (rafeeq_mushaf_bookmarks, through WirdResumeReader), so a marked page shows up as a
    // «صفحة N» chip on that home screen.
    val bookmarkStore = remember(settings) {
        object : eg.rafeeq.app.worship.WorshipStore {
            override fun get(key: String): String? = settings.keyValue.get(key)
            override fun set(key: String, value: String) { settings.keyValue.set(key, value) }
            override fun remove(key: String) { settings.keyValue.remove(key) }
        }
    }
    var brightnessOpen by rememberSaveable { mutableStateOf(false) }
    var moreControlsOpen by rememberSaveable { mutableStateOf(false) }
    var markedPages by remember {
        mutableStateOf(eg.rafeeq.app.worship.WirdResumeReader.readBookmarks(bookmarkStore))
    }
    // The image's actual layout coordinates are captured below for hit-testing.
    var tafsirOpen by rememberSaveable { mutableStateOf(false) }
    var tafsirTargetIndex by rememberSaveable { mutableStateOf(0) }
    // Pinch-zoom and drag (Ahmed, 22 Dec, through main): the printed sheet is 1:1.618 and the phone is 1:2.16, so
    // filling the width can never fill the height, and cropping 25% of the width to fill it would cut the frame and
    // risk a verse. The person gets the choice instead: pinch to magnify up to 4x and drag to move the page. At 1x
    // a horizontal drag still turns the page, so nothing about the old gesture changes until someone zooms.
    var zoom by remember(state.page) { mutableStateOf(1f) }
    var zoomPan by remember(state.page) { mutableStateOf(Offset.Zero) }

    // Ayah selection (Quran app: AyahSelection.Ayah / AyahRange), as list
    // indices into state.meta.ayahs. Null = no selection. Keyed on the
    // page: a page turn clears it, so a stale range can never point at
    // another page's ayahs.
    var selection by remember(state.page) { mutableStateOf<IntRange?>(null) }
    // Chrome = top bar + ayah list + control strip. The Quran app's tap
    // toggles its toolbars; here the page grows to fill the screen when
    // the chrome hides. The selection actions row is NOT chrome — it
    // stays visible while a selection exists, so a long-press selection
    // is always actionable.
    // Hidden by default, which is what Ahmed asked for on 19 Dec: «جارِ تحميل الصفحة…» came with the control strip
    // already on screen, so the page arrived under buttons nobody had asked for. A tap brings the chrome in, and it
    // stays only where there is something to act on: a page that failed or has nothing on disk keeps its buttons
    // visible, because those buttons are the way out.
    var chromeVisible by rememberSaveable { mutableStateOf(false) }
    var focusMode by remember { mutableStateOf(FocusModeState.parse(context.getSharedPreferences("rfq_mushaf_focus", android.content.Context.MODE_PRIVATE).getString(FocusModeState.KEY, null))) }
    fun setFocusMode(enabled: Boolean) {
        focusMode = enabled
        context.getSharedPreferences("rfq_mushaf_focus", android.content.Context.MODE_PRIVATE)
            .edit().putString(FocusModeState.KEY, FocusModeState.encode(enabled)).apply()
        if (enabled) chromeVisible = false
    }
    val effectiveChromeVisible = chromeVisible ||
        state.pageState == MushafReader.PageState.ERROR ||
        state.pageState == MushafReader.PageState.OFFLINE_EMPTY
    // ---- Turning the page by hand (Ahmed, 21 Dec: «السحب لو هقلب الصفحة حاسس ان فيه تعليق») ----
    // Three separate stalls made a swipe feel stuck, all of them in this file:
    //   1. the page bitmap was decoded on the composition thread (BitmapFactory.decodeFile inside
    //      remember) — see [rememberPageBitmap], which now decodes off the main thread and caches;
    //   2. the turn replaced the page with «جارٍ تحميل الصفحة…» for a moment, so the page blinked;
    //   3. the page never moved under the finger: the old detector only read the total distance on
    //      release, so nothing happened until the page had already changed.
    // The page now follows the finger, and the incoming page slides in from the edge the drag was
    // heading for.
    // Page-turn motion through the kit spec (21 Dec): the three raw tweens ignored reduced motion.
    val pageMotion = RafeeqMotion.spec<Float>(RafeeqMotion.FAST)
    val pageDrag = remember(state.page) { Animatable(0f) }
    val dragScope = rememberCoroutineScope()
    // Where the incoming page starts from, in px, set by the drag that turns it. 0 = paint in place
    // (opening the reader never animates).
    var entryShift by remember { mutableStateOf(0f) }
    // The page area's own size in px: both the drag threshold and the slide distance are fractions
    // of the screen, not fixed dp (see [pageTurnFor]).
    var pageAreaSize by remember { mutableStateOf(IntSize.Zero) }
    // Where the page image actually sits inside the page area. The tap handler is on the whole area
    // now, and page 1 is top-aligned instead of filling it, so the ayah hit-test needs this offset.
    var pageAreaCoordinates by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    var pageImageCoordinates by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    // A turned page slides in from the edge the drag was heading for, then settles. entryShift is
    // 0 on the first paint, so opening the reader animates nothing.
    LaunchedEffect(state.page) {
        if (entryShift != 0f) {
            pageDrag.snapTo(entryShift)
            entryShift = 0f
            pageDrag.animateTo(0f, pageMotion)
        } else {
            pageDrag.snapTo(0f)
        }
    }
    // The ayah list duplicates the printed page underneath it; shown by
    // default it stole ~176dp from the page and shrank it to a thumbnail
    // at the top of a dark void (Ahmed's video). It is opt-in now via the
    // «نص الآيات» under «المزيد» — the accessible path and
    // the no-DB selection path stay one tap away, the page gets the height.
    var ayahsVisible by rememberSaveable { mutableStateOf(false) }
    var chooseAyahFallback by remember(state.page) { mutableStateOf(false) }
    // Reading mode is live state, not a dead setting: the top-bar button
    // cycles نهاري/ورقي/ليلي and persists through settings (the old reader
    // had this button; the new screen dropped it, so the night default
    // could never be changed from inside the reader).
    // Follows the app's theme until the person picks a mode themselves (main, 29 Dec 2026): the app was light and
    // the reader opened dark, so the night page read as a setting the app had forced rather than a choice.
    val appIsDark = eg.rafeeq.app.ui.theme.LocalIsDark.current
    var mode by remember { mutableStateOf(settings.modeFollowingAppTheme(appIsDark)) }
    // Night background = the page's own transformed white, so the sheet
    // edge never shows as an empty frame around the enlarged page in dark
    // mode (Ahmed, 2026-12-17). Recomputed with brightness, like the page.
    val colors = readerColors(mode).let { base ->
        if (mode == MushafSettings.ReaderMode.NIGHT) base.copy(
            bg = transformArgbWithMatrix(
                settings.pageColorMatrix(brightnessOverride = brightness.toInt()).array,
                0xFFFFFFFF.toInt()
            )
        ) else base
    }
    // Disabled outlined buttons (page 1's «الصفحة السابقة») keep a readable
    // label: the Material default disabled content colour is near-invisible
    // on the night page (dark on dark in Ahmed's video).
    val outlinedColors = ButtonDefaults.outlinedButtonColors(
        contentColor = colors.accentText,
        disabledContentColor = colors.ink.copy(alpha = 0.38f)
    )
    val ayahs = state.meta?.ayahs.orEmpty()
    // Ahmed: Mushaf is literal full-screen — system bars hidden while the
    // reader is composed, restored on leave. The page Box below takes no
    // insets padding at all, so the page image fills the physical screen
    // and nothing is eaten at the edges; only the chrome rows pad for the
    // bars (zero while hidden, correct if a swipe reveals them).
    eg.rafeeq.app.ui.ImmersiveSystemBars(background = colors.bg)
    // The shell paints this behind the reader, so any strip the reader's own surface does not reach is the page
    // colour instead of whatever the shell had there. Published while composed, cleared on the way out.
    androidx.compose.runtime.DisposableEffect(colors.bg) {
        eg.rafeeq.app.mushaf.MushafReaderVisibility.setGround(colors.bg)
        onDispose { eg.rafeeq.app.mushaf.MushafReaderVisibility.setGround(null) }
    }
    // Opaque surface over the worship tab (see ReaderColors): nothing
    // underneath may show through, in any mode, chrome shown or hidden.
    androidx.compose.material3.Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.bg,
        contentColor = colors.ink
    ) {
    // The top inset is the UNION of the status bar and the cutout, applied once at the root (main, 22 Dec).
    // Summing them was the bug: with the bars hidden statusBars is zero so nothing showed, but the moment a person
    // pulls the bars down to read the clock - an ordinary thing to do mid-page - both became non-zero and the header
    // dropped by their sum, about 24-30dp, and the page jumped. union takes the larger edge, never the total.
    Column(modifier = Modifier.fillMaxSize().background(colors.bg)
        .windowInsetsPadding(
            WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top),
        )) {
        // Top bar: where am I. One line, no clutter. Hidden with the
        // chrome (tap the page to bring it back).
        if (effectiveChromeVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // The page image's own cartouche (سورة · صفحة · جزء) sits under this bar, and
                    // the two texts collided. An opaque bar separates them (2026-12-15).
                    .background(colors.bg)
                    // No statusBarsPadding here: the root already carries the union, and applying it twice is the
                    // sum this change removes.
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onClose != null) {
                    // 40dp bordered chip with a clear chevron: a bare text
                    // label read as a caption, not a button (2026-12-18).
                    Row(
                        modifier = Modifier.heightIn(min = 48.dp)
                            .border(1.dp, colors.accentText.copy(alpha = 0.55f), RoundedCornerShape(RafeeqRadius.control))
                            .combinedClickable(onClick = onClose)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painterResource(
                                if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl)
                                    eg.rafeeq.app.R.drawable.rf_chevron_right
                                else eg.rafeeq.app.R.drawable.rf_chevron_left
                            ),
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(WorshipChrome.tr("رجوع"), color = colors.accentText, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                    }
                }
                // The printed cartouche can sit under this opaque bar, so the
                // current page number stays visible in the chrome itself.
                Text(
                    WorshipChrome.tr("صفحة {page} من المصحف", mapOf("page" to state.page)),
                    modifier = Modifier.weight(1f),
                    fontSize = RafeeqType.body,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Row(
                    modifier = Modifier.heightIn(min = 48.dp)
                        .border(1.dp, colors.accentText.copy(alpha = 0.55f), RoundedCornerShape(RafeeqRadius.control))
                        .combinedClickable(onClick = {
                        val next = when (mode) {
                            MushafSettings.ReaderMode.DAY -> MushafSettings.ReaderMode.SEPIA
                            MushafSettings.ReaderMode.SEPIA -> MushafSettings.ReaderMode.NIGHT
                            MushafSettings.ReaderMode.NIGHT -> MushafSettings.ReaderMode.DAY
                        }
                        mode = next
                        settings.mode = next
                        })
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painterResource(
                            when (mode) {
                                MushafSettings.ReaderMode.DAY -> eg.rafeeq.app.R.drawable.rf_prayer_sun
                                MushafSettings.ReaderMode.SEPIA -> eg.rafeeq.app.R.drawable.rf_prayer_book_open
                                MushafSettings.ReaderMode.NIGHT -> eg.rafeeq.app.R.drawable.rf_prayer_moon
                            }
                        ),
                        contentDescription = null,
                        tint = colors.accentText,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        when (mode) {
                            MushafSettings.ReaderMode.DAY -> WorshipChrome.tr("نهاري")
                            MushafSettings.ReaderMode.SEPIA -> WorshipChrome.tr("ورقي")
                            MushafSettings.ReaderMode.NIGHT -> WorshipChrome.tr("ليلي")
                        },
                        color = colors.accentText,
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    )
                }
            }
        }

        // Muse, 2026-12-19: the night bar is #091D20 on a page ground that is also #091D20, so it read as a dead
        // dark band rather than a surface. The app already separates one surface from another with a
        // HorizontalDivider, so the bar gets that and nothing else changes inside it (رجوع · الصفحة · الوضع).
        if (effectiveChromeVisible) {
            HorizontalDivider(color = colors.ink.copy(alpha = 0.14f))
        }

        // Muse, 16 Dec: without the coordinate DB, long-press selection cannot work — and it
        // must say so instead of staying silent. One line under the chrome, with the retry that
        // fetches the ~2.2 MB DB once; the ayah list below stays the selection path meanwhile.
        // The download's own line, above the banner and inside the chrome: a thin bar with the percentage, not a
        // modal and not a spinner that says nothing. It disappears the moment the bytes land or the attempts run out,
        // and the banner below stays the manual path (main, 25 Dec).
        if (effectiveChromeVisible && ayahinfoProgress != null) {
            Column(Modifier.fillMaxWidth().background(colors.bg).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(
                    WorshipChrome.tr("بنزّل بيانات الآيات عشان التحديد يشتغل — {pct}%"),
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = colors.ink.copy(alpha = 0.8f),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(RafeeqRadius.bar))
                        .background(colors.ink.copy(alpha = 0.15f))
                ) {
                    Box(
                        Modifier.fillMaxHeight()
                            .fillMaxWidth(ayahinfoProgress.coerceIn(0f, 1f))
                            .background(colors.accentText)
                    )
                }
            }
        }

        if (effectiveChromeVisible && !state.highlightsAvailable && state.pageState == MushafReader.PageState.READY) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bg)
                    .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    WorshipChrome.tr("تحديد الآيات بالضغطة المطوّلة محتاج بيانات الآيات مرة واحدة من الإنترنت."),
                    modifier = Modifier.weight(1f),
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption)
                )
                if (onRetryAyahinfo != null) {
                    // Muse, 2026-12-19: «نزّلها» read as a lost word, not a button — a TextButton draws no
                    // edge, so the only action in the banner looked like part of the sentence. It is now the
                    // same bordered chip the top bar uses (48dp tall, 13dp radius, icon + word), so the one
                    // thing you can press in this banner looks pressable.
                    OutlinedButton(
                        onClick = onRetryAyahinfo,
                        colors = outlinedColors,
                        shape = RoundedCornerShape(FusionTokens.actionRadius),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            painterResource(eg.rafeeq.app.R.drawable.rf_prayer_download),
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(WorshipChrome.tr("نزّلها"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                    }
                }
            }
        }

        // One decode per page, on a worker thread and cached (see [rememberPageBitmap]). Decoding
        // inside the composition froze the reader for the length of a decode on every turn — and
        // again on every mode switch, because the old remember was keyed on the mode even though
        // the mode is only a colour filter applied at draw time.
        var decodeRetry by remember(state.page) { mutableStateOf(0) }
        val decodedPage = rememberPageBitmap(
            file = state.pageFile.takeIf {
                state.pageState == MushafReader.PageState.READY && state.format == MushafPageFormat.PNG
            },
            // Every page, not only the opener (main, 24 Dec): the sheet's blank margins differ from page to
            // page, so the trim is measured per page and cached with it, never copied from another page.
            trim = true,
            page = state.page,
            retry = decodeRetry,
        )
        val pageBitmap = decodedPage.value
        // The last page actually painted. A turn keeps it on screen while the next page decodes,
        // so a turn never blinks through a spinner.
        var lastPage by remember { mutableStateOf<PageBitmap?>(null) }
        // Written after composition, never during it: assigning state while composing is the one
        // way to make a reader spin on its own frames.
        SideEffect { if (pageBitmap != null) lastPage = pageBitmap }
        val painted = decodedPage.visibleWhilePending(lastPage)
        // The page's ayah boxes, read off the UI thread once per page (Claude's review, item 6). The query is a
        // SQLite GROUP BY over the glyphs; running it inside composition would hitch the page turn it belongs to.
        val highlightsWithPage by androidx.compose.runtime.produceState(
            initialValue = 0 to emptyList<MushafAyahinfo.AyahHighlight>(),
            state.page, state.highlightsAvailable,
        ) {
            val requestedPage = state.page
            val boxes = if (state.highlightsAvailable) {
                withContext(Dispatchers.IO) { reader.highlightsForPage(requestedPage) }
            } else emptyList()
            value = requestedPage to boxes
        }
        val pageHighlights = if (state.highlightsAvailable && highlightsWithPage.first == state.page) {
            highlightsWithPage.second
        } else emptyList()
        // Warm the two pages the finger can reach. The reader already warms the next page's FILE;
        // the decode is what costs a frame, so it happens here, off the main thread, before the
        // drag lands.
        LaunchedEffect(state.page, state.pageState) {
            if (state.pageState != MushafReader.PageState.READY) return@LaunchedEffect
            withContext(Dispatchers.IO) {
                for (p in intArrayOf(state.page + 1, state.page - 1)) {
                    if (p < 1 || p > MushafConfig.TOTAL_PAGES) continue
                    val cached = reader.cachedPageFile(p) ?: continue
                    val key = pageBitmapKey(cached.path, p == 1)
                    if (pageBitmapCache.get(key) != null) continue
                    decodePageBitmap(cached.path, trimmed = p == 1, page = p)?.let { pageBitmapCache.put(key, it) }
                }
            }
        }

        // Tap offset in page-area coordinates -> the ayah under it, or null. Only the CURRENT
        // page's bitmap may answer: while the next page decodes the previous one is still painted,
        // and a hit from it would point at the wrong page's ayahs. fitTapToBitmapPx returns null
        // for a tap outside the drawn page, so the empty ground under page 1 is never a hit.
        fun ayahAt(offset: Offset, bmp: PageBitmap?): Int? {
            if (bmp == null || bmp.page != state.page || state.pageState != MushafReader.PageState.READY ||
                state.format != MushafPageFormat.PNG ||
                !highlightSpaceMatches(bmp.fullWidth, bmp.fullHeight)
            ) return null
            val area = pageAreaCoordinates ?: return null
            val image = pageImageCoordinates ?: return null
            if (!area.isAttached || !image.isAttached) return null
            // Compose knows the actual fit box, padding, translation and zoom transform.
            // Invert its transform instead of guessing from the screen dimensions.
            val local = runCatching { image.localPositionOf(area, offset) }.getOrNull() ?: return null
            if (!local.x.isFinite() || !local.y.isFinite()) return null
            return hitTestPageImage(
                offset = local,
                layoutSize = image.size,
                bitmapWidth = bmp.shown.width,
                bitmapHeight = bmp.shown.height,
                fullBitmapHeight = bmp.fullHeight,
                fullBitmapWidth = bmp.fullWidth,
                cropLeft = bmp.cropLeft,
                cropTop = bmp.cropTop,
                reader = reader,
                expectedPage = state.page,
                ayahs = state.meta?.ayahs.orEmpty()
            )
        }

        // The page itself.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                // Letterbox shares the page ground; at night this is #091D20,
                // never a separate pure-black band above/below the page.
                .background(colors.bg)
                // The page slides during a turn, so it must not paint over the chrome.
                .clipToBounds()
                .onSizeChanged { pageAreaSize = it }
                .onGloballyPositioned { pageAreaCoordinates = it }
                // Turning the page by hand (Ahmed, 19 Dec: «السحب مش شغال خالص»; 21 Dec: «السحب لو
                // هقلب الصفحة حاسس ان فيه تعليق»). The page follows the finger now; the old
                // detector only summed the distance and acted on release, so the page sat still.
                // canPan is false at 1x on purpose: a single-finger drag then falls through to the page-turn
                // handler below, and only a pinch (or a drag while already magnified) is consumed here.
                .transformable(
                    state = rememberTransformableState { zoomChange, panChange, _ ->
                        val nextZoom = (zoom * zoomChange).coerceIn(1f, MAX_ZOOM)
                        zoom = nextZoom
                        // Clamped, not free (review item, 25 Dec): the pan was only reset at 1x, so a magnified
                        // page could be dragged past its own edge and left with empty paper around it. The limit is
                        // what the zoomed bitmap extends beyond the visible area on each axis.
                        zoomPan = if (nextZoom <= 1.01f) Offset.Zero
                        else clampZoomPan(zoomPan + panChange, nextZoom, pageAreaSize)
                    },
                    canPan = { zoom > 1.01f },
                )
                .pointerInput(state.page, rtlLayout, pageDrag) {
                    detectHorizontalDragGestures(
                        onDragStart = { },
                        onDragCancel = { dragScope.launch { pageDrag.animateTo(0f, pageMotion) } },
                        onDragEnd = {
                            val width = pageAreaSize.width.toFloat()
                            val turn = pageTurnFor(pageDrag.value, width, rtlLayout)
                            val canTurn = if (turn > 0) state.page < MushafConfig.TOTAL_PAGES
                                else turn < 0 && state.page > 1
                            if (!canTurn) {
                                // No page that way (first or last): the page springs back rather
                                // than sliding into a wall.
                                dragScope.launch { pageDrag.animateTo(0f, pageMotion) }
                                if (turn > 0 && state.page >= MushafConfig.TOTAL_PAGES) {
                                    Toast.makeText(
                                        context,
                                        WorshipChrome.tr("وصلت لآخر صفحة في المصحف — تقبّل الله ختمتك"),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } else {
                                // The incoming page starts off the edge the drag was heading for
                                // and slides in, so the turn reads as a page moving.
                                val fromRight = if (rtlLayout) turn < 0 else turn > 0
                                entryShift = if (fromRight) width else -width
                                if (turn > 0) reader.nextPage() else reader.previousPage()
                            }
                        },
                        onHorizontalDrag = { _, amount ->
                            val limit = pageAreaSize.width.toFloat().coerceAtLeast(1f)
                            dragScope.launch {
                                pageDrag.snapTo((pageDrag.value + amount).coerceIn(-limit, limit))
                            }
                        },
                    )
                }
                // Tap ANYWHERE in the page area toggles the chrome (Ahmed, 21 Dec: «لما ادوس في اي
                // حتة في الشاشة يظهر الزراير او يخفيها»). The toggle used to hang off the page image
                // alone, and page 1 — printed in the top half of the sheet and top-aligned here — left
                // the whole lower half of the screen with no tap handler at all (his screenshot).
                // The ayah hit-test still maps through the image's own box, so a tap on an ayah keeps
                // selecting it while a tap on the empty ground below it toggles the chrome.
                .pointerInput(state.page, pageBitmap, state.meta, state.isPlaying, state.highlightsAvailable, state.metaFailed, state.pageState, state.format) {
                    detectTapGestures(
                        onTap = { offset ->
                            val hitIndex = ayahAt(offset, pageBitmap)
                            when {
                                // A tap on an ayah moves the selection there. A tap on the empty ground is not
                                // "move the selection nowhere": it clears the selection AND toggles the chrome, so
                                // tap-to-toggle keeps working while a verse is highlighted. Muse's handover, 22
                                // Dec: the selection used to swallow that tap, and the chrome only came back after
                                // a double-tap — the first thing a person hits when they try the new tap gesture
                                // with a verse selected.
                                selection != null -> {
                                    if (hitIndex != null) selection = hitIndex..hitIndex
                                    else {
                                        selection = null
                                        chromeVisible = !chromeVisible
                                    }
                                }
                                // Playing: seek to the tapped ayah. A tap on the empty ground brings the chrome
                                // back instead of doing nothing (Claude's review, 23 Dec): while the chrome was
                                // hidden and a recitation was running, a tap off the verses was a no-op, so the
                                // only way to stop the audio was the system Back. The audio is not cut by a stray
                                // tap - the strip with «إيقاف» comes in and the person decides.
                                state.isPlaying -> {
                                    if (hitIndex != null) sayIfNoSound(reader.playAyahAt(hitIndex)) else chromeVisible = !chromeVisible
                                }
                                // Otherwise the tap toggles the chrome, on the page or off it.
                                else -> chromeVisible = !chromeVisible
                            }
                        },
                        onLongPress = { offset ->
                            val hitIndex = ayahAt(offset, pageBitmap)
                            if (hitIndex != null) {
                                chooseAyahFallback = false
                                selection = selection?.let { current ->
                                    val anchor = current.first
                                    minOf(anchor, hitIndex)..maxOf(anchor, hitIndex)
                                } ?: (hitIndex..hitIndex)
                            } else if (state.pageState == MushafReader.PageState.READY) {
                                // Never guess which verse the finger hit. If the image cannot map
                                // the touch (SVG, missing coordinate DB, or an unresolved point),
                                // open the actual page's verse list immediately.
                                if (ayahs.isNotEmpty()) {
                                    selection = null
                                    chooseAyahFallback = true
                                    ayahsVisible = true
                                    chromeVisible = true
                                } else {
                                    chromeVisible = true
                                    Toast.makeText(
                                        context, WorshipChrome.tr("نص الآيات على الصفحة دي مش متاح دلوقتي. حاول تاني."),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    // The dedicated retry button is explicit; a long press
                                    // while offline must not start another network attempt.
                                }
                            }
                        },
                        onDoubleTap = { selection = null },
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            when (state.pageState) {
                MushafReader.PageState.LOADING -> {
                    val held = lastPage
                    if (held != null) {
                        // The page already on screen stays until the next one decodes. Swapping it
                        // for «جارٍ تحميل الصفحة…» for a frame is what made a turn feel like a hang.
                        Image(
                            bitmap = held.shown.asImageBitmap(),
                            contentDescription = WorshipChrome.tr("صفحة {page} من المصحف", mapOf("page" to (held.page))),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                // Fit the whole viewport, trimmed or not (Ahmed, 22 Dec, from his video: a
                                // trimmed page was drawn at the sheet's own ratio and top-aligned, so the
                                // text sat in the top half over a large void). ContentScale.Fit on the
                                // trimmed bitmap fills the area and centres it.
                                // 90% is the ceiling (main, 24 Dec): after the margins are trimmed the page can
                                // fit by width, and an uncapped Fit would then run it edge to edge.
                                .fillMaxSize().fillMaxWidth(0.9f).padding(if (effectiveChromeVisible) 8.dp else 0.dp),
                            // No drag offset here: the held page is what the reader is looking
                            // at while the next one loads, so it stays put. The slide belongs to
                            // the incoming page, which draws through the READY branch.
                            colorFilter = ColorFilter.colorMatrix(
                                settings.pageColorMatrix(brightnessOverride = brightness.toInt())
                                    .toComposeColorMatrix()
                            )
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            eg.rafeeq.app.ui.kit.RfSpinner(color = colors.accentText)
                            Text(WorshipChrome.tr("جارٍ تحميل الصفحة…"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                        }
                    }
                }
                MushafReader.PageState.OFFLINE_EMPTY -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        WorshipChrome.tr("لا توجد صفحات محفوظة بعد. حمّل المصحف أول مرة من الإنترنت."),
                        modifier = Modifier.padding(horizontal = 24.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                    Button(onClick = { reader.openPage(state.page) }, shape = RoundedCornerShape(FusionTokens.actionRadius), colors = colors.primaryButtonColors(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp), modifier = Modifier.heightIn(min = FusionTokens.actionHeight)) { Text(WorshipChrome.tr("حاول تاني"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold) }
                }
                MushafReader.PageState.ERROR -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // An incomplete pack is not a connection failure (main, 25 Dec, from the offline frames): with
                    // 529 of 604 pages stored, every missing page read «تعذّر تحميل الصفحة. تحقّق من الاتصال» - the
                    // connection was fine, the download had not finished, and there was no way to finish it from
                    // inside the reader. The count the state already carries decides which sentence is true.
                    val packIncomplete = state.cachedCount in 1 until MushafConfig.TOTAL_PAGES
                    Text(
                        if (packIncomplete) WorshipChrome.tr("المصحف ناقص — نزّل باقي الصفحات.")
                        else WorshipChrome.tr("تعذّر تحميل الصفحة. تحقّق من الاتصال وحاول مرة أخرى."),
                        modifier = Modifier.padding(horizontal = 24.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                    Button(onClick = { reader.openPage(state.page) }, shape = RoundedCornerShape(FusionTokens.actionRadius), colors = colors.primaryButtonColors(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp), modifier = Modifier.heightIn(min = FusionTokens.actionHeight)) { Text(WorshipChrome.tr("حاول تاني"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold) }
                    if (packIncomplete) {
                        // The way to finish the download, from inside the reader: the same pack run the section
                        // starts (startAsync resumes where it stopped), so the missing pages arrive and «حاول
                        // تاني» opens this page. The run's own progress is shown here, not a silent button.
                        val packRun = packState as? MushafPackDownloader.State.Downloading
                        Spacer(Modifier.height(8.dp))
                        if (packRun != null) {
                            Text(
                                WorshipChrome.tr(
                                    "جارٍ تنزيل باقي المصحف… {n} من {total}",
                                    mapOf("n" to ltr("${packRun.done}"), "total" to ltr("${packRun.total}")),
                                ),
                                modifier = Modifier.padding(horizontal = 24.dp),
                                fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                            )
                        } else {
                            eg.rafeeq.app.ui.kit.RfAction(
                                text = WorshipChrome.tr("نزّل باقي المصحف"),
                                onClick = { MushafPackDownloader.startAsync(context) },
                                family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                    }
                }
                MushafReader.PageState.READY -> {
                    val file = state.pageFile
                    if (file != null && state.format == MushafPageFormat.PNG) {
                        // The decoded page from [rememberPageBitmap]. Page 1 (Al-Fatiha) is printed
                        // in the top half of the sheet, so it is trimmed to its printed ink (see
                        // trimToInk) and top-aligned: fitting the whole sheet left the text small
                        // at the top over a huge void (Ahmed's video, 2026-12-17). Every other page
                        // keeps the full sheet. While the next page decodes, [painted] still holds
                        // the page on screen, so a turn never shows a spinner in its place.
                        val shown = painted
                        if (shown != null) {
                            Image(
                                bitmap = shown.shown.asImageBitmap(),
                                contentDescription = WorshipChrome.tr("صفحة {page} من المصحف", mapOf("page" to (shown.page))),
                                // The whole page must stay ABOVE the control
                                // strip (2026-12-16): fillMaxWidth + the page's
                                // own ratio made the image 1893px tall inside a
                                // 1778px area, so the bottom 115px — the last
                                // ayah line's descenders («مِنَ ٱلْجِنَّةِ
                                // وَٱلنَّاسِ») and the printed frame — sat behind
                                // the strip's first button row and were cut.
                                // Fit inside the area keeps the printed page
                                // uncropped and fully visible: at 1170×2532 the
                                // page takes ~94% of the width with even side
                                // margins, and nothing is hidden. It is also the
                                // exact rect fitTapToBitmapPx already maps a tap
                                // through, so drawing and hit-testing agree.
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    // Same rule as the held page above: the page fills the viewport and is
                                    // centred, trimmed or not. The tap mapping below reads the drawn size,
                                    // so it stays in step with what is on screen.
                                    .fillMaxSize().fillMaxWidth(0.9f).padding(if (effectiveChromeVisible) 8.dp else 0.dp)
                                    // The page follows the finger; graphicsLayer keeps this a draw
                                    // offset, so layout (and the tap mapping below) never moves.
                                    .graphicsLayer {
                                        translationX = pageDrag.value + zoomPan.x
                                        translationY = zoomPan.y
                                        scaleX = zoom
                                        scaleY = zoom
                                    }
                                    .onGloballyPositioned { pageImageCoordinates = it },
                                colorFilter = ColorFilter.colorMatrix(
                                    settings.pageColorMatrix(brightnessOverride = brightness.toInt())
                                        .toComposeColorMatrix()
                                )
                            )
                            // The verses the person has selected, drawn on the page (Claude's review, item 6): the
                            // selection was a wash on the list and nothing at all on the page itself, so a long
                            // press moved nothing the eye could see. Boxes come from the ayahinfo glyphs, the same
                            // source the tap hit-test reads, and they are drawn INSIDE the image's own
                            // graphicsLayer so a pinch moves the boxes with the paper instead of leaving them
                            // behind.
                            val sel = selection
                            // The ayah being recited, not just the one the person selected (main, 29 Dec 2026): the
                            // reader tracked activeAyahIndex all along - the list marks it and the tafsir opens on it
                            // - but the page itself drew nothing for it, so a person listening had no line to follow.
                            // Same boxes the tap hit-test reads, same canvas as the selection, so a pinch moves both.
                            val playingAyah = if (state.isPlaying) {
                                state.meta?.ayahs?.getOrNull(state.activeAyahIndex)?.let { it.sura to it.numberInSurah }
                            } else null
                            if ((sel != null || playingAyah != null) && shown.page == state.page &&
                                state.highlightsAvailable &&
                                highlightSpaceMatches(shown.fullWidth, shown.fullHeight)
                            ) {
                                val wanted = remember(sel, state.meta) {
                                    val ayahs = state.meta?.ayahs ?: emptyList()
                                    (sel ?: emptyList()).mapNotNull { i -> ayahs.getOrNull(i)?.let { it.sura to it.numberInSurah } }.toSet()
                                }
                                if (wanted.isNotEmpty() || playingAyah != null) {
                                    Canvas(
                                        Modifier.fillMaxSize().fillMaxWidth(0.9f)
                                            .padding(if (effectiveChromeVisible) 8.dp else 0.dp)
                                            .graphicsLayer {
                                                translationX = pageDrag.value + zoomPan.x
                                                translationY = zoomPan.y
                                                scaleX = zoom
                                                scaleY = zoom
                                            }
                                    ) {
                                        val w = size.width.toInt()
                                        val hgt = size.height.toInt()
                                        val placement = pagePlacement(w, hgt, shown.shown.width, shown.shown.height)
                                            ?: return@Canvas
                                        for (h in pageHighlights) {
                                            val key = h.sura to h.ayah
                                            val isPlaying = key == playingAyah
                                            if (key !in wanted && !isPlaying) continue
                                            for (box in h.lines) {
                                                val cropped = cropAyahinfoLineBox(
                                                    box, shown.cropLeft, shown.cropTop,
                                                    shown.shown.width, shown.shown.height,
                                                ) ?: continue
                                                // The graphics layer above applies the image transform ONCE.
                                                val r = highlightRectOnScreen(cropped, placement, w, hgt, 1f, 0f, 0f)
                                                    ?: continue
                                                // The selection and the recitation are two different states and must
                                                // read as two: the selection keeps the wash it had, and the ayah
                                                // being heard is the stronger of the two, with a thicker rule under
                                                // it. Both use the theme's accent, so the three themes carry the same
                                                // pair of weights. (The exact colour and weight are Ahmed's call;
                                                // these are the reasonable values main asked for as a first frame.)
                                                drawRect(
                                                    color = colors.accentText.copy(alpha = if (isPlaying) 0.26f else 0.18f),
                                                    topLeft = Offset(r.left, r.top),
                                                    size = Size(r.width, r.height),
                                                )
                                                val underline = minOf(if (isPlaying) 2.5f else 2f, r.height)
                                                drawRect(
                                                    color = colors.accentText.copy(alpha = if (isPlaying) 0.8f else 0.55f),
                                                    topLeft = Offset(r.left, r.bottom - underline),
                                                    size = Size(r.width, underline),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (decodedPage.failed) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                // The language decides, not the layout direction: an English screen with an Arabic
                                // layout direction used to print the Arabic sentence (28 Dec).
                                Text(WorshipChrome.tr("تعذّر عرض الصفحة. حاول تاني."),
                                    modifier = Modifier.padding(horizontal = 24.dp), fontSize = RafeeqType.body)
                                Button(onClick = { decodeRetry++ }) {
                                    Text(WorshipChrome.tr("حاول تاني"))
                                }
                                TextButton(onClick = { ayahsVisible = true }) { Text(WorshipChrome.tr("نص الآيات")) }
                            }
                        } else {
                            // The page state is READY; a null bitmap here means the decode for THIS page has
                            // not landed yet (21 Dec): the reader used to print "could not show the page"
                            // while it was still decoding it. Decoding and failure are two different things.
                            Text(
                                WorshipChrome.tr("صفحة {page} — بنجهّز العرض…", mapOf("page" to (state.page))),
                                fontSize = RafeeqType.body,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                            )
                        }
                    } else if (file != null && state.format == MushafPageFormat.SVG) {
                        // SVG page: drawn natively by SvgPageImage (parsed
                        // paths on a Canvas — no WebView). The cached file
                        // is ~200 KB of text; read once per page file.
                        // No tap gesture here (PNG only, 2026-12-10):
                        // SvgPageImage fits the per-page ink-box frame —
                        // not the full page — into the Canvas, and the
                        // frame is computed inside the renderer and never
                        // exposed, so the screen cannot invert the
                        // transform; and the SVG's viewBox-to-PNG-pixel
                        // alignment with the ayahinfo DB (1280x2071) is
                        // unverified (different source from the PNG).
                        // SVG users keep the ayah list (long-press a row
                        // to select, then the actions row).
                        // Off the composition (review item, 25 Dec): the SVG was read with file.readText inside
                        // remember{}, so the first frame of every page read a file on the main thread. produceState
                        // reads it on the IO dispatcher and the page appears when the text is there.
                        var svgResult by remember(file, decodeRetry) {
                            mutableStateOf(PageDecodeResult<String>(null, false))
                        }
                        LaunchedEffect(file, decodeRetry) {
                            val read = withContext(Dispatchers.IO) {
                                try { file.readText(Charsets.UTF_8) } catch (_: Exception) { null }
                            }
                            svgResult = PageDecodeResult(read, true)
                        }
                        val svg = svgResult.value
                        if (svg != null) {
                            SvgPageImage(
                                svgText = svg,
                                settings = settings,
                                brightness = brightness.toInt(),
                                // The tap that toggles the chrome belongs to the page AREA now, so
                                // an SVG page toggles exactly like a PNG one and there is only one
                                // handler that can fire. Same framing as the PNG path (2026-12-16):
                                // the frame is the whole page area, so the renderer fits the ink box
                                // inside the space that is actually above the control strip — never
                                // inside a taller frame that the strip would cover at the bottom.
                                modifier = Modifier.fillMaxSize(),
                                contentDescription = WorshipChrome.tr("صفحة {page} من المصحف", mapOf("page" to (state.page)))
                            )
                        } else if (svgResult.failed) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                // The language decides, not the layout direction: an English screen with an Arabic
                                // layout direction used to print the Arabic sentence (28 Dec).
                                Text(WorshipChrome.tr("تعذّر عرض الصفحة. حاول تاني."),
                                    modifier = Modifier.padding(horizontal = 24.dp), fontSize = RafeeqType.body)
                                Button(onClick = { decodeRetry++ }) { Text(WorshipChrome.tr("حاول تاني")) }
                                TextButton(onClick = { ayahsVisible = true }) { Text(WorshipChrome.tr("نص الآيات")) }
                            }
                        } else {
                            // The page state is READY; a null bitmap here means the decode for THIS page has
                            // not landed yet (21 Dec): the reader used to print "could not show the page"
                            // while it was still decoding it. Decoding and failure are two different things.
                            Text(
                                WorshipChrome.tr("صفحة {page} — بنجهّز العرض…", mapOf("page" to (state.page))),
                                fontSize = RafeeqType.body,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                            )
                        }
                    } else {
                        Text(WorshipChrome.tr("صفحة {page} — بنجهّز العرض…", mapOf("page" to (state.page))), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                    }
                }
            }
            // The band under the page was empty (main, 20 Dec): it now says which page this is - the page
            // number, the juz, and the surah the page opens with. One muted line, no card and no banner, and
            // nothing above it moves: the page image keeps its own bounds and its type size, and the hidden
            // header stays hidden (Ahmed, 19 Dec).
            if (state.pageState == MushafReader.PageState.READY) {
                val juz = state.meta?.juz ?: MushafConfig.juzForPage(state.page)
                val surah = state.meta?.firstSurahNameAr.orEmpty()
                Text(
                    text = if (surah.isEmpty())
                        WorshipChrome.tr("صفحة {page} · الجزء {juz}", mapOf("page" to ltr("${state.page}"), "juz" to ltr("$juz")))
                    else
                        WorshipChrome.tr(
                            "صفحة {page} · الجزء {juz} · {surah}",
                            mapOf("page" to ltr("${state.page}"), "juz" to ltr("$juz"), "surah" to surah),
                        ),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp, start = 16.dp, end = 16.dp),
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    // 0.72 ink: measured ~6.5:1 on the night ground (#091D20) - a caption, not a whisper.
                    color = colors.ink.copy(alpha = 0.72f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }

        // Selection actions row: the Quran app's AyahToolBar menu, adapted
        // (see KDoc). Shown whenever a selection exists — even with the
        // chrome hidden. Bookmark/Tag omitted: no bookmark/tag store
        // exists in the native Mushaf module, so they are not faked.
        val selectionRange = selection
        if (selectionRange != null && ayahs.isNotEmpty()) {
            val first = selectionRange.first.coerceIn(ayahs.indices)
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Button(onClick = { sayIfNoSound(reader.playAyahAt(first)) }, shape = RoundedCornerShape(FusionTokens.actionRadius), colors = colors.primaryButtonColors(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp), modifier = Modifier.heightIn(min = FusionTokens.actionHeight)) {
                    Text(WorshipChrome.tr("استمع من هنا"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold)
                }
                if (tafsir != null) {
                    OutlinedButton(
                        onClick = {
                            tafsirTargetIndex = first
                            tafsirOpen = true
                        },
                        colors = outlinedColors,
                        shape = RoundedCornerShape(FusionTokens.actionRadius),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                        modifier = Modifier.heightIn(min = FusionTokens.minTarget),
                    ) {
                        Text(WorshipChrome.tr("تفسير"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold)
                    }
                }
                OutlinedButton(
                    onClick = { MushafShare.text(context, selectionShareText(ayahs, selectionRange)) },
                    colors = outlinedColors,
                    shape = RoundedCornerShape(FusionTokens.actionRadius),
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                    modifier = Modifier.heightIn(min = FusionTokens.minTarget),
                ) {
                    Text(WorshipChrome.tr("مشاركة"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold)
                }
                var sharingImage by remember { mutableStateOf(false) }
                OutlinedButton(
                    enabled = !sharingImage,
                    onClick = {
                        val selected = selectionRange.filter { it in ayahs.indices }.map { ayahs[it] }
                        sharingImage = true
                        dragScope.launch {
                            try { MushafShare.image(context, selected) }
                            finally { sharingImage = false }
                        }
                    },
                    colors = outlinedColors,
                    shape = RoundedCornerShape(FusionTokens.actionRadius),
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                    modifier = Modifier.heightIn(min = FusionTokens.minTarget),
                ) {
                    Text(WorshipChrome.tr("مشاركة كصورة"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { copyAyahs(context, ayahs, selectionRange) },
                    colors = outlinedColors,
                    shape = RoundedCornerShape(FusionTokens.actionRadius),
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                    modifier = Modifier.heightIn(min = FusionTokens.minTarget),
                ) {
                    Text(WorshipChrome.tr("نسخ"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = { selection = null }, colors = ButtonDefaults.textButtonColors(contentColor = colors.accentText), shape = RoundedCornerShape(FusionTokens.actionRadius), modifier = Modifier.heightIn(min = FusionTokens.minTarget)) {
                    Text(WorshipChrome.tr("إلغاء التحديد"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Ayah list (the no-DB path, and the accessible path with a DB).
        // Hidden with the chrome; tap the page to bring it back.
        if (effectiveChromeVisible && ayahsVisible && ayahs.isNotEmpty()) {
            if (chooseAyahFallback) {
                Text(
                    WorshipChrome.tr("اختار الآية علشان تظهر لك الخيارات"),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = RafeeqType.body,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            // Bounded, not weight(1f): an equal split with the page Box
            // shrank the printed page to half the screen and duplicated
            // its text underneath at the same visual weight. The page is
            // the screen; the list is a strip that scrolls inside itself.
            LazyColumn(
                // 160dp cap (video2): the list is opt-in now and the page
                // keeps the height; the strip scrolls inside itself.
                modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                itemsIndexed(ayahs) { index, ayah ->
                    val isSelected = selectionRange != null && index in selectionRange
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (chooseAyahFallback || tafsir == null) {
                                        selection = index..index
                                        reader.selectAyah(index)
                                        chooseAyahFallback = false
                                        ayahsVisible = false
                                    } else {
                                        tafsirTargetIndex = index
                                        tafsirOpen = true
                                    }
                                },
                                onLongClick = {
                                    // Long-press a row SELECTS it — the
                                    // Quran app's long-press. A second
                                    // long-press on another row
                                    // re-anchors the selection (rows
                                    // carry no page coordinates, so no
                                    // range extension from the list;
                                    // extend ranges by long-pressing on
                                    // the page image instead).
                                    // The active ayah moves with the selection.
                                    selection = index..index
                                    reader.selectAyah(index)
                                    if (chooseAyahFallback) {
                                        chooseAyahFallback = false
                                        ayahsVisible = false
                                    }
                                }
                            )
                            // Playing/selected is a wash on the row, not a ▶/◆ glyph
                            // glued to the Quran text (it shifted the line and a
                            // screen reader could read it as part of the ayah).
                            .background(
                                if (isSelected || (index == state.activeAyahIndex && state.isPlaying))
                                    colors.accentText.copy(alpha = 0.12f)
                                else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = ayah.text,
                            // Quran text: title size with 1.5x line height, so the
                            // Uthmani line never collides with itself.
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title)
                        )
                        Text(text = WorshipChrome.tr("آية {n}", mapOf("n" to (ayah.numberInSurah))), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
                    }
                }
            }
        }

        // Control strip: tafsir + one play/stop toggle + play-from-page-start.
        // Hidden with the chrome; tap the page to bring it back.
        if (effectiveChromeVisible) {
            Column(
                // 78dp of bottom padding used to lift the last control row
                // clear of the Ask circle — but AppHost does not compose the
                // circle at all while this reader is open, so that space was
                // dead: it held the page 234px short of the screen bottom and
                // the page had to be fitted ~15% smaller to stay whole above
                // the strip (Muse, 2026-12-16: «شيل الفراغ وكبّر الصفحة»).
                // The clearance is gone; 8dp matches the strip's top padding
                // so the second row keeps a margin instead of sitting flush
                // on the screen edge, and navigationBarsPadding still lifts
                // the strip if the system bars are swiped into view.
                modifier = Modifier.navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Two rows of four (Mewiz, 2026-12-15): an icon plus one short, complete word.
                // The old long labels («استماع للتلاوة», «الصفحة السابقة») were ellipsised to
                // «استماع للتلا...» on a 390dp phone, so the words are short and never clipped.
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Page-turn chevrons follow the layout direction: in RTL
                    // previous points right, in LTR (English) it points left.
                    val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current ==
                        androidx.compose.ui.unit.LayoutDirection.Rtl
                    StripButton(
                        WorshipChrome.tr("السابق"),
                        if (isRtl) eg.rafeeq.app.R.drawable.rf_chevron_right
                        else eg.rafeeq.app.R.drawable.rf_chevron_left,
                        enabled = state.page > 1, tint = colors.ink
                    ) { reader.previousPage() }
                    StripButton(
                        WorshipChrome.tr("التالي"),
                        if (isRtl) eg.rafeeq.app.R.drawable.rf_chevron_left
                        else eg.rafeeq.app.R.drawable.rf_chevron_right,
                        enabled = state.page < MushafConfig.TOTAL_PAGES, tint = colors.ink
                    ) { reader.nextPage() }
                    StripButton(
                        if (state.isPlaying) WorshipChrome.tr("إيقاف") else WorshipChrome.tr("استماع"),
                        if (state.isPlaying) eg.rafeeq.app.R.drawable.rf_prayer_stop else eg.rafeeq.app.R.drawable.rf_prayer_play,
                        enabled = state.isPlaying || ayahs.isNotEmpty(), tint = colors.ink
                    ) { sayIfNoSound(reader.togglePlayback()) }
                    StripButton(WorshipChrome.tr("تفسير"), eg.rafeeq.app.R.drawable.rf_prayer_book_open,
                        enabled = tafsir != null, tint = colors.ink) {
                        tafsirTargetIndex = state.activeAyahIndex
                        tafsirOpen = true
                    }
                }
                // Secondary tools stay one tap away instead of making every
                // reading session start under two full rows of eight buttons.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        onClick = { moreControlsOpen = !moreControlsOpen },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(FusionTokens.actionRadius),
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.accentText),
                    ) {
                        Text(
                            if (moreControlsOpen) WorshipChrome.tr("أقل") else WorshipChrome.tr("المزيد"),
                            fontSize = RafeeqType.body,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                        )
                    }
                    if ((moreControlsOpen || ayahsVisible) && ayahs.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                ayahsVisible = !ayahsVisible
                                if (!ayahsVisible) chooseAyahFallback = false
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.accentText),
                        ) {
                            Text(
                                if (ayahsVisible) WorshipChrome.tr("إخفاء نص الآيات") else WorshipChrome.tr("نص الآيات"),
                                fontSize = RafeeqType.body,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                            )
                        }
                    }
                }
                if (moreControlsOpen) Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StripButton(WorshipChrome.tr("من الأول"), eg.rafeeq.app.R.drawable.rf_refresh_cw,
                        enabled = !state.isPlaying && ayahs.isNotEmpty(), tint = colors.ink) { sayIfNoSound(reader.playFromPageStart()) }
                    // The bookmark star's colour moves instead of snapping (21 Dec).
                    val starTint by androidx.compose.animation.animateColorAsState(
                        targetValue = if (markedPages.contains(state.page)) colors.brass else colors.ink,
                        animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.FAST),
                        label = "mushaf-star-tint",
                    )
                    StripButton(
                        if (markedPages.contains(state.page)) WorshipChrome.tr("معلّمة") else WorshipChrome.tr("علامة"),
                        eg.rafeeq.app.R.drawable.rf_prayer_star,
                        tint = starTint
                    ) {
                        markedPages = eg.rafeeq.app.worship.WirdResumeReader.toggleBookmark(bookmarkStore, state.page)
                    }
                    StripButton(WorshipChrome.tr("سطوع"), eg.rafeeq.app.R.drawable.rf_prayer_sun,
                        tint = if (brightnessOpen) colors.accentText else colors.ink) { brightnessOpen = !brightnessOpen }
                    StripButton(
                        WorshipChrome.tr(if (focusMode) "إنهاء التركيز" else "وضع التركيز"),
                        eg.rafeeq.app.R.drawable.rf_prayer_moon,
                        tint = if (focusMode) colors.accentText else colors.ink,
                    ) {
                        val next = !focusMode
                        if (next) { moreControlsOpen = false; brightnessOpen = false }
                        setFocusMode(next)
                    }
                }
                // Brightness: 50–100, step 5, % shown. Behind «سطوع», so the strip stays two rows.
                if (moreControlsOpen && brightnessOpen) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(WorshipChrome.tr("سطوع الصفحة"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                        Slider(
                            value = brightness,
                            onValueChange = { brightness = it },
                            onValueChangeFinished = {
                                settings.brightness =
                                    (brightness.toInt() / MushafSettings.BRIGHTNESS_STEP) *
                                        MushafSettings.BRIGHTNESS_STEP
                            },
                            valueRange = MushafSettings.BRIGHTNESS_MIN.toFloat()..
                                MushafSettings.BRIGHTNESS_MAX.toFloat(),
                            steps = (MushafSettings.BRIGHTNESS_MAX -
                                MushafSettings.BRIGHTNESS_MIN) /
                                MushafSettings.BRIGHTNESS_STEP - 1,
                            modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = colors.accentText, activeTrackColor = colors.accentText, inactiveTrackColor = colors.accentText.copy(alpha = 0.24f)))
                        Text(ltr(WorshipChrome.tr("{n}%", mapOf("n" to (brightness.toInt())))), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
                    }
                }
                // Resume line: only when the person actually read something.
                val resume = settings.readResume()
                if (resume != null && resume.page != state.page) {
                    OutlinedButton(
                        onClick = { reader.openPage(resume.page) },
                        colors = outlinedColors,
                        modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget),
                        shape = RoundedCornerShape(FusionTokens.actionRadius),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                    ) {
                        Text(WorshipChrome.tr("كمّل من هنا — صفحة {page}", mapOf("page" to (resume.page))))
                    }
                }
            }
        }
    }

    // Tafsir bottom sheet (port of the Worship.jsx tafsir modal).
    if (tafsirOpen && tafsir != null) {
        TafsirSheet(
            reader = reader,
            tafsir = tafsir,
            state = state,
            targetIndex = tafsirTargetIndex,
            colors = colors,
            onDismiss = { tafsirOpen = false }
        )
    }
    }
}

/**
 * Tafsir bottom sheet: one card per ayah of the current page (surah ·
 * آية n, Uthmani text, tafsir text, "استمع للآية"), edition switcher
 * (الميسر / الجلالين) and prev/next-page buttons — the Worship.jsx
 * tafsir modal, as a sheet. No source line here: sources live only in
 * the Profile «مصادر المعلومات» tab.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TafsirSheet(
    reader: MushafReader,
    tafsir: MushafTafsirRepository,
    state: MushafReader.ReaderState,
    targetIndex: Int,
    colors: ReaderColors,
    onDismiss: () -> Unit
) {
    // This sheet is its own composable, so the reader screen's toast helper is not in scope here (the build caught
    // it: unresolved reference at the «استمع للآية» row). It says the same sentence from its own context.
    val sheetContext = androidx.compose.ui.platform.LocalContext.current
    val sayIfNoSound: (Boolean) -> Unit = { started ->
        if (!started) Toast.makeText(
            sheetContext,
            WorshipChrome.tr("مش قادرين نشغّل التلاوة — القارئ اللي مختاره مالوش ملفات صوت للآية دي، أو مفيش نت."),
            Toast.LENGTH_LONG,
        ).show()
    }
    val listState = rememberLazyListState()
    var tafsirState by remember { mutableStateOf(tafsir.snapshot()) }
    // The repository emits from a worker thread; hand the state over to
    // the main thread before touching Compose state.
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(tafsir) {
        val listener = object : MushafTafsirRepository.Listener {
            override fun onTafsirChanged(s: MushafTafsirRepository.State) {
                mainHandler.post { if (s.generation == tafsir.snapshot().generation) tafsirState = s }
            }
        }
        tafsir.addListener(listener)
        onDispose { tafsir.removeListener(listener) }
    }
    LaunchedEffect(state.page) {
        tafsir.load(state.page)
    }
    val currentTafsir = tafsirState.forRequest(state.page, tafsir.edition.id, tafsir.snapshot().generation)
    val entries = (currentTafsir as? MushafTafsirRepository.State.Ready)?.entries.orEmpty()
    // The target is a page-ayah index; the sheet's list is the edition's entries (Claude's review, item 8). The two
    // only line up while every ayah on the page has a tafsir entry, and an edition that skips one shifts every row
    // after it - so the sheet scrolls to the entry that IS that verse, and falls back to the index only when the
    // verse is not in the list at all.
    val targetAyah = state.meta?.ayahs?.getOrNull(targetIndex)
    LaunchedEffect(entries, targetIndex, targetAyah) {
        if (entries.isEmpty()) return@LaunchedEffect
        val matched = targetAyah?.let { a ->
            entries.indexOfFirst { it.sura == a.sura && it.numberInSurah == a.numberInSurah }
        } ?: -1
        val row = if (matched >= 0) matched else if (targetAyah == null && targetIndex in entries.indices) targetIndex else return@LaunchedEffect
        listState.scrollToItem(row)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // The sheet follows the reader mode, not the app theme: a white
        // sheet over the night page (the default mode) glared and its
        // default ink was chosen for a different background.
        containerColor = colors.bg,
        contentColor = colors.ink,
        modifier = Modifier.fillMaxWidth(),
        // Explicit: sheet content clears the nav bar; no text input in
        // this sheet, so no IME inset. Default already, pinned so a
        // future material3 default change cannot regress it silently.
        windowInsets = WindowInsets.navigationBars
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 12.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val surahName = state.meta?.firstSurahNameAr?.takeIf { it.isNotEmpty() }
                    ?: WorshipChrome.tr("سورة {name}", mapOf("name" to (MushafConfig.surahForPage(state.page))))
                Text(WorshipChrome.tr("تفسير آيات صفحة {page} ({surah})", mapOf("page" to (state.page), "surah" to (surahName))), Modifier.weight(1f).padding(end = 8.dp), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = colors.accentText), shape = RoundedCornerShape(FusionTokens.actionRadius), modifier = Modifier.heightIn(min = FusionTokens.minTarget)) {
                    Text(WorshipChrome.tr("إغلاق"))
                }
            }
            Text(
                text = WorshipChrome.tr("اضغط على أي آية للاستماع لتلاوتها مباشرة بصوت القارئ المختار"),
                modifier = Modifier.padding(bottom = 8.dp),
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption)
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (ed in MushafTafsirRepository.EDITIONS) {
                        if (tafsir.edition.id == ed.id) {
                            // Selected edition: pressing re-reads it (a
                            // refresh), never a dead button.
                            Button(onClick = { tafsir.load(state.page) }, shape = RoundedCornerShape(FusionTokens.actionRadius), colors = colors.primaryButtonColors(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp), modifier = Modifier.heightIn(min = FusionTokens.minTarget)) {
                                Text(ed.nameAr, fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.ExtraBold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    tafsir.edition = ed
                                    tafsir.load(state.page)
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentText),
                                shape = RoundedCornerShape(percent = 50),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = FusionTokens.minTarget),
                            ) {
                                Text(ed.nameAr, fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { reader.openPage(state.page - 1) },
                        enabled = state.page > 1,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentText, disabledContentColor = colors.ink.copy(alpha = 0.38f)),
                        shape = RoundedCornerShape(FusionTokens.actionRadius),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                        modifier = Modifier.heightIn(min = FusionTokens.minTarget),
                    ) {
                        Text(WorshipChrome.tr("ص {n}", mapOf("n" to (state.page - 1))))
                    }
                    OutlinedButton(
                        onClick = { reader.openPage(state.page + 1) },
                        enabled = state.page < MushafConfig.TOTAL_PAGES,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentText, disabledContentColor = colors.ink.copy(alpha = 0.38f)),
                        shape = RoundedCornerShape(FusionTokens.actionRadius),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                        modifier = Modifier.heightIn(min = FusionTokens.minTarget),
                    ) {
                        Text(WorshipChrome.tr("ص {n}", mapOf("n" to (state.page + 1))))
                    }
                }
            }
            when (currentTafsir) {
                is MushafTafsirRepository.State.Loading -> {
                    Text(
                        text = WorshipChrome.tr("جارٍ تحميل تفسير الصفحة {page}...", mapOf("page" to (state.page))),
                        modifier = Modifier.padding(vertical = 32.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                }
                is MushafTafsirRepository.State.Error -> {
                    Text(
                        text = WorshipChrome.tr("مقدرناش نجيب التفسير دلوقتي. اتصل بالنت مرة واحدة وهنحفظه تلقائي."),
                        modifier = Modifier.padding(top = 24.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                    // A real retry (21 Dec): the error had no way forward at all.
                    Button(
                        onClick = { tafsir.load(state.page) },
                        shape = RoundedCornerShape(FusionTokens.actionRadius),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.padding(bottom = 24.dp).heightIn(min = FusionTokens.actionHeight),
                        colors = colors.primaryButtonColors(),
                    ) { Text(WorshipChrome.tr("حاول تاني"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold) }
                }
                is MushafTafsirRepository.State.Ready -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(entries) { _, item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(WorshipChrome.tr("{surah} · آية {n}", mapOf("surah" to (item.surahNameAr), "n" to (item.numberInSurah))), Modifier.weight(1f).padding(end = 8.dp), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                                    val ayahIndex = state.meta?.ayahs?.indexOfFirst {
                                        it.sura == item.sura &&
                                            it.numberInSurah == item.numberInSurah
                                    } ?: -1
                                    if (ayahIndex >= 0) {
                                        OutlinedButton(
                                            onClick = { sayIfNoSound(reader.playAyahAt(ayahIndex)) },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentText, disabledContentColor = colors.ink.copy(alpha = 0.38f)),
                                            shape = RoundedCornerShape(FusionTokens.actionRadius),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                                            modifier = Modifier.heightIn(min = FusionTokens.minTarget),
                                        ) {
                                            Text(WorshipChrome.tr("استمع للآية"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                if (item.uthmaniText.isNotEmpty()) {
                                    Text(item.uthmaniText, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title))
                                }
                                Text(
                                    item.tafsirText,
                                    fontSize = RafeeqType.body,
                                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                    // The prose is the sheet's reading text. With no colour it inherited
                                    // a faint default and read as grey on the night panel (2026-12-15).
                                    color = colors.ink
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One control-strip button: icon over a short, complete word. Weighted so four of them share the
 * row evenly, and the label never ellipsises (Mewiz, 2026-12-15).
 */
@Composable
private fun androidx.compose.foundation.layout.RowScope.StripButton(
    label: String,
    icon: Int,
    enabled: Boolean = true,
    tint: Color,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.weight(1f).heightIn(min = FusionTokens.minTarget),
        shape = RoundedCornerShape(FusionTokens.actionRadius),
        // Disabled must not borrow the enabled edge: at the first/last page
        // «السابق»/«التالي» read as pressable with the same 0.55 border.
        border = androidx.compose.foundation.BorderStroke(1.dp, tint.copy(alpha = if (enabled) 0.55f else 0.22f)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = tint, disabledContentColor = tint.copy(alpha = 0.38f))
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp))
            // No line cap and no no-wrap (Claude's review, item 15): every label in this reader carried
            // maxLines = 1 + softWrap = false, so at a large text size or on a narrow screen a word was cut
            // mid-way («الساب» / «ق») with nothing to tell the reader it had been. The strip is scrollable and
            // its buttons grow, so a label that needs two lines takes them.
            Text(label, fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Converts android.graphics.ColorMatrix to the Compose ColorMatrix. */
private fun android.graphics.ColorMatrix.toComposeColorMatrix(): ColorMatrix {
    val values = this.array
    return ColorMatrix(values)
}


/** A page-1 bitmap trimmed to its printed ink, with where the trim started. */
private class TrimmedPage(val bitmap: android.graphics.Bitmap, val left: Int, val top: Int)

/**
 * A page decoded and ready to draw and hit-test.
 *
 * [shown] is what goes on screen — page 1 is trimmed to its printed ink ([trimToInk]). [fullWidth]
 * and [fullHeight] are the untrimmed sheet's size, because the ayahinfo DB is in that space, and
 * [cropLeft]/[cropTop] are where the trim started, so a tap maps back to the right ayah.
 */
private class PageBitmap(
    val page: Int,
    val shown: android.graphics.Bitmap,
    val fullWidth: Int,
    val fullHeight: Int,
    val cropLeft: Int,
    val cropTop: Int,
    val trimmed: Boolean,
)

private fun pageBitmapKey(path: String, trimmed: Boolean): String = "$path|$trimmed"

/**
 * Decoded pages, three of them: the one on screen and the two a finger can reach. Count-based, not
 * byte-based — three pages of a 1280×2071 sheet is the whole working set. Evicted entries are left
 * to the collector and never recycled: a recycled bitmap still referenced by a frame crashes.
 */
private val pageBitmapCache = object : LruCache<String, PageBitmap>(3) {
    override fun sizeOf(key: String, value: PageBitmap): Int = 1
}

/** Decodes one page. Blocking — call it from IO only (see [rememberPageBitmap]). */
private fun decodePageBitmap(path: String, trimmed: Boolean, page: Int): PageBitmap? {
    val full = BitmapFactory.decodeFile(path) ?: return null
    if (!trimmed) return PageBitmap(page, full, full.width, full.height, 0, 0, trimmed = false)
    val fullWidth = full.width
    val fullHeight = full.height
    val crop = trimToInk(full)
    // trimToInk always allocates its own bitmap; the sheet is only needed for its size after this.
    if (crop.bitmap !== full) full.recycle()
    return PageBitmap(page, crop.bitmap, fullWidth, fullHeight, crop.left, crop.top, trimmed = true)
}

/**
 * The page bitmap for [file], decoded OFF the composition thread and cached.
 *
 * Ahmed, 21 Dec: «السحب لو هقلب الصفحة حاسس ان فيه تعليق». The turn used to call
 * `BitmapFactory.decodeFile` inside `remember` — on the main thread — so the whole reader stalled
 * for the length of a 1280×2071 decode on every page change, and again on every mode switch (the
 * decode was keyed on the mode even though the mode is only a colour filter applied at draw time).
 * A cache hit is returned synchronously, so a prefetched page paints in the same frame; a miss
 * returns null for the frame it takes to decode, which is why the caller keeps the previous page
 * on screen instead of blanking to a spinner.
 */
@Composable
private fun rememberPageBitmap(file: java.io.File?, trim: Boolean, page: Int, retry: Int): PageDecodeResult<PageBitmap> {
    val key = file?.let { pageBitmapKey(it.path, trim) }
    var result by remember(key, retry) { mutableStateOf(
        key?.let { pageBitmapCache.get(it) }?.let { PageDecodeResult(it, true) } ?: PageDecodeResult<PageBitmap>(null, false)
    ) }
    LaunchedEffect(key, retry) {
        if (key == null || file == null) {
            result = PageDecodeResult(null, false)
            return@LaunchedEffect
        }
        val cached = pageBitmapCache.get(key)
        if (cached != null) {
            result = PageDecodeResult(cached, true)
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            try { decodePageBitmap(file.path, trim, page) } catch (_: Exception) { null }
        }
        if (decoded != null) pageBitmapCache.put(key, decoded)
        result = PageDecodeResult(decoded, true)
    }
    return result
}

/**
 * Which way a released drag turns the page: +1 next, -1 previous, 0 no turn.
 *
 * The page has to travel a share of its own width, not a fixed dp. The old 56dp threshold turned a
 * page on a short flick and refused a long slow drag that covered more of the screen; and because
 * nothing moved under the finger there was no way to feel when the turn would happen. Positive
 * [dragPx] means the content moved right; in an Arabic book the next page is the one on the left, so
 * the finger travels right to bring it in, and English reads the other way. Pure, so the rule is
 * unit-tested without Compose ([MushafPageTurnTest]).
 */
internal fun pageTurnFor(dragPx: Float, widthPx: Float, rtl: Boolean): Int {
    if (widthPx <= 0f) return 0
    val threshold = widthPx * PAGE_TURN_FRACTION
    if (dragPx >= threshold) return if (rtl) 1 else -1
    if (dragPx <= -threshold) return if (rtl) -1 else 1
    return 0
}

/** Share of the page's width a drag must travel to turn it: ~65dp on a 360dp-wide phone. */
internal const val PAGE_TURN_FRACTION = 0.18f

/**
 * Crops [source] to the bounding box of its dark ink plus a 1.5% safety
 * margin, so the gilded frame is never cut. Falls back to the old top-54%
 * crop when no ink is found or the ink spans nearly the whole sheet (the
 * trim would gain nothing). Scans every 4th pixel: the frame and text are
 * thick enough that nothing printed is missed.
 */
private fun trimToInk(source: android.graphics.Bitmap): TrimmedPage {
    // Blank rows at the top and the bottom only (main, 24 Dec). The sides are never touched: the sheet's frame
    // is part of the page, and the width the person sees comes from Fit, not from a crop.
    // A row is blank only when every sampled pixel on it is paper - one pixel of ink keeps the row.
    val step = 2
    fun rowHasInk(y: Int): Boolean {
        var x = 0
        while (x < source.width) {
            val px = source.getPixel(x, y)
            val lum = (android.graphics.Color.red(px) * 299 +
                android.graphics.Color.green(px) * 587 +
                android.graphics.Color.blue(px) * 114) / 1000
            if (lum < 190) return true
            x += step
        }
        return false
    }
    var top = 0
    while (top < source.height && !rowHasInk(top)) top++
    // A page with no ink at all is not a page to trim: leave it exactly as it arrived.
    if (top >= source.height) return TrimmedPage(source, 0, 0)
    var bottom = source.height - 1
    while (bottom > top && !rowHasInk(bottom)) bottom--
    // 1% of the sheet kept above and below the ink, so the trim never touches a stroke's own breathing room.
    val margin = (source.height * 0.01f).toInt()
    val y0 = (top - margin).coerceAtLeast(0)
    val y1 = (bottom + 1 + margin).coerceAtMost(source.height)
    // Anything past 45% of the sheet is not a margin, it is the page: leave it whole rather than scale a page
    // that would then jump against its neighbours. No aggressive trimming on the Quran.
    if ((y1 - y0) < source.height * 0.55f) return TrimmedPage(source, 0, 0)
    if (y0 == 0 && y1 == source.height) return TrimmedPage(source, 0, 0)
    return TrimmedPage(
        android.graphics.Bitmap.createBitmap(source, 0, y0, source.width, y1 - y0), 0, y0
    )
}

/**
 * Pure ContentScale.Fit mapping: a tap offset in the image composable's
 * layout coordinates → the tapped point in bitmap-pixel coordinates.
 * The bitmap is drawn centred inside the layout at Fit scale, so the
 * displayed page is a centred rect smaller than the layout whenever the
 * aspects differ; a tap in the letterbox margin is OUTSIDE the page and
 * returns null — never clamped into a wrong ayah. Pure (and internal)
 * so the math is unit-testable without Compose.
 */
internal fun fitTapToBitmapPx(
    offset: Offset,
    layoutWidth: Int,
    layoutHeight: Int,
    bitmapWidth: Int,
    bitmapHeight: Int
): Offset? {
    if (layoutWidth <= 0 || layoutHeight <= 0) return null
    if (bitmapWidth <= 0 || bitmapHeight <= 0) return null
    val scale = minOf(
        layoutWidth.toFloat() / bitmapWidth,
        layoutHeight.toFloat() / bitmapHeight
    )
    val drawnWidth = bitmapWidth * scale
    val drawnHeight = bitmapHeight * scale
    val left = (layoutWidth - drawnWidth) / 2f
    val top = (layoutHeight - drawnHeight) / 2f
    val xInPage = offset.x - left
    val yInPage = offset.y - top
    if (xInPage < 0f || yInPage < 0f || xInPage > drawnWidth || yInPage > drawnHeight) return null
    return Offset(xInPage / scale, yInPage / scale)
}

/**
 * Hit-test a point on the PNG page image: map the tap through
 * [fitTapToBitmapPx], scale into the ayahinfo DB's native 1280x2071 space
 * ([MushafConfig.ARCHIVE_IMAGE_WIDTH] / [MushafConfig.ARCHIVE_IMAGE_HEIGHT]),
 * and ask [MushafReader.tapImageAt] for the ayah under the finger.
 * Returns the ayah's index into [ayahs], or null on a miss, a tap before
 * the page meta loads, or no DB on disk. This only FINDS the ayah — what
 * a hit MEANS (move the selection, seek while playing, nothing) is the
 * gesture handler's job, mirroring the Quran app, where the hit-test
 * (getAyahForPosition) and the dispatch (handleTouchEvent) are separate.
 *
 * The bitmap px are scaled into the DB space because archive pages are
 * 1280x2071, so the scale is 1.0 on the live path — but a probe-verified
 * per-page PNG at another width would otherwise hit-test in the wrong
 * space.
 *
 * NOTE: the mapping is verified from code only — the Fit rect math above
 * is exact for the layout the screen declares, but tap-to-ayah accuracy
 * (right ayah, no off-by-one-line drift, letterbox taps ignored) must be
 * confirmed by tapping real pages on a device before the gesture is
 * called done.
 */
private fun hitTestPageImage(
    offset: Offset,
    layoutSize: IntSize,
    bitmapWidth: Int,
    bitmapHeight: Int,
    fullBitmapHeight: Int = bitmapHeight,
    fullBitmapWidth: Int = bitmapWidth,
    cropLeft: Int = 0,
    cropTop: Int = 0,
    reader: MushafReader,
    expectedPage: Int,
    ayahs: List<MushafAyahinfo.PageAyah>
): Int? {
    val bitmapPx = fitTapToBitmapPx(
        offset = offset,
        layoutWidth = layoutSize.width,
        layoutHeight = layoutSize.height,
        bitmapWidth = bitmapWidth,
        bitmapHeight = bitmapHeight
    ) ?: return null
    val xDb = (cropLeft + bitmapPx.x) * (MushafConfig.ARCHIVE_IMAGE_WIDTH.toFloat() / fullBitmapWidth)
    val yDb = (cropTop + bitmapPx.y) * (MushafConfig.ARCHIVE_IMAGE_HEIGHT.toFloat() / fullBitmapHeight)
    val hit = reader.tapImageAt(xDb, yDb, expectedPage) ?: return null
    return ayahs.indexOfFirst { it.sura == hit.sura && it.numberInSurah == hit.ayah }
        .takeIf { it >= 0 }
}

/** Copy the selected ayah(s) as plain text to the clipboard. */
private fun copyAyahs(
    context: Context,
    ayahs: List<MushafAyahinfo.PageAyah>,
    range: IntRange
) {
    val text = selectionShareText(ayahs, range)
    if (text.isEmpty()) return
    val clipboard =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(WorshipChrome.tr("آية"), text))
    // Copying is invisible by nature, so it says it happened (Claude's review, item 7).
    Toast.makeText(context, WorshipChrome.tr("تم النسخ"), Toast.LENGTH_SHORT).show()
}

