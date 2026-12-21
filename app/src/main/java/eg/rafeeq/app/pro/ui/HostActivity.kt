package eg.rafeeq.app.pro.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/**
 * The Activity a composable can hand to something that needs a real window — Play billing, a system-bar call.
 *
 * `LocalContext.current` is NOT the Activity in this app: `MainActivity` replaces it with a configuration context
 * (`createConfigurationContext`, so Material's own strings follow the app language), and that context is neither an
 * Activity nor a `ContextWrapper` around one. Walking the wrapper chain therefore returns null, which is how the
 * Mushaf lost its full screen and how the Play build's «اشترك» button reached
 * `IllegalStateException("تعذر فتح الدفع دلوقتي")` instead of the billing sheet (21 Dec).
 *
 * `MainActivity` provides [eg.rafeeq.app.ui.theme.LocalHostActivity] for exactly this reason, so that is the first
 * answer; the context walk stays only as a fallback for a host that does not provide it.
 */
internal fun resolveHostActivity(host: Activity?, context: Context?): Activity? =
    firstNonNull(host) { context?.findActivity() }

/**
 * The precedence rule on its own, so it can be tested without an Android Activity: the host wins, and the fallback
 * is only consulted when there is no host.
 */
internal fun <T : Any> firstNonNull(host: T?, fallback: () -> T?): T? = host ?: fallback()

/** Fallback only — see [resolveHostActivity] for why the context usually cannot answer. */
internal fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
