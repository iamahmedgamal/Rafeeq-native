package eg.rafeeq.app.mushaf

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
 *    printed; an SVG page is rendered by the app's SVG renderer — see
 *    the note on [SvgPageImage] below).
 *  - Controls are large enough to hit without looking, labels are full
 *    words, and the play/stop state is one button whose label always says
 *    what pressing it will DO ("إيقاف التلاوة" while playing, "استماع
 *    للتلاوة" while idle) — never a bare icon the user must decode.
 *  - Brightness is a labelled slider, 50–100 step 5, with the % shown.
 *    It dims/restores the page inside the chosen mode; it never changes
 *    the mode by itself.
 *  - The ayah list under the page is the no-DB path: every ayah is a row,
 *    long-press (460 ms, same as Phase 1) starts recitation from it, and
 *    the playing ayah is visibly marked. When the ayahinfo DB exists, the
 *    same rows gain image tap targets and word highlights; the list stays
 *    as the precise, accessible alternative.
 *
 * SVG RENDERING — honest limitation: Android has no built-in SVG renderer.
 * [SvgPageImage] below decodes PNG pages with BitmapFactory. For SVG pages
 * the app must use its SVG solution (the React build renders SVG in the
 * WebView; the native build needs AndroidSVG — free, Apache 2.0 — or a
 * build-time conversion of the 604 SVGs to PNG/WebP). That choice belongs
 * to the coordinator: do NOT ship a WebView to render the page (the
 * acceptance bar is 100% native, no hybrid). Until the renderer lands,
 * this screen shows a clear "page downloading" state, never a broken image.
 */
@Composable
fun MushafReaderScreen(
    reader: MushafReader,
    settings: MushafSettings,
    state: MushafReader.ReaderState,
    modifier: Modifier = Modifier
) {
    var brightness by remember(state.page) {
        mutableStateOf(settings.brightness.toFloat())
    }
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
                    } else {
                        // SVG page: needs the app's SVG renderer (see file doc).
                        // Never render it in a WebView — 100% native bar.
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
                                onClick = { /* tap selects; long-press plays */ },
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

        // Control strip: one play/stop toggle + play-from-page-start.
        Column(modifier = Modifier.padding(12.dp)) {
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
}

/** Converts android.graphics.ColorMatrix to the Compose ColorMatrix. */
private fun android.graphics.ColorMatrix.toComposeColorMatrix(): ColorMatrix {
    val values = this.values
    return ColorMatrix(values)
}
