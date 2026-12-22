package eg.rafeeq.app.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The «اسأل رفيق» pill's state, kept above the screen that owns its behaviour (22 Dec).
 *
 * The pill used to be composed inside home's content and pushed into the band with `offset(y = FAB_BAND_DP)`. The
 * shell draws that band AFTER the content, so the pill's pixels were the band's colour: the accessibility tree had
 * it at [978,2016][1122,2160] — exactly where it belongs — while the frame showed the background (473, 01b and
 * 01c). Nothing inside the content can be drawn over the band, so the shell draws it now.
 *
 * Home still owns every decision: what is on screen, how far it has scrolled, and whether the pill should show at
 * all. It publishes that here; the shell reads it, draws the pill in the band, and hands the tap back through
 * [request], which HomeRoute turns into its ask sheet. One owner, one drawing site.
 */
object AskPill {

    /** Home's scroll offset in pixels, straight from its scroll state. */
    var scrollPx by mutableStateOf(0f)

    /** Whether home can scroll at all; a home that fits shows the pill at once. */
    var scrollable by mutableStateOf(false)

    /** Home's own override, passed straight through. */
    var forceVisible by mutableStateOf<Boolean?>(null)

    /** Whether home is on screen with an ask section: the only case the shell draws a pill for. */
    var shown by mutableStateOf(false)

    /** A tap on the shell's pill. A nonce, not a flag, so two taps in a row both land. */
    var tap by mutableStateOf(0L)
        private set

    fun request() { tap = System.nanoTime() }
}
