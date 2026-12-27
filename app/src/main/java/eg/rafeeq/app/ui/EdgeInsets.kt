package eg.rafeeq.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.ui.theme.LocalHostActivity

/** AppHost owns this visibility state; scrolling layouts reserve only the actual floating pill. */
val LocalFabContentClearance = androidx.compose.runtime.compositionLocalOf { true }

/**
 * Whether this screen reserves the floating pill's band at all - the pill is a feature here, not whether it happens
 * to be drawn right now (main, 28 Dec 2026). [LocalFabContentClearance] follows the pill's scroll visibility, and
 * using it for the CONTENT padding made the reserve collapse from 80dp to 24dp the moment the user scrolled, which
 * is exactly when a card slides under the pill. The content reserve reads this one and stays fixed; the visible band
 * keeps reading the scroll-following value, so the «strip of nothing» under the content (Ahmed, 22 Dec) does not
 * come back.
 */
val LocalFabBandReserved = androidx.compose.runtime.compositionLocalOf { true }

/**
 * Edge-to-edge batch 1 (home / Mushaf / header / Ask FAB), prepared ahead
 * of the targetSdk 35/36 bump: insets padding is safe to land first —
 * while the decor still fits system windows the reported insets are zero,
 * so nothing moves until enableEdgeToEdge() arrives with the SDK batch.
 *
 * The one rule every surface here follows: a system-bar inset is counted
 * exactly once. The tab bar pads itself by the navigation bar, the FAB
 * pads itself by the navigation bar, and home content clearance subtracts
 * the Scaffold bottom padding — nobody stacks two of those for one bar.
 */
object EdgeClearance {

    /** Ask circle geometry (Ahmed, recorded 7 Dec, confirmed 13 Dec):
     *  circular R logo, 44dp visual inside a 48dp touch target, physical
     *  right, low. No label pill — that was never his decision. */
    const val FAB_SIZE_DP = 44f
    const val FAB_TOUCH_DP = 48f

    /**
     * The bar's height only as a FALLBACK: the real number is measured from the composed bar (TabBarMetrics), because
     * the bar's height is its content and its labels are capped at 1.3x. At 1.3x the bar is about 62dp, so a pill
     * placed from this constant would sit on it (main's reviewer, 22 Dec). Nothing in the layout reads this except
     * when the bar has not been composed yet.
     */
    const val TAB_BAR_HEIGHT_DP = 58f
    /**
     * The gap the pill keeps above whatever the bar measures.
     *
     * 24dp, not 4 (main's review of Ahmed's video, 22 Dec): at 4 the pill read as part of the tab bar instead of a
     * button floating above it. The band grows with it - the pill stands in the band, so the last card still ends
     * above the pill rather than under it.
     */
    const val FAB_GAP_DP = 24f

    /**
     * The clearance R keeps above the last control (Muse, 24 Dec: «zero overlap at rest»). It is its own term, not a
     * fudge folded into the total: the band is clearance + touch + gap, and the test asserts that relationship so the
     * number cannot drift away from the rule that produces it. The old 72 was exactly this term missing — it left R
     * touching the last control instead of clearing it.
     */
    const val FAB_CLEARANCE_DP = 8f

    /**
     * Muse's ruling (24 Dec), in her own numbers: while R is visible the scrollable region ends at 652, so the
     * reserve is 8 of clearance plus 48 for R plus the 24 gap — 80, which puts the tab top at 732. With R hidden the
     * bound extends to 708, so the base gap alone is 24.
     */
    const val FAB_BAND_DP = FAB_CLEARANCE_DP + FAB_TOUCH_DP + FAB_GAP_DP

    /**
     * How much end space a FIXED element keeps clear of the floating pill (main, 23 Dec): the pill's touch width,
     * its 16dp end inset, and an 8dp gap - 72dp. A card can be scrolled out from under the pill, so a card needs
     * nothing; a control that never scrolls cannot, so it reserves this and wraps or ends before the pill. One
     * number, used by every fixed line, call to action and row, so there are no exceptions to remember.
     */
    const val FAB_END_RESERVE_DP = FAB_TOUCH_DP + 16f + 8f

