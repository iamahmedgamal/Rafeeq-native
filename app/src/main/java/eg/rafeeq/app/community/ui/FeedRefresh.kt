package eg.rafeeq.app.community.ui

/**
 * Whether the refresh control is showing work in progress (main, 29 Dec 2026).
 *
 * The feed draws its loading state only for an empty list, so on a feed that already had posts a press
 * on «تحديث» changed nothing on screen: the button looked like it did nothing. The control answers the
 * press itself, which means it shows while the reload is in flight whether or not rows are on screen.
 *
 * Plain arithmetic so it can be asserted without an emulator; the Composable reads it.
 */
object FeedRefresh {

    fun showsSpinner(busy: Boolean, loading: Boolean): Boolean = busy || loading
}
