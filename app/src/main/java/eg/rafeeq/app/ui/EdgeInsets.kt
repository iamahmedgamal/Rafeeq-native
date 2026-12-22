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
     * FAB bottom offset above the navigation-bar inset. The tab bar is
     * ~58dp tall above its own nav padding (3 indicator + 8 + 19 icon +
     * 4 + ~16 label + 8). It was 84 (~26dp gap over the tab bar); Ahmed
     * lowered it on 21 Dec because the button sat over a card's price chip
     * in the trains list: 72 leaves a 14dp gap at any nav-bar height —
     * gesture bar, 3-button, or none.
     */
    const val FAB_BOTTOM_OFFSET_DP = 72f
    /**
     * The bar's height only as a FALLBACK: the real number is measured from the composed bar (TabBarMetrics), because
     * the bar's height is its content and its labels are capped at 1.3x. At 1.3x the bar is about 62dp, so a pill
     * placed from this constant would sit on it (main's reviewer, 22 Dec). Nothing in the layout reads this except
     * when the bar has not been composed yet.
     */
    const val TAB_BAR_HEIGHT_DP = 58f
    /** The gap the pill keeps above whatever the bar measures. */
    const val FAB_GAP_DP = 4f

    /**
     * The band the shell reserves above the tab bar so no row can sit under the floating pill: the pill's
     * bottom offset plus its touch target, minus the bar the offset is measured from (72 + 48 - 58 = 62dp).
     * One number, one place — the shell and the tests read it here.
     */
    const val FAB_BAND_DP = FAB_BOTTOM_OFFSET_DP + FAB_TOUCH_DP - TAB_BAR_HEIGHT_DP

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

    /**
     * Scroll-content bottom padding so the last row can scroll clear of
     * the FAB: FAB offset + size + breathing gap, minus whatever bottom
     * padding the Scaffold already applied (tab bar + nav inset). Never
     * negative, never below the caller's minimum. Mirrors the formula
     * HomeScreen already uses with HomeModel.HomeLayout.bottomClearance.
     */
    /**
     * Bottom padding for a scrolling list that the FAB floats over: the
     * button's offset plus its touch target plus a breathing gap, so the
     * last row can be scrolled clear of it instead of sitting under it
     * (Ahmed, 21 Dec: «المحتوى لازم يقدر يهرب منه»).
     */
    const val FAB_CONTENT_CLEARANCE_DP = FAB_BOTTOM_OFFSET_DP + FAB_TOUCH_DP + 24f

    fun contentBottomClearanceDp(scaffoldBottomPaddingDp: Float, minDp: Float): Float {
        val needed = FAB_BOTTOM_OFFSET_DP + FAB_TOUCH_DP + 32f
        return (needed - scaffoldBottomPaddingDp.coerceAtLeast(0f)).coerceAtLeast(minDp)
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
