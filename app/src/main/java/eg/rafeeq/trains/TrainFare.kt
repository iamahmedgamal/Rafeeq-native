package eg.rafeeq.trains

import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.ui.ltr
import java.util.Locale

/**
 * One price on the trains screen, in one shape.
 *
 * Two things were wrong with the three places that printed a fare (review, 21 Dec):
 *  - `toInt()` cut every fraction, so a fare of 12.50 read as 12 — a wrong number on the thing a rider pays
 *    for, not a formatting choice.
 *  - The whole «{fare} ج.م» phrase was wrapped in one LTR isolate, which lays the currency out before the number
 *    on an RTL screen. Only the digits are isolated now; the currency stays outside it, in the sentence's own
 *    Arabic order.
 *
 * Decimals are kept when the source has them and dropped when they are zero: «330 ج.م», «12.50 ج.م». The digits
 * are always Western (Ahmed's rule) because the number is formatted in [Locale.US], whatever the phone's locale.
 */
object TrainFare {

    /** The digits alone, isolated so an RTL sentence cannot reorder them. */
    fun digits(egp: Double): String {
        val cents = Math.round(egp * 100.0)
        val text = if (cents % 100L == 0L) {
            (cents / 100L).toString()
        } else {
            String.format(Locale.US, "%d.%02d", cents / 100L, cents % 100L)
        }
        return ltr(text)
    }

    /** A whole price as the screens print it: the isolated digits, then the currency in the interface's language. */
    fun text(egp: Double): String =
        TransitServicesChrome.tr("{fare} ج.م", mapOf("fare" to digits(egp)))
}
