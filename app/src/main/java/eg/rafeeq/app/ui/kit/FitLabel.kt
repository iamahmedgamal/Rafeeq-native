package eg.rafeeq.app.ui.kit

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp

/**
 * The one way a label that must never be cut picks its own size.
 *
 * Why this exists (main, 23 Dec): a truncated label is an acceptance failure in this app, and the same "shrink it
 * until it fits" idea grew in four places - the tab bar, the transit section tile, the weekday/Hijri band and the
 * home grid. Four copies of a measuring loop is four chances to get the shape wrong, and one of them was wrong: the
 * grid measured inside each tile from a `BoxWithConstraints` width while its row was measured with
 * `IntrinsicSize.Max`, the app hung its UI thread and never came back after a relaunch (67bfa19f, bisected against
 * 822e9e69 with the same harness). So the rule lives here, once, with the constraint that made it safe:
 *
 *  - the size is computed ONCE per [texts] and [roomPx], inside `remember`, and handed to the layout as a plain
 *    number - the layout never feeds the measurement back into itself;
 *  - [roomPx] must be a width the caller already knows and that does not change because of this label's size: the
 *    screen width minus the app's own tokens, or a cell width the row decides. Never a value read back from the
 *    very layout the result is about to change;
 *  - the size steps down until EVERY text in [texts] fits [maxLines] at it, so a row of labels draws at one size
 *    instead of five (muse, 22 Dec: no per-label shrink, one cap for the whole bar);
 *  - the floor is a RENDERED [floorDp] at any font scale, because a floor written in sp means something different
 *    at every scale (a flat 8.5sp floor stopped the loop above the size that fitted at 2.0x);
 *  - below the floor the label still draws - a size that is too small beats a letter that is missing.
 *
 * Cost: one pass over [texts] per distinct (texts, room, style, scale). Measured with the caller's own style, so the
 * answer is the font the screen actually draws: the first version of this measured a bare `TextStyle`, which fell
 * back to the platform font and called a label "fitted" while Alexandria ran 8px past its cell.
 */
@Composable
fun rememberFittedLabelSize(
    texts: List<String>,
    roomPx: Float,
    style: TextStyle = LocalTextStyle.current,
    startSp: Float = 12f,
    maxLines: Int = 1,
    floorDp: Float = 9f,
): Float {
    val measurer: TextMeasurer = rememberTextMeasurer()
    val scale = LocalDensity.current.fontScale
    val room = if (roomPx.isFinite() && roomPx > 0f) roomPx else 1f
    return remember(texts, room, style, startSp, maxLines, floorDp, scale) {
        var size = startSp
        val floor = floorDp / scale
        while (size > floor) {
            val fits = texts.all { text ->
                text.isEmpty() || !measurer.measure(
                    AnnotatedString(text),
                    style = style.copy(fontSize = size.sp),
                    maxLines = maxLines,
                    constraints = Constraints(maxWidth = room.toInt()),
                ).hasVisualOverflow
            }
            if (fits) break
            size = (size - 0.25f).coerceAtLeast(floor)
        }
        size
    }
}