    /**
     * The band the shell reserves under the content, and it follows the pill (muse, 23 Dec, final ruling): with the
     * pill on screen the band is [FAB_BAND_DP] — clearance, the 48dp touch target, and the 24dp gap, the same terms
     * the pill stands in. With the pill hidden — which is what scrolling down does — only the gap is left, not a
     * permanent 80dp of nothing.
     */
    const val FAB_BAND_NO_PILL_DP = FAB_GAP_DP

    fun fabBandFor(pillVisible: Boolean): Float = if (pillVisible) FAB_BAND_DP else FAB_BAND_NO_PILL_DP

    /**
     * Whether a screen reserves [FAB_BAND_DP] at all (Ahmed, 22 Dec: a strip under the content).
     *
     * The reservation exists for exactly one reason — the floating «اسأل رفيق» pill must not sit over content — so
     * it belongs exactly where that pill is drawn: home draws its own pill and reserves the same band, the
     * permissions intro has none, the Mushaf reader is a full-screen page the pill must not shrink, a
     * dashboard-disabled «ask» section has nothing to float, and the first-visit guide covers the pill while it is
     * open. The band is also what the pill stands in (see AskFab): with the band reserved, the pill sits between the
     * content and the tab bar instead of on top of a card (Ahmed, 22 Dec, 60-home and 71-night-home).
     */
    fun fabBandReserved(
        tab: String,
        mushafReaderOpen: Boolean,
        askEnabled: Boolean,
        tutorialOpen: Boolean,
    ): Boolean = tab != "perms" && !mushafReaderOpen && askEnabled && !tutorialOpen

    /**
     * Bottom padding for the pill the shell draws outside the Scaffold, so it stands above the bar instead of on it.
     * One function, called by the only line that places that pill, and tested: the padding is the measured bar plus
     * the gap, so a bigger font scale moves the pill with the bar. The dead pair this replaced (`fabBottomDp`,
     * `fabGapAboveTabBarDp`) was tested and never called, which is how the pill ended up on the bar while the tests
     * stayed green.
     */
    fun fabBottomPaddingDp(tabBarHeightDp: Float): Float =
        tabBarHeightDp.coerceAtLeast(0f) + FAB_GAP_DP

    /**
     * What the tab bar measured when it was last composed, in pixels. The bar writes it from
     * `onGloballyPositioned`; the shell reads it to place the pill. Zero before the first composition, which is why
     * the reader falls back to [TAB_BAR_HEIGHT_DP] rather than to nothing.
     */
    object TabBarMetrics {
        /** Snapshot state, not a plain var: the pill reads it during composition, so a plain field would keep the
         *  fallback for the first frame and never recompose (main's reviewer, 22 Dec). */
        var heightPx by androidx.compose.runtime.mutableIntStateOf(0)
    }

}

/**
 * Mushaf literal full-screen (Ahmed): no status-bar clock/battery/signal,
 * no nav bar, page image itself fills the screen. Hides both system bars
 * while composed, swipe from an edge reveals them transiently, and the
 * bars are restored on dispose so leaving the reader never strands the
 * rest of the app without them. Platform APIs only — no new dependency.
 * minSdk 26: WindowInsetsController from API 30, legacy flags below.
 */
