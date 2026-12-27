package eg.rafeeq.app.widget

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * The money rule the expenses card draws, kept away from Android so a JVM test can pin it.
 *
 * A whole amount has no cents and an amount with piastres keeps two decimals. The rule reads the amount and
 * nothing else: it used to be gated on the card's width (`widthDp <= 170f`), a size taken from the 164dp harness
 * card, so the phone's own ~350dp card kept «0.00» while the preview showed «0» (Ahmed's frame, 27 Dec 2026).
 */
internal object WidgetFigure {
    /** «0», «1,250», «1,234.56» — ASCII digits whatever the device locale. */
    fun money(amount: Double): String {
        val whole = amount == kotlin.math.floor(amount)
        val pattern = if (whole) "#,##0" else "#,##0.00"
        return DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).format(amount)
    }
}
