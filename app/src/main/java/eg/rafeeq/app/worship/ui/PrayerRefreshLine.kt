package eg.rafeeq.app.worship.ui
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * The one line the times card shows about a refresh, and the rule for when it is owed.
 *
 * With times already on screen a failed refresh replaces nothing and says «المواقيت ما اتحدثتش.». With nothing on
 * screen there was no sentence at all: a first launch without a network drew the city row and an empty card and
 * explained nothing. That is the line this file owns, and it is shown only while there is nothing to show.
 */
object PrayerRefreshLine {
    /** Approved 07/12/2026: it says what happened, promises nothing, and does not blame the person's connection. */
    val NO_TIMES get() = WorshipChrome.tr("مش قادرين نجيب المواقيت دلوقتي.")
    val RETRY get() = WorshipChrome.tr("جرّب تاني")

    /** The no-times line belongs to a failed fetch with nothing on screen, never to one with times showing. */
    fun showsNoTimesLine(failed: Boolean, hasTimes: Boolean): Boolean = failed && !hasTimes
}
