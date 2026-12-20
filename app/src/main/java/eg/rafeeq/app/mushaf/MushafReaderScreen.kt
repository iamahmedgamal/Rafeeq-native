@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.mushaf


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
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.ui.ltr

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
    /** The star when the page is marked: the app's brass, legible on paper and at night. */
    val brass: Color = Color(0xFFC9A227)
)

internal fun readerColors(mode: MushafSettings.ReaderMode): ReaderColors = when (mode) {
    MushafSettings.ReaderMode.DAY ->
        ReaderColors(Color(0xFFFFFDF7), Color(0xFF1A1A1A), Color(0xFF0E7C66))
    MushafSettings.ReaderMode.SEPIA ->
        ReaderColors(Color(0xFFF5E9D3), Color(0xFF2B1E12), Color(0xFF0E7C66))
    MushafSettings.ReaderMode.NIGHT ->
        // #091D20 = the app dark surface and the night page ground after
        // MushafSettings' floor lift (Ahmed, 2026-12-17) — never pure black.
        ReaderColors(Color(0xFF091D20), Color(0xFFE8F0EE), Color(0xFF9BE8C9))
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
 *    the precise, accessible alternative. (Word highlights are live at
 *    the store — [MushafReader.highlightsForPage] — but no overlay draws
 *    them on the page yet; that is separate UI work.)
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
 *    Differences from the Quran app, honestly noted: the native reader
 *    auto-fetches the ayahinfo DB from the archive, so there is no
 *    "download required files" dialog when the coordinates are missing —
 *    without the DB the hit-test returns null and the list + explicit
 *    play button stay the path. The selected ayah(s) are marked in the
 *    list (◆) — the screen draws no highlight overlay on the page
 *    itself yet (word highlights are live at the store only).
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
    onRetryAyahinfo: (() -> Unit)? = null
) {

    // Read once for the page-turn direction: an Arabic book turns the other way from an English one.
    val rtlLayout = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val context = LocalContext.current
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
    // Layout size of the page image, in px (onSizeChanged on the Image
    // below). The tap gesture maps through it — the page is letterboxed
    // inside it (ContentScale.Fit), so the raw tap offset is never an
    // image pixel. Plain remember, not keyed on the page: the size is
    // layout, not content, and onSizeChanged re-fires on any layout change.
    var pageImageSize by remember { mutableStateOf(IntSize.Zero) }
    var tafsirOpen by rememberSaveable { mutableStateOf(false) }
    var tafsirTargetIndex by rememberSaveable { mutableStateOf(0) }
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
    val effectiveChromeVisible = chromeVisible ||
        state.pageState == MushafReader.PageState.ERROR ||
        state.pageState == MushafReader.PageState.OFFLINE_EMPTY
    // The ayah list duplicates the printed page underneath it; shown by
    // default it stole ~176dp from the page and shrank it to a thumbnail
    // at the top of a dark void (Ahmed's video). It is opt-in now via the
    // «آيات الصفحة» toggle in the control strip — the accessible path and
    // the no-DB selection path stay one tap away, the page gets the height.
    var ayahsVisible by rememberSaveable { mutableStateOf(false) }
    // Reading mode is live state, not a dead setting: the top-bar button
    // cycles نهاري/ورقي/ليلي and persists through settings (the old reader
    // had this button; the new screen dropped it, so the night default
    // could never be changed from inside the reader).
    var mode by remember { mutableStateOf(settings.mode) }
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
        disabledContentColor = colors.ink.copy(alpha = 0.6f)
    )
    val ayahs = state.meta?.ayahs.orEmpty()
    // Ahmed: Mushaf is literal full-screen — system bars hidden while the
    // reader is composed, restored on leave. The page Box below takes no
    // insets padding at all, so the page image fills the physical screen
    // and nothing is eaten at the edges; only the chrome rows pad for the
    // bars (zero while hidden, correct if a swipe reveals them).
    eg.rafeeq.app.ui.ImmersiveSystemBars()
    // Opaque surface over the worship tab (see ReaderColors): nothing
    // underneath may show through, in any mode, chrome shown or hidden.
    androidx.compose.material3.Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.bg,
        contentColor = colors.ink
    ) {
    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        // Top bar: where am I. One line, no clutter. Hidden with the
        // chrome (tap the page to bring it back).
        if (effectiveChromeVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // The page image's own cartouche (سورة · صفحة · جزء) sits under this bar, and
                    // the two texts collided. An opaque bar separates them (2026-12-15).
                    .background(colors.bg)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onClose != null) {
                    // 40dp bordered chip with a clear chevron: a bare text
                    // label read as a caption, not a button (2026-12-18).
                    Row(
                        modifier = Modifier.heightIn(min = 48.dp)
                            .border(1.dp, colors.accentText.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .combinedClickable(onClick = onClose)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painterResource(
                                if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl)
                                    eg.rafeeq.app.R.drawable.lucide_chevron_right
                                else eg.rafeeq.app.R.drawable.lucide_chevron_left
                            ),
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(WorshipChrome.tr("رجوع"), color = colors.accentText, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), maxLines = 1, softWrap = false)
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
                    maxLines = 1,
                    softWrap = false,
                )
                Row(
                    modifier = Modifier.heightIn(min = 48.dp)
                        .border(1.dp, colors.accentText.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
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
                                MushafSettings.ReaderMode.DAY -> eg.rafeeq.app.R.drawable.lucide_sun
                                MushafSettings.ReaderMode.SEPIA -> eg.rafeeq.app.R.drawable.lucide_book_open
                                MushafSettings.ReaderMode.NIGHT -> eg.rafeeq.app.R.drawable.lucide_moon
                            }
                        ),
                        contentDescription = null,
                        tint = colors.accentText,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        when (mode) {
                            MushafSettings.ReaderMode.DAY -> WorshipChrome.tr("نهاري")
                            MushafSettings.ReaderMode.SEPIA -> WorshipChrome.tr("ورقي")
                            MushafSettings.ReaderMode.NIGHT -> WorshipChrome.tr("ليلي")
                        },
                        color = colors.accentText,
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                        maxLines = 1, softWrap = false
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
                        shape = RoundedCornerShape(13.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentText.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            painterResource(eg.rafeeq.app.R.drawable.lucide_download),
                            contentDescription = null,
                            tint = colors.accentText,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(WorshipChrome.tr("نزّلها"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // The page itself.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                // Letterbox shares the page ground; at night this is #091D20,
                // never a separate pure-black band above/below the page.
                .background(colors.bg),
            contentAlignment = Alignment.Center
        ) {
            when (state.pageState) {
                MushafReader.PageState.LOADING -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = colors.accentText)
                    Text(WorshipChrome.tr("جارٍ تحميل الصفحة…"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                }
                MushafReader.PageState.OFFLINE_EMPTY -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        WorshipChrome.tr("لا توجد صفحات محفوظة بعد. حمّل المصحف أول مرة من الإنترنت."),
                        modifier = Modifier.padding(horizontal = 24.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                    Button(onClick = { reader.openPage(state.page) }) { Text(WorshipChrome.tr("حاول تاني")) }
                }
                MushafReader.PageState.ERROR -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        WorshipChrome.tr("تعذّر تحميل الصفحة. تحقّق من الاتصال وحاول مرة أخرى."),
                        modifier = Modifier.padding(horizontal = 24.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                    Button(onClick = { reader.openPage(state.page) }) { Text(WorshipChrome.tr("حاول تاني")) }
                }
                MushafReader.PageState.READY -> {
                    val file = state.pageFile
                    if (file != null && state.format == MushafPageFormat.PNG) {
                        // Item 18 (2026-12-09): the matrix takes the live slider value, so the page dims
                        // while dragging — the persisted value only lands on release.
                        val fullBitmap = remember(file, mode) {
                            BitmapFactory.decodeFile(file.path)
                        }
                        // Page 1 (Al-Fatiha) is printed in the top half of the
                        // sheet; fitting the whole sheet left the text small
                        // at the top over a huge void (Ahmed's video,
                        // 2026-12-17). Crop the empty lower sheet for page 1
                        // only, so Fit enlarges and centres the text. Page
                        // 604 and every other page keep the full sheet.
                        // Page 1: trim to the printed content itself (ink
                        // bounding box + a safety margin), not a fixed 54%
                        // of the sheet. The fixed crop kept the blank sheet
                        // margin above the gilded cartouche, so the text sat
                        // small between two voids. Trimming to the ink keeps
                        // the whole frame (margin included), fills the width,
                        // and the offsets below keep tap-to-ayah exact.
                        val trimmed = remember(fullBitmap, state.page) {
                            if (fullBitmap != null && state.page == 1) trimToInk(fullBitmap)
                            else null
                        }
                        val bitmap = trimmed?.bitmap ?: fullBitmap
                        val cropLeft = trimmed?.left ?: 0
                        val cropTop = trimmed?.top ?: 0
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = WorshipChrome.tr("صفحة {page} من المصحف", mapOf("page" to (state.page))),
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
                                    .then(
                                        if (state.page == 1) Modifier.align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
                                            .padding(top = 8.dp)
                                        else Modifier.fillMaxSize()
                                    )
                                    .onSizeChanged { pageImageSize = it }
                                    // Turning the page by hand (Ahmed, 19 Dec: «السحب مش شغال خالص»). The reader had
                                    // taps and long-presses but no horizontal drag at all, so the only way to move
                                    // was the two small buttons at the bottom. A drag of 56dp or more turns the
                                    // page; anything shorter is a tap that was never meant as a swipe, and the
                                    // detector leaves taps to the gesture handler below.
                                    .pointerInput(state.page, rtlLayout) {
                                        var dragged = 0f
                                        val threshold = 56.dp.toPx()
                                        detectHorizontalDragGestures(
                                            onDragStart = { dragged = 0f },
                                            onDragEnd = {
                                                // In an Arabic book the next page is the one on the left, so the
                                                // finger travels right to bring it in; English reads the other way.
                                                val forward = if (rtlLayout) dragged >= threshold else dragged <= -threshold
                                                val backward = if (rtlLayout) dragged <= -threshold else dragged >= threshold
                                                if (forward) reader.nextPage() else if (backward) reader.previousPage()
                                                dragged = 0f
                                            },
                                            onDragCancel = { dragged = 0f },
                                            onHorizontalDrag = { _, amount -> dragged += amount },
                                        )
                                    }
                                    .pointerInput(bitmap, state.meta, state.isPlaying) {
                                        // Quran-app gestures (2026-12-10,
                                        // see the KDoc above): tap moves
                                        // the selection / seeks while
                                        // playing / toggles the chrome;
                                        // long-press selects (or extends
                                        // to a range); double-tap clears
                                        // the selection. detectTapGestures,
                                        // not combinedClickable — the
                                        // hit-test needs the exact point,
                                        // and combinedClickable carries
                                        // no tap position. Keyed on
                                        // (bitmap, state.meta,
                                        // state.isPlaying) so the
                                        // handler never runs with a stale
                                        // page, ayah list, or playback
                                        // state — the lambdas read the
                                        // live selection/chrome state
                                        // objects, but state.isPlaying
                                        // is a snapshot value and would
                                        // otherwise go stale after
                                        // playback starts.
                                        detectTapGestures(
                                            onTap = { offset ->
                                                val hitIndex = hitTestPageImage(
                                                    offset = offset,
                                                    layoutSize = pageImageSize,
                                                    bitmapWidth = bitmap.width,
                                                    bitmapHeight = bitmap.height,
                                                    fullBitmapHeight = fullBitmap?.height ?: bitmap.height,
                                                    fullBitmapWidth = fullBitmap?.width ?: bitmap.width,
                                                    cropLeft = cropLeft,
                                                    cropTop = cropTop,
                                                    reader = reader,
                                                    ayahs = state.meta?.ayahs.orEmpty()
                                                )
                                                when {
                                                    selection != null -> {
                                                        // Move the selection
                                                        // to the tapped ayah;
                                                        // a miss leaves the
                                                        // selection exactly
                                                        // where it was.
                                                        if (hitIndex != null) {
                                                            selection = hitIndex..hitIndex
                                                        }
                                                    }
                                                    state.isPlaying -> {
                                                        // Seek the recitation
                                                        // to the tapped ayah;
                                                        // a miss is a no-op.
                                                        if (hitIndex != null) {
                                                            reader.playAyahAt(hitIndex)
                                                        }
                                                    }
                                                    else -> {
                                                        // No selection, no
                                                        // recitation: toggle
                                                        // the chrome. Any tap
                                                        // counts, including
                                                        // the letterbox margin
                                                        // — hitTestPageImage
                                                        // returning null must
                                                        // not block it.
                                                        chromeVisible = !chromeVisible
                                                    }
                                                }
                                            },
                                            onLongPress = { offset ->
                                                val hitIndex = hitTestPageImage(
                                                    offset = offset,
                                                    layoutSize = pageImageSize,
                                                    bitmapWidth = bitmap.width,
                                                    bitmapHeight = bitmap.height,
                                                    fullBitmapHeight = fullBitmap?.height ?: bitmap.height,
                                                    fullBitmapWidth = fullBitmap?.width ?: bitmap.width,
                                                    cropLeft = cropLeft,
                                                    cropTop = cropTop,
                                                    reader = reader,
                                                    ayahs = state.meta?.ayahs.orEmpty()
                                                )
                                                if (hitIndex != null) {
                                                    selection = selection?.let { current ->
                                                        val anchor = current.first
                                                        minOf(anchor, hitIndex)..maxOf(
                                                            anchor,
                                                            hitIndex
                                                        )
                                                    } ?: (hitIndex..hitIndex)
                                                }
                                                // A long-press on empty
                                                // space is a no-op. Without
                                                // the DB the banner above
                                                // the page says why and
                                                // offers the one-time
                                                // download — never silent.
                                            },
                                            onDoubleTap = {
                                                // Clear the selection,
                                                // nothing else.
                                                selection = null
                                            }
                                        )
                                    },
                                colorFilter = ColorFilter.colorMatrix(
                                    settings.pageColorMatrix(brightnessOverride = brightness.toInt())
                                        .toComposeColorMatrix()
                                )
                            )
                        } else {
                            Text(WorshipChrome.tr("تعذّر عرض الصفحة. ستُعاد محاولتها تلقائياً."), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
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
                        val svgText = remember(file) {
                            try {
                                file.readText(Charsets.UTF_8)
                            } catch (_: Exception) {
                                null
                            }
                        }
                        if (svgText != null) {
                            SvgPageImage(
                                svgText = svgText,
                                settings = settings,
                                brightness = brightness.toInt(),
                                // Tap toggles the chrome on SVG too — without
                                // it an SVG page could neither go full-screen
                                // nor bring hidden chrome back.
                                // Same framing as the PNG path (2026-12-16):
                                // the frame is the whole page area, so the
                                // renderer fits the ink box inside the space
                                // that is actually above the control strip —
                                // never inside a taller frame that the strip
                                // would cover at the bottom.
                                modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                                    detectTapGestures(onTap = { chromeVisible = !chromeVisible })
                                },
                                contentDescription = WorshipChrome.tr("صفحة {page} من المصحف", mapOf("page" to (state.page)))
                            )
                        } else {
                            Text(WorshipChrome.tr("تعذّر عرض الصفحة. ستُعاد محاولتها تلقائياً."), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                        }
                    } else {
                        Text(WorshipChrome.tr("صفحة {page} — جارٍ تجهيز العرض…", mapOf("page" to (state.page))), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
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
                    maxLines = 1,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()) // edge-gate: allow the ayah selection actions scroll sideways by design, the half-visible action at the edge is the cue
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { reader.playAyahAt(first) }) {
                    Text(WorshipChrome.tr("استمع من هنا"))
                }
                if (tafsir != null) {
                    OutlinedButton(
                        onClick = {
                            tafsirTargetIndex = first
                            tafsirOpen = true
                        },
                        colors = outlinedColors
                    ) {
                        Text(WorshipChrome.tr("تفسير"))
                    }
                }
                OutlinedButton(
                    onClick = { shareAyahs(context, ayahs, selectionRange) },
                    colors = outlinedColors
                ) {
                    Text(WorshipChrome.tr("مشاركة"))
                }
                OutlinedButton(
                    onClick = { copyAyahs(context, ayahs, selectionRange) },
                    colors = outlinedColors
                ) {
                    Text(WorshipChrome.tr("نسخ"))
                }
                TextButton(onClick = { selection = null }, colors = ButtonDefaults.textButtonColors(contentColor = colors.accentText)) {
                    Text(WorshipChrome.tr("إلغاء التحديد"))
                }
            }
        }

        // Ayah list (the no-DB path, and the accessible path with a DB).
        // Hidden with the chrome; tap the page to bring it back.
        if (effectiveChromeVisible && ayahsVisible && ayahs.isNotEmpty()) {
            // Bounded, not weight(1f): an equal split with the page Box
            // shrank the printed page to half the screen and duplicated
            // its text underneath at the same visual weight. The page is
            // the screen; the list is a strip that scrolls inside itself.
            LazyColumn(
                // 160dp cap (video2): the list is opt-in now and the page
                // keeps the height; the strip scrolls inside itself.
                modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp),
                // Bottom clearance inside the list (report39): the last
                // ayah row can scroll clear of the bottom chrome instead
                // of sitting flush against it. The Ask circle itself
                // does not move — Ahmed, 2026-12-14; it hides only while
                // this reader is open (AppHost).
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 78.dp),
            ) {
                itemsIndexed(ayahs) { index, ayah ->
                    val isSelected = selectionRange != null && index in selectionRange
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    // Tap opens the tafsir sheet at this
                                    // ayah — the native equivalent of
                                    // the menu's Translation/Tafseer
                                    // action.
                                    if (tafsir != null) {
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
                                    selection = index..index
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                index == state.activeAyahIndex && state.isPlaying -> {
                                    "▶ ${ayah.text}"
                                }
                                isSelected -> "◆ ${ayah.text}"
                                else -> ayah.text
                            },
                            // Quran text: title size with 1.5x line height, so the
                            // Uthmani line never collides with itself.
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title)
                        )
                        Text(text = WorshipChrome.tr("آية {n}", mapOf("n" to (ayah.numberInSurah))), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), maxLines = 1, softWrap = false)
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
                        if (isRtl) eg.rafeeq.app.R.drawable.lucide_chevron_right
                        else eg.rafeeq.app.R.drawable.lucide_chevron_left,
                        enabled = state.page > 1, tint = colors.ink
                    ) { reader.previousPage() }
                    StripButton(
                        WorshipChrome.tr("التالي"),
                        if (isRtl) eg.rafeeq.app.R.drawable.lucide_chevron_left
                        else eg.rafeeq.app.R.drawable.lucide_chevron_right,
                        enabled = state.page < MushafConfig.TOTAL_PAGES, tint = colors.ink
                    ) { reader.nextPage() }
                    StripButton(
                        if (state.isPlaying) WorshipChrome.tr("إيقاف") else WorshipChrome.tr("استماع"),
                        if (state.isPlaying) eg.rafeeq.app.R.drawable.lucide_pause else eg.rafeeq.app.R.drawable.lucide_play,
                        enabled = state.isPlaying || ayahs.isNotEmpty(), tint = colors.ink
                    ) { reader.togglePlayback() }
                    StripButton(WorshipChrome.tr("تفسير"), eg.rafeeq.app.R.drawable.lucide_book_open,
                        enabled = tafsir != null, tint = colors.ink) {
                        tafsirTargetIndex = state.activeAyahIndex
                        tafsirOpen = true
                    }
                }
                // Secondary tools stay one tap away instead of making every
                // reading session start under two full rows of eight buttons.
                TextButton(
                    onClick = { moreControlsOpen = !moreControlsOpen },
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accentText),
                ) {
                    Text(
                        if (moreControlsOpen) WorshipChrome.tr("أقل") else WorshipChrome.tr("المزيد"),
                        fontSize = RafeeqType.body,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (moreControlsOpen) Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StripButton(if (ayahsVisible) WorshipChrome.tr("إخفاء") else WorshipChrome.tr("آيات"), eg.rafeeq.app.R.drawable.lucide_eye,
                        enabled = ayahs.isNotEmpty(), tint = colors.ink) { ayahsVisible = !ayahsVisible }
                    StripButton(WorshipChrome.tr("من الأول"), eg.rafeeq.app.R.drawable.lucide_refresh_cw,
                        enabled = !state.isPlaying && ayahs.isNotEmpty(), tint = colors.ink) { reader.playFromPageStart() }
                    StripButton(
                        if (markedPages.contains(state.page)) WorshipChrome.tr("معلّمة") else WorshipChrome.tr("علامة"),
                        eg.rafeeq.app.R.drawable.lucide_star,
                        tint = if (markedPages.contains(state.page)) colors.brass else colors.ink
                    ) {
                        markedPages = eg.rafeeq.app.worship.WirdResumeReader.toggleBookmark(bookmarkStore, state.page)
                    }
                    StripButton(WorshipChrome.tr("سطوع"), eg.rafeeq.app.R.drawable.lucide_sun,
                        tint = if (brightnessOpen) colors.accentText else colors.ink) { brightnessOpen = !brightnessOpen }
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
                            modifier = Modifier.weight(1f)
                        )
                        Text(WorshipChrome.tr("{n}٪", mapOf("n" to (brightness.toInt()))), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
                    }
                }
                // Resume line: only when the person actually read something.
                val resume = settings.readResume()
                if (resume != null && resume.page != state.page) {
                    OutlinedButton(
                        onClick = { reader.openPage(resume.page) },
                        colors = outlinedColors,
                        modifier = Modifier.fillMaxWidth()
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
    val listState = rememberLazyListState()
    var tafsirState by remember { mutableStateOf(tafsir.snapshot()) }
    // The repository emits from a worker thread; hand the state over to
    // the main thread before touching Compose state.
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(tafsir) {
        val listener = object : MushafTafsirRepository.Listener {
            override fun onTafsirChanged(s: MushafTafsirRepository.State) {
                mainHandler.post { tafsirState = s }
            }
        }
        tafsir.addListener(listener)
        onDispose { tafsir.removeListener(listener) }
    }
    LaunchedEffect(state.page) {
        tafsir.load(state.page)
    }
    val entries = (tafsirState as? MushafTafsirRepository.State.Ready)?.entries.orEmpty()
    LaunchedEffect(entries, targetIndex) {
        if (entries.isNotEmpty() && targetIndex in entries.indices) {
            listState.scrollToItem(targetIndex)
        }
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
                TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = colors.accentText)) {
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
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (ed in MushafTafsirRepository.EDITIONS) {
                        if (tafsir.edition.id == ed.id) {
                            // Selected edition: pressing re-reads it (a
                            // refresh), never a dead button.
                            Button(onClick = { tafsir.load(state.page) }) {
                                Text(ed.nameAr)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    tafsir.edition = ed
                                    tafsir.load(state.page)
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentText)
                            ) {
                                Text(ed.nameAr)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { reader.openPage(state.page - 1) },
                        enabled = state.page > 1,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentText)
                    ) {
                        Text(WorshipChrome.tr("ص {n}", mapOf("n" to (state.page - 1))))
                    }
                    OutlinedButton(
                        onClick = { reader.openPage(state.page + 1) },
                        enabled = state.page < MushafConfig.TOTAL_PAGES,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentText)
                    ) {
                        Text(WorshipChrome.tr("ص {n}", mapOf("n" to (state.page + 1))))
                    }
                }
            }
            when (val s = tafsirState) {
                MushafTafsirRepository.State.Loading -> {
                    Text(
                        text = WorshipChrome.tr("جاري تحميل تفسير الصفحة {page}...", mapOf("page" to (state.page))),
                        modifier = Modifier.padding(vertical = 32.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                }
                MushafTafsirRepository.State.Error -> {
                    Text(
                        text = WorshipChrome.tr("تعذّر جلب التفسير حالياً — تأكد من الاتصال بالإنترنت لمرة واحدة ليتم حفظه تلقائياً."),
                        modifier = Modifier.padding(vertical = 24.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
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
                                            onClick = { reader.playAyahAt(ayahIndex) },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentText)
                                        ) {
                                            Text(WorshipChrome.tr("استمع للآية"))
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
        modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = tint)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(label, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), maxLines = 1, softWrap = false)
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
 * Crops [source] to the bounding box of its dark ink plus a 1.5% safety
 * margin, so the gilded frame is never cut. Falls back to the old top-54%
 * crop when no ink is found or the ink spans nearly the whole sheet (the
 * trim would gain nothing). Scans every 4th pixel: the frame and text are
 * thick enough that nothing printed is missed.
 */
private fun trimToInk(source: android.graphics.Bitmap): TrimmedPage {
    val step = 4
    var minX = source.width; var minY = source.height; var maxX = -1; var maxY = -1
    var y = 0
    while (y < source.height) {
        var x = 0
        while (x < source.width) {
            val px = source.getPixel(x, y)
            val lum = (android.graphics.Color.red(px) * 299 +
                android.graphics.Color.green(px) * 587 +
                android.graphics.Color.blue(px) * 114) / 1000
            if (lum < 190) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            x += step
        }
        y += step
    }
    if (maxX < 0 || maxY - minY > source.height * 0.92f) {
        val cropH = (source.height * 0.54f).toInt().coerceIn(1, source.height)
        return TrimmedPage(
            android.graphics.Bitmap.createBitmap(source, 0, 0, source.width, cropH), 0, 0
        )
    }
    val marginX = (source.width * 0.015f).toInt()
    val marginY = (source.height * 0.015f).toInt()
    val left = (minX - marginX).coerceAtLeast(0)
    val top = (minY - marginY).coerceAtLeast(0)
    val right = (maxX + step + marginX).coerceAtMost(source.width)
    val bottom = (maxY + step + marginY).coerceAtMost(source.height)
    return TrimmedPage(
        android.graphics.Bitmap.createBitmap(source, left, top, right - left, bottom - top),
        left, top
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
    val hit = reader.tapImageAt(xDb, yDb) ?: return null
    return ayahs.indexOfFirst { it.sura == hit.sura && it.numberInSurah == hit.ayah }
        .takeIf { it >= 0 }
}

/**
 * Text shared/copied for a selection: the ayah text(s), each followed by
 * its surah + ayah number (the per-ayah surahNameAr comes from the page
 * meta, so a range spanning two surahs still cites each ayah right).
 * A range joins its ayahs with newlines. No link is appended — the
 * Quran app's "share link" needs a quran.com-style URL the native app
 * does not have, and inventing one would be worse than omitting it.
 */
private fun selectionShareText(
    ayahs: List<MushafAyahinfo.PageAyah>,
    range: IntRange
): String {
    return range
        .filter { it in ayahs.indices }
        .joinToString("\n") { i ->
            val ayah = ayahs[i]
            val surah = ayah.surahNameAr.removePrefix("سورة ").trim()
            val citation = WorshipChrome.tr(
                "(سورة {surah}، آية {n})",
                mapOf("surah" to surah, "n" to ayah.numberInSurah),
            )
            "${ayah.text}\n$citation"
        }
}

/** Share the selected ayah(s) as plain text (ACTION_SEND chooser). */
private fun shareAyahs(
    context: Context,
    ayahs: List<MushafAyahinfo.PageAyah>,
    range: IntRange
) {
    val text = selectionShareText(ayahs, range)
    if (text.isEmpty()) return
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    // No share target on the device is a dead button, not a crash.
    runCatching { context.startActivity(Intent.createChooser(sendIntent, WorshipChrome.tr("مشاركة الآية"))) }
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
}

