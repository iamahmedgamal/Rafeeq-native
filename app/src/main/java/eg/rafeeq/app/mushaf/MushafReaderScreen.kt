package eg.rafeeq.app.mushaf

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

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
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.theme.RafeeqType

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
    tafsir: MushafTafsirRepository? = null
) {
    val context = LocalContext.current
    var brightness by remember(state.page) {
        mutableStateOf(settings.brightness.toFloat())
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
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    val ayahs = state.meta?.ayahs.orEmpty()
    // Ahmed: Mushaf is literal full-screen — system bars hidden while the
    // reader is composed, restored on leave. The page Box below takes no
    // insets padding at all, so the page image fills the physical screen
    // and nothing is eaten at the edges; only the chrome rows pad for the
    // bars (zero while hidden, correct if a swipe reveals them).
    eg.rafeeq.app.ui.ImmersiveSystemBars()
    Column(modifier = modifier.fillMaxSize()) {
        // Top bar: where am I. One line, no clutter. Hidden with the
        // chrome (tap the page to bring it back).
        if (chromeVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val meta = state.meta
                Text(
                    text = meta?.firstSurahNameAr?.takeIf { it.isNotEmpty() }
                        ?: "سورة ${MushafConfig.surahForPage(state.page)}",
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(text = "صفحة ${state.page} · جزء ${MushafConfig.juzForPage(state.page)}", fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), maxLines = 1, softWrap = false)
            }
        }

        // The page itself.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when (state.pageState) {
                MushafReader.PageState.LOADING -> Text("جارٍ تحميل الصفحة…", fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                MushafReader.PageState.OFFLINE_EMPTY -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "لا توجد صفحات محفوظة بعد. حمّل المصحف أول مرة من الإنترنت.",
                        modifier = Modifier.padding(horizontal = 24.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                    Button(onClick = { reader.openPage(state.page) }) { Text("حاول تاني") }
                }
                MushafReader.PageState.ERROR -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "تعذّر تحميل الصفحة. تحقّق من الاتصال وحاول مرة أخرى.",
                        modifier = Modifier.padding(horizontal = 24.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                    Button(onClick = { reader.openPage(state.page) }) { Text("حاول تاني") }
                }
                MushafReader.PageState.READY -> {
                    val file = state.pageFile
                    if (file != null && state.format == MushafPageFormat.PNG) {
                        // Item 18 (2026-12-09): the matrix takes the live slider value, so the page dims
                        // while dragging — the persisted value only lands on release.
                        val bitmap = remember(file, settings.mode) {
                            BitmapFactory.decodeFile(file.path)
                        }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "صفحة ${state.page} من المصحف",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onSizeChanged { pageImageSize = it }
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
                                                // space (or without the DB)
                                                // is a no-op: nothing to
                                                // select, and no "download
                                                // files" dialog — the
                                                // native auto-fetches the
                                                // DB (see KDoc).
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
                            Text("تعذّر عرض الصفحة. ستُعاد محاولتها تلقائياً.", fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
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
                                modifier = Modifier.fillMaxSize(),
                                contentDescription = "صفحة ${state.page} من المصحف"
                            )
                        } else {
                            Text("تعذّر عرض الصفحة. ستُعاد محاولتها تلقائياً.", fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                        }
                    } else {
                        Text("صفحة ${state.page} — جارٍ تجهيز العرض…", fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                    }
                }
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
                    Text("استمع من هنا")
                }
                if (tafsir != null) {
                    OutlinedButton(
                        onClick = {
                            tafsirTargetIndex = first
                            tafsirOpen = true
                        }
                    ) {
                        Text("تفسير")
                    }
                }
                OutlinedButton(
                    onClick = { shareAyahs(context, ayahs, selectionRange) }
                ) {
                    Text("مشاركة")
                }
                OutlinedButton(
                    onClick = { copyAyahs(context, ayahs, selectionRange) }
                ) {
                    Text("نسخ")
                }
                TextButton(onClick = { selection = null }) {
                    Text("إلغاء التحديد")
                }
            }
        }

        // Ayah list (the no-DB path, and the accessible path with a DB).
        // Hidden with the chrome; tap the page to bring it back.
        if (chromeVisible && ayahs.isNotEmpty()) {
            LazyColumn(modifier = Modifier.weight(1f)) {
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
                        Text(text = "آية ${ayah.numberInSurah}", fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Control strip: tafsir + one play/stop toggle + play-from-page-start.
        // Hidden with the chrome; tap the page to bring it back.
        if (chromeVisible) {
            Column(modifier = Modifier.navigationBarsPadding().padding(12.dp)) {
                if (tafsir != null) {
                    OutlinedButton(
                        onClick = {
                            tafsirTargetIndex = state.activeAyahIndex
                            tafsirOpen = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تفسير آيات هذه الصفحة")
                    }
                }
                if (!state.isPlaying && ayahs.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { reader.playFromPageStart() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تشغيل من أول هذه الصفحة")
                    }
                }
                Button(
                    onClick = { reader.togglePlayback() },
                    enabled = state.isPlaying || ayahs.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.isPlaying) "إيقاف التلاوة" else "استماع للتلاوة")
                }
                // Brightness: 50–100, step 5, % shown. Dims/restores the page
                // inside the chosen mode only.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("سطوع الصفحة", fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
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
                    Text("${brightness.toInt()}٪", fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
                }
                // Resume line: only when the person actually read something.
                val resume = settings.readResume()
                if (resume != null && resume.page != state.page) {
                    OutlinedButton(
                        onClick = { reader.openPage(resume.page) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("كمّل من هنا — صفحة ${resume.page}")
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
            onDismiss = { tafsirOpen = false }
        )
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
                    ?: "سورة ${MushafConfig.surahForPage(state.page)}"
                Text("تفسير آيات صفحة ${state.page} ($surahName)", Modifier.weight(1f).padding(end = 8.dp), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                TextButton(onClick = onDismiss) {
                    Text("إغلاق")
                }
            }
            Text(
                text = "اضغط على أي آية للاستماع لتلاوتها مباشرة بصوت القارئ المختار",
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
                            Button(onClick = { /* already selected */ }) {
                                Text(ed.nameAr)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    tafsir.edition = ed
                                    tafsir.load(state.page)
                                }
                            ) {
                                Text(ed.nameAr)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { reader.openPage(state.page - 1) },
                        enabled = state.page > 1
                    ) {
                        Text("ص ${state.page - 1}")
                    }
                    OutlinedButton(
                        onClick = { reader.openPage(state.page + 1) },
                        enabled = state.page < MushafConfig.TOTAL_PAGES
                    ) {
                        Text("ص ${state.page + 1}")
                    }
                }
            }
            when (val s = tafsirState) {
                MushafTafsirRepository.State.Loading -> {
                    Text(
                        text = "جاري تحميل تفسير الصفحة ${state.page}...",
                        modifier = Modifier.padding(vertical = 32.dp),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)
                    )
                }
                MushafTafsirRepository.State.Error -> {
                    Text(
                        text = "تعذّر جلب التفسير حالياً — تأكد من الاتصال بالإنترنت لمرة واحدة ليتم حفظه تلقائياً.",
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
                                    Text("${item.surahNameAr} · آية ${item.numberInSurah}", Modifier.weight(1f).padding(end = 8.dp), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                                    val ayahIndex = state.meta?.ayahs?.indexOfFirst {
                                        it.sura == item.sura &&
                                            it.numberInSurah == item.numberInSurah
                                    } ?: -1
                                    if (ayahIndex >= 0) {
                                        OutlinedButton(
                                            onClick = { reader.playAyahAt(ayahIndex) }
                                        ) {
                                            Text("استمع للآية")
                                        }
                                    }
                                }
                                if (item.uthmaniText.isNotEmpty()) {
                                    Text(item.uthmaniText, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title))
                                }
                                Text(item.tafsirText, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Converts android.graphics.ColorMatrix to the Compose ColorMatrix. */
private fun android.graphics.ColorMatrix.toComposeColorMatrix(): ColorMatrix {
    val values = this.array
    return ColorMatrix(values)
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
    val xDb = bitmapPx.x * (MushafConfig.ARCHIVE_IMAGE_WIDTH.toFloat() / bitmapWidth)
    val yDb = bitmapPx.y * (MushafConfig.ARCHIVE_IMAGE_HEIGHT.toFloat() / bitmapHeight)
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
            "${ayah.text}\n(سورة ${ayah.surahNameAr}، آية ${ayah.numberInSurah})"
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
    context.startActivity(Intent.createChooser(sendIntent, "مشاركة الآية"))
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
    clipboard.setPrimaryClip(ClipData.newPlainText("آية", text))
}
