package eg.rafeeq.app.ui.theme

/**
 * The two dark modes Ahmed asked for, as one pure decision.
 *
 * Profile already offers light / dark (night) / amoled (black) / system and
 * MainActivity wires them into RafeeqTheme; this object pins the semantics so
 * widget, app and notifications resolve the same mode from the same stored
 * value, and unit tests can prove AMOLED is never a half-dark state.
 */
object NightModes {

    const val LIGHT = "light"
    const val NIGHT = "dark"
    const val AMOLED = "amoled"
    const val SYSTEM = "system"

    val ALL = listOf(LIGHT, NIGHT, AMOLED, SYSTEM)

    /**
     * First install opens dark (Muse's decision for Ahmed, 2026-12-16, after the
     * pale trial he rejected); «تلقائي» stays an explicit option in «حسابي».
     * A saved valid choice is returned untouched — this only decides the
     * missing/unknown case, so no existing user's mode ever changes.
     */
    fun normalise(stored: String?): String =
        if (stored != null && stored in ALL) stored else NIGHT

    fun isDark(mode: String?, systemDark: Boolean): Boolean = when (normalise(mode)) {
        NIGHT, AMOLED -> true
        LIGHT -> false
        else -> systemDark
    }

    /** AMOLED is its own mode: pure-black surfaces, only when explicitly chosen. */
    fun isAmoled(mode: String?): Boolean = normalise(mode) == AMOLED
}
