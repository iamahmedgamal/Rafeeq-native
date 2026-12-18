package eg.rafeeq.app.mushaf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Draws a parsed Mushaf SVG page on a Compose [Canvas] — the native
 * replacement for the reader's SVG placeholder. No WebView, no new
 * dependency.
 *
 * BRIGHTNESS / MODE (kept working, same rule as the PNG path): the page
 * is drawn with the fills of [MushafSvgParser.SvgDocument] transformed
 * through [MushafSettings.pageColorMatrix] — exactly the matrix the PNG
 * path applies as a colour filter. Transforming each solid fill through
 * the matrix is equivalent to filtering the whole rasterised page,
 * because the page is solid fills on a flat background:
 *  - day:   fills dimmed by brightness(b/100);
 *  - night: ink inverts towards light-on-dark and the page background
 *    (drawn first, as transformed white) goes dark;
 *  - sepia: fills and background take the sepia tint.
 * The slider therefore dims/restores the page inside the chosen mode,
 * exactly as [MushafReaderScreen] documents, and never changes the
 * mode by itself.
 *
 * The matrix values are taken from android.graphics.ColorMatrix, whose
 * components are in the 0..255 scale (see [MushafSettings]: the invert
 * offset is `255f * amount`). [transformArgbWithMatrix] applies them in
 * that scale — it does NOT assume the Compose ColorMatrix 0..1 scale,
 * so it stays correct regardless of how the PNG path converts the
 * matrix.
 *
 * FRAMING: the document's [MushafSvgParser.SvgDocument.frame] (ink box
 * + padding, computed by the parser to mirror Phase 1 `cropMushafSvg`)
 * is fitted into the Canvas with [androidx.compose.ui.layout.ContentScale]
 * Fit semantics — centred, never stretched or cropped.
 */
@Composable
fun SvgPageImage(
    svgText: String,
    settings: MushafSettings,
    brightness: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    // Parse once per page text; a brightness drag must never re-parse.
    val document = remember(svgText) {
        try {
            MushafSvgParser.parse(svgText)
        } catch (_: Exception) {
            null
        }
    }
    if (document == null) {
        Box(modifier = modifier) {
            Text(WorshipChrome.tr("تعذّر عرض الصفحة. ستُعاد محاولتها تلقائياً."))
        }
        return
    }
    // The live slider value drives the matrix, so the page dims while
    // dragging — the persisted value only lands on release (same rule as
    // the PNG branch in MushafReaderScreen).
    val matrixValues = remember(settings.mode, brightness) {
        settings.pageColorMatrix(brightnessOverride = brightness).array
    }
    // One line per page so a screenshot round can quote the numbers that
    // framed it (viewBox, frame, ops) instead of guessing from pixels.
    androidx.compose.runtime.LaunchedEffect(document) {
        val f = document.frame
        val v = document.viewBox
        android.util.Log.i(
            "RafeeqMushaf",
            "svg frame=" + f.x + "," + f.y + " " + f.width + "x" + f.height +
                " viewBox=" + v.x + "," + v.y + " " + v.width + "x" + v.height +
                " ops=" + document.ops.size
        )
    }
    val fillColors = remember(document, matrixValues) {
        document.ops.map { transformArgbWithMatrix(matrixValues, it.fillArgb) }
    }
    val backgroundColor = remember(matrixValues) {
        transformArgbWithMatrix(matrixValues, 0xFFFFFFFF.toInt())
    }
    Canvas(
        modifier = modifier.semantics {
            if (contentDescription != null) this.contentDescription = contentDescription
        }
    ) {
        val frame = document.frame
        val scale = minOf(size.width / frame.width, size.height / frame.height)
        val dx = (size.width - frame.width * scale) / 2f
        val dy = (size.height - frame.height * scale) / 2f
        withTransform({
            translate(dx, dy)
            scale(scale, scale)
            translate(-frame.x, -frame.y)
        }) {
            // Flat page background first (white in day mode, dark in night
            // mode through the same matrix). A background rect inside the
            // SVG itself, if present, draws over this with the same
            // transformed colour — harmless.
            drawRect(
                color = backgroundColor,
                topLeft = Offset(frame.x, frame.y),
                size = Size(frame.width, frame.height)
            )
            for ((index, op) in document.ops.withIndex()) {
                drawPath(path = op.path, color = fillColors[index])
            }
        }
    }
}

/**
 * Applies a 4x5 android.graphics.ColorMatrix (components in the 0..255
 * scale, translation column likewise) to one ARGB colour and returns the
 * result as a Compose [Color]. Used for the SVG fills and the page
 * background so the renderer honours the same matrix as the PNG path.
 */
internal fun transformArgbWithMatrix(values: FloatArray, argb: Int): Color {
    val a = (argb ushr 24 and 0xFF).toFloat()
    val r = (argb shr 16 and 0xFF).toFloat()
    val g = (argb shr 8 and 0xFF).toFloat()
    val b = (argb and 0xFF).toFloat()
    fun row(o: Int): Float =
        (values[o] * r + values[o + 1] * g + values[o + 2] * b + values[o + 3] * a + values[o + 4])
            .coerceIn(0f, 255f) / 255f
    return Color(red = row(0), green = row(5), blue = row(10), alpha = row(15))
}
