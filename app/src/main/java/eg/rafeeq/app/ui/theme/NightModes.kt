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
     * No stored choice follows the phone (Ahmed, 22 Dec 2026, after the 465 build rendered light on a dark
     * phone): «التطبيق لازم يتبع النظام تلقائيًا». A saved valid choice is returned untouched - this only
     * decides the missing/unknown case, so nobody who picked light, dark or amoled is overridden.
     */
    fun normalise(stored: String?): String =
        if (stored != null && stored in ALL) stored else SYSTEM

    fun isDark(mode: String?, systemDark: Boolean): Boolean = when (normalise(mode)) {
        NIGHT, AMOLED -> true
        LIGHT -> false
        else -> systemDark
    }

    /** AMOLED is its own mode: pure-black surfaces, only when explicitly chosen. */
    fun isAmoled(mode: String?): Boolean = normalise(mode) == AMOLED
}
