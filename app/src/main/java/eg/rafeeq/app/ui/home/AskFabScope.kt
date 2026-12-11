package eg.rafeeq.app.ui.home

/**
 * Ahmed's FAB scope: the Ask Rafeeq button lives on ALL screens
 * except worship entirely (prayer/Mushaf/adhkar/compass...).
 * Verified locally: AskFab is composed only in HomeScreen, so every
 * other section currently has no FAB. This scope decision is the
 * single gate the app scaffold consults per route; scroll behaviour
 * stays AskFabRule (show at top, hide down, show up).
 */
object AskFabScope {

    /** Route prefixes that belong to worship; FAB never shows there. */
    private val WORSHIP_PREFIXES = listOf(
        "worship", "prayer", "mushaf", "quran", "adhkar", "dhikr",
        "tasbih", "compass", "qibla", "adhan",
    )

    fun showsOn(route: String?): Boolean {
        val r = route?.trim()?.lowercase().orEmpty()
        if (r.isEmpty()) return true // home / unknown shell route keeps the button
        val head = r.substringBefore(':').substringBefore('/').substringBefore('?')
        return WORSHIP_PREFIXES.none { head == it || head.startsWith("$it-") || head.startsWith("${it}_") }
    }
}