@Composable
fun ImmersiveSystemBars(background: androidx.compose.ui.graphics.Color? = null) {
    val context = LocalContext.current
    // The Activity has to come from LocalHostActivity, not from LocalContext.
    //
    // MainActivity replaces LocalContext with a configuration context (createConfigurationContext,
    // so Material's own strings follow the app language), and that context is not a ContextWrapper
    // around the Activity: findActivity() walked a chain that does not exist, returned null, and
    // the whole effect fell through to the empty branch. Nothing was hidden — the status bar stayed
    // on screen over the Mushaf page (Ahmed, 21 Dec: «مفيش فول سكرين كامل البار باين فوق»).
    // Theme.kt hit the same trap for the bar colours and fixed it the same way (LocalHostActivity
    // is provided by MainActivity for exactly this reason).
    val host = LocalHostActivity.current
    // The bars are hidden once on entry, and a window that loses focus gives them back for good: the tafsir sheet,
    // a system dialog, or the app going to the background and returning all leave the status bar sitting over the
    // page until the reader is closed and reopened. Two observers re-apply the same hide — the window's own focus
    // (a dialog closing returns focus here) and ON_RESUME (coming back from the background). Muse's handover, 22
    // Dec, flagged this as the first thing Ahmed would notice, and it is logic, so it is fixed without a device.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(host, context, lifecycleOwner) {
        val activity = host ?: context.findActivity()
        val window = activity?.window
        if (window == null) {
            onDispose { }
        } else {
            val api30 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            // insetsController is null until the decor view is attached; the view's own controller
            // answers in that window, and on a cold first frame that is the only one available.
            val controller = if (api30) (window.insetsController ?: window.decorView.windowInsetsController) else null
            @Suppress("DEPRECATION")
            val previousUi = window.decorView.systemUiVisibility
            fun hideBars() {
                if (api30) {
                    controller?.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                } else {
                    @Suppress("DEPRECATION")
                    window.decorView.systemUiVisibility = previousUi or
                        View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                }
            }
            // Hiding the bars is not enough on its own below API 35: the app never enables edge-to-edge, so the
            // window is laid out BELOW the status bar, and hiding the bar leaves a hole where the system paints its
            // own black — measured on the API 34 emulator, 22 Dec: rows 0-135 of 61-mushaf were (0,0,0) over a
            // #091D20 page, and painting the decor changed nothing because the window does not cover that strip at
            // all. The window lays out behind the bars while the reader is composed, and is put back when it closes.
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
            if (api30) controller?.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            // The window's own background, not just the bars (22 Dec): with the bars hidden on API 34 the strip they
            // used to occupy showed the theme's window background, pure black over a #091D20 page (measured: rows
            // 0-135 of 61-mushaf were (0,0,0)). Theme.kt sets the decor colour only from API 35, so this is the one
            // place that covers every version the app runs on. Restored on dispose so the rest of the app is untouched.
            val previousDecor = if (background != null) window.decorView.background else null
            if (background != null) window.decorView.setBackgroundColor(background.toArgb())
            // The window did not cover the strip at all (22 Dec, build 472): decorFits=false AND a decor background
            // of the page colour still left rows 0-135 of 61-mushaf at (0,0,0), so nothing inside the app could paint
            // there. A window's default cutout mode never lets it extend into the display cutout, and the system
            // paints that area black: 135px at this density is 45dp, the cutout/status strip. While the reader is
            // composed the window extends into it; the previous mode comes back on dispose.
            val windowAttrs = window.attributes
            val previousCutoutMode = windowAttrs.layoutInDisplayCutoutMode
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                windowAttrs.layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                window.attributes = windowAttrs
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                windowAttrs.layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = windowAttrs
            }
            hideBars()
            val focusListener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
                if (focused) hideBars()
            }
            window.decorView.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
            val resumeObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) hideBars()
            }
            lifecycleOwner.lifecycle.addObserver(resumeObserver)
            onDispose {
                window.decorView.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
                lifecycleOwner.lifecycle.removeObserver(resumeObserver)
                if (background != null) window.decorView.background = previousDecor
                // The cutout mode goes back too, so every other screen keeps the window below the cutout.
                val restoreAttrs = window.attributes
                restoreAttrs.layoutInDisplayCutoutMode = previousCutoutMode
                window.attributes = restoreAttrs
                // Back to the layout every other screen expects: the window fits the system bars again.
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, true)
                if (api30) {
                    controller?.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                } else {
                    @Suppress("DEPRECATION")
                    window.decorView.systemUiVisibility = previousUi
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return ctx as? Activity
}
