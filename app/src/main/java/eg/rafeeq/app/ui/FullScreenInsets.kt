package eg.rafeeq.app.ui

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier

/**
 * Edge-to-edge batch 4 (splash / login / barcode close / Pro / compass).
 *
 * Audit verdict behind this file: none of those five is a standalone
 * full-screen surface in the local tree today.
 * - Splash: no splash composable or theme locally; Android 12+ system
 *   splash from the launcher icon, nothing to pad.
 * - Login: SignedOutCard inside ProfileScreen inside ScreenScaffold
 *   (batch 2 coverage), Google-only, no text fields, no IME risk.
 * - Barcode: inline 260dp preview + close chip inside the products
 *   list inside ScreenScaffold (batch 2 coverage); not a full-screen
 *   camera surface, so the close chip needs no status clearance.
 * - Pro: banner/card/wall usages inside Profile accountTools; the
 *   pro/ui definitions are not in the local tree. No full-screen
 *   paywall exists locally.
 * - Compass: angle calc only, no screen yet; route names already
 *   reserved in AskFabScope.
 *
 * So instead of reshipping stale copies of those screens, this is the
 * one modifier a standalone surface uses the day it lands (full-screen
 * paywall, compass, perms gate, onboarding, a real splash): status +
 * navigation clearance, IME when it has text fields.
 *
 * Counted-once rule (batch 1): never apply this inside ScreenScaffold
 * or any parent that already pads system bars — that double-counts
 * the inset and opens a visible gap. Standalone root only.
 */
fun Modifier.fullScreenInsets(ime: Boolean = false): Modifier =
    this.statusBarsPadding()
        .navigationBarsPadding()
        .then(if (ime) Modifier.imePadding() else Modifier)

/** Pure clearance math for standalone surfaces, unit-tested. */
object StandaloneClearance {

    /** Breathing room between a bottom action and the nav bar. */
    const val BOTTOM_ACTION_GAP_DP = 16f

    /** Bottom action distance from the physical screen bottom. */
    fun bottomActionDp(navBarInsetDp: Float): Float =
        navBarInsetDp.coerceAtLeast(0f) + BOTTOM_ACTION_GAP_DP

    /**
     * Keyboard open: the action must clear whichever is taller, the
     * nav bar or the keyboard, plus the same gap. Insets are not
     * additive — the IME inset already includes the nav area.
     */
    fun bottomActionWithImeDp(navBarInsetDp: Float, imeInsetDp: Float): Float =
        maxOf(navBarInsetDp, imeInsetDp).coerceAtLeast(0f) + BOTTOM_ACTION_GAP_DP
}
