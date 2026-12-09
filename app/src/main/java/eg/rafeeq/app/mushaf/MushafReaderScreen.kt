package eg.rafeeq.app.mushaf

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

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
 *    long-press (460 ms, same as Phase 1) starts recitation from it, and
 *    the playing ayah is visibly marked. When the ayahinfo DB exists, the
 *    same rows gain image tap targets and word highlights; the list stays
 *    as the precise, accessible alternative. Tapping a row (not
 *    long-pressing it) opens the tafsir sheet at that ayah.
 *  - Tafsir lives in a bottom sheet, ported from Worship.jsx: one card
 *    per ayah (surah · آية n, Uthmani text, tafsir text, "استمع للآية"),
 *    edition switcher (الميسر / الجلالين), prev/next-page buttons.
 *    No source line in the sheet — sources live only in the Profile
 *    «مصادر المعلومات» tab, which already lists both tafsir editions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MushafReaderScreen(
    reader: MushafReader,
    settings: MushafSettings,
    state: MushafReader.ReaderState,
    modifier: Modifier = Modifier,
    /** Null until the host wires a [MushafTafsirRepository]; the tafsir button hides then. */
    tafsir: MushafTafsirRepository? = null
) {
    var brightness by remember(state.page) {
        mutableStateOf(settings.brightness.toFloat())
    }
    var tafsirOpen by remember { mutableStateOf(false) }
    var tafsirTargetIndex by remember { mutableStateOf(0) }
    Column(modifier = modifier.fillMaxSize()) {
        // Top bar: where am I. One line, no clutter.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val meta = state.meta
            Text(
                text = meta?.firstSurahNameAr?.takeIf { it.isNotEmpty() }
                    ?: "سورة ${MushafConfig.surahForPage(state.page)}"
            )
            Text(text = "صفحة ${state.page} · جزء ${MushafConfig.juzForPage(state.page)}")
        }

        // The page itself.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when (state.pageState) {
                MushafReader.PageState.LOADING -> Text("جارٍ تحميل الصفحة…")
                MushafReader.PageState.OFFLINE_EMPTY -> Text(
                    "لا توجد صفحات محفوظة بعد. حمّل المصحف أول مرة من الإنترنت."
                )
                MushafReader.PageState.ERROR -> Text(
                    "تعذّر تحميل الصفحة. تحقّق من الاتصال وحاول مرة أخرى."
                )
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
                                modifier = Modifier.fillMaxSize(),
                                colorFilter = ColorFilter.colorMatrix(
                                    settings.pageColorMatrix(brightnessOverride = brightness.toInt())
                                        .toComposeColorMatrix()
                                )
                            )
                        } else {
                            Text("تعذّر عرض الصفحة. ستُعاد محاولتها تلقائياً.")
                        }
                    } else if (file != null && state.format == MushafPageFormat.SVG) {
                        // SVG page: drawn natively by SvgPageImage (parsed
                        // paths on a Canvas — no WebView). The cached file
                        // is ~200 KB of text; read once per page file.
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
                            Text("تعذّر عرض الصفحة. ستُعاد محاولتها تلقائياً.")
                        }
                    } else {
                        Text("صفحة ${state.page} — جارٍ تجهيز العرض…")
                    }
                }
            }
        }

        // Ayah list (the no-DB path, and the accessible path with a DB).
        val ayahs = state.meta?.ayahs.orEmpty()
        if (ayahs.isNotEmpty()) {
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(ayahs) { index, ayah ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    // Tap opens the tafsir sheet at this
                                    // ayah; long-press still plays it.
                                    if (tafsir != null) {
                                        tafsirTargetIndex = index
                                        tafsirOpen = true
                                    }
                                },
                                onLongClick = { reader.playAyahAt(index) }
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (index == state.activeAyahIndex && state.isPlaying) {
                                "▶ ${ayah.text}"
                            } else {
                                ayah.text
                            }
                        )
                        Text(text = "آية ${ayah.numberInSurah}")
                    }
                }
            }
        }

        // Control strip: tafsir + one play/stop toggle + play-from-page-start.
        Column(modifier = Modifier.padding(12.dp)) {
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
                Text("سطوع الصفحة")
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
                Text("${brightness.toInt()}٪")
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
        modifier = Modifier.fillMaxWidth()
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
                Text("تفسير آيات صفحة ${state.page} ($surahName)")
                TextButton(onClick = onDismiss) {
                    Text("إغلاق")
                }
            }
            Text(
                text = "اضغط على أي آية للاستماع لتلاوتها مباشرة بصوت القارئ المختار",
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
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
                        modifier = Modifier.padding(vertical = 32.dp)
                    )
                }
                MushafTafsirRepository.State.Error -> {
                    Text(
                        text = "تعذّر جلب التفسير حالياً — تأكد من الاتصال بالإنترنت لمرة واحدة ليتم حفظه تلقائياً.",
                        modifier = Modifier.padding(vertical = 24.dp)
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
                                    Text("${item.surahNameAr} · آية ${item.numberInSurah}")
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
                                    Text(item.uthmaniText)
                                }
                                Text(item.tafsirText)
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
    val values = this.values
    return ColorMatrix(values)
}
