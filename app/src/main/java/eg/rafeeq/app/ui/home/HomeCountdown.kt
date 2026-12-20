package eg.rafeeq.app.ui.home

import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.Strings

/**
 * The prayer card's countdown in words (Muse, 2026-12-19: «عدّاد بالكلمات بلا ثوانٍ»).
 *
 * Its own file so the wording is decided and unit-tested without the card's dependencies: a ticking
 * «1:05:22» was the third thing competing for attention on the home card, and nobody waits for a prayer to
 * the second. Anything under a minute reads «أقل من دقيقة», and the Arabic counts its minutes properly
 * instead of «1 دقيقة».
 */
object HomeCountdown {

    fun words(now: Long, target: Long): String {
        val left = (target - now).coerceAtLeast(0L)
        // Under a minute is said as it is; past that the minutes round to the nearest one, so the card never
        // turns 60 seconds into «دقيقتين» the way rounding up would.
        if (left < 60_000L) return HomeProfileChrome.tr("أقل من دقيقة")
        val total = (left + 30_000L) / 60_000L
        val hours = total / 60L
        val rest = total % 60L
        // English says it short: the card's row already carries the prayer name and the time chip, and «9 hours and
        // 12 minutes» ran off the card («9 hours and», 19 Dec screenshot). «9h 12m» is the whole countdown in the
        // room the row has.
        if (Strings.lang == "en") return when {
            hours == 0L -> rest.toString() + "m"
            rest == 0L -> hours.toString() + "h"
            else -> hours.toString() + "h " + rest + "m"
        }
        return when {
            hours == 0L -> minuteWords(rest)
            rest == 0L -> hourWords(hours)
            else -> // Spaces around the waw: «10 ساعات و44 دقيقة» ran the waw into the digits and the pair read as a
                // Latin «g» inside the Arabic line (Ahmed's screenshot, 21 Dec).
                HomeProfileChrome.tr("{h} و {n}", mapOf("h" to hourWords(hours), "n" to minuteWords(rest)))
        }
    }

    private fun minuteWords(n: Long): String = when {
        n == 1L -> HomeProfileChrome.tr("دقيقة")
        n == 2L -> HomeProfileChrome.tr("دقيقتين")
        n in 3L..10L -> HomeProfileChrome.tr("{n} دقايق", mapOf("n" to n))
        else -> HomeProfileChrome.tr("{n} دقيقة", mapOf("n" to n))
    }

    private fun hourWords(h: Long): String = when {
        h == 1L -> HomeProfileChrome.tr("ساعة")
        h == 2L -> HomeProfileChrome.tr("ساعتين")
        h in 3L..10L -> HomeProfileChrome.tr("{h} ساعات", mapOf("h" to h))
        else -> HomeProfileChrome.tr("{h} ساعة", mapOf("h" to h))
    }
}
